/**
 * Batería de pruebas de Security Rules en Firestore Emulator (HT-05, Sprint 2).
 * Ejecutar con: npm run test:rules  (levanta el emulador vía firebase emulators:exec)
 *
 * Fuentes: docs/firebase-schema.md, docs/sync-protocol.md, docs/specs/sprint-02-specs.md
 */
import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { afterAll, beforeAll, beforeEach, describe, it } from "vitest";
import {
  assertFails,
  assertSucceeds,
  initializeTestEnvironment,
  RulesTestEnvironment
} from "@firebase/rules-unit-testing";
import {
  deleteDoc,
  doc,
  DocumentData,
  getDoc,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
  writeBatch
} from "firebase/firestore";

type Firestore = ReturnType<ReturnType<RulesTestEnvironment["authenticatedContext"]>["firestore"]>;

const ZONA = "cantera-banos";
const OTRA_ZONA = "zona-norte";

interface PerfilPrueba {
  uid: string;
  rol: "operador" | "supervisor" | "contador" | "admin";
  zonaAsignada: string;
  estado: boolean;
}

const PERFILES: PerfilPrueba[] = [
  { uid: "admin1", rol: "admin", zonaAsignada: "administracion", estado: true },
  { uid: "contador1", rol: "contador", zonaAsignada: "administracion", estado: true },
  { uid: "op1", rol: "operador", zonaAsignada: ZONA, estado: true },
  { uid: "op2", rol: "operador", zonaAsignada: ZONA, estado: true },
  { uid: "opInactivo", rol: "operador", zonaAsignada: ZONA, estado: false },
  { uid: "sup1", rol: "supervisor", zonaAsignada: ZONA, estado: true },
  { uid: "supNorte", rol: "supervisor", zonaAsignada: OTRA_ZONA, estado: true }
];

let env: RulesTestEnvironment;

function db(uid: string): Firestore {
  const perfil = PERFILES.find((p) => p.uid === uid);
  if (!perfil) throw new Error(`Perfil de prueba inexistente: ${uid}`);
  return env.authenticatedContext(uid, { role: perfil.rol }).firestore();
}

function anonimo(): Firestore {
  return env.unauthenticatedContext().firestore();
}

async function sembrar(path: string, data: DocumentData): Promise<void> {
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), path), data);
  });
}

const ahora = Date.now();
const ts = (offsetHoras: number): Timestamp =>
  Timestamp.fromMillis(ahora + offsetHoras * 3_600_000);

function control(uuid: string, userId: string, zona: string = ZONA): DocumentData {
  return {
    uuid,
    createdAtClient: ts(0),
    syncedAtServer: serverTimestamp(),
    userId,
    deviceId: "device-test-01",
    zona,
    revisionCliente: 1
  };
}

const controlTiempo = { fuente: "servidor", elapsedRealtimeMs: 1000, desfaseMs: 0, sospechoso: false };

/** Campos de control sistémico (HU-18). */
function controlSistemico(): DocumentData {
  return { secuenciaDispositivo: 7, controlTiempo };
}

function jornadaAbierta(uuid: string, userId = "op1", zona = ZONA): DocumentData {
  return {
    ...control(uuid, userId, zona),
    maquinaId: "EX-01",
    lugarId: "frente-1",
    horaInicio: ts(-8),
    horaSalida: null,
    horometroInicial: 1250.5,
    horometroFinal: null,
    horasBrutas: null,
    horasRestadas: 0,
    horasEfectivas: null,
    deltaHorometro: null,
    observaciones: null,
    estado: "abierta",
    tieneFallaCritica: false,
    notificadaFalla: false,
    procesada: false,
    deducciones: [],
    ...controlSistemico(),
    controlTiempoCierre: null,
    horometroReferencia: 1250.5,
    horometroAjustado: false,
    motivoAjusteHorometro: null,
    requiereRevision: false,
    motivosRevision: [],
    motivoExcesoHorometro: null
  };
}

function jornadaCerrada(uuid: string, userId = "op1", revisionCliente = 1): DocumentData {
  return {
    ...jornadaAbierta(uuid, userId),
    revisionCliente,
    horaSalida: ts(0),
    horometroFinal: 1258.0,
    horasBrutas: 8.0,
    horasRestadas: 1.0,
    horasEfectivas: 7.0,
    deltaHorometro: 7.5,
    estado: "cerrada",
    controlTiempoCierre: controlTiempo
  };
}

function despacho(uuid: string, userId = "op1"): DocumentData {
  return {
    ...control(uuid, userId),
    materialId: "arena-fina",
    unidadMedida: "m3",
    cantidad: 12.5,
    clienteId: "cliente-1",
    volquetaId: "VOL-03",
    lugarId: "frente-1",
    metodoCobro: "efectivo",
    valorUSD: 180.0,
    precioUnitarioUSD: 15.0,
    valorCatalogoUSD: 187.5,
    descuentoUSD: 7.5,
    motivoDescuento: "Cliente frecuente",
    ...controlSistemico(),
    fechaHora: ts(0),
    estadoValidacion: "pendiente",
    validadoPor: null,
    fechaValidacion: null,
    comentarioValidacion: null
  };
}

function gasto(uuid: string, userId = "op1"): DocumentData {
  return {
    ...control(uuid, userId),
    rubro: "combustible",
    descripcion: null,
    montoUSD: 45.5,
    numeroComprobante: "001-002-000123",
    unidadId: "EX-01",
    metodoPago: "efectivo",
    ...controlSistemico(),
    fechaHora: ts(0),
    estadoValidacion: "pendiente",
    validadoPor: null,
    fechaValidacion: null,
    comentarioValidacion: null
  };
}

function maquina(codigo: string, overrides: DocumentData = {}): DocumentData {
  return {
    codigoInterno: codigo,
    placa: null,
    marca: "Caterpillar",
    modelo: "320D",
    tipoEquipo: "excavadora",
    horometroBase: 1000.0,
    horometroActual: 1000.0,
    intervaloMantenimiento: 250,
    proximoMantenimientoHoras: 1250.0,
    estado: "operativa",
    ...overrides
  };
}

const UUID_A = "6f1c2b9e-3d4a-4b5c-9e8f-0a1b2c3d4e5f";
const UUID_B = "7a2d3c0f-4e5b-4c6d-8f90-1b2c3d4e5f60";

/**
 * Alta de jornada como la hace el móvil (DEF-05): si se abre, el mismo lote reserva el
 * índice `jornadaAbierta/{uid}`.
 */
function abrir(uid: string, id: string, datos: DocumentData): Promise<void> {
  const f = db(uid);
  const lote = writeBatch(f);
  lote.set(doc(f, `jornadas/${id}`), datos);
  if (datos.estado === "abierta") lote.set(doc(f, `jornadaAbierta/${uid}`), { jornadaId: id, userId: uid });
  return lote.commit();
}

/** Cierre de jornada como lo hace el móvil: el mismo lote libera el índice. */
function cerrar(uid: string, id: string, datos: DocumentData): Promise<void> {
  const f = db(uid);
  const lote = writeBatch(f);
  lote.set(doc(f, `jornadas/${id}`), datos);
  lote.delete(doc(f, `jornadaAbierta/${uid}`));
  return lote.commit();
}

beforeAll(async () => {
  env = await initializeTestEnvironment({
    projectId: "silmay-dev",
    firestore: {
      rules: readFileSync(resolve(process.cwd(), "../firestore.rules"), "utf8")
    }
  });
});

afterAll(async () => {
  await env.cleanup();
});

beforeEach(async () => {
  await env.clearFirestore();
  for (const p of PERFILES) {
    await sembrar(`usuarios/${p.uid}`, {
      uid: p.uid,
      nombres: `Usuario ${p.uid}`,
      cedula: "1710034065",
      telefono: null,
      email: `${p.uid}@silmay.ec`,
      rol: p.rol,
      tipoLicencia: null,
      zonaAsignada: p.zonaAsignada,
      cargo: "Prueba",
      estado: p.estado
    });
  }
});

// =============================================================================
describe("usuarios", () => {
  it("el usuario lee su propio perfil", async () => {
    await assertSucceeds(getDoc(doc(db("op1"), "usuarios/op1")));
  });

  it("un usuario dado de baja aún puede leer su perfil (para mostrar MSG-03)", async () => {
    await assertSucceeds(getDoc(doc(db("opInactivo"), "usuarios/opInactivo")));
  });

  it("un operador no puede leer el perfil de otro usuario", async () => {
    await assertFails(getDoc(doc(db("op1"), "usuarios/op2")));
  });

  it("el admin lee cualquier perfil", async () => {
    await assertSucceeds(getDoc(doc(db("admin1"), "usuarios/op1")));
  });

  it("un anónimo no puede leer perfiles", async () => {
    await assertFails(getDoc(doc(anonimo(), "usuarios/op1")));
  });

  it("ningún cliente (ni el admin) escribe en usuarios: solo gestionarUsuario", async () => {
    await assertFails(updateDoc(doc(db("op1"), "usuarios/op1"), { rol: "admin" }));
    await assertFails(updateDoc(doc(db("admin1"), "usuarios/op1"), { estado: false }));
  });

  it("prohibido el borrado físico de usuarios", async () => {
    await assertFails(deleteDoc(doc(db("admin1"), "usuarios/op1")));
  });
});

// =============================================================================
describe("jornadas", () => {
  it("el operador crea una jornada abierta válida con UUID v4 como ID", async () => {
    await assertSucceeds(abrir("op1", UUID_A, jornadaAbierta(UUID_A)));
  });

  it("el supervisor también puede registrar jornadas en móvil", async () => {
    await assertSucceeds(
      abrir("sup1", UUID_A, jornadaAbierta(UUID_A, "sup1"))
    );
  });

  it("rechaza uuid distinto del Document ID", async () => {
    await assertFails(abrir("op1", UUID_B, jornadaAbierta(UUID_A)));
  });

  it("rechaza suplantar el userId de otro operador", async () => {
    await assertFails(
      abrir("op1", UUID_A, jornadaAbierta(UUID_A, "op2"))
    );
  });

  it("rechaza una zona distinta a la zonaAsignada del usuario (ADR-0010)", async () => {
    await assertFails(
      abrir("op1", UUID_A, jornadaAbierta(UUID_A, "op1", OTRA_ZONA))
    );
  });

  it("rechaza syncedAtServer que no sea serverTimestamp()", async () => {
    await assertFails(
      abrir("op1", UUID_A, {
        ...jornadaAbierta(UUID_A),
        syncedAtServer: ts(0)
      })
    );
  });

  it("rechaza que el cliente marque procesada o notificadaFalla en true", async () => {
    await assertFails(
      abrir("op1", UUID_A, { ...jornadaAbierta(UUID_A), procesada: true })
    );
    await assertFails(
      abrir("op1", UUID_A, {
        ...jornadaAbierta(UUID_A),
        notificadaFalla: true
      })
    );
  });

  it("rechaza campos fuera del esquema canónico", async () => {
    await assertFails(
      abrir("op1", UUID_A, { ...jornadaAbierta(UUID_A), extra: 1 })
    );
  });

  it("rechaza campos obligatorios faltantes", async () => {
    const incompleta = jornadaAbierta(UUID_A);
    delete incompleta.deviceId;
    await assertFails(abrir("op1", UUID_A, incompleta));
  });

  it("contador y admin no capturan jornadas (roles web)", async () => {
    await assertFails(
      abrir("contador1", UUID_A, jornadaAbierta(UUID_A, "contador1"))
    );
    await assertFails(
      abrir("admin1", UUID_A, jornadaAbierta(UUID_A, "admin1"))
    );
  });

  it("baja lógica: un operador con estado false no puede escribir", async () => {
    await assertFails(
      abrir("opInactivo", UUID_A, jornadaAbierta(UUID_A, "opInactivo"))
    );
  });

  it("acepta crear directamente una jornada cerrada coherente (captura offline)", async () => {
    await assertSucceeds(abrir("op1", UUID_A, jornadaCerrada(UUID_A)));
  });

  it("MSG-05: rechaza horometroFinal <= horometroInicial", async () => {
    await assertFails(
      abrir("op1", UUID_A, {
        ...jornadaCerrada(UUID_A),
        horometroFinal: 1250.5
      })
    );
  });

  it("MSG-11: rechaza horaSalida <= horaInicio", async () => {
    await assertFails(
      abrir("op1", UUID_A, {
        ...jornadaCerrada(UUID_A),
        horaSalida: ts(-8)
      })
    );
  });

  it("MSG-12: rechaza horasRestadas >= horasBrutas", async () => {
    await assertFails(
      abrir("op1", UUID_A, {
        ...jornadaCerrada(UUID_A),
        horasRestadas: 8.0
      })
    );
  });

  it("rechaza una jornada abierta con datos de cierre", async () => {
    await assertFails(
      abrir("op1", UUID_A, {
        ...jornadaAbierta(UUID_A),
        horometroFinal: 1300
      })
    );
  });

  it("DEF-05: con una jornada abierta en el servidor se rechaza abrir otra (otro equipo o app reinstalada)", async () => {
    await assertSucceeds(abrir("op1", UUID_A, jornadaAbierta(UUID_A)));
    await assertFails(abrir("op1", UUID_B, jornadaAbierta(UUID_B)));
    // Sin el índice tampoco: la apertura debe reservarlo en el mismo lote.
    await assertFails(setDoc(doc(db("op1"), `jornadas/${UUID_B}`), jornadaAbierta(UUID_B)));
  });

  it("DEF-05: el reintento idéntico del lote de apertura se acepta", async () => {
    await assertSucceeds(abrir("op1", UUID_A, jornadaAbierta(UUID_A)));
    await assertSucceeds(abrir("op1", UUID_A, jornadaAbierta(UUID_A)));
  });

  it("DEF-05: el cierre libera el índice y permite abrir la siguiente", async () => {
    await assertSucceeds(abrir("op1", UUID_A, jornadaAbierta(UUID_A)));
    // Cerrar sin liberar el índice se rechaza.
    await assertFails(setDoc(doc(db("op1"), `jornadas/${UUID_A}`), jornadaCerrada(UUID_A, "op1", 2)));
    await assertSucceeds(cerrar("op1", UUID_A, jornadaCerrada(UUID_A, "op1", 2)));
    await assertSucceeds(abrir("op1", UUID_B, jornadaAbierta(UUID_B)));
  });

  it("DEF-05: una jornada abierta antes del índice se cierra igual", async () => {
    await sembrar(`jornadas/${UUID_A}`, { ...jornadaAbierta(UUID_A), syncedAtServer: ts(0) });
    await assertSucceeds(cerrar("op1", UUID_A, jornadaCerrada(UUID_A, "op1", 2)));
  });

  it("DEF-05: el índice no se libera sin cerrar, ni lo toca otro usuario", async () => {
    await assertSucceeds(abrir("op1", UUID_A, jornadaAbierta(UUID_A)));
    await assertFails(deleteDoc(doc(db("op1"), "jornadaAbierta/op1")));
    await assertFails(deleteDoc(doc(db("op2"), "jornadaAbierta/op1")));
    await assertFails(setDoc(doc(db("op2"), "jornadaAbierta/op2"), { jornadaId: UUID_A, userId: "op2" }));
    await assertSucceeds(getDoc(doc(db("op1"), "jornadaAbierta/op1")));
    await assertFails(getDoc(doc(db("op2"), "jornadaAbierta/op1")));
  });

  it("el titular cierra su jornada abierta (revisionCliente + 1)", async () => {
    await sembrar(`jornadas/${UUID_A}`, { ...jornadaAbierta(UUID_A), syncedAtServer: ts(0) });
    await assertSucceeds(
      setDoc(doc(db("op1"), `jornadas/${UUID_A}`), jornadaCerrada(UUID_A, "op1", 2))
    );
  });

  it("HT-13: el alta exige revisionCliente == 1", async () => {
    await assertFails(
      abrir("op1", UUID_A, { ...jornadaAbierta(UUID_A), revisionCliente: 2 })
    );
    const { revisionCliente: _omitida, ...sinRevision } = jornadaAbierta(UUID_A);
    await assertFails(abrir("op1", UUID_A, sinRevision));
  });

  it("HT-13: una actualización sin incrementar la revisión se rechaza", async () => {
    await sembrar(`jornadas/${UUID_A}`, { ...jornadaAbierta(UUID_A), syncedAtServer: ts(0) });
    await assertFails(
      setDoc(doc(db("op1"), `jornadas/${UUID_A}`), jornadaCerrada(UUID_A, "op1", 1))
    );
  });

  it("HT-13: una actualización que salta revisiones se rechaza", async () => {
    await sembrar(`jornadas/${UUID_A}`, { ...jornadaAbierta(UUID_A), syncedAtServer: ts(0) });
    await assertFails(
      setDoc(doc(db("op1"), `jornadas/${UUID_A}`), jornadaCerrada(UUID_A, "op1", 3))
    );
  });

  it("HT-13: una jornada anterior a HT-13 (sin revisionCliente) se cierra con revisión 2", async () => {
    const { revisionCliente: _omitida, ...previa } = jornadaAbierta(UUID_A);
    await sembrar(`jornadas/${UUID_A}`, { ...previa, syncedAtServer: ts(0) });
    await assertSucceeds(
      setDoc(doc(db("op1"), `jornadas/${UUID_A}`), jornadaCerrada(UUID_A, "op1", 2))
    );
  });

  it("una jornada cerrada es inmutable desde el móvil", async () => {
    await sembrar(`jornadas/${UUID_A}`, { ...jornadaCerrada(UUID_A), syncedAtServer: ts(0) });
    await assertFails(
      setDoc(doc(db("op1"), `jornadas/${UUID_A}`), {
        ...jornadaCerrada(UUID_A),
        observaciones: "cambio tardío"
      })
    );
  });

  it("RNF-11: el reintento idéntico de una jornada cerrada se acepta (solo cambia syncedAtServer)", async () => {
    await sembrar(`jornadas/${UUID_A}`, { ...jornadaCerrada(UUID_A), syncedAtServer: ts(-1) });
    await assertSucceeds(setDoc(doc(db("op1"), `jornadas/${UUID_A}`), jornadaCerrada(UUID_A)));
  });

  it("HU-18 CA1: un horómetro ajustado exige motivo", async () => {
    await assertFails(
      abrir("op1", UUID_A, { ...jornadaAbierta(UUID_A), horometroAjustado: true })
    );
    await assertSucceeds(
      abrir("op1", UUID_A, {
        ...jornadaAbierta(UUID_A),
        horometroAjustado: true,
        motivoAjusteHorometro: "Cambio de tablero",
        requiereRevision: true,
        motivosRevision: ["horometro-ajustado"]
      })
    );
  });

  it("DEF-02: un cierre con delta-supera-jornada exige motivoExcesoHorometro", async () => {
    const excedida = {
      ...jornadaCerrada(UUID_A),
      horometroFinal: 1350.5,
      deltaHorometro: 100,
      requiereRevision: true,
      motivosRevision: ["delta-supera-jornada"]
    };
    await assertFails(abrir("op1", UUID_A, excedida));
    await assertFails(abrir("op1", UUID_A, { ...excedida, motivoExcesoHorometro: "  " }));
    await assertSucceeds(
      abrir("op1", UUID_A, { ...excedida, motivoExcesoHorometro: "Motor encendido en traslado" })
    );
  });

  it("HU-18 CA3/CA4: secuencia y controlTiempo son obligatorios", async () => {
    await assertFails(
      abrir("op1", UUID_A, { ...jornadaAbierta(UUID_A), secuenciaDispositivo: 0 })
    );
    await assertFails(
      abrir("op1", UUID_A, { ...jornadaAbierta(UUID_A), controlTiempo: null })
    );
    // Cerrada sin evidencia de la hora de salida.
    await assertFails(
      abrir("op1", UUID_A, { ...jornadaCerrada(UUID_A), controlTiempoCierre: null })
    );
  });

  it("HU-18: lo fijado al abrir no cambia al pausar o cerrar", async () => {
    await sembrar(`jornadas/${UUID_A}`, { ...jornadaAbierta(UUID_A), syncedAtServer: ts(0) });
    for (const cambio of [
      { secuenciaDispositivo: 8 },
      { horometroReferencia: 1300 },
      { controlTiempo: { ...controlTiempo, sospechoso: true } }
    ]) {
      await assertFails(
        setDoc(doc(db("op1"), `jornadas/${UUID_A}`), { ...jornadaAbierta(UUID_A), revisionCliente: 2, ...cambio })
      );
    }
    // Una pausa (nueva deducción) sí se acepta.
    await assertSucceeds(
      setDoc(doc(db("op1"), `jornadas/${UUID_A}`), {
        ...jornadaAbierta(UUID_A),
        revisionCliente: 2,
        deducciones: [{ id: "p1", motivo: "almuerzo", duracionHoras: 0, esFalla: false, inicio: ts(-2), fin: null }]
      })
    );
  });

  it("al actualizar no se pueden alterar campos inmutables (maquinaId, horometroInicial)", async () => {
    await sembrar(`jornadas/${UUID_A}`, { ...jornadaAbierta(UUID_A), syncedAtServer: ts(0) });
    await assertFails(
      setDoc(doc(db("op1"), `jornadas/${UUID_A}`), {
        ...jornadaAbierta(UUID_A),
        maquinaId: "EX-02",
        revisionCliente: 2
      })
    );
    await assertFails(
      setDoc(doc(db("op1"), `jornadas/${UUID_A}`), {
        ...jornadaAbierta(UUID_A),
        horometroInicial: 1000,
        revisionCliente: 2
      })
    );
  });

  it("otro operador no puede modificar una jornada ajena", async () => {
    await sembrar(`jornadas/${UUID_A}`, { ...jornadaAbierta(UUID_A), syncedAtServer: ts(0) });
    await assertFails(
      setDoc(doc(db("op2"), `jornadas/${UUID_A}`), jornadaCerrada(UUID_A, "op1", 2))
    );
  });

  it("lectura: titular, supervisor de su zona, contador y admin", async () => {
    await sembrar(`jornadas/${UUID_A}`, { ...jornadaAbierta(UUID_A), syncedAtServer: ts(0) });
    await assertSucceeds(getDoc(doc(db("op1"), `jornadas/${UUID_A}`)));
    await assertSucceeds(getDoc(doc(db("sup1"), `jornadas/${UUID_A}`)));
    await assertSucceeds(getDoc(doc(db("contador1"), `jornadas/${UUID_A}`)));
    await assertSucceeds(getDoc(doc(db("admin1"), `jornadas/${UUID_A}`)));
  });

  it("lectura denegada a otro operador y a supervisor de otra zona", async () => {
    await sembrar(`jornadas/${UUID_A}`, { ...jornadaAbierta(UUID_A), syncedAtServer: ts(0) });
    await assertFails(getDoc(doc(db("op2"), `jornadas/${UUID_A}`)));
    await assertFails(getDoc(doc(db("supNorte"), `jornadas/${UUID_A}`)));
    await assertFails(getDoc(doc(anonimo(), `jornadas/${UUID_A}`)));
  });

  it("prohibido el borrado físico de jornadas", async () => {
    await sembrar(`jornadas/${UUID_A}`, { ...jornadaAbierta(UUID_A), syncedAtServer: ts(0) });
    await assertFails(deleteDoc(doc(db("op1"), `jornadas/${UUID_A}`)));
    await assertFails(deleteDoc(doc(db("admin1"), `jornadas/${UUID_A}`)));
  });
});

// =============================================================================
describe("despachos", () => {
  it("el operador registra un despacho válido en estado pendiente", async () => {
    await assertSucceeds(setDoc(doc(db("op1"), `despachos/${UUID_A}`), despacho(UUID_A)));
  });

  it("HU-18 CA5: el valor debe ser cantidad × precio de catálogo menos el descuento", async () => {
    // Total que no cuadra con catálogo − descuento.
    await assertFails(
      setDoc(doc(db("op1"), `despachos/${UUID_A}`), { ...despacho(UUID_A), valorUSD: 200 })
    );
    // Valor de catálogo que no es cantidad × precio.
    await assertFails(
      setDoc(doc(db("op1"), `despachos/${UUID_A}`), { ...despacho(UUID_A), valorCatalogoUSD: 190, valorUSD: 182.5 })
    );
    // Descuento sin motivo.
    await assertFails(
      setDoc(doc(db("op1"), `despachos/${UUID_A}`), { ...despacho(UUID_A), motivoDescuento: null })
    );
    // Descuento que iguala el valor.
    await assertFails(
      setDoc(doc(db("op1"), `despachos/${UUID_A}`), {
        ...despacho(UUID_A), descuentoUSD: 187.5, valorUSD: 0.01
      })
    );
    // Sin descuento, sin motivo: válido.
    await assertSucceeds(
      setDoc(doc(db("op1"), `despachos/${UUID_A}`), {
        ...despacho(UUID_A), descuentoUSD: 0, motivoDescuento: null, valorUSD: 187.5
      })
    );
  });

  it("HU-18: los viajes son enteros y la secuencia es obligatoria", async () => {
    const viajes = {
      ...despacho(UUID_A), unidadMedida: "viajes", precioUnitarioUSD: 120, descuentoUSD: 0, motivoDescuento: null
    };
    await assertFails(
      setDoc(doc(db("op1"), `despachos/${UUID_A}`), { ...viajes, cantidad: 2.5, valorCatalogoUSD: 300, valorUSD: 300 })
    );
    await assertSucceeds(
      setDoc(doc(db("op1"), `despachos/${UUID_A}`), { ...viajes, cantidad: 3, valorCatalogoUSD: 360, valorUSD: 360 })
    );
    await assertFails(
      setDoc(doc(db("op1"), `despachos/${UUID_B}`), { ...despacho(UUID_B), secuenciaDispositivo: null })
    );
  });

  it("HT-13: despachos y gastos se crean con revisionCliente == 1", async () => {
    await assertFails(
      setDoc(doc(db("op1"), `despachos/${UUID_A}`), { ...despacho(UUID_A), revisionCliente: 2 })
    );
    await assertFails(
      setDoc(doc(db("op1"), `gastos/${UUID_A}`), { ...gasto(UUID_A), revisionCliente: 0 })
    );
  });

  it("rechaza cantidad <= 0 y valorUSD <= 0", async () => {
    await assertFails(
      setDoc(doc(db("op1"), `despachos/${UUID_A}`), { ...despacho(UUID_A), cantidad: 0 })
    );
    await assertFails(
      setDoc(doc(db("op1"), `despachos/${UUID_A}`), { ...despacho(UUID_A), valorUSD: -5 })
    );
  });

  it("rechaza enums fuera de catálogo (unidadMedida, metodoCobro)", async () => {
    await assertFails(
      setDoc(doc(db("op1"), `despachos/${UUID_A}`), { ...despacho(UUID_A), unidadMedida: "kg" })
    );
    await assertFails(
      setDoc(doc(db("op1"), `despachos/${UUID_A}`), { ...despacho(UUID_A), metodoCobro: "cheque" })
    );
  });

  it("el móvil no puede crear un despacho ya validado", async () => {
    await assertFails(
      setDoc(doc(db("op1"), `despachos/${UUID_A}`), {
        ...despacho(UUID_A),
        estadoValidacion: "validado"
      })
    );
  });

  it("el contador valida modificando solo los 4 campos permitidos", async () => {
    await sembrar(`despachos/${UUID_A}`, { ...despacho(UUID_A), syncedAtServer: ts(0) });
    await assertSucceeds(
      updateDoc(doc(db("contador1"), `despachos/${UUID_A}`), {
        estadoValidacion: "validado",
        validadoPor: "contador1",
        fechaValidacion: serverTimestamp()
      })
    );
  });

  it("MSG-15: marcar 'observado' exige comentario", async () => {
    await sembrar(`despachos/${UUID_A}`, { ...despacho(UUID_A), syncedAtServer: ts(0) });
    const ref = doc(db("contador1"), `despachos/${UUID_A}`);
    await assertFails(
      updateDoc(ref, {
        estadoValidacion: "observado",
        validadoPor: "contador1",
        fechaValidacion: serverTimestamp()
      })
    );
    await assertSucceeds(
      updateDoc(ref, {
        estadoValidacion: "observado",
        validadoPor: "contador1",
        fechaValidacion: serverTimestamp(),
        comentarioValidacion: "El valor no coincide con la bitácora física."
      })
    );
  });

  it("el contador jamás altera campos operativos (valorUSD, cantidad)", async () => {
    await sembrar(`despachos/${UUID_A}`, { ...despacho(UUID_A), syncedAtServer: ts(0) });
    await assertFails(
      updateDoc(doc(db("contador1"), `despachos/${UUID_A}`), {
        estadoValidacion: "validado",
        validadoPor: "contador1",
        fechaValidacion: serverTimestamp(),
        valorUSD: 1
      })
    );
  });

  it("el contador no puede firmar la validación con el UID de otro", async () => {
    await sembrar(`despachos/${UUID_A}`, { ...despacho(UUID_A), syncedAtServer: ts(0) });
    await assertFails(
      updateDoc(doc(db("contador1"), `despachos/${UUID_A}`), {
        estadoValidacion: "validado",
        validadoPor: "admin1",
        fechaValidacion: serverTimestamp()
      })
    );
  });

  it("el operador no puede autovalidarse ni editar tras crear", async () => {
    await sembrar(`despachos/${UUID_A}`, { ...despacho(UUID_A), syncedAtServer: ts(0) });
    const ref = doc(db("op1"), `despachos/${UUID_A}`);
    await assertFails(
      updateDoc(ref, {
        estadoValidacion: "validado",
        validadoPor: "op1",
        fechaValidacion: serverTimestamp()
      })
    );
    await assertFails(updateDoc(ref, { valorUSD: 999 }));
  });

  it("RNF-11: el reintento idéntico del despacho se acepta", async () => {
    await sembrar(`despachos/${UUID_A}`, { ...despacho(UUID_A), syncedAtServer: ts(-1) });
    await assertSucceeds(setDoc(doc(db("op1"), `despachos/${UUID_A}`), despacho(UUID_A)));
  });

  it("prohibido el borrado físico de despachos", async () => {
    await sembrar(`despachos/${UUID_A}`, { ...despacho(UUID_A), syncedAtServer: ts(0) });
    await assertFails(deleteDoc(doc(db("admin1"), `despachos/${UUID_A}`)));
  });
});

// =============================================================================
describe("gastos", () => {
  it("Sprint 4: comprobante obligatorio, método de pago válido y control sistémico", async () => {
    await assertFails(setDoc(doc(db("op1"), `gastos/${UUID_A}`), { ...gasto(UUID_A), numeroComprobante: null }));
    await assertFails(setDoc(doc(db("op1"), `gastos/${UUID_A}`), { ...gasto(UUID_A), numeroComprobante: "" }));
    await assertFails(setDoc(doc(db("op1"), `gastos/${UUID_A}`), { ...gasto(UUID_A), metodoPago: "cheque" }));
    await assertFails(setDoc(doc(db("op1"), `gastos/${UUID_A}`), { ...gasto(UUID_A), secuenciaDispositivo: 0 }));
    await assertSucceeds(
      setDoc(doc(db("op1"), `gastos/${UUID_A}`), { ...gasto(UUID_A), rubro: "viáticos", metodoPago: "transferencia" })
    );
  });

  it("el operador registra un gasto válido", async () => {
    await assertSucceeds(setDoc(doc(db("op1"), `gastos/${UUID_A}`), gasto(UUID_A)));
  });

  it("MSG-07: rechaza montoUSD <= 0", async () => {
    await assertFails(setDoc(doc(db("op1"), `gastos/${UUID_A}`), { ...gasto(UUID_A), montoUSD: 0 }));
  });

  it("rubro 'otros' exige descripción", async () => {
    await assertFails(setDoc(doc(db("op1"), `gastos/${UUID_A}`), { ...gasto(UUID_A), rubro: "otros" }));
    await assertSucceeds(
      setDoc(doc(db("op1"), `gastos/${UUID_A}`), {
        ...gasto(UUID_A),
        rubro: "otros",
        descripcion: "Compra de candado para bodega"
      })
    );
  });

  it("rechaza rubros fuera del enum", async () => {
    await assertFails(setDoc(doc(db("op1"), `gastos/${UUID_A}`), { ...gasto(UUID_A), rubro: "comida" }));
  });

  it("el contador valida un gasto", async () => {
    await sembrar(`gastos/${UUID_A}`, { ...gasto(UUID_A), syncedAtServer: ts(0) });
    await assertSucceeds(
      updateDoc(doc(db("contador1"), `gastos/${UUID_A}`), {
        estadoValidacion: "validado",
        validadoPor: "contador1",
        fechaValidacion: serverTimestamp()
      })
    );
  });
});

// =============================================================================
// =============================================================================
describe("cierresCaja (HU-19)", () => {
  /** Cuadre: saldo 20 + cobrado en efectivo 180 − gastos en efectivo 45,5 = 154,5. */
  function cierre(uuid: string, cambios: DocumentData = {}): DocumentData {
    return {
      ...control(uuid, "op1"),
      ...controlSistemico(),
      fecha: "2026-12-11",
      saldoInicialUSD: 20,
      cobradoEfectivoUSD: 180,
      cobradoTransferenciaUSD: 120,
      cobradoCreditoUSD: 0,
      gastosEfectivoUSD: 45.5,
      gastosTransferenciaUSD: 0,
      gastosCreditoUSD: 0,
      cantidadDespachos: 2,
      cantidadGastos: 1,
      despachosIds: ["d1", "d2"],
      gastosIds: ["g1"],
      efectivoEsperadoUSD: 154.5,
      efectivoContadoUSD: 154.5,
      diferenciaUSD: 0,
      motivoDiferencia: null,
      entregadoUSD: 150,
      saldoFinalUSD: 4.5,
      estadoValidacion: "pendiente",
      validadoPor: null,
      fechaValidacion: null,
      comentarioValidacion: null,
      ...cambios
    };
  }
  const ref = (uid: string) => doc(db(uid), `cierresCaja/${UUID_A}`);

  /** Cierre como lo hace el móvil (DEF-04): el mismo lote reserva `cierresCajaDia/{uid}_{fecha}`. */
  function cerrarCaja(uid: string, datos: DocumentData, id = UUID_A): Promise<void> {
    const f = db(uid);
    const lote = writeBatch(f);
    lote.set(doc(f, `cierresCaja/${id}`), datos);
    lote.set(doc(f, `cierresCajaDia/${datos.userId}_${datos.fecha}`), {
      cierreId: id, userId: datos.userId, fecha: datos.fecha, zona: datos.zona
    });
    return lote.commit();
  }

  it("el operador cierra su caja con el cuadre exacto", async () => {
    await assertSucceeds(cerrarCaja("op1", cierre(UUID_A)));
  });

  it("DEF-04: un segundo cierre del mismo día se rechaza; el de otro día no", async () => {
    await assertSucceeds(cerrarCaja("op1", cierre(UUID_A)));
    await assertFails(cerrarCaja("op1", cierre(UUID_B), UUID_B));
    await assertSucceeds(cerrarCaja("op1", cierre(UUID_B, { fecha: "2026-12-12" }), UUID_B));
  });

  it("DEF-04: sin el índice del día, o con un índice que no corresponde, se rechaza", async () => {
    await assertFails(setDoc(ref("op1"), cierre(UUID_A)));
    const f = db("op1");
    const lote = writeBatch(f);
    lote.set(doc(f, `cierresCaja/${UUID_A}`), cierre(UUID_A));
    lote.set(doc(f, "cierresCajaDia/op1_2026-12-12"), { cierreId: UUID_A, userId: "op1", fecha: "2026-12-12", zona: ZONA });
    await assertFails(lote.commit());
  });

  it("DEF-04: el reintento idéntico del lote se acepta y el índice no se borra", async () => {
    await assertSucceeds(cerrarCaja("op1", cierre(UUID_A)));
    await assertSucceeds(cerrarCaja("op1", cierre(UUID_A)));
    await assertFails(deleteDoc(doc(db("op1"), "cierresCajaDia/op1_2026-12-11")));
    await assertSucceeds(getDoc(doc(db("op1"), "cierresCajaDia/op1_2026-12-11")));
    await assertFails(getDoc(doc(db("op2"), "cierresCajaDia/op1_2026-12-11")));
  });

  it("rechaza un efectivo esperado que no cuadra con lo registrado", async () => {
    await assertFails(cerrarCaja("op1", cierre(UUID_A, { efectivoEsperadoUSD: 200, efectivoContadoUSD: 200 })));
  });

  it("MSG-27: un descuadre exige motivo", async () => {
    const faltante = { efectivoContadoUSD: 150, diferenciaUSD: -4.5, entregadoUSD: 150, saldoFinalUSD: 0 };
    await assertFails(cerrarCaja("op1", cierre(UUID_A, faltante)));
    await assertSucceeds(cerrarCaja("op1", cierre(UUID_A, { ...faltante, motivoDiferencia: "Vuelto mal entregado" })));
  });

  it("la diferencia y el saldo final deben ser los calculados", async () => {
    await assertFails(cerrarCaja("op1", cierre(UUID_A, { diferenciaUSD: 5 })));
    await assertFails(cerrarCaja("op1", cierre(UUID_A, { saldoFinalUSD: 10 })));
  });

  it("no se entrega más de lo contado ni se ocultan registros", async () => {
    await assertFails(cerrarCaja("op1", cierre(UUID_A, { entregadoUSD: 200, saldoFinalUSD: -45.5 })));
    await assertFails(cerrarCaja("op1", cierre(UUID_A, { despachosIds: ["d1"] })));
  });

  it("es inmutable para el operador; el contador lo valida; nadie lo borra", async () => {
    await sembrar(`cierresCaja/${UUID_A}`, { ...cierre(UUID_A), syncedAtServer: ts(0) });
    await assertFails(updateDoc(ref("op1"), { efectivoContadoUSD: 200 }));
    await assertSucceeds(
      updateDoc(ref("contador1"), {
        estadoValidacion: "validado",
        validadoPor: "contador1",
        fechaValidacion: serverTimestamp()
      })
    );
    await assertFails(deleteDoc(ref("admin1")));
  });

  it("solo el titular, su supervisor, contador y admin lo leen", async () => {
    await sembrar(`cierresCaja/${UUID_A}`, { ...cierre(UUID_A), syncedAtServer: ts(0) });
    await assertSucceeds(getDoc(ref("op1")));
    await assertSucceeds(getDoc(ref("contador1")));
    await assertFails(getDoc(ref("op2")));
  });
});

// =============================================================================
describe("política de baja y cambio de zona (HU-17, D-7)", () => {
  const perfilBase = (uid: string, extra: DocumentData): DocumentData => ({
    uid,
    nombres: `Usuario ${uid}`,
    cedula: "1710034065",
    telefono: null,
    email: `${uid}@silmay.ec`,
    rol: "operador",
    tipoLicencia: null,
    zonaAsignada: ZONA,
    cargo: "Prueba",
    estado: true,
    ...extra
  });
  const gastoCreado = (uuid: string, userId: string, horas: number, zona = ZONA): DocumentData => ({
    ...gasto(uuid, userId),
    zona,
    createdAtClient: ts(horas)
  });

  it("una cuenta dada de baja sin fechaBaja no puede crear (comportamiento previo)", async () => {
    await assertFails(setDoc(doc(db("opInactivo"), `gastos/${UUID_A}`), gastoCreado(UUID_A, "opInactivo", -3)));
  });

  it("con fechaBaja acepta solo lo capturado antes de la baja", async () => {
    await sembrar("usuarios/opInactivo", perfilBase("opInactivo", { estado: false, fechaBaja: ts(-1) }));
    await assertSucceeds(setDoc(doc(db("opInactivo"), `gastos/${UUID_A}`), gastoCreado(UUID_A, "opInactivo", -3)));
    await assertFails(setDoc(doc(db("opInactivo"), `gastos/${UUID_B}`), gastoCreado(UUID_B, "opInactivo", 0)));
  });

  it("la excepción de baja no alcanza a otro usuario ni a roles sin acceso móvil", async () => {
    await sembrar("usuarios/opInactivo", perfilBase("opInactivo", { estado: false, fechaBaja: ts(-1) }));
    await assertFails(setDoc(doc(db("opInactivo"), `gastos/${UUID_A}`), gastoCreado(UUID_A, "op1", -3)));
    const contador = env.authenticatedContext("opInactivo", { role: "contador" }).firestore();
    await assertFails(setDoc(doc(contador, `gastos/${UUID_A}`), gastoCreado(UUID_A, "opInactivo", -3)));
  });

  it("tras un cambio de zona acepta la zona anterior solo para lo capturado antes del cambio", async () => {
    await sembrar(
      "usuarios/op1",
      perfilBase("op1", { zonaAsignada: OTRA_ZONA, zonaAnterior: ZONA, fechaCambioZona: ts(-1) })
    );
    await assertSucceeds(setDoc(doc(db("op1"), `gastos/${UUID_A}`), gastoCreado(UUID_A, "op1", -3, ZONA)));
    await assertFails(setDoc(doc(db("op1"), `gastos/${UUID_B}`), gastoCreado(UUID_B, "op1", 0, ZONA)));
    await assertSucceeds(setDoc(doc(db("op1"), `gastos/${UUID_B}`), gastoCreado(UUID_B, "op1", 0, OTRA_ZONA)));
  });

  it("CA3: el titular dado de baja lee sus registros (el móvil confirma lo subido), pero no los de otros", async () => {
    await sembrar(`gastos/${UUID_A}`, gastoCreado(UUID_A, "opInactivo", -3));
    await sembrar(`gastos/${UUID_B}`, gastoCreado(UUID_B, "op1", -3));
    await assertSucceeds(getDoc(doc(db("opInactivo"), `gastos/${UUID_A}`)));
    await assertFails(getDoc(doc(db("opInactivo"), `gastos/${UUID_B}`)));
  });

  it("una zona que no es ni la actual ni la anterior se rechaza", async () => {
    await sembrar(
      "usuarios/op1",
      perfilBase("op1", { zonaAsignada: OTRA_ZONA, zonaAnterior: ZONA, fechaCambioZona: ts(-1) })
    );
    await assertFails(setDoc(doc(db("op1"), `gastos/${UUID_A}`), gastoCreado(UUID_A, "op1", -3, "zona-sur")));
  });
});

// =============================================================================
describe("maquinaria (HU-09)", () => {
  it("CA1: el admin registra una unidad con proximoMantenimientoHoras = base + intervalo", async () => {
    await assertSucceeds(setDoc(doc(db("admin1"), "maquinaria/EX-01"), maquina("EX-01")));
  });

  it("el Document ID debe ser el codigoInterno", async () => {
    await assertFails(setDoc(doc(db("admin1"), "maquinaria/OTRO"), maquina("EX-01")));
  });

  it("rechaza proximoMantenimientoHoras mal calculado", async () => {
    await assertFails(
      setDoc(doc(db("admin1"), "maquinaria/EX-01"), maquina("EX-01", { proximoMantenimientoHoras: 1300 }))
    );
  });

  it("una volqueta exige placa", async () => {
    await assertFails(
      setDoc(doc(db("admin1"), "maquinaria/VOL-03"), maquina("VOL-03", { tipoEquipo: "volqueta" }))
    );
    await assertSucceeds(
      setDoc(
        doc(db("admin1"), "maquinaria/VOL-03"),
        maquina("VOL-03", { tipoEquipo: "volqueta", placa: "TBA-1234" })
      )
    );
  });

  it("una unidad nueva debe ingresar como 'operativa'", async () => {
    await assertFails(
      setDoc(doc(db("admin1"), "maquinaria/EX-01"), maquina("EX-01", { estado: "inactiva" }))
    );
  });

  it("CA3: operador, supervisor y contador no pueden crear ni modificar maquinaria", async () => {
    await assertFails(setDoc(doc(db("op1"), "maquinaria/EX-01"), maquina("EX-01")));
    await assertFails(setDoc(doc(db("sup1"), "maquinaria/EX-01"), maquina("EX-01")));
    await assertFails(setDoc(doc(db("contador1"), "maquinaria/EX-01"), maquina("EX-01")));
    await sembrar("maquinaria/EX-01", maquina("EX-01"));
    await assertFails(updateDoc(doc(db("op1"), "maquinaria/EX-01"), { estado: "inactiva" }));
  });

  it("todos los usuarios activos leen la flota (listas del móvil)", async () => {
    await sembrar("maquinaria/EX-01", maquina("EX-01"));
    await assertSucceeds(getDoc(doc(db("op1"), "maquinaria/EX-01")));
    await assertFails(getDoc(doc(anonimo(), "maquinaria/EX-01")));
  });

  it("el admin da de baja lógica, pero no cambia el codigoInterno ni borra", async () => {
    await sembrar("maquinaria/EX-01", maquina("EX-01"));
    const ref = doc(db("admin1"), "maquinaria/EX-01");
    await assertSucceeds(updateDoc(ref, { estado: "inactiva" }));
    await assertFails(updateDoc(ref, { codigoInterno: "EX-99" }));
    await assertFails(deleteDoc(ref));
  });
});

// =============================================================================
describe("mantenimientos", () => {
  const mant = (id: string): DocumentData => ({
    id,
    maquinaId: "EX-01",
    fecha: ts(0),
    costoUSD: 320.0,
    repuestos: ["filtro de aceite"],
    horometroServicio: 1250.0,
    nuevoLimite: 1500.0,
    realizadoPor: "Taller Central"
  });

  it("solo el admin registra mantenimientos", async () => {
    await assertSucceeds(setDoc(doc(db("admin1"), `mantenimientos/${UUID_A}`), mant(UUID_A)));
    await assertFails(setDoc(doc(db("op1"), `mantenimientos/${UUID_B}`), mant(UUID_B)));
  });

  it("contador lee, operador no", async () => {
    await sembrar(`mantenimientos/${UUID_A}`, mant(UUID_A));
    await assertSucceeds(getDoc(doc(db("contador1"), `mantenimientos/${UUID_A}`)));
    await assertFails(getDoc(doc(db("op1"), `mantenimientos/${UUID_A}`)));
  });
});

// =============================================================================
describe("notificaciones (HU-11)", () => {
  const notif: DocumentData = {
    tipo: "falla_critica",
    referenciaId: UUID_A,
    mensaje: "Falla crítica reportada en máquina EX-01",
    severidad: "critica",
    fecha: ts(0),
    atendida: false,
    atendidaPor: null
  };

  it("ningún cliente crea notificaciones (solo procesarJornada)", async () => {
    await assertFails(setDoc(doc(db("admin1"), `notificaciones/falla_${UUID_A}`), notif));
  });

  it("CA3: el admin marca la alerta como atendida con su UID", async () => {
    await sembrar(`notificaciones/falla_${UUID_A}`, notif);
    await assertSucceeds(
      updateDoc(doc(db("admin1"), `notificaciones/falla_${UUID_A}`), {
        atendida: true,
        atendidaPor: "admin1"
      })
    );
  });

  it("CA4: el contador lee pero no puede atender alertas", async () => {
    await sembrar(`notificaciones/falla_${UUID_A}`, notif);
    const ref = doc(db("contador1"), `notificaciones/falla_${UUID_A}`);
    await assertSucceeds(getDoc(ref));
    await assertFails(updateDoc(ref, { atendida: true, atendidaPor: "contador1" }));
  });

  it("roles de campo no leen la bandeja de alertas", async () => {
    await sembrar(`notificaciones/falla_${UUID_A}`, notif);
    await assertFails(getDoc(doc(db("op1"), `notificaciones/falla_${UUID_A}`)));
  });
});

// =============================================================================
describe("conciliaciones y consolidados", () => {
  const conciliacion = (): DocumentData => ({
    periodo: "2026-10",
    tipo: "despachos",
    registrosValidados: 98,
    eventosReales: 100,
    pReg: 98.0,
    contadorId: "contador1",
    fecha: serverTimestamp()
  });

  it("el contador registra la conciliación; el admin no", async () => {
    await assertSucceeds(setDoc(doc(db("contador1"), "conciliaciones/2026-10"), conciliacion()));
    await assertFails(
      setDoc(doc(db("admin1"), "conciliaciones/2026-11"), { ...conciliacion(), contadorId: "admin1" })
    );
  });

  it("rechaza un período con formato inválido", async () => {
    await assertFails(
      setDoc(doc(db("contador1"), "conciliaciones/x"), { ...conciliacion(), periodo: "2026-13" })
    );
  });

  const consolidado: DocumentData = {
    estado: "borrador",
    resultadoOperativo: 1500.0,
    aprobadoPor: null,
    fechaAprobacion: null
  };

  it("ningún cliente crea consolidados (solo consolidarPeriodo)", async () => {
    await assertFails(setDoc(doc(db("admin1"), "consolidados/periodo_2026_10"), consolidado));
  });

  it("solo el admin aprueba y luego queda inmutable", async () => {
    await sembrar("consolidados/periodo_2026_10", consolidado);
    const aprobacion = {
      estado: "aprobado",
      aprobadoPor: "admin1",
      fechaAprobacion: serverTimestamp()
    };
    await assertFails(
      updateDoc(doc(db("contador1"), "consolidados/periodo_2026_10"), {
        ...aprobacion,
        aprobadoPor: "contador1"
      })
    );
    const ref = doc(db("admin1"), "consolidados/periodo_2026_10");
    await assertSucceeds(updateDoc(ref, aprobacion));
    await assertFails(updateDoc(ref, { resultadoOperativo: 0 }));
  });
});

// =============================================================================
describe("catalogos y parametros", () => {
  it("el admin agrega ítems a un catálogo válido", async () => {
    await assertSucceeds(
      setDoc(doc(db("admin1"), "catalogos/materiales/items/arena-fina"), {
        id: "arena-fina",
        nombre: "Arena fina",
        activo: true
      })
    );
  });

  it("HU-18: materiales con precio por unidad y motivos con marca de falla", async () => {
    await assertSucceeds(
      setDoc(doc(db("admin1"), "catalogos/materiales/items/arena-fina"), {
        id: "arena-fina", nombre: "Arena fina", activo: true, precioM3USD: 15, precioViajeUSD: 120
      })
    );
    await assertFails(
      setDoc(doc(db("admin1"), "catalogos/materiales/items/ripio"), {
        id: "ripio", nombre: "Ripio", activo: true, precioM3USD: -1
      })
    );
    await assertSucceeds(
      setDoc(doc(db("admin1"), "catalogos/motivos/items/falla-mecanica"), {
        id: "falla-mecanica", nombre: "Falla mecánica", activo: true, esFalla: true
      })
    );
    // Los campos son propios de cada tipo de catálogo.
    await assertFails(
      setDoc(doc(db("admin1"), "catalogos/clientes/items/c1"), { id: "c1", nombre: "Cliente", activo: true, precioM3USD: 10 })
    );
    await assertFails(
      setDoc(doc(db("admin1"), "catalogos/motivos/items/otro"), { id: "otro", nombre: "Otro", activo: true, esFalla: "si" })
    );
  });

  it("rechaza tipos de catálogo no canónicos", async () => {
    await assertFails(
      setDoc(doc(db("admin1"), "catalogos/colores/items/rojo"), { id: "rojo", nombre: "Rojo", activo: true })
    );
  });

  it("el operador lee catálogos pero no los modifica", async () => {
    await sembrar("catalogos/lugares/items/frente-1", { id: "frente-1", nombre: "Frente 1", activo: true });
    await assertSucceeds(getDoc(doc(db("op1"), "catalogos/lugares/items/frente-1")));
    await assertFails(
      updateDoc(doc(db("op1"), "catalogos/lugares/items/frente-1"), { activo: false })
    );
  });

  it("prohibido borrar ítems de catálogo (baja lógica)", async () => {
    await sembrar("catalogos/lugares/items/frente-1", { id: "frente-1", nombre: "Frente 1", activo: true });
    await assertFails(deleteDoc(doc(db("admin1"), "catalogos/lugares/items/frente-1")));
  });

  it("parametros/sistema: umbral entre 0 y 1, solo admin", async () => {
    const ref = (uid: string) => doc(db(uid), "parametros/sistema");
    await assertSucceeds(
      setDoc(ref("admin1"), { umbralProximoMantenimiento: 0.9, zonaHoraria: "America/Guayaquil" })
    );
    await assertFails(
      setDoc(ref("admin1"), { umbralProximoMantenimiento: 1.5, zonaHoraria: "America/Guayaquil" })
    );
    await assertFails(
      setDoc(ref("op1"), { umbralProximoMantenimiento: 0.8, zonaHoraria: "America/Guayaquil" })
    );
    // HU-18 CA2: tolerancia opcional y positiva.
    await assertSucceeds(
      setDoc(ref("admin1"), { umbralProximoMantenimiento: 0.9, zonaHoraria: "America/Guayaquil", toleranciaHorometroHoras: 0.5 })
    );
    await assertFails(
      setDoc(ref("admin1"), { umbralProximoMantenimiento: 0.9, zonaHoraria: "America/Guayaquil", toleranciaHorometroHoras: 0 })
    );
    // HU-17 CA1: caducidad de la sesión offline, entero entre 1 y 720 h.
    const base = { umbralProximoMantenimiento: 0.9, zonaHoraria: "America/Guayaquil" };
    await assertSucceeds(setDoc(ref("admin1"), { ...base, horasCaducidadSesionOffline: 72 }));
    await assertFails(setDoc(ref("admin1"), { ...base, horasCaducidadSesionOffline: 0 }));
    await assertFails(setDoc(ref("admin1"), { ...base, horasCaducidadSesionOffline: 721 }));
    await assertFails(setDoc(ref("admin1"), { ...base, horasCaducidadSesionOffline: 72.5 }));
    await assertSucceeds(getDoc(ref("op1")));
  });

  it("solo existe el documento 'sistema' en parametros", async () => {
    await assertFails(
      setDoc(doc(db("admin1"), "parametros/otro"), {
        umbralProximoMantenimiento: 0.9,
        zonaHoraria: "America/Guayaquil"
      })
    );
  });
});

// =============================================================================
describe("auditoria y rutas no declaradas", () => {
  it("auditoria: lectura solo admin; nadie escribe desde cliente", async () => {
    await sembrar("auditoria/a1", { accion: "CREATE", coleccion: "usuarios", documentoId: "op1" });
    await assertSucceeds(getDoc(doc(db("admin1"), "auditoria/a1")));
    await assertFails(getDoc(doc(db("contador1"), "auditoria/a1")));
    await assertFails(setDoc(doc(db("admin1"), "auditoria/a2"), { accion: "UPDATE" }));
  });

  it("denegación por defecto (spike_offline de HT-06 y colecciones desconocidas)", async () => {
    await assertFails(setDoc(doc(db("op1"), `spike_offline/${UUID_A}`), { uuid: UUID_A }));
    await assertFails(setDoc(doc(db("admin1"), "otra/x"), { a: 1 }));
  });
});
