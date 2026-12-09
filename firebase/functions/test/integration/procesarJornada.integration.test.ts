/**
 * Integración de procesarJornada contra Firestore Emulator (HT-09 parcial, RF-20, RNF-11).
 * Ejecutar con: npm run test:integration
 */
import { afterAll, beforeAll, beforeEach, describe, expect, it } from "vitest";
import * as admin from "firebase-admin";
import fft from "firebase-functions-test";
import { procesarCierre, procesarJornada } from "../../src/procesarJornada";

const PROJECT_ID = process.env.GCLOUD_PROJECT || "silmay-dev";
const testEnv = fft({ projectId: PROJECT_ID });
const wrapped = testEnv.wrap(procesarJornada);
const HORA = 3_600_000;

beforeAll(() => {
  if (admin.apps.length === 0) admin.initializeApp({ projectId: PROJECT_ID });
});

afterAll(async () => {
  testEnv.cleanup();
  await Promise.all(admin.apps.map((app) => app?.delete()));
});

beforeEach(async () => {
  await fetch(
    `http://${process.env.FIRESTORE_EMULATOR_HOST}/emulator/v1/projects/${PROJECT_ID}/databases/(default)/documents`,
    { method: "DELETE" }
  );
});

const db = () => admin.firestore();

async function sembrarMaquina(codigo: string, horometroActual: number): Promise<void> {
  await db().doc(`maquinaria/${codigo}`).set({
    codigoInterno: codigo,
    placa: null,
    marca: "CAT",
    modelo: "320",
    tipoEquipo: "excavadora",
    horometroBase: 1000,
    horometroActual,
    intervaloMantenimiento: 250,
    proximoMantenimientoHoras: 1250,
    estado: "operativa"
  });
}

/** Jornada cerrada coherente: 8 h brutas, 1 h restada, horómetro inicial → inicial + Δ. */
async function sembrarJornada(
  id: string,
  { maquinaId = "EX-01", inicial = 1000, delta = 7.5, extra = {} as Record<string, unknown> } = {}
): Promise<admin.firestore.DocumentReference> {
  // Fecha pasada: una hora posterior a la recepción en el servidor se marca hora-futura (DEF-03).
  const inicio = Date.UTC(2026, 10, 11, 12);
  const ref = db().doc(`jornadas/${id}`);
  await ref.set({
    uuid: id,
    maquinaId,
    lugarId: "frente-1",
    horaInicio: admin.firestore.Timestamp.fromMillis(inicio),
    horaSalida: admin.firestore.Timestamp.fromMillis(inicio + 8 * HORA),
    horometroInicial: inicial,
    horometroFinal: inicial + delta,
    horasBrutas: 8,
    horasRestadas: 1,
    horasEfectivas: 7,
    deltaHorometro: delta,
    deducciones: [{ id: "d1", motivo: "almuerzo", duracionHoras: 1 }],
    observaciones: null,
    estado: "cerrada",
    tieneFallaCritica: false,
    notificadaFalla: false,
    procesada: false,
    userId: "op1",
    deviceId: "dev-1",
    zona: "cantera-banos",
    createdAtClient: admin.firestore.Timestamp.fromMillis(inicio),
    syncedAtServer: admin.firestore.FieldValue.serverTimestamp(),
    revisionCliente: 2,
    ...extra
  });
  return ref;
}

async function disparar(ref: admin.firestore.DocumentReference): Promise<void> {
  const despues = await ref.get();
  const antes = testEnv.firestore.makeDocumentSnapshot({}, ref.path);
  await wrapped(testEnv.makeChange(antes, despues), { params: { jornadaId: ref.id } });
}

const horometro = async (codigo: string) =>
  (await db().doc(`maquinaria/${codigo}`).get()).get("horometroActual") as number;

describe("procesarJornada — integración", () => {
  it("acumula el Δ en la máquina y marca la jornada procesada con la validación del servidor", async () => {
    await sembrarMaquina("EX-01", 1000);
    const ref = await sembrarJornada("j-1");

    await disparar(ref);

    expect(await horometro("EX-01")).toBe(1007.5);
    const jornada = (await ref.get()).data()!;
    expect(jornada.procesada).toBe(true);
    expect(jornada.procesadaEn).toBeInstanceOf(admin.firestore.Timestamp);
    expect(jornada.validacionServidor).toMatchObject({
      coherente: true,
      motivos: [],
      horasEfectivas: 7,
      deltaHorometro: 7.5,
      horometroMaquinaAntes: 1000,
      horometroMaquinaDespues: 1007.5
    });
    // No se tocan los valores capturados por el cliente.
    expect(jornada.horasEfectivas).toBe(7);
    expect(jornada.revisionCliente).toBe(2);
  });

  it("RNF-11: la reentrega del evento no acumula dos veces", async () => {
    await sembrarMaquina("EX-01", 1000);
    const ref = await sembrarJornada("j-1");

    await disparar(ref);
    // Reentrega con la instantánea original (procesada: false) ya consumida.
    const antes = testEnv.firestore.makeDocumentSnapshot({}, ref.path);
    const original = testEnv.firestore.makeDocumentSnapshot(
      { estado: "cerrada", procesada: false, maquinaId: "EX-01" },
      ref.path
    );
    await wrapped(testEnv.makeChange(antes, original), { params: { jornadaId: ref.id } });

    expect(await horometro("EX-01")).toBe(1007.5);
  });

  it("dos jornadas de la misma máquina procesadas en paralelo suman ambas (transacción)", async () => {
    await sembrarMaquina("EX-01", 1000);
    const a = await sembrarJornada("j-a", { inicial: 1000, delta: 7.5 });
    const b = await sembrarJornada("j-b", { inicial: 1007.5, delta: 6 });

    await Promise.all([procesarCierre(db(), a), procesarCierre(db(), b)]);

    expect(await horometro("EX-01")).toBe(1013.5);
  });

  it("valores alterados por el cliente se marcan y el horómetro usa el Δ recalculado", async () => {
    await sembrarMaquina("EX-01", 1000);
    const ref = await sembrarJornada("j-1", { extra: { horasEfectivas: 8, deltaHorometro: 50 } });

    await disparar(ref);

    expect(await horometro("EX-01")).toBe(1007.5);
    const validacion = (await ref.get()).get("validacionServidor");
    expect(validacion.coherente).toBe(false);
    expect(validacion.motivos).toEqual(["horas-efectivas-difieren", "delta-horometro-difiere"]);
  });

  it("HU-18: usa la tolerancia de parametros/sistema y propaga el reloj alterado", async () => {
    await sembrarMaquina("EX-01", 1000);
    await db().doc("parametros/sistema").set({
      umbralProximoMantenimiento: 0.9, zonaHoraria: "America/Guayaquil", toleranciaHorometroHoras: 0.2
    });
    // Δ 8,5 con brutas 8: supera la jornada con tolerancia 0,2 (con la de 1 h sería válido).
    const ref = await sembrarJornada("j-1", {
      delta: 8.5,
      extra: { controlTiempoCierre: { fuente: "servidor", elapsedRealtimeMs: 1, desfaseMs: -3600000, sospechoso: true } }
    });

    await disparar(ref);

    const validacion = (await ref.get()).get("validacionServidor");
    expect(validacion.motivos).toEqual(["delta-supera-jornada", "reloj-sospechoso"]);
    // DEF-02: solo se acumulan brutas + tolerancia (8,2); 0,3 h quedan retenidas para revisión.
    expect(await horometro("EX-01")).toBe(1008.2);
    expect(validacion).toMatchObject({ deltaAcumulado: 8.2, deltaRetenido: 0.3 });
  });

  it("DEF-03: reinicio sin red y reloj +5 h — hora-futura con el updateTime real y tope hasta la recepción", async () => {
    await sembrarMaquina("EX-01", 1000);
    // Jornada real de 30 min; el teléfono sella la salida 5 h adelantada.
    const inicio = Date.now() - 30 * 60_000;
    const salida = Date.now() + 5 * HORA;
    const brutas = Math.round(((salida - inicio) / HORA) * 10) / 10;
    const ref = await sembrarJornada("j-1", {
      delta: brutas,
      extra: {
        horaInicio: admin.firestore.Timestamp.fromMillis(inicio),
        horaSalida: admin.firestore.Timestamp.fromMillis(salida),
        createdAtClient: admin.firestore.Timestamp.fromMillis(inicio),
        deducciones: [],
        horasBrutas: brutas,
        horasRestadas: 0,
        horasEfectivas: brutas,
        controlTiempo: { fuente: "servidor", elapsedRealtimeMs: 1, desfaseMs: 0, sospechoso: false },
        controlTiempoCierre: { fuente: "dispositivo", elapsedRealtimeMs: 2, desfaseMs: null, sospechoso: false }
      }
    });

    await disparar(ref);

    const validacion = (await ref.get()).get("validacionServidor");
    expect(validacion.motivos).toEqual(["reloj-sospechoso", "hora-futura"]);
    // Verificables 0,5 h (inicio → recepción) + tolerancia 1 h: se acumulan 1,5 y el resto queda retenido.
    expect(validacion.deltaAcumulado).toBe(1.5);
    expect(await horometro("EX-01")).toBe(1001.5);
  });

  it("una jornada abierta no se procesa", async () => {
    await sembrarMaquina("EX-01", 1000);
    const ref = await sembrarJornada("j-1", { extra: { estado: "abierta" } });

    await disparar(ref);

    expect(await horometro("EX-01")).toBe(1000);
    expect((await ref.get()).get("procesada")).toBe(false);
  });

  it("máquina inexistente: la jornada queda procesada y marcada, sin reintentos infinitos", async () => {
    const ref = await sembrarJornada("j-1", { maquinaId: "NO-EXISTE" });

    await disparar(ref);

    const jornada = (await ref.get()).data()!;
    expect(jornada.procesada).toBe(true);
    expect(jornada.validacionServidor.motivos).toEqual(["maquina-inexistente"]);
  });
});
