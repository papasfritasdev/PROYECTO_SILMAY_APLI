import { describe, expect, it } from "vitest";
import { Timestamp } from "firebase-admin/firestore";
import {
  DatosCierre,
  MARGEN_HORA_FUTURA_MS,
  debeProcesarse,
  extraerCierre,
  milisegundos,
  planificarProcesamiento,
  redondear1,
  toleranciaDe
} from "./procesarJornada";

const HORA = 3_600_000;
const INICIO = Date.UTC(2026, 11, 11, 12, 0, 0);

/** Cierre coherente de 8 h con 1 h de almuerzo, horómetro 1000 → 1007,5. */
function cierre(cambios: Partial<DatosCierre> = {}): DatosCierre {
  return {
    horaInicioMs: INICIO,
    horaSalidaMs: INICIO + 8 * HORA,
    horometroInicial: 1000,
    horometroFinal: 1007.5,
    deducciones: [{ id: "d1", motivo: "almuerzo", duracionHoras: 1 }],
    horasBrutas: 8,
    horasRestadas: 1,
    horasEfectivas: 7,
    deltaHorometro: 7.5,
    relojSospechoso: false,
    horometroAjustado: false,
    ...cambios
  };
}

describe("redondear1 — idéntico al móvil (kotlin.math.round, empates al par)", () => {
  it("redondea empates al par como Math.rint", () => {
    expect(redondear1(7.25)).toBe(7.2);
    expect(redondear1(7.35)).toBe(7.4);
    expect(redondear1(0.05)).toBe(0.0);
    expect(redondear1(1.26)).toBe(1.3);
    expect(redondear1(-0.04)).toBe(0);
    expect(Object.is(redondear1(-0.04), -0)).toBe(false);
  });
});

describe("planificarProcesamiento — HT-09 recálculo en servidor", () => {
  it("cierre coherente: recalcula, no marca motivos y acumula el Δ en la máquina", () => {
    const plan = planificarProcesamiento(cierre(), 1000);
    expect(plan.validacion).toEqual({
      coherente: true,
      motivos: [],
      horasBrutas: 8,
      horasRestadas: 1,
      horasEfectivas: 7,
      deltaHorometro: 7.5,
      horometroMaquinaAntes: 1000,
      horometroMaquinaDespues: 1007.5,
      deltaAcumulado: 7.5,
      deltaRetenido: 0
    });
    expect(plan.horometroMaquinaNuevo).toBe(1007.5);
  });

  it("acumula el Δ recalculado aunque el cliente envíe otro valor", () => {
    const plan = planificarProcesamiento(cierre({ deltaHorometro: 99 }), 1000);
    expect(plan.validacion.motivos).toEqual(["delta-horometro-difiere"]);
    expect(plan.validacion.coherente).toBe(false);
    expect(plan.horometroMaquinaNuevo).toBe(1007.5);
  });

  it("detecta horas efectivas infladas por el cliente", () => {
    const plan = planificarProcesamiento(cierre({ horasEfectivas: 8 }), 1000);
    expect(plan.validacion.motivos).toEqual(["horas-efectivas-difieren"]);
  });

  it("detecta deducciones inválidas y no las suma", () => {
    const plan = planificarProcesamiento(
      cierre({ deducciones: [{ duracionHoras: -2 }, { duracionHoras: "x" }, { duracionHoras: 1 }] }),
      1000
    );
    expect(plan.validacion.motivos).toEqual(["deduccion-invalida"]);
    expect(plan.validacion.horasRestadas).toBe(1);
  });

  it("detecta restadas que superan las brutas", () => {
    const plan = planificarProcesamiento(
      cierre({ deducciones: [{ duracionHoras: 9 }], horasRestadas: 9, horasEfectivas: -1 }),
      1000
    );
    expect(plan.validacion.motivos).toContain("restadas-superan-brutas");
  });

  it("Δ no positivo: no acumula y lo marca", () => {
    const plan = planificarProcesamiento(cierre({ horometroFinal: 990, deltaHorometro: -10 }), 1000);
    expect(plan.validacion.motivos).toContain("horometro-final-no-mayor");
    expect(plan.horometroMaquinaNuevo).toBeNull();
    expect(plan.validacion.horometroMaquinaDespues).toBe(1000);
  });

  it("salida no posterior al inicio queda marcada", () => {
    const plan = planificarProcesamiento(
      cierre({ horaSalidaMs: INICIO - HORA, horasBrutas: -1, horasEfectivas: -2 }),
      1000
    );
    expect(plan.validacion.motivos).toContain("salida-no-posterior");
  });

  it("horómetro inicial distinto al de la máquina se marca para revisión pero acumula", () => {
    const plan = planificarProcesamiento(cierre(), 990);
    expect(plan.validacion.motivos).toEqual(["horometro-inicial-difiere-de-maquina"]);
    expect(plan.horometroMaquinaNuevo).toBe(997.5);
  });

  it("máquina inexistente: no acumula y lo marca", () => {
    const plan = planificarProcesamiento(cierre(), null);
    expect(plan.validacion.motivos).toEqual(["maquina-inexistente"]);
    expect(plan.horometroMaquinaNuevo).toBeNull();
  });

  it("datos incompletos no acumulan", () => {
    const plan = planificarProcesamiento(cierre({ horometroFinal: null }), 1000);
    expect(plan.validacion.motivos).toEqual(["datos-incompletos"]);
    expect(plan.horometroMaquinaNuevo).toBeNull();
  });

  it("empate de redondeo (7 h 15 min) coincide con el cálculo del móvil", () => {
    const plan = planificarProcesamiento(
      cierre({ horaSalidaMs: INICIO + 7.25 * HORA, deducciones: [], horasBrutas: 7.2, horasRestadas: 0, horasEfectivas: 7.2 }),
      1000
    );
    expect(plan.validacion.horasBrutas).toBe(7.2);
    expect(plan.validacion.coherente).toBe(true);
  });

  it("tolera la diferencia de representación de 1 decimal", () => {
    const plan = planificarProcesamiento(cierre({ horasEfectivas: 7.0000001 }), 1000);
    expect(plan.validacion.coherente).toBe(true);
  });
});

describe("debeProcesarse — guardia de idempotencia", () => {
  it("solo jornadas cerradas y no procesadas", () => {
    expect(debeProcesarse({ estado: "cerrada", procesada: false })).toBe(true);
    expect(debeProcesarse({ estado: "cerrada", procesada: true })).toBe(false);
    expect(debeProcesarse({ estado: "abierta", procesada: false })).toBe(false);
    expect(debeProcesarse(undefined)).toBe(false);
  });
});

describe("milisegundos — Timestamp sin depender de admin.firestore", () => {
  it("convierte Timestamp de firebase-admin y cualquier objeto con toMillis", () => {
    expect(milisegundos(Timestamp.fromMillis(INICIO))).toBe(INICIO);
    expect(milisegundos({ toMillis: () => 42 })).toBe(42);
    expect(milisegundos(1234)).toBe(1234);
    expect(milisegundos(null)).toBeNull();
    expect(milisegundos("2026-12-11")).toBeNull();
    expect(milisegundos({ toMillis: () => "x" })).toBeNull();
  });
});

describe("HU-18 — control sistémico en el servidor", () => {
  it("Δ fuera del rango [efectivas − tol, brutas + tol] se marca", () => {
    // Brutas 8, efectivas 7, tolerancia 1: válido entre 6 y 9.
    expect(planificarProcesamiento(cierre({ horometroFinal: 1009, deltaHorometro: 9 }), 1000).validacion.coherente).toBe(true);
    expect(planificarProcesamiento(cierre({ horometroFinal: 1006, deltaHorometro: 6 }), 1000).validacion.coherente).toBe(true);
    expect(planificarProcesamiento(cierre({ horometroFinal: 1009.2, deltaHorometro: 9.2 }), 1000).validacion.motivos)
      .toEqual(["delta-supera-jornada"]);
    expect(planificarProcesamiento(cierre({ horometroFinal: 1005.8, deltaHorometro: 5.8 }), 1000).validacion.motivos)
      .toEqual(["delta-inferior-a-horas-efectivas"]);
  });

  it("DEF-02: un Δ que supera la jornada solo acumula brutas + tolerancia y retiene el exceso", () => {
    // Brutas 8 + tol 1 = 9 acumulables; Δ 100 → 91 retenidas para revisión.
    const plan = planificarProcesamiento(cierre({ horometroFinal: 1100, deltaHorometro: 100 }), 1000);
    expect(plan.validacion.motivos).toEqual(["delta-supera-jornada"]);
    expect(plan.horometroMaquinaNuevo).toBe(1009);
    expect(plan.validacion).toMatchObject({ deltaAcumulado: 9, deltaRetenido: 91, horometroMaquinaDespues: 1009 });
  });

  it("DEF-02: cinco jornadas de 7 min con Δ 100 ya no inflan el horómetro de 2 500 a 3 000", () => {
    let maquina = 2500;
    for (let i = 0; i < 5; i++) {
      const inicio = INICIO + i * HORA;
      const plan = planificarProcesamiento(
        cierre({
          horaInicioMs: inicio,
          horaSalidaMs: inicio + 7 * 60_000,
          horometroInicial: maquina,
          horometroFinal: maquina + 100,
          deducciones: [],
          horasBrutas: 0.1,
          horasRestadas: 0,
          horasEfectivas: 0.1,
          deltaHorometro: 100
        }),
        maquina
      );
      expect(plan.validacion.deltaRetenido).toBe(98.9);
      maquina = plan.horometroMaquinaNuevo ?? maquina;
    }
    expect(maquina).toBe(2505.5);
  });

  it("DEF-02: un horómetro inicial declarado más alto no se suma; se acumula el Δ sobre el de la máquina", () => {
    const plan = planificarProcesamiento(
      cierre({ horometroInicial: 1200, horometroFinal: 1207.5, horometroAjustado: true }),
      1000
    );
    expect(plan.validacion.motivos).toEqual(["horometro-ajustado", "horometro-inicial-difiere-de-maquina"]);
    expect(plan.horometroMaquinaNuevo).toBe(1007.5);
  });

  it("la tolerancia se toma de parámetros", () => {
    expect(planificarProcesamiento(cierre({ horometroFinal: 1012, deltaHorometro: 12 }), 1000, 5).validacion.coherente).toBe(true);
    expect(toleranciaDe({ toleranciaHorometroHoras: 0.5 })).toBe(0.5);
    expect(toleranciaDe({ toleranciaHorometroHoras: 0 })).toBe(1);
    expect(toleranciaDe(undefined)).toBe(1);
  });

  it("propaga reloj alterado y horómetro ajustado declarados por el móvil", () => {
    const plan = planificarProcesamiento(cierre({ relojSospechoso: true, horometroAjustado: true }), 1000);
    expect(plan.validacion.motivos).toEqual(["reloj-sospechoso", "horometro-ajustado"]);
    expect(plan.horometroMaquinaNuevo).toBe(1007.5);
  });

  it("extraerCierre detecta el reloj alterado en la apertura o en el cierre", () => {
    expect(extraerCierre({ controlTiempo: { sospechoso: true } }).relojSospechoso).toBe(true);
    expect(extraerCierre({ controlTiempoCierre: { sospechoso: true } }).relojSospechoso).toBe(true);
    expect(extraerCierre({ controlTiempo: { sospechoso: false }, horometroAjustado: true }).relojSospechoso).toBe(false);
    expect(extraerCierre({ horometroAjustado: true }).horometroAjustado).toBe(true);
  });

  it("DEF-03: abierta con la hora del servidor y cerrada con la del dispositivo es reloj sospechoso", () => {
    expect(extraerCierre({ controlTiempo: { fuente: "servidor" }, controlTiempoCierre: { fuente: "dispositivo" } }).relojSospechoso)
      .toBe(true);
    expect(extraerCierre({ controlTiempo: { fuente: "dispositivo" }, controlTiempoCierre: { fuente: "dispositivo" } }).relojSospechoso)
      .toBe(false);
    expect(extraerCierre({ controlTiempo: { fuente: "servidor" }, controlTiempoCierre: { fuente: "servidor" } }).relojSospechoso)
      .toBe(false);
  });
});

describe("DEF-03 — hora en el futuro respecto de la recepción en el servidor", () => {
  // Reinicio sin red y reloj +5 h: la jornada real duró 30 min, pero el teléfono sella 5,5 h.
  const adelantado = (cambios: Partial<DatosCierre> = {}) =>
    cierre({
      horaSalidaMs: INICIO + 5.5 * HORA,
      horometroFinal: 1005.5,
      deducciones: [],
      horasBrutas: 5.5,
      horasRestadas: 0,
      horasEfectivas: 5.5,
      deltaHorometro: 5.5,
      recibidaAperturaMs: INICIO + 1_000,
      recibidoCierreMs: INICIO + 0.5 * HORA + 60_000,
      ...cambios
    });

  it("marca hora-futura y limita la acumulación al tiempo hasta la recepción", () => {
    const plan = planificarProcesamiento(adelantado(), 1000);
    expect(plan.validacion.motivos).toEqual(["hora-futura"]);
    // Verificables 0,5 h + tolerancia 1 = 1,5 acumulables; 4,0 retenidas.
    expect(plan.validacion).toMatchObject({ deltaAcumulado: 1.5, deltaRetenido: 4, horometroMaquinaDespues: 1001.5 });
  });

  it("una salida dentro del margen de 5 min no se marca", () => {
    const plan = planificarProcesamiento(
      cierre({ recibidaAperturaMs: INICIO, recibidoCierreMs: INICIO + 8 * HORA - MARGEN_HORA_FUTURA_MS }),
      1000
    );
    expect(plan.validacion.coherente).toBe(true);
    expect(plan.horometroMaquinaNuevo).toBe(1007.5);
  });

  it("una sincronización tardía (recepción muy posterior) nunca es hora futura", () => {
    const plan = planificarProcesamiento(cierre({ recibidaAperturaMs: INICIO + 30 * HORA, recibidoCierreMs: INICIO + 30 * HORA }), 1000);
    expect(plan.validacion.coherente).toBe(true);
  });

  it("un inicio sellado después de crear el documento también se marca", () => {
    const plan = planificarProcesamiento(cierre({ recibidaAperturaMs: INICIO - HORA, recibidoCierreMs: INICIO + 9 * HORA }), 1000);
    expect(plan.validacion.motivos).toEqual(["hora-futura"]);
    expect(plan.horometroMaquinaNuevo).toBe(1007.5);
  });

  it("sin tiempos de recepción (documentos previos) no cambia nada", () => {
    expect(planificarProcesamiento(adelantado({ recibidaAperturaMs: null, recibidoCierreMs: undefined }), 1000).validacion.coherente)
      .toBe(true);
  });
});
