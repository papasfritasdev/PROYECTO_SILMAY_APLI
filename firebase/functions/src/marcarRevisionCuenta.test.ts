import { describe, expect, it } from "vitest";
import { BaseDatosMinima, marcarSiCorresponde, motivoRevision, PerfilCuenta } from "./marcarRevisionCuenta";

const activo: PerfilCuenta = { estado: true, zonaAsignada: "cantera-banos" };

function baseDatos(perfiles: Record<string, PerfilCuenta>) {
  const escritos: Record<string, Record<string, unknown>> = {};
  const db: BaseDatosMinima = {
    collection: (nombre) => ({
      doc: (id) => ({
        get: async () => ({ exists: nombre === "usuarios" && id in perfiles, data: () => perfiles[id] }),
        set: async (datos) => {
          escritos[`${nombre}/${id}`] = datos;
        }
      })
    })
  };
  return { db, escritos };
}

describe("motivoRevision — HU-17 / D-7", () => {
  it("cuenta activa en su zona: sin revisión", () => {
    expect(motivoRevision({ zona: "cantera-banos" }, activo)).toBeNull();
  });

  it("cuenta dada de baja, zona cambiada o usuario inexistente", () => {
    expect(motivoRevision({ zona: "cantera-banos" }, { ...activo, estado: false })).toBe("baja");
    expect(motivoRevision({ zona: "cantera-banos" }, { ...activo, zonaAsignada: "zona-norte" })).toBe("cambio-zona");
    expect(motivoRevision({ zona: "cantera-banos" }, undefined)).toBe("usuario-inexistente");
  });

  it("la baja prevalece sobre el cambio de zona", () => {
    expect(motivoRevision({ zona: "x" }, { estado: false, zonaAsignada: "y" })).toBe("baja");
  });
});

describe("marcarSiCorresponde", () => {
  it("registra la marca con ID determinista y el contexto de la cuenta", async () => {
    const { db, escritos } = baseDatos({ op1: { estado: false, zonaAsignada: "cantera-banos", fechaBaja: "T1" } });
    const motivo = await marcarSiCorresponde(
      db, "gastos", "g-1", { userId: "op1", zona: "cantera-banos", createdAtClient: "T0" }, "AHORA"
    );
    expect(motivo).toBe("baja");
    expect(escritos["revisionesCuenta/gastos_g-1"]).toMatchObject({
      coleccion: "gastos",
      registroId: "g-1",
      userId: "op1",
      motivo: "baja",
      fechaBaja: "T1",
      createdAtClient: "T0",
      estado: "pendiente",
      marcadoEn: "AHORA"
    });
  });

  it("no escribe nada para una cuenta vigente ni sin userId", async () => {
    const { db, escritos } = baseDatos({ op1: activo });
    expect(await marcarSiCorresponde(db, "despachos", "d-1", { userId: "op1", zona: "cantera-banos" }, null)).toBeNull();
    expect(await marcarSiCorresponde(db, "despachos", "d-2", { zona: "cantera-banos" }, null)).toBeNull();
    expect(Object.keys(escritos)).toHaveLength(0);
  });
});
