// Los mismos casos que app/src/test/.../HilosTest.kt.
import { describe, expect, test } from 'vitest';
import { Hilos, type MensajeDeHilo } from './hilos';

const m = (id: string, creadoEn: number, x: Partial<MensajeDeHilo> = {}): MensajeDeHilo => ({ id, creadoEn, ...x });
const ids = (l: MensajeDeHilo[]) => l.map((x) => x.id);

describe('Hilos, igual que la app', () => {
  test('sin respuestas no hay hilo', () => {
    const h = Hilos.de([m('a', 1), m('b', 2)]);
    expect(h.cuantas('a')).toBe(0);
    expect(h.de('a')).toEqual([]);
  });

  test('cuenta las respuestas a respuestas, en orden cronológico', () => {
    const h = Hilos.de([
      m('raiz', 1), m('r2', 5, { respondeA: 'raiz' }), m('r1', 3, { respondeA: 'raiz' }),
      m('r1a', 4, { respondeA: 'r1' }), m('otro', 6),
    ]);
    expect(h.cuantas('raiz')).toBe(3);
    expect(ids(h.de('raiz'))).toEqual(['r1', 'r1a', 'r2']);
    expect(ids(h.de('r1'))).toEqual(['r1a']);
  });

  test('no cuentan los retirados ni los de sistema', () => {
    const h = Hilos.de([
      m('raiz', 1), m('ok', 2, { respondeA: 'raiz' }), m('borrado', 3, { respondeA: 'raiz', retirado: true }),
      m('sis', 4, { respondeA: 'raiz', sistema: true }),
    ]);
    expect(ids(h.de('raiz'))).toEqual(['ok']);
  });

  test('respuestas en círculo no cuelgan y no se repiten', () => {
    const h = Hilos.de([m('a', 1, { respondeA: 'b' }), m('b', 2, { respondeA: 'a' }), m('yo', 3, { respondeA: 'yo' })]);
    expect(ids(h.de('a'))).toEqual(['b']);
    expect(h.cuantas('a')).toBe(1);
    expect(ids(h.de('b'))).toEqual(['a']);
    expect(h.cuantas('yo')).toBe(0);
  });
});
