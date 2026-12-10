// Antiguedad de la cuenta en la tarjeta de contexto (GET /v1/conversaciones/{id}/contexto).
//
// Lo que se comprueba:
//
//  1. SIN ORACULO. Abrirle un chat a alguien no alcanza para saber nada de su
//     cuenta: el tramo solo aparece si el OTRO escribio en ese chat.
//  2. Solo participantes: un tercero no lo puede pedir.
//  3. Solo un tramo grueso, nunca la fecha: la respuesta no trae nada mas.
//  4. Que los tramos salgan bien (dias, semanas, meses, años).
//  5. Como llego (V64): enlace, clave, grupo o @usuario, comprobado por el
//     servidor, y contado SOLO a quien recibio el chat.
//
// Necesita docker (`wtfuck_db`) para vaciar el cupo de altas y envejecer una
// cuenta a mano. `WTFUCK_DB_NOMBRE` cambia la base (por defecto `wtfuck`).
import { execSync } from 'node:child_process';
import { randomUUID } from 'node:crypto';

const BASE = process.env.WTFUCK_BASE ?? 'http://localhost:8300';
const DB = process.env.WTFUCK_DB_NOMBRE ?? 'wtfuck';
const S = Math.random().toString(36).slice(2, 7);
let ok = 0, fail = 0;
const ck = (n, c, x = '') => { c ? (ok++, console.log('  PASA  ' + n)) : (fail++, console.log('  FALLA ' + n + '  ' + x)); };
const b64 = (s) => Buffer.from(s).toString('base64');
const sql = (q) => execSync(`docker exec wtfuck_db psql -U wtfuck -d ${DB} -q -c "${q}"`, { stdio: 'pipe' });

async function reg(u) {
  sql("DELETE FROM contador_red WHERE accion = 'registro'");
  const r = await fetch(BASE + '/v1/registro', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      username: u + S, password: 'clave-larga-123', etiquetaDispositivo: 't',
      identidadPub: b64('k' + u), hardwareHash: b64('HW-ctx-' + u + S), hardwareNivel: 'SOFTWARE_DEV',
    }),
  });
  const j = await r.json();
  if (!j.token) throw new Error('No se pudo registrar ' + u + ': ' + JSON.stringify(j));
  return { t: j.token, id: j.usuarioId, user: u + S };
}
const call = async (m, ruta, t, body) => {
  const r = await fetch(BASE + ruta, {
    method: m, headers: { Authorization: 'Bearer ' + t, 'Content-Type': 'application/json' },
    body: body ? JSON.stringify(body) : undefined,
  });
  const txt = await r.text();
  let b = null;
  try { b = txt ? JSON.parse(txt) : null; } catch { b = txt; }
  return { s: r.status, b, txt };
};
const contexto = (conv, t) => call('GET', `/v1/conversaciones/${conv}/contexto`, t);
const escribir = (conv, t) => call('POST', '/v1/mensajes', t, {
  mensajeId: randomUUID(), conversacionId: conv, respondeA: null,
  menciones: [], reenviadoDe: null, adjuntoId: null, clase: '',
});
const envejecer = (u, dias) => sql(`UPDATE usuario SET creado_en = now() - interval '${dias} days' WHERE id = '${u.id}'`);

console.log('Contexto de un chat directo: antiguedad de la cuenta');
const extrano = await reg('ctxa');
const yo = await reg('ctxb');
const tercero = await reg('ctxc');

const d = await call('POST', '/v1/conversaciones/directa', extrano.t, { usernameDestino: yo.user });
ck('el extraño abre un chat conmigo', d.s === 200 && d.b?.id, d.txt);
const conv = d.b.id;

let r = await contexto(conv, yo.t);
ck('sin mensajes suyos no hay tramo', r.s === 200 && r.b?.antiguedad == null, r.txt);
r = await contexto(conv, extrano.t);
ck('abrirme un chat no le cuenta nada de mi cuenta', r.s === 200 && r.b?.antiguedad == null, r.txt);

const e = await escribir(conv, extrano.t);
ck('el extraño me escribe', e.s >= 200 && e.s < 300, e.txt);

r = await contexto(conv, yo.t);
ck('cuenta recien creada: dias', r.b?.antiguedad === 'dias', r.txt);
ck('solo tramo y origen, sin fechas', r.s === 200 && Object.keys(r.b ?? {}).every((k) => k === 'antiguedad' || k === 'origen')
  && !/\d{4}-\d{2}|\d{10,}/.test(r.txt), r.txt);
ck('origen: tenia mi @usuario', r.b?.origen === 'usuario', r.txt);
r = await contexto(conv, extrano.t);
ck('el extraño sigue sin saber nada de mi (yo no escribi)', r.b?.antiguedad == null, r.txt);
ck('a quien abrio el chat no se le cuenta el origen', r.b?.origen == null, r.txt);

envejecer(extrano, 10);
r = await contexto(conv, yo.t);
ck('10 dias: semanas', r.b?.antiguedad === 'semanas', r.txt);
envejecer(extrano, 40);
r = await contexto(conv, yo.t);
ck('40 dias: meses', r.b?.antiguedad === 'meses', r.txt);
envejecer(extrano, 400);
r = await contexto(conv, yo.t);
ck('400 dias: anios', r.b?.antiguedad === 'anios', r.txt);

r = await contexto(conv, tercero.t);
ck('un tercero no lo puede pedir', r.s === 403 || r.s === 404, `${r.s} ${r.txt}`);
r = await contexto(randomUUID(), yo.t);
ck('un chat que no existe no responde datos', r.s === 403 || r.s === 404, `${r.s} ${r.txt}`);

console.log('Como llego (V64)');
// Con mi enlace de contacto.
const conEnlace = await reg('ctxd');
const enlace = await call('POST', '/v1/perfil/enlace', yo.t);
ck('tengo un enlace de contacto', enlace.s === 200 && enlace.b?.codigo, enlace.txt);
const dE = await call('POST', '/v1/conversaciones/directa', conEnlace.t, { usernameDestino: yo.user, enlace: enlace.b.codigo });
r = await contexto(dE.b?.id, yo.t);
ck('origen: mi enlace', r.b?.origen === 'enlace', r.txt);

// Con mi clave de usuario (otra persona, para que no comparta chat con nadie).
const conClave = await reg('ctxf');
const fijada = await call('PUT', '/v1/perfil/clave-usuario', conClave.t, { clave: 'k7q2' });
ck('activa su clave de usuario', fijada.s === 200, fijada.txt);
const dC = await call('POST', '/v1/conversaciones/directa', extrano.t, { usernameDestino: conClave.user, clave: 'K7Q2' });
ck('abre con la clave', dC.s === 200, dC.txt);
r = await contexto(dC.b?.id, conClave.t);
ck('origen: conocia la clave', r.b?.origen === 'clave', r.txt);

// Compartiendo un grupo.
const delGrupo = await reg('ctxe');
const g = await call('POST', '/v1/conversaciones/grupo', tercero.t, { nombre: 'ctx ' + S, usernames: [yo.user, delGrupo.user], duracionMs: 0 });
ck('un grupo con los tres', g.s === 200, g.txt);
const dG = await call('POST', '/v1/conversaciones/directa', delGrupo.t, { usernameDestino: yo.user });
r = await contexto(dG.b?.id, yo.t);
ck('origen: comparten un grupo', r.b?.origen === 'grupo', r.txt);
r = await contexto(dG.b?.id, delGrupo.t);
ck('y a quien lo abrio, nada', r.b?.origen == null, r.txt);

// Reabrir el mismo chat con el enlace no reescribe como empezo.
const dE2 = await call('POST', '/v1/conversaciones/directa', delGrupo.t, { usernameDestino: yo.user, enlace: enlace.b.codigo });
r = await contexto(dE2.b?.id, yo.t);
ck('reabrir no cambia el origen', dE2.b?.id === dG.b?.id && r.b?.origen === 'grupo', r.txt);

console.log(`\n${ok} pasan, ${fail} fallan`);
process.exit(fail ? 1 : 0);
