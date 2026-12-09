// Antiguedad de la cuenta en la tarjeta de contexto (GET /v1/conversaciones/{id}/contexto).
//
// Lo que se comprueba:
//
//  1. SIN ORACULO. Abrirle un chat a alguien no alcanza para saber nada de su
//     cuenta: el tramo solo aparece si el OTRO escribio en ese chat.
//  2. Solo participantes: un tercero no lo puede pedir.
//  3. Solo un tramo grueso, nunca la fecha: la respuesta no trae nada mas.
//  4. Que los tramos salgan bien (dias, semanas, meses, años).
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
ck('solo el tramo, sin fechas', r.s === 200 && Object.keys(r.b ?? {}).join() === 'antiguedad', r.txt);
r = await contexto(conv, extrano.t);
ck('el extraño sigue sin saber nada de mi (yo no escribi)', r.b?.antiguedad == null, r.txt);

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

console.log(`\n${ok} pasan, ${fail} fallan`);
process.exit(fail ? 1 : 0);
