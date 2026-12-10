import { Fragment, useEffect, useLayoutEffect, useMemo, useRef, useState, useSyncExternalStore, type FormEvent, type KeyboardEvent } from 'react';
import {
  abrirConversacion, activarAvisosCerrado, decidirSolicitud, soyElUnicoAparato, avisosConQuien, desactivarAvisosCerrado, cerrarAviso, cuandoSeToqueUnAviso, descargar, editar, enviarArchivo, enviarNotaDeVoz, enviarTexto,
  cambiarTemporales, huellasDe, identidadRevisada, motor, pedirPermisoDeAvisos, reaccionar, reenviar, retirar, salir, titulo, vincular,
  empezarChat, pedirUbicacion, puedeCrearEncuesta, puedeCrearEvento, sePuedePedirUbicacion,
  type Conexion, type Conversacion, type Mensaje,
} from './datos/motor';
import {
  ContadorHilo, DialogoEncuesta, DialogoEvento, DialogoHilo, DialogoUbicacion, TarjetaContacto, TarjetaEncuesta, TarjetaEvento,
  TarjetaLlamada, TarjetaPedido, TarjetaUbicacion, TarjetaViva,
} from './Especiales';
import { Hilos } from './datos/hilos';
import { tamanoLegible } from './datos/archivos';
import { DuracionMensaje } from './datos/protocolo';
import { Canal, DescubrirCanales } from './Canal';
import { AvisoIos, CodigoNuevo, Invitaciones, Recuperar, Registro, usarModoRegistro } from './Entrada';
import { NuevoChat } from './Contactos';
import { decodificarOnda, Grabacion, mimeDeGrabacion } from './datos/grabadora';
import { ErrorApi } from './datos/api';
import { Avatar } from './Avatar';
import { fotoDeConversacion } from './datos/avatares';
import { CapaLlamada } from './Llamada';
import { iniciarLlamada } from './datos/llamadas';
import { PanelGifs } from './Gifs';
import { PanelStickers } from './Stickers';
import { Social } from './Social';
import { Opinion } from './Opinion';
import { AvisoEstafa, ConfirmarBloqueo, DenunciarPersona, TarjetaContexto, usarDesconocido } from './Desconocido';
import { alertaEstafasActiva, fijarAlertaEstafas } from './datos/contexto';

const usarMotor = () => useSyncExternalStore(motor.suscribir, motor.instantanea);

/**
 * ¿El cursor está escribiendo una mención? Devuelve dónde empieza la `@` y lo
 * tecleado después, para ofrecer el selector y luego reemplazarlo. Solo cuenta
 * si la `@` está al principio o tras un espacio, y no hay espacios hasta el
 * cursor.
 */
export function detectarMencion(texto: string, cursor: number): { desde: number; prefijo: string } | null {
  const antes = texto.slice(0, cursor);
  const m = /(^|\s)@([a-zA-Z0-9._-]*)$/.exec(antes);
  if (!m) return null;
  const prefijo = m[2];
  return { desde: cursor - prefijo.length - 1, prefijo: prefijo.toLowerCase() };
}

export function App() {
  const e = usarMotor();
  // El código de recuperación de una cuenta recién creada: se muestra encima
  // de la app, una sola vez, y no se cierra sin confirmar que se guardó.
  const [codigoNuevo, setCodigoNuevo] = useState<string | null>(null);
  return (
    <>
      {e.aviso && (
        <div className="aviso" role="status">
          <span>{e.aviso}</span>
          <button onClick={cerrarAviso} aria-label="Cerrar aviso">Entendido</button>
        </div>
      )}
      {e.sesion ? <Principal /> : <Entrada onCodigo={setCodigoNuevo} />}
      {e.sesion && codigoNuevo && <CodigoNuevo codigo={codigoNuevo} onListo={() => setCodigoNuevo(null)} />}
      {e.sesion && <CapaLlamada />}
    </>
  );
}

// ---------------------------------------------------------------------------
//  Vincular
// ---------------------------------------------------------------------------

function nombreDelNavegador(): string {
  const ua = navigator.userAgent;
  const nav = /Edg\//.test(ua) ? 'Edge' : /Firefox\//.test(ua) ? 'Firefox' : /Chrome\//.test(ua) ? 'Chrome' : /Safari\//.test(ua) ? 'Safari' : 'Navegador';
  const so = /Windows/.test(ua) ? 'Windows' : /Mac OS/.test(ua) ? 'macOS' : /Android/.test(ua) ? 'Android' : /Linux/.test(ua) ? 'Linux' : '';
  return so ? `${nav} en ${so}` : nav;
}

type Pestana = 'crear' | 'vincular' | 'recuperar';

/** Entrar a wtfuck desde la web: crear la cuenta, vincular el navegador a un teléfono, o recuperar. */
function Entrada({ onCodigo }: { onCodigo: (c: string) => void }) {
  const modo = usarModoRegistro();
  const conInvitacion = new URLSearchParams(location.search).has('invitacion');
  const [pestana, setPestana] = useState<Pestana>(conInvitacion ? 'crear' : 'vincular');
  const puedeCrear = !!modo?.registroWeb;
  const actual: Pestana = pestana === 'crear' && modo && !puedeCrear ? 'vincular' : pestana;
  return (
    <main className="vincular">
      <h1 className="marca">wtfuck</h1>
      <AvisoIos />
      <div className="pestanas" role="tablist">
        {puedeCrear && (
          <button role="tab" aria-selected={actual === 'crear'} className={actual === 'crear' ? 'activa' : ''} onClick={() => setPestana('crear')}>Crear cuenta</button>
        )}
        <button role="tab" aria-selected={actual === 'vincular'} className={actual === 'vincular' ? 'activa' : ''} onClick={() => setPestana('vincular')}>Ya tengo la app</button>
        {puedeCrear && (
          <button role="tab" aria-selected={actual === 'recuperar'} className={actual === 'recuperar' ? 'activa' : ''} onClick={() => setPestana('recuperar')}>Recuperar</button>
        )}
      </div>
      {actual === 'crear' && <Registro etiquetaInicial={nombreDelNavegador()} captchaSitekey={modo?.captchaSitekey ?? ''} onCodigo={onCodigo} />}
      {actual === 'vincular' && <Vincular />}
      {actual === 'recuperar' && <Recuperar etiquetaInicial={nombreDelNavegador()} />}
      <Confianza />
    </main>
  );
}

function Vincular() {
  const [usuario, setUsuario] = useState('');
  const [codigo, setCodigo] = useState('');
  const [etiqueta, setEtiqueta] = useState(nombreDelNavegador);
  const [ocupado, setOcupado] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function enviar(ev: FormEvent) {
    ev.preventDefault();
    setOcupado(true);
    setError(null);
    try {
      await vincular(usuario, codigo, etiqueta.trim() || 'Navegador');
    } catch (x) {
      setError(x instanceof ErrorApi ? x.message : 'No se pudo vincular. Revisa la conexión.');
    } finally {
      setOcupado(false);
    }
  }

  return (
    <>
      <p className="sub">Usa tu cuenta del teléfono en este navegador, vinculándolo desde la app.</p>
      <ol className="pasos">
        <li>En el teléfono: <b>Perfil → Cuenta y seguridad → Ver mis dispositivos → Generar código</b>.</li>
        <li>Escribe aquí tu usuario y ese código. Vive cinco minutos.</li>
      </ol>
      <form onSubmit={enviar}>
        <label>Usuario
          <input value={usuario} onChange={(e) => setUsuario(e.target.value)} placeholder="@usuario" autoComplete="username" required />
        </label>
        <label>Código de vinculación
          <input
            value={codigo}
            onChange={(e) => setCodigo(e.target.value.toUpperCase())}
            placeholder="XXXX-XXXX"
            className="codigo"
            maxLength={9}
            autoComplete="one-time-code"
            required
          />
        </label>
        <label>Nombre de este navegador
          <input value={etiqueta} onChange={(e) => setEtiqueta(e.target.value)} maxLength={64} />
        </label>
        {error && <p className="error" role="alert">{error}</p>}
        <button type="submit" disabled={ocupado}>{ocupado ? 'Vinculando…' : 'Vincular este navegador'}</button>
      </form>
    </>
  );
}

/** El precio de la web, dicho donde se decide usarla. Ver docs/12-VERSION-WEB.md. */
function Confianza() {
  return (
    <details className="confianza">
      <summary>Qué cambia al usar la versión web</summary>
      <p>
        Los mensajes van cifrados de punta a punta igual que en el teléfono, y las claves de este navegador
        se guardan cifradas en él. La diferencia: en el navegador, el código de la página lo entrega el
        servidor cada vez que la abres. Si alguien tomara el servidor, podría entregar otro. En el teléfono
        eso no pasa, porque la app va firmada.
      </p>
      <p>
        Si lo vinculas a tu teléfono, la sesión dura 30 días y la puedes revocar desde la app cuando quieras.
        Si creas la cuenta aquí, este navegador es tu único aparato: guarda bien el código de recuperación.
      </p>
    </details>
  );
}

// ---------------------------------------------------------------------------
//  Lista y chat
// ---------------------------------------------------------------------------

const TEXTO_CONEXION: Record<Conexion, string> = {
  'sin-vincular': '',
  conectando: 'Conectando…',
  'en-linea': 'En línea',
  'sin-red': 'Sin conexión: lo que escribas sale al volver',
  'otra-pestana': 'En línea, a través de otra pestaña',
  desvinculado: 'Desvinculado',
};

function Principal() {
  const e = usarMotor();
  const [abierta, setAbierta] = useState<string | null>(null);
  const [descubrir, setDescubrir] = useState(false);
  const [invitar, setInvitar] = useState(false);
  const [nuevo, setNuevo] = useState(false);
  const [filtro, setFiltro] = useState('');
  const [tab, setTab] = useState<'todos' | 'noleidos' | 'grupos'>('todos');
  const [menuLista, setMenuLista] = useState(false);
  const [verPerfil, setVerPerfil] = useState(false);
  const [verNovedades, setVerNovedades] = useState(false);
  const [verOpinion, setVerOpinion] = useState(false);
  const [verSocial, setVerSocial] = useState(false);
  const solicitudes = e.conversaciones.filter((c) => c.esSolicitud);
  // Filtro del buscador: por nombre del chat o por el último mensaje. Vacío = todo.
  const q = filtro.trim().toLowerCase();
  const coincide = (c: Conversacion) =>
    !q || titulo(c).toLowerCase().includes(q) || (c.ultimo?.texto ?? '').toLowerCase().includes(q);
  // Pestañas: Todos, No leídos, o solo conversaciones de varios (grupos y canales).
  const pasaTab = (c: Conversacion) =>
    tab === 'todos' ? true : tab === 'noleidos' ? c.noLeidos > 0 : c.tipo === 'grupo' || c.tipo === 'canal';
  const noLeidosTotal = e.conversaciones.filter((c) => !c.esSolicitud && c.noLeidos > 0).length;
  const gruposTotal = e.conversaciones.filter((c) => !c.esSolicitud && (c.tipo === 'grupo' || c.tipo === 'canal')).length;
  const chats = e.conversaciones.filter((c) => !c.esSolicitud && coincide(c) && pasaTab(c));

  async function desvincular() {
    // Si la cuenta nacio en esta web, este navegador es su UNICO aparato:
    // desvincularlo la deja sin ninguno. Se vuelve, pero solo con el correo y
    // el codigo de recuperacion, y como una identidad nueva.
    const unico = await soyElUnicoAparato().catch(() => false);
    const texto = unico
      ? 'Este navegador es el ÚNICO aparato de tu cuenta. Si lo desvinculas, solo podrás volver a entrar con tu correo y tu código de recuperación, y no recuperarás los mensajes. ¿Desvincularlo igual?'
      : '¿Desvincular este navegador? Se borra todo lo guardado aquí.';
    if (confirm(texto)) void salir();
  }

  useEffect(() => {
    void abrirConversacion(abierta);
  }, [abierta]);

  // Tocar un aviso del navegador abre ese chat.
  useEffect(() => cuandoSeToqueUnAviso(setAbierta), []);

  const conv = e.conversaciones.find((c) => c.id === abierta) ?? null;

  return (
    <div className={`principal ${abierta ? 'con-chat' : ''}`}>
      <aside className="lista">
        {/* Cabecera de cristal: tu foto y el menú en botones redondos y
            translúcidos a los lados, la marca centrada con el estado de la
            conexión debajo. Sin color propio ni raya: la cabecera y la lista
            son una sola superficie, igual que en la app. */}
        <header className="cabeza-lista">
          <button className="cristal" onClick={() => setVerPerfil(true)} title={`@${e.sesion!.username} · ${e.sesion!.etiqueta}`} aria-label="Tu perfil y ajustes">
            <span className="avatar chico">{(e.sesion!.username).slice(0, 2).toUpperCase()}</span>
          </button>
          <div className="titulo-lista">
            <span className="marca">wtfuck</span>
            <span className={`conexion ${e.conexion}`}>{TEXTO_CONEXION[e.conexion]}</span>
          </div>
          <div className="menu-lista">
            <button className="cristal" onClick={() => setMenuLista((v) => !v)} aria-label="Más opciones" aria-haspopup="menu" aria-expanded={menuLista}>
              <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="5" r="1.8" /><circle cx="12" cy="12" r="1.8" /><circle cx="12" cy="19" r="1.8" /></svg>
            </button>
            {menuLista && (
              <>
                <div className="velo-menu" onClick={() => setMenuLista(false)} />
                <div className="menu-msj menu-cabeza" role="menu">
                  <button className="menu-it" role="menuitem" onClick={() => { setMenuLista(false); setDescubrir(true); }}>Descubrir canales</button>
                  <button className="menu-it" role="menuitem" onClick={() => { setMenuLista(false); setInvitar(true); }}>Invitar a alguien</button>
                </div>
              </>
            )}
          </div>
        </header>
        <div className="buscador">
          <svg viewBox="0 0 24 24" aria-hidden="true" className="lupa">
            <circle cx="11" cy="11" r="7" /><path d="m20 20-3.5-3.5" />
          </svg>
          <input
            type="search"
            value={filtro}
            onChange={(ev) => setFiltro(ev.target.value)}
            placeholder="Buscar"
            aria-label="Buscar un chat"
          />
          {filtro && <button className="limpiar" onClick={() => setFiltro('')} aria-label="Limpiar búsqueda">×</button>}
        </div>
        {/* Filtros en píldora, con el número aparte en un globo: así se sabe
            si vale la pena tocarlo antes de tocarlo. */}
        <div className="tabs-chats" role="tablist">
          <button role="tab" aria-selected={tab === 'todos'} className={tab === 'todos' ? 'on' : ''} onClick={() => setTab('todos')}>Todos</button>
          <button role="tab" aria-selected={tab === 'noleidos'} className={tab === 'noleidos' ? 'on' : ''} onClick={() => setTab('noleidos')}>
            No leídos{noLeidosTotal > 0 && <span className="cuenta">{noLeidosTotal > 99 ? '99+' : noLeidosTotal}</span>}
          </button>
          <button role="tab" aria-selected={tab === 'grupos'} className={tab === 'grupos' ? 'on' : ''} onClick={() => setTab('grupos')}>
            Grupos{gruposTotal > 0 && <span className="cuenta">{gruposTotal > 99 ? '99+' : gruposTotal}</span>}
          </button>
        </div>
        <Avisos />
        <button className="nuevo" onClick={() => setNuevo(true)}>Nuevo chat</button>
        {!!solicitudes.length && (
          <>
            <h2 className="seccion">Solicitudes de mensaje ({solicitudes.length})</h2>
            <ul>
              {solicitudes.map((c) => <FilaChat key={c.id} c={c} activa={c.id === abierta} onAbrir={() => setAbierta(c.id)} />)}
            </ul>
            <h2 className="seccion">Chats</h2>
          </>
        )}
        <ul>
          {chats.map((c) => (
            <FilaChat key={c.id} c={c} activa={c.id === abierta} onAbrir={() => setAbierta(c.id)} />
          ))}
          {!chats.length && (
            <li className="vacio">
              {q ? 'Nada coincide con la búsqueda.' : tab === 'noleidos' ? 'No tienes chats sin leer.' : tab === 'grupos' ? 'No estás en ningún grupo ni canal.' : 'Todavía no hay chats.'}
            </li>
          )}
        </ul>
      </aside>
      <section className="chat">
        {conv?.tipo === 'canal' ? <Canal key={conv.id} c={conv} onAtras={() => setAbierta(null)} /> : conv ? <Chat c={conv} mensajes={e.mensajes[conv.id] ?? []} onAtras={() => setAbierta(null)} onAbrirChat={setAbierta} /> : (
          <div className="sin-chat">
            <p>Elige un chat.</p>
            <Confianza />
          </div>
        )}
      </section>
      {invitar && <Invitaciones onCerrar={() => setInvitar(false)} />}
      {nuevo && <NuevoChat onCerrar={() => setNuevo(false)} onAbrir={(id) => { setNuevo(false); setAbierta(id); }} />}
      {descubrir && <DescubrirCanales onCerrar={() => setDescubrir(false)} onAbrir={(id) => { setDescubrir(false); setAbierta(id); }} />}
      {verPerfil && (
        <Perfil
          onCerrar={() => setVerPerfil(false)}
          onDesvincular={() => { setVerPerfil(false); void desvincular(); }}
          onNovedades={() => { setVerPerfil(false); setVerNovedades(true); }}
          onOpinion={() => { setVerPerfil(false); setVerOpinion(true); }}
        />
      )}
      {verNovedades && <Novedades onCerrar={() => setVerNovedades(false)} />}
      {verOpinion && <Opinion onCerrar={() => setVerOpinion(false)} />}
      {verSocial && <Social onCerrar={() => setVerSocial(false)} />}
      {/* Navegación inferior (solo mobile; se oculta dentro de un chat). */}
      <nav className="nav-inferior" aria-label="Secciones">
        <button className={!abierta ? 'on' : ''} onClick={() => setAbierta(null)}>
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 11l9-8 9 8M5 10v10h14V10" /></svg><span>Chats</span>
        </button>
        <button onClick={() => setVerSocial(true)}>
          <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9" /><path d="M12 7v5l3 2" /></svg><span>Social</span>
        </button>
        <button onClick={() => setDescubrir(true)}>
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 5h18v10H7l-4 4z" /></svg><span>Canales</span>
        </button>
        <button onClick={() => setVerPerfil(true)}>
          <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="8" r="4" /><path d="M4 21a8 8 0 0 1 16 0" /></svg><span>Perfil</span>
        </button>
      </nav>
    </div>
  );
}

/** Novedades de la versión web (changelog corto). */
const NOVEDADES_WEB: { v: string; items: string[] }[] = [
  {
    v: 'Diciembre 2026',
    items: [
      'Si te escribe alguien que no está en tus contactos, arriba del chat ves una tarjeta: si tienen grupos en común, cómo llegó a ti (tu enlace, tu clave de usuario, un grupo o tu @usuario), si su nombre se parece al de un contacto tuyo y qué tan nueva es su cuenta. Desde ahí lo agregas, lo bloqueas o lo denuncias. Se va sola cuando le contestas.',
      'Alerta de estafas: si un desconocido te pide un código (también el de vincular un navegador, o una captura del QR), dinero o que instales algo, el chat te avisa. Se calcula en tu navegador, nada sale de él; se apaga en Perfil.',
      'Cabecera nueva en la lista de chats: el nombre va centrado, tu foto y el menú son botones redondos, y los filtros son píldoras que muestran aparte cuántos chats tiene cada uno. Descubrir canales e Invitar a alguien están en el menú ⋮.',
      'Ubicación, encuestas y eventos llegan a la web: ves las tarjetas de ubicación (también en tiempo real), contacto, llamada programada y pedido de ubicación. Puedes contestar un pedido compartiendo tu ubicación una vez (la revisas antes de enviarla) y pedir la de alguien en un chat directo.',
      'Crea encuestas y vota; los eventos, si tienes permiso en el grupo. Los mensajes con respuestas muestran su hilo.',
      'Si un chat tiene privacidad avanzada, la web lo indica y no deja copiar el texto ni guardar archivos.',
      'Si alguien usa clave de usuario, al empezar un chat con esa persona te la pedimos para abrirlo.',
      'Tu opinión: manda sugerencias o errores al equipo desde Perfil y mira su respuesta.',
      'Los mensajes solo se pueden editar durante su primer día.',
    ],
  },
  {
    v: 'Noviembre 2026',
    items: [
      'Botones de menú en los chats, como el teclado de Telegram.',
      'Buscador y pestañas (Todos / No leídos / Grupos) en la lista.',
      'Rediseño visual y canal oficial de anuncios (WTFuck Announces).',
      'Perfil y navegación por secciones en el teléfono.',
    ],
  },
  {
    v: 'Octubre 2026',
    items: [
      'Notas de voz, GIFs y stickers desde el navegador.',
      'Mensajes temporales, reenvío y menciones en grupos.',
      'Llamadas y videollamadas cifradas desde la web.',
    ],
  },
];

function Novedades({ onCerrar }: { onCerrar: () => void }) {
  return (
    <div className="velo" role="dialog" aria-modal="true" aria-label="Novedades" onClick={onCerrar}>
      <div className="panel" onClick={(ev) => ev.stopPropagation()}>
        <h2>Novedades</h2>
        {NOVEDADES_WEB.map((n) => (
          <div key={n.v} className="novedad">
            <div className="novedad-ver">{n.v}</div>
            <ul>{n.items.map((it, i) => <li key={i}>{it}</li>)}</ul>
          </div>
        ))}
        <button onClick={onCerrar}>Cerrar</button>
      </div>
    </div>
  );
}

/** Perfil y ajustes: notificaciones, novedades, seguridad y desvincular. */
function Perfil({ onCerrar, onDesvincular, onNovedades, onOpinion }: {
  onCerrar: () => void; onDesvincular: () => void; onNovedades: () => void; onOpinion: () => void;
}) {
  const e = usarMotor();
  return (
    <div className="velo" role="dialog" aria-modal="true" aria-label="Perfil" onClick={onCerrar}>
      <div className="panel perfil" onClick={(ev) => ev.stopPropagation()}>
        <div className="perfil-cab">
          <span className="avatar grande">{e.sesion!.username.slice(0, 2).toUpperCase()}</span>
          <div className="perfil-id">
            <div className="nombre">@{e.sesion!.username}</div>
            <div className="tenue">{e.sesion!.etiqueta}</div>
          </div>
        </div>
        <h3 className="seccion">Notificaciones</h3>
        <Avisos />
        <h3 className="seccion">Privacidad</h3>
        <AlertaEstafas />
        <h3 className="seccion">Más</h3>
        <button className="op-perfil" onClick={onNovedades}><span>Novedades</span><span className="mas">›</span></button>
        <button className="op-perfil" onClick={onOpinion}><span>Tu opinión</span><span className="mas">›</span></button>
        <Confianza />
        <button className="op-perfil peligro" onClick={onDesvincular}>Desvincular este navegador</button>
        <button onClick={onCerrar}>Cerrar</button>
      </div>
    </div>
  );
}

/** La alerta de estafas con desconocidos. Corre en este navegador: nada sale de aquí. */
function AlertaEstafas() {
  const [si, setSi] = useState(alertaEstafasActiva);
  return (
    <label className="avisos interruptor" title="Revisa en este navegador los mensajes de quien no está en tus contactos. Nada sale de aquí.">
      <input type="checkbox" checked={si} onChange={(ev) => { fijarAlertaEstafas(ev.target.checked); setSi(ev.target.checked); }} />
      Avisar de posibles estafas de desconocidos
    </label>
  );
}

/** El permiso de avisos del navegador, y si dicen quién escribió. Nunca el texto. */
function Avisos() {
  const { avisos, errorCerrado } = usarMotor();
  if (avisos.permiso === 'sin-soporte' || avisos.permiso === 'denied') return null;
  if (avisos.permiso === 'default') {
    return (
      <div className="avisos">
        <button className="enlace cian" onClick={() => void pedirPermisoDeAvisos()}>Activar avisos de mensajes nuevos</button>
      </div>
    );
  }
  const c = avisos.cerrado;
  return (
    <>
      <label className="avisos interruptor">
        <input type="checkbox" checked={avisos.mostrarQuien} onChange={(e) => avisosConQuien(e.target.checked)} />
        Los avisos dicen quién escribió (nunca el texto)
      </label>
      {c !== 'sin-soporte' && (
        <label className="avisos interruptor" title="El aviso llega vacío: el servicio de push del navegador no sabe quién escribió ni dónde.">
          <input
            type="checkbox"
            checked={c === 'activo' || c === 'activando'}
            disabled={c === 'activando' || c === 'sin-servidor'}
            onChange={(e) => void (e.target.checked ? activarAvisosCerrado() : desactivarAvisosCerrado())}
          />
          Avisar también con el navegador cerrado{c === 'sin-servidor' ? ' (este servidor no lo tiene)' : ''}
        </label>
      )}
      {errorCerrado && <p className="avisos error">{errorCerrado}</p>}
    </>
  );
}

function duracion(ms: number): string {
  const s = Math.max(0, Math.round(ms / 1000));
  return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
}

/** Grabar: tocar para empezar y tocar para mandar, como la app (no mantener apretado). */
function Grabador({ conversacionId, onError }: { conversacionId: string; onError: (e: string) => void }) {
  const [g, setG] = useState<Grabacion | null>(null);
  const [, setTic] = useState(0);
  const puede = !!mimeDeGrabacion() && !!navigator.mediaDevices;

  useEffect(() => {
    if (!g) return;
    const t = setInterval(() => setTic((x) => x + 1), 250);
    return () => clearInterval(t);
  }, [g]);

  async function empezar() {
    try {
      const nueva = await Grabacion.iniciar(() => void terminar(nueva));
      setG(nueva);
    } catch (x) {
      onError(x instanceof DOMException && x.name === 'NotAllowedError'
        ? 'El navegador no deja usar el micrófono.'
        : x instanceof Error ? x.message : 'No se pudo grabar.');
    }
  }

  async function terminar(actual: Grabacion | null = g) {
    if (!actual) return;
    setG(null);
    const nota = await actual.detener();
    if (!nota) {
      onError('Muy corta: una nota de voz dura al menos un segundo.');
      return;
    }
    void enviarNotaDeVoz(conversacionId, nota).catch((x: Error) => onError(x.message));
  }

  if (!puede) return null;
  if (!g) {
    return (
      <button className="adjuntar" onClick={() => void empezar()} aria-label="Grabar una nota de voz" title="Grabar una nota de voz">
        <svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true">
          <rect x="9" y="3" width="6" height="11" rx="3" fill="none" stroke="currentColor" strokeWidth="1.8" />
          <path d="M5 11a7 7 0 0 0 14 0M12 18v3" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" />
        </svg>
      </button>
    );
  }
  return (
    <div className="grabando" role="status">
      <span className="punto" aria-hidden="true" />
      <span>Grabando {duracion(g.transcurridoMs)}</span>
      <button className="enlace" onClick={() => { g.cancelar(); setG(null); }}>Descartar</button>
      <button onClick={() => void terminar()}>Enviar nota</button>
    </div>
  );
}

function hora(ms: number): string {
  const d = new Date(ms);
  const hoy = new Date();
  return d.toDateString() === hoy.toDateString()
    ? d.toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit' })
    : d.toLocaleDateString('es-PE', { day: '2-digit', month: '2-digit' });
}

/** La fecha del separador entre días del chat: "Hoy", "Ayer" o la fecha. */
function diaDe(ms: number): string {
  const d = new Date(ms);
  const hoy = new Date();
  const ayer = new Date(hoy);
  ayer.setDate(hoy.getDate() - 1);
  if (d.toDateString() === hoy.toDateString()) return 'Hoy';
  if (d.toDateString() === ayer.toDateString()) return 'Ayer';
  return d.toLocaleDateString('es-PE', {
    day: '2-digit', month: 'long',
    ...(d.getFullYear() === hoy.getFullYear() ? {} : { year: 'numeric' }),
  });
}

function FilaChat({ c, activa, onAbrir }: { c: Conversacion; activa: boolean; onAbrir: () => void }) {
  const t = titulo(c);
  return (
    <li>
      <button className={`fila ${activa ? 'activa' : ''}`} onClick={onAbrir}>
        <Avatar nombre={t} {...fotoDeConversacion(c)} />
        <span className="cuerpo">
          <span className="arriba">
            <span className="nombre">{t}</span>
            {c.ultimo && <span className="cuando">{hora(c.ultimo.creadoEn)}</span>}
          </span>
          <span className="abajo">
            <span className="previa">{c.ultimo ? (c.ultimo.esMio ? 'Tú: ' : '') + c.ultimo.texto : c.tipo === 'grupo' ? 'Grupo' : ''}</span>
            {c.noLeidos > 0 && <span className="globo">{c.noLeidos}</span>}
          </span>
        </span>
      </button>
    </li>
  );
}

function Estado({ m }: { m: Mensaje }) {
  if (!m.esMio) return null;
  if (m.estado === 'fallido') return <span className="estado fallido" title={m.motivo}>No salió</span>;
  if (m.estado === 'pendiente') return <span className="estado" title="En cola">◷</span>;
  const dos = m.estado === 'entregado' || m.estado === 'leido';
  return (
    <span className={`estado ${m.estado === 'leido' ? 'leido' : ''}`} title={m.estado}>
      <svg width="16" height="10" viewBox="0 0 16 10" aria-hidden="true">
        <path d="M1 5l3 3 6-7" fill="none" stroke="currentColor" strokeWidth="1.6" />
        {dos && <path d="M6 8l1 1 7-8" fill="none" stroke="currentColor" strokeWidth="1.6" />}
      </svg>
    </span>
  );
}

/** Los 60 dígitos con cada aparato del otro, para leerlos en voz alta. */
function Huellas({ c, onCerrar }: { c: Conversacion; onCerrar: () => void }) {
  const [lista, setLista] = useState<{ username: string; etiqueta: string; digitos: string }[] | null>(null);
  useEffect(() => {
    void huellasDe(c.id).then(setLista).catch(() => setLista([]));
  }, [c.id]);
  return (
    <div className="velo" role="dialog" aria-modal="true" aria-label="Verificar el cifrado" onClick={onCerrar}>
      <div className="panel" onClick={(e) => e.stopPropagation()}>
        <h2>Verificar el cifrado</h2>
        <p className="tenue">
          Compárenla en persona o por teléfono. Si coincide con la que ve el otro, nadie está en el medio. Hay
          una por cada aparato.
        </p>
        {lista === null && <p className="tenue">Calculando…</p>}
        {lista?.length === 0 && <p className="tenue">Todavía no hay sesión con ningún aparato de este chat.</p>}
        {lista?.map((h) => (
          <div key={h.username + h.etiqueta} className="huella">
            <span className="quien">@{h.username}{h.etiqueta ? ` · ${h.etiqueta}` : ''}</span>
            <code>{h.digitos.match(/.{5}/g)?.join(' ')}</code>
          </div>
        ))}
        <button onClick={onCerrar}>Cerrar</button>
      </div>
    </div>
  );
}

/** Reenviar un mensaje: elegir un chat o grupo destino de la lista. */
function DialogoReenviar({ m, actual, onCerrar }: { m: Mensaje; actual: string; onCerrar: () => void }) {
  const e = usarMotor();
  const [enviando, setEnviando] = useState<string | null>(null);
  const [aviso, setAviso] = useState<string | null>(null);
  // Destinos: chats y grupos ya aceptados (no canales, no solicitudes), menos
  // el chat actual.
  const destinos = e.conversaciones.filter((c) => c.tipo !== 'canal' && !c.esSolicitud && c.id !== actual);
  const mandar = (destino: Conversacion) => {
    setEnviando(destino.id);
    setAviso(null);
    void reenviar(m, destino.id)
      .then(onCerrar)
      .catch((x: Error) => { setAviso(x.message); setEnviando(null); });
  };
  return (
    <div className="velo" role="dialog" aria-modal="true" aria-label="Reenviar" onClick={onCerrar}>
      <div className="panel" onClick={(ev) => ev.stopPropagation()}>
        <h2>Reenviar</h2>
        <p className="tenue">
          {m.adjunto ? 'El archivo se sube de nuevo, cifrado para el destino.' : 'Elegí a quién reenviar este mensaje.'}
        </p>
        {!destinos.length && <p className="tenue">No tenés otros chats a los que reenviar.</p>}
        <ul className="chats">
          {destinos.map((c) => {
            const t = titulo(c);
            return (
              <li key={c.id}>
                <button className="fila" disabled={enviando !== null} onClick={() => mandar(c)}>
                  <Avatar nombre={t} {...fotoDeConversacion(c)} />
                  <span className="cuerpo"><span className="nombre">{t}</span></span>
                  {enviando === c.id && <span className="cuando">Enviando…</span>}
                </button>
              </li>
            );
          })}
        </ul>
        {aviso && <p className="error">{aviso}</p>}
        <button onClick={onCerrar}>Cancelar</button>
      </div>
    </div>
  );
}

/** Mensajes temporales: elegir el plazo tras el que se borran solos (o apagarlo). */
function DialogoTemporales({ actual, conversacionId, onCerrar }: { actual: number; conversacionId: string; onCerrar: () => void }) {
  const [aviso, setAviso] = useState<string | null>(null);
  const [guardando, setGuardando] = useState(false);
  const elegir = (segundos: number) => {
    setGuardando(true);
    setAviso(null);
    void cambiarTemporales(conversacionId, segundos > 0 ? segundos : null)
      .then(onCerrar)
      .catch((x: Error) => { setAviso(x.message); setGuardando(false); });
  };
  return (
    <div className="velo" role="dialog" aria-modal="true" aria-label="Mensajes temporales" onClick={onCerrar}>
      <div className="panel" onClick={(e) => e.stopPropagation()}>
        <h2>Mensajes temporales</h2>
        <p className="tenue">
          Los mensajes nuevos de este chat se borran solos, en todos los aparatos, pasado el tiempo que elijas.
          Lo que ya está escrito no se toca.
        </p>
        <ul className="opciones">
          <li>
            <button className={`opcion ${actual <= 0 ? 'activa' : ''}`} disabled={guardando} onClick={() => elegir(0)}>
              Desactivado{actual <= 0 ? ' ✓' : ''}
            </button>
          </li>
          {DuracionMensaje.OPCIONES.map((s) => (
            <li key={s}>
              <button className={`opcion ${actual === s ? 'activa' : ''}`} disabled={guardando} onClick={() => elegir(s)}>
                {DuracionMensaje.texto(s)}{actual === s ? ' ✓' : ''}
              </button>
            </li>
          ))}
        </ul>
        {aviso && <p className="error">{aviso}</p>}
        <button onClick={onCerrar}>Cerrar</button>
      </div>
    </div>
  );
}

/**
 * Una imagen que termina de cargar agranda el chat: si quien lee estaba al
 * final, que siga al final. Si había subido a leer algo, no se lo mueve.
 */
function seguirAbajo(e: { currentTarget: HTMLElement }) {
  const lista = e.currentTarget.closest('.mensajes');
  if (lista && lista.scrollHeight - lista.scrollTop - lista.clientHeight < 600) lista.scrollTop = lista.scrollHeight;
}

/** Las mismas reacciones rápidas que la app (AccionesMensaje.kt). */
const REACCIONES = ['👍', '❤️', '😂', '😮', '😢', '🙏'];

/**
 * Iconos de la cabecera. Trazo fino; tamaño, color y grosor los pone el CSS
 * (.icono-cab svg) una sola vez, así cada icono es solo su trazo. aria-hidden
 * porque el botón que los envuelve ya lleva su aria-label.
 */
const IconoLlamar = () => <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M22 16.92v3a2 2 0 0 1-2.18 2 19.79 19.79 0 0 1-8.63-3.07 19.5 19.5 0 0 1-6-6 19.79 19.79 0 0 1-3.07-8.67A2 2 0 0 1 4.11 2h3a2 2 0 0 1 2 1.72c.13.96.36 1.9.7 2.81a2 2 0 0 1-.45 2.11L8.09 9.91a16 16 0 0 0 6 6l1.27-1.27a2 2 0 0 1 2.11-.45c.91.34 1.85.57 2.81.7A2 2 0 0 1 22 16.92z" /></svg>;
const IconoVideo = () => <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m22 8-6 4 6 4V8Z" /><rect x="2" y="6" width="14" height="12" rx="2" /></svg>;
const IconoTemporal = () => <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M10 2h4" /><path d="M12 14l3-3" /><circle cx="12" cy="14" r="8" /></svg>;
const IconoCifrado = () => <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 3 5 6v6c0 4 3 6.5 7 8 4-1.5 7-4 7-8V6l-7-3z" /><path d="m9 12 2 2 4-4" /></svg>;
const IconoBuscar = () => <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="11" cy="11" r="7" /><path d="m21 21-4.3-4.3" /></svg>;

// Iconos del menú de acciones de un mensaje (estilo Telegram). Trazo fino; el
// tamaño/color los pone .menu-it svg.
const IcoResp = () => <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M9 14 4 9l5-5" /><path d="M4 9h11a5 5 0 0 1 5 5v2" /></svg>;
const IcoReenv = () => <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m15 14 5-5-5-5" /><path d="M20 9H9a5 5 0 0 0-5 5v2" /></svg>;
const IcoEdit = () => <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 20h9" /><path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z" /></svg>;
const IcoBorrar = () => <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M3 6h18M8 6V4h8v2M6 6l1 14h10l1-14" /></svg>;

/**
 * `protegido`: el chat tiene la privacidad avanzada. La app no deja exportar ni
 * capturar; la web no puede impedir una captura, pero sí deja de ofrecer
 * "Guardar" y abrir el archivo suelto en otra pestaña (que es guardarlo).
 */
function Adjunto({ m, protegido }: { m: Mensaje; protegido: boolean }) {
  const { archivos } = usarMotor();
  const a = m.adjunto!;
  const f = archivos[m.id];
  const [destapado, setDestapado] = useState(!a.spoiler);
  const esImagen = a.clase === 'imagen' || a.clase === 'sticker';

  // Las imágenes se bajan solas al verse; lo demás, al tocar. Como la app con
  // WiFi: las fotos sí, los videos y documentos no.
  useEffect(() => {
    if (esImagen && !a.unaVez && !f && a.bytes <= 16 * 1024 * 1024) void descargar(m);
  }, [esImagen, a.unaVez, f, a.bytes, m]);

  if (a.unaVez) {
    return <div className="adjunto archivo"><span>Ver una vez: ábrelo en el teléfono.</span></div>;
  }
  const proporcion = a.ancho && a.alto ? Math.min(1.8, Math.max(0.6, a.ancho / a.alto)) : 1.3;
  if (esImagen) {
    const src = f?.url ?? (a.miniatura ? `data:image/jpeg;base64,${a.miniatura}` : undefined);
    return (
      <button className={`adjunto imagen ${destapado ? '' : 'spoiler'}`} style={{ aspectRatio: String(proporcion) }}
        onClick={() => (destapado ? !protegido && f?.url && window.open(f.url, '_blank', 'noopener') : setDestapado(true))}
        aria-label={destapado ? (protegido ? 'Foto' : 'Abrir la foto') : 'Spoiler: toca para ver'}>
        {src && <img src={src} alt="" onLoad={seguirAbajo} onContextMenu={(e) => e.preventDefault()} />}
        {!destapado && <span className="velo-texto">Spoiler · toca para ver</span>}
        {f?.estado === 'bajando' && <span className="velo-texto">Bajando…</span>}
        {f?.estado === 'error' && <span className="velo-texto error">{f.error}</span>}
      </button>
    );
  }
  if (a.clase === 'nota_voz') {
    const barras = decodificarOnda(a.onda ?? '');
    return (
      <div className="adjunto voz">
        {f?.estado === 'listo' ? (
          <audio src={f.url} controls autoPlay controlsList="nodownload noplaybackrate" onContextMenu={(e) => e.preventDefault()} />
        ) : (
          <button className="reproducir" onClick={() => void descargar(m)} aria-label="Escuchar la nota de voz" disabled={f?.estado === 'bajando'}>
            {f?.estado === 'bajando' ? '…' : '▶'}
          </button>
        )}
        {f?.estado !== 'listo' && (
          <span className="onda" aria-hidden="true">
            {(barras ?? Array(40).fill(0.3)).map((h, i) => <i key={i} style={{ height: `${Math.max(12, h * 100)}%` }} />)}
          </span>
        )}
        {f?.estado !== 'listo' && <span className="tenue">{duracion(a.duracionMs)}</span>}
        {f?.estado === 'error' && <span className="error">{f.error}</span>}
      </div>
    );
  }
  if ((a.clase === 'video' || a.clase === 'audio') && f?.estado === 'listo') {
    return a.clase === 'video'
      ? <video className="adjunto video" src={f.url} controls controlsList="nodownload" onContextMenu={(e) => e.preventDefault()} style={{ aspectRatio: String(proporcion) }} />
      : <audio className="adjunto" src={f.url} controls controlsList="nodownload noplaybackrate" onContextMenu={(e) => e.preventDefault()} />;
  }
  return (
    <div className="adjunto archivo">
      <span className="nombre-archivo">{a.nombre}</span>
      <span className="tenue">{tamanoLegible(a.bytes)}</span>
      {f?.estado === 'listo' ? (
        protegido
          ? <span className="tenue">Guardar está desactivado: privacidad avanzada.</span>
          : <a className="enlace cian" href={f.url} download={a.nombre}>Guardar</a>
      ) : f?.estado === 'bajando' ? (
        <span className="tenue">Bajando…</span>
      ) : (
        // Un documento en un chat protegido no se baja: lo único que se podría
        // hacer con él aquí es guardarlo. Video y audio sí, para reproducirlos.
        protegido && a.clase !== 'video' && a.clase !== 'audio'
          ? <span className="tenue">Ábrelo en el teléfono: este chat tiene privacidad avanzada.</span>
          : <button className="enlace cian" onClick={() => void descargar(m)}>
              {a.clase === 'video' || a.clase === 'audio' ? 'Reproducir' : 'Descargar'}
            </button>
      )}
      {f?.estado === 'error' && <span className="error">{f.error}</span>}
    </div>
  );
}

/** Lo que una burbuja necesita saber del chat para dibujar sus tarjetas. */
interface ContextoBurbuja {
  /** Privacidad avanzada activa: sin guardar archivos. */
  protegido: boolean;
  /** Si desde la web se puede llamar aquí (hoy, solo en directas). */
  puedeLlamar: boolean;
  onLlamar: (conVideo: boolean) => void;
  onAbrirContacto: (username: string) => void;
  onContestarPedido: (m: Mensaje) => void;
}

/** El contenido de una tarjeta, si el mensaje lo es. Lo de afuera se sanea dentro (contenidoSeguro.ts). */
function Tarjeta({ m, ctx }: { m: Mensaje; ctx: ContextoBurbuja }) {
  const c = m.especial;
  if (c) {
    switch (c.type) {
      case 'com.wtfuck.protocol.Carga.Ubicacion': return <TarjetaUbicacion c={c} />;
      case 'com.wtfuck.protocol.Carga.UbicacionEnVivo': return <TarjetaViva c={c} esMia={m.esMio} />;
      case 'com.wtfuck.protocol.Carga.Contacto': return <TarjetaContacto c={c} onAbrir={ctx.onAbrirContacto} />;
      case 'com.wtfuck.protocol.Carga.Encuesta': return <TarjetaEncuesta m={m} c={c} />;
      case 'com.wtfuck.protocol.Carga.Evento': return <TarjetaEvento m={m} c={c} />;
    }
  }
  if (m.llamadaProgramada) return <TarjetaLlamada lp={m.llamadaProgramada} puedeLlamar={ctx.puedeLlamar} onLlamar={ctx.onLlamar} />;
  if (m.pedidoUbicacion) return <TarjetaPedido m={m} onContestar={() => ctx.onContestarPedido(m)} />;
  return null;
}

/** Si el mensaje se dibuja como tarjeta (y entonces su texto es solo la versión en palabras). */
const esTarjeta = (m: Mensaje) => !!(m.especial || m.llamadaProgramada || m.pedidoUbicacion);

function Burbuja({ m, esGrupo, resaltado, ctx, onResponder, onEditar, onReenviar }: {
  m: Mensaje; esGrupo: boolean; resaltado?: boolean; ctx: ContextoBurbuja; onResponder: () => void; onEditar: () => void; onReenviar: () => void;
}) {
  const [menu, setMenu] = useState<{ x: number; y: number } | null>(null);
  const [aviso, setAviso] = useState<string | null>(null);
  const intentar = (f: () => Promise<void>) => void f().catch((x: Error) => setAviso(x.message));
  const puedeMenu = m.estado !== 'pendiente' && m.estado !== 'fallido' && !m.sistema;
  const tarjeta = esTarjeta(m);
  if (m.sistema) {
    return <div id={`msj-${m.id}`} className="linea-sistema" role="note">{m.texto}</div>;
  }
  // Abre el menú en una posición, acotada para que no se salga de la ventana.
  const abrirMenu = (x: number, y: number) => {
    const ancho = 210;
    const alto = 56 + 44 * 4; // reacciones + hasta 4 acciones, aprox.
    setMenu({ x: Math.min(x, window.innerWidth - ancho - 8), y: Math.min(y, window.innerHeight - alto - 8) });
  };
  if (m.retirado) {
    return <div className={`burbuja ${m.esMio ? 'mia' : 'suya'} retirada`}><span className="texto">Mensaje eliminado</span></div>;
  }
  return (
    <div
      id={`msj-${m.id}`}
      className={`burbuja ${m.esMio ? 'mia' : 'suya'}${resaltado ? ' resaltado' : ''}`}
      onContextMenu={puedeMenu ? (e) => { e.preventDefault(); abrirMenu(e.clientX, e.clientY); } : undefined}
    >
      {esGrupo && !m.esMio && <span className="autor">@{m.autor}</span>}
      {m.cita && (
        <span className="cita"><b>@{m.cita.autor}</b><span>{m.cita.texto}</span></span>
      )}
      {m.citaHistoria && (
        <span className="cita cita-estado">
          {m.citaHistoria.miniatura && <img src={`data:image/jpeg;base64,${m.citaHistoria.miniatura}`} alt="" />}
          <span className="cita-estado-txt">
            <b>{m.esMio ? 'Respondiste a un estado' : 'Respondió a tu estado'}</b>
            {m.citaHistoria.previa && <span>{m.citaHistoria.previa}</span>}
          </span>
        </span>
      )}
      {m.adjunto && <Adjunto m={m} protegido={ctx.protegido} />}
      {tarjeta ? <Tarjeta m={m} ctx={ctx} /> : m.texto && <span className="texto">{m.texto}</span>}
      <span className="pie">
        {m.editado && <span>editado</span>}
        {hora(m.creadoEn)} <Estado m={m} />
      </span>
      {!!m.botones?.length && (
        <span className="botones-msj">
          {m.botones.map((b, i) => (
            <button key={i} onClick={() => void enviarTexto(m.conversacionId, b.valor)}>{b.etiqueta}</button>
          ))}
        </span>
      )}
      {m.estado === 'fallido' && m.motivo && <span className="motivo">{m.motivo}</span>}
      {!!m.reacciones?.length && (
        <span className="reacciones">
          {m.reacciones.map((r) => (
            <button key={r.emoji} className={r.mia ? 'mia' : ''} title={r.quienes.map((q) => '@' + q).join(', ')}
              onClick={() => intentar(() => reaccionar(m, r.emoji))}>
              {r.emoji} {r.total}
            </button>
          ))}
        </span>
      )}
      {puedeMenu && (
        <button
          className="menu-btn"
          aria-label="Acciones del mensaje"
          onClick={(e) => { e.stopPropagation(); const r = e.currentTarget.getBoundingClientRect(); abrirMenu(r.left, r.bottom + 4); }}
        >
          <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="6" r="1.6" /><circle cx="12" cy="12" r="1.6" /><circle cx="12" cy="18" r="1.6" /></svg>
        </button>
      )}
      {menu && (
        <>
          <div className="velo-menu" onClick={() => setMenu(null)} onContextMenu={(e) => { e.preventDefault(); setMenu(null); }} />
          <div className="menu-msj" style={{ left: menu.x, top: menu.y }} role="menu">
            <div className="menu-reacc">
              {REACCIONES.map((e) => (
                <button key={e} onClick={() => { setMenu(null); intentar(() => reaccionar(m, e)); }}>{e}</button>
              ))}
            </div>
            <button className="menu-it" role="menuitem" onClick={() => { setMenu(null); onResponder(); }}><IcoResp />Responder</button>
            {(m.texto.trim() || m.adjunto) && !tarjeta && (
              <button className="menu-it" role="menuitem" onClick={() => { setMenu(null); onReenviar(); }}><IcoReenv />Reenviar</button>
            )}
            {m.esMio && !m.adjunto && !tarjeta && Date.now() - m.creadoEn < VENTANA_EDICION_MS && (
              <button className="menu-it" role="menuitem" onClick={() => { setMenu(null); onEditar(); }}><IcoEdit />Editar</button>
            )}
            {m.esMio && (
              <button className="menu-it peligro" role="menuitem" onClick={() => {
                setMenu(null);
                if (confirm('¿Eliminar este mensaje para todos? No se puede deshacer.')) intentar(() => retirar(m));
              }}><IcoBorrar />Eliminar</button>
            )}
          </div>
        </>
      )}
      {aviso && <span className="motivo">{aviso}</span>}
    </div>
  );
}

/** Cuántos mensajes se muestran de entrada; subir carga otra tanda (como WhatsApp). */
const VENTANA_MSJS = 40;

/** Un mensaje solo se puede editar durante su primer día (lo fuerza el servidor). */
const VENTANA_EDICION_MS = 24 * 60 * 60 * 1000;

function Chat({ c, mensajes: todos, onAtras, onAbrirChat }: {
  c: Conversacion; mensajes: Mensaje[]; onAtras: () => void; onAbrirChat: (id: string) => void;
}) {
  // Los votos salen por la cola como mensajes ocultos: no se dibujan.
  const mensajes = useMemo(() => todos.filter((m) => !m.oculto), [todos]);
  const [borrador, setBorrador] = useState('');
  const [menuMas, setMenuMas] = useState(false);
  const [dialogo, setDialogo] = useState<null | 'ubicacion' | 'encuesta' | 'evento'>(null);
  const [contestando, setContestando] = useState<string | undefined>(undefined);
  const [hiloDe, setHiloDe] = useState<Mensaje | null>(null);
  const [irA, setIrA] = useState<string | null>(null);
  const protegido = !!c.privacidadAvanzada;
  // Hilos: cada respuesta ya trae el id de lo que cita (ver datos/hilos.ts).
  const hilos = useMemo(
    () => Hilos.de(mensajes.map((m) => ({ id: m.id, creadoEn: m.creadoEn, respondeA: m.cita?.id, retirado: m.retirado, sistema: m.sistema, m }))),
    [mensajes],
  );
  const ctx: ContextoBurbuja = {
    protegido,
    puedeLlamar: c.tipo === 'directa',
    onLlamar: (conVideo) => void iniciarLlamada(c.id, titulo(c), conVideo).catch(() => undefined),
    onAbrirContacto: (u) => void empezarChat(u).then(onAbrirChat).catch((x: Error) => setErrorArchivo(x.message)),
    onContestarPedido: (m) => { setContestando(m.id); setDialogo('ubicacion'); },
  };
  const [verHuellas, setVerHuellas] = useState(false);
  const [verGifs, setVerGifs] = useState(false);
  const [verStickers, setVerStickers] = useState(false);
  const [verTemporales, setVerTemporales] = useState(false);
  const [citado, setCitado] = useState<Mensaje | null>(null);
  const [editando, setEditando] = useState<Mensaje | null>(null);
  const [reenviando, setReenviando] = useState<Mensaje | null>(null);
  const [mencion, setMencion] = useState<{ desde: number; prefijo: string } | null>(null);
  const [errorArchivo, setErrorArchivo] = useState<string | null>(null);
  const fin = useRef<HTMLDivElement>(null);
  const caja = useRef<HTMLTextAreaElement>(null);
  const selector = useRef<HTMLInputElement>(null);
  const cajaMsjs = useRef<HTMLDivElement>(null);
  // Al cargar más (subir), la altura crece por arriba: se guarda la altura
  // previa para reponer el scroll y que la vista no salte.
  const ancla = useRef<number | null>(null);
  const [limite, setLimite] = useState(VENTANA_MSJS);
  const esGrupo = c.tipo === 'grupo';
  // Desconocidos: tarjeta de contexto y alerta de estafas (ver Desconocido.tsx).
  const { conversaciones } = usarMotor();
  const desconocido = usarDesconocido(c, mensajes, conversaciones);
  const [bloqueando, setBloqueando] = useState(false);
  const [denunciando, setDenunciando] = useState<string | null>(null);

  // Buscador dentro del chat (texto de los mensajes).
  const [buscando, setBuscando] = useState(false);
  const [consulta, setConsulta] = useState('');
  const [cualMatch, setCualMatch] = useState(0);
  const campoBuscar = useRef<HTMLInputElement>(null);
  // IDs de los mensajes (más nuevo → más viejo, como se recorre con ↑) que
  // contienen el texto buscado. Vacío si no hay consulta.
  const matches = useMemo(() => {
    const q = consulta.trim().toLowerCase();
    if (!q) return [] as string[];
    const r: string[] = [];
    for (let i = mensajes.length - 1; i >= 0; i--) {
      const m = mensajes[i];
      if (!m.retirado && m.texto && m.texto.toLowerCase().includes(q)) r.push(m.id);
    }
    return r;
  }, [consulta, mensajes]);
  const idActual = matches[cualMatch];

  // Solo se dibujan los últimos `limite` mensajes; los viejos no están en el DOM
  // (es lo que evita el lag en chats largos). Subir carga otra tanda.
  // Mientras se busca se dibujan todos, para poder saltar a cualquier resultado.
  const visibles = !buscando && mensajes.length > limite ? mensajes.slice(mensajes.length - limite) : mensajes;

  useEffect(() => {
    fin.current?.scrollIntoView({ block: 'end' });
  }, [mensajes.length, c.id]);

  useEffect(() => {
    setCitado(null);
    setEditando(null);
    setMencion(null);
    setLimite(VENTANA_MSJS);
    setBuscando(false);
    setConsulta('');
    setMenuMas(false);
    setDialogo(null);
    setHiloDe(null);
  }, [c.id]);

  /** Ir a un mensaje desde el hilo: si es viejo, primero se carga hasta él. */
  function irAMensaje(id: string) {
    const i = mensajes.findIndex((x) => x.id === id);
    if (i < 0) return;
    if (!buscando && i < mensajes.length - limite) setLimite(mensajes.length - i);
    setHiloDe(null);
    setIrA(id);
  }

  useEffect(() => {
    if (!irA) return;
    document.getElementById(`msj-${irA}`)?.scrollIntoView({ block: 'center', behavior: 'smooth' });
    const t = setTimeout(() => setIrA(null), 1600);
    return () => clearTimeout(t);
  }, [irA, limite]);

  // Al cambiar la consulta, el primer resultado pasa a ser el vigente.
  useEffect(() => { setCualMatch(0); }, [consulta]);

  // Al abrir el buscador, se enfoca el campo.
  useEffect(() => { if (buscando) campoBuscar.current?.focus(); }, [buscando]);

  // Lleva a la vista el resultado vigente y lo resalta un instante.
  useEffect(() => {
    if (!idActual) return;
    document.getElementById(`msj-${idActual}`)?.scrollIntoView({ block: 'center', behavior: 'smooth' });
  }, [idActual]);

  // Al acercarse al tope, cargar una tanda más (si queda historial).
  function alScroll() {
    const el = cajaMsjs.current;
    if (!el || ancla.current != null) return;
    if (el.scrollTop < 80 && limite < mensajes.length) {
      ancla.current = el.scrollHeight;
      setLimite((l) => Math.min(l + VENTANA_MSJS, mensajes.length));
    }
  }

  // Tras cargar más, repone el scroll para que no salte.
  useLayoutEffect(() => {
    const el = cajaMsjs.current;
    if (el && ancla.current != null) {
      el.scrollTop += el.scrollHeight - ancla.current;
      ancla.current = null;
    }
  }, [limite]);

  // En un grupo, al teclear @ se ofrecen los miembros que coincidan.
  const sugerencias = mencion && esGrupo && !editando
    ? c.participantes.filter((p) =>
        p.username.toLowerCase().startsWith(mencion.prefijo) ||
        (p.nombreMostrado?.toLowerCase().includes(mencion.prefijo) ?? false),
      ).slice(0, 6)
    : [];

  function elegirMencion(username: string) {
    const caja0 = caja.current;
    if (!mencion) return;
    const cursor = caja0?.selectionStart ?? borrador.length;
    const nuevo = borrador.slice(0, mencion.desde) + '@' + username + ' ' + borrador.slice(cursor);
    setBorrador(nuevo);
    setMencion(null);
    const pos = mencion.desde + username.length + 2;
    requestAnimationFrame(() => { caja0?.focus(); caja0?.setSelectionRange(pos, pos); });
  }

  function enviar() {
    const t = borrador.trim();
    if (!t) return;
    setBorrador('');
    setMencion(null);
    if (editando) {
      const m = editando;
      setEditando(null);
      void editar(m, t).catch((x: Error) => setErrorArchivo(x.message));
      return;
    }
    void enviarTexto(c.id, t, citado ?? undefined);
    setCitado(null);
  }

  function elegirArchivo(fs: FileList | null) {
    const files = fs ? Array.from(fs) : [];
    if (!files.length) return;
    setErrorArchivo(null);
    const pie = borrador.trim();
    setBorrador('');
    if (selector.current) selector.current.value = '';
    // En orden, uno tras otro, para que no se mezclen; el texto escrito va como
    // pie solo del primero.
    void (async () => {
      for (let i = 0; i < files.length; i++) {
        try {
          await enviarArchivo(c.id, files[i]!, i === 0 ? pie : '');
        } catch (x) {
          setErrorArchivo((x as Error).message);
        }
      }
    })();
  }

  function tecla(ev: KeyboardEvent<HTMLTextAreaElement>) {
    if (ev.key === 'Enter' && !ev.shiftKey) {
      ev.preventDefault();
      enviar();
    }
  }

  return (
    <>
      <header className="cabecera">
        <button className="atras" onClick={onAtras} aria-label="Volver a la lista">←</button>
        <span className="nombre">{titulo(c)}</span>
        {esGrupo && <span className="miembros">{c.participantes.length + 1} miembros</span>}
        <span className="acciones-cab">
          {c.tipo === 'directa' && (
            <>
              <button
                className="icono-cab"
                aria-label="Llamar" title="Llamar"
                onClick={() => void iniciarLlamada(c.id, titulo(c), false).catch(() => undefined)}
              >
                <IconoLlamar />
              </button>
              <button
                className="icono-cab"
                aria-label="Videollamada" title="Videollamada"
                onClick={() => void iniciarLlamada(c.id, titulo(c), true).catch(() => undefined)}
              >
                <IconoVideo />
              </button>
            </>
          )}
          <button
            className={`icono-cab ${c.temporalesSegundos ? 'activo' : ''}`}
            aria-label="Mensajes temporales"
            title={c.temporalesSegundos ? `Mensajes temporales: ${DuracionMensaje.texto(c.temporalesSegundos)}` : 'Mensajes temporales'}
            onClick={() => setVerTemporales(true)}
          >
            <IconoTemporal />
            {c.temporalesSegundos ? <span className="temporal-txt">{DuracionMensaje.texto(c.temporalesSegundos)}</span> : null}
          </button>
          <button
            className={`icono-cab ${buscando ? 'activo' : ''}`}
            aria-label="Buscar en el chat" title="Buscar en el chat"
            onClick={() => setBuscando((v) => !v)}
          >
            <IconoBuscar />
          </button>
          <button className="icono-cab" aria-label="Verificar cifrado" title="Verificar cifrado" onClick={() => setVerHuellas(true)}>
            <IconoCifrado />
          </button>
        </span>
      </header>
      {buscando && (
        <div className="buscar-chat">
          <IconoBuscar />
          <input
            ref={campoBuscar}
            type="search"
            placeholder="Buscar en la conversación…"
            value={consulta}
            onChange={(e) => setConsulta(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Escape') { setBuscando(false); setConsulta(''); }
              else if (e.key === 'Enter' && matches.length) {
                e.preventDefault();
                setCualMatch((n) => (e.shiftKey ? (n - 1 + matches.length) : (n + 1)) % matches.length);
              }
            }}
          />
          <span className="cuenta">
            {consulta.trim() ? (matches.length ? `${cualMatch + 1}/${matches.length}` : '0/0') : ''}
          </span>
          <button
            className="nav" aria-label="Anterior" title="Anterior (más reciente)"
            disabled={matches.length < 2}
            onClick={() => setCualMatch((n) => (n - 1 + matches.length) % matches.length)}
          >↑</button>
          <button
            className="nav" aria-label="Siguiente" title="Siguiente (más antiguo)"
            disabled={matches.length < 2}
            onClick={() => setCualMatch((n) => (n + 1) % matches.length)}
          >↓</button>
          <button className="nav" aria-label="Cerrar buscador" title="Cerrar" onClick={() => { setBuscando(false); setConsulta(''); }}>✕</button>
        </div>
      )}
      {!!c.identidadCambio?.length && (
        <div className="cambio" role="alert">
          <span>
            La clave de seguridad de {c.identidadCambio.map((d) => `@${d.username}`).join(', ')} cambió. Puede
            ser que reinstaló la app o vinculó otro aparato; si no lo esperaban, comparen la huella.
          </span>
          <span className="acciones">
            <button className="enlace cian" onClick={() => setVerHuellas(true)}>Ver huella</button>
            <button className="enlace" onClick={() => void identidadRevisada(c.id)}>Entendido</button>
          </span>
        </div>
      )}
      {desconocido && (
        <AvisoEstafa d={desconocido} onBloquear={() => setBloqueando(true)} onDenunciar={setDenunciando} />
      )}
      {bloqueando && (
        <ConfirmarBloqueo username={c.nombre} onCerrar={() => setBloqueando(false)} onHecho={() => { setBloqueando(false); onAtras(); }} />
      )}
      {denunciando && <DenunciarPersona username={c.nombre} motivoInicial={denunciando} onCerrar={() => setDenunciando(null)} />}
      {protegido && (
        <div className="privacidad" role="note">
          <span>
            <b>Privacidad avanzada activada.</b> En este chat la web no deja copiar el texto ni guardar los archivos. Es una
            cortesía entre aparatos, no un candado: un navegador no puede impedir una captura de pantalla.
          </span>
        </div>
      )}
      {verHuellas && <Huellas c={c} onCerrar={() => setVerHuellas(false)} />}
      {dialogo === 'ubicacion' && (
        <DialogoUbicacion conversacionId={c.id} pedidoId={contestando} onCerrar={() => { setDialogo(null); setContestando(undefined); }} />
      )}
      {dialogo === 'encuesta' && <DialogoEncuesta conversacionId={c.id} onCerrar={() => setDialogo(null)} />}
      {dialogo === 'evento' && <DialogoEvento conversacionId={c.id} onCerrar={() => setDialogo(null)} />}
      {hiloDe && (
        <DialogoHilo
          raiz={hiloDe}
          respuestas={hilos.de(hiloDe.id).map((x) => x.m)}
          onIr={(m) => irAMensaje(m.id)}
          onResponder={() => { const r = hiloDe; setHiloDe(null); setEditando(null); setCitado(r); caja.current?.focus(); }}
          onCerrar={() => setHiloDe(null)}
        />
      )}
      {verGifs && <PanelGifs conversacionId={c.id} onCerrar={() => setVerGifs(false)} />}
      {verStickers && <PanelStickers conversacionId={c.id} onCerrar={() => setVerStickers(false)} />}
      {reenviando && <DialogoReenviar m={reenviando} actual={c.id} onCerrar={() => setReenviando(null)} />}
      {verTemporales && <DialogoTemporales actual={c.temporalesSegundos ?? 0} conversacionId={c.id} onCerrar={() => setVerTemporales(false)} />}
      <div
        className={`mensajes ${protegido ? 'protegido' : ''}`} role="log" aria-live="polite" ref={cajaMsjs} onScroll={alScroll}
        // Privacidad avanzada: sin copiar ni cortar desde la lista de mensajes.
        onCopy={protegido ? (ev) => ev.preventDefault() : undefined}
        onCut={protegido ? (ev) => ev.preventDefault() : undefined}
        onDragStart={protegido ? (ev) => ev.preventDefault() : undefined}
      >
        {limite < mensajes.length && (
          <div className="cargar-mas"><span>Cargando mensajes anteriores…</span></div>
        )}
        {desconocido?.tarjeta && limite >= mensajes.length && (
          <TarjetaContexto d={desconocido} onBloquear={() => setBloqueando(true)} onDenunciar={setDenunciando} onError={setErrorArchivo} />
        )}
        {visibles.map((m, i) => {
          const prev = visibles[i - 1];
          const nuevoDia = !prev || new Date(prev.creadoEn).toDateString() !== new Date(m.creadoEn).toDateString();
          return (
            <Fragment key={m.id}>
              {nuevoDia && <div className="dia-sep"><span>{diaDe(m.creadoEn)}</span></div>}
              <Burbuja m={m} esGrupo={esGrupo} resaltado={m.id === idActual || m.id === irA} ctx={ctx}
                onResponder={() => { setEditando(null); setCitado(m); caja.current?.focus(); }}
                onEditar={() => { setCitado(null); setEditando(m); setBorrador(m.texto); caja.current?.focus(); }}
                onReenviar={() => setReenviando(m)} />
              {!m.retirado && !m.sistema && hilos.cuantas(m.id) > 0 && (
                <ContadorHilo cuantas={hilos.cuantas(m.id)} esMio={m.esMio} onAbrir={() => setHiloDe(m)} />
              )}
            </Fragment>
          );
        })}
        <div ref={fin} />
      </div>
      {(citado || editando || errorArchivo) && (
        <div className="contexto">
          {citado && <span>Respondiendo a <b>@{citado.autor}</b>: {(citado.texto || citado.adjunto?.nombre || '').slice(0, 80)}</span>}
          {editando && <span>Editando tu mensaje</span>}
          {errorArchivo && <span className="error">{errorArchivo}</span>}
          <button className="enlace" onClick={() => { setCitado(null); setEditando(null); setErrorArchivo(null); if (editando) setBorrador(''); }}>Cancelar</button>
        </div>
      )}
      {c.esSolicitud ? (
        <footer className="solicitud">
          <span>
            <b>{titulo(c)}</b> te escribió por primera vez. Si aceptas, podrá seguir escribiéndote y sabrá que leíste; si
            rechazas, el chat desaparece de tu lista.
          </span>
          <span className="acciones">
            <button className="enlace" onClick={() => void decidirSolicitud(c.id, false).then(onAtras).catch((x: Error) => setErrorArchivo(x.message))}>Rechazar</button>
            <button onClick={() => void decidirSolicitud(c.id, true).catch((x: Error) => setErrorArchivo(x.message))}>Aceptar</button>
          </span>
        </footer>
      ) : (
      <footer className="escribir">
        <input ref={selector} type="file" multiple hidden onChange={(e) => elegirArchivo(e.target.files)} />
        <button className="adjuntar" onClick={() => setMenuMas((v) => !v)} aria-label="Más: ubicación, encuesta, evento"
          aria-haspopup="menu" aria-expanded={menuMas} title="Ubicación, encuesta, evento" disabled={!!editando}>
          <svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true">
            <path d="M12 5v14M5 12h14" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" />
          </svg>
        </button>
        {menuMas && (
          <>
            <div className="velo-menu" onClick={() => setMenuMas(false)} />
            <div className="menu-msj menu-mas" role="menu">
              <button className="menu-it" role="menuitem" onClick={() => { setMenuMas(false); setContestando(undefined); setDialogo('ubicacion'); }}>
                Compartir mi ubicación
              </button>
              {sePuedePedirUbicacion(c) && (
                <button className="menu-it" role="menuitem" onClick={() => {
                  setMenuMas(false);
                  void pedirUbicacion(c.id).catch((x: Error) => setErrorArchivo(x.message));
                }}>Pedir su ubicación</button>
              )}
              {puedeCrearEncuesta(c) && (
                <button className="menu-it" role="menuitem" onClick={() => { setMenuMas(false); setDialogo('encuesta'); }}>Encuesta</button>
              )}
              {puedeCrearEvento(c) && (
                <button className="menu-it" role="menuitem" onClick={() => { setMenuMas(false); setDialogo('evento'); }}>Evento</button>
              )}
            </div>
          </>
        )}
        <button className="adjuntar" onClick={() => selector.current?.click()} aria-label="Adjuntar un archivo" title="Adjuntar (el texto escrito va como pie)" disabled={!!editando}>
          <svg width="20" height="20" viewBox="0 0 24 24" aria-hidden="true">
            <path d="M21 11.5l-8.6 8.6a5.5 5.5 0 0 1-7.8-7.8l8.6-8.6a3.7 3.7 0 0 1 5.2 5.2l-8.6 8.6a1.8 1.8 0 0 1-2.6-2.6L15 7" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" />
          </svg>
        </button>
        <button className="adjuntar" onClick={() => setVerGifs(true)} aria-label="Enviar un GIF" title="GIF" disabled={!!editando}>
          GIF
        </button>
        <button className="adjuntar" onClick={() => setVerStickers(true)} aria-label="Enviar un sticker" title="Stickers" disabled={!!editando}>
          🙂
        </button>
        {!borrador.trim() && !editando && <Grabador conversacionId={c.id} onError={setErrorArchivo} />}
        {sugerencias.length > 0 && (
          <div className="menciones" role="listbox">
            {sugerencias.map((p) => (
              <button key={p.username} role="option" aria-selected={false} onClick={() => elegirMencion(p.username)}>
                <b>@{p.username}</b>{p.nombreMostrado ? ` · ${p.nombreMostrado}` : ''}
              </button>
            ))}
          </div>
        )}
        <textarea
          ref={caja}
          value={borrador}
          onChange={(e) => { setBorrador(e.target.value); setMencion(detectarMencion(e.target.value, e.target.selectionStart ?? e.target.value.length)); }}
          onKeyDown={tecla}
          placeholder="Mensaje"
          rows={1}
          aria-label="Mensaje"
        />
        <button onClick={enviar} disabled={!borrador.trim()}>{editando ? 'Guardar' : 'Enviar'}</button>
      </footer>
      )}
    </>
  );
}
