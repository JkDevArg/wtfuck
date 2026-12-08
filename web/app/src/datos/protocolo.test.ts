// Pruebas de oro: TypeScript tiene que producir y leer EXACTAMENTE lo que
// produce Kotlin. Los archivos de oro/ los escribe web/interop-jvm (OroTest).
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, test } from 'vitest';
import {
  aBytes, adjunto, b64, ClaseContenido, claseDe, contacto, deBytes, edicion, encuesta, esAdjunto, esConClave, esContacto,
  esEncuesta, esEvento, esHistorial, esTexto, esUbicacion, esUbicacionViva, esUbicacionVivaFin, esVoto, evento, mencionesEn,
  pedidoUbicacion, quitarRelleno, rellenar, respuesta, texto, TEXTO_PEDIDO_UBICACION, TIPO_CON_CLAVE, ubicacion, voto,
} from './protocolo';
import { llamadaSegura, normalizarEspecial, opcionesDeVoto } from './contenidoSeguro';

const oro = (n: string) => readFileSync(join(__dirname, 'oro', n), 'utf8').trim();

describe('Carga en JSON, igual que Kotlin', () => {
  const casos = ['hola', 'con ñ, tildes y 🙂', '', 'comillas " y \\ barra\nsalto'];
  const deKotlin: string[] = JSON.parse(oro('textos.json'));

  test.each(casos.map((c, i) => [c, i]))('texto %j sale byte a byte igual', (c, i) => {
    expect(JSON.stringify(texto(c as string))).toBe(deKotlin[i as number]);
  });

  test('ConClaveGrupo con su interior', () => {
    const c = { type: TIPO_CON_CLAVE, distribucion: 'U0tETQ==', interior: texto('a todos') };
    expect(JSON.stringify(c)).toBe(oro('con-clave.json'));
  });

  test('se leen las tres que manda la app', () => {
    const k = JSON.parse(oro('con-clave.json'));
    expect(esConClave(k)).toBe(true);
    expect(esTexto(k.interior)).toBe(true);
    const h = JSON.parse(oro('historial.json'));
    expect(esHistorial(h)).toBe(true);
    expect(h.mensajes.map((m: { id: string }) => m.id)).toEqual(['m1', 'm2']);
  });
});

describe('W3: adjunto, edición y respuesta, igual que Kotlin', () => {
  test('adjunto con su @SerialName y todos los campos', () => {
    const a = adjunto({
      adjuntoId: '0199aaaa-bbbb-7ccc-8ddd-eeeeffff0000', clase: 'imagen',
      clave: 'q3VhbGNsYXZlZGUzMmJ5dGVzcGFyYWxhcHJ1ZWJhIQ==', nonce: 'AbCdEfGhIjKlMnOp',
      mime: 'image/jpeg', nombre: 'foto.jpg', bytes: 245760, ancho: 1600, alto: 1200, pie: 'Mira esto', miniatura: '/9j/4AAQ',
    });
    expect(JSON.stringify(a)).toBe(oro('adjunto.json'));
    expect(esAdjunto(JSON.parse(oro('adjunto.json')))).toBe(true);
  });

  test('edición', () => {
    expect(JSON.stringify(edicion('m1', 'texto corregido'))).toBe(oro('edicion.json'));
  });

  test('respuesta: la cita viaja escrita', () => {
    expect(JSON.stringify(respuesta('Sí', { id: 'm1', texto: '¿Vienes?', autor: 'tatiana' }))).toBe(oro('respuesta.json'));
  });
});

describe('Relleno, igual que Relleno.kt', () => {
  const pares: [number, number][] = JSON.parse(oro('relleno.json'));
  test.each(pares)('%i bytes quedan en %i', (entra, sale) => {
    expect(rellenar(new Uint8Array(entra).fill(1)).length).toBe(sale);
  });

  test('un texto rellenado es lo mismo que en Kotlin, y se lee', () => {
    const deKotlin = oro('texto-rellenado.b64');
    expect(b64.a(aBytes(texto('hola')))).toBe(deKotlin);
    const leida = deBytes(b64.de(deKotlin));
    expect(esTexto(leida) && leida.cuerpo).toBe('hola');
  });

  test('quitar el relleno deja el JSON', () => {
    const b = new TextEncoder().encode('{"a":1}');
    expect(quitarRelleno(rellenar(b))).toEqual(b);
  });
});

test('menciones, igual que mencionesEn de Kotlin', () => {
  const t = 'Hola @Ana y @beto_2, y @ana otra vez; @no y @x_muy_largo_mas_de_veinticuatro_caracteres';
  expect(mencionesEn(t)).toEqual(JSON.parse(oro('menciones.json')));
});

describe('contenido especial, igual que Kotlin', () => {
  const k: Record<string, string> = JSON.parse(oro('especiales.json'));
  const leer = (n: string) => deBytes(new TextEncoder().encode(k[n]));

  test('lo que la web manda sale byte a byte como en la app', () => {
    expect(JSON.stringify(ubicacion(-12.046374, -77.042793, 15, 'Plaza de Armas'))).toBe(k.ubicacion);
    expect(JSON.stringify(ubicacion(-12.119123, -77.034912, 8.4, '', true))).toBe(k.ubicacionConMapa);
    expect(JSON.stringify(contacto('ana_prueba', 'Ana Prueba'))).toBe(k.contacto);
    expect(JSON.stringify(encuesta('¿Dónde almorzamos?', ['Chifa', 'Pollería', 'Menú'], true, 1_790_000_000_000))).toBe(k.encuesta);
    expect(JSON.stringify(encuesta('¿Sí o no?', ['Sí', 'No']))).toBe(k.encuestaSimple);
    expect(JSON.stringify(evento('Reunión de equipo', 1_790_000_000_000, 'Sala 3', 'Traer laptop'))).toBe(k.evento);
    expect(JSON.stringify(evento('Pichanga', 1_790_000_000_000))).toBe(k.eventoSolo);
    expect(JSON.stringify(voto('0199aaaa-bbbb-7ccc-8ddd-000000000002', [0, 2]))).toBe(k.voto);
    expect(JSON.stringify(voto('0199aaaa-bbbb-7ccc-8ddd-000000000002', []))).toBe(k.votoRetirado);
    expect(JSON.stringify(pedidoUbicacion())).toBe(k.pedido);
  });

  test('lo que manda la app se lee, se valida y se declara con la clase correcta', () => {
    const casos: [string, (c: ReturnType<typeof leer>) => boolean, string][] = [
      ['ubicacion', esUbicacion, ClaseContenido.UBICACION],
      ['ubicacionConMapa', esUbicacion, ClaseContenido.UBICACION],
      ['vivo', esUbicacionViva, ClaseContenido.UBICACION_VIVA],
      ['contacto', esContacto, ClaseContenido.CONTACTO],
      ['encuesta', esEncuesta, ClaseContenido.ENCUESTA],
      ['encuestaSimple', esEncuesta, ClaseContenido.ENCUESTA],
      ['evento', esEvento, ClaseContenido.EVENTO],
      ['eventoSolo', esEvento, ClaseContenido.EVENTO],
    ];
    for (const [n, guarda, clase] of casos) {
      const c = leer(n);
      expect(guarda(c), n).toBe(true);
      expect(claseDe(c), n).toBe(clase);
      expect(normalizarEspecial(c), n).not.toBeNull();
    }
    const fin = leer('vivoFin');
    expect(esUbicacionVivaFin(fin) && fin.mensajeId).toBe('0199aaaa-bbbb-7ccc-8ddd-000000000001');
    expect(claseDe(fin)).toBe(ClaseContenido.UBICACION_VIVA_FIN);
    const v = leer('voto');
    expect(esVoto(v) && opcionesDeVoto(v.opciones)).toEqual([0, 2]);
    expect(claseDe(v)).toBe(ClaseContenido.VOTO);
    const r = leer('votoRetirado');
    expect(esVoto(r) && opcionesDeVoto(r.opciones)).toEqual([]);
  });

  test('los extras de un texto: pedido, llamada programada y privacidad avanzada', () => {
    const p = leer('pedido');
    expect(esTexto(p) && p.cuerpo).toBe(TEXTO_PEDIDO_UBICACION);
    expect(esTexto(p) && p.pedidoUbicacion).toEqual({ contestadoEn: 0 });
    expect(claseDe(p)).toBe(ClaseContenido.TEXTO);
    const l = leer('llamada');
    expect(esTexto(l) && llamadaSegura(l.llamadaProgramada)).toEqual({ titulo: 'Revisión semanal', cuandoMs: 1_790_000_000_000, conVideo: true });
    const s = leer('privacidad');
    expect(esTexto(s) && s.privacidadAvanzada).toBe(true);
  });

  test('en vivo: recibidaEn y estela no viajan, y si llegan se pisan', () => {
    const c = leer('vivo');
    expect(esUbicacionViva(c) && [c.hasta, c.secuencia, c.conMapa]).toEqual([1_790_000_000_000, 3, true]);
    const trucada = JSON.parse(k.vivo);
    trucada.recibidaEn = 99;
    trucada.estela = [{ lat: 1.5, lon: 2.5, en: 3 }];
    const n = normalizarEspecial(trucada);
    expect(n && esUbicacionViva(n) && [n.recibidaEn, n.estela.length]).toEqual([0, 0]);
  });

  test('la precisión siempre sale entera: un Int de Kotlin no lee "15.5"', () => {
    expect(ubicacion(1.5, 2.5, 15.5).precisionM).toBe(16);
    expect(ubicacion(1.5, 2.5, -3).precisionM).toBe(0);
    expect(ubicacion(1.5, 2.5, Number.NaN).precisionM).toBe(0);
  });
});
