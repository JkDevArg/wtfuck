// Clave de usuario: el filtro opcional para el PRIMER contacto. La misma regla
// que `protocol/ClaveUsuario.kt`; si se cambia allá, se cambia aquí, y
// `claveUsuario.test.ts` repite los casos de la prueba de Kotlin.
//
// Quien la activa sigue siendo encontrable por su @usuario, pero quien todavía
// no tiene un chat directo con esa persona necesita la clave para abrirlo. El
// servidor guarda solo un hash.

import { ErrorApi } from './api';

export const MIN = 4;
export const MAX = 6;

/** Letras y números sin I, O ni U: se confunden con 1, 0 y V al dictarlos. */
export const ALFABETO = '0123456789ABCDEFGHJKLMNPQRSTVWXYZ';

export const ERROR_REQUERIDA = 'clave_requerida';
export const ERROR_INCORRECTA = 'clave_incorrecta';

/** Sin espacios ni guiones (así se dicta, "AB-12") y en mayúsculas. */
const limpiar = (s: string) => s.replace(/[\s-]/g, '').toUpperCase();

const esValida = (c: string) => c.length >= MIN && c.length <= MAX && [...c].every((x) => ALFABETO.includes(x));

/**
 * La forma de COMPARAR lo que escribe quien intenta: como una clave nunca
 * lleva O ni I, quien las teclea quiso decir 0 y 1. null si ni así vale.
 */
export function paraComparar(cruda: string): string | null {
  const c = limpiar(cruda).replace(/O/g, '0').replace(/I/g, '1');
  return esValida(c) ? c : null;
}

/** Qué hacer con un rechazo al abrir un chat directo. */
export function falloAlAbrir(e: unknown): 'pedir' | 'incorrecta' | 'otro' {
  if (!(e instanceof ErrorApi)) return 'otro';
  if (e.codigo === ERROR_REQUERIDA) return 'pedir';
  if (e.codigo === ERROR_INCORRECTA) return 'incorrecta';
  return 'otro';
}
