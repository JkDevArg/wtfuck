// Las tarjetas del contenido con estructura (módulo M de la app) y los diálogos
// para crearlo desde la web.
//
// Referencia: app/.../ui/ContenidoEspecial.kt, PedidoUbicacionUi.kt,
// LlamadaProgramadaUi.kt y Hilo.kt. Todo lo que llega de un sobre ajeno se
// dibuja después de pasar por contenidoSeguro.ts: aquí no se pinta un campo crudo.
//
// Mapas: la web NO dibuja mapas ni pide baldosas a nadie, nunca sola. Lo único
// que hay son enlaces que la persona toca (OpenStreetMap o `geo:`), igual que el
// botón "Abrir en el mapa" del teléfono, que le pasa el punto a otra app.
import { useEffect, useState, useSyncExternalStore, type FormEvent, type ReactNode } from 'react';
import {
  contactoSeguro, contarVotos, cuantosVotaron, encuestaSegura, eventoSeguro, haceCuanto, llamadaAbierta, llamadaPasada,
  margenLegible, coordenadasLegibles, RESPUESTAS_EVENTO, rotuloLlamada, ubicacionSegura, vivaSegura, votoTrasTocar,
} from './datos/contenidoSeguro';
import {
  crearEncuesta, crearEvento, enviarUbicacion, motor, votar, votosDe, type Mensaje,
} from './datos/motor';
import {
  TopesConsulta, type CargaContacto, type CargaEncuesta, type CargaEvento, type CargaUbicacion, type CargaUbicacionViva,
  type LlamadaProgramada,
} from './datos/protocolo';

const usarMotor = () => useSyncExternalStore(motor.suscribir, motor.instantanea);

/** La hora, que avanza sola cada `cadaMs` mientras `activo`. Para lo que depende del reloj y no del dato. */
function useAhora(cadaMs: number, activo = true): number {
  const [ahora, setAhora] = useState(() => Date.now());
  useEffect(() => {
    if (!activo) return;
    const t = setInterval(() => setAhora(Date.now()), cadaMs);
    return () => clearInterval(t);
  }, [cadaMs, activo]);
  // Si la tarjeta se vuelve a dibujar por otra razón (llegó una actualización),
  // que no use la hora vieja del último tic: diría "quedan 16 min" con 15.
  return Math.max(ahora, Date.now());
}

/** "dd/mm/aa hh:mm", como `fechaLarga` de la app. */
export function fechaLarga(ms: number): string {
  if (ms <= 0) return '';
  const d = new Date(ms);
  return `${d.toLocaleDateString('es-PE', { day: '2-digit', month: '2-digit', year: '2-digit' })} ${d.toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit' })}`;
}

/** "lun 9 dic, 17:00", como `LlamadasProgramadas.fecha`. */
function fechaLlamada(ms: number): string {
  const d = new Date(ms);
  const dia = d.toLocaleDateString('es-PE', { weekday: 'short', day: 'numeric', month: 'short' }).replace(/\./g, '');
  return `${dia}, ${d.toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit' })}`;
}

const IcoLugar = () => <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M12 21s-7-6.2-7-11.5a7 7 0 0 1 14 0C19 14.8 12 21 12 21z" /><circle cx="12" cy="9.5" r="2.5" /></svg>;
const IcoEncuesta = () => <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 20V10M12 20V4M19 20v-7" /></svg>;
const IcoEvento = () => <svg viewBox="0 0 24 24" aria-hidden="true"><rect x="3" y="5" width="18" height="16" rx="2" /><path d="M3 10h18M8 3v4M16 3v4" /></svg>;
const IcoPersona = () => <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="8" r="4" /><path d="M4 21a8 8 0 0 1 16 0" /></svg>;
const IcoLlamada = () => <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M22 16.9v3a2 2 0 0 1-2.2 2 19.8 19.8 0 0 1-8.6-3.1 19.5 19.5 0 0 1-6-6A19.8 19.8 0 0 1 2.1 4.2 2 2 0 0 1 4.1 2h3a2 2 0 0 1 2 1.7c.1 1 .4 1.9.7 2.8a2 2 0 0 1-.5 2.1L8.1 9.9a16 16 0 0 0 6 6l1.3-1.3a2 2 0 0 1 2.1-.5c.9.3 1.8.6 2.8.7a2 2 0 0 1 1.7 2z" /></svg>;
const IcoVivo = () => <svg viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="2" /><path d="M8.5 8.5a5 5 0 0 0 0 7M15.5 8.5a5 5 0 0 1 0 7M5.6 5.6a9 9 0 0 0 0 12.8M18.4 5.6a9 9 0 0 1 0 12.8" /></svg>;
export const IcoHilo = () => <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M21 12a8 8 0 0 1-11.6 7.1L4 20l1-4.4A8 8 0 1 1 21 12z" /></svg>;

function Rotulo({ icono, texto, apagado }: { icono: ReactNode; texto: string; apagado?: boolean }) {
  return <span className={`tarjeta-rotulo ${apagado ? 'apagado' : ''}`}>{icono}<span>{texto}</span></span>;
}

/**
 * Los enlaces para abrir un punto. Los toca la persona: la página no le pide
 * nada a OpenStreetMap por su cuenta. `noreferrer` para no contarle de dónde vino.
 */
function EnlacesMapa({ osm, geo }: { osm: string | null; geo: string | null }) {
  if (!osm || !geo) return null;
  return (
    <span className="tarjeta-acciones">
      <a className="enlace cian" href={osm} target="_blank" rel="noopener noreferrer"
        title="Se abre OpenStreetMap en otra pestaña: ese sitio verá qué lugar estás mirando.">Abrir en el mapa</a>
      <a className="enlace tenue" href={geo} title="Lo abre la app de mapas de tu equipo, si tiene una.">geo:</a>
    </span>
  );
}

// ---------------------------------------------------------------------------
//  Ubicación
// ---------------------------------------------------------------------------

export function TarjetaUbicacion({ c }: { c: CargaUbicacion }) {
  const v = ubicacionSegura(c);
  return (
    <div className="tarjeta">
      <Rotulo icono={<IcoLugar />} texto="Ubicación" />
      {v.etiqueta.trim() && <span className="tarjeta-titulo">{v.etiqueta}</span>}
      {v.etiquetaRecortada && <span className="tarjeta-aviso">La etiqueta es más larga de lo que se puede mostrar.</span>}
      <span className={`coordenadas ${v.coordenadas ? '' : 'error'}`}>{v.coordenadas ?? 'Posición no válida'}</span>
      <span className="tenue">{v.margen ?? 'Margen desconocido'}</span>
      <EnlacesMapa osm={v.osm} geo={v.geo} />
    </div>
  );
}

/**
 * Una ubicación que se sigue moviendo. Lo que dice depende del RELOJ: vencida
 * es vencida aunque no haya llegado ningún aviso (al teléfono que comparte se
 * le puede acabar la batería). Late cada 30 s, como en la app.
 */
export function TarjetaViva({ c, esMia }: { c: CargaUbicacionViva; esMia: boolean }) {
  const ahora = useAhora(30_000, c.hasta > Date.now());
  const v = vivaSegura(c, ahora);
  return (
    <div className="tarjeta">
      <Rotulo icono={<IcoVivo />} texto={v.enVivo ? 'En tiempo real' : 'Ubicación en tiempo real'} apagado={!v.enVivo} />
      <span className={v.enVivo ? 'vivo' : 'tenue'}>{v.enVivo ? v.queda : 'Terminó'}</span>
      <span className={`coordenadas ${v.coordenadas ? '' : 'error'}`}>{v.coordenadas ?? 'Posición no válida'}</span>
      <span className="tenue">{v.margen ?? 'Margen desconocido'}</span>
      {v.enVivo && c.recibidaEn > 0 && <span className="tenue">actualizado {haceCuanto(ahora - c.recibidaEn)}</span>}
      {!c.conMapa && <span className="tarjeta-nota">Compartido en modo oculto: quien la comparte no aceptó mapas.</span>}
      <EnlacesMapa osm={v.osm} geo={v.geo} />
      {esMia && v.enVivo && <span className="tarjeta-nota">La compartes desde tu teléfono: córtala desde ahí.</span>}
    </div>
  );
}

// ---------------------------------------------------------------------------
//  Contacto
// ---------------------------------------------------------------------------

export function TarjetaContacto({ c, onAbrir }: { c: CargaContacto; onAbrir: (username: string) => void }) {
  const v = contactoSeguro(c);
  return (
    <div className="tarjeta">
      <Rotulo icono={<IcoPersona />} texto="Contacto" />
      <span className="tarjeta-titulo">{v.nombre}</span>
      {v.username ? <span className="tenue">@{v.username}</span> : <span className="tarjeta-aviso">Sin una cuenta válida</span>}
      {/* Sin cuenta no hay botón: mandaría a un 404 y daría a entender que existe. */}
      {v.username && (
        <span className="tarjeta-acciones">
          <button className="enlace cian" onClick={() => onAbrir(v.username!)}>Abrir conversación</button>
        </span>
      )}
    </div>
  );
}

// ---------------------------------------------------------------------------
//  Encuesta y evento
// ---------------------------------------------------------------------------

function useVotos(m: Mensaje) {
  const e = usarMotor();
  const yo = e.sesion?.username.toLowerCase() ?? '';
  // `e.votos` en la dependencia de render: votosDe lee el mismo estado.
  void e.votos;
  const votos = votosDe(m);
  const mio = votos.find((v) => v.votante.toLowerCase() === yo)?.opciones ?? [];
  return { votos, mio };
}

export function TarjetaEncuesta({ m, c }: { m: Mensaje; c: CargaEncuesta }) {
  const v = encuestaSegura(c);
  const ahora = useAhora(30_000, v.cierraEn > Date.now());
  const { votos, mio } = useVotos(m);
  const [error, setError] = useState<string | null>(null);
  const cerrada = v.cierraEn > 0 && v.cierraEn <= ahora;
  const cuenta = contarVotos(votos, v.opciones.length);
  const votantes = cuantosVotaron(votos);
  // Mientras el mensaje no salió, no hay encuesta del otro lado a la que votar.
  const puede = !cerrada && m.estado !== 'pendiente' && m.estado !== 'fallido';
  const tocar = (i: number) => {
    setError(null);
    void votar(m, votoTrasTocar(mio, i, v.multiple)).catch((x: Error) => setError(x.message));
  };
  return (
    <div className="tarjeta encuesta" role="group" aria-label={`Encuesta: ${v.pregunta}`}>
      <Rotulo icono={<IcoEncuesta />} texto={cerrada ? 'Encuesta cerrada' : v.multiple ? 'Varias respuestas' : 'Una respuesta'} apagado={cerrada} />
      <span className="tarjeta-titulo">{v.pregunta}</span>
      {v.preguntaRecortada && <span className="tarjeta-aviso">La pregunta es más larga de lo que se puede mostrar.</span>}
      <span className="opciones-voto">
        {v.opciones.map((o, i) => {
          const elegida = mio.includes(i);
          const n = cuenta[i] ?? 0;
          const pct = votantes > 0 ? Math.round((n / votantes) * 100) : 0;
          return (
            <button key={i} className={`opcion-voto ${elegida ? 'elegida' : ''}`} disabled={!puede}
              role={v.multiple ? 'checkbox' : 'radio'} aria-checked={elegida}
              aria-label={`${o}: ${n} ${n === 1 ? 'voto' : 'votos'}, ${pct} %`}
              onClick={() => tocar(i)}>
              <span className="barra" style={{ width: `${pct}%` }} aria-hidden="true" />
              <span className="marca-voto" aria-hidden="true">{elegida ? '●' : '○'}</span>
              <span className="etiqueta-voto">{o}</span>
              {n > 0 && <span className="cuenta-voto">{n}</span>}
            </button>
          );
        })}
      </span>
      {v.opcionesRecortadas && <span className="tarjeta-aviso">Esta encuesta trae más opciones de las que se pueden mostrar.</span>}
      <span className="tenue">{votantes === 0 ? 'Todavía no votó nadie' : votantes === 1 ? '1 voto' : `${votantes} votos`}</span>
      {!cerrada && v.cierraEn > 0 && <span className="tenue">Cierra el {fechaLarga(v.cierraEn)}</span>}
      {/* Antes de votar, no después: en un chat cifrado el voto no puede ser secreto. */}
      <span className="tarjeta-nota">Los demás pueden ver tu voto</span>
      {error && <span className="error">{error}</span>}
    </div>
  );
}

export function TarjetaEvento({ m, c }: { m: Mensaje; c: CargaEvento }) {
  const v = eventoSeguro(c);
  const ahora = useAhora(60_000, v.cuandoMs !== null && v.cuandoMs > Date.now());
  const { votos, mio } = useVotos(m);
  const [error, setError] = useState<string | null>(null);
  const cuenta = contarVotos(votos, RESPUESTAS_EVENTO.length);
  const pasado = v.cuandoMs !== null && v.cuandoMs <= ahora;
  const elegida = mio[0];
  const puede = m.estado !== 'pendiente' && m.estado !== 'fallido';
  return (
    <div className="tarjeta" role="group" aria-label={`Evento: ${v.titulo}`}>
      <Rotulo icono={<IcoEvento />} texto={pasado ? 'Evento pasado' : 'Evento'} apagado={pasado} />
      <span className="tarjeta-titulo">{v.titulo}</span>
      <span className={v.cuandoMs !== null ? 'tenue' : 'error'}>{v.cuandoMs !== null ? fechaLarga(v.cuandoMs) : 'Fecha no válida'}</span>
      {v.lugar.trim() && <span className="tenue">{v.lugar}</span>}
      {v.nota.trim() && <span className="tarjeta-nota-larga">{v.nota}</span>}
      {v.notaRecortada && <span className="tarjeta-aviso">La nota es más larga de lo que se puede mostrar.</span>}
      <span className="respuestas-evento" role="radiogroup" aria-label="Asistencia">
        {RESPUESTAS_EVENTO.map((r, i) => (
          <button key={r} role="radio" aria-checked={elegida === i} className={`resp-${i} ${elegida === i ? 'elegida' : ''}`} disabled={!puede}
            onClick={() => { setError(null); void votar(m, elegida === i ? [] : [i]).catch((x: Error) => setError(x.message)); }}>
            {r}{cuenta[i] > 0 ? ` ${cuenta[i]}` : ''}
          </button>
        ))}
      </span>
      {error && <span className="error">{error}</span>}
    </div>
  );
}

// ---------------------------------------------------------------------------
//  Las tarjetas que viajan dentro de un texto
// ---------------------------------------------------------------------------

/**
 * Una llamada programada. El servidor no la agenda: a la hora, alguien llama
 * como siempre. "Llamar ahora" aparece 10 min antes y hasta 2 h después.
 */
export function TarjetaLlamada({ lp, puedeLlamar, onLlamar }: { lp: LlamadaProgramada; puedeLlamar: boolean; onLlamar: (conVideo: boolean) => void }) {
  const ahora = useAhora(30_000);
  const pasada = llamadaPasada(lp.cuandoMs, ahora);
  return (
    <div className="tarjeta">
      <Rotulo icono={<IcoLlamada />} texto={rotuloLlamada(lp.conVideo, pasada)} apagado={pasada} />
      <span className="tarjeta-titulo">{lp.titulo}</span>
      <span className="tenue">{fechaLlamada(lp.cuandoMs)}</span>
      {!pasada && llamadaAbierta(lp.cuandoMs, ahora) && puedeLlamar && (
        <button className="tarjeta-boton" onClick={() => onLlamar(lp.conVideo)}>Llamar ahora</button>
      )}
    </div>
  );
}

/**
 * Un pedido de ubicación. Quien lo hizo ve solo que lo pidió: no hay "visto"
 * ni "rechazado", y no contestar también es una respuesta.
 */
export function TarjetaPedido({ m, onContestar }: { m: Mensaje; onContestar: () => void }) {
  const contestado = (m.pedidoUbicacion?.contestadoEn ?? 0) > 0;
  return (
    <div className="tarjeta">
      <Rotulo icono={<IcoLugar />} texto="Pedido de ubicación" />
      <span className="tarjeta-titulo">{m.esMio ? 'Le pediste su ubicación' : `@${m.autor} te pidió tu ubicación`}</span>
      {!m.esMio && (contestado ? (
        <>
          <span className="tenue">Ya la compartiste</span>
          <span className="tarjeta-acciones"><button className="enlace cian" onClick={onContestar}>Compartir otra vez</button></span>
        </>
      ) : (
        <button className="tarjeta-boton" onClick={onContestar}>Compartir mi ubicación</button>
      ))}
    </div>
  );
}

// ---------------------------------------------------------------------------
//  Compartir mi ubicación (una vez)
// ---------------------------------------------------------------------------

type Lectura =
  | { fase: 'leyendo' }
  | { fase: 'lista'; lat: number; lon: number; precision: number }
  | { fase: 'error'; mensaje: string };

function errorDeGeo(e: GeolocationPositionError): string {
  if (e.code === e.PERMISSION_DENIED) return 'El navegador no deja leer tu ubicación. Revisa el permiso de este sitio.';
  if (e.code === e.TIMEOUT) return 'Tardó demasiado en saber dónde estás. Prueba otra vez.';
  return 'No se pudo saber dónde estás.';
}

/**
 * Lee la posición UNA vez y la muestra con su margen ANTES de mandar nada. No
 * hay "en vivo" en la web: seguir mandando la posición exige que la pestaña
 * siga abierta, y eso no se puede prometer.
 */
export function DialogoUbicacion({ conversacionId, pedidoId, onCerrar }: { conversacionId: string; pedidoId?: string; onCerrar: () => void }) {
  const [lectura, setLectura] = useState<Lectura>({ fase: 'leyendo' });
  const [etiqueta, setEtiqueta] = useState('');
  const [conMapa, setConMapa] = useState(false);
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [intento, setIntento] = useState(0);

  useEffect(() => {
    if (!('geolocation' in navigator)) {
      setLectura({ fase: 'error', mensaje: 'Este navegador no sabe dar la ubicación.' });
      return;
    }
    let vivo = true;
    setLectura({ fase: 'leyendo' });
    navigator.geolocation.getCurrentPosition(
      (p) => vivo && setLectura({ fase: 'lista', lat: p.coords.latitude, lon: p.coords.longitude, precision: p.coords.accuracy }),
      (e) => vivo && setLectura({ fase: 'error', mensaje: errorDeGeo(e) }),
      { enableHighAccuracy: true, timeout: 20_000, maximumAge: 0 },
    );
    return () => { vivo = false; };
  }, [intento]);

  async function enviar(ev: FormEvent) {
    ev.preventDefault();
    if (lectura.fase !== 'lista') return;
    setEnviando(true);
    setError(null);
    try {
      await enviarUbicacion(conversacionId, lectura.lat, lectura.lon, lectura.precision, etiqueta, conMapa, pedidoId);
      onCerrar();
    } catch (x) {
      setError(x instanceof Error ? x.message : 'No se pudo mandar.');
      setEnviando(false);
    }
  }

  const coords = lectura.fase === 'lista' ? coordenadasLegibles(lectura.lat, lectura.lon) : null;
  const margen = lectura.fase === 'lista' ? margenLegible(Math.round(lectura.precision)) : null;
  return (
    <div className="velo" role="dialog" aria-modal="true" aria-label="Compartir mi ubicación" onClick={onCerrar}>
      <form className="panel formulario" onClick={(e) => e.stopPropagation()} onSubmit={enviar}>
        <h2>Compartir mi ubicación</h2>
        <p className="tenue">Se manda una sola vez, cifrada como un mensaje. Revísala antes de enviarla.</p>
        {lectura.fase === 'leyendo' && <p className="tenue" role="status">Leyendo tu ubicación…</p>}
        {lectura.fase === 'error' && (
          <>
            <p className="error" role="alert">{lectura.mensaje}</p>
            <button type="button" className="secundario" onClick={() => setIntento((x) => x + 1)}>Probar otra vez</button>
          </>
        )}
        {lectura.fase === 'lista' && (
          <div className="previa-ubicacion">
            <span className={`coordenadas ${coords ? '' : 'error'}`}>{coords ?? 'Posición no válida'}</span>
            <span className="tenue">{margen ?? 'Margen desconocido'}</span>
            {lectura.precision > 1000 && (
              <span className="tarjeta-aviso">El margen es grande: el navegador no sabe bien dónde estás (sin GPS suele usar la red).</span>
            )}
            <button type="button" className="enlace cian" onClick={() => setIntento((x) => x + 1)}>Volver a leer</button>
          </div>
        )}
        <label>Etiqueta (opcional)
          <input value={etiqueta} onChange={(e) => setEtiqueta(e.target.value)} maxLength={80} placeholder="Ej.: Estoy en la puerta" />
        </label>
        <label className="casilla">
          <input type="checkbox" checked={conMapa} onChange={(e) => setConMapa(e.target.checked)} />
          <span>Permitir que se vea en un mapa. Para dibujarlo, el otro aparato le pide las imágenes a OpenStreetMap, y ese servidor se entera del lugar.</span>
        </label>
        {error && <p className="error" role="alert">{error}</p>}
        <div className="botonera">
          <button type="button" className="secundario" onClick={onCerrar}>Cancelar</button>
          <button type="submit" disabled={lectura.fase !== 'lista' || !coords || enviando}>{enviando ? 'Enviando…' : 'Enviar ubicación'}</button>
        </div>
      </form>
    </div>
  );
}

// ---------------------------------------------------------------------------
//  Crear encuesta y evento
// ---------------------------------------------------------------------------

/** Un `datetime-local` a epoch ms, en la hora del navegador. 0 si está vacío. */
const deFechaLocal = (v: string) => (v ? new Date(v).getTime() : 0);

export function DialogoEncuesta({ conversacionId, onCerrar }: { conversacionId: string; onCerrar: () => void }) {
  const [pregunta, setPregunta] = useState('');
  const [opciones, setOpciones] = useState(['', '']);
  const [multiple, setMultiple] = useState(false);
  const [cierre, setCierre] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);

  async function enviar(ev: FormEvent) {
    ev.preventDefault();
    setEnviando(true);
    setError(null);
    try {
      await crearEncuesta(conversacionId, pregunta, opciones, multiple, deFechaLocal(cierre));
      onCerrar();
    } catch (x) {
      setError(x instanceof Error ? x.message : 'No se pudo crear.');
      setEnviando(false);
    }
  }

  return (
    <div className="velo" role="dialog" aria-modal="true" aria-label="Nueva encuesta" onClick={onCerrar}>
      <form className="panel formulario" onClick={(e) => e.stopPropagation()} onSubmit={enviar}>
        <h2>Nueva encuesta</h2>
        <label>Pregunta
          <input value={pregunta} onChange={(e) => setPregunta(e.target.value)} maxLength={200} required autoFocus />
        </label>
        <fieldset className="opciones-nuevas">
          <legend>Opciones</legend>
          {opciones.map((o, i) => (
            <span key={i} className="opcion-nueva">
              <input value={o} maxLength={100} aria-label={`Opción ${i + 1}`} placeholder={`Opción ${i + 1}`}
                onChange={(e) => setOpciones(opciones.map((x, j) => (j === i ? e.target.value : x)))} />
              {opciones.length > 2 && (
                <button type="button" className="enlace" aria-label={`Quitar la opción ${i + 1}`}
                  onClick={() => setOpciones(opciones.filter((_, j) => j !== i))}>×</button>
              )}
            </span>
          ))}
          {opciones.length < TopesConsulta.OPCIONES && (
            <button type="button" className="enlace cian" onClick={() => setOpciones([...opciones, ''])}>Agregar opción</button>
          )}
        </fieldset>
        <label className="casilla">
          <input type="checkbox" checked={multiple} onChange={(e) => setMultiple(e.target.checked)} />
          <span>Permitir varias respuestas</span>
        </label>
        <label>Cierra (opcional)
          <input type="datetime-local" value={cierre} onChange={(e) => setCierre(e.target.value)} />
        </label>
        <p className="tenue">Los demás van a ver qué votó cada uno: con cifrado de punta a punta una encuesta no puede ser anónima.</p>
        {error && <p className="error" role="alert">{error}</p>}
        <div className="botonera">
          <button type="button" className="secundario" onClick={onCerrar}>Cancelar</button>
          <button type="submit" disabled={enviando}>{enviando ? 'Enviando…' : 'Crear encuesta'}</button>
        </div>
      </form>
    </div>
  );
}

export function DialogoEvento({ conversacionId, onCerrar }: { conversacionId: string; onCerrar: () => void }) {
  const [titulo, setTitulo] = useState('');
  const [cuando, setCuando] = useState('');
  const [lugar, setLugar] = useState('');
  const [nota, setNota] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);

  async function enviar(ev: FormEvent) {
    ev.preventDefault();
    setEnviando(true);
    setError(null);
    try {
      await crearEvento(conversacionId, titulo, deFechaLocal(cuando), lugar, nota);
      onCerrar();
    } catch (x) {
      setError(x instanceof Error ? x.message : 'No se pudo crear.');
      setEnviando(false);
    }
  }

  return (
    <div className="velo" role="dialog" aria-modal="true" aria-label="Nuevo evento" onClick={onCerrar}>
      <form className="panel formulario" onClick={(e) => e.stopPropagation()} onSubmit={enviar}>
        <h2>Nuevo evento</h2>
        <label>Título
          <input value={titulo} onChange={(e) => setTitulo(e.target.value)} maxLength={120} required autoFocus />
        </label>
        <label>Cuándo
          <input type="datetime-local" value={cuando} onChange={(e) => setCuando(e.target.value)} required />
        </label>
        <label>Lugar (opcional)
          <input value={lugar} onChange={(e) => setLugar(e.target.value)} maxLength={120} />
        </label>
        <label>Nota (opcional)
          <textarea value={nota} onChange={(e) => setNota(e.target.value)} maxLength={280} rows={3} />
        </label>
        <p className="tenue">Cada uno responde Voy, Quizás o No voy, y todos ven quién respondió qué.</p>
        {error && <p className="error" role="alert">{error}</p>}
        <div className="botonera">
          <button type="button" className="secundario" onClick={onCerrar}>Cancelar</button>
          <button type="submit" disabled={enviando}>{enviando ? 'Enviando…' : 'Crear evento'}</button>
        </div>
      </form>
    </div>
  );
}

// ---------------------------------------------------------------------------
//  Hilo
// ---------------------------------------------------------------------------

function resumenDe(m: Mensaje): string {
  if (m.retirado) return 'Mensaje eliminado';
  if (m.texto) return m.texto;
  const a = m.adjunto;
  if (!a) return '';
  return { imagen: 'Foto', sticker: 'Sticker', video: 'Video', audio: 'Audio', nota_voz: 'Nota de voz' }[a.clase as string] ?? a.nombre;
}

/** "3 respuestas" debajo de un mensaje con hilo, del lado de quien lo escribió. */
export function ContadorHilo({ cuantas, esMio, onAbrir }: { cuantas: number; esMio: boolean; onAbrir: () => void }) {
  return (
    <button className={`contador-hilo ${esMio ? 'mia' : 'suya'}`} onClick={onAbrir} aria-label={`Ver el hilo: ${cuantas} ${cuantas === 1 ? 'respuesta' : 'respuestas'}`}>
      <IcoHilo />{cuantas === 1 ? '1 respuesta' : `${cuantas} respuestas`}
    </button>
  );
}

/** El mensaje y todo lo que le respondieron, en orden. Tocar una respuesta lleva a ella en el chat. */
export function DialogoHilo({ raiz, respuestas, onIr, onResponder, onCerrar }: {
  raiz: Mensaje; respuestas: Mensaje[]; onIr: (m: Mensaje) => void; onResponder: () => void; onCerrar: () => void;
}) {
  const quien = (m: Mensaje) => (m.esMio ? 'Tú' : `@${m.autor}`);
  return (
    <div className="velo" role="dialog" aria-modal="true" aria-label="Hilo" onClick={onCerrar}>
      <div className="panel hilo" onClick={(e) => e.stopPropagation()}>
        <h2>Hilo</h2>
        <button className="hilo-raiz" onClick={() => onIr(raiz)}>
          <b>{quien(raiz)}</b><span>{resumenDe(raiz)}</span><span className="tenue">{fechaLarga(raiz.creadoEn)}</span>
        </button>
        <p className="seccion">{respuestas.length === 1 ? '1 respuesta' : `${respuestas.length} respuestas`}</p>
        <ul className="hilo-lista">
          {respuestas.map((m) => (
            <li key={m.id}>
              <button onClick={() => onIr(m)}>
                <b>{quien(m)}</b>
                {m.cita && m.cita.id !== raiz.id && <span className="tenue">a @{m.cita.autor}</span>}
                <span>{resumenDe(m)}</span>
                <span className="tenue">{fechaLarga(m.creadoEn)}</span>
              </button>
            </li>
          ))}
        </ul>
        <div className="botonera">
          <button className="secundario" onClick={onCerrar}>Cerrar</button>
          <button onClick={onResponder}>Responder</button>
        </div>
      </div>
    </div>
  );
}
