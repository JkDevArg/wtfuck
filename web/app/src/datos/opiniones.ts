// Opiniones: el buzón de sugerencias. Va EN CLARO a propósito: su destinatario
// es el equipo, que la lee en la consola. La pantalla lo avisa antes de enviar.
// Ver protocol/Opiniones.kt (el contrato) y server/Opiniones.kt.
import { pedir } from './api';

export type TipoOpinion = 'sugerencia' | 'error' | 'otro';
export type EstadoOpinion = 'nueva' | 'leida' | 'planificada' | 'hecha' | 'descartada';

export interface MiOpinion {
  id: string;
  tipo: TipoOpinion;
  texto: string;
  estado: EstadoOpinion;
  respuesta?: string | null;
  creadoEn: number;
  actualizadoEn?: number | null;
}

export const MIN_TEXTO = 10;
export const MAX_TEXTO = 2000;

export function enviarOpinion(tipo: TipoOpinion, texto: string): Promise<MiOpinion> {
  return pedir<MiOpinion>('POST', '/v1/opiniones', { tipo, texto, plataforma: 'web', version: '' });
}

export async function misOpiniones(): Promise<MiOpinion[]> {
  const r = await pedir<{ opiniones?: MiOpinion[] }>('GET', '/v1/opiniones/mias');
  return r.opiniones ?? [];
}
