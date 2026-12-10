// El motor de la web: hace lo mismo que el Repositorio de la app para TEXTO.
//
// Vincular, publicar claves, el WebSocket, recibir (pares, grupos, historial),
// enviar (pares o clave de emisor), acuses de entrega y lectura. Lo que no es
// texto se acusa y no se muestra todavía (W3).
//
// La especificación de cada paso, con las rutas de la app que imita, está en
// docs/12-VERSION-WEB.md. Las diferencias a propósito con la app se marcan
// con "DIFERENCIA".
import { ErrorApi, cuandoSePierdaLaSesion, pedir, usarToken } from './api';
import { borrar, guardar, leer, leerDesde, todas, vaciarTodo } from './boveda';
import * as cripto from './cripto';
import {
  aBytes, adjunto, b64, claseDe as claseDeCarga, ClaseContenido, deBytes, edicion, encuesta, esAdjunto, esConClave, esContacto, esEdicion, esEncuesta,
  esEvento, esHistoria, esHistorial, esTexto, esUbicacion, esUbicacionViva, esUbicacionVivaFin, esVoto, evento, mencionesEn,
  esLlamadaOferta, esLlamadaRespuesta, esLlamadaCandidato, esLlamadaFin,
  nuevoId, respuesta, texto, TEXTO_PEDIDO_UBICACION, TIPO_CIFRADO, TIPO_ENCUESTA, TIPO_EVENTO, TIPO_UBICACION_VIVA, TopesConsulta, ubicacion, voto,
  type Bajada, type Boton, type Carga, type CargaEspecial, type CargaVoto, type CitaHistoria, type ConversacionResumen, type CopiaCifrada,
  type Destino, type LlamadaProgramada, type PaqueteClaves, type PedidoUbicacion, type Subida, type UsuarioPublico, type VincularHecho,
} from './protocolo';
import { llamadaSegura, normalizarEspecial, opcionesDeVoto, resumenEspecial, type VotoGuardado } from './contenidoSeguro';
import { mimeParaReproducir, type NotaGrabada } from './grabadora';
import * as recuperacion from './recuperacion';
import { guardarContenidoHistoria } from './historias';
import {
  cifrarArchivo, claseDe, descifrarArchivo, LIMITES, miniaturaSegura, nombreSeguro, prepararImagen, prepararVideo, SOBRECOSTO,
  tamanoLegible, type Clase,
} from './archivos';

// ---------------------------------------------------------------------------
//  Estado
// ---------------------------------------------------------------------------

export interface Sesion {
  token: string;
  usuarioId: string;
  dispositivoId: string;
  username: string;
  hardwareHash: string;
  etiqueta: string;
  sig: { firmada: number; kyber: number; unica: number };
}

export type EstadoMensaje = 'pendiente' | 'enviado' | 'entregado' | 'leido' | 'fallido';

/** Un archivo del mensaje: lo que dice la carga, más si ya se subió. */
export interface AdjuntoLocal {
  adjuntoId?: string;
  clase: Clase;
  clave?: string;
  nonce?: string;
  mime: string;
  nombre: string;
  bytes: number;
  ancho: number;
  alto: number;
  duracionMs: number;
  miniatura: string;
  /** Notas de voz: 40 barras, ver `Onda` en el contrato. */
  onda?: string;
  unaVez: boolean;
  spoiler: boolean;
  /** Mío: ya está subido y confirmado, se puede mandar el mensaje. */
  listo: boolean;
}

export interface Reaccion { emoji: string; total: number; mia: boolean; quienes: string[] }

export interface Mensaje {
  id: string;
  conversacionId: string;
  autor: string;
  esMio: boolean;
  /** El texto, o el pie de un archivo. */
  texto: string;
  adjunto?: AdjuntoLocal;
  /** A qué mensaje responde. La cita viaja escrita: no hace falta tenerlo. */
  cita?: { id: string; texto: string; autor: string };
  editado?: boolean;
  retirado?: boolean;
  reacciones?: Reaccion[];
  creadoEn: number;
  estado: EstadoMensaje;
  motivo?: string;
  /** Un mensaje ajeno que ya se acusó como leído. */
  leidoPorMi?: boolean;
  deHistorial?: boolean;
  /** Mensajes temporales: epoch ms tras el cual se borra solo. 0/ausente = permanente. */
  venceEn?: number;
  /** Menú de botones de un bot. Al tocar uno se envía su `valor` como texto. */
  botones?: Boton[];
  /** La historia (estado) que este mensaje responde, si responde una. */
  citaHistoria?: CitaHistoria;
  /**
   * Contenido con estructura (ubicación, en vivo, contacto, encuesta, evento),
   * con los tipos ya comprobados. Se dibuja como tarjeta y se SANEA al dibujar
   * (contenidoSeguro.ts). `texto` guarda su resumen para la lista y el buscador.
   */
  especial?: CargaEspecial;
  /** Un texto con tarjeta de llamada programada, ya saneada. */
  llamadaProgramada?: LlamadaProgramada;
  /** Un texto con tarjeta de pedido de ubicación. `contestadoEn` es SOLO de este navegador. */
  pedidoUbicacion?: PedidoUbicacion;
  /** Línea de sistema (un cambio de privacidad avanzada): sin menú ni hilo. */
  sistema?: boolean;
  /** Sobre que sale por la cola pero no se dibuja: un voto. */
  oculto?: boolean;
  /** Lo que lleva un mensaje oculto. */
  voto?: CargaVoto;
  /** Lo que se le declara al servidor al registrarlo (ClaseContenido). */
  clase?: string;
}

export interface Conversacion extends ConversacionResumen {
  noLeidos: number;
  ultimo?: { texto: string; creadoEn: number; esMio: boolean };
  /** Aparatos de esta conversación cuya identidad cambió y nadie miró. */
  identidadCambio?: { dispositivo: string; username: string }[];
  /**
   * Privacidad avanzada (app: `PrivacidadAvanzada`). Viaja cifrada dentro de un
   * texto, no la sabe el servidor: por eso vive aquí y no en el listado.
   */
  privacidadAvanzada?: boolean;
  /** El último cambio aplicado: gana la hora mayor y, si empatan, el id mayor. */
  privacidadMarca?: { en: number; id: string };
}

export type Conexion = 'sin-vincular' | 'conectando' | 'en-linea' | 'sin-red' | 'otra-pestana' | 'desvinculado';

/** Un archivo descargado y descifrado: vive en memoria mientras dure la pestaña. */
export interface Archivo { estado: 'bajando' | 'listo' | 'error'; url?: string; error?: string }

export interface Instantanea {
  archivos: Record<string, Archivo>;
  /** Sube cuando llega una publicación a ese canal: la vista abierta recarga. */
  canalesNuevos: Record<string, number>;
  sesion: Sesion | null;
  conexion: Conexion;
  conversaciones: Conversacion[];
  mensajes: Record<string, Mensaje[]>;
  /** Votos de encuestas y eventos por id de consulta: el último de cada persona. */
  votos: Record<string, VotoLocal[]>;
  aviso: string | null;
  errorCerrado: string | null;
  /** Avisos del navegador: el permiso y si dicen quién escribió. */
  avisos: { permiso: NotificationPermission | 'sin-soporte'; mostrarQuien: boolean; cerrado: AvisosCerrado };
}

/**
 * Los avisos con el navegador cerrado (Web Push, W4c).
 * - `sin-soporte`: el navegador no tiene Push API (o no hay service worker).
 * - `sin-servidor`: el servidor no tiene claves VAPID.
 * - `error`: se intentó y el navegador no pudo suscribirse; ver `errorCerrado`.
 */
export type AvisosCerrado = 'sin-soporte' | 'apagado' | 'activando' | 'activo' | 'sin-servidor' | 'error';

const PREF_QUIEN = 'wtfuck-avisos-sin-quien';
const PREF_CERRADO = 'wtfuck-avisos-cerrado';
const HAY_PUSH = 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window;

function prefCerrado(): boolean {
  try {
    return localStorage.getItem(PREF_CERRADO) === '1';
  } catch {
    return false;
  }
}

/** Como la app: por defecto el aviso dice QUIÉN escribió, nunca QUÉ. */
function prefQuien(): boolean {
  try {
    return localStorage.getItem(PREF_QUIEN) !== '1';
  } catch {
    return true;
  }
}

let estado: Instantanea = {
  archivos: {},
  canalesNuevos: {},
  sesion: null,
  conexion: 'sin-vincular',
  conversaciones: [],
  mensajes: {},
  votos: {},
  aviso: null,
  avisos: {
    permiso: 'Notification' in window ? Notification.permission : 'sin-soporte',
    mostrarQuien: prefQuien(),
    cerrado: HAY_PUSH ? 'apagado' : 'sin-soporte',
  },
  errorCerrado: null,
};
const oyentes = new Set<() => void>();

function cambiar(p: Partial<Instantanea>): void {
  estado = { ...estado, ...p };
  oyentes.forEach((f) => f());
}

export const motor = {
  suscribir(f: () => void) {
    oyentes.add(f);
    return () => oyentes.delete(f);
  },
  instantanea: () => estado,
};

// ---------------------------------------------------------------------------
//  Entre pestañas
// ---------------------------------------------------------------------------
//
// Solo UNA pestaña tiene el socket y el almacén de Signal (ver `conectar`).
// Las demás leen la bóveda: la titular les avisa por este canal cada vez que
// guarda algo, y ellas le piden lo que necesita el socket (mandar lo que
// escribieron, marcar un chat como leído). Así ninguna toca el ratchet a la
// vez que otra, que lo corrompería.

type MensajeCanal = { tipo: 'cambio' } | { tipo: 'despachar' } | { tipo: 'leer'; conversacionId: string };

const canal: BroadcastChannel | null = 'BroadcastChannel' in window ? new BroadcastChannel('wtfuck-web') : null;
let soyTitular = false;
let avisoPendiente: ReturnType<typeof setTimeout> | null = null;

function avisarCambio(): void {
  if (!soyTitular || !canal || avisoPendiente) return;
  avisoPendiente = setTimeout(() => {
    avisoPendiente = null;
    canal.postMessage({ tipo: 'cambio' } satisfies MensajeCanal);
  }, 120);
}

let releyendo: ReturnType<typeof setTimeout> | null = null;

if (canal) {
  canal.onmessage = (ev: MessageEvent<MensajeCanal>) => {
    const m = ev.data;
    if (m.tipo === 'cambio' && !soyTitular) {
      if (releyendo) clearTimeout(releyendo);
      releyendo = setTimeout(() => void releerBoveda(), 80);
    } else if (m.tipo === 'despachar' && soyTitular) {
      void releerBoveda().then(() => despachar());
    } else if (m.tipo === 'leer' && soyTitular) {
      void releerBoveda().then(() => marcarLeida(m.conversacionId));
    }
  };
}

/** Rehace el estado desde la bóveda: lo que guardó la otra pestaña. */
async function releerBoveda(): Promise<void> {
  const convs = await todas<Conversacion>('conversaciones');
  const msjs = await todas<Mensaje>('mensajes');
  const mensajes: Record<string, Mensaje[]> = {};
  porId.clear();
  for (const m of msjs) {
    porId.set(m.id, m);
    (mensajes[m.conversacionId] ??= []).push(m);
  }
  for (const l of Object.values(mensajes)) l.sort((a, b) => a.creadoEn - b.creadoEn);
  const orden = [...convs].sort((a, b) => (b.ultimo?.creadoEn ?? 0) - (a.ultimo?.creadoEn ?? 0));
  cambiar({ conversaciones: orden, mensajes, votos: await leerVotos() });
}

// ---------------------------------------------------------------------------
//  Votos de encuestas y eventos
// ---------------------------------------------------------------------------
//
// Como la app (tabla `voto`): uno por persona y consulta, y el nuevo REEMPLAZA
// al anterior. Se guardan aunque la encuesta no haya llegado todavía: en un
// grupo el voto de alguien puede adelantarse a la encuesta, y espera aquí.
//
// DIFERENCIA con la app: se guarda también la conversación por la que llegó, y
// solo cuenta en la encuesta de ESA conversación. Si no, alguien de otro chat
// podría sumar votos a una encuesta de un chat en el que no está, adivinando
// el id. Y un voto más viejo que el guardado no lo pisa (un reintento tardío).

export interface VotoLocal extends VotoGuardado { conversacionId: string }

const claveVoto = (v: VotoGuardado) => `voto:${v.consultaId}|${v.votante.toLowerCase()}`;

async function leerVotos(): Promise<Record<string, VotoLocal[]>> {
  const out: Record<string, VotoLocal[]> = {};
  for (const v of await leerDesde<VotoLocal>('cuenta', 'voto:')) (out[v.consultaId] ??= []).push(v);
  return out;
}

async function guardarVoto(v: VotoLocal): Promise<void> {
  const lista = estado.votos[v.consultaId] ?? [];
  const ya = lista.find((x) => x.votante.toLowerCase() === v.votante.toLowerCase());
  if (ya && ya.creadoEn > v.creadoEn) return;
  await guardar('cuenta', claveVoto(v), v);
  avisarCambio();
  cambiar({ votos: { ...estado.votos, [v.consultaId]: [...lista.filter((x) => x !== ya), v] } });
}

/** Los votos que cuentan en la encuesta o el evento `m`: los de su conversación. */
export function votosDe(m: Mensaje): VotoGuardado[] {
  return (estado.votos[m.id] ?? []).filter((v) => v.conversacionId === m.conversacionId);
}

const PREKEYS_OBJETIVO = 100;
const PREKEYS_MINIMO = 20;

// ---------------------------------------------------------------------------
//  Mensajes en memoria y en la bóveda
// ---------------------------------------------------------------------------

/** "conversación|creadoEn de 15 cifras|id": IndexedDB los ordena solo. */
const claveMsj = (m: Mensaje) => `${m.conversacionId}|${String(m.creadoEn).padStart(15, '0')}|${m.id}`;
const porId = new Map<string, Mensaje>();

async function guardarMensaje(m: Mensaje): Promise<boolean> {
  const ya = porId.get(m.id);
  if (ya && ya !== m) return false; // repetido: el buzón reentrega por diseño
  // Mensajes temporales: el vencimiento lo fija QUIEN GUARDA, con el ajuste
  // vigente de la conversación y desde creadoEn (igual que la app). Lo que ya
  // estaba escrito no se toca; solo los mensajes nuevos.
  if (!m.venceEn) {
    const seg = estado.conversaciones.find((c) => c.id === m.conversacionId)?.temporalesSegundos ?? 0;
    if (seg > 0) m = { ...m, venceEn: m.creadoEn + seg * 1000 };
  }
  porId.set(m.id, m);
  await guardar('mensajes', claveMsj(m), m);
  avisarCambio();
  const lista = [...(estado.mensajes[m.conversacionId] ?? []).filter((x) => x.id !== m.id), m].sort(
    (a, b) => a.creadoEn - b.creadoEn,
  );
  cambiar({ mensajes: { ...estado.mensajes, [m.conversacionId]: lista } });
  // Un voto no es algo que alguien dijo: ni mueve la lista ni cuenta como nuevo.
  if (!m.oculto) await tocarConversacion(m);
  return true;
}

/** Saca un mensaje de todos lados. Lo usan los ocultos ya enviados. */
async function quitarMensaje(m: Mensaje): Promise<void> {
  porId.delete(m.id);
  await borrar('mensajes', claveMsj(m));
  avisarCambio();
  cambiar({ mensajes: { ...estado.mensajes, [m.conversacionId]: (estado.mensajes[m.conversacionId] ?? []).filter((x) => x.id !== m.id) } });
}

async function actualizarMensaje(id: string, cambio: Partial<Mensaje>): Promise<void> {
  const m = porId.get(id);
  if (!m) return;
  // Un estado no retrocede: un "entregado" tardío no pisa un "leído".
  const orden: EstadoMensaje[] = ['fallido', 'pendiente', 'enviado', 'entregado', 'leido'];
  if (cambio.estado && m.estado !== 'fallido' && orden.indexOf(cambio.estado) < orden.indexOf(m.estado)) {
    delete cambio.estado;
  }
  const nuevo = { ...m, ...cambio };
  porId.set(id, nuevo);
  await guardar('mensajes', claveMsj(nuevo), nuevo);
  avisarCambio();
  const lista = (estado.mensajes[m.conversacionId] ?? []).map((x) => (x.id === id ? nuevo : x));
  cambiar({ mensajes: { ...estado.mensajes, [m.conversacionId]: lista } });
  // Si es el último del chat, la vista previa de la lista tiene que decir lo
  // mismo: el texto editado, o que se eliminó.
  const c = estado.conversaciones.find((x) => x.id === m.conversacionId);
  if (c?.ultimo && c.ultimo.creadoEn === nuevo.creadoEn && (cambio.texto !== undefined || cambio.retirado)) {
    await publicarConversaciones(estado.conversaciones.map((x) => (x.id === c.id ? { ...x, ultimo: { ...c.ultimo!, texto: resumenDe(nuevo) } } : x)));
  }
}

/** Lo que dice la lista de chats de un mensaje. */
function resumenDe(m: Mensaje): string {
  if (m.retirado) return 'Mensaje eliminado';
  if (m.texto) return m.texto;
  const a = m.adjunto;
  if (!a) return '';
  return { imagen: 'Foto', sticker: 'Sticker', video: 'Video', audio: 'Audio', nota_voz: 'Nota de voz' }[a.clase as string] ?? a.nombre;
}

async function tocarConversacion(m: Mensaje): Promise<void> {
  const convs = estado.conversaciones.map((c) => {
    if (c.id !== m.conversacionId) return c;
    const masNuevo = !c.ultimo || m.creadoEn >= c.ultimo.creadoEn;
    const sumar = !m.esMio && !m.leidoPorMi && !m.deHistorial && abierta !== c.id ? 1 : 0;
    return {
      ...c,
      noLeidos: c.noLeidos + sumar,
      ultimo: masNuevo
        ? { texto: resumenDe(m), creadoEn: m.creadoEn, esMio: m.esMio }
        : c.ultimo,
    };
  });
  await publicarConversaciones(convs);
}

async function publicarConversaciones(convs: Conversacion[]): Promise<void> {
  const orden = [...convs].sort((a, b) => (b.ultimo?.creadoEn ?? 0) - (a.ultimo?.creadoEn ?? 0));
  cambiar({ conversaciones: orden });
  await Promise.all(orden.map((c) => guardar('conversaciones', c.id, c)));
  avisarCambio();
}

// ---------------------------------------------------------------------------
//  Arranque, vinculación y claves
// ---------------------------------------------------------------------------

cuandoSePierdaLaSesion(() => void perderVinculo());

const AVISO_GUARDADO = 'wtfuck-aviso';

export async function iniciar(): Promise<void> {
  // W5d: el service worker se registra siempre, con o sin cuenta. No intercepta
  // peticiones (ver public/sw.js); lo que hace es que la web se pueda instalar
  // como app y que activar los avisos no tenga que esperarlo.
  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register(`${import.meta.env.BASE_URL}sw.js`, { scope: import.meta.env.BASE_URL }).catch(() => undefined);
  }
  const s = await leer<Sesion>('cuenta', 'sesion');
  if (!s || !(await cripto.tieneIdentidad())) {
    // Si se perdio el vinculo justo antes de recargar, que se sepa por que se
    // volvio a esta pantalla. Una sola vez.
    const aviso = sessionStorage.getItem(AVISO_GUARDADO);
    sessionStorage.removeItem(AVISO_GUARDADO);
    cambiar({ sesion: null, conexion: 'sin-vincular', aviso });
    return;
  }
  usarToken(s.token);
  const convs = await todas<Conversacion>('conversaciones');
  const msjs = await todas<Mensaje>('mensajes');
  const mensajes: Record<string, Mensaje[]> = {};
  for (const m of msjs) {
    porId.set(m.id, m);
    (mensajes[m.conversacionId] ??= []).push(m);
  }
  for (const l of Object.values(mensajes)) l.sort((a, b) => a.creadoEn - b.creadoEn);
  cambiar({ sesion: s, mensajes, votos: await leerVotos(), conexion: 'conectando' });
  await publicarConversaciones(convs);
  void arrancarEnLinea();
}

async function arrancarEnLinea(): Promise<void> {
  try {
    await reponerClaves();
    await sincronizarConversaciones();
  } catch (e) {
    if (e instanceof ErrorApi && e.estado === 401) return;
  }
  conectar();
  // Si los tenía prendidos, se vuelve a suscribir: la suscripción puede haber
  // vencido, o el servidor puede haber cambiado de claves VAPID. Es idempotente.
  if (prefCerrado()) void activarAvisosCerrado(false);
}

/** Vincula este navegador a una cuenta con el código del teléfono. */
export async function vincular(username: string, codigo: string, etiqueta: string): Promise<void> {
  const { identidad } = await cripto.crearIdentidad();
  const hardwareHash = b64.a(crypto.getRandomValues(new Uint8Array(32)));
  const r = await pedir<VincularHecho>(
    'POST',
    '/v1/dispositivos/vincular',
    {
      username: username.trim().replace(/^@/, '').toLowerCase(),
      codigo: codigo.trim().toUpperCase(),
      etiquetaDispositivo: etiqueta,
      identidadPub: identidad,
      hardwareHash,
      hardwareNivel: 'NAVEGADOR',
    },
    false,
  );
  // Primero las claves (dentro de `entrar`): un aparato sin claves publicadas
  // no puede recibir nada, y el pedido de historial le llegaría a quien no
  // puede cifrarle.
  await entrar(r, hardwareHash, etiqueta);
  try {
    const h = await pedir<{ hayQuienResponda: boolean }>('POST', '/v1/dispositivos/historial', {});
    if (!h.hayQuienResponda) {
      cambiar({ aviso: 'Ningún otro aparato tuyo está en línea para mandarte el historial. Empiezas vacío.' });
    }
  } catch {
    // El historial es una ayuda: sin él, se empieza vacío.
  }
}

// ---------------------------------------------------------------------------
//  W5 · Crear la cuenta desde la web, y recuperarla
// ---------------------------------------------------------------------------
//
// Una cuenta que nace aquí tiene al navegador como ÚNICO aparato (principal).
// Pasa dos puertas que la app no pasa: una invitación web y un correo
// verificado. Ver docs/12-VERSION-WEB.md, "W5".

export interface ModoRegistro { requiereInvitacion: boolean; registroWeb: boolean; captchaSitekey?: string }

export const modoRegistro = () => pedir<ModoRegistro>('GET', '/v1/registro/modo', undefined, false);

export interface CodigoPedido { reintentarEnSegundos: number; expiraEnSegundos: number; codigoDePrueba?: string | null }

/** El código de 6 dígitos al correo. Para registrarse hace falta la invitación. */
export const pedirCodigoCorreo = (correo: string, proposito: 'registro' | 'recuperar', extra: { codigoInvitacion?: string; username?: string }) =>
  pedir<CodigoPedido>('POST', '/v1/registro/correo', { correo: correo.trim(), proposito, codigoInvitacion: extra.codigoInvitacion ?? '', username: extra.username ?? '' }, false);

interface SesionNueva { token: string; usuarioId: string; dispositivoId: string; username: string }

/** Lo que tienen en común vincular, registrarse y recuperar: guardar la sesión y salir a la red. */
async function entrar(r: SesionNueva, hardwareHash: string, etiqueta: string): Promise<void> {
  const s: Sesion = {
    token: r.token, usuarioId: r.usuarioId, dispositivoId: r.dispositivoId, username: r.username,
    hardwareHash, etiqueta, sig: { firmada: 1, kyber: 1, unica: 1 },
  };
  await guardar('cuenta', 'sesion', s);
  usarToken(s.token);
  cambiar({ sesion: s, conexion: 'conectando' });
  await publicarClaves(PREKEYS_OBJETIVO);
  await sincronizarConversaciones();
  conectar();
}

/**
 * Crea la cuenta. Devuelve el CÓDIGO DE RECUPERACIÓN, que la pantalla tiene que
 * mostrar una sola vez: es la única salida si se borran los datos de este
 * navegador. El servidor solo recibe su verificador (ver recuperacion.ts).
 */
export async function registrarse(datos: {
  username: string; password: string; correo: string; codigoCorreo: string; invitacion: string; etiqueta: string;
  captcha?: string;
}): Promise<string> {
  const { identidad } = await cripto.crearIdentidad();
  const hardwareHash = b64.a(crypto.getRandomValues(new Uint8Array(32)));
  const r = await pedir<SesionNueva>('POST', '/v1/registro', {
    username: datos.username.trim().replace(/^@/, '').toLowerCase(),
    password: datos.password,
    etiquetaDispositivo: datos.etiqueta,
    identidadPub: identidad,
    hardwareHash,
    hardwareNivel: 'NAVEGADOR',
    codigoInvitacion: datos.invitacion.trim(),
    correo: datos.correo.trim(),
    codigoCorreo: datos.codigoCorreo.trim(),
    captcha: datos.captcha ?? '',
  }, false);
  await entrar(r, hardwareHash, datos.etiqueta);
  const codigo = await recuperacion.generar();
  const verificador = await recuperacion.verificadorServidor(codigo.replaceAll('-', ''));
  await pedir('PUT', '/v1/cuenta/recuperacion', { password: datos.password, verificadorB64: b64.a(verificador) });
  return codigo;
}

/**
 * Recupera una cuenta creada en la web, en ESTE navegador: correo + su código
 * de 6 dígitos + el código de recuperación (+ el de dos pasos si lo tiene).
 * Los demás aparatos de la cuenta quedan revocados, y los contactos verán que
 * la clave de seguridad cambió: es una identidad nueva.
 */
export async function recuperarCuenta(datos: {
  username: string; correo: string; codigoCorreo: string; codigoRecuperacion: string; passwordNueva: string; totp?: string; etiqueta: string;
}): Promise<void> {
  const limpio = await recuperacion.normalizar(datos.codigoRecuperacion);
  if (!limpio) throw new Error('Ese código de recuperación no es válido. Revisa que esté completo.');
  const verificador = await recuperacion.verificadorServidor(limpio);
  const { identidad } = await cripto.crearIdentidad();
  const hardwareHash = b64.a(crypto.getRandomValues(new Uint8Array(32)));
  const r = await pedir<SesionNueva>('POST', '/v1/cuenta/recuperar-dispositivo', {
    username: datos.username.trim().replace(/^@/, '').toLowerCase(),
    telefono: '', codigo: '',
    correo: datos.correo.trim(), codigoCorreo: datos.codigoCorreo.trim(),
    verificadorB64: b64.a(verificador),
    passwordNueva: datos.passwordNueva,
    totp: datos.totp?.trim() || null,
    etiquetaDispositivo: datos.etiqueta,
    identidadPub: identidad,
    hardwareHash,
    hardwareNivel: 'NAVEGADOR',
  }, false);
  await entrar(r, hardwareHash, datos.etiqueta);
}

export interface Invitacion { codigo: string; creadaEn: number; expiraEn: number; usos: number; usosMax: number; revocada: boolean }

export const misInvitaciones = () => pedir<{ invitaciones: Invitacion[]; disponibles: number }>('GET', '/v1/registro/invitaciones-web');
export const crearInvitacion = () => pedir<Invitacion>('POST', '/v1/registro/invitaciones-web');
export const revocarInvitacion = (codigo: string) => pedir<void>('DELETE', `/v1/registro/invitaciones-web/${encodeURIComponent(codigo)}`);

// ---------------------------------------------------------------------------
//  W5c · Buscar personas y empezar chats
// ---------------------------------------------------------------------------
//
// Todo lo decide el servidor con las mismas reglas que la app: quién aparece en
// el directorio, a quién se le puede escribir (privacidad, bloqueos) y si el
// chat nace como SOLICITUD de mensaje.

export const buscarPersonas = (q: string) =>
  pedir<{ usuarios: UsuarioPublico[]; siguiente?: string | null }>('GET', `/v1/directorio?q=${encodeURIComponent(q.trim())}`).then((r) => r.usuarios);

/** Por usuario exacto: encuentra también a quien no sale en el directorio. */
export async function personaExacta(username: string): Promise<UsuarioPublico | null> {
  const u = username.trim().replace(/^@/, '').toLowerCase();
  if (!/^[a-z0-9_]{3,24}$/.test(u)) return null;
  try {
    return await pedir<UsuarioPublico>('GET', `/v1/usuarios/${encodeURIComponent(u)}`);
  } catch (e) {
    if (e instanceof ErrorApi && e.estado === 404) return null;
    throw e;
  }
}

/**
 * El chat directo con alguien (el mismo si ya existía). Devuelve su id.
 *
 * `clave` es su clave de usuario: si la tiene activa y todavía no hay chat, el
 * servidor la pide con un `ErrorApi` de código `clave_requerida` (ver
 * `datos/claveUsuario.ts`), y `NuevoChat` la pregunta y reintenta.
 */
export async function empezarChat(username: string, clave?: string): Promise<string> {
  const c = await pedir<ConversacionResumen>('POST', '/v1/conversaciones/directa', {
    usernameDestino: username, duracionMs: 0, ...(clave ? { clave } : {}),
  });
  await sincronizarConversaciones();
  return c.id;
}

export async function crearGrupo(nombre: string, usernames: string[]): Promise<string> {
  const c = await pedir<ConversacionResumen>('POST', '/v1/conversaciones/grupo', { nombre: nombre.trim(), usernames, duracionMs: 0 });
  await sincronizarConversaciones();
  return c.id;
}

/** Aceptar o rechazar una solicitud de mensaje. Rechazarla la saca de la lista. */
export async function decidirSolicitud(conversacionId: string, aceptar: boolean): Promise<void> {
  await pedir('PUT', `/v1/conversaciones/${conversacionId}/solicitud`, { aceptar });
  await sincronizarConversaciones();
}

// --- Contactos, bloqueos y denuncias (lo que usa la tarjeta de contexto) ----

export interface ContactoServidor { username: string; nombreMostrado?: string; alias?: string | null; favorito?: boolean }

export const misContactos = () => pedir<{ contactos: ContactoServidor[] }>('GET', '/v1/contactos').then((r) => r.contactos ?? []);

export const agregarContacto = (username: string) => pedir<void>('POST', '/v1/contactos', { username });

/** Bloquear: deja de poder escribirte o llamarte. Se deshace desde la app. */
export async function bloquear(username: string): Promise<void> {
  await pedir<void>('POST', `/v1/bloqueos/${encodeURIComponent(username)}`);
  await sincronizarConversaciones();
}

export const MOTIVOS_DENUNCIA: [string, string][] = [
  ['spam', 'Spam o publicidad'], ['acoso', 'Acoso o amenazas'], ['discurso_de_odio', 'Discurso de odio'],
  ['contenido_sexual', 'Contenido sexual'], ['violencia', 'Violencia'], ['suplantacion', 'Se hace pasar por otra persona'],
  ['estafa', 'Estafa'], ['otro', 'Otro motivo'],
];

/** Denunciar a una persona. Sin mensajes: el servidor no puede leerlos y la web no los adjunta. */
export const denunciarPersona = (username: string, motivo: string, detalle: string) =>
  pedir<unknown>('POST', '/v1/moderacion/denuncias', { tipo: 'usuario', objetivoUsuario: username, motivo, detalle });

/**
 * Lo que solo sabe el servidor de una directa: el tramo de antigüedad del otro
 * (solo si ya te escribió) y cómo llegó a ti (solo si él abrió el chat).
 */
export const contextoDelServidor = (conversacionId: string) =>
  pedir<{ antiguedad?: string | null; origen?: string | null }>('GET', `/v1/conversaciones/${conversacionId}/contexto`)
    .then((r) => ({ antiguedad: r.antiguedad ?? null, origen: r.origen ?? null }));

/** Si este navegador es el único aparato de la cuenta (la cuenta nació en la web). */
export async function soyElUnicoAparato(): Promise<boolean> {
  const r = await pedir<{ dispositivos: { esEste: boolean; principal: boolean }[] }>('GET', '/v1/dispositivos');
  return r.dispositivos.length === 1 && r.dispositivos[0].esEste;
}

async function publicarClaves(cuantas: number): Promise<void> {
  const s = estado.sesion!;
  const claves = await cripto.generarClaves(s.sig.firmada, s.sig.kyber, s.sig.unica, cuantas);
  await pedir('PUT', '/v1/claves', claves);
  const sig = { firmada: s.sig.firmada + 1, kyber: s.sig.kyber + 1, unica: s.sig.unica + cuantas };
  const nueva = { ...s, sig };
  await guardar('cuenta', 'sesion', nueva);
  cambiar({ sesion: nueva });
}

async function reponerClaves(): Promise<void> {
  const e = await pedir<{ unicasDisponibles: number; objetivo: number; minimo: number }>('GET', '/v1/claves/estado');
  if (e.unicasDisponibles < (e.minimo ?? PREKEYS_MINIMO)) {
    await publicarClaves((e.objetivo ?? PREKEYS_OBJETIVO) - e.unicasDisponibles);
  }
}

export async function sincronizarConversaciones(): Promise<void> {
  const lista = await pedir<ConversacionResumen[]>('GET', '/v1/conversaciones');
  const viejas = new Map(estado.conversaciones.map((c) => [c.id, c]));
  const convs: Conversacion[] = lista.map((c) => ({
    ...c,
    noLeidos: viejas.get(c.id)?.noLeidos ?? 0,
    ultimo: viejas.get(c.id)?.ultimo,
    // Lo que el servidor no sabe y no puede devolver: se conserva.
    privacidadAvanzada: viejas.get(c.id)?.privacidadAvanzada,
    privacidadMarca: viejas.get(c.id)?.privacidadMarca,
  }));
  for (const v of viejas.keys()) if (!convs.some((c) => c.id === v)) await borrar('conversaciones', v);
  await publicarConversaciones(convs);
}

/** El título, como la app: en una directa, el @usuario y nunca el nombre que el otro se puso. */
export function titulo(c: ConversacionResumen): string {
  if (c.tipo === 'notas') return 'Nota para mí';
  if (c.tipo === 'directa') return c.nombre;
  return c.participantes[0]?.nombreMostrado && c.tipo !== 'grupo' ? c.participantes[0].nombreMostrado : c.nombre;
}

/** Revocado desde el teléfono, o la sesión venció: no queda nada en el navegador. */
async function perderVinculo(): Promise<void> {
  cerrarSocket();
  // El servidor ya no le va a mandar nada (el aparato está revocado), pero la
  // suscripción del navegador se borra igual: no tiene por qué sobrevivir a la
  // cuenta, y el servicio de push dejaría de tenerla.
  void bajarSuscripcion();
  await vaciarTodo();
  cripto.olvidar();
  porId.clear();
  usarToken(null);
  const aviso = 'Este navegador ya no está vinculado a tu cuenta. Se borró todo lo que había guardado aquí.';
  try {
    sessionStorage.setItem(AVISO_GUARDADO, aviso);
  } catch {
    // Sin sessionStorage, el aviso se ve igual hasta recargar.
  }
  cambiar({ sesion: null, conexion: 'desvinculado', conversaciones: [], mensajes: {}, votos: {}, aviso });
}

export async function salir(): Promise<void> {
  // DIFERENCIA con la app: la web no tiene "cerrar sesión" a medias. Salir es
  // desvincular este navegador, y lo hace el servidor revocando el aparato.
  const s = estado.sesion;
  if (s) {
    try {
      await pedir('DELETE', `/v1/dispositivos/${s.dispositivoId}`);
    } catch {
      // Si no hay red, igual se borra todo aquí; el teléfono lo puede revocar.
    }
  }
  await perderVinculo();
  sessionStorage.removeItem(AVISO_GUARDADO);
  cambiar({ conexion: 'sin-vincular', aviso: null });
}

export const cerrarAviso = () => {
  sessionStorage.removeItem(AVISO_GUARDADO);
  cambiar({ aviso: null });
};

// ---------------------------------------------------------------------------
//  WebSocket, uno solo entre todas las pestañas
// ---------------------------------------------------------------------------

let ws: WebSocket | null = null;
let intentos = 0;
let latido: ReturnType<typeof setInterval> | null = null;
let soltarCandado: (() => void) | null = null;
let desfase = 0;
const ahora = () => Date.now() + desfase;

function mandar(s: Subida): boolean {
  if (!ws || ws.readyState !== WebSocket.OPEN) return false;
  ws.send(JSON.stringify(s));
  return true;
}

/**
 * El servidor admite UN socket por aparato: uno nuevo cierra el anterior. Con
 * dos pestañas se echarían entre sí para siempre. Un candado de Web Locks
 * deja el socket a una sola; las demás lo dicen y esperan su turno.
 */
function conectar(): void {
  if (soltarCandado || !estado.sesion) return;
  if (!('locks' in navigator)) {
    soyTitular = true;
    abrirSocket();
    return;
  }
  void navigator.locks.request('wtfuck-socket', { ifAvailable: true }, async (candado) => {
    if (!candado) {
      cambiar({ conexion: 'otra-pestana' });
      // Esperar a que la otra se cierre, sin pelearle el socket.
      void navigator.locks.request('wtfuck-socket', async () => {
        // Le toca: lo que guardó la otra pestaña es la verdad, también el
        // almacén de Signal.
        cripto.recargar();
        await releerBoveda();
        await new Promise<void>((r) => {
          soltarCandado = r;
          soyTitular = true;
          abrirSocket();
        });
      });
      return;
    }
    await new Promise<void>((r) => {
      soltarCandado = r;
      soyTitular = true;
      abrirSocket();
    });
  });
}

function abrirSocket(): void {
  const s = estado.sesion;
  if (!s) return;
  cambiar({ conexion: 'conectando' });
  const proto = location.protocol === 'https:' ? 'wss' : 'ws';
  const w = new WebSocket(`${proto}://${location.host}/v1/ws?token=${encodeURIComponent(s.token)}`);
  ws = w;
  w.onopen = () => {
    intentos = 0;
    cambiar({ conexion: 'en-linea' });
    // El navegador no deja mandar pings de WebSocket: se usa el del protocolo.
    latido = setInterval(() => mandar({ type: 'ping' }), 25_000);
    void despachar();
  };
  w.onmessage = (ev) => {
    let b: Bajada;
    try {
      b = JSON.parse(String(ev.data)) as Bajada;
    } catch {
      return;
    }
    void encolarBajada(b);
  };
  w.onclose = (ev) => {
    if (latido) clearInterval(latido);
    latido = null;
    if (ws !== w) return;
    ws = null;
    // 1008 = "token invalido": revocado o vencido. No es un corte de red.
    if (ev.code === 1008) {
      void perderVinculo();
      return;
    }
    cambiar({ conexion: 'sin-red' });
    const espera = Math.min(30_000, 1000 * 2 ** Math.min(intentos++, 6));
    setTimeout(() => {
      if (estado.sesion && !ws) abrirSocket();
    }, espera);
  };
}

function cerrarSocket(): void {
  const w = ws;
  ws = null;
  w?.close();
  soltarCandado?.();
  soltarCandado = null;
}

// Las bajadas se procesan de a una: descifrar cambia el ratchet.
let colaBajadas: Promise<void> = Promise.resolve();
function encolarBajada(b: Bajada): Promise<void> {
  colaBajadas = colaBajadas.then(() => manejar(b)).catch((e) => console.warn('bajada', e));
  return colaBajadas;
}

async function manejar(b: Bajada): Promise<void> {
  switch (b.type) {
    case 'entrega':
      return recibir(b);
    case 'evento':
      if (['agregado_grupo', 'sacado_grupo', 'expulsado', 'grupo_renombrado', 'conversacion_temporales'].includes(b.tipo)) {
        await sincronizarConversaciones().catch(() => undefined);
      } else if (b.tipo === 'mensaje_retirado' && b.detalle) {
        await actualizarMensaje(b.detalle, { retirado: true, texto: '', adjunto: undefined, cita: undefined });
      } else if (b.tipo === 'canal_publicacion' && b.conversacionId) {
        await publicacionNueva(b.conversacionId, b.actor, b.detalle ?? '', b.creadoEn);
      } else if (b.tipo === 'mensaje_reaccion' && b.detalle) {
        // "msgId:emoji:true|false": se relee el mensaje para tener el total.
        await refrescarReacciones(b.detalle.split(':')[0]).catch(() => undefined);
      }
      mandar({ type: 'acuse_evento', eventoIds: [b.eventoId] });
      return;
    case 'aceptado':
      if (b.servidorEn && Math.abs(b.servidorEn - Date.now()) > 2000) desfase = b.servidorEn - Date.now();
      await confirmarEnvio(b.sobreId, b.sinCopia ?? []);
      return;
    case 'error':
      if (b.sobreId) await actualizarMensaje(b.sobreId, { estado: 'fallido', motivo: b.motivo });
      return;
    case 'entregado':
      return actualizarMensaje(b.sobreId, { estado: 'entregado' });
    case 'leido':
      for (const id of b.mensajeIds) await actualizarMensaje(id, { estado: 'leido' });
      return;
    default:
      return;
  }
}

// ---------------------------------------------------------------------------
//  Recibir
// ---------------------------------------------------------------------------

async function recibir(e: Extract<Bajada, { type: 'entrega' }>): Promise<void> {
  const s = estado.sesion!;
  let carga: Carga | null = null;
  try {
    const claro =
      e.tipo === TIPO_CIFRADO.GRUPO
        ? await cripto.descifrarGrupo(e.origenDispositivo, e.cuerpo)
        : await cripto.descifrar(e.origenDispositivo, e.tipo, e.cuerpo);
    carga = deBytes(claro);
    if (esConClave(carga)) {
      try {
        await cripto.procesarDistribucion(e.origenDispositivo, carga.distribucion);
      } catch (x) {
        console.warn('clave de emisor', x);
      }
      carga = carga.interior;
    }
  } catch (x) {
    console.warn('no se pudo descifrar', x);
  }

  if (e.conversacionId && !estado.conversaciones.some((c) => c.id === e.conversacionId)) {
    await sincronizarConversaciones().catch(() => undefined);
  }
  if (carga !== null && e.conversacionId) await revisarIdentidad(e.conversacionId, e.origenDispositivo, e.origenUsername);

  // Señalizacion de llamada: no es un mensaje. Va al motor de llamadas y se
  // acusa el sobre para que el servidor no lo reentregue. Ver llamadas.ts.
  if (
    carga !== null &&
    (esLlamadaOferta(carga) || esLlamadaRespuesta(carga) || esLlamadaCandidato(carga) || esLlamadaFin(carga))
  ) {
    try {
      onSenalLlamada?.(e.conversacionId, e.origenDispositivo, e.origenUsername, carga);
    } catch (x) {
      console.warn('senal de llamada', x);
    }
    mandar({ type: 'acuse', sobreIds: [e.sobreId] });
    return;
  }

  const esMio = e.origenUsername.toLowerCase() === s.username.toLowerCase();
  const id = e.mensajeId || e.sobreId;
  if (carga === null) {
    // Igual que la app: se deja constancia y se acusa, para no reentregarlo
    // para siempre.
    await guardarMensaje({
      id, conversacionId: e.conversacionId, autor: e.origenUsername, esMio,
      texto: '(no se pudo descifrar)', creadoEn: e.creadoEn, estado: esMio ? 'enviado' : 'entregado',
    });
  } else if (esVoto(carga)) {
    // Un voto no es un mensaje: no se muestra, no avisa y no cuenta como no
    // leído. Reemplaza el anterior de esa persona.
    const opciones = opcionesDeVoto(carga.opciones);
    if (typeof carga.consultaId === 'string' && opciones && e.conversacionId) {
      await guardarVoto({
        consultaId: carga.consultaId, votante: e.origenUsername, opciones, creadoEn: e.creadoEn, conversacionId: e.conversacionId,
      });
    }
  } else if (esUbicacionViva(carga) && e.mensajeId && e.mensajeId !== carga.mensajeId) {
    // Una posición nueva de un compartido: pisa la tarjeta del mensaje que lo
    // abrió (el que lleva su propio id como `mensajeId`). No crea nada.
    const n = normalizarEspecial(carga);
    if (n?.type === TIPO_UBICACION_VIVA) await aplicarUbicacionViva(n, e.origenUsername);
  } else if (esUbicacionVivaFin(carga)) {
    if (typeof carga.mensajeId === 'string') await terminarUbicacionViva(carga.mensajeId, e.origenUsername);
  } else if (esTexto(carga) && typeof carga.privacidadAvanzada === 'boolean') {
    // Privacidad avanzada: un ajuste del chat con su línea, no un mensaje.
    await recibirPrivacidad(e, id, carga.privacidadAvanzada, esMio);
  } else if (
    esTexto(carga) || esAdjunto(carga) || esUbicacion(carga) || esUbicacionViva(carga) || esContacto(carga) ||
    esEncuesta(carga) || esEvento(carga)
  ) {
    const m: Mensaje = {
      id, conversacionId: e.conversacionId, autor: e.origenUsername, esMio,
      texto: '', creadoEn: e.creadoEn, estado: esMio ? 'enviado' : 'entregado',
      leidoPorMi: esMio ? true : undefined,
    };
    if (esTexto(carga)) {
      m.texto = typeof carga.cuerpo === 'string' ? carga.cuerpo : '';
      if (carga.respondeA && carga.respondeTexto != null) {
        m.cita = { id: carga.respondeA, texto: carga.respondeTexto, autor: carga.respondeAutor ?? '' };
      }
      // Respuesta a un estado: el mensaje cita la historia. Se guarda para
      // pintar "respondió a tu estado" en la burbuja.
      if (carga.historia) m.citaHistoria = carga.historia;
      // Botones de un bot: solo de mensajes ajenos (los míos no los muestro como
      // menú) y solo si vienen con contenido.
      if (!esMio && Array.isArray(carga.botones) && carga.botones.length) m.botones = carga.botones.slice(0, 12);
      // Las tarjetas que viajan dentro de un texto. El cuerpo ya las dice en
      // palabras: si algo no cuadra, queda el texto y nada más.
      const lp = llamadaSegura(carga.llamadaProgramada);
      if (lp) m.llamadaProgramada = lp;
      // `contestadoEn` NO viaja: si llega con algo se pisa con 0, o quien pide
      // estaría marcando el pedido como contestado en este navegador.
      if (carga.pedidoUbicacion && typeof carga.pedidoUbicacion === 'object') m.pedidoUbicacion = { contestadoEn: 0 };
    } else if (esAdjunto(carga)) {
      const clase = (Object.keys(LIMITES).includes(carga.clase) ? carga.clase : 'documento') as Clase;
      // Igual que la app: "ver una vez" no trae ni pie ni miniatura que mostrar,
      // y el spoiler y la forma solo valen donde tienen sentido.
      m.texto = carga.unaVez ? '' : carga.pie;
      m.adjunto = {
        adjuntoId: carga.adjuntoId, clase, clave: carga.clave, nonce: carga.nonce,
        mime: carga.mime, nombre: nombreSeguro(carga.nombre), bytes: carga.bytes, ancho: carga.ancho, alto: carga.alto,
        duracionMs: carga.duracionMs, miniatura: carga.unaVez ? '' : miniaturaSegura(carga.miniatura), onda: carga.onda,
        unaVez: carga.unaVez, spoiler: carga.spoiler && (clase === 'imagen' || clase === 'video'), listo: true,
      };
    } else {
      // Contenido con estructura. Los tipos se comprueban aquí (kotlinx lo
      // haría al decodificar); lo largo se recorta al dibujar.
      const n = normalizarEspecial(carga);
      if (n) {
        // La hora de la última posición es la de ESTE reloj, no la del otro.
        m.especial = n.type === TIPO_UBICACION_VIVA ? { ...n, recibidaEn: Date.now() } : n;
        m.texto = resumenEspecial(n);
      } else {
        m.texto = '(este contenido no se pudo leer)';
      }
    }
    const nuevo = await guardarMensaje(m);
    if (!esMio && nuevo) avisar(m);
    if (!esMio && abierta === e.conversacionId) void marcarLeida(e.conversacionId);
  } else if (esEdicion(carga)) {
    // DIFERENCIA con la app: solo el AUTOR puede editar su mensaje. La app no
    // lo comprueba, y cualquiera en el grupo podría reescribir lo de otro.
    // Las tarjetas no se editan: la app tampoco lo ofrece.
    const original = porId.get(carga.mensajeId);
    if (
      original && original.autor.toLowerCase() === e.origenUsername.toLowerCase() && !original.retirado &&
      !original.especial && !original.llamadaProgramada && !original.pedidoUbicacion && !original.sistema
    ) {
      await actualizarMensaje(original.id, { texto: carga.textoNuevo, editado: true });
    }
  } else if (esHistorial(carga)) {
    for (const h of carga.mensajes) {
      await guardarMensaje({
        id: h.id, conversacionId: carga.conversacionId, autor: h.autor, esMio: h.esMio, texto: h.texto,
        creadoEn: h.creadoEn, estado: h.esMio ? 'entregado' : 'leido', leidoPorMi: true, deHistorial: true,
      });
    }
  } else if (esHistoria(carga)) {
    // Una historia (estado): no es un mensaje de chat; su contenido va al store
    // de historias (que lo persiste y lo muestra en Social). conversacionId llega
    // vacío a propósito.
    await guardarContenidoHistoria(e.origenUsername, carga, e.creadoEn);
  }
  mandar({ type: 'acuse', sobreIds: [e.sobreId] });
}

// ---------------------------------------------------------------------------
//  Avisos del navegador
// ---------------------------------------------------------------------------
//
// Con la página abierta (en otra pestaña o minimizada) avisa la página; con el
// navegador cerrado, el service worker (Web Push, más abajo). Igual que la app (Notificaciones.kt): el
// texto NUNCA va en el aviso, porque un aviso se ve en la pantalla aunque
// nadie haya abierto nada. Lo único que se elige es si dice quién escribió.

let alTocarAviso: (conversacionId: string) => void = () => {};
export function cuandoSeToqueUnAviso(f: (conversacionId: string) => void): void {
  alTocarAviso = f;
}

export async function pedirPermisoDeAvisos(): Promise<void> {
  if (!('Notification' in window)) return;
  const p = await Notification.requestPermission();
  cambiar({ avisos: { ...estado.avisos, permiso: p } });
}

export function avisosConQuien(si: boolean): void {
  try {
    localStorage.setItem(PREF_QUIEN, si ? '0' : '1');
  } catch {
    // Sin localStorage, vale hasta recargar.
  }
  cambiar({ avisos: { ...estado.avisos, mostrarQuien: si } });
}

// ---------------------------------------------------------------------------
//  Avisos con el navegador cerrado (Web Push, W4c)
// ---------------------------------------------------------------------------
//
// El service worker (`public/sw.js`) muestra un aviso fijo cuando llega un push.
// El push va VACÍO: el servicio de push del navegador (Google, Mozilla, Apple,
// Microsoft) solo sabe que a esta hora hubo algo. Ver WebPush.kt.

const BASE = import.meta.env.BASE_URL;

function deB64url(s: string): Uint8Array<ArrayBuffer> {
  const t = s.replace(/-/g, '+').replace(/_/g, '/');
  const bin = atob(t + '='.repeat((4 - (t.length % 4)) % 4));
  return Uint8Array.from(bin, (c) => c.charCodeAt(0));
}

function iguales(a: ArrayBuffer | null, b: Uint8Array): boolean {
  if (!a || a.byteLength !== b.length) return false;
  const x = new Uint8Array(a);
  return x.every((v, i) => v === b[i]);
}

function ponerCerrado(cerrado: AvisosCerrado, error: string | null = null): void {
  cambiar({ avisos: { ...estado.avisos, cerrado }, errorCerrado: error });
}

/**
 * Prende los avisos con el navegador cerrado. `pedir`: si puede preguntar por
 * el permiso (solo desde un clic: los navegadores bloquean la pregunta si no).
 */
export async function activarAvisosCerrado(pedirPermiso = true): Promise<void> {
  if (!HAY_PUSH) return;
  ponerCerrado('activando');
  try {
    if (Notification.permission === 'default' && pedirPermiso) await pedirPermisoDeAvisos();
    if (Notification.permission !== 'granted') {
      ponerCerrado('apagado', Notification.permission === 'denied' ? 'El navegador tiene bloqueados los avisos de este sitio.' : null);
      return;
    }
    const cfg = await pedir<{ disponible: boolean; clavePublica: string }>('GET', '/v1/push/web');
    if (!cfg.disponible) {
      ponerCerrado('sin-servidor');
      return;
    }
    const clave = deB64url(cfg.clavePublica);
    const reg = await navigator.serviceWorker.register(`${BASE}sw.js`, { scope: BASE });
    await navigator.serviceWorker.ready;
    let sub = await reg.pushManager.getSubscription();
    // Suscrita con otra clave (el servidor cambió de par VAPID): el servicio de
    // push rechazaría todo lo que mande el servidor con la nueva.
    if (sub && !iguales(sub.options.applicationServerKey, clave)) {
      await sub.unsubscribe();
      sub = null;
    }
    sub ??= await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: clave });
    await pedir('PUT', '/v1/push', { token: sub.endpoint, proveedor: 'webpush' });
    try {
      localStorage.setItem(PREF_CERRADO, '1');
    } catch {
      // Sin localStorage, al recargar no se vuelve a suscribir solo; el servidor
      // igual tiene el endpoint.
    }
    ponerCerrado('activo');
  } catch (e) {
    // El caso típico: un navegador sin servicio de push (Chromium sin Google,
    // algunos modos privados) falla en `subscribe` con AbortError.
    const msj = e instanceof DOMException && e.name === 'AbortError'
      ? `El navegador no pudo suscribirse a su servicio de push (${e.message}).`
      : e instanceof Error ? e.message : 'No se pudo activar.';
    ponerCerrado('error', msj);
  }
}

export async function desactivarAvisosCerrado(): Promise<void> {
  try {
    localStorage.removeItem(PREF_CERRADO);
  } catch {
    // Nada que borrar.
  }
  try {
    await pedir('DELETE', '/v1/push');
  } catch {
    // Sin red: igual se borra la suscripción aquí, y sin ella el servicio de
    // push contesta 410 y el servidor borra el endpoint en el primer intento.
  }
  await bajarSuscripcion();
  ponerCerrado(HAY_PUSH ? 'apagado' : 'sin-soporte');
}

async function bajarSuscripcion(): Promise<void> {
  if (!HAY_PUSH) return;
  try {
    localStorage.removeItem(PREF_CERRADO);
    const reg = await navigator.serviceWorker.getRegistration(BASE);
    await (await reg?.pushManager.getSubscription())?.unsubscribe();
  } catch {
    // Sin service worker no hay suscripción que borrar.
  }
}

function avisar(m: Mensaje): void {
  if (!('Notification' in window) || Notification.permission !== 'granted') return;
  if (!document.hidden && abierta === m.conversacionId) return;
  const c = estado.conversaciones.find((x) => x.id === m.conversacionId);
  const esGrupo = c?.tipo === 'grupo';
  // Los mismos textos que la app.
  const [titulo_, cuerpo] = !estado.avisos.mostrarQuien
    ? ['wtfuck', 'Tienes un mensaje nuevo']
    : c?.tipo === 'canal'
      ? [titulo(c), 'Publicación nueva']
      : esGrupo
      ? [c ? titulo(c) : 'Grupo', `@${m.autor} escribió en el grupo`]
      : [`@${m.autor}`, 'Te escribió'];
  try {
    const n = new Notification(titulo_, { body: cuerpo, tag: m.conversacionId });
    n.onclick = () => {
      window.focus();
      alTocarAviso(m.conversacionId);
      n.close();
    };
  } catch {
    // Algunos navegadores solo avisan desde un service worker.
  }
}

// ---------------------------------------------------------------------------
//  Cambio de identidad
// ---------------------------------------------------------------------------
//
// Igual que la app: se confía al primer uso y, si la identidad de un aparato
// cambia, se avisa en el chat. Puede ser una reinstalación o un aparato nuevo;
// si no, alguien en el medio. Comparar la huella es lo único que lo descarta.

async function revisarIdentidad(conversacionId: string, dispositivo: string, username: string): Promise<void> {
  if (!(await cripto.identidadCambio(dispositivo))) return;
  const c = estado.conversaciones.find((x) => x.id === conversacionId);
  if (!c || c.identidadCambio?.some((x) => x.dispositivo === dispositivo)) return;
  const nuevo = { ...c, identidadCambio: [...(c.identidadCambio ?? []), { dispositivo, username }] };
  await publicarConversaciones(estado.conversaciones.map((x) => (x.id === c.id ? nuevo : x)));
}

export async function identidadRevisada(conversacionId: string): Promise<void> {
  const c = estado.conversaciones.find((x) => x.id === conversacionId);
  if (!c?.identidadCambio?.length) return;
  for (const d of c.identidadCambio) await cripto.identidadVista(d.dispositivo);
  await publicarConversaciones(estado.conversaciones.map((x) => (x.id === c.id ? { ...x, identidadCambio: [] } : x)));
}

/** Las huellas con cada aparato de la otra persona, para comparar en voz alta. */
export async function huellasDe(conversacionId: string): Promise<{ username: string; etiqueta: string; digitos: string }[]> {
  const ds = await destinos(conversacionId, true);
  const s = estado.sesion!;
  const out: { username: string; etiqueta: string; digitos: string }[] = [];
  for (const d of ds) {
    if (d.usuarioId === s.usuarioId) continue;
    try {
      const h = await cripto.huella(s.usuarioId, d.usuarioId, d.dispositivoId);
      out.push({ username: d.username, etiqueta: d.etiqueta, digitos: h.digitos });
    } catch {
      // Sin sesión con ese aparato todavía: no hay identidad que comparar.
    }
  }
  return out;
}

// ---------------------------------------------------------------------------
//  Leer
// ---------------------------------------------------------------------------

let abierta: string | null = null;

export async function abrirConversacion(id: string | null): Promise<void> {
  abierta = id;
  if (id) {
    await limpiarVencidos().catch(() => undefined);
    await marcarLeida(id);
  }
}

// Barrido periódico de mensajes temporales vencidos mientras la pestaña vive.
setInterval(() => { if (estado.sesion) void limpiarVencidos().catch(() => undefined); }, 30_000);

async function marcarLeida(conversacionId: string): Promise<void> {
  if (!soyTitular) {
    canal?.postMessage({ tipo: 'leer', conversacionId } satisfies MensajeCanal);
    return;
  }
  const sinLeer = (estado.mensajes[conversacionId] ?? []).filter((m) => !m.esMio && !m.leidoPorMi);
  const c = estado.conversaciones.find((x) => x.id === conversacionId);
  if (c && c.noLeidos) await publicarConversaciones(estado.conversaciones.map((x) => (x.id === conversacionId ? { ...x, noLeidos: 0 } : x)));
  if (!sinLeer.length) return;
  if (mandar({ type: 'acuse_lectura', conversacionId, mensajeIds: sinLeer.map((m) => m.id).slice(0, 200) })) {
    for (const m of sinLeer) await actualizarMensaje(m.id, { leidoPorMi: true });
  }
}

// ---------------------------------------------------------------------------
//  Enviar
// ---------------------------------------------------------------------------

function siguienteHora(conversacionId: string): number {
  const ultimos = estado.mensajes[conversacionId] ?? [];
  const ultimo = ultimos.length ? ultimos[ultimos.length - 1].creadoEn : 0;
  return Math.max(ahora(), ultimo + 1);
}

function pedirDespacho(): void {
  if (soyTitular) void despachar();
  else canal?.postMessage({ tipo: 'despachar' } satisfies MensajeCanal);
}

export async function enviarTexto(conversacionId: string, cuerpo: string, citado?: Mensaje): Promise<void> {
  const s = estado.sesion;
  if (!s || !cuerpo.trim()) return;
  await guardarMensaje({
    id: nuevoId(), conversacionId, autor: s.username, esMio: true, texto: cuerpo,
    creadoEn: siguienteHora(conversacionId), estado: 'pendiente', leidoPorMi: true,
    // Como la app: solo se cita dentro de la misma conversación.
    cita: citado && citado.conversacionId === conversacionId
      ? { id: citado.id, texto: (citado.texto || citado.adjunto?.nombre || '').slice(0, 140), autor: citado.autor }
      : undefined,
  });
  pedirDespacho();
}

/**
 * Un archivo: se prepara, se cifra, se sube DIRECTO al almacén con la URL
 * firmada (los bytes no pasan por el servidor, como en la app) y recién
 * entonces sale el mensaje con la clave.
 */
/** Una nota de voz: un archivo de clase `nota_voz`, con su onda y su duración. */
export const enviarNotaDeVoz = (conversacionId: string, n: NotaGrabada) => enviarArchivo(conversacionId, n.archivo, '', n);

/**
 * Responder o reaccionar a un estado: un mensaje directo al autor que cita la
 * historia. Abre (o reusa) el chat directo con esa persona y manda el texto.
 */
export async function responderHistoria(autorUsername: string, cita: CitaHistoria, cuerpo: string): Promise<void> {
  const s = estado.sesion;
  const t = cuerpo.trim();
  if (!s || !t) return;
  const convId = await empezarChat(autorUsername);
  await guardarMensaje({
    id: nuevoId(), conversacionId: convId, autor: s.username, esMio: true, texto: t,
    creadoEn: siguienteHora(convId), estado: 'pendiente', leidoPorMi: true, citaHistoria: cita,
  });
  pedirDespacho();
}

export async function enviarArchivo(conversacionId: string, f: File, pie: string, voz?: NotaGrabada): Promise<void> {
  const s = estado.sesion;
  if (!s) return;
  const clase: Clase = voz ? 'nota_voz' : claseDe(f.type);
  let datos: ArrayBuffer;
  let mime = f.type || 'application/octet-stream';
  let ancho = 0;
  let alto = 0;
  let miniatura = '';
  let duracionMs = voz?.duracionMs ?? 0;
  if (clase === 'imagen') {
    const p = await prepararImagen(f);
    ({ datos, mime, ancho, alto, miniatura } = p);
  } else {
    datos = await f.arrayBuffer();
    if (clase === 'video') ({ ancho, alto, duracionMs, miniatura } = await prepararVideo(f));
  }
  if (datos.byteLength + SOBRECOSTO > LIMITES[clase]) {
    throw new Error(`El límite para ${clase} es ${tamanoLegible(LIMITES[clase])}.`);
  }
  const id = nuevoId();
  const adj: AdjuntoLocal = {
    clase, mime, nombre: nombreSeguro(f.name), bytes: datos.byteLength, ancho, alto, duracionMs,
    miniatura, onda: voz?.onda, unaVez: false, spoiler: false, listo: false,
  };
  await guardarMensaje({
    id, conversacionId, autor: s.username, esMio: true, texto: pie, adjunto: adj,
    creadoEn: siguienteHora(conversacionId), estado: 'pendiente', leidoPorMi: true,
  });
  // Lo mío se ve al instante, sin bajarlo de vuelta.
  cambiar({ archivos: { ...estado.archivos, [id]: { estado: 'listo', url: URL.createObjectURL(new Blob([datos], { type: mime })) } } });
  try {
    const c = await cifrarArchivo(datos);
    const r = await pedir<{ adjuntoId: string; urlSubida: string }>('POST', '/v1/adjuntos', {
      conversacionId, historiaId: null, clase, bytes: c.cifrado.byteLength, mime, nombre: adj.nombre, ancho, alto, duracionMs,
    });
    const subida = await fetch(r.urlSubida, { method: 'PUT', body: c.cifrado, headers: { 'Content-Type': 'application/octet-stream' } });
    if (!subida.ok) throw new Error(`El almacén rechazó el archivo (${subida.status}).`);
    await pedir('POST', `/v1/adjuntos/${r.adjuntoId}/confirmar`);
    await actualizarMensaje(id, { adjunto: { ...adj, adjuntoId: r.adjuntoId, clave: c.clave, nonce: c.nonce, listo: true } });
    pedirDespacho();
  } catch (x) {
    await actualizarMensaje(id, { estado: 'fallido', motivo: x instanceof Error ? x.message : 'No se pudo subir el archivo.' });
  }
}

/** Baja, verifica y descifra un archivo. Queda en memoria, nunca en la bóveda. */
export async function descargar(m: Mensaje): Promise<void> {
  const a = m.adjunto;
  if (!a?.adjuntoId || !a.clave || !a.nonce || estado.archivos[m.id]) return;
  const poner = (x: Archivo) => cambiar({ archivos: { ...estado.archivos, [m.id]: x } });
  poner({ estado: 'bajando' });
  try {
    const info = await pedir<{ urlDescarga: string }>('GET', `/v1/adjuntos/${a.adjuntoId}`);
    const r = await fetch(info.urlDescarga);
    if (!r.ok) throw new Error(`No se pudo bajar (${r.status}).`);
    const claro = await descifrarArchivo(await r.arrayBuffer(), a.clave, a.nonce);
    poner({ estado: 'listo', url: URL.createObjectURL(new Blob([claro], { type: mimeParaReproducir(a.mime, a.nombre) })) });
  } catch (x) {
    poner({ estado: 'error', error: x instanceof Error ? x.message : 'No se pudo bajar.' });
  }
}

/** Editar: el servidor lo autoriza y la edición viaja cifrada, como en la app. */
export async function editar(m: Mensaje, nuevo: string): Promise<void> {
  if (!m.esMio || m.retirado || !nuevo.trim() || nuevo === m.texto) return;
  await pedir('POST', `/v1/mensajes/${m.id}/editar`);
  await actualizarMensaje(m.id, { texto: nuevo, editado: true });
  // Sin registrar: no es un mensaje nuevo, es el cambio de uno que existe.
  await cifrarYMandar(m.conversacionId, nuevoId(), edicion(m.id, nuevo), ahora());
}

/** "Eliminar para todos". El servidor decide si se puede. */
export async function retirar(m: Mensaje): Promise<void> {
  await pedir('POST', `/v1/mensajes/${m.id}/retirar`);
  await actualizarMensaje(m.id, { retirado: true, texto: '', adjunto: undefined, cita: undefined });
}

/**
 * Reenviar un mensaje a otra conversación. Un reenvío es un mensaje NUEVO: el
 * texto se manda tal cual, y un adjunto se baja, se descifra y se vuelve a
 * subir cifrado para el destino (no se comparte la clave del original, que es
 * de otra conversación). Sin cita: el reenviado no responde a nada en el
 * destino.
 */
export async function reenviar(m: Mensaje, destinoId: string): Promise<void> {
  // Las tarjetas no se reenvían: una encuesta reenviada no tendría sus votos,
  // y la ubicación de otro no es mía para repartir.
  if (m.retirado || m.especial || m.sistema || m.oculto) return;
  if (m.adjunto) {
    const adj = m.adjunto;
    if (!estado.archivos[m.id]?.url) await descargar(m);
    const info = estado.archivos[m.id];
    if (info?.estado === 'error') throw new Error(info.error || 'No se pudo bajar el archivo.');
    if (!info?.url) throw new Error('No se pudo preparar el archivo para reenviar.');
    const blob = await (await fetch(info.url)).blob();
    const file = new File([blob], adj.nombre || 'archivo', { type: adj.mime || blob.type });
    if (adj.clase === 'nota_voz') {
      await enviarNotaDeVoz(destinoId, { archivo: file, onda: adj.onda ?? '', duracionMs: adj.duracionMs ?? 0 });
    } else {
      await enviarArchivo(destinoId, file, '');
    }
  } else if (m.texto.trim()) {
    await enviarTexto(destinoId, m.texto);
  }
}

/**
 * Mensajes temporales: cambia el temporizador de la conversación (null/0 =
 * desactivar). El servidor avisa a los dos lados; cada cliente borra sus
 * propios mensajes al vencer. Lo ya escrito no cambia.
 */
export async function cambiarTemporales(conversacionId: string, segundos: number | null): Promise<void> {
  const valor = segundos && segundos > 0 ? segundos : null;
  await pedir('PUT', `/v1/conversaciones/${conversacionId}/temporales`, { segundos: valor });
  await publicarConversaciones(
    estado.conversaciones.map((c) => (c.id === conversacionId ? { ...c, temporalesSegundos: valor ?? 0 } : c)),
  );
}

/** Borra los mensajes temporales cuyo plazo ya venció (de memoria y bóveda). */
export async function limpiarVencidos(): Promise<void> {
  const ahora = Date.now();
  const vencidos = [...porId.values()].filter((m) => m.venceEn && m.venceEn <= ahora);
  if (!vencidos.length) return;
  for (const m of vencidos) {
    porId.delete(m.id);
    await borrar('mensajes', claveMsj(m));
  }
  const afectadas = new Set(vencidos.map((m) => m.conversacionId));
  const mensajes = { ...estado.mensajes };
  for (const conv of afectadas) mensajes[conv] = (mensajes[conv] ?? []).filter((m) => !(m.venceEn && m.venceEn <= ahora));
  cambiar({ mensajes });
  avisarCambio();
}

/**
 * Una publicación nueva en un canal: no es un mensaje (vive en el servidor),
 * así que solo se mueve la lista, se avisa y la vista abierta recarga.
 */
async function publicacionNueva(canal: string, autor: string, extracto: string, creadoEn: number): Promise<void> {
  if (!estado.conversaciones.some((c) => c.id === canal)) await sincronizarConversaciones().catch(() => undefined);
  const convs = estado.conversaciones.map((c) => c.id !== canal ? c : {
    ...c,
    noLeidos: c.noLeidos + (abierta === canal ? 0 : 1),
    ultimo: { texto: extracto, creadoEn, esMio: false },
  });
  await publicarConversaciones(convs);
  cambiar({ canalesNuevos: { ...estado.canalesNuevos, [canal]: (estado.canalesNuevos[canal] ?? 0) + 1 } });
  avisar({ id: nuevoId(), conversacionId: canal, autor, esMio: false, texto: '', creadoEn, estado: 'entregado' });
}

/** Una reacción por persona: otra reemplaza la anterior; la misma la quita. */
export async function reaccionar(m: Mensaje, emoji: string): Promise<void> {
  const ya = m.reacciones?.some((r) => r.emoji === emoji && r.mia) ?? false;
  const meta = await pedir<{ reacciones: Reaccion[] }>('POST', '/v1/mensajes/reaccion', { mensajeId: m.id, emoji, poner: !ya });
  await actualizarMensaje(m.id, { reacciones: meta.reacciones });
}

async function refrescarReacciones(mensajeId: string): Promise<void> {
  if (!porId.has(mensajeId)) return;
  const meta = await pedir<{ reacciones: Reaccion[] }>('GET', `/v1/mensajes/${mensajeId}`);
  await actualizarMensaje(mensajeId, { reacciones: meta.reacciones });
}

// ---------------------------------------------------------------------------
//  Módulo M: ubicaciones, encuestas, eventos y pedidos (como el Repositorio)
// ---------------------------------------------------------------------------

type CargaViva = Extract<CargaEspecial, { type: typeof TIPO_UBICACION_VIVA }>;

/**
 * Una posición nueva de un compartido en vivo.
 *
 * Se descarta la que llega sin su mensaje (se adelantó al que abre el
 * compartido), la de un compartido ya cortado, y la vieja (secuencia menor o
 * igual: un reintento tardío movería el punto hacia atrás).
 *
 * DIFERENCIA con la app: solo cuenta si la manda QUIEN abrió el compartido. La
 * app no lo mira, y cualquiera del grupo podría mover el punto de otro.
 */
async function aplicarUbicacionViva(c: CargaViva, autor: string): Promise<void> {
  const m = porId.get(c.mensajeId);
  const actual = m?.especial;
  if (!m || actual?.type !== TIPO_UBICACION_VIVA || m.autor.toLowerCase() !== autor.toLowerCase()) return;
  if (actual.hasta <= 0 || c.secuencia <= actual.secuencia) return;
  await actualizarMensaje(m.id, { especial: { ...c, recibidaEn: Date.now() } });
}

/** Se dejó de compartir antes de tiempo: `hasta` = 0, que no es una fecha y nada lo revive. */
async function terminarUbicacionViva(mensajeId: string, autor: string): Promise<void> {
  const m = porId.get(mensajeId);
  const actual = m?.especial;
  if (!m || actual?.type !== TIPO_UBICACION_VIVA || m.autor.toLowerCase() !== autor.toLowerCase()) return;
  await actualizarMensaje(m.id, { especial: { ...actual, hasta: 0 } });
}

/** Las líneas de la app (PrivacidadAvanzada.kt), para que los dos digan lo mismo. */
export const PrivacidadAvanzada = {
  lineaMia: (activar: boolean) => activar
    ? 'Activaste la privacidad avanzada: nadie puede exportar este chat ni capturar la pantalla.'
    : 'Desactivaste la privacidad avanzada.',
  lineaDe: (autor: string, activar: boolean) => activar
    ? `@${autor} activó la privacidad avanzada: nadie puede exportar este chat ni capturar la pantalla.`
    : `@${autor} desactivó la privacidad avanzada.`,
  /** Si la marca `a` va después de `b`: hora mayor o, si empatan, id mayor. */
  despuesDe: (a: { en: number; id: string }, b?: { en: number; id: string }) => !b || a.en > b.en || (a.en === b.en && a.id > b.id),
};

/**
 * Un cambio de privacidad avanzada que llegó. Se aplica si es posterior al
 * último aplicado (así todos terminan igual aunque lleguen cruzados); la línea
 * se guarda igual, porque el cambio pasó aunque otro lo haya pisado.
 */
async function recibirPrivacidad(e: Extract<Bajada, { type: 'entrega' }>, id: string, activar: boolean, esMio: boolean): Promise<void> {
  if (!estado.conversaciones.some((c) => c.id === e.conversacionId)) await sincronizarConversaciones().catch(() => undefined);
  const c = estado.conversaciones.find((x) => x.id === e.conversacionId);
  if (!c) return;
  const marca = { en: e.creadoEn, id };
  if (PrivacidadAvanzada.despuesDe(marca, c.privacidadMarca)) {
    await publicarConversaciones(estado.conversaciones.map((x) => (x.id === c.id ? { ...x, privacidadAvanzada: activar, privacidadMarca: marca } : x)));
  }
  // Sin aviso ni "no leído": lo que cambia se ve al abrir el chat.
  await guardarMensaje({
    id, conversacionId: c.id, autor: e.origenUsername, esMio, sistema: true, leidoPorMi: true,
    texto: esMio ? PrivacidadAvanzada.lineaMia(activar) : PrivacidadAvanzada.lineaDe(e.origenUsername, activar),
    creadoEn: e.creadoEn, estado: 'entregado',
  });
}

/** Encola una carga con estructura como un mensaje más: hereda cola, reintento y permiso. */
async function encolarEspecial(conversacionId: string, carga: CargaEspecial): Promise<string> {
  const s = estado.sesion;
  if (!s) throw new Error('Sin sesión.');
  const id = nuevoId();
  await guardarMensaje({
    id, conversacionId, autor: s.username, esMio: true, texto: resumenEspecial(carga), especial: carga,
    clase: claseDeCarga(carga), creadoEn: siguienteHora(conversacionId), estado: 'pendiente', leidoPorMi: true,
  });
  pedirDespacho();
  return id;
}

/**
 * Manda una ubicación de UNA vez. `conMapa` es el permiso de quien la manda
 * para que del otro lado se pidan baldosas a un tercero: por defecto, no. Si
 * contesta un pedido, lo marca contestado (solo aquí: no viaja).
 */
export async function enviarUbicacion(
  conversacionId: string, lat: number, lon: number, precisionM: number, etiqueta: string, conMapa: boolean, pedidoId?: string,
): Promise<void> {
  if (!Number.isFinite(lat) || !Number.isFinite(lon) || Math.abs(lat) > 90 || Math.abs(lon) > 180) {
    throw new Error('Esa posición no es válida.');
  }
  await encolarEspecial(conversacionId, ubicacion(lat, lon, precisionM, etiqueta.trim().slice(0, 80), conMapa));
  const pedido = pedidoId ? porId.get(pedidoId) : undefined;
  if (pedido?.pedidoUbicacion && !pedido.esMio) {
    await actualizarMensaje(pedido.id, { pedidoUbicacion: { contestadoEn: Date.now() } });
  }
}

/** Si en este chat se ofrece pedir la ubicación: solo en directas (PedidosUbicacion.sePuedePedir). */
export const sePuedePedirUbicacion = (c: ConversacionResumen) => c.tipo === 'directa' && !c.esSolicitud;

/** "¿Me compartes tu ubicación?": un texto con tarjeta. El servidor ve un texto más. */
export async function pedirUbicacion(conversacionId: string): Promise<void> {
  const s = estado.sesion;
  const c = estado.conversaciones.find((x) => x.id === conversacionId);
  if (!s || !c) return;
  if (!sePuedePedirUbicacion(c)) throw new Error('Solo se puede pedir la ubicación en un chat directo.');
  await guardarMensaje({
    id: nuevoId(), conversacionId, autor: s.username, esMio: true, texto: TEXTO_PEDIDO_UBICACION,
    pedidoUbicacion: { contestadoEn: 0 }, creadoEn: siguienteHora(conversacionId), estado: 'pendiente', leidoPorMi: true,
  });
  pedirDespacho();
}

/**
 * Lo mismo que decide la app al armar la hoja de adjuntar. Es cortesía: el
 * permiso real lo comprueba el servidor al registrar (403 si no). Encuestas:
 * cualquiera que escriba, menos en canales. Eventos: jerarquía 50 (moderador).
 */
export const puedeCrearEncuesta = (c: ConversacionResumen) => c.tipo !== 'canal' && !c.esSolicitud;
export const puedeCrearEvento = (c: ConversacionResumen) => c.tipo !== 'canal' && !c.esSolicitud && (c.miJerarquia ?? 0) >= 50;

/** Crea una encuesta. Las opciones se limpian aquí, como en la app: vacías y repetidas romperían el recuento. */
export async function crearEncuesta(conversacionId: string, pregunta: string, opciones: string[], multiple: boolean, cierraEn = 0): Promise<void> {
  const limpias = [...new Set(opciones.map((o) => o.trim()).filter((o) => o))];
  if (limpias.length < 2 || limpias.length > TopesConsulta.OPCIONES) {
    throw new Error(`Una encuesta necesita entre 2 y ${TopesConsulta.OPCIONES} opciones distintas.`);
  }
  if (!pregunta.trim()) throw new Error('La encuesta necesita una pregunta.');
  if (cierraEn && cierraEn <= Date.now()) throw new Error('El cierre tiene que ser en el futuro.');
  await encolarEspecial(conversacionId, encuesta(pregunta.trim().slice(0, 200), limpias.map((o) => o.slice(0, 100)), multiple, cierraEn));
}

export async function crearEvento(conversacionId: string, titulo: string, cuandoMs: number, lugar: string, nota: string): Promise<void> {
  if (!titulo.trim()) throw new Error('El evento necesita un título.');
  if (!Number.isFinite(cuandoMs) || cuandoMs <= 0) throw new Error('Elige cuándo es.');
  await encolarEspecial(conversacionId, evento(titulo.trim().slice(0, 120), cuandoMs, lugar.trim().slice(0, 120), nota.trim().slice(0, 280)));
}

/**
 * Vota, o retira el voto con una lista vacía. El voto propio se guarda ANTES
 * de mandarlo (la barra se mueve ya) y sale por la cola como un sobre oculto.
 */
export async function votar(m: Mensaje, opciones: number[]): Promise<void> {
  const s = estado.sesion;
  if (!s || (m.especial?.type !== TIPO_ENCUESTA && m.especial?.type !== TIPO_EVENTO)) return;
  await guardarVoto({ consultaId: m.id, votante: s.username, opciones, creadoEn: ahora(), conversacionId: m.conversacionId });
  await guardarMensaje({
    id: nuevoId(), conversacionId: m.conversacionId, autor: s.username, esMio: true, texto: '', oculto: true,
    voto: voto(m.id, opciones), clase: ClaseContenido.VOTO, creadoEn: siguienteHora(m.conversacionId), estado: 'pendiente', leidoPorMi: true,
  });
  pedirDespacho();
}

// --- señalizacion de llamadas (modulo K): lo usa llamadas.ts ---

/** El socket recibio una carga de llamada; llamadas.ts se registra aqui. */
let onSenalLlamada:
  | ((conversacionId: string, origenDispositivo: string, origenUsername: string, carga: Carga) => void)
  | null = null;
export function registrarSenalLlamada(
  fn: (conversacionId: string, origenDispositivo: string, origenUsername: string, carga: Carga) => void,
): void {
  onSenalLlamada = fn;
}

/** Cifra y manda una carga de señalizacion a los dispositivos de la conversacion. */
export async function enviarSenalLlamada(conversacionId: string, carga: Carga): Promise<void> {
  await cifrarYMandar(conversacionId, nuevoId(), carga, Date.now());
}

/** La sesion actual (para llamadas.ts: mi usuario y dispositivo). */
export function miSesion(): Sesion | null {
  return estado.sesion;
}

let despachando = false;

/** Manda lo pendiente, en orden. Sin red, espera a la próxima conexión. */
async function despachar(): Promise<void> {
  if (despachando) return;
  despachando = true;
  try {
    // Un archivo que todavía se está subiendo espera: el mensaje lleva su clave.
    const pendientes = [...porId.values()]
      .filter((m) => m.esMio && m.estado === 'pendiente' && (!m.adjunto || m.adjunto.listo))
      .sort((a, b) => a.creadoEn - b.creadoEn);
    for (const m of pendientes) {
      if (!ws || ws.readyState !== WebSocket.OPEN) return;
      try {
        await despacharUno(m);
      } catch (x) {
        if (x instanceof ErrorApi && x.estado === 429) {
          setTimeout(() => void despachar(), 10_000);
          return;
        }
        if (x instanceof ErrorApi && x.estado >= 400 && x.estado < 500) {
          await actualizarMensaje(m.id, { estado: 'fallido', motivo: x.message });
          continue;
        }
        return; // red: se reintenta al reconectar
      }
    }
  } finally {
    despachando = false;
  }
}

interface Distribucion { distId: string; repartidaA: string[]; pendienteA?: string[] }
const destinosCache = new Map<string, { hasta: number; lista: Destino[] }>();
const enVuelo = new Map<string, { conversacionId: string; repartirA: string[] }>();

async function destinos(conversacionId: string, forzar = false): Promise<Destino[]> {
  const c = destinosCache.get(conversacionId);
  if (!forzar && c && c.hasta > Date.now()) return c.lista;
  const r = await pedir<{ destinos: Destino[] }>('GET', `/v1/conversaciones/${conversacionId}/destinos`);
  destinosCache.set(conversacionId, { hasta: Date.now() + 30_000, lista: r.destinos });
  return r.destinos;
}

async function asegurarSesion(d: Destino, conversacionId: string): Promise<boolean> {
  if (await cripto.tieneSesion(d.dispositivoId)) return true;
  try {
    const p = await pedir<PaqueteClaves>('GET', `/v1/claves/dispositivo/${d.dispositivoId}`);
    await cripto.abrirSesion(d.dispositivoId, p);
    await revisarIdentidad(conversacionId, d.dispositivoId, d.username);
    return true;
  } catch (x) {
    console.warn(`sin sesión con ${d.username} (${d.etiqueta})`, x);
    return false;
  }
}

/** Los destinatarios (dispositivos) a los que puede ir una historia ahora. */
export async function destinosHistoria(): Promise<Destino[]> {
  const r = await pedir<{ destinos: Destino[] }>('GET', '/v1/historias/destinos');
  return r.destinos;
}

/**
 * Cifra una carga de historia por pares (un sobre por dispositivo de la
 * audiencia), igual que la app. Devuelve las copias para POST .../{id}/sobres.
 */
export async function cifrarHistoriaPara(ds: Destino[], carga: Carga): Promise<CopiaCifrada[]> {
  const claro = aBytes(carga);
  const copias: CopiaCifrada[] = [];
  for (const d of ds) {
    if (!(await asegurarSesion(d, ''))) continue;
    const c = await cripto.cifrar(d.dispositivoId, claro);
    copias.push({ destinos: [d.dispositivoId], cuerpo: c.cuerpo, tipo: c.tipo });
  }
  return copias;
}

/** La sesión actual (username/dispositivo), para el módulo de historias. */
export const sesionActual = () => estado.sesion;

function cargaDe(m: Mensaje): Carga {
  if (m.voto) return m.voto;
  if (m.especial) return m.especial;
  const a = m.adjunto;
  if (a?.adjuntoId && a.clave && a.nonce) {
    return adjunto({
      adjuntoId: a.adjuntoId, clase: a.clase, clave: a.clave, nonce: a.nonce, mime: a.mime, nombre: a.nombre,
      bytes: a.bytes, ancho: a.ancho, alto: a.alto, duracionMs: a.duracionMs, pie: m.texto, miniatura: a.miniatura,
      onda: a.onda ?? '',
    });
  }
  const base = m.cita ? respuesta(m.texto, m.cita) : texto(m.texto);
  // Responder a un estado: el mensaje cita la historia (el autor ve a qué
  // contesta). Reutiliza el mismo sobre que un texto normal.
  if (m.citaHistoria) base.historia = m.citaHistoria;
  // Al final del objeto: en Kotlin es el último campo y, como es
  // EncodeDefault(NEVER), solo se escribe si está. Sale siempre en 0.
  if (m.pedidoUbicacion) base.pedidoUbicacion = { contestadoEn: 0 };
  return base;
}

async function despacharUno(m: Mensaje): Promise<void> {
  await pedir('POST', '/v1/mensajes', {
    mensajeId: m.id, conversacionId: m.conversacionId, respondeA: m.cita?.id ?? null, menciones: mencionesEn(m.texto),
    reenviadoDe: null, adjuntoId: m.adjunto?.adjuntoId ?? null,
    // Aquí el servidor comprueba `encuesta.crear` y `evento.crear`: sin
    // permiso responde 403 y el mensaje queda fallido con su motivo.
    clase: m.clase ?? ClaseContenido.TEXTO,
  });
  const r = await cifrarYMandar(m.conversacionId, m.id, cargaDe(m), m.creadoEn);
  if (r === 'sin-claves') {
    await actualizarMensaje(m.id, { estado: 'fallido', motivo: 'Nadie en esa conversación publicó sus claves todavía.' });
  }
}

/**
 * Cifra una carga para todos los aparatos de la conversación y la manda. Por
 * pares, o con clave de emisor en un grupo. No registra nada en el servidor:
 * eso lo hace quien llama, si corresponde.
 */
async function cifrarYMandar(conversacionId: string, sobreId: string, carga: Carga, creadoEn: number): Promise<'ok' | 'sin-claves'> {
  const s = estado.sesion!;
  const m = { conversacionId, id: sobreId, creadoEn };
  const conv = estado.conversaciones.find((c) => c.id === m.conversacionId);
  const ds = await destinos(m.conversacionId);
  const conSesion: Destino[] = [];
  for (const d of ds) if (await asegurarSesion(d, m.conversacionId)) conSesion.push(d);

  const copias: CopiaCifrada[] = [];
  let repartirA: string[] = [];

  if (conv?.tipo === 'grupo' && conSesion.length) {
    const guardada = await leer<Distribucion>('cuenta', `dist:${m.conversacionId}`);
    const vigentes = new Set(conSesion.map((d) => d.dispositivoId));
    const salieron = (guardada?.repartidaA ?? []).some((d) => !vigentes.has(d));
    const dist: Distribucion = !guardada || salieron ? { distId: nuevoId(), repartidaA: [] } : guardada;
    const skdm = await cripto.crearDistribucion(s.dispositivoId, dist.distId);
    const cuerpo = await cripto.cifrarGrupo(s.dispositivoId, dist.distId, aBytes(carga));
    await guardar('cuenta', `dist:${m.conversacionId}`, dist);
    const yaLaTienen = conSesion.filter((d) => dist.repartidaA.includes(d.dispositivoId));
    if (yaLaTienen.length) copias.push({ destinos: yaLaTienen.map((d) => d.dispositivoId), cuerpo, tipo: TIPO_CIFRADO.GRUPO });
    // Igual que la app: el que no tiene la clave la recibe junto con el
    // mensaje, por pares y SIN relleno.
    const envuelto = aBytes({ type: 'com.wtfuck.protocol.Carga.ConClaveGrupo', distribucion: skdm, interior: carga }, false);
    for (const d of conSesion.filter((x) => !dist.repartidaA.includes(x.dispositivoId))) {
      const c = await cripto.cifrar(d.dispositivoId, envuelto);
      copias.push({ destinos: [d.dispositivoId], cuerpo: c.cuerpo, tipo: c.tipo });
      repartirA.push(d.dispositivoId);
    }
  } else {
    const claro = aBytes(carga);
    for (const d of conSesion) {
      const c = await cripto.cifrar(d.dispositivoId, claro);
      copias.push({ destinos: [d.dispositivoId], cuerpo: c.cuerpo, tipo: c.tipo });
    }
    repartirA = [];
  }

  if (!copias.length && ds.length) return 'sin-claves';
  // DIFERENCIA con la app: la clave de emisor se da por repartida cuando el
  // servidor ACEPTA el envío, no cuando el socket lo escribe.
  enVuelo.set(m.id, { conversacionId: m.conversacionId, repartirA });
  if (!mandar({ type: 'enviar', sobreId: m.id, conversacionId: m.conversacionId, creadoEn: m.creadoEn, copias })) {
    enVuelo.delete(m.id);
    throw new Error('sin socket');
  }
  return 'ok';
}

async function confirmarEnvio(sobreId: string, sinCopia: string[]): Promise<void> {
  const v = enVuelo.get(sobreId);
  enVuelo.delete(sobreId);
  // Un voto ya salido no tiene nada más que esperar: no se guarda para siempre.
  const oculto = porId.get(sobreId);
  if (oculto?.oculto) await quitarMensaje(oculto);
  else await actualizarMensaje(sobreId, { estado: 'enviado' });
  if (sinCopia.length) {
    // DIFERENCIA con la app: no se reenvía el mensaje entero (puede ser un
    // aparato sin claves, y eso daría un bucle). Se refrescan los destinos
    // para el próximo.
    if (v) destinosCache.delete(v.conversacionId);
  }
  if (v && v.repartirA.length) {
    const d = await leer<Distribucion>('cuenta', `dist:${v.conversacionId}`);
    if (d) await guardar('cuenta', `dist:${v.conversacionId}`, { ...d, repartidaA: [...new Set([...d.repartidaA, ...v.repartirA])] });
  }
}

/** Los 60 dígitos para comparar con el teléfono del otro. */
export async function huellaCon(otroUsuarioId: string, otroDispositivo: string) {
  return cripto.huella(estado.sesion!.usuarioId, otroUsuarioId, otroDispositivo);
}
