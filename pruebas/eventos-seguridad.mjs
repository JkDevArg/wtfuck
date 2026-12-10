// Eventos de seguridad: que lo que el servidor anota llegue de verdad a
// "lo que le paso a mi cuenta" (GET /v1/moderacion/mis-eventos).
//
// Por que existe esta suite: `evento_seguridad.tipo` tiene una lista CERRADA
// (`tipo_evento_seguridad_valido`) y `Seguridad.anotar` corre dentro de un
// savepoint que se traga el error. Un tipo nuevo que nadie agrego a la lista no
// rompe nada visible: la insercion falla, el log dice "No se pudo anotar el
// evento ..." y el dueno de la cuenta nunca se entera. Paso con la V43
// (recuperacion), con la V63 (clave de usuario) y con "consola_emitida", que
// estuvo perdido desde L.8 hasta la V65.
//
// Lo que se comprueba, en orden de importancia:
//
//  1. QUE NO VUELVA A PASAR. Se leen del codigo fuente del servidor los tipos
//     que se le pasan a `Seguridad.anotar(...)` y se comparan con la
//     restriccion viva en la base. Un tipo nuevo sin migracion falla AQUI, en
//     la regresion, y no en silencio en produccion.
//  2. Que emitir una consola de administracion aparezca en mis-eventos: es un
//     acceso administrativo emitido con tu cuenta, y el propio `Consola.emitir`
//     dice que "no puede ser silencioso".
//  3. Que activar el 2FA tambien aparezca. Ese nunca se perdio -se anota como
//     "ingreso" con {"accion":"totp_activado"}- pero se fija aqui para que un
//     cambio a un tipo propio no se lleve el evento sin que nadie lo note.
//
// Necesita docker (`wtfuck_db`) para leer la restriccion, hacer staff a la
// cuenta y vaciar el cupo de altas por red. `WTFUCK_DB_NOMBRE` cambia la base
// (por defecto `wtfuck`).
import { execSync } from 'node:child_process';
import { createHmac } from 'node:crypto';
import { readFileSync, readdirSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const BASE = process.env.WTFUCK_BASE ?? 'http://localhost:8300';
const DB = process.env.WTFUCK_DB_NOMBRE ?? 'wtfuck';
const S = Math.random().toString(36).slice(2, 7);
let ok = 0, fail = 0;
const ck = (n, c, x = '') => { c ? (ok++, console.log('  PASA  ' + n)) : (fail++, console.log('  FALLA ' + n + '  ' + x)); };
const b64 = (s) => Buffer.from(s).toString('base64');

const psql = (q) => execSync(
  `docker exec wtfuck_db psql -U wtfuck -d ${DB} -q -At -c "${q}"`,
  { stdio: ['ignore', 'pipe', 'pipe'] },
).toString().trim();

// ------------------------------------------------------------------
//  1. Los tipos del codigo contra la restriccion de la base
// ------------------------------------------------------------------

const FUENTES = join(dirname(fileURLToPath(import.meta.url)),
  '..', 'server', 'src', 'main', 'kotlin', 'com', 'wtfuck', 'server');

/**
 * Los argumentos de nivel superior de la llamada que empieza en `desde` (justo
 * despues del parentesis que abre). Respeta parentesis anidados y cadenas, para
 * que `if (req.nivel > 0) "a" else "b"` o un `detalle = """{...}"""` con comas
 * no partan mal la lista.
 */
function argumentos(texto, desde) {
  const args = [];
  let prof = 0, actual = '', i = desde;
  while (i < texto.length) {
    // Cadenas: triples primero, para no confundir `"""` con tres vacias.
    if (texto.startsWith('"""', i)) {
      const fin = texto.indexOf('"""', i + 3);
      actual += texto.slice(i, fin + 3); i = fin + 3; continue;
    }
    const ch = texto[i];
    if (ch === '"') {
      let j = i + 1;
      while (texto[j] !== '"') j += texto[j] === '\\' ? 2 : 1;
      actual += texto.slice(i, j + 1); i = j + 1; continue;
    }
    // Comentarios de linea dentro de la llamada (los hay, ver Dispositivos.kt).
    if (texto.startsWith('//', i)) { i = texto.indexOf('\n', i); continue; }
    if (ch === '(') prof++;
    if (ch === ')') {
      if (prof === 0) { args.push(actual.trim()); return args; }
      prof--;
    }
    if (ch === ',' && prof === 0) { args.push(actual.trim()); actual = ''; i++; continue; }
    actual += ch; i++;
  }
  throw new Error('llamada sin cerrar');
}

const tiposDelCodigo = new Map(); // tipo -> primer sitio donde se escribe
const ilegibles = [];
for (const archivo of readdirSync(FUENTES).filter((f) => f.endsWith('.kt'))) {
  const texto = readFileSync(join(FUENTES, archivo), 'utf8');
  for (const m of texto.matchAll(/Seguridad\.anotar\(/g)) {
    const linea = texto.slice(0, m.index).split('\n').length;
    const sitio = `${archivo}:${linea}`;
    // anotar(c, usuarioId, tipo, ...): el tipo es el TERCER argumento
    // posicional. Si un dia llega en una variable, no hay como leerlo desde
    // aqui: se marca como ilegible y la suite falla, para que alguien decida
    // a mano en vez de que el chequeo se quede ciego sin avisar.
    const tercero = argumentos(texto, m.index + m[0].length)[2] ?? '';
    const literales = [...tercero.matchAll(/"([a-z_]+)"/g)].map((x) => x[1]);
    if (literales.length === 0) ilegibles.push(`${sitio} -> ${tercero}`);
    for (const t of literales) if (!tiposDelCodigo.has(t)) tiposDelCodigo.set(t, sitio);
  }
}

console.log('\n=== los tipos que escribe el servidor caben en la restriccion ===');
ck('se encontraron llamadas a Seguridad.anotar en el codigo',
   tiposDelCodigo.size >= 15, String(tiposDelCodigo.size));
ck('todas las llamadas traen el tipo como literal legible',
   ilegibles.length === 0, ilegibles.join(' | '));

// pg_get_constraintdef devuelve
//   CHECK ((tipo = ANY (ARRAY['registro'::text, 'ingreso'::text, ...])))
const def = psql(
  "SELECT pg_get_constraintdef(oid) FROM pg_constraint WHERE conname = 'tipo_evento_seguridad_valido'",
);
const permitidos = new Set([...def.matchAll(/'([a-z_]+)'/g)].map((x) => x[1]));
ck('la restriccion existe y se pudo leer', permitidos.size > 0, def.slice(0, 120));

const fuera = [...tiposDelCodigo].filter(([t]) => !permitidos.has(t)).map(([t, s]) => `${t} (${s})`);
ck('ningun tipo del codigo queda fuera de la lista (si falla: migracion nueva que la reconstruya)',
   fuera.length === 0, fuera.join(', '));
ck('en particular consola_emitida (V65)', permitidos.has('consola_emitida'));

// ------------------------------------------------------------------
//  2 y 3. De punta a punta, por la API
// ------------------------------------------------------------------

async function reg(u) {
  // Una sola alta, pero puede tocarle el cupo de la red ya gastado por otra
  // suite del mismo dia: se vacia antes, como hace `correr.mjs` al empezar.
  psql("DELETE FROM contador_red WHERE accion = 'registro'");
  const r = await fetch(BASE + '/v1/registro', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      username: u + S, password: 'clave-larga-123', etiquetaDispositivo: 't',
      identidadPub: b64('k' + u), hardwareHash: b64('HW-es-' + u + S), hardwareNivel: 'SOFTWARE_DEV',
    }),
  });
  const j = await r.json();
  if (!j.token) throw new Error('No se pudo registrar ' + u + ': ' + JSON.stringify(j));
  return { t: j.token, id: j.usuarioId, user: u + S };
}
const call = async (m, ruta, t, body) => {
  const r = await fetch(BASE + ruta, {
    method: m,
    headers: { Authorization: 'Bearer ' + t, 'Content-Type': 'application/json' },
    body: body ? JSON.stringify(body) : undefined,
  });
  const txt = await r.text();
  let b = null;
  try { b = txt ? JSON.parse(txt) : null; } catch { b = txt; }
  return { s: r.status, b };
};
const misEventos = async (t) => {
  const r = await call('GET', '/v1/moderacion/mis-eventos', t);
  return { s: r.s, eventos: r.b?.eventos ?? [] };
};

const staff = await reg('es');
// La consola exige ser moderador (50). La raiz de confianza es el telefono de
// un staff, asi que se siembra directo en la base, como en `l8.mjs`.
psql(`UPDATE usuario SET staff_nivel = 50 WHERE username = '${staff.user}'`);

console.log('\n=== emitir una consola queda en lo que le paso a mi cuenta ===');
let r = await call('POST', '/v1/panel/consola', staff.t, { password: 'clave-larga-123', etiqueta: 'prueba' });
ck('el staff emite la consola', r.s === 200 && !!r.b?.token, String(r.s) + JSON.stringify(r.b).slice(0, 100));

let ev = await misEventos(staff.t);
ck('mis-eventos responde', ev.s === 200, String(ev.s));
ck('y trae consola_emitida', ev.eventos.some((e) => e.tipo === 'consola_emitida'),
   JSON.stringify(ev.eventos.map((e) => e.tipo)));

// Un intento con la contrasena mal no emite nada, asi que tampoco anota: el
// evento es "se abrio una consola", no "alguien lo intento".
const antes = ev.eventos.filter((e) => e.tipo === 'consola_emitida').length;
r = await call('POST', '/v1/panel/consola', staff.t, { password: 'equivocada-123' });
ck('con la contrasena mal no se emite', r.s === 403, String(r.s));
ev = await misEventos(staff.t);
ck('y no suma otro consola_emitida',
   ev.eventos.filter((e) => e.tipo === 'consola_emitida').length === antes);

console.log('\n=== activar el 2FA tambien queda (como ingreso/totp_activado) ===');
r = await call('POST', '/v1/cuenta/totp', staff.t);
ck('se genera el secreto', r.s === 200 && !!r.b?.secretoBase32, String(r.s));

// TOTP del lado del cliente, el mismo que usa `identidad.mjs`.
const base32 = (s) => {
  const ABC = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
  let bits = 0, val = 0;
  const out = [];
  for (const ch of s.toUpperCase().replace(/=/g, '')) {
    val = (val << 5) | ABC.indexOf(ch);
    bits += 5;
    if (bits >= 8) { out.push((val >>> (bits - 8)) & 0xff); bits -= 8; }
  }
  return Buffer.from(out);
};
const totp = (secreto, t = Date.now()) => {
  const msg = Buffer.alloc(8);
  msg.writeBigUInt64BE(BigInt(Math.floor(t / 1000 / 30)));
  const h = createHmac('sha1', base32(secreto)).update(msg).digest();
  const off = h[h.length - 1] & 0x0f;
  const bin = ((h[off] & 0x7f) << 24) | (h[off + 1] << 16) | (h[off + 2] << 8) | h[off + 3];
  return String(bin % 1000000).padStart(6, '0');
};

r = await call('POST', '/v1/cuenta/totp/confirmar', staff.t, { codigo: totp(r.b.secretoBase32) });
ck('el codigo correcto lo activa', r.s === 200, String(r.s));

ev = await misEventos(staff.t);
const delTotp = ev.eventos.find((e) => {
  try { return e.tipo === 'ingreso' && JSON.parse(e.detalle || '{}').accion === 'totp_activado'; } catch { return false; }
});
ck('mis-eventos trae el ingreso con accion totp_activado', !!delTotp,
   JSON.stringify(ev.eventos.map((e) => [e.tipo, e.detalle])).slice(0, 300));

console.log(`\n=== ${ok} pasan, ${fail} fallan ===`);
process.exit(fail ? 1 : 0);
