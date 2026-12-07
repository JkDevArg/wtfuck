// Opiniones: el buzon de sugerencias.
//
// Lo que se comprueba, en orden de importancia:
//
//  1. Que la bandeja sea SOLO del staff, y que a los demas les de 404 (no 403:
//     un 403 confirmaria que la bandeja existe).
//  2. Que la persona vea en que quedo lo suyo -estado y respuesta-, y SOLO lo
//     suyo: ver opiniones ajenas seria filtrar texto en claro.
//  3. Que se validen tipo y largo, y que la rafaga corte el spam.
//  4. Que revisar quede en la bitacora, con nombre.
import { execSync } from 'node:child_process';

const BASE = process.env.WTFUCK_BASE ?? 'http://localhost:8300';
const S = Math.random().toString(36).slice(2, 7);
let ok = 0, fail = 0;
const ck = (n, c, x = '') => { c ? (ok++, console.log('  PASA  ' + n)) : (fail++, console.log('  FALLA ' + n + '  ' + x)); };
const b64 = (s) => Buffer.from(s).toString('base64');

async function reg(u) {
  const r = await fetch(BASE + '/v1/registro', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      username: u + S, password: 'clave-larga-123', etiquetaDispositivo: 't',
      identidadPub: b64('k' + u), hardwareHash: b64('HW-' + u + S), hardwareNivel: 'SOFTWARE_DEV',
    }),
  });
  const j = await r.json();
  return { t: j.token, id: j.usuarioId, user: u + S };
}
const H = (t) => ({ Authorization: 'Bearer ' + t, 'Content-Type': 'application/json' });
const call = async (m, ruta, t, body) => {
  const r = await fetch(BASE + ruta, { method: m, headers: H(t), body: body ? JSON.stringify(body) : undefined });
  const txt = await r.text();
  return { s: r.status, b: txt ? JSON.parse(txt) : null };
};
const get = (r, t) => call('GET', r, t);
const post = (r, t, b) => call('POST', r, t, b);

const sembrar = (username, nivel) => execSync(
  `docker exec wtfuck_db psql -U wtfuck -d wtfuck -q -c ` +
  `"UPDATE usuario SET staff_nivel=${nivel} WHERE username='${username}'"`,
  { stdio: 'pipe' },
);

const mod = await reg('oa');
sembrar(mod.user, 50);
const admin = await reg('od');
sembrar(admin.user, 80);
const ana = await reg('ob');
const beto = await reg('oc');

console.log('\n=== enviar ===');
let r = await post('/v1/opiniones', ana.t, {
  tipo: 'sugerencia', texto: 'Estaria bueno poder fijar chats arriba.', plataforma: 'web', version: '',
});
ck('una opinion valida se guarda', r.s === 200 && r.b?.estado === 'nueva', JSON.stringify(r));
const idAna = r.b?.id;

r = await post('/v1/opiniones', ana.t, { tipo: 'queja', texto: 'Un tipo que no existe en la lista.' });
ck('un tipo fuera de la lista se rechaza', r.s === 400, String(r.s));

r = await post('/v1/opiniones', ana.t, { tipo: 'error', texto: 'corto' });
ck('un texto demasiado corto se rechaza', r.s === 400, String(r.s));

r = await post('/v1/opiniones', ana.t, { tipo: 'error', texto: 'x'.repeat(2001) });
ck('y uno demasiado largo tambien', r.s === 400, String(r.s));

r = await post('/v1/opiniones', ana.t, {
  tipo: 'error', texto: 'Al enviar un audio largo se queda cargando.',
  plataforma: 'android<script>', version: '0.12.5',
});
ck('la plataforma se limpia, no se guarda tal cual', r.s === 200, String(r.s));

r = await fetch(BASE + '/v1/opiniones', {
  method: 'POST', headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ tipo: 'otro', texto: 'Sin sesion no deberia poder enviar.' }),
});
ck('sin sesion no se puede enviar', r.status === 401, String(r.status));

console.log('\n=== la rafaga ===');
// Ya van 2 de ana (las validas). La tercera entra; la cuarta salta.
r = await post('/v1/opiniones', ana.t, { tipo: 'otro', texto: 'Tercera opinion en la misma rafaga.' });
ck('la tercera en 5 minutos entra', r.s === 200, String(r.s));
r = await post('/v1/opiniones', ana.t, { tipo: 'otro', texto: 'Cuarta opinion, ya es una rafaga.' });
ck('la cuarta en 5 minutos se corta con 429', r.s === 429, String(r.s));

console.log('\n=== la bandeja es solo del staff ===');
r = await get('/v1/panel/opiniones', beto.t);
ck('quien no es staff recibe 404, no 403', r.s === 404, String(r.s));
r = await post('/v1/panel/opiniones/' + idAna, beto.t, { estado: 'hecha' });
ck('y tampoco puede revisar', r.s === 404, String(r.s));

r = await get('/v1/panel/opiniones', mod.t);
const deAna = (r.b?.opiniones || []).filter((o) => o.autor === ana.user);
ck('el moderador ve la bandeja', r.s === 200 && deAna.length === 3, JSON.stringify(r.b?.opiniones?.length));
ck('con el contador de nuevas', (r.b?.nuevas ?? 0) >= 3, String(r.b?.nuevas));
const conPlataforma = deAna.find((o) => o.version === '0.12.5');
ck('la etiqueta de plataforma quedo sin los caracteres raros',
   conPlataforma?.plataforma === 'androidscript', conPlataforma?.plataforma);

r = await get('/v1/panel/opiniones?estado=inventado', mod.t);
ck('un filtro de estado desconocido es 400', r.s === 400, String(r.s));

console.log('\n=== revisar y contestar ===');
r = await post('/v1/panel/opiniones/' + idAna, mod.t, {
  estado: 'planificada', respuesta: 'Buena idea, entra en la proxima version.',
});
ck('el moderador cambia el estado y contesta',
   r.s === 200 && r.b?.estado === 'planificada' && r.b?.revisor === mod.user, JSON.stringify(r));

r = await post('/v1/panel/opiniones/' + idAna, mod.t, { estado: 'hecha' });
ck('cambiar solo el estado NO borra la respuesta',
   r.b?.estado === 'hecha' && r.b?.respuesta === 'Buena idea, entra en la proxima version.', JSON.stringify(r.b));

r = await post('/v1/panel/opiniones/' + idAna, mod.t, { estado: 'archivada' });
ck('un estado fuera de la lista se rechaza', r.s === 400, String(r.s));

r = await post('/v1/panel/opiniones/00000000-0000-7000-8000-000000000000', mod.t, { estado: 'leida' });
ck('revisar una que no existe es 404', r.s === 404, String(r.s));

r = await get('/v1/panel/opiniones?estado=hecha', mod.t);
ck('el filtro por estado funciona',
   (r.b?.opiniones || []).every((o) => o.estado === 'hecha') &&
   (r.b?.opiniones || []).some((o) => o.id === idAna), String(r.b?.opiniones?.length));

console.log('\n=== mis opiniones ===');
r = await get('/v1/opiniones/mias', ana.t);
const mia = (r.b?.opiniones || []).find((o) => o.id === idAna);
ck('la persona ve en que quedo lo suyo', mia?.estado === 'hecha', JSON.stringify(mia));
ck('y la respuesta del equipo', mia?.respuesta === 'Buena idea, entra en la proxima version.', mia?.respuesta);
ck('sin el nombre de quien la reviso', mia && !('revisor' in mia), JSON.stringify(mia));

r = await get('/v1/opiniones/mias', beto.t);
ck('otra persona NO ve las opiniones ajenas', (r.b?.opiniones || []).length === 0,
   String(r.b?.opiniones?.length));

console.log('\n=== bitacora ===');
// La bitacora la lee un administrador (nivel 80), no el moderador.
r = await get('/v1/panel/bitacora?q=' + mod.user, admin.t);
const lineas = r.b?.lineas || [];
ck('revisar una opinion queda en la bitacora, con nombre',
   lineas.some((l) => l.accion === 'opinion.revisar' && l.actor === mod.user), JSON.stringify(lineas.slice(0, 2)));

console.log(`\n=== ${ok} pasan, ${fail} fallan ===`);
process.exit(fail === 0 ? 0 : 1);
