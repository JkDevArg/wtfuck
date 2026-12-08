// Hilos de respuestas: todas las respuestas a un mensaje, juntas.
//
// Espejo de `app/.../datos/Hilos.kt`. No hay nada nuevo en el sobre: cada
// respuesta ya trae el id del mensaje que cita, y con eso se arma el árbol aquí.
// Cuentan las respuestas y las respuestas a respuestas; no cuentan los mensajes
// de sistema, los ocultos ni los retirados. Se recorre con un conjunto de
// vistos: un cliente modificado puede mandar respuestas en círculo, y sin él
// abrir el chat colgaría la pestaña.

export interface MensajeDeHilo {
  id: string;
  creadoEn: number;
  /** El id del mensaje que responde, o nada. */
  respondeA?: string;
  retirado?: boolean;
  sistema?: boolean;
}

export class Hilos<M extends MensajeDeHilo> {
  private readonly cuentas = new Map<string, number>();

  private constructor(private readonly hijos: Map<string, M[]>) {}

  static de<M extends MensajeDeHilo>(mensajes: M[]): Hilos<M> {
    const hijos = new Map<string, M[]>();
    for (const m of mensajes) {
      if (m.sistema || m.retirado || !m.respondeA) continue;
      const l = hijos.get(m.respondeA);
      if (l) l.push(m);
      else hijos.set(m.respondeA, [m]);
    }
    return new Hilos(hijos);
  }

  /** Cuántas respuestas cuelgan de `id`, contando las respuestas a respuestas. */
  cuantas(id: string): number {
    let n = this.cuentas.get(id);
    if (n === undefined) {
      n = this.de(id).length;
      this.cuentas.set(id, n);
    }
    return n;
  }

  /** Las respuestas a `id` y a sus respuestas, en orden cronológico. Sin `id`. */
  de(id: string): M[] {
    if (!this.hijos.get(id)?.length) return [];
    const vistos = new Set([id]);
    const salida: M[] = [];
    const pendientes = [id];
    while (pendientes.length) {
      for (const h of this.hijos.get(pendientes.shift()!) ?? []) {
        if (vistos.has(h.id)) continue;
        vistos.add(h.id);
        salida.push(h);
        pendientes.push(h.id);
      }
    }
    return salida.sort((a, b) => a.creadoEn - b.creadoEn || (a.id < b.id ? -1 : a.id > b.id ? 1 : 0));
  }
}
