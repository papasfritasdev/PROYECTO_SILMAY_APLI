# Informe de Relevo Técnico — Sprint 4: Control sistémico, rendición de cuentas y sincronización en segundo plano

> **Documento vivo:** se actualiza al cerrar cada fase. Estado actual: **Fase 1 de 9 completada.**

- **Período:** 11/12/2026 – 24/12/2026 (trabajo iniciado el 24/11/2026)
- **Desarrollador responsable:** Alejandro (`AlejandroR9AlphaCore`) con Claude Code; revisión y merge: Bryan (`papasfritasdev`)
- **Asistente IA utilizado:** Claude Code (Opus 5.5)
- **Puntos:** 42 comprometidos (sobre una capacidad de ~25, aceptado por el usuario). Fuente: `docs/sprints-handover/revision-sprint-03.md` §10.
- **Puntos completados:** 5 / 42

---

## 1. Historias implementadas y estado

| Fase | ID | Título | Pts | Estado | Rama |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | HT-13 | Sincronización en segundo plano + detección de updates rechazados | 5 | ✅ Completada | `feature/sp4-sync-segundo-plano` |
| 2 | HU-20a | Sistema de diseño móvil | — | Pendiente | `feature/sp4-sistema-diseno` |
| 3 | HT-09 (parcial) | `procesarJornada`: recálculo y horómetro | 3 | Pendiente | `feature/sp4-procesar-jornada` |
| 4 | HU-18 | Control sistémico de la captura | 13 | Pendiente | `feature/sp4-control-sistemico` |
| 5 | HU-06 | Gastos diarios | 3 | Pendiente | `feature/sp4-gastos` |
| 6 | HU-19 | Cierre de caja diario | 5 | Pendiente | `feature/sp4-cierre-caja` |
| 7 | HU-17 | Sesión offline segura | 5 | Pendiente | `feature/sp4-sesion-segura` |
| 8 | HU-20b | Rediseño de móvil y web | 8 | Pendiente | `feature/sp4-rediseno-ux` |
| 9 | — | Auditoría total del sprint | — | Pendiente | — |

**Diferido al Sprint 5:**
- HU-10 y HU-11.
- Las alertas de HT-09.
- El GPS de HU-05.
- El modo "Cabina".
- La deuda HT-14 no imprescindible: JaCoCo y `test:rules` en el CI, el refactor de `GuardarRegistroOperativoUseCase`, el doble `collect` de `SesionViewModel`, el código muerto y las correcciones al handover del Sprint 3.

---

## 2. Mapa de archivos clave

### Fase 1: HT-13
- **Dominio (Kotlin puro):**
  - `domain/model/MetadatosControl.kt`: nuevo campo de control `revisionCliente` (`REVISION_INICIAL = 1`).
  - `domain/model/Jornada.kt`: campo `revisionCliente`.
  - `domain/usecase/CerrarJornadaUseCase.kt`: el cierre escribe revisión + 1.
  - `domain/sync/ResolucionPendiente.kt`: resuelve por existencia **y** por revisión (servidor < escrita ⇒ rechazado).
  - `domain/model/RegistroRechazado.kt`: registro rechazado visible para el usuario (HU-08 CA3).
  - `domain/repository/SincronizacionRepository.kt`: `observarRechazados(userId)`.
- **Datos:**
  - `data/sync/BitacoraPendientes.kt`: los pendientes guardan su revisión (lee también el formato de 3 campos del Sprint 3). Nuevo `marcarRechazado` (atómico) y lista de rechazados.
  - `data/sync/ConciliadorSincronizacion.kt`: compara revisiones, audita `UPDATE`/`CREATE` según corresponda, usa un `Mutex` contra conciliaciones simultáneas y toma la lista de pendientes **antes** de esperar la cola.
  - `data/sync/EjecutorSincronizacion.kt`: lógica del worker (rondas, límite de 4 min por ronda, reintento).
  - `data/sync/SincronizacionWorker.kt`: `@HiltWorker`.
  - `data/sync/ProgramadorSincronizacion.kt`: trabajo único `silmay-sync-inmediata` (KEEP) y periódico `silmay-sync-periodica` (15 min), ambos con red y backoff exponencial desde 30 s.
  - `data/repository/FirestoreRegistroOperativoRepository.kt`: escribe `revisionCliente`, registra la revisión y programa el worker tras cada guardado.
  - `data/repository/JornadaRepositoryImpl.kt`: persiste y lee `revisionCliente`.
- **Infraestructura:**
  - `SilmayApp.kt`: `Configuration.Provider` con `HiltWorkerFactory`; programa el trabajo periódico al arrancar.
  - `AndroidManifest.xml`: se retira el `WorkManagerInitializer` por defecto.
  - `di/SyncModule.kt`: provee el programador y el ejecutor.
  - Dependencias: `work-runtime-ktx` 2.10.5, `androidx.hilt:hilt-work`/`hilt-compiler` 1.2.0 y `work-testing` (androidTest).
- **Backend:** `firebase/firestore.rules`: `revisionCliente` obligatorio (`== 1` al crear jornadas, despachos y gastos; `== existente + 1` en updates de jornada; documentos previos sin el campo equivalen a 1).
- **Docs:** `firebase-schema.md` §1, `sync-protocol.md` §3.6–3.7 y ADR-0004 en `architecture.md`.

---

## 3. Contratos de datos y esquema Firestore

- **Nuevo campo de control `revisionCliente` (integer) en `jornadas`, `despachos` y `gastos`:**
  - Al crear vale 1.
  - Cada actualización desde el móvil suma exactamente 1.
  - Cloud Functions no lo modifica, y la validación contable no lo toca.
- **Compatibilidad:** los documentos del Sprint 3 sin el campo se tratan como revisión 1, tanto en las reglas como en el cliente.

---

## 4. Auditoría de calidad y DoD (por fase)

### Fase 1 (24/11/2026)

| Verificación | Resultado |
| :--- | :--- |
| Android unit (`testDebugUnitTest`) | **154/154** (134 previas + 20 nuevas) |
| Cobertura del dominio (JaCoCo, init-script local; Kover no mide con AGP 9) | model 96 %, usecase 98 %, sync 100 %, repository 88 % de líneas: **≈97 %** |
| Instrumentadas en AVD Pixel_7 + emuladores (`ColaSincronizacionEmuladorTest`) | **4/4**: las 2 del Sprint 2 y 2 nuevas. El worker sincroniza y concilia "con la app cerrada" (instancia nueva de Firestore); un **cierre de jornada rechazado** se detecta como `update`, se audita y queda como Rechazado, mientras el servidor conserva la jornada abierta en revisión 1. |
| Prueba de humo de la app real en el AVD | Arranca sin errores; el `SincronizacionWorker` periódico, creado por Hilt, terminó con `Worker result SUCCESS`. |
| Reglas (`npm run test:rules`) | **78/78** (73 + 5 de revisión) |
| Functions unit / integración | **35/35** / **13/13** |
| `assembleDebug` y `assembleDebugAndroidTest` | OK |
| Dominio sin Android/Firebase | OK (sin imports nuevos) |

**Revisión de código de la fase (errores encontrados y corregidos antes del commit):**
1. Una primera versión releía la bitácora **después** de `waitForPendingWrites()`. Así habría leído del servidor escrituras aún no enviadas y las habría marcado como rechazadas. Se corrigió y hay una prueba que lo cubre.
2. La prueba de esa corrección estaba mal construida (el `verify` de mockk re-stubeaba la cadena). Se rehízo con una aserción que fallaría con el código anterior.

**Limitaciones conocidas:**
- **Ventana mínima de la política KEEP:** una escritura hecha justo después de la última comprobación del worker queda para el periódico (≤ 15 min) o para el conciliador en primer plano.
- **La lista de Rechazados crece sin límite.** La purga se definirá con la pantalla "Mis registros" (Fase 8).
- **Cuenta desactivada:** sus lecturas son denegadas y hoy se interpretan como rechazos (comportamiento heredado). Se resuelve en HU-17 (Fase 7), con la política de bajas.

---

## 5. Puntos de integración y advertencias

- Toda escritura nueva del móvil debe pasar `MetadatosControl.revisionCliente`: 1 para altas, revisión actual + 1 para updates. Si no, las reglas la rechazan.
- Las pruebas de reglas usan `control()` con `revisionCliente: 1`. Los updates de jornada en las pruebas deben usar la revisión 2.
- Las pruebas instrumentadas que construyan `FirestoreRegistroOperativoRepository` deben pasar un `ProgramadorSincronizacion` falso, para no encolar WorkManager.

---

## Protocolo de relevo humano (walkthrough)

Se completa en la Fase 9.
