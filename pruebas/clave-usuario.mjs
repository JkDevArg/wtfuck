// Clave de usuario: el filtro opcional para el PRIMER contacto (V63).
//
// Lo que se comprueba, en orden de importancia:
//
//  1. SIN ORACULO. La clave se mira despues de todo lo demas, asi que quien
//     prueba un @usuario recibe las respuestas de siempre: 404 si no existe,
//     el 403 de privacidad o de bloqueo si cierran, y esos rechazos NO cambian
//     por traer o no una clave, ni por que el destino tenga una. "Hace falta
//     la clave" solo aparece donde hoy se abriria el chat.
//  2. FUERZA BRUTA. Los fallos se limitan por quien intenta y por destino; el
//     429 corta tambien al que acierta despues (si no, el limite no limita),
//     y solo existe en el camino de la clave.
//  3. Que el flujo funcione: sin clave pasa; con clave falta, es incorrecta o
//     es correcta; un chat existente no la pide; el enlace la salta; cambiarla
//     y quitarla; y que el servidor no devuelva nunca la clave ni su hash.
//
// Necesita docker (`wtfuck_db`) para hacer admin a una cuenta y para vaciar
// el cupo diario de altas por red entre registros: la suite registra mas de
// diez cuentas. `WTFUCK_DB_NOMBRE` cambia la base (por defecto `wtfuck`).
import { execSync } from 'node:child_process';

const BASE = process.env.WTFUCK_BASE ?? 'http://localhost:8300';
const DB = process.env.WTFUCK_DB_NOMBRE ?? 'wtfuck';
const S = Math.random().toString(36).slice(2, 7);
let ok = 0, fail = 0;
const ck = (n, c, x = '') => { c ? (ok++, console.log('  PASA  ' + n)) : (fail++, console.log('  FALLA ' + n + '  ' + x)); };
const b64 = (s) => Buffer.from(s).toString('base64');

const sql = (q) => execSync(`docker exec wtfuck_db psql -U wtfuck -d ${DB} -q -c "${q}"`, { stdio: 'pipe' });

async function reg(u) {
  // El cupo diario de altas por red (10) no alcanza para esta suite: se vacia
  // antes de cada alta, como hace `correr.mjs` al empezar.
  sql("DELETE FROM contador_red WHERE accion = 'registro'");
  const r = await fetch(BASE + '/v1/registro', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      username: u + S, password: 'clave-larga-123', etiquetaDispositivo: 't',
      identidadPub: b64('k' + u), hardwareHash: b64('HW-cu-' + u + S), hardwareNivel: 'SOFTWARE_DEV',
    }),
  });
  const j = await r.json();
  if (!j.token) throw new Error('No se pudo registrar ' + u + ': ' + JSON.stringify(j));
  return { t: j.token, id: j.usuarioId, user: u + S };
}
const H = (t) => ({ Authorization: 'Bearer ' + t, 'Content-Type': 'application/json' });
const call = async (m, ruta, t, body) => {
  const r = await fetch(BASE + ruta, { method: m, headers: H(t), body: body ? JSON.stringify(body) : undefined });
  const txt = await r.text();
  let b = null;
  try { b = txt ? JSON.parse(txt) : null; } catch { b = txt; }
  return { s: r.status, b, txt };
};
const get = (r, t) => call('GET', r, t);
const put = (r, t, b) => call('PUT', r, t, b);
const del = (r, t) => call('DELETE', r, t);
const post = (r, t, b) => call('POST', r, t, b);

const RUTA = '/v1/perfil/clave-usuario';
const directa = (quien, destino, extra = {}) =>
  post('/v1/conversaciones/directa', quien.t, { usernameDestino: destino.user ?? destino, ...extra });
// Lo comparable de un rechazo: el HTTP, el codigo y el motivo con el
// @usuario tachado (el motivo de privacidad lo nombra).
const forma = (r, ...nombres) => {
  let m = r.b?.motivo ?? '';
  for (const n of nombres) m = m.replaceAll(n, '@X');
  return JSON.stringify([r.s, r.b?.codigo ?? null, m]);
};
async function privacidad(p, cambios) {
  const actual = (await get('/v1/perfil/privacidad', p.t)).b;
  return put('/v1/perfil/privacidad', p.t, { ...actual, ...cambios });
}

const admin = await reg('cuadm');
sql(`UPDATE usuario SET staff_nivel=80 WHERE username='${admin.user}'`);
const ana = await reg('cuana');       // la que activa la clave
const libre = await reg('culib');     // sin clave, para comparar
const dani = await reg('cudan');      // ya hablaba con ana antes
const beto = await reg('cubet');      // desconocido que tiene la clave
const carla = await reg('cucar');     // desconocida que la escribe con O
const eva = await reg('cueva');       // la que rocia claves

console.log('\n=== sin clave, nada cambia ===');
let r = await get(RUTA, ana.t);
ck('al empezar no hay clave', r.s === 200 && r.b?.activa === false, JSON.stringify(r.b));
r = await directa(beto, libre);
ck('a quien no tiene clave se le escribe sin ella', r.s === 200 && r.b?.id, JSON.stringify(r.b));
r = await directa(eva, libre, { clave: 'ZZZZ' });
ck('y mandar una clave de mas no estorba', r.s === 200, JSON.stringify(r.b));
// Antes de activarla: dani ya tiene chat con ana.
const chatDani = (await directa(dani, ana)).b?.id;
ck('dani abre su chat con ana antes de la clave', !!chatDani);

console.log('\n=== activar ===');
for (const mala of ['HOLA', 'AB1', 'ABCDEFG', 'UVA1', 'AB_1', '']) {
  r = await put(RUTA, ana.t, { clave: mala });
  ck(`"${mala}" no es una clave valida (400)`, r.s === 400, String(r.s));
}
r = await put(RUTA, ana.t, { clave: 'k7p0' });
ck('ana activa su clave (minusculas valen)', r.s === 200 && r.b?.activa === true, JSON.stringify(r.b));
r = await get(RUTA, ana.t);
ck('y el GET dice activa', r.b?.activa === true, JSON.stringify(r.b));
ck('el GET no devuelve la clave ni el hash', !/k7p0|argon2/i.test(r.txt), r.txt);
r = await get(RUTA, beto.t);
ck('la de beto sigue inactiva (es por cuenta)', r.b?.activa === false, JSON.stringify(r.b));
r = await get('/v1/usuarios/' + ana.user, beto.t);
ck('el perfil publico no dice nada de la clave', r.s === 200 && !/clave|argon2/i.test(r.txt), r.txt);

console.log('\n=== pedirla ===');
r = await directa(beto, ana);
ck('sin clave: 403 con codigo clave_requerida',
   r.s === 403 && r.b?.codigo === 'clave_requerida', JSON.stringify(r.b));
r = await directa(beto, ana, { clave: 'B8M4' });
ck('con otra: 403 con codigo clave_incorrecta',
   r.s === 403 && r.b?.codigo === 'clave_incorrecta', JSON.stringify(r.b));
r = await directa(beto, ana, { clave: 'K7P0' });
ck('con la correcta se abre', r.s === 200 && r.b?.id, JSON.stringify(r.b));
const chatBeto = r.b?.id;
r = await directa(beto, ana);
ck('y despues ya no la pide: es el mismo chat', r.s === 200 && r.b?.id === chatBeto, JSON.stringify(r.b));
r = await directa(ana, beto);
ck('ni al reves', r.s === 200 && r.b?.id === chatBeto, JSON.stringify(r.b));
r = await directa(carla, ana, { clave: ' k7-po ' });
ck('escrita con O en vez de 0, con guion y espacios, tambien vale', r.s === 200, JSON.stringify(r.b));
r = await directa(dani, ana);
ck('quien ya tenia chat no la necesita', r.s === 200 && r.b?.id === chatDani, JSON.stringify(r.b));
r = await directa(dani, ana, { duracionMs: 24 * 3600 * 1000 });
ck('ni para abrir uno temporal', r.s === 200 && r.b?.id && r.b.id !== chatDani, JSON.stringify(r.b));

console.log('\n=== el enlace de contacto la salta ===');
const codigo = (await post('/v1/perfil/enlace', ana.t)).b?.codigo;
const enl = await reg('cuenl');
r = await directa(enl, ana);
ck('sin enlace ni clave: la pide', r.b?.codigo === 'clave_requerida', JSON.stringify(r.b));
r = await directa(enl, ana, { enlace: codigo });
ck('con su enlace se abre sin clave (repartirlo es invitar)', r.s === 200, JSON.stringify(r.b));

console.log('\n=== los grupos no la usan ===');
const gru = await reg('cugru');
r = await post('/v1/conversaciones/grupo', gru.t, { nombre: 'Grupo ' + S, usernames: [ana.user] });
ck('agregarla a un grupo lo decide "quien me agrega a grupos", no la clave', r.s === 200, JSON.stringify(r.b));

console.log('\n=== sin oraculo ===');
const fantasma = 'nadie_' + S;
const sinClave = await directa(eva, fantasma);
const conClave = await directa(eva, fantasma, { clave: 'K7P0' });
ck('un usuario que no existe: 404, con clave o sin ella, identico',
   sinClave.s === 404 && forma(sinClave) === forma(conClave), forma(sinClave) + ' vs ' + forma(conClave));
ck('y sin codigo de clave', (conClave.b?.codigo ?? null) === null, JSON.stringify(conClave.b));

// Dos cuentas cerradas a desconocidos, una con clave y otra sin.
const cerrada = await reg('cucer');
const cerrada2 = await reg('cuce2');
await privacidad(cerrada, { escribe: 'conocidos', solicitudes: false });
await privacidad(cerrada2, { escribe: 'conocidos', solicitudes: false });
await put(RUTA, cerrada.t, { clave: 'C3R4' });
const a = await directa(eva, cerrada);
const b = await directa(eva, cerrada, { clave: 'C3R4' });
const c = await directa(eva, cerrada, { clave: 'XXXX' });
const d = await directa(eva, cerrada2);
ck('cerrada a desconocidos: el 403 de siempre, no "hace falta la clave"',
   a.s === 403 && (a.b?.codigo ?? null) === null, JSON.stringify(a.b));
ck('la clave correcta NO abre lo que la privacidad cierra', b.s === 403 && (b.b?.codigo ?? null) === null, JSON.stringify(b.b));
ck('con clave, sin ella, con una mala, y sin clave activada: la misma respuesta',
   new Set([forma(a, cerrada.user), forma(b, cerrada.user), forma(c, cerrada.user), forma(d, cerrada2.user)]).size === 1,
   [a, b, c, d].map((x) => forma(x)).join(' | '));

// Bloqueo: ana bloquea a eva. Con clave o sin ella, el portazo de siempre.
await post('/v1/bloqueos/' + eva.user, ana.t);
const bl1 = await directa(eva, ana);
const bl2 = await directa(eva, ana, { clave: 'K7P0' });
ck('bloqueada: 403 sin codigo de clave, con o sin la clave correcta',
   bl1.s === 403 && (bl1.b?.codigo ?? null) === null && forma(bl1) === forma(bl2), forma(bl1) + ' vs ' + forma(bl2));
await del('/v1/bloqueos/' + eva.user, ana.t);

// Los fallos contra una cuenta cerrada no cuentan (no se llego a la clave):
// diez claves malas despues, sigue el 403 de privacidad y no el 429.
for (let i = 0; i < 10; i++) await directa(eva, cerrada, { clave: 'XXXX' });
r = await directa(eva, cerrada, { clave: 'XXXX' });
ck('probar claves contra quien no deja escribir no gasta intentos', r.s === 403, String(r.s));

console.log('\n=== fuerza bruta: rafaga por quien intenta ===');
// eva ya fallo 0 veces contra ana (lo de arriba fue contra `cerrada` y no conto).
for (let i = 1; i <= 5; i++) {
  r = await directa(eva, ana, { clave: 'B8M' + i });
  ck(`fallo ${i}: clave_incorrecta`, r.s === 403 && r.b?.codigo === 'clave_incorrecta', JSON.stringify(r.b));
}
r = await directa(eva, ana, { clave: 'B8M9' });
ck('el sexto fallo seguido: 429', r.s === 429, JSON.stringify(r.b));
r = await directa(eva, ana, { clave: 'K7P0' });
ck('y con el limite puesto ni la correcta entra (si no, no limitaria)', r.s === 429, JSON.stringify(r.b));
r = await directa(eva, ana);
ck('sin clave sigue siendo "hace falta la clave", no 429', r.b?.codigo === 'clave_requerida', JSON.stringify(r.b));
r = await directa(eva, libre);
ck('el 429 es solo del camino de la clave: a quien no tiene, se le escribe', r.s === 200, JSON.stringify(r.b));
r = await directa(eva, fantasma, { clave: 'K7P0' });
ck('y un usuario que no existe sigue siendo 404, no 429', r.s === 404, String(r.s));

// Malformada no puede ser la de nadie: se rechaza sin contarla. Seis seguidas
// (una mas que el limite) siguen siendo "incorrecta" y no 429.
const hugo = await reg('cuhug');
for (let i = 0; i < 6; i++) r = await directa(hugo, ana, { clave: ['K7', 'UUUU', 'K7P0K7P0'][i % 3] });
ck('las claves malformadas no gastan intentos', r.s === 403 && r.b?.codigo === 'clave_incorrecta', JSON.stringify(r.b));
r = await directa(hugo, ana, { clave: 'K7P0' });
ck('y despues la correcta entra', r.s === 200, JSON.stringify(r.b));

console.log('\n=== fuerza bruta: por destino, ajustable desde la consola ===');
// El de destino es 20 por defecto; para no registrar cinco cuentas se baja
// desde la consola, que es justamente lo que tiene que poder hacerse con un
// ataque en curso.
r = await put('/v1/panel/limites/clave_usuario_fallos_destino', admin.t, { tope: 3, ventanaSegundos: 900 });
ck('la consola baja el limite por destino', r.s === 200 && r.b?.tope === 3, JSON.stringify(r.b));
r = await get('/v1/panel/limites', admin.t);
const claves = (r.b?.limites || []).map((l) => l.clave);
ck('los cinco limites de la clave estan en la consola',
   ['clave_usuario_fallos', 'clave_usuario_fallos_destino', 'clave_usuario_fallos_dia',
    'clave_usuario_fallos_destino_dia', 'cambiar_clave_usuario'].every((k) => claves.includes(k)), claves.join(','));
const meta = await reg('cumet');
await put(RUTA, meta.t, { clave: 'M3T4' });
const otra = await reg('cuotr');
await put(RUTA, otra.t, { clave: 'P4Z5' });
const at1 = await reg('cuat1');
const at2 = await reg('cuat2');
await directa(at1, meta, { clave: 'AAAA' });
await directa(at1, meta, { clave: 'AAA2' });
await directa(at2, meta, { clave: 'AAA3' });
r = await directa(at2, meta, { clave: 'M3T4' });
ck('tres fallos de dos cuentas distintas agotan el destino: 429 aunque la clave sea correcta',
   r.s === 429, JSON.stringify(r.b));
r = await directa(at2, otra, { clave: 'P4Z5' });
ck('el limite es de ESE destino: con otra persona con clave, at2 entra', r.s === 200, JSON.stringify(r.b));
ck('el 429 por destino dice lo mismo que el de quien intenta (no delata el ataque)',
   forma(await directa(at1, meta, { clave: 'M3T4' })) === forma(await directa(eva, ana, { clave: 'K7P0' })));
r = await del('/v1/panel/limites/clave_usuario_fallos_destino', admin.t);
ck('y se restaura el de fabrica', r.s === 204, String(r.s));

console.log('\n=== cambiar y quitar ===');
r = await put(RUTA, ana.t, { clave: 'B8M4' });
ck('ana la cambia', r.s === 200 && r.b?.activa === true, JSON.stringify(r.b));
const fran = await reg('cufra');
r = await directa(fran, ana, { clave: 'K7P0' });
ck('la vieja ya no sirve', r.b?.codigo === 'clave_incorrecta', JSON.stringify(r.b));
r = await directa(fran, ana, { clave: 'b8m4' });
ck('la nueva si', r.s === 200, JSON.stringify(r.b));
r = await directa(beto, ana);
ck('cambiarla no corta a quien ya hablaba', r.s === 200 && r.b?.id === chatBeto, JSON.stringify(r.b));

r = await del(RUTA, ana.t);
ck('ana la quita', r.s === 200 && r.b?.activa === false, JSON.stringify(r.b));
r = await del(RUTA, ana.t);
ck('quitarla dos veces no falla', r.s === 200 && r.b?.activa === false, JSON.stringify(r.b));
const gabo = await reg('cugab');
r = await directa(gabo, ana);
ck('sin clave, un desconocido vuelve a escribir sin ella', r.s === 200, JSON.stringify(r.b));

console.log('\n=== queda registrado en la cuenta ===');
r = await get('/v1/moderacion/mis-eventos', ana.t);
const tipos = (r.b?.eventos || []).map((e) => e.tipo);
ck('activar, cambiar y quitar quedan en "lo que le paso a mi cuenta"',
   ['clave_usuario_activada', 'clave_usuario_cambiada', 'clave_usuario_quitada'].every((t) => tipos.includes(t)),
   tipos.join(','));
ck('sin la clave en el detalle', !/K7P0|B8M4|argon2/i.test(JSON.stringify(r.b)));

r = await fetch(BASE + RUTA, { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: '{"clave":"AB12"}' });
ck('sin sesion no se puede activar', r.status === 401, String(r.status));

console.log(`\n=== ${ok} pasan, ${fail} fallan ===`);
process.exit(fail ? 1 : 0);
