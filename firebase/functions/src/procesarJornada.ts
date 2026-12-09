import * as functions from "firebase-functions";
import * as admin from "firebase-admin";
import { FieldValue } from "firebase-admin/firestore";

/**
 * Cloud Function: procesarJornada (HT-09 parcial, RF-20, RNF-11). Región southamerica-east1.
 *
 * Al cerrarse una jornada (`estado == 'cerrada'`, `procesada == false`):
 *  1. Recalcula en el servidor horas brutas, restadas, efectivas y Δ horómetro con las
 *     fórmulas oficiales (docs/business-formulas.md §1) y el mismo redondeo que el móvil.
 *     Los valores del cliente no se sobrescriben: el recálculo y los motivos de revisión
 *     quedan en `validacionServidor` para auditoría (control sistémico, HU-18).
 *  2. En una transacción suma el Δ horómetro recalculado al `horometroActual` de la máquina
 *     y marca la jornada `procesada: true`. Si el Δ supera las horas brutas + tolerancia
 *     (DEF-02), solo se acumula ese tope y el exceso queda retenido (`deltaRetenido`)
 *     hasta que un supervisor lo revise: un horómetro inflado no altera el oficial. La jornada se relee dentro de la transacción,
 *     así una reentrega del evento nunca acumula dos veces (idempotencia).
 *  3. DEF-03: una hora de inicio o salida posterior al momento en que el servidor recibió
 *     la escritura (`createTime`/`updateTime` del documento) solo puede venir de un reloj
 *     adelantado: se marca `hora-futura` y el tope de acumulación usa la hora de recepción.
 *
 * Diferido al Sprint 5 (HU-10/HU-11): notificaciones de falla crítica y de mantenimiento
 * y el cambio de `maquinaria.estado`.
 */

export const REGION = "southamerica-east1";

/** Diferencia admisible entre el cálculo del cliente y el del servidor (1 decimal). */
export const TOLERANCIA = 0.05;
const EPSILON = 1e-9;
const MS_POR_HORA = 3_600_000;

export type MotivoRevision =
  | "datos-incompletos"
  | "salida-no-posterior"
  | "horometro-final-no-mayor"
  | "deduccion-invalida"
  | "restadas-superan-brutas"
  | "horas-brutas-difieren"
  | "horas-restadas-difieren"
  | "horas-efectivas-difieren"
  | "delta-horometro-difiere"
  | "maquina-inexistente"
  | "horometro-inicial-difiere-de-maquina"
  // HU-18: control sistémico (mismos códigos que MotivoRevision del móvil)
  | "delta-supera-jornada"
  | "delta-inferior-a-horas-efectivas"
  | "reloj-sospechoso"
  | "horometro-ajustado"
  // DEF-03: sello de hora posterior a la recepción en el servidor.
  | "hora-futura";

/** Margen para la deriva normal del reloj antes de considerar una hora "futura" (DEF-03). */
export const MARGEN_HORA_FUTURA_MS = 5 * 60_000;

/** Tolerancia por defecto Δ horómetro vs horas (HU-18 CA2), en horas. */
export const TOLERANCIA_HOROMETRO_POR_DEFECTO = 1.0;

/** Datos del cierre tal como los escribió el móvil (tipos sin garantizar). */
export interface DatosCierre {
  horaInicioMs: number | null;
  horaSalidaMs: number | null;
  horometroInicial: number | null;
  horometroFinal: number | null;
  deducciones: unknown;
  horasBrutas: unknown;
  horasRestadas: unknown;
  horasEfectivas: unknown;
  deltaHorometro: unknown;
  /** Algún sello de hora (apertura o cierre) se tomó con el reloj alterado (HU-18 CA3). */
  relojSospechoso: boolean;
  /** El operador declaró un horómetro inicial distinto al de referencia (HU-18 CA1). */
  horometroAjustado: boolean;
  /** Hora del servidor al crear el documento (`createTime`), si se conoce (DEF-03). */
  recibidaAperturaMs?: number | null;
  /** Hora del servidor de la última escritura, la del cierre (`updateTime`) (DEF-03). */
  recibidoCierreMs?: number | null;
}

export interface ValidacionServidor {
  coherente: boolean;
  motivos: MotivoRevision[];
  horasBrutas: number | null;
  horasRestadas: number | null;
  horasEfectivas: number | null;
  deltaHorometro: number | null;
  horometroMaquinaAntes: number | null;
  horometroMaquinaDespues: number | null;
  /** Horas sumadas al horómetro de la máquina (DEF-02). */
  deltaAcumulado: number;
  /** Exceso del Δ sobre brutas + tolerancia, pendiente de revisión (DEF-02). */
  deltaRetenido: number;
}

export interface PlanProcesamiento {
  validacion: ValidacionServidor;
  /** Nuevo `horometroActual` de la máquina; `null` si no se acumula nada. */
  horometroMaquinaNuevo: number | null;
}

/**
 * Redondeo a 1 decimal idéntico a `kotlin.math.round(x * 10) / 10` del móvil, que
 * redondea los empates al par (half-even). Con `Math.round` (half-up) un cierre de
 * exactamente 7 h 15 min daría 7,3 en el servidor y 7,2 en el móvil.
 */
export function redondear1(valor: number): number {
  const x = valor * 10;
  const piso = Math.floor(x);
  const fraccion = x - piso;
  let entero: number;
  if (fraccion > 0.5) entero = piso + 1;
  else if (fraccion < 0.5) entero = piso;
  else entero = piso % 2 === 0 ? piso : piso + 1;
  return entero / 10 + 0; // + 0 normaliza -0
}

function numero(valor: unknown): number | null {
  return typeof valor === "number" && Number.isFinite(valor) ? valor : null;
}

function difiere(cliente: unknown, servidor: number): boolean {
  const c = numero(cliente);
  return c === null || Math.abs(c - servidor) > TOLERANCIA + EPSILON;
}

/** Recalcula el cierre y decide la acumulación de horómetro (función pura). */
export function planificarProcesamiento(
  cierre: DatosCierre,
  horometroMaquina: number | null,
  toleranciaHoras: number = TOLERANCIA_HOROMETRO_POR_DEFECTO
): PlanProcesamiento {
  const motivos: MotivoRevision[] = [];
  const { horaInicioMs, horaSalidaMs, horometroInicial, horometroFinal } = cierre;

  if (horaInicioMs === null || horaSalidaMs === null || horometroInicial === null || horometroFinal === null) {
    motivos.push("datos-incompletos");
    return {
      validacion: {
        coherente: false,
        motivos,
        horasBrutas: null,
        horasRestadas: null,
        horasEfectivas: null,
        deltaHorometro: null,
        horometroMaquinaAntes: horometroMaquina,
        horometroMaquinaDespues: horometroMaquina,
        deltaAcumulado: 0,
        deltaRetenido: 0
      },
      horometroMaquinaNuevo: null
    };
  }

  // Fórmulas oficiales (business-formulas §1.1) con las mismas reglas de validación (§1.2).
  if (horaSalidaMs <= horaInicioMs) motivos.push("salida-no-posterior");
  if (horometroFinal <= horometroInicial) motivos.push("horometro-final-no-mayor");

  const deducciones = Array.isArray(cierre.deducciones) ? cierre.deducciones : [];
  if (!Array.isArray(cierre.deducciones)) motivos.push("deduccion-invalida");
  let sumaRestadas = 0;
  for (const d of deducciones) {
    const duracion = numero((d as { duracionHoras?: unknown } | null)?.duracionHoras);
    if (duracion === null || duracion <= 0) {
      if (!motivos.includes("deduccion-invalida")) motivos.push("deduccion-invalida");
      continue;
    }
    sumaRestadas += duracion;
  }

  const horasBrutas = redondear1((horaSalidaMs - horaInicioMs) / MS_POR_HORA);
  const horasRestadas = redondear1(sumaRestadas);
  const horasEfectivas = redondear1(horasBrutas - horasRestadas);
  const deltaHorometro = redondear1(horometroFinal - horometroInicial);

  if (deducciones.length > 0 && horasRestadas >= horasBrutas) motivos.push("restadas-superan-brutas");
  if (difiere(cierre.horasBrutas, horasBrutas)) motivos.push("horas-brutas-difieren");
  if (difiere(cierre.horasRestadas, horasRestadas)) motivos.push("horas-restadas-difieren");
  if (difiere(cierre.horasEfectivas, horasEfectivas)) motivos.push("horas-efectivas-difieren");
  if (difiere(cierre.deltaHorometro, deltaHorometro)) motivos.push("delta-horometro-difiere");

  // HU-18 CA2: el motor puede estar encendido en algunas pausas (traslado) y apagado en
  // otras, así que el Δ debe quedar entre las horas efectivas y las brutas (± tolerancia).
  if (deltaHorometro > horasBrutas + toleranciaHoras + EPSILON) motivos.push("delta-supera-jornada");
  if (deltaHorometro < horasEfectivas - toleranciaHoras - EPSILON) motivos.push("delta-inferior-a-horas-efectivas");
  if (cierre.relojSospechoso) motivos.push("reloj-sospechoso");
  if (cierre.horometroAjustado) motivos.push("horometro-ajustado");

  // DEF-03: un sello posterior a su recepción en el servidor viene de un reloj adelantado.
  const recibidaApertura = cierre.recibidaAperturaMs ?? null;
  const recibidoCierre = cierre.recibidoCierreMs ?? null;
  const salidaFutura = recibidoCierre !== null && horaSalidaMs > recibidoCierre + MARGEN_HORA_FUTURA_MS;
  const inicioFuturo = recibidaApertura !== null && horaInicioMs > recibidaApertura + MARGEN_HORA_FUTURA_MS;
  if (salidaFutura || inicioFuturo) motivos.push("hora-futura");
  // El tope de acumulación se calcula hasta la recepción: el adelanto no agranda el tope.
  const horasVerificables = salidaFutura
    ? Math.max(0, redondear1((recibidoCierre - horaInicioMs) / MS_POR_HORA))
    : horasBrutas;

  // DEF-02: el desgaste acumulable nunca supera el tiempo transcurrido (+ tolerancia).
  const deltaAcumulable = deltaHorometro > 0
    ? Math.min(deltaHorometro, redondear1(horasVerificables + toleranciaHoras))
    : 0;
  const deltaAcumulado = horasBrutas > 0 ? redondear1(deltaAcumulable) : 0;
  const deltaRetenido = redondear1(Math.max(0, deltaHorometro) - deltaAcumulado);

  let horometroMaquinaNuevo: number | null = null;
  if (horometroMaquina === null) {
    motivos.push("maquina-inexistente");
  } else {
    if (Math.abs(horometroInicial - horometroMaquina) > TOLERANCIA + EPSILON) {
      motivos.push("horometro-inicial-difiere-de-maquina");
    }
    // Se acumula el Δ recalculado (nunca el valor enviado por el cliente) sobre el horómetro
    // de la máquina, no sobre el inicial declarado: un salto declarado al abrir no se suma.
    if (deltaAcumulado > 0) horometroMaquinaNuevo = redondear1(horometroMaquina + deltaAcumulado);
  }

  return {
    validacion: {
      coherente: motivos.length === 0,
      motivos,
      horasBrutas,
      horasRestadas,
      horasEfectivas,
      deltaHorometro,
      horometroMaquinaAntes: horometroMaquina,
      horometroMaquinaDespues: horometroMaquinaNuevo ?? horometroMaquina,
      deltaAcumulado: horometroMaquinaNuevo === null ? 0 : deltaAcumulado,
      deltaRetenido: horometroMaquinaNuevo === null ? 0 : deltaRetenido
    },
    horometroMaquinaNuevo
  };
}

/** Guardia de idempotencia (sync-protocol §4): solo jornadas cerradas aún no procesadas. */
export function debeProcesarse(datos: admin.firestore.DocumentData | undefined): boolean {
  return datos?.estado === "cerrada" && datos?.procesada === false;
}

/**
 * Timestamp de Firestore → milisegundos. Se detecta por su interfaz (`toMillis`) y no con
 * `instanceof admin.firestore.Timestamp`: en el runtime del emulador de Functions ese
 * espacio de nombres llega como proxy sin `Timestamp` (mismo problema que FieldValue en
 * el Sprint 2), y la función fallaba con "Right-hand side of 'instanceof' is not an object".
 */
export function milisegundos(valor: unknown): number | null {
  const conMillis = valor as { toMillis?: unknown } | null;
  if (conMillis !== null && typeof conMillis === "object" && typeof conMillis.toMillis === "function") {
    const ms = (conMillis as { toMillis(): unknown }).toMillis();
    return numero(ms);
  }
  return numero(valor);
}

export function extraerCierre(datos: admin.firestore.DocumentData): DatosCierre {
  return {
    horaInicioMs: milisegundos(datos.horaInicio),
    horaSalidaMs: milisegundos(datos.horaSalida),
    horometroInicial: numero(datos.horometroInicial),
    horometroFinal: numero(datos.horometroFinal),
    deducciones: datos.deducciones,
    horasBrutas: datos.horasBrutas,
    horasRestadas: datos.horasRestadas,
    horasEfectivas: datos.horasEfectivas,
    deltaHorometro: datos.deltaHorometro,
    relojSospechoso: datos.controlTiempo?.sospechoso === true ||
      datos.controlTiempoCierre?.sospechoso === true ||
      // DEF-03: abierta con la hora del servidor y cerrada sin ella (reinicio sin red).
      (datos.controlTiempo?.fuente === "servidor" && datos.controlTiempoCierre?.fuente === "dispositivo"),
    horometroAjustado: datos.horometroAjustado === true
  };
}

/** Tolerancia de `parametros/sistema` (opcional; por defecto 1 h). */
export function toleranciaDe(parametros: admin.firestore.DocumentData | undefined): number {
  const valor = numero(parametros?.toleranciaHorometroHoras);
  return valor !== null && valor > 0 ? valor : TOLERANCIA_HOROMETRO_POR_DEFECTO;
}

/** Lógica del trigger, separada para probarla contra el emulador sin el envoltorio. */
export async function procesarCierre(
  db: admin.firestore.Firestore,
  jornadaRef: admin.firestore.DocumentReference
): Promise<boolean> {
  return db.runTransaction(async (tx) => {
    const jornada = await tx.get(jornadaRef);
    const datos = jornada.data();
    if (!jornada.exists || !datos || !debeProcesarse(datos)) return false;

    const maquinaId = typeof datos.maquinaId === "string" ? datos.maquinaId.trim() : "";
    const maquinaRef = maquinaId ? db.collection("maquinaria").doc(maquinaId) : null;
    const maquina = maquinaRef ? await tx.get(maquinaRef) : null;
    const parametros = await tx.get(db.collection("parametros").doc("sistema"));
    const horometroMaquina = maquina?.exists
      ? numero(maquina.get("horometroActual")) ?? numero(maquina.get("horometroBase")) ?? 0
      : null;

    const cierre: DatosCierre = {
      ...extraerCierre(datos),
      recibidaAperturaMs: milisegundos(jornada.createTime),
      recibidoCierreMs: milisegundos(jornada.updateTime)
    };
    const plan = planificarProcesamiento(cierre, horometroMaquina, toleranciaDe(parametros.data()));

    tx.update(jornadaRef, {
      procesada: true,
      procesadaEn: FieldValue.serverTimestamp(),
      validacionServidor: plan.validacion
    });
    if (maquinaRef && plan.horometroMaquinaNuevo !== null) {
      tx.update(maquinaRef, { horometroActual: plan.horometroMaquinaNuevo });
    }
    return true;
  });
}

// failurePolicy: un error transitorio (contención, red) reintenta el evento en lugar de
// dejar la jornada sin procesar para siempre; es seguro porque la función es idempotente.
export const procesarJornada = functions
  .region(REGION)
  .runWith({ failurePolicy: true })
  .firestore.document("jornadas/{jornadaId}")
  .onWrite(async (change) => {
    // Filtro rápido sin transacción; la guardia definitiva se evalúa dentro de ella.
    if (!change.after.exists || !debeProcesarse(change.after.data())) return null;
    await procesarCierre(admin.firestore(), change.after.ref);
    return null;
  });
