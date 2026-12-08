// Los mismos casos que `ClaveUsuarioTest` de la app (Kotlin): si uno cambia,
// el otro también.
import { expect, test } from 'vitest';
import { ErrorApi } from './api';
import { ALFABETO, ERROR_INCORRECTA, ERROR_REQUERIDA, falloAlAbrir, paraComparar } from './claveUsuario';

test('el alfabeto no tiene I, O ni U y tiene 33 símbolos', () => {
  expect(ALFABETO.length).toBe(33);
  expect(/[IOU]/.test(ALFABETO)).toBe(false);
  expect(new Set(ALFABETO).size).toBe(33);
});

test('para comparar se corrigen O por 0 e I por 1, y la U no', () => {
  expect(paraComparar('hola')).toBe('H0LA');
  expect(paraComparar('pi12')).toBe('P112');
  expect(paraComparar('UVA1')).toBeNull();
  expect(paraComparar('A1')).toBeNull();
  expect(paraComparar('ABCDEFG')).toBeNull();
});

test('se reconoce escrita como sea', () => {
  for (const x of ['K7P0', 'k7p0', 'k7po', ' K7-P0 ', 'K7PO']) expect(paraComparar(x)).toBe('K7P0');
});

test('cada rechazo lleva a lo suyo', () => {
  expect(falloAlAbrir(new ErrorApi(403, 'x', ERROR_REQUERIDA))).toBe('pedir');
  expect(falloAlAbrir(new ErrorApi(403, 'x', ERROR_INCORRECTA))).toBe('incorrecta');
  // El 403 de privacidad no abre el diálogo.
  expect(falloAlAbrir(new ErrorApi(403, 'no acepta mensajes de desconocidos'))).toBe('otro');
  expect(falloAlAbrir(new ErrorApi(429, 'Demasiados intentos'))).toBe('otro');
  expect(falloAlAbrir(new Error('x'))).toBe('otro');
});
