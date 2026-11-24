/**
 * Siembra inicial de catálogos maestros y parámetros del Sistema SILMAY (HT-05, Sprint 2).
 * Fuentes: docs/firebase-schema.md §2.10–2.11, docs/specs/sprint-03-specs.md (HU-03),
 *          docs/business-formulas.md §1.
 *
 * Idempotente: usa `doc(id).create()`; los documentos existentes NO se sobrescriben,
 * preservando las bajas lógicas o ediciones que el Administrador haya hecho desde la web.
 *
 * Uso:
 *   Emulador local: npm run sembrar-catalogos:local   (incluye datos de ejemplo)
 *   Nube:           npm run sembrar-catalogos:prod    (solo catálogos canónicos)
 */
import { getApps, initializeApp } from 'firebase-admin/app';
import { DocumentReference, getFirestore } from 'firebase-admin/firestore';

type TipoCatalogo = 'materiales' | 'clientes' | 'lugares' | 'rubros' | 'motivos';

interface ItemCatalogo {
  id: string;
  nombre: string;
  activo: boolean;
  /** Solo `motivos` (HU-18): la condición de falla la decide el catálogo, no el operador. */
  esFalla?: boolean;
  /** Solo `materiales` (HU-18 CA5): precio de venta por unidad en USD. */
  precioM3USD?: number | null;
  precioViajeUSD?: number | null;
}

/** Código gRPC ALREADY_EXISTS devuelto por create() sobre un documento existente. */
const GRPC_ALREADY_EXISTS = 6;

export function slug(nombre: string): string {
  return nombre
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .toLowerCase()
    .trim()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '');
}

function items(nombres: string[]): ItemCatalogo[] {
  return nombres.map((nombre) => ({ id: slug(nombre), nombre, activo: true }));
}

/** Catálogos canónicos definidos en la documentación del proyecto. */
const CATALOGOS_CANONICOS: Record<'materiales' | 'rubros' | 'motivos', ItemCatalogo[]> = {
  // HU-03 CA1
  materiales: items(['Arena normal', 'Arena fina', 'Piedra', 'Ripio']),
  // firebase-schema §2.4 (enum gastos.rubro)
  rubros: items(['Combustible', 'Viáticos', 'Repuestos', 'Otros']),
  // business-formulas §1.1, firebase-schema §2.2 y HU-05 CA1 (deducciones.esFalla)
  motivos: [
    ...items(['Almuerzo', 'Traslado', 'Clima', 'Otro']).map((m) => ({ ...m, esFalla: false })),
    ...items(['Falla mecánica', 'Falla hidráulica', 'Neumáticos']).map((m) => ({ ...m, esFalla: true }))
  ]
};

/**
 * Precios de EJEMPLO solo para el emulador (HU-18 CA5). Los precios reales los define la
 * administración de SILMAY; sin precio, la app bloquea el despacho con MSG-21.
 */
const PRECIOS_DEMO: Record<string, { precioM3USD: number; precioViajeUSD: number }> = {
  'arena-normal': { precioM3USD: 12, precioViajeUSD: 96 },
  'arena-fina': { precioM3USD: 15, precioViajeUSD: 120 },
  piedra: { precioM3USD: 18, precioViajeUSD: 144 },
  ripio: { precioM3USD: 10, precioViajeUSD: 80 }
};

/**
 * Datos de EJEMPLO solo para el emulador: la documentación no define los frentes ni
 * clientes reales. Reemplazar por los datos oficiales de SILMAY antes del piloto.
 */
const CATALOGOS_DEMO: Record<'clientes' | 'lugares', ItemCatalogo[]> = {
  lugares: items(['Frente 1', 'Frente 2', 'Rio Pastaza']),
  clientes: items(['Cliente Contado', 'Constructora Demo'])
};

const PARAMETROS_SISTEMA = {
  umbralProximoMantenimiento: 0.9,
  zonaHoraria: 'America/Guayaquil',
  // HU-18 CA2: margen Δ horómetro vs horas brutas.
  toleranciaHorometroHoras: 1,
  // HU-17 CA1 (D-5): horas sin validar con el servidor antes de bloquear la captura.
  horasCaducidadSesionOffline: 72
};

function esYaExistente(error: unknown): boolean {
  return (
    typeof error === 'object' &&
    error !== null &&
    'code' in error &&
    (error as { code: unknown }).code === GRPC_ALREADY_EXISTS
  );
}

async function crearSiNoExiste(ref: DocumentReference, data: object): Promise<boolean> {
  try {
    await ref.create(data);
    return true;
  } catch (error: unknown) {
    if (esYaExistente(error)) return false;
    throw error;
  }
}

async function main(): Promise<void> {
  const isLocal = process.argv.includes('--local') || !process.env.GOOGLE_APPLICATION_CREDENTIALS;

  if (isLocal) {
    process.env.FIRESTORE_EMULATOR_HOST = process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8080';
    console.log(` Conectando a Firestore Emulator: ${process.env.FIRESTORE_EMULATOR_HOST}`);
  } else {
    console.log(' Conectando a Firebase Cloud...');
  }

  if (getApps().length === 0) {
    initializeApp({ projectId: process.env.FIREBASE_PROJECT_ID || 'silmay-dev' });
  }
  const db = getFirestore();

  const catalogos: Partial<Record<TipoCatalogo, ItemCatalogo[]>> = {
    ...CATALOGOS_CANONICOS,
    ...(isLocal ? CATALOGOS_DEMO : {})
  };
  if (isLocal) {
    catalogos.materiales = CATALOGOS_CANONICOS.materiales.map((m) => ({ ...m, ...PRECIOS_DEMO[m.id] }));
  }

  let creados = 0;
  let existentes = 0;

  for (const [tipo, lista] of Object.entries(catalogos)) {
    for (const item of lista ?? []) {
      const ref = db.collection('catalogos').doc(tipo).collection('items').doc(item.id);
      if (await crearSiNoExiste(ref, item)) {
        creados++;
      } else {
        existentes++;
      }
    }
    console.log(`   catalogos/${tipo}/items: ${(lista ?? []).length} ítems verificados`);
  }

  const paramRef = db.collection('parametros').doc('sistema');
  if (await crearSiNoExiste(paramRef, PARAMETROS_SISTEMA)) {
    creados++;
  } else {
    existentes++;
  }
  console.log('   parametros/sistema verificado');

  console.log(`\n Siembra completada: ${creados} creados, ${existentes} ya existían (sin cambios).`);
}

main().catch((error: unknown) => {
  console.error('\n❌ Error al sembrar catálogos:', error);
  process.exit(1);
});
