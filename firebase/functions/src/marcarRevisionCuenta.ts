import * as functions from "firebase-functions";
import * as admin from "firebase-admin";
// En el runtime del emulador `admin.firestore.FieldValue` es undefined (ver procesarJornada).
import { FieldValue } from "firebase-admin/firestore";
import { REGION } from "./procesarJornada";

/**
 * HU-17 / D-7: marcado para revisión de lo que sube una cuenta dada de baja o con la zona
 * cambiada. Las reglas aceptan esos registros si se capturaron antes de la baja o del
 * cambio de zona; esta función deja constancia en `revisionesCuenta` para el contador.
 *
 * No modifica el registro: si lo hiciera, un reintento idempotente del móvil (mismo `set()`)
 * dejaría de coincidir con el documento y se rechazaría como si fuera una alteración.
 */
export const COLECCION_REVISIONES = "revisionesCuenta";
export const COLECCIONES_CAPTURA = ["jornadas", "despachos", "gastos", "cierresCaja"] as const;
export type ColeccionCaptura = (typeof COLECCIONES_CAPTURA)[number];

export type MotivoRevisionCuenta = "baja" | "cambio-zona" | "usuario-inexistente";

export interface RegistroCapturado {
  userId?: unknown;
  zona?: unknown;
  createdAtClient?: unknown;
}

export interface PerfilCuenta {
  estado?: unknown;
  zonaAsignada?: unknown;
  fechaBaja?: unknown;
  zonaAnterior?: unknown;
  fechaCambioZona?: unknown;
}

/** Decide si el registro necesita revisión por el estado de la cuenta al llegar al servidor. */
export function motivoRevision(registro: RegistroCapturado, perfil: PerfilCuenta | undefined): MotivoRevisionCuenta | null {
  if (!perfil) return "usuario-inexistente";
  if (perfil.estado !== true) return "baja";
  if (registro.zona !== perfil.zonaAsignada) return "cambio-zona";
  return null;
}

/** Mínimo de Firestore que usa [marcarSiCorresponde]; permite probarla sin emulador. */
export interface BaseDatosMinima {
  collection(nombre: string): {
    doc(id: string): {
      get(): Promise<{ exists: boolean; data(): PerfilCuenta | undefined }>;
      set(datos: Record<string, unknown>): Promise<unknown>;
    };
  };
}

export async function marcarSiCorresponde(
  db: BaseDatosMinima,
  coleccion: ColeccionCaptura,
  registroId: string,
  registro: RegistroCapturado,
  marcaServidor: unknown
): Promise<MotivoRevisionCuenta | null> {
  if (typeof registro.userId !== "string" || registro.userId.length === 0) return null;
  const perfilSnap = await db.collection("usuarios").doc(registro.userId).get();
  const perfil = perfilSnap.exists ? perfilSnap.data() : undefined;
  const motivo = motivoRevision(registro, perfil);
  if (!motivo) return null;
  // ID determinista: un reintento del disparador no duplica la marca.
  await db.collection(COLECCION_REVISIONES).doc(`${coleccion}_${registroId}`).set({
    coleccion,
    registroId,
    userId: registro.userId,
    zona: registro.zona ?? null,
    createdAtClient: registro.createdAtClient ?? null,
    motivo,
    fechaBaja: perfil?.fechaBaja ?? null,
    zonaAsignada: perfil?.zonaAsignada ?? null,
    fechaCambioZona: perfil?.fechaCambioZona ?? null,
    estado: "pendiente",
    marcadoEn: marcaServidor
  });
  return motivo;
}

function disparador(coleccion: ColeccionCaptura) {
  return functions
    .region(REGION)
    .runWith({ failurePolicy: true })
    .firestore.document(`${coleccion}/{registroId}`)
    .onCreate(async (snap, contexto) => {
      await marcarSiCorresponde(
        admin.firestore() as unknown as BaseDatosMinima,
        coleccion,
        contexto.params.registroId as string,
        snap.data() as RegistroCapturado,
        FieldValue.serverTimestamp()
      );
      return null;
    });
}

export const marcarRevisionJornada = disparador("jornadas");
export const marcarRevisionDespacho = disparador("despachos");
export const marcarRevisionGasto = disparador("gastos");
export const marcarRevisionCierreCaja = disparador("cierresCaja");
