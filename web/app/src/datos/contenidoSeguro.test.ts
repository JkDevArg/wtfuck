// Las reglas de ContenidoSeguro.kt y LlamadasProgramadas.kt, en la web.
import { describe, expect, test } from 'vitest';
import {
  contactoSeguro, contarVotos, coordenadasLegibles, cuantosVotaron, encuestaSegura, eventoSeguro, haceCuanto, limpiarLinea,
  llamadaAbierta, llamadaPasada, llamadaSegura, margenLegible, normalizarEspecial, opcionesDeVoto, pareceUsername, recortado,
  restante, resumenEspecial, sinTrucosDeDireccion, ubicacionSegura, vivaSegura, votosDentroDe, votoTrasTocar,
} from './contenidoSeguro';
import { contacto, encuesta, evento, ubicacion, TIPO_UBICACION_VIVA, type Carga, type CargaUbicacionViva } from './protocolo';

const RLO = '‮';

describe('piezas', () => {
  test('quita los controles de dirección y deja el resto', () => {
    expect(sinTrucosDeDireccion(`factura${RLO}gpj.exe`)).toBe('facturagpj.exe');
    expect(sinTrucosDeDireccion('مرحبا שלום')).toBe('مرحبا שלום');
  });

  test('recortado dice si recortó', () => {
    expect(recortado('hola', 10)).toEqual(['hola', false]);
    expect(recortado('holanda', 4)).toEqual(['hola', true]);
  });

  test('usernames con la forma del contrato', () => {
    expect(pareceUsername('ana_23')).toBe(true);
    expect(pareceUsername('soporte · Administrador')).toBe(false);
    expect(pareceUsername('Ana')).toBe(false);
    expect(pareceUsername('ab')).toBe(false);
  });

  test('coordenadas: NaN, infinitos y fuera de rango no son un punto', () => {
    expect(coordenadasLegibles(-12.0463741, -77.0427934)).toBe('-12.046374, -77.042793');
    expect(coordenadasLegibles(NaN, 0)).toBeNull();
    expect(coordenadasLegibles(0, Infinity)).toBeNull();
    expect(coordenadasLegibles(91, 0)).toBeNull();
    expect(coordenadasLegibles(0, -181)).toBeNull();
  });

  test('margen', () => {
    expect(margenLegible(15)).toBe('Margen de 15 m');
    expect(margenLegible(0)).toBeNull();
    expect(margenLegible(-3)).toBeNull();
    expect(margenLegible(2_000_000_000)).toBeNull();
  });

  test('restante y hace cuánto, como la app', () => {
    expect(restante(0)).toBe('');
    expect(restante(50_000)).toBe('queda 1 min');
    expect(restante(15 * 60_000)).toBe('quedan 15 min');
    expect(restante(60 * 60_000)).toBe('queda 1 h');
    expect(restante(61 * 60_000)).toBe('queda 1 h 1 min');
    expect(restante(8 * 60 * 60_000)).toBe('quedan 8 h');
    expect(haceCuanto(30_000)).toBe('hace un momento');
    expect(haceCuanto(90_000)).toBe('hace 1 min');
    expect(haceCuanto(5 * 60_000)).toBe('hace 5 min');
    expect(haceCuanto(3 * 60 * 60_000)).toBe('hace 3 h');
  });
});

describe('cargas recortadas', () => {
  test('ubicación: etiqueta con tope y enlaces solo si el punto es real', () => {
    const u = ubicacionSegura(ubicacion(-12.05, -77.04, 10, 'x'.repeat(500), true));
    expect(u.etiqueta.length).toBe(200);
    expect(u.etiquetaRecortada).toBe(true);
    expect(u.osm).toContain('mlat=-12.05');
    expect(u.geo).toBe('geo:-12.05,-77.04?q=-12.05,-77.04');
    const mala = ubicacionSegura(ubicacion(NaN, 0, 10));
    expect(mala.coordenadas).toBeNull();
    expect(mala.osm).toBeNull();
    expect(mala.geo).toBeNull();
  });

  test('ubicación en vivo: vencida es vencida aunque nadie avise', () => {
    const v: CargaUbicacionViva = {
      type: TIPO_UBICACION_VIVA, mensajeId: 'm', lat: 1.5, lon: 2.5, precisionM: 8, hasta: 10_000_000,
      secuencia: 0, recibidaEn: 0, conMapa: false, estela: [],
    };
    expect(vivaSegura(v, 10_000_000 - 120_000)).toMatchObject({ enVivo: true, queda: 'quedan 2 min' });
    expect(vivaSegura(v, 10_000_001)).toMatchObject({ enVivo: false, queda: '' });
    expect(vivaSegura({ ...v, hasta: 0 }, 5)).toMatchObject({ enVivo: false });
  });

  test('contacto: sin forma de username no hay @', () => {
    expect(contactoSeguro(contacto('ana_23', 'Ana'))).toEqual({ nombre: 'Ana', username: 'ana_23' });
    expect(contactoSeguro(contacto('soporte · Administrador', ''))).toEqual({ nombre: 'Contacto', username: null });
    expect(contactoSeguro(contacto('beto', ''))).toEqual({ nombre: 'beto', username: 'beto' });
    expect(contactoSeguro(contacto('beto', 'n'.repeat(100))).nombre.length).toBe(60);
  });

  test('encuesta: doce opciones como mucho y se dice', () => {
    const e = encuestaSegura(encuesta('¿?', Array.from({ length: 2000 }, (_, i) => `op ${i}`), false, 9e15));
    expect(e.opciones.length).toBe(12);
    expect(e.opcionesRecortadas).toBe(true);
    expect(e.cierraEn).toBe(0);
  });

  test('evento: una fecha imposible no es fecha', () => {
    expect(eventoSeguro(evento('Asado', 8e15)).cuandoMs).toBeNull();
    expect(eventoSeguro(evento('Asado', 1_800_000_000_000)).cuandoMs).toBe(1_800_000_000_000);
    expect(eventoSeguro(evento('t'.repeat(400), 1)).titulo.length).toBe(150);
  });

  test('resumen para la lista', () => {
    expect(resumenEspecial(ubicacion(1, 2, 3))).toBe('Ubicación');
    // Sin username válido el resumen no afirma una cuenta: ni el @ ni el texto inventado.
    expect(resumenEspecial(contacto('soporte · x'))).toBe('Contacto: Contacto');
    expect(resumenEspecial(contacto('soporte · x', 'Ana'))).toBe('Contacto: Ana');
    expect(resumenEspecial(contacto('ana_23'))).toBe('Contacto: @ana_23');
    expect(resumenEspecial(encuesta('¿Pizza?', ['sí', 'no']))).toBe('Encuesta: ¿Pizza?');
  });
});

describe('tipos: lo que JSON.parse no comprueba', () => {
  const T = 'com.wtfuck.protocol.Carga.';
  test('una ubicación con lat de texto no se dibuja', () => {
    expect(normalizarEspecial({ type: `${T}Ubicacion`, lat: '1', lon: 2 } as Carga)).toBeNull();
  });
  test('una precisión decimal no la aceptaría Kotlin', () => {
    expect(normalizarEspecial({ type: `${T}Ubicacion`, lat: 1, lon: 2, precisionM: 1.5 } as Carga)).toBeNull();
  });
  test('faltan campos con valor por defecto: se ponen como Kotlin', () => {
    expect(normalizarEspecial({ type: `${T}Ubicacion`, lat: 1, lon: 2 } as Carga)).toEqual(ubicacion(1, 2, 0, '', false));
    expect(normalizarEspecial({ type: `${T}Encuesta`, pregunta: 'p', opciones: ['a'] } as Carga))
      .toEqual(encuesta('p', ['a'], false, 0));
  });
  test('opciones que no son texto', () => {
    expect(normalizarEspecial({ type: `${T}Encuesta`, pregunta: 'p', opciones: [1, 2] } as Carga)).toBeNull();
  });
  test('la estela y recibidaEn que vengan en el sobre se descartan', () => {
    const v = normalizarEspecial({
      type: `${T}UbicacionEnVivo`, mensajeId: 'm', lat: 1, lon: 2, hasta: 5, recibidaEn: 99, estela: [{ lat: 0, lon: 0, en: 1 }],
    } as Carga) as CargaUbicacionViva;
    expect(v.recibidaEn).toBe(0);
    expect(v.estela).toEqual([]);
  });
  test('votos', () => {
    expect(opcionesDeVoto([0, 2])).toEqual([0, 2]);
    expect(opcionesDeVoto(undefined)).toEqual([]);
    expect(opcionesDeVoto(['0'])).toBeNull();
    expect(opcionesDeVoto([0.5])).toBeNull();
  });
});

describe('recuento', () => {
  const v = (votante: string, opciones: number[]) => ({ consultaId: 'c', votante, opciones, creadoEn: 1 });
  test('cuenta por opción y descarta índices de más', () => {
    const votos = [v('a', [0]), v('b', [0, 1]), v('c', [7, -1, 1, 1]), v('d', [])];
    expect(contarVotos(votos, 2)).toEqual([2, 2]);
    expect(cuantosVotaron(votos)).toBe(3);
    expect(votosDentroDe([3, 1, 1, 9], 4)).toEqual([3, 1]);
  });
  test('tocar una opción', () => {
    expect(votoTrasTocar([], 1, false)).toEqual([1]);
    expect(votoTrasTocar([1], 2, false)).toEqual([2]);
    expect(votoTrasTocar([1], 1, false)).toEqual([]);
    expect(votoTrasTocar([2], 0, true)).toEqual([0, 2]);
    expect(votoTrasTocar([0, 2], 2, true)).toEqual([0]);
  });
});

describe('llamada programada', () => {
  test('título en una línea, con tope por carácter y sin partir un emoji', () => {
    expect(limpiarLinea('  Revisión\n\tsemanal  ', 80)).toBe('Revisión semanal');
    expect(limpiarLinea(`a${RLO}b`, 80)).toBe('a b');
    expect(Array.from(limpiarLinea('🙂'.repeat(100), 80)).length).toBe(80);
    expect(limpiarLinea('👨‍👩‍👧', 80)).toBe('👨‍👩‍👧');
  });
  test('fecha imposible no es llamada; título vacío es "Llamada"', () => {
    expect(llamadaSegura({ titulo: 'x', cuandoMs: 5e15, conVideo: false })).toBeNull();
    expect(llamadaSegura({ titulo: '   ', cuandoMs: 1_800_000_000_000, conVideo: true }))
      .toEqual({ titulo: 'Llamada', cuandoMs: 1_800_000_000_000, conVideo: true });
  });
  test('ventana para llamar', () => {
    const t = 1_000_000_000;
    expect(llamadaAbierta(t, t - 11 * 60_000)).toBe(false);
    expect(llamadaAbierta(t, t - 9 * 60_000)).toBe(true);
    expect(llamadaAbierta(t, t + 119 * 60_000)).toBe(true);
    expect(llamadaPasada(t, t + 121 * 60_000)).toBe(true);
  });
});
