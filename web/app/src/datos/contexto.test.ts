// Los mismos casos que app/src/test/.../TarjetaContextoTest.kt y AlertaEstafaTest.kt.
import { describe, expect, test } from 'vitest';
import {
  contactoParecido, gruposEnComun, mostrarTarjeta, revisarEstafa, textoAntiguedad, textoGrupos, textoOrigen, type ContactoBasico,
} from './contexto';

const contactos: ContactoBasico[] = [
  { username: 'joaquin', alias: 'Joaquín Centurión' },
  { username: 'mama', alias: 'Mamá' },
  { username: 'ana' },
];
const parecido = (u: string, n = '') => contactoParecido(u, n, contactos)?.username ?? null;

describe('Tarjeta de contexto, igual que la app', () => {
  test('solo con desconocidos en chats directos', () => {
    expect(mostrarTarjeta(true, false, false)).toBe(true);
    expect(mostrarTarjeta(true, true, false)).toBe(false);
    expect(mostrarTarjeta(true, false, true)).toBe(false);
    expect(mostrarTarjeta(false, false, false)).toBe(false);
  });

  test('grupos en común, ordenados', () => {
    const grupos = [
      { nombre: 'Trabajo', participantes: ['pepe', 'Extrano'] },
      { nombre: 'asado', participantes: ['extrano'] },
      { nombre: 'Otro', participantes: ['pepe'] },
    ];
    expect(gruposEnComun('Extrano', grupos)).toEqual(['asado', 'Trabajo']);
  });

  test('números que imitan letras, alias copiado y una letra de diferencia', () => {
    expect(parecido('j0aqu1n')).toBe('joaquin');
    expect(parecido('soporte_x', 'Joaquin Centurion.')).toBe('joaquin');
    expect(parecido('joaquim')).toBe('joaquin');
    expect(parecido('joaquinn')).toBe('joaquin');
    expect(parecido('rnama')).toBe('mama');
  });

  test('nombres cortos distintos y el propio contacto no se confunden', () => {
    expect(parecido('ama')).toBeNull();
    expect(parecido('lucia', 'Lucía')).toBeNull();
    expect(parecido('joaquin', 'Joaquín Centurión')).toBeNull();
  });

  test('el nombre público del contacto también cuenta', () => {
    expect(contactoParecido('x_pedro', 'Pedr0 Ruiz', [{ username: 'pruiz', nombreMostrado: 'Pedro Ruiz' }])?.username).toBe('pruiz');
  });

  test('textos de grupos y antigüedad', () => {
    expect(textoGrupos([])).toBe('No tienen grupos en común.');
    expect(textoGrupos(['Trabajo'])).toBe('Grupo en común: Trabajo.');
    expect(textoGrupos(['A', 'B', 'C'])).toBe('Grupos en común: A, B y C.');
    expect(textoGrupos(['A', 'B', 'C', 'D', 'E'])).toBe('Grupos en común: A, B, C y 2 más.');
    expect(textoAntiguedad('dias')).toEqual({ texto: 'Su cuenta se creó esta semana.', nivel: 'alerta' });
    expect(textoAntiguedad('semanas')?.nivel).toBe('cuidado');
    expect(textoAntiguedad('anios')?.nivel).toBe('normal');
    expect(textoAntiguedad(null)).toBeNull();
    expect(textoAntiguedad('algo-nuevo')).toBeNull();
    expect(textoOrigen('enlace')).toBe('Te escribió con tu enlace o tu QR de contacto.');
    expect(textoOrigen('clave')).toBe('Conocía tu clave de usuario.');
    expect(textoOrigen('grupo')).toBe('Te encontró por un grupo que comparten.');
    expect(textoOrigen('usuario')).toBe('Llegó con tu @usuario: lo buscó o alguien se lo pasó.');
    expect(textoOrigen(null)).toBeNull();
  });
});

describe('Alerta de estafas, igual que la app', () => {
  const m = (...t: string[]) => revisarEstafa(t);

  test('el clásico de pedir el código', () => {
    expect(m('Hola, soy yo, cambié de cuenta. ¿Me pasas el código de 6 dígitos que te acaba de llegar?')).toEqual(['CODIGO', 'CAMBIO_CUENTA']);
    expect(m('mándame el PIN que te llegó por SMS')).toContain('CODIGO');
    expect(m('Dime el código de verificación porfa')).toContain('CODIGO');
    expect(m('Genera el código de vinculación en Dispositivos')).toEqual(['CODIGO']);
    expect(m('mándame una captura del QR que te sale')).toEqual(['CODIGO']);
    expect(m('tómale foto al QR y envíamela')).toEqual(['CODIGO']);
  });

  test('dinero, inversión, soporte y remoto', () => {
    expect(m('yapeame 200 y mañana te devuelvo')).toEqual(['DINERO']);
    expect(m('Invierte 100 en cripto y duplica tu dinero')).toEqual(['INVERSION']);
    expect(m('Te escribe el equipo de soporte de wtfuck')).toEqual(['SOPORTE']);
    expect(m('instala AnyDesk para ayudarte')).toEqual(['REMOTO']);
    expect(m('descarga esta app: premio.apk')).toContain('REMOTO');
  });

  test('enlace solo no, enlace con prisa sí', () => {
    expect(m('mira este video https://ejemplo.com/v')).toEqual([]);
    expect(m('Tu cuenta será bloqueada, verifica tu cuenta aquí: http://wtf-soporte.xyz')).toEqual(['ENLACE_URGENTE']);
    expect(m('es urgente', 'https://ejemplo.com')).toEqual([]);
  });

  test('conversación normal no salta', () => {
    for (const t of [
      'hola! te vi en el grupo de la facu, ¿tienes los apuntes de ayer?',
      'presta atención a la clase de mañana',
      'el código del ejercicio 3 no me compila',
      'te paso la dirección del local',
      '¿a qué hora es la reunión?',
      'ganamos el partido 3-1',
    ]) expect(m(t), t).toEqual([]);
  });

  test('sin repetir y en orden de gravedad', () => {
    expect(m('yapeame', 'pasame el codigo', 'yape otra vez', 'cambie de numero')).toEqual(['CODIGO', 'CAMBIO_CUENTA', 'DINERO']);
  });
});
