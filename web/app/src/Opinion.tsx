import { useEffect, useState } from 'react';
import {
  enviarOpinion, misOpiniones, MAX_TEXTO, MIN_TEXTO,
  type EstadoOpinion, type MiOpinion, type TipoOpinion,
} from './datos/opiniones';

const TIPOS: { v: TipoOpinion; t: string; ph: string }[] = [
  { v: 'sugerencia', t: 'Sugerencia', ph: 'Me gustaría que la app…' },
  { v: 'error', t: 'Error', ph: 'Qué pasó, qué esperabas y en qué pantalla' },
  { v: 'otro', t: 'Otro', ph: 'Escribe tu comentario' },
];

const ESTADOS: Record<EstadoOpinion, { t: string; c: string }> = {
  nueva: { t: 'Enviada', c: '' },
  leida: { t: 'Leída', c: '' },
  planificada: { t: 'Planificada', c: 'ambar' },
  hecha: { t: 'Hecha', c: 'cian' },
  descartada: { t: 'Descartada', c: 'coral' },
};

const fecha = (ms: number) => new Date(ms).toLocaleDateString('es-PE', { day: 'numeric', month: 'short', year: 'numeric' });

/**
 * "Tu opinión": buzón de sugerencias. El aviso de que NO va cifrado va arriba
 * del campo y no al pie: la persona tiene que saberlo antes de escribir.
 * Debajo, "Mis opiniones" con el estado y la respuesta del equipo.
 */
export function Opinion({ onCerrar }: { onCerrar: () => void }) {
  const [tipo, setTipo] = useState<TipoOpinion>('sugerencia');
  const [texto, setTexto] = useState('');
  const [enviando, setEnviando] = useState(false);
  const [aviso, setAviso] = useState<string | null>(null);
  const [enviada, setEnviada] = useState(false);
  const [mias, setMias] = useState<MiOpinion[]>([]);

  useEffect(() => {
    misOpiniones().then(setMias).catch(() => undefined);
  }, []);

  const largo = texto.trim().length;
  const valido = largo >= MIN_TEXTO && largo <= MAX_TEXTO;

  async function enviar() {
    if (!valido || enviando) return;
    setEnviando(true);
    setAviso(null);
    try {
      const o = await enviarOpinion(tipo, texto.trim());
      setTexto('');
      setEnviada(true);
      setMias((l) => [o, ...l]);
    } catch (x) {
      setAviso((x as Error).message || 'No se pudo enviar.');
    } finally {
      setEnviando(false);
    }
  }

  const pista = aviso ?? (enviada ? '¡Gracias! La recibimos.' : largo > 0 && largo < MIN_TEXTO ? 'Cuéntanos un poco más' : '');

  return (
    <div className="velo" role="dialog" aria-modal="true" aria-label="Tu opinión" onClick={onCerrar}>
      <div className="panel opinion" onClick={(ev) => ev.stopPropagation()}>
        <h2>Tu opinión</h2>
        <p className="tenue">¿Qué mejorarías? ¿Algo no funciona? Escríbelo y le llega al equipo que hace la app.</p>
        <div className="aviso-claro" role="note">
          Esto no va cifrado de extremo a extremo: lo lee el equipo, junto con tu usuario y la plataforma.
          No incluyas contraseñas ni datos privados.
        </div>
        <div className="tipos-opinion" role="radiogroup" aria-label="Tipo de opinión">
          {TIPOS.map((x) => (
            <button key={x.v} role="radio" aria-checked={tipo === x.v}
              className={tipo === x.v ? 'on' : ''} onClick={() => setTipo(x.v)}>{x.t}</button>
          ))}
        </div>
        <textarea
          rows={5}
          value={texto}
          maxLength={MAX_TEXTO}
          placeholder={TIPOS.find((x) => x.v === tipo)!.ph}
          onChange={(e) => { setTexto(e.target.value); setEnviada(false); setAviso(null); }}
          onKeyDown={(e) => { if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) void enviar(); }}
        />
        <div className="opinion-pie">
          <span className={aviso ? 'error' : enviada ? 'ok' : 'tenue'}>{pista}</span>
          <span className="tenue">{largo}/{MAX_TEXTO}</span>
        </div>
        <button className="primario" disabled={!valido || enviando} onClick={() => void enviar()}>
          {enviando ? 'Enviando…' : 'Enviar'}
        </button>

        {mias.length > 0 && (
          <>
            <h3 className="seccion">Mis opiniones</h3>
            <div className="mis-opiniones">
              {mias.map((o) => {
                const e = ESTADOS[o.estado] ?? ESTADOS.nueva;
                return (
                  <div key={o.id} className="mi-opinion">
                    <div className="mi-opinion-cab">
                      <b>{TIPOS.find((x) => x.v === o.tipo)?.t ?? 'Otro'}</b>
                      <span className="tenue">· {fecha(o.creadoEn)}</span>
                      <span className={`estado-op ${e.c}`}>{e.t}</span>
                    </div>
                    <p>{o.texto}</p>
                    {o.respuesta && (
                      <div className="respuesta-op"><b>Respuesta del equipo</b><span>{o.respuesta}</span></div>
                    )}
                  </div>
                );
              })}
            </div>
          </>
        )}
        <button className="secundario" onClick={onCerrar}>Cerrar</button>
      </div>
    </div>
  );
}
