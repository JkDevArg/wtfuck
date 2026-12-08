// El contrato con el servidor y con los demás aparatos, en TypeScript.
//
// La fuente de verdad es `protocol/` (Kotlin). Lo que está aquí tiene que
// producir y leer EXACTAMENTE los mismos JSON: las pruebas de oro de
// protocolo.test.ts los comparan con lo que genera Kotlin.

// ---------------------------------------------------------------------------
//  Cargas: lo que viaja cifrado de punta a punta
// ---------------------------------------------------------------------------

/**
 * kotlinx.serialization pone en `type` el nombre COMPLETO de la clase (las
 * subclases de `Carga` no tienen @SerialName), y escribe los null porque la
 * app usa `encodeDefaults = true`.
 */
export const TIPO_TEXTO = 'com.wtfuck.protocol.Carga.Texto';
export const TIPO_CON_CLAVE = 'com.wtfuck.protocol.Carga.ConClaveGrupo';
export const TIPO_HISTORIAL = 'com.wtfuck.protocol.Carga.Historial';
export const TIPO_EDICION = 'com.wtfuck.protocol.Carga.Edicion';
export const TIPO_HISTORIA = 'com.wtfuck.protocol.Carga.Historia';
/** El único con @SerialName propio en el contrato (Adjuntos.kt). */
export const TIPO_ADJUNTO = 'adjunto';

/** Un botón de menú que un bot adjunta a un texto (protocol/Sobre.kt: Boton). */
export interface Boton {
  etiqueta: string;
  valor: string;
}

/** La historia (estado) que un mensaje responde (protocol/Sobre.kt: CitaHistoria). */
export interface CitaHistoria {
  historiaId: string;
  clase: string;
  /** Un trozo del texto, o el pie si era foto. */
  previa: string;
  /** Miniatura JPEG en base64, si la historia era foto o video. */
  miniatura: string;
}

export interface CargaTexto {
  type: typeof TIPO_TEXTO;
  cuerpo: string;
  respondeA: string | null;
  respondeTexto: string | null;
  respondeAutor: string | null;
  reenviadoDe: string | null;
  historia: CitaHistoria | null;
  silencioso: boolean;
  previa: unknown;
  baliza: string | null;
  /** Menú de botones de un bot. Al tocar uno se envía su `valor`. */
  botones?: Boton[] | null;
  // Los cuatro que siguen son `@EncodeDefault(NEVER)` en Kotlin: si valen null
  // NO se escriben. Por eso son opcionales y `texto()` no los pone: un texto
  // común sale byte a byte igual que antes.
  /** Privacidad avanzada del chat: true la activa, false la quita. */
  privacidadAvanzada?: boolean | null;
  /** La etiqueta de quien escribe en un grupo. La web no la usa. */
  etiquetaMiembro?: string | null;
  /** Una llamada programada: el cuerpo la dice en palabras. */
  llamadaProgramada?: LlamadaProgramada | null;
  /** "¿Me compartes tu ubicación?" con botón para contestar. */
  pedidoUbicacion?: PedidoUbicacion | null;
}

/** protocol/Llamadas.kt: LlamadaProgramada. Solo datos para dibujar una tarjeta. */
export interface LlamadaProgramada {
  titulo: string;
  /** Epoch ms de cuando empieza. */
  cuandoMs: number;
  conVideo: boolean;
}

/**
 * protocol/Sobre.kt: PedidoUbicacion. `contestadoEn` NO viaja: lo escribe
 * quien recibe al contestar, y si llega con algo se pisa con 0 al guardar.
 */
export interface PedidoUbicacion {
  contestadoEn: number;
}

export interface MensajeHistorico {
  id: string;
  autor: string;
  esMio: boolean;
  texto: string;
  creadoEn: number;
}

export interface CargaHistorial {
  type: typeof TIPO_HISTORIAL;
  conversacionId: string;
  mensajes: MensajeHistorico[];
  hayMas: boolean;
}

export interface CargaEdicion {
  type: typeof TIPO_EDICION;
  mensajeId: string;
  textoNuevo: string;
}

/** `CargaAdjunto` (protocol/Adjuntos.kt), en el mismo orden de campos. */
export interface CargaAdjunto {
  type: typeof TIPO_ADJUNTO;
  adjuntoId: string;
  clase: string;
  clave: string;
  nonce: string;
  mime: string;
  nombre: string;
  /** Tamaño EN CLARO. */
  bytes: number;
  ancho: number;
  alto: number;
  duracionMs: number;
  onda: string;
  pie: string;
  /** JPEG en base64, 240 px como mucho. Viaja cifrado con el mensaje. */
  miniatura: string;
  silencioso: boolean;
  reenviadoDe: string | null;
  unaVez: boolean;
  forma: string;
  spoiler: boolean;
  baliza: string | null;
}

export interface CargaConClave {
  type: typeof TIPO_CON_CLAVE;
  distribucion: string;
  interior: Carga;
}

// --- señalización de llamadas (modulo K). Viaja CIFRADA como cualquier carga:
//     el SDP y los candidatos ICE no pueden pasar en claro por el servidor, o
//     podria cambiar las huellas DTLS y escuchar la llamada. Ver Sobre.kt. ---
export const TIPO_LLAMADA_OFERTA = 'com.wtfuck.protocol.Carga.LlamadaOferta';
export const TIPO_LLAMADA_RESPUESTA = 'com.wtfuck.protocol.Carga.LlamadaRespuesta';
export const TIPO_LLAMADA_CANDIDATO = 'com.wtfuck.protocol.Carga.LlamadaCandidato';
export const TIPO_LLAMADA_FIN = 'com.wtfuck.protocol.Carga.LlamadaFin';

export interface CargaLlamadaOferta {
  type: typeof TIPO_LLAMADA_OFERTA;
  llamadaId: string;
  sdp: string;
  conVideo: boolean;
}
export interface CargaLlamadaRespuesta {
  type: typeof TIPO_LLAMADA_RESPUESTA;
  llamadaId: string;
  sdp: string;
}
export interface CargaLlamadaCandidato {
  type: typeof TIPO_LLAMADA_CANDIDATO;
  llamadaId: string;
  candidato: string;
  sdpMid: string | null;
  sdpMLineIndex: number;
}
export interface CargaLlamadaFin {
  type: typeof TIPO_LLAMADA_FIN;
  llamadaId: string;
  motivo: string;
}

/**
 * Una historia (estado) cifrada (protocol/Sobre.kt: Carga.Historia). Viaja en un
 * sobre por destinatario, igual que un mensaje. `fondo` es el color de un estado
 * de texto; `adjunto` la foto/video/audio (con su clave y miniatura dentro).
 */
export interface CargaHistoria {
  type: typeof TIPO_HISTORIA;
  historiaId: string;
  clase: string;
  texto: string;
  fondo: string;
  adjunto: CargaAdjunto | null;
}

// --- Módulo M y AM: contenido con estructura. Ver Sobre.kt. Los campos van en
//     el orden de Kotlin y TODOS se escriben (encodeDefaults = true). ---
export const TIPO_UBICACION = 'com.wtfuck.protocol.Carga.Ubicacion';
export const TIPO_UBICACION_VIVA = 'com.wtfuck.protocol.Carga.UbicacionEnVivo';
export const TIPO_UBICACION_VIVA_FIN = 'com.wtfuck.protocol.Carga.UbicacionEnVivoFin';
export const TIPO_CONTACTO = 'com.wtfuck.protocol.Carga.Contacto';
export const TIPO_ENCUESTA = 'com.wtfuck.protocol.Carga.Encuesta';
export const TIPO_EVENTO = 'com.wtfuck.protocol.Carga.Evento';
export const TIPO_VOTO = 'com.wtfuck.protocol.Carga.Voto';

export interface CargaUbicacion {
  type: typeof TIPO_UBICACION;
  lat: number;
  lon: number;
  /** Int en Kotlin: tiene que viajar ENTERO o el otro lado no lo lee. */
  precisionM: number;
  etiqueta: string;
  /** Si quien la manda acepta que se dibuje un mapa (baldosas de un tercero). */
  conMapa: boolean;
}

/** Un punto de la estela de una ubicación en vivo. No viaja. */
export interface PuntoEstela { lat: number; lon: number; en: number }

export interface CargaUbicacionViva {
  type: typeof TIPO_UBICACION_VIVA;
  /** El id del mensaje que abrió el compartido. */
  mensajeId: string;
  lat: number;
  lon: number;
  precisionM: number;
  /** Cuándo deja de valer, en epoch ms. 0 = se cortó a mano. */
  hasta: number;
  /** Va subiendo; una actualización con secuencia menor o igual se descarta. */
  secuencia: number;
  /** Cuándo se supo, con el reloj de QUIEN GUARDA. No viaja. */
  recibidaEn: number;
  conMapa: boolean;
  estela: PuntoEstela[];
}

export interface CargaUbicacionVivaFin {
  type: typeof TIPO_UBICACION_VIVA_FIN;
  mensajeId: string;
}

export interface CargaContacto {
  type: typeof TIPO_CONTACTO;
  username: string;
  /** Como lo veía quien comparte: una pista, no la verdad. */
  nombre: string;
}

export interface CargaEncuesta {
  type: typeof TIPO_ENCUESTA;
  pregunta: string;
  opciones: string[];
  multiple: boolean;
  /** Epoch ms. 0 = no cierra. */
  cierraEn: number;
}

export interface CargaEvento {
  type: typeof TIPO_EVENTO;
  titulo: string;
  cuandoMs: number;
  lugar: string;
  nota: string;
}

/** Reemplaza por completo el voto anterior de esa persona. Vacío = retirarlo. */
export interface CargaVoto {
  type: typeof TIPO_VOTO;
  consultaId: string;
  opciones: number[];
}

/** Lo que se dibuja como tarjeta propia dentro de una burbuja. */
export type CargaEspecial = CargaUbicacion | CargaUbicacionViva | CargaContacto | CargaEncuesta | CargaEvento;

/** Cualquier otra carga: la web todavía no la muestra, pero la acusa. */
export interface CargaOtra {
  type: string;
  [campo: string]: unknown;
}

export type Carga =
  | CargaTexto
  | CargaHistorial
  | CargaConClave
  | CargaEdicion
  | CargaAdjunto
  | CargaHistoria
  | CargaLlamadaOferta
  | CargaLlamadaRespuesta
  | CargaLlamadaCandidato
  | CargaLlamadaFin
  | CargaUbicacion
  | CargaUbicacionViva
  | CargaUbicacionVivaFin
  | CargaContacto
  | CargaEncuesta
  | CargaEvento
  | CargaVoto
  | CargaOtra;

// Constructores de señalización. Los campos van EN EL ORDEN de Kotlin (Sobre.kt):
// el cifrado es sobre el JSON y el otro lado deserializa posicionalmente-tolerante,
// pero se respeta el orden por las dudas y para que se lea igual que en la app.
export function llamadaOferta(llamadaId: string, sdp: string, conVideo: boolean): CargaLlamadaOferta {
  return { type: TIPO_LLAMADA_OFERTA, llamadaId, sdp, conVideo };
}
export function llamadaRespuesta(llamadaId: string, sdp: string): CargaLlamadaRespuesta {
  return { type: TIPO_LLAMADA_RESPUESTA, llamadaId, sdp };
}
export function llamadaCandidato(
  llamadaId: string, candidato: string, sdpMid: string | null, sdpMLineIndex: number,
): CargaLlamadaCandidato {
  return { type: TIPO_LLAMADA_CANDIDATO, llamadaId, candidato, sdpMid, sdpMLineIndex };
}
export function llamadaFin(llamadaId: string, motivo: string): CargaLlamadaFin {
  return { type: TIPO_LLAMADA_FIN, llamadaId, motivo };
}

/** Un texto con los campos en el orden y con los null que pone Kotlin. */
export function texto(cuerpo: string): CargaTexto {
  return {
    type: TIPO_TEXTO,
    cuerpo,
    respondeA: null,
    respondeTexto: null,
    respondeAutor: null,
    reenviadoDe: null,
    historia: null,
    silencioso: false,
    previa: null,
    baliza: null,
    // Sin `botones`: Kotlin lo marca EncodeDefault.NEVER y no lo escribe
    // cuando es null. Ponerlo aquí agranda cada texto y lo pasa de cubo en el
    // relleno (ver Relleno.kt / RellenoTest).
  };
}

/** Un texto que cita otro mensaje: la cita viaja escrita, igual que en la app. */
export function respuesta(cuerpo: string, a: { id: string; texto: string; autor: string }): CargaTexto {
  return { ...texto(cuerpo), respondeA: a.id, respondeTexto: a.texto.slice(0, 140), respondeAutor: a.autor };
}

export function edicion(mensajeId: string, textoNuevo: string): CargaEdicion {
  return { type: TIPO_EDICION, mensajeId, textoNuevo };
}

export function adjunto(c: Pick<CargaAdjunto, 'adjuntoId' | 'clase' | 'clave' | 'nonce'> & Partial<CargaAdjunto>): CargaAdjunto {
  return {
    type: TIPO_ADJUNTO,
    adjuntoId: c.adjuntoId,
    clase: c.clase,
    clave: c.clave,
    nonce: c.nonce,
    mime: c.mime ?? '',
    nombre: c.nombre ?? '',
    bytes: c.bytes ?? 0,
    ancho: c.ancho ?? 0,
    alto: c.alto ?? 0,
    duracionMs: c.duracionMs ?? 0,
    onda: c.onda ?? '',
    pie: c.pie ?? '',
    miniatura: c.miniatura ?? '',
    silencioso: c.silencioso ?? false,
    reenviadoDe: c.reenviadoDe ?? null,
    unaVez: c.unaVez ?? false,
    forma: c.forma ?? '',
    spoiler: c.spoiler ?? false,
    baliza: c.baliza ?? null,
  };
}

/** Una historia (estado) para cifrar y mandar en un sobre. */
export function historia(c: { historiaId: string; clase: string; texto?: string; fondo?: string; adjunto?: CargaAdjunto | null }): CargaHistoria {
  return {
    type: TIPO_HISTORIA,
    historiaId: c.historiaId,
    clase: c.clase,
    texto: c.texto ?? '',
    fondo: c.fondo ?? '',
    adjunto: c.adjunto ?? null,
  };
}

export const esTexto = (c: Carga): c is CargaTexto => c.type === TIPO_TEXTO;
export const esHistorial = (c: Carga): c is CargaHistorial => c.type === TIPO_HISTORIAL;
export const esConClave = (c: Carga): c is CargaConClave => c.type === TIPO_CON_CLAVE;
export const esEdicion = (c: Carga): c is CargaEdicion => c.type === TIPO_EDICION;
export const esAdjunto = (c: Carga): c is CargaAdjunto => c.type === TIPO_ADJUNTO;
export const esHistoria = (c: Carga): c is CargaHistoria => c.type === TIPO_HISTORIA;
export const esLlamadaOferta = (c: Carga): c is CargaLlamadaOferta => c.type === TIPO_LLAMADA_OFERTA;
export const esLlamadaRespuesta = (c: Carga): c is CargaLlamadaRespuesta => c.type === TIPO_LLAMADA_RESPUESTA;
export const esLlamadaCandidato = (c: Carga): c is CargaLlamadaCandidato => c.type === TIPO_LLAMADA_CANDIDATO;
export const esLlamadaFin = (c: Carga): c is CargaLlamadaFin => c.type === TIPO_LLAMADA_FIN;
export const esUbicacion = (c: Carga): c is CargaUbicacion => c.type === TIPO_UBICACION;
export const esUbicacionViva = (c: Carga): c is CargaUbicacionViva => c.type === TIPO_UBICACION_VIVA;
export const esUbicacionVivaFin = (c: Carga): c is CargaUbicacionVivaFin => c.type === TIPO_UBICACION_VIVA_FIN;
export const esContacto = (c: Carga): c is CargaContacto => c.type === TIPO_CONTACTO;
export const esEncuesta = (c: Carga): c is CargaEncuesta => c.type === TIPO_ENCUESTA;
export const esEvento = (c: Carga): c is CargaEvento => c.type === TIPO_EVENTO;
export const esVoto = (c: Carga): c is CargaVoto => c.type === TIPO_VOTO;

// ---------------------------------------------------------------------------
//  Constructores del módulo M (los que la web MANDA). Mismo orden que Kotlin.
// ---------------------------------------------------------------------------

/**
 * Una ubicación de una vez. `precisionM` se redondea: en Kotlin es Int, y un
 * "15.5" haría fallar al teléfono al leer el sobre entero.
 */
export function ubicacion(lat: number, lon: number, precisionM: number, etiqueta = '', conMapa = false): CargaUbicacion {
  const p = Number.isFinite(precisionM) ? Math.min(2_147_483_647, Math.max(0, Math.round(precisionM))) : 0;
  return { type: TIPO_UBICACION, lat, lon, precisionM: p, etiqueta, conMapa };
}

export function contacto(username: string, nombre = ''): CargaContacto {
  return { type: TIPO_CONTACTO, username, nombre };
}

export function encuesta(pregunta: string, opciones: string[], multiple = false, cierraEn = 0): CargaEncuesta {
  return { type: TIPO_ENCUESTA, pregunta, opciones, multiple, cierraEn: Math.trunc(cierraEn) };
}

export function evento(titulo: string, cuandoMs: number, lugar = '', nota = ''): CargaEvento {
  return { type: TIPO_EVENTO, titulo, cuandoMs: Math.trunc(cuandoMs), lugar, nota };
}

export function voto(consultaId: string, opciones: number[]): CargaVoto {
  return { type: TIPO_VOTO, consultaId, opciones };
}

/** Lo que dice `PedidosUbicacion.TEXTO` en la app: lo ven quienes no dibujan la tarjeta. */
export const TEXTO_PEDIDO_UBICACION = '📍 ¿Me compartes tu ubicación?';

/** Un pedido de ubicación: un texto con la tarjeta, como en la app. */
export function pedidoUbicacion(): CargaTexto {
  return { ...texto(TEXTO_PEDIDO_UBICACION), pedidoUbicacion: { contestadoEn: 0 } };
}

/**
 * Lo que se le DECLARA al servidor al registrar un mensaje (Sobre.kt:
 * ClaseContenido). El servidor exige `encuesta.crear` y `evento.crear`; las
 * demás las acepta a quien puede escribir. Cualquier otra cosa es un 400.
 */
export const ClaseContenido = {
  TEXTO: '',
  UBICACION: 'ubicacion',
  UBICACION_VIVA: 'ubicacion_viva',
  UBICACION_VIVA_FIN: 'ubicacion_viva_fin',
  CONTACTO: 'contacto',
  ENCUESTA: 'encuesta',
  EVENTO: 'evento',
  VOTO: 'voto',
} as const;

/** La clase de una carga, igual que `claseDe` del Repositorio de la app. */
export function claseDe(c: Carga): string {
  switch (c.type) {
    case TIPO_UBICACION: return ClaseContenido.UBICACION;
    case TIPO_CONTACTO: return ClaseContenido.CONTACTO;
    case TIPO_ENCUESTA: return ClaseContenido.ENCUESTA;
    case TIPO_EVENTO: return ClaseContenido.EVENTO;
    case TIPO_VOTO: return ClaseContenido.VOTO;
    case TIPO_UBICACION_VIVA: return ClaseContenido.UBICACION_VIVA;
    case TIPO_UBICACION_VIVA_FIN: return ClaseContenido.UBICACION_VIVA_FIN;
    default: return ClaseContenido.TEXTO;
  }
}

/** Sobre.kt: TopesConsulta. Lo máximo que se crea y lo máximo que se dibuja. */
export const TopesConsulta = {
  OPCIONES: 12,
  LARGO_OPCION: 100,
  LARGO_PREGUNTA: 300,
  LARGO_TITULO: 150,
  LARGO_LUGAR: 200,
  LARGO_NOTA: 600,
  LARGO_NOMBRE: 60,
} as const;

/** Sobre.kt: FORMA_USERNAME. */
export const FORMA_USERNAME = /^[a-z0-9_]{3,24}$/;

// ---------------------------------------------------------------------------
//  Relleno (protocol/Relleno.kt): esconder el largo del mensaje
// ---------------------------------------------------------------------------

export const RELLENO_MAXIMO = 60 * 1024;

/** 256, 512 … 8192, y después de a 8 KiB hasta 60 KiB. Igual que Kotlin. */
export const CUBOS: number[] = (() => {
  const c: number[] = [];
  for (let v = 256; v <= 8 * 1024; v *= 2) c.push(v);
  for (let v = 16 * 1024; v <= RELLENO_MAXIMO; v += 8 * 1024) c.push(v);
  if (c[c.length - 1] !== RELLENO_MAXIMO) c.push(RELLENO_MAXIMO);
  return c;
})();

/** Ceros al final hasta el cubo siguiente. Lo que no entra en 60 KiB va tal cual. */
export function rellenar(claro: Uint8Array): Uint8Array {
  const destino = CUBOS.find((c) => c >= claro.length);
  if (destino === undefined) return claro;
  const out = new Uint8Array(destino);
  out.set(claro);
  return out;
}

/** Quita TODOS los ceros finales: un JSON nunca termina en un byte 0. */
export function quitarRelleno(claro: Uint8Array): Uint8Array {
  let fin = claro.length;
  while (fin > 0 && claro[fin - 1] === 0) fin--;
  return claro.subarray(0, fin);
}

const enc = new TextEncoder();
const dec = new TextDecoder();

/** Lo que se cifra: el JSON en UTF-8, con relleno salvo que se pida lo contrario. */
export function aBytes(c: Carga, conRelleno = true): Uint8Array {
  const b = enc.encode(JSON.stringify(c));
  return conRelleno ? rellenar(b) : b;
}

export function deBytes(b: Uint8Array): Carga {
  return JSON.parse(dec.decode(quitarRelleno(b))) as Carga;
}

// ---------------------------------------------------------------------------
//  Menciones (protocol/Mensajes.kt: mencionesEn)
// ---------------------------------------------------------------------------

export function mencionesEn(t: string): string[] {
  const vistas = new Set<string>();
  for (const m of t.toLowerCase().matchAll(/@([a-z0-9_]{3,24})/g)) vistas.add(m[1]);
  return [...vistas];
}

// ---------------------------------------------------------------------------
//  REST y WebSocket
// ---------------------------------------------------------------------------

export interface ClaveFirmada { keyId: number; publica: string; firma: string }
export interface ClavePublica { keyId: number; publica: string }

export interface PaqueteClaves {
  usuarioId: string;
  username: string;
  dispositivoId: string;
  registrationId: number;
  identidad: string;
  firmada: ClaveFirmada;
  kyber: ClaveFirmada;
  unica: ClavePublica | null;
}

export interface Destino {
  usuarioId: string;
  username: string;
  dispositivoId: string;
  registrationId: number;
  identidad: string;
  etiqueta: string;
}

// --- GIFs (modulo del buscador): servicio del servidor, no van cifrados en el
//     catalogo; al enviarse se bajan y van como un adjunto de imagen normal ---
export interface GifResumen {
  id: string;
  titulo: string;
  ancho: number;
  alto: number;
  bytes: number;
}
export interface BusquedaGifs {
  resultados: GifResumen[];
  aviso: string;
}

// --- llamadas (modulo K): metadatos por HTTP; la señalizacion va cifrada arriba ---
export interface ConfigTurn {
  urls: string[];
  usuario: string;
  clave: string;
  expiraEnSegundos: number;
  hay: boolean;
}
export interface IniciarLlamadaReq {
  conversacionId: string;
  conVideo: boolean;
  invitados: string[];
}
export interface LlamadaCreada {
  llamadaId: string;
  destinos: Destino[];
  turn: ConfigTurn;
}
export interface TerminarLlamadaReq {
  motivo: string;
}
export interface LlamadaEnCurso {
  llamadaId: string;
  conversacionId: string;
  conVideo: boolean;
  origen: string;
  estado: string;
  turn: ConfigTurn;
  destinos: Destino[];
  miEstado: string;
  estados: Record<string, string>;
}

export interface UsuarioPublico {
  usuarioId: string;
  username: string;
  nombreMostrado?: string;
  enLinea?: boolean;
  ultimaVez?: number;
  /** Marca de tiempo de la foto, o 0/ausente si no tiene. Cache-buster. */
  avatarVersion?: number;
}

export interface ConversacionResumen {
  id: string;
  tipo: 'directa' | 'grupo' | 'canal' | 'notas' | string;
  nombre: string;
  participantes: UsuarioPublico[];
  archivado: boolean;
  fijado: boolean;
  esSolicitud: boolean;
  /**
   * Mi rol y su jerarquía aquí. La UI lo usa para no ofrecer puertas que dan
   * 403 (crear eventos pide 50, moderador), NUNCA para autorizar.
   */
  miRol?: string;
  miJerarquia?: number;
  /** Foto del grupo o canal, o 0/ausente si no tiene. En directas es 0. */
  avatarVersion?: number;
  /** Mensajes temporales: segundos tras los que un mensaje nuevo se borra solo. 0/ausente = permanentes. */
  temporalesSegundos?: number;
}

/**
 * Mensajes temporales: las duraciones que ofrece el selector y cómo se nombran.
 * Espejo de `DuracionMensaje` del protocolo Kotlin (el servidor acepta 60..7776000).
 */
export const DuracionMensaje = {
  OPCIONES: [60, 5 * 60, 3600, 8 * 3600, 24 * 3600, 7 * 24 * 3600, 28 * 24 * 3600] as number[],
  texto(seg: number): string {
    if (seg <= 0) return 'Desactivado';
    const d = [
      [28 * 24 * 3600, '4 semanas'], [7 * 24 * 3600, '1 semana'], [24 * 3600, '1 día'],
      [8 * 3600, '8 horas'], [3600, '1 hora'], [5 * 60, '5 minutos'], [60, '1 minuto'],
    ] as const;
    for (const [s, t] of d) if (seg >= s) return t;
    return `${seg} segundos`;
  },
};

export interface VincularHecho {
  token: string;
  usuarioId: string;
  dispositivoId: string;
  username: string;
  dispositivos: number;
}

export interface CopiaCifrada {
  destinos: string[];
  cuerpo: string;
  tipo: number;
}

export const TIPO_CIFRADO = { SESION: 2, PREPARADO: 3, GRUPO: 7 } as const;

// ---------------------------------------------------------------------------
//  Historias / estados (protocol/Historias.kt)
// ---------------------------------------------------------------------------

export const RUTA_HISTORIAS = '/v1/historias';
export const ClaseHistoria = { TEXTO: 'texto', IMAGEN: 'imagen', VIDEO: 'video', AUDIO: 'audio' } as const;

/** Una historia dirigida a mí (metadato, sin contenido; el contenido llega por sobre). */
export interface HistoriaInfo {
  historiaId: string;
  autorUsername: string;
  clase: string;
  creadaEn: number;
  expiraEn: number;
  vista: boolean;
}

/** Una historia mía, con cuenta de vistas (null si las confirmaciones están apagadas). */
export interface HistoriaMia {
  historiaId: string;
  clase: string;
  creadaEn: number;
  expiraEn: number;
  destinatarios: number;
  vistas: number | null;
}

export interface VistaDeHistoria { username: string; nombreMostrado: string; vistaEn: number; }
export interface VistasDeHistoria { vistas: VistaDeHistoria[]; motivo: string | null; }

export type Subida =
  | { type: 'enviar'; sobreId: string; conversacionId: string; creadoEn: number; copias: CopiaCifrada[] }
  | { type: 'acuse'; sobreIds: string[] }
  | { type: 'acuse_evento'; eventoIds: string[] }
  | { type: 'acuse_lectura'; conversacionId: string; mensajeIds: string[] }
  | { type: 'ping' };

export type Bajada =
  | {
      type: 'entrega';
      sobreId: string;
      mensajeId: string;
      conversacionId: string;
      origenUsuarioId: string;
      origenUsername: string;
      origenDispositivo: string;
      creadoEn: number;
      cuerpo: string;
      tipo: number;
      mencionado?: boolean;
    }
  | { type: 'aceptado'; sobreId: string; sinCopia?: string[]; servidorEn?: number }
  | { type: 'error'; sobreId: string | null; motivo: string }
  | { type: 'entregado'; sobreId: string }
  | { type: 'leido'; conversacionId: string; mensajeIds: string[]; porQuien: string }
  | { type: 'escribiendo'; conversacionId: string; username: string; grabando?: boolean }
  | {
      type: 'evento';
      eventoId: string;
      tipo: string;
      conversacionId: string;
      nombreConversacion: string;
      actor: string;
      creadoEn: number;
      detalle: string | null;
    }
  | { type: 'pong' };

/** UUID v4, como `UUID.randomUUID()` de la app. */
export const nuevoId = () => crypto.randomUUID();

const b64 = {
  de: (s: string) => Uint8Array.from(atob(s), (c) => c.charCodeAt(0)),
  a: (b: Uint8Array) => {
    let s = '';
    for (let i = 0; i < b.length; i += 0x8000) s += String.fromCharCode(...b.subarray(i, i + 0x8000));
    return btoa(s);
  },
};
export { b64 };
