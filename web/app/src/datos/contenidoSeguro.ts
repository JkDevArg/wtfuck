// Lo que se hace con el contenido de un sobre AJENO antes de dibujarlo.
//
// Espejo de `app/.../contenido/ContenidoSeguro.kt`, y por la misma razón: el
// servidor es un buzón tonto que no puede abrir los sobres, así que nadie más
// filtra lo que alguien armó a mano. Se recorta lo largo, se comprueba la forma
// de lo que afirma ser una identidad (el `@`) y se quitan los controles de
// dirección bidireccional de los campos cortos. El cuerpo de un mensaje no se
// toca: es lo que escribió una persona.
//
// Hay una diferencia con Kotlin que la web tiene que cubrir sola: allí un campo
// con el TIPO equivocado hace fallar al decodificar y el sobre se pinta como "no
// se pudo descifrar"; aquí `JSON.parse` acepta cualquier cosa. Por eso
// `normalizar*` comprueba los tipos y devuelve null si la carga no es lo que dice.
import {
  FORMA_USERNAME, TIPO_CONTACTO, TIPO_ENCUESTA, TIPO_EVENTO, TIPO_UBICACION, TIPO_UBICACION_VIVA, TopesConsulta,
  type Carga, type CargaContacto, type CargaEncuesta, type CargaEspecial, type CargaEvento, type CargaUbicacion,
  type CargaUbicacionViva, type LlamadaProgramada,
} from './protocolo';

// ---------------------------------------------------------------------------
//  Piezas
// ---------------------------------------------------------------------------

// Escapados a propósito: son invisibles, y en el fuente se verían comillas vacías.
const CONTROLES_DIRECCION = /[‪-‮⁦-⁩‎‏]/g;

/** Quita los controles explícitos de dirección (U+202E y compañía). No toca el árabe ni el hebreo. */
export function sinTrucosDeDireccion(t: string): string {
  return t.replace(CONTROLES_DIRECCION, '');
}

/** Recorta a `tope` y dice si recortó: esconder que se recortó es peor que recortar. */
export function recortado(t: string, tope: number): [string, boolean] {
  const limpio = sinTrucosDeDireccion(t);
  return limpio.length <= tope ? [limpio, false] : [limpio.slice(0, tope), true];
}

/** Si eso PODRÍA ser un username de aquí (no si existe). Decide si se pinta un `@`. */
export const pareceUsername = (s: string) => FORMA_USERNAME.test(s);

/** Las coordenadas como texto, o null si no son un punto de la Tierra. */
export function coordenadasLegibles(lat: number, lon: number): string | null {
  if (!Number.isFinite(lat) || !Number.isFinite(lon)) return null;
  if (lat < -90 || lat > 90 || lon < -180 || lon > 180) return null;
  // Seis decimales son ~11 cm: más que cualquier GPS de teléfono.
  return `${lat.toFixed(6)}, ${lon.toFixed(6)}`;
}

const RADIO_TIERRA_M = 6_371_000;

/** El margen de error, o null si el número no dice nada. */
export function margenLegible(precisionM: number): string | null {
  return Number.isInteger(precisionM) && precisionM >= 1 && precisionM <= RADIO_TIERRA_M ? `Margen de ${precisionM} m` : null;
}

/** Los índices de un voto que caen dentro de lo que se dibuja, sin repetir. */
export function votosDentroDe(indices: number[], cuantasOpciones: number): number[] {
  return [...new Set(indices.filter((i) => Number.isInteger(i) && i >= 0 && i < cuantasOpciones))];
}

/** 1 de enero de 2200: una fecha más allá no la escribió una persona. */
const TOPE_FECHA_MS = 7_258_118_400_000;
const fechaCreible = (ms: number) => Number.isFinite(ms) && ms >= 1 && ms <= TOPE_FECHA_MS;

/**
 * Los enlaces para abrir un punto en un mapa. NO se cargan solos: son enlaces
 * que la persona toca. Se arman aquí, después de validar, para que un `NaN`
 * no pueda terminar en una URL.
 */
function enlacesDe(lat: number, lon: number): { geo: string; osm: string } {
  return {
    geo: `geo:${lat},${lon}?q=${lat},${lon}`,
    osm: `https://www.openstreetmap.org/?mlat=${lat}&mlon=${lon}#map=16/${lat}/${lon}`,
  };
}

// ---------------------------------------------------------------------------
//  Tipos: lo que JSON.parse no comprueba y kotlinx sí
// ---------------------------------------------------------------------------

const esNum = (v: unknown): v is number => typeof v === 'number' && Number.isFinite(v);
const esEntero = (v: unknown): v is number => typeof v === 'number' && Number.isSafeInteger(v);
const texto = (v: unknown, defecto = ''): string | null => (v === undefined ? defecto : typeof v === 'string' ? v : null);
const bool = (v: unknown, defecto = false): boolean | null => (v === undefined ? defecto : typeof v === 'boolean' ? v : null);
const entero = (v: unknown, defecto = 0): number | null => (v === undefined ? defecto : esEntero(v) ? v : null);

/**
 * La carga especial con sus tipos comprobados y los valores por defecto de
 * Kotlin puestos, o null si no lo es. Igual que kotlinx, ignora lo que sobra.
 */
export function normalizarEspecial(c: Carga): CargaEspecial | null {
  const o = c as Record<string, unknown>;
  switch (c.type) {
    case TIPO_UBICACION: {
      const precisionM = entero(o.precisionM), etiqueta = texto(o.etiqueta), conMapa = bool(o.conMapa);
      if (!esNum(o.lat) || !esNum(o.lon) || precisionM === null || etiqueta === null || conMapa === null) return null;
      return { type: TIPO_UBICACION, lat: o.lat, lon: o.lon, precisionM, etiqueta, conMapa } satisfies CargaUbicacion;
    }
    case TIPO_UBICACION_VIVA: {
      const precisionM = entero(o.precisionM), secuencia = entero(o.secuencia), conMapa = bool(o.conMapa);
      if (typeof o.mensajeId !== 'string' || !esNum(o.lat) || !esNum(o.lon) || !esEntero(o.hasta)) return null;
      if (precisionM === null || secuencia === null || conMapa === null) return null;
      // `recibidaEn` y `estela` no viajan: se ponen al guardar, con este reloj.
      return {
        type: TIPO_UBICACION_VIVA, mensajeId: o.mensajeId, lat: o.lat, lon: o.lon, precisionM, hasta: o.hasta,
        secuencia, recibidaEn: 0, conMapa, estela: [],
      } satisfies CargaUbicacionViva;
    }
    case TIPO_CONTACTO: {
      const nombre = texto(o.nombre);
      if (typeof o.username !== 'string' || nombre === null) return null;
      return { type: TIPO_CONTACTO, username: o.username, nombre } satisfies CargaContacto;
    }
    case TIPO_ENCUESTA: {
      const multiple = bool(o.multiple), cierraEn = entero(o.cierraEn);
      if (typeof o.pregunta !== 'string' || !Array.isArray(o.opciones) || multiple === null || cierraEn === null) return null;
      if (!o.opciones.every((x) => typeof x === 'string')) return null;
      return { type: TIPO_ENCUESTA, pregunta: o.pregunta, opciones: o.opciones as string[], multiple, cierraEn } satisfies CargaEncuesta;
    }
    case TIPO_EVENTO: {
      const lugar = texto(o.lugar), nota = texto(o.nota);
      if (typeof o.titulo !== 'string' || !esEntero(o.cuandoMs) || lugar === null || nota === null) return null;
      return { type: TIPO_EVENTO, titulo: o.titulo, cuandoMs: o.cuandoMs, lugar, nota } satisfies CargaEvento;
    }
    default:
      return null;
  }
}

/** Los índices de un voto, o null si no es una lista de enteros. */
export function opcionesDeVoto(v: unknown): number[] | null {
  if (v === undefined) return [];
  if (!Array.isArray(v) || !v.every(esEntero)) return null;
  return v as number[];
}

// ---------------------------------------------------------------------------
//  Lo que se dibuja
// ---------------------------------------------------------------------------

export interface UbicacionSegura {
  etiqueta: string;
  etiquetaRecortada: boolean;
  /** null si no es un punto real: entonces no hay enlaces. */
  coordenadas: string | null;
  margen: string | null;
  geo: string | null;
  osm: string | null;
  /** Lo decide quien la manda: si acepta que su punto llegue a un servidor de mapas. */
  conMapa: boolean;
}

export function ubicacionSegura(u: CargaUbicacion): UbicacionSegura {
  const [etiqueta, etiquetaRecortada] = recortado(u.etiqueta, TopesConsulta.LARGO_LUGAR);
  const coordenadas = coordenadasLegibles(u.lat, u.lon);
  const e = coordenadas ? enlacesDe(u.lat, u.lon) : null;
  return { etiqueta, etiquetaRecortada, coordenadas, margen: margenLegible(u.precisionM), geo: e?.geo ?? null, osm: e?.osm ?? null, conMapa: u.conMapa };
}

export interface UbicacionVivaSegura {
  coordenadas: string | null;
  margen: string | null;
  geo: string | null;
  osm: string | null;
  /** Si todavía vale. Lo decide el RELOJ, no un aviso que pudo no llegar. */
  enVivo: boolean;
  /** Cuánto queda, en palabras. Vacío si terminó. */
  queda: string;
}

export function vivaSegura(u: CargaUbicacionViva, ahora = Date.now()): UbicacionVivaSegura {
  const coordenadas = coordenadasLegibles(u.lat, u.lon);
  const e = coordenadas ? enlacesDe(u.lat, u.lon) : null;
  const enVivo = u.hasta > ahora;
  return {
    coordenadas, margen: margenLegible(u.precisionM), geo: e?.geo ?? null, osm: e?.osm ?? null,
    enVivo, queda: enVivo ? restante(u.hasta - ahora) : '',
  };
}

/** Cuánto queda, redondeado hacia arriba y sin segundos. Igual que la app. */
export function restante(ms: number): string {
  if (ms <= 0) return '';
  const minutos = Math.floor((ms + 59_999) / 60_000);
  if (minutos < 60) return minutos === 1 ? 'queda 1 min' : `quedan ${minutos} min`;
  const horas = Math.floor(minutos / 60);
  const resto = minutos % 60;
  if (horas === 1 && resto === 0) return 'queda 1 h';
  if (horas === 1) return `queda 1 h ${resto} min`;
  if (resto === 0) return `quedan ${horas} h`;
  return `quedan ${horas} h ${resto} min`;
}

/** Hace cuánto, en palabras cortas. Por debajo del minuto, "hace un momento". */
export function haceCuanto(ms: number): string {
  const minutos = Math.floor(ms / 60_000);
  if (minutos < 1) return 'hace un momento';
  if (minutos === 1) return 'hace 1 min';
  if (minutos < 60) return `hace ${minutos} min`;
  if (minutos < 120) return 'hace 1 h';
  return `hace ${Math.floor(minutos / 60)} h`;
}

export interface ContactoSeguro {
  nombre: string;
  /** null si no tiene forma de username: no se pinta `@` ni se ofrece abrir el chat. */
  username: string | null;
}

export function contactoSeguro(c: CargaContacto): ContactoSeguro {
  const user = sinTrucosDeDireccion(c.username.trim());
  const [nombre] = recortado(c.nombre, TopesConsulta.LARGO_NOMBRE);
  const valido = pareceUsername(user);
  return { nombre: nombre.trim() ? nombre : valido ? user : 'Contacto', username: valido ? user : null };
}

export interface EncuestaSegura {
  pregunta: string;
  preguntaRecortada: boolean;
  opciones: string[];
  opcionesRecortadas: boolean;
  multiple: boolean;
  /** Cuándo cierra, o 0 si no cierra (o si la fecha no es creíble). */
  cierraEn: number;
}

export function encuestaSegura(e: CargaEncuesta): EncuestaSegura {
  const [pregunta, preguntaRecortada] = recortado(e.pregunta, TopesConsulta.LARGO_PREGUNTA);
  const opciones = e.opciones.slice(0, TopesConsulta.OPCIONES).map((o) => recortado(o, TopesConsulta.LARGO_OPCION)[0]);
  return {
    pregunta, preguntaRecortada, opciones, opcionesRecortadas: e.opciones.length > opciones.length,
    multiple: e.multiple, cierraEn: fechaCreible(e.cierraEn) ? e.cierraEn : 0,
  };
}

export interface EventoSeguro {
  titulo: string;
  lugar: string;
  nota: string;
  notaRecortada: boolean;
  /** null si la fecha no se puede creer. */
  cuandoMs: number | null;
}

export function eventoSeguro(ev: CargaEvento): EventoSeguro {
  const [nota, notaRecortada] = recortado(ev.nota, TopesConsulta.LARGO_NOTA);
  return {
    titulo: recortado(ev.titulo, TopesConsulta.LARGO_TITULO)[0],
    lugar: recortado(ev.lugar, TopesConsulta.LARGO_LUGAR)[0],
    nota, notaRecortada,
    cuandoMs: fechaCreible(ev.cuandoMs) ? ev.cuandoMs : null,
  };
}

/** Las tres respuestas de un evento. El orden es el índice del voto. */
export const RESPUESTAS_EVENTO = ['Voy', 'Quizás', 'No voy'] as const;

// ---------------------------------------------------------------------------
//  Recuento (ContenidoEspecial.kt: contarVotos, cuantosVotaron)
// ---------------------------------------------------------------------------

/** El último voto de cada persona. Vacío = lo retiró. */
export interface VotoGuardado { consultaId: string; votante: string; opciones: number[]; creadoEn: number }

/** Cuántos votos tiene cada opción. Los índices fuera de rango no cuentan. */
export function contarVotos(votos: VotoGuardado[], cuantasOpciones: number): number[] {
  const cuenta = new Array<number>(cuantasOpciones).fill(0);
  for (const v of votos) for (const i of votosDentroDe(v.opciones, cuantasOpciones)) cuenta[i]++;
  return cuenta;
}

/** Cuánta gente votó. No es la suma: en una de varias respuestas se eligen varias. */
export const cuantosVotaron = (votos: VotoGuardado[]) => votos.filter((v) => v.opciones.length > 0).length;

/**
 * El voto nuevo tras tocar la opción `i`, como en la app: en una de una
 * respuesta, elegir reemplaza y volver a tocar la elegida la desmarca; en una
 * de varias, alterna. Quedarse sin ninguna es retirar el voto.
 */
export function votoTrasTocar(mio: number[], i: number, multiple: boolean): number[] {
  if (!multiple) return mio.includes(i) ? [] : [i];
  return mio.includes(i) ? mio.filter((x) => x !== i) : [...mio, i].sort((a, b) => a - b);
}

// ---------------------------------------------------------------------------
//  Llamada programada (LlamadasProgramadas.kt)
// ---------------------------------------------------------------------------

export const LLAMADA_ANTES_MS = 10 * 60_000;
export const LLAMADA_DESPUES_MS = 2 * 60 * 60_000;
const MAX_TITULO_LLAMADA = 80;
/** Hasta 2100: una fecha más lejana es un sobre armado a mano. */
const TOPE_FECHA_LLAMADA = 4_102_444_800_000;

/**
 * Una línea, sin caracteres de control ni de formato (salvo el ZWJ de los
 * emojis compuestos), espacios colapsados y `max` caracteres contados por
 * código. Igual que `EtiquetasMiembro.limpiar`.
 */
export function limpiarLinea(s: string, max: number): string {
  const sinControl = s.replace(/[\p{Cc}\p{Cf}\p{Zl}\p{Zp}]/gu, (c) => (c === '‍' ? c : ' '));
  // \s de Java (por defecto) es solo ASCII: el mismo conjunto aquí.
  const colapsada = sinControl.trim().replace(/[ \t\n\x0B\f\r]+/g, ' ');
  const cps = Array.from(colapsada);
  return cps.length <= max ? colapsada : cps.slice(0, max).join('').trimEnd();
}

/** La llamada de un mensaje lista para dibujar, o null si la fecha es imposible. */
export function llamadaSegura(lp: LlamadaProgramada | null | undefined): LlamadaProgramada | null {
  if (!lp || typeof lp !== 'object' || !esEntero(lp.cuandoMs) || lp.cuandoMs < 1 || lp.cuandoMs > TOPE_FECHA_LLAMADA) return null;
  const titulo = typeof lp.titulo === 'string' ? limpiarLinea(lp.titulo, MAX_TITULO_LLAMADA) : '';
  return { titulo: titulo.trim() ? titulo : 'Llamada', cuandoMs: lp.cuandoMs, conVideo: lp.conVideo === true };
}

/** Si ahora se ofrece llamar: desde 10 min antes hasta 2 h después. */
export const llamadaAbierta = (cuando: number, ahora: number) => ahora >= cuando - LLAMADA_ANTES_MS && ahora <= cuando + LLAMADA_DESPUES_MS;
export const llamadaPasada = (cuando: number, ahora: number) => ahora > cuando + LLAMADA_DESPUES_MS;

export function rotuloLlamada(conVideo: boolean, pasada: boolean): string {
  const que = conVideo ? 'Videollamada' : 'Llamada';
  return pasada ? `${que} programada · pasó` : `${que} programada`;
}

// ---------------------------------------------------------------------------
//  Una línea para la lista de chats (Repositorio.resumenDe)
// ---------------------------------------------------------------------------

const LARGO_RESUMEN = 120;

/** El resumen de una carga especial, pasado por las mismas reglas que la burbuja. */
export function resumenEspecial(c: CargaEspecial): string {
  switch (c.type) {
    case TIPO_UBICACION: return ubicacionSegura(c).etiqueta.trim() || 'Ubicación';
    case TIPO_UBICACION_VIVA: return 'Ubicación en tiempo real';
    case TIPO_CONTACTO: {
      const s = contactoSeguro(c);
      return s.username ? `Contacto: @${s.username}` : `Contacto: ${s.nombre}`;
    }
    case TIPO_ENCUESTA: return `Encuesta: ${encuestaSegura(c).pregunta}`.slice(0, LARGO_RESUMEN);
    case TIPO_EVENTO: return `Evento: ${eventoSeguro(c).titulo}`.slice(0, LARGO_RESUMEN);
  }
}
