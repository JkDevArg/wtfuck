/**
 * Tarjeta de contexto y alerta de estafas: espejo de `TarjetaContexto` y
 * `AlertaEstafa` de la app (app/.../datos/ContextoDesconocido.kt y
 * AlertaEstafa.kt). Mismas reglas, mismos textos.
 *
 * Todo se calcula en el navegador con lo que ya tiene: los grupos en los que
 * estás, tus contactos y los textos que ya descifró para mostrártelos. Nada de
 * esto sale de aquí. Lo único que viene del servidor es el tramo de antigüedad
 * de la cuenta (`GET /v1/conversaciones/{id}/contexto`), porque la fecha de
 * alta solo la tiene él, y solo de quien ya te escribió en ese chat.
 */

/** Un contacto, reducido a lo que se compara. */
export interface ContactoBasico {
  username: string;
  /** Como lo agendaste; vacío si no le pusiste nombre. */
  alias?: string;
  /** Su nombre público. */
  nombreMostrado?: string;
}

/** Un grupo en el que sigo, reducido a lo que la tarjeta necesita. */
export interface GrupoBasico {
  nombre: string;
  participantes: string[];
}

export type Nivel = 'normal' | 'cuidado' | 'alerta';

/** Tramos de antigüedad del protocolo (`Antiguedad` en protocol/Api.kt). */
export const Antiguedad = { DIAS: 'dias', SEMANAS: 'semanas', MESES: 'meses', ANIOS: 'anios' } as const;

/** Cómo llegó a ti (`OrigenDirecta` del protocolo), comprobado por el servidor. */
export function textoOrigen(origen: string | null | undefined): string | null {
  switch (origen) {
    case 'enlace': return 'Te escribió con tu enlace o tu QR de contacto.';
    case 'clave': return 'Conocía tu clave de usuario.';
    case 'grupo': return 'Te encontró por un grupo que comparten.';
    case 'usuario': return 'Llegó con tu @usuario: lo buscó o alguien se lo pasó.';
    default: return null;
  }
}

/** Si mostrar la tarjeta: chat directo con alguien que no está en tus contactos y a quien nunca le escribiste. */
export function mostrarTarjeta(esDirecta: boolean, esContacto: boolean, leEscribiAlgunaVez: boolean): boolean {
  return esDirecta && !esContacto && !leEscribiAlgunaVez;
}

/** Nombres de los grupos que compartimos, ordenados. Solo grupos en los que sigo. */
export function gruposEnComun(username: string, grupos: GrupoBasico[]): string[] {
  const u = username.toLowerCase();
  return grupos
    .filter((g) => g.participantes.some((p) => p.trim().toLowerCase() === u))
    .map((g) => g.nombre)
    .sort((a, b) => a.toLowerCase().localeCompare(b.toLowerCase()));
}

export function textoGrupos(grupos: string[]): string {
  if (grupos.length === 0) return 'No tienen grupos en común.';
  if (grupos.length === 1) return `Grupo en común: ${grupos[0]}.`;
  const vistos = grupos.slice(0, 3);
  const resto = grupos.length - vistos.length;
  if (resto > 0) return `Grupos en común: ${vistos.join(', ')} y ${resto} más.`;
  return `Grupos en común: ${vistos.slice(0, -1).join(', ')} y ${vistos[vistos.length - 1]}.`;
}

/**
 * La línea de antigüedad, o null si no hay dato. Una cuenta de esta semana es
 * la señal fuerte: las cuentas de estafa se abren y se tiran.
 */
export function textoAntiguedad(tramo: string | null | undefined): { texto: string; nivel: Nivel } | null {
  switch (tramo) {
    case Antiguedad.DIAS: return { texto: 'Su cuenta se creó esta semana.', nivel: 'alerta' };
    case Antiguedad.SEMANAS: return { texto: 'Su cuenta tiene menos de un mes.', nivel: 'cuidado' };
    case Antiguedad.MESES: return { texto: 'Su cuenta tiene menos de un año.', nivel: 'normal' };
    case Antiguedad.ANIOS: return { texto: 'Su cuenta tiene más de un año.', nivel: 'normal' };
    default: return null;
  }
}

function sinTildes(s: string): string {
  return s.toLowerCase().normalize('NFD').replace(/\p{Mn}+/gu, '');
}

const LEET: Record<string, string> = {
  '0': 'o', '1': 'l', '!': 'l', '|': 'l', i: 'l', '3': 'e', '4': 'a', '@': 'a', '5': 's', $: 's', '7': 't',
};

/**
 * Un nombre como lo lee una persona con prisa: sin mayúsculas, tildes,
 * espacios ni signos, con los números que imitan letras cambiados por esas
 * letras ("j0aqu1n"). "rn" se lee "m".
 */
export function normalizarNombre(s: string): string {
  const letras = [...sinTildes(s)].map((ch) => LEET[ch] ?? ch).join('');
  return letras.replace(/rn/g, 'm').replace(/[^\p{L}\p{N}]/gu, '');
}

/** Si dos textos están a lo sumo a un cambio (poner, quitar o cambiar). */
function distanciaHastaUno(a: string, b: string): boolean {
  if (Math.abs(a.length - b.length) > 1) return false;
  let i = 0;
  let j = 0;
  let cambios = 0;
  while (i < a.length && j < b.length) {
    if (a[i] === b[j]) { i++; j++; continue; }
    if (++cambios > 1) return false;
    if (a.length > b.length) i++;
    else if (a.length < b.length) j++;
    else { i++; j++; }
  }
  cambios += (a.length - i) + (b.length - j);
  return cambios <= 1;
}

/** Iguales, o a un cambio cuando los dos son lo bastante largos ("ana"/"ama" son dos personas). */
export function seConfunden(a: string, b: string): boolean {
  if (a === b) return true;
  if (Math.min(a.length, b.length) < 5) return false;
  return distanciaHastaUno(a, b);
}

/** El primer contacto cuyo nombre o usuario se confunde con los de esta persona, sin ser ella. */
export function contactoParecido(username: string, nombreMostrado: string, contactos: ContactoBasico[]): ContactoBasico | null {
  const u = username.toLowerCase();
  const suyos = [...new Set([username, nombreMostrado].map(normalizarNombre).filter((x) => x.length >= 3))];
  if (suyos.length === 0) return null;
  for (const c of contactos) {
    if (c.username.toLowerCase() === u) continue;
    const deContacto = [c.username, c.alias ?? '', c.nombreMostrado ?? ''].map(normalizarNombre).filter((x) => x.length >= 3);
    if (suyos.some((s) => deContacto.some((k) => seConfunden(s, k)))) return c;
  }
  return null;
}

// ---------------------------------------------------------------------------
//  Alerta de estafas
// ---------------------------------------------------------------------------

export type Motivo = 'CODIGO' | 'CAMBIO_CUENTA' | 'DINERO' | 'INVERSION' | 'ENLACE_URGENTE' | 'SOPORTE' | 'REMOTO';

/** En orden de gravedad: así salen de `revisarEstafa`. */
export const MOTIVOS: Record<Motivo, string> = {
  CODIGO: 'Te pide un código de verificación. Nadie legítimo te lo pide: sirve para robarte la cuenta.',
  CAMBIO_CUENTA: 'Dice ser alguien conocido que cambió de número o de cuenta.',
  DINERO: 'Te pide dinero, un pago o datos de tu banco o tarjeta.',
  INVERSION: 'Te ofrece una inversión o ganancias fáciles.',
  ENLACE_URGENTE: 'Trae un enlace con prisa, amenaza o premio.',
  SOPORTE: 'Dice ser soporte o administración. wtfuck no te escribe por chat para pedirte datos.',
  REMOTO: 'Te pide instalar algo o compartir tu pantalla.',
};

/** Cuántos mensajes recientes se miran. Un chat con un desconocido es corto. */
export const MAXIMO_MENSAJES = 50;

const PIDE = '(pasa|pasame|manda|mandame|envia|enviame|reenvia|reenviame|dime|dame|comparte|compartime|dicta|dictame|escribe|escribeme)';
const COD = '(codigo|otp|pin|token)';

const REGLAS: [Motivo, RegExp[]][] = [
  ['CODIGO', [
    new RegExp(`\\b${PIDE}\\w*\\b.{0,30}\\b${COD}\\b`),
    new RegExp(`\\b${COD}\\b.{0,40}\\b(te (llego|llega|acaba de llegar|llegara|va a llegar)|que te (enviaron|mandaron|enviamos|mandamos)|por sms|de (6|seis) digitos)`),
    /\b(6|seis) digitos\b/,
    /\bcodigo de (verificacion|seguridad|acceso|confirmacion|vinculacion)\b/,
    /\b(captura|pantallazo|screenshot)\b.{0,30}\b(qr|codigo)\b/,
    /\bfoto\b.{0,20}\bqr\b/,
  ]],
  ['CAMBIO_CUENTA', [
    /\bcambie de (numero|cuenta|celular|telefono|chip|cel)\b/,
    /\b(es|este es) mi (nuevo numero|nueva cuenta|numero nuevo|cuenta nueva)\b/,
    /\bperdi mi (celular|telefono|cel|cuenta|chip)\b/,
    /\bmi otra cuenta\b/,
  ]],
  ['DINERO', [
    /\b(yape|yapea|yapeame|yapear|plin|plinea|plineame)\b/,
    /\b(transferencia|transfiere|transfiereme|transferir|deposita|depositame|depositar|deposito)\b/,
    /\b(prestame|prestamo|me prestas)\b/,
    /\b(cuenta bancaria|numero de (cuenta|tarjeta)|cvv|tarjeta de (credito|debito)|clave de tu tarjeta)\b/,
    /\b(adelanto|comision|cuota) para (liberar|recibir|cobrar)\b/,
  ]],
  ['INVERSION', [
    /\b(invierte|invertir|inversion|inversiones)\b/,
    /\b(rentabilidad|ingresos? pasivos?|ganancias? (diarias|seguras|garantizadas))\b/,
    /\b(bitcoin|btc|cripto\w*|usdt|forex|trading|binance)\b/,
    /\b(duplica|triplica|multiplica)\w* (tu|su) (dinero|plata|inversion)\b/,
  ]],
  ['SOPORTE', [
    /\b(soporte tecnico|equipo de soporte|soporte de wtfuck|equipo de wtfuck|wtfuck oficial|administracion de wtfuck|servicio al cliente|atencion al cliente)\b/,
    /\b(soy|somos) (del|de|el) (equipo de )?(soporte|administrador|moderacion|moderador)\b/,
  ]],
  ['REMOTO', [
    /\b(anydesk|teamviewer|rustdesk|quicksupport|airdroid)\b/,
    /\.apk\b/,
    /\b(instala|descarga|baja)\w* (esta|la|una|este) (app|aplicacion|programa)\b/,
    /\bcompart\w* (tu |la )?pantalla\b/,
  ]],
];

const ENLACE = /(https?:\/\/|www\.|\b[a-z0-9-]+\.(com|pe|net|org|xyz|top|link|info|site|online|app|ly|io|me|click|shop)\b)/;
const URGENCIA = new RegExp(
  '\\b(urgente|ahora mismo|de inmediato|inmediatamente|ultimo aviso|bloquead\\w*|suspendid\\w*|desactivad\\w*|' +
    'vence hoy|expira|24 horas|verifica tu cuenta|confirma tus datos|actualiza tus datos|has ganado|ganaste|premio|sorteo)\\b',
);

const ORDEN = Object.keys(MOTIVOS) as Motivo[];

/** Los motivos que aparecen en estos textos, sin repetir y de más a menos grave. */
export function revisarEstafa(textos: string[]): Motivo[] {
  const encontrados = new Set<Motivo>();
  for (const t of textos.slice(-MAXIMO_MENSAJES)) {
    const n = sinTildes(t);
    if (!n.trim()) continue;
    for (const [motivo, rs] of REGLAS) {
      if (!encontrados.has(motivo) && rs.some((r) => r.test(n))) encontrados.add(motivo);
    }
    // El enlace solo no es nada; con prisa, amenaza o premio en el MISMO mensaje, sí.
    if (ENLACE.test(n) && URGENCIA.test(n)) encontrados.add('ENLACE_URGENTE');
  }
  return ORDEN.filter((m) => encontrados.has(m));
}

// ---------------------------------------------------------------------------
//  Ajustes de este navegador
// ---------------------------------------------------------------------------

const CLAVE_ALERTA = 'wtfuck-alerta-estafas';
const CLAVE_CONFIANZA = 'wtfuck-chats-de-confianza';

/** Avisar de posibles estafas. Viene encendido: no cuesta privacidad. */
export function alertaEstafasActiva(): boolean {
  try { return localStorage.getItem(CLAVE_ALERTA) !== '0'; } catch { return true; }
}

export function fijarAlertaEstafas(si: boolean): void {
  try { localStorage.setItem(CLAVE_ALERTA, si ? '1' : '0'); } catch { /* sin almacenamiento: queda como estaba */ }
}

function chatsDeConfianza(): Set<string> {
  try { return new Set(JSON.parse(localStorage.getItem(CLAVE_CONFIANZA) ?? '[]') as string[]); } catch { return new Set(); }
}

export function esDeConfianza(conversacionId: string): boolean {
  return chatsDeConfianza().has(conversacionId);
}

export function marcarDeConfianza(conversacionId: string): void {
  const s = chatsDeConfianza();
  s.add(conversacionId);
  try { localStorage.setItem(CLAVE_CONFIANZA, JSON.stringify([...s])); } catch { /* idem */ }
}
