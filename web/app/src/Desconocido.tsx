// Tarjeta de contexto y alerta de estafas en un chat directo con alguien que
// no está en tus contactos. Espejo de TarjetaContextoUi.kt de la app; la
// lógica (sin red y probada) vive en datos/contexto.ts.
import { useEffect, useMemo, useState } from 'react';
import {
  agregarContacto, bloquear, contextoDelServidor, denunciarPersona, misContactos, MOTIVOS_DENUNCIA,
  type Conversacion, type ContactoServidor, type Mensaje,
} from './datos/motor';
import {
  alertaEstafasActiva, contactoParecido, esDeConfianza, gruposEnComun, marcarDeConfianza, MOTIVOS, mostrarTarjeta,
  revisarEstafa, textoAntiguedad, textoGrupos, textoOrigen, type ContactoBasico, type Motivo,
} from './datos/contexto';

export interface Desconocido {
  username: string;
  /** La tarjeta, si toca mostrarla. */
  tarjeta: null | { grupos: string[]; pareceA: ContactoBasico | null; antiguedad: string | null; origen: string | null };
  /** Motivos de la alerta de estafas; vacío si no hay alerta. */
  motivos: Motivo[];
  agregar: () => Promise<void>;
  deConfianza: () => void;
}

/**
 * Lo que la tarjeta y la alerta necesitan de este chat. Nada si no es una
 * directa, si el otro ya es contacto o si no se pudieron leer los contactos
 * (ante la duda no se acusa a nadie, igual que la app).
 */
export function usarDesconocido(c: Conversacion, mensajes: Mensaje[], todas: Conversacion[]): Desconocido | null {
  const esDirecta = c.tipo === 'directa';
  const username = c.nombre.toLowerCase();
  const [contactos, setContactos] = useState<ContactoServidor[] | null>(null);
  const [antiguedad, setAntiguedad] = useState<string | null>(null);
  const [origen, setOrigen] = useState<string | null>(null);
  const [confiado, setConfiado] = useState(() => esDeConfianza(c.id));
  const [vuelta, setVuelta] = useState(0);

  useEffect(() => {
    setConfiado(esDeConfianza(c.id));
    setContactos(null);
    setAntiguedad(null);
    setOrigen(null);
    if (!esDirecta) return;
    let vivo = true;
    misContactos().then((l) => { if (vivo) setContactos(l); }).catch(() => undefined);
    return () => { vivo = false; };
  }, [c.id, esDirecta, vuelta]);

  const leEscribi = mensajes.some((m) => m.esMio && !m.sistema);
  const suyos = useMemo(() => mensajes.filter((m) => !m.esMio && !m.sistema), [mensajes]);
  const meEscribio = suyos.length > 0;
  const esContacto = contactos === null || contactos.some((k) => k.username.toLowerCase() === username);
  const verTarjeta = mostrarTarjeta(esDirecta, esContacto, leEscribi);

  // Del servidor: cómo llegó (si él abrió el chat) y la antigüedad (solo de
  // quien ya te escribió). Se vuelve a pedir cuando llega su primer mensaje.
  useEffect(() => {
    if (!verTarjeta) return;
    let vivo = true;
    contextoDelServidor(c.id).then((s) => { if (vivo) { setAntiguedad(s.antiguedad); setOrigen(s.origen); } }).catch(() => undefined);
    return () => { vivo = false; };
  }, [c.id, verTarjeta, meEscribio]);

  const grupos = useMemo(
    () => gruposEnComun(username, todas.filter((g) => g.tipo === 'grupo' && !g.esSolicitud)
      .map((g) => ({ nombre: g.nombre, participantes: g.participantes.map((p) => p.username) }))),
    [username, todas],
  );
  const nombreMostrado = c.participantes.find((p) => p.username.toLowerCase() === username)?.nombreMostrado ?? '';
  const pareceA = useMemo(
    () => (contactos ? contactoParecido(username, nombreMostrado, contactos.map((k) => ({ ...k, alias: k.alias ?? undefined }))) : null),
    [username, nombreMostrado, contactos],
  );
  // La alerta sigue aunque ya le hayas contestado: quien te estafa suele
  // esperar a que respondas para pedir el código.
  const motivos = useMemo(
    () => (esDirecta && !esContacto && !confiado && alertaEstafasActiva() ? revisarEstafa(suyos.map((m) => m.texto ?? '')) : []),
    [esDirecta, esContacto, confiado, suyos],
  );

  if (!esDirecta || esContacto) return null;
  return {
    username,
    tarjeta: verTarjeta ? { grupos, pareceA, antiguedad, origen } : null,
    motivos,
    agregar: async () => { await agregarContacto(username); setVuelta((v) => v + 1); },
    deConfianza: () => { marcarDeConfianza(c.id); setConfiado(true); },
  };
}

function Escudo() {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" aria-hidden="true">
      <path d="M12 3l7 3v6c0 4.5-3 7.7-7 9-4-1.3-7-4.5-7-9V6z" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinejoin="round" />
    </svg>
  );
}

/** La tarjeta, arriba de todo en el chat. Se va sola al contestar o agendar. */
export function TarjetaContexto({ d, onBloquear, onDenunciar, onError }: {
  d: Desconocido; onBloquear: () => void; onDenunciar: (motivo: string) => void; onError: (e: string) => void;
}) {
  const [agregando, setAgregando] = useState(false);
  if (!d.tarjeta) return null;
  const { grupos, pareceA, antiguedad, origen } = d.tarjeta;
  const edad = textoAntiguedad(antiguedad);
  const llego = textoOrigen(origen);
  return (
    <section className="tarjeta-contexto" aria-label="Sobre esta persona">
      <h3><Escudo /> @{d.username} no está en tus contactos</h3>
      <p className={grupos.length ? '' : 'tenue'}>{textoGrupos(grupos)}</p>
      {llego && <p className="tenue">{llego}</p>}
      {edad && <p className={`edad ${edad.nivel}`}>{edad.texto}</p>}
      {pareceA && (
        <p className="parecido" role="alert">
          Su nombre se parece al de tu contacto <b>{pareceA.alias || pareceA.nombreMostrado || `@${pareceA.username}`}</b> (@{pareceA.username}),
          pero no es esa persona. Si dice serlo, confírmalo por otro medio.
        </p>
      )}
      <p className="tenue">Antes de contestar: nadie legítimo te pide códigos, claves ni dinero por chat.</p>
      <div className="acciones">
        <button
          className="enlace cian" disabled={agregando}
          onClick={() => { setAgregando(true); void d.agregar().catch((x: Error) => onError(x.message)).finally(() => setAgregando(false)); }}
        >Agregar a contactos</button>
        <button className="enlace peligro" onClick={onBloquear}>Bloquear</button>
        <button className="enlace peligro" onClick={() => onDenunciar(pareceA ? 'suplantacion' : 'spam')}>Denunciar</button>
      </div>
    </section>
  );
}

/** La franja de la alerta, sobre la lista de mensajes. */
export function AvisoEstafa({ d, onBloquear, onDenunciar }: { d: Desconocido; onBloquear: () => void; onDenunciar: (motivo: string) => void }) {
  if (d.motivos.length === 0) return null;
  return (
    <div className="aviso-estafa" role="alert">
      <b><Escudo /> Cuidado: puede ser una estafa</b>
      <ul>{d.motivos.map((m) => <li key={m}>{MOTIVOS[m]}</li>)}</ul>
      <span className="acciones">
        <button className="enlace peligro" onClick={onBloquear}>Bloquear</button>
        <button className="enlace peligro" onClick={() => onDenunciar('estafa')}>Denunciar</button>
        <button className="enlace" onClick={d.deConfianza}>Es de confianza</button>
      </span>
    </div>
  );
}

export function ConfirmarBloqueo({ username, onCerrar, onHecho }: { username: string; onCerrar: () => void; onHecho: () => void }) {
  const [error, setError] = useState<string | null>(null);
  const [enviando, setEnviando] = useState(false);
  return (
    <div className="velo" role="dialog" aria-modal="true" aria-label={`Bloquear a @${username}`} onClick={onCerrar}>
      <div className="panel opinion" onClick={(ev) => ev.stopPropagation()}>
        <h2>¿Bloquear a @{username}?</h2>
        <p>No podrá escribirte ni llamarte. No se le avisa. Lo puedes desbloquear desde la app.</p>
        {error && <p className="opinion-pie"><span className="error">{error}</span></p>}
        <div className="botones-dialogo">
          <button className="secundario" onClick={onCerrar}>Cancelar</button>
          <button
            className="primario peligro" disabled={enviando}
            onClick={() => { setEnviando(true); void bloquear(username).then(onHecho).catch((x: Error) => { setError(x.message); setEnviando(false); }); }}
          >Bloquear</button>
        </div>
      </div>
    </div>
  );
}

export function DenunciarPersona({ username, motivoInicial, onCerrar }: { username: string; motivoInicial: string; onCerrar: () => void }) {
  const [motivo, setMotivo] = useState(motivoInicial);
  const [detalle, setDetalle] = useState('');
  const [estado, setEstado] = useState<'editando' | 'enviando' | 'listo'>('editando');
  const [error, setError] = useState<string | null>(null);
  return (
    <div className="velo" role="dialog" aria-modal="true" aria-label={`Denunciar a @${username}`} onClick={onCerrar}>
      <div className="panel opinion" onClick={(ev) => ev.stopPropagation()}>
        <h2>Denunciar a @{username}</h2>
        {estado === 'listo' ? (
          <>
            <p>Gracias. El equipo de moderación la revisa. Si además quieres dejar de recibir sus mensajes, bloquéalo.</p>
            <button onClick={onCerrar}>Cerrar</button>
          </>
        ) : (
          <>
            <div className="tipos-opinion" role="radiogroup" aria-label="Motivo">
              {MOTIVOS_DENUNCIA.map(([v, t]) => (
                <button key={v} role="radio" aria-checked={motivo === v} className={motivo === v ? 'on' : ''} onClick={() => setMotivo(v)}>{t}</button>
              ))}
            </div>
            <textarea
              value={detalle} maxLength={1000} onChange={(ev) => setDetalle(ev.target.value)}
              placeholder="Cuéntanos qué pasó (opcional)"
            />
            <p className="aviso-claro">La denuncia no incluye tus mensajes: el servidor no puede leerlos. Si hace falta, cuéntalo arriba.</p>
            {error && <p className="opinion-pie"><span className="error">{error}</span></p>}
            <div className="botones-dialogo">
              <button className="secundario" onClick={onCerrar}>Cancelar</button>
              <button
                className="primario" disabled={estado === 'enviando'}
                onClick={() => {
                  setEstado('enviando');
                  void denunciarPersona(username, motivo, detalle.trim())
                    .then(() => setEstado('listo'))
                    .catch((x: Error) => { setError(x.message); setEstado('editando'); });
                }}
              >Enviar denuncia</button>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
