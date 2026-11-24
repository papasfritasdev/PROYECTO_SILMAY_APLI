# Revisión técnica del Sprint 3 y diagnóstico previo al Sprint 4

- **Fecha:** 23/11/2026
- **Rama revisada:** `feature/sp4-base` (= `develop` @ `aa1f890`, marca `sprint-3-base`)
- **Alcance:** HU-07, HU-03, HU-04, HU-08 (sobre HT-05/HT-07) + 5 observaciones del revisor académico
- **Modo:** solo lectura. No se modificó código ni se hicieron commits; este archivo es el único creado.
- **Convención de rutas:** `A/` = `android/app/src/main/java/ec/silmay/app/`.
- **Nota sobre las fuentes:** el SRS v2.0, las Historias de Usuario v2.0 y el Diseño Arquitectónico v2.0 **no están en el repositorio**; se usaron sus derivados en `docs/` (`specs/`, `architecture.md` con ADR-0001..0010, `messages-catalog.md`, `business-formulas.md`, `sync-protocol.md`, `firebase-schema.md`).

---

## 1. Resumen ejecutivo

El Sprint 3 entrega un flujo de captura offline que funciona: apertura y cierre de jornada, despacho, contador de pendientes y bloqueo del cierre de sesión. Las 134 pruebas de Android pasan, igual que las 35 de Functions, las 73 de reglas y las 110 de web. El dominio es Kotlin puro y no hay secretos en git, ni en el historial.

El handover sobrestima el estado. Las discrepancias más graves son:

1. **Kover es un falso verde.** `koverVerify` pasa porque mide **0 de 0 líneas** (`android/app/build/reports/kover/report.xml`). Con AGP 9.2.1, Kover 0.8.3 no detecta las variantes de Android, así que no existe `koverXmlReportDebug`. El handover dice "Kover 0.9.1" y "koverVerify en CI": las dos cosas son falsas, porque el CI solo ejecuta `testDebugUnitTest` (`.github/workflows/ci.yml:176`). La cobertura real, medida con JaCoCo mediante un init-script temporal fuera del repo, es **≈97 % de líneas en `domain`** (406 líneas, 12 sin cubrir). La meta se cumple, pero ningún control la vigila.
2. **HU-07 CA4 no se cumple.** Los catálogos se leen de la caché y solo se va al servidor si la caché está vacía (`A/data/repository/CatalogoRepositoryImpl.kt:33-34`). Un cambio del administrador nunca llega a un dispositivo que ya tiene caché.
3. **HU-08 CA3 está incompleto.** Un rechazo del servidor al **cerrar** una jornada (update) se da por "CONFIRMADO", porque el documento ya existe desde su creación (`A/data/sync/ConciliadorSincronizacion.kt:113,130`). No existe un estado local "Rechazado" visible.
4. **El fix 2d55403 oculta errores.** La hora de salida se fuerza a `inicio + 1 s` si el reloj quedó atrás (`A/presentation/jornada/JornadaViewModel.kt:193`), así que MSG-11 ya no puede dispararse desde la UI. Además, `CalculadoraJornada` impone un piso de 0,1 h que no está en `business-formulas.md` (`A/domain/model/CalculadoraJornada.kt:62`).
5. **Las 5 observaciones del revisor son válidas en el código actual:**
   - La sesión offline no caduca y no se revalida.
   - El operador digita libremente horómetro, valor USD y deducciones, y elige si algo "es falla".
   - No hay arqueo diario.
   - No hay sincronización en segundo plano (sin WorkManager).
   - La UI usa el tema plantilla púrpura con color dinámico y objetivos táctiles menores de 48 dp.

**Veredicto:** el Sprint 3 queda **funcionalmente aceptable con deuda**: 5 de 16 CA cumplen completos, 10 parcialmente y 1 no cumple. Se recomienda **no** iniciar HU-10/HU-11 (web) hasta cerrar la deuda crítica y el control sistémico en campo. Ver la propuesta de alcance en §6.

---

## 2. Verificación de cifras del handover

| Suite | Comando ejecutado | Handover | Real (23/11/2026) | Observación |
| :--- | :--- | :--- | :--- | :--- |
| Android unit | `.\gradlew.bat clean testDebugUnitTest koverXmlReport koverHtmlReport koverVerify` | 134/134 | **134/134**, 0 omitidas | Incluye `ExampleUnitTest` (1, plantilla) y `SpikeOfflineRepositoryTest` (6, código muerto de HT-06): **127 pruebas útiles**. |
| Kover dominio | ídem | "≥ 70 % aprobado" | **0/0 líneas medidas** | Falso verde (H-01). |
| Cobertura real dominio (JaCoCo) | `--init-script` temporal + `createDebugUnitTestCoverageReport` | — | model 96 %, usecase 98 %, sync 100 %, repository 88 % de líneas | La meta ≥ 70 % se cumple de hecho. |
| Functions unit | `npm test` | 35/35 | **35/35** | — |
| Reglas (emulador) | `npm run test:rules` | no reportado | **73/73** | **Sin cambios desde el Sprint 2** (`git log` de `firestore.rules` y de su test). |
| Web | `npm test` / `vitest --coverage` | 110/110, 100 % | **110/110, 100 %** | — |
| Integración (`test:integration`) e instrumentadas (`ColaSincronizacionEmuladorTest`) | no ejecutadas | — | — | Requieren AVD/emuladores; no son del alcance del Sprint 3. |

Notas: `clean` falló al primer intento porque un daemon de Gradle bloqueaba `android/app/build`; con `--stop` se resolvió. No había emuladores abiertos.

---

## 3. Parte A: revisión por historia

### 3.1 HU-07: uso sin conexión

| CA | Estado | Evidencia | Comentario |
| :--- | :--- | :--- | :--- |
| CA1 primer login exige red (MSG-02) | ✅ | `A/data/repository/AuthRepositoryImpl.kt` (`catch FirebaseNetworkException → MSG_02`) | Heredado del Sprint 1. |
| CA2 sesión, rol y catálogos en modo avión | ⚠️ | Sesión: `AuthRepositoryImpl.kt:99` (perfil de `Source.CACHE`). Catálogos: `CatalogoRepositoryImpl.kt:33-34` | La caché se llena **de forma perezosa**, al abrir cada pantalla. Si el operador inicia sesión con red y se va a la mina sin abrir Despacho, los materiales y clientes estarán vacíos offline. Falta una precarga al iniciar sesión. |
| CA3 bloqueo de logout con pendientes | ✅ | `A/domain/usecase/CerrarSesionUseCase.kt`, `MenuPrincipalScreen.kt` (AlertDialog) | El handover lo etiqueta como "MSG-16", pero MSG-16 es "duplicado de catálogo". El texto mostrado (`alerta_pendientes_mensaje`) **no está en el catálogo MSG**. |
| CA4 catálogo se actualiza al recuperar red | ❌ | `CatalogoRepositoryImpl.kt:33-34,66-67` | Solo va al servidor si la caché está vacía. No hay `addSnapshotListener` ni lectura del servidor al volver la red. |

### 3.2 HU-03: despacho

| CA | Estado | Evidencia | Comentario |
| :--- | :--- | :--- | :--- |
| CA1 guardado local ≤ 2 s, `pendiente` | ⚠️ | `A/data/repository/FirestoreRegistroOperativoRepository.kt` (no espera el `Task`; confirma con lectura de caché) | El diseño es correcto, pero **no hay medición** del p95 ≤ 2 s (RNF-01) en el Sprint 3. El estado "Pendiente de sincronización" no se muestra por registro, solo como contador global. |
| CA2 validación cantidad/valor > 0 + háptico | ⚠️ | `A/presentation/despacho/DespachoViewModel.kt` (`guardarDespacho`), `DespachoScreen.kt:231,337` | Hay háptico. `isError` solo resalta si el campo está **vacío**: con `0` o `-5` no hay resaltado. El texto `despacho_error_campos` no está en el catálogo. MSG-07 está bien aplicado para `valorUSD ≤ 0`. |
| CA3 MSG-04 sin perder lo digitado | ✅ | `FirestoreRegistroOperativoRepository.mensajePara` (`SQLiteFullException` / "No space left") | El formulario no se limpia ante un error. |
| CA4 UUID v4 + `set()` + metadatos | ✅ | `FirestoreRegistroOperativoRepository` (`document(uuid).set`), `A/data/sync/IdentificadoresSistema.kt` | No hay ningún `.add()` en `android/` (verificado con grep). |

### 3.3 HU-04: jornada

| CA | Estado | Evidencia | Comentario |
| :--- | :--- | :--- | :--- |
| CA1 apertura con horómetro sugerido | ⚠️ | `JornadaViewModel.kt:92`, `A/data/repository/JornadaRepositoryImpl.kt:129` | Se sugiere `maquinaria.horometroActual`, pero ese campo solo lo actualiza `procesarJornada` (HT-09, **no implementada**). En la práctica se sugiere siempre `horometroBase`. Tampoco se consideran las jornadas cerradas locales aún no sincronizadas. La hora de inicio no es editable: se desvía del CA, aunque es positivo para la observación 2. |
| CA2 cierre con cálculo y bloqueo | ⚠️ | `A/domain/usecase/CerrarJornadaUseCase.kt`, reglas `firebase/firestore.rules` (update solo si `existing().estado == 'abierta'`) | Las fórmulas están bien. Sin embargo, el **piso de 0,1 h** (`CalculadoraJornada.kt:62`) altera `horasBrutas` en cierres de menos de 3 min y no está documentado en `business-formulas.md`. El handover habla de "cálculo en vivo", pero la pantalla de cierre no muestra las horas calculadas antes de sellar. **No hay diálogo de confirmación** antes de una acción irreversible. |
| CA3 MSG-05 / MSG-11 / MSG-12 | ⚠️ | `CalculadoraJornada.kt:41,46,69`; `JornadaViewModel.kt:188,193` | MSG-05 está bien, aunque también se usa por error para un horómetro **vacío** (`:188`). **MSG-11 es inalcanzable** desde la UI: el clamp `inicio+1 s` oculta un reloj atrasado o manipulado. MSG-12 está condicionado a que haya deducciones, lo cual es inocuo. Falta la regla 4 de `business-formulas §1.2`: cada deducción > 0 con 1 decimal. Esa validación solo está en la UI (`CierreJornadaScreen.kt:369`) y falla en silencio. |
| CA4 una sola jornada abierta (MSG-14) | ⚠️ | `A/domain/usecase/IniciarJornadaUseCase.kt` + `JornadaRepositoryImpl.obtenerJornadaAbierta` | Funciona **por dispositivo** (caché local). Las reglas no lo impiden en el servidor, así que el mismo operador puede tener dos jornadas abiertas en dos equipos. |

**Detalle del fix 2d55403 (cierre inmediato):**
- *Problema real que resolvía:* el estado inicial `horaSalidaMillis = System.currentTimeMillis()` se calculaba al crear el ViewModel (`JornadaViewModel.kt:37`), antes de abrir la jornada, y eso provocaba MSG-11. Además, una duración de menos de 3 min se redondeaba a 0,0 h y las reglas lo rechazaban (`horasRestadas < horasBrutas` con 0 < 0).
- *Efectos colaterales:*
  - (a) Deja muerto el campo `horaSalidaMillis` y el método `alCambiarHoraSalida`.
  - (b) Enmascara relojes atrasados.
  - (c) Factura 0,1 h por cualquier cierre "de prueba".
  - (d) Su prueba nueva (`CalculadoraJornadaTest`) consolida un comportamiento que contradice la fórmula oficial.
- *Corrección recomendada:* quitar el clamp, fijar una duración mínima explícita con un mensaje (decisión pendiente, §8) y usar una hora monotónica (ver la observación 2).

### 3.4 HU-08: sincronización

| CA | Estado | Evidencia | Comentario |
| :--- | :--- | :--- | :--- |
| CA1 envío FIFO automático + "Sincronizado" | ⚠️ | El SDK de Firestore (ADR-0004) hace el envío; `ConnectivityNetworkMonitor` solo **dispara la verificación** (`ConciliadorSincronizacion.iniciar`) | El handover sugiere que el monitor "solicita la sincronización", pero quien sincroniza es el SDK, y **solo mientras el proceso vive**. El indicador es un contador global; no hay estado por registro. |
| CA2 reintentos idempotentes | ✅ | `set()` con UUID + regla `isIdempotentRetry()` (`firestore.rules`), prueba de reglas "RNF-11" | — |
| CA3 rechazo → "Rechazado" + auditoría | ⚠️ | `ConciliadorSincronizacion.kt:103-130` | Las **altas** se auditan bien con `registrarRechazo`. Pero (1) siempre se informa `OperacionRechazada.CREATE`; (2) un **update rechazado** (cierre) queda como CONFIRMADO porque el documento existe, y el dato se pierde en silencio; (3) no hay estado local "Rechazado": el registro se quita de la bitácora y el operador nunca se entera. |
| CA4 `createdAtClient` / `syncedAtServer` / `deviceId` | ⚠️ | `FirestoreRegistroOperativoRepository.construirDocumento` | Los campos están presentes. `createdAtClient` sale del reloj del dispositivo, que es manipulable. `syncedAtServer` se **sobrescribe** en cada `set()`: en una jornada refleja el cierre, no la primera subida. **No hay cálculo ni reporte de la TES.** |

**¿Cubren RF-16..19 `SincronizacionRepositoryImpl` (21 LOC), `BitacoraPendientes` y `ConciliadorSincronizacion`?** Solo en parte. Lo que hacen y no hacen:
- **RF-16 (FIFO) y RF-17 (reintentos):** se **delegan al SDK**. Es una decisión válida según ADR-0004, pero sin control propio de reintentos ni visibilidad.
- **`SincronizacionRepositoryImpl`:** es solo un contador sobre la bitácora.
- **`BitacoraPendientes`:** recuerda qué UUID hay que verificar, pero no su versión ni su operación.
- **`ConciliadorSincronizacion`:** solo verifica **existencia**, no contenido. Por eso RF-18 (rechazo) queda cubierto para altas, pero no para actualizaciones.
- **RF-19 (TES):** solo se guardan los campos; no hay medición.

### 3.5 Arquitectura

| Punto | Estado | Evidencia |
| :--- | :--- | :--- |
| RNF-14: dominio sin Android/Firebase/Compose | ✅ | Únicos imports externos: `kotlin.math.round` y `kotlinx.coroutines.flow.Flow`. Detalle menor: `System.currentTimeMillis()` como valor por defecto en `A/domain/model/Jornada.kt:30` y `Despacho.kt:27`, que salta el `Reloj` inyectable. |
| RNF-19: Firebase solo vía repositorios/adaptadores | ⚠️ | `presentation` no importa Firebase. Pero `SesionViewModel` inyecta `ConciliadorSincronizacion`, una clase de la capa **data**, lo que rompe la regla de dependencias. |
| DI: consistencia `AppModule` / `SyncModule` | ⚠️ | (1) El handover dice que `RepositoryModule` provee Jornada/Despacho/Sincronización; en realidad lo hace `SyncModule`. (2) Hay clases con `@Inject constructor` que se proveen a mano con `@Provides`. (3) `GeneradorUuidV4()` y `RelojSistema()` se instancian 3 veces en lugar de proveerse una sola. (4) **`GuardarRegistroOperativoUseCase` se provee pero nadie lo usa.** Jornada y Despacho llaman directamente a `RegistroOperativoRepository` y **se saltan sus controles** (`estado`, `rol.habilitadoEnMovil`, zona vacía, UUID válido). |
| Bug de presentación | ⚠️ | `SesionViewModel.kt:63,73`: dos `collect` de `observarPendientes` que no se cancelan. Tras cerrar sesión e iniciar con otro usuario, el contador alterna entre el uid anterior y el nuevo. |

### 3.6 Seguridad

- **Reglas sin cambios en el Sprint 3.** Igual soportan lo que la app escribe hoy: claves de jornada y despacho idénticas al esquema, nulos explícitos y `fechaHora`. Las 73 pruebas cubren permitido y denegado para los 4 roles en jornadas (operador/supervisor crean; contador/admin no capturan), la inmutabilidad de la jornada cerrada, el reintento idempotente y la prohibición de borrado.
- **Brechas que el Sprint 3 debió atender:**
  1. Las reglas no validan la aritmética: `horasBrutas = salida − inicio`, `horasEfectivas = brutas − restadas` y `deltaHorometro = final − inicial`. Además se permite **crear una jornada directamente `cerrada`** con valores arbitrarios.
  2. El contenido de `deducciones` no se valida (`firestore.rules:191`, solo `is list`): se aceptan duraciones negativas o una severidad libre.
  3. No se valida `horometroInicial` contra `maquinaria.horometroActual`.
  4. Una sola jornada abierta no se garantiza en el servidor.
  5. `incoming().zona == myZona()` (`:105`) y `isActive()` (`:34`) hacen que **todo lo capturado offline por un usuario se rechace** si le cambian la zona o lo desactivan antes de sincronizar. Es trabajo legítimo que se pierde; requiere una política (observación 1).
- **Secretos:** `git log --all -S "private_key"` está vacío. Tampoco hay `google-services.json`, `.env` ni keystores en el historial; `android/app/google-services.json` está ignorado (`.gitignore:16`). `allowBackup="false"` y las reglas de extracción están correctas.
- **Permisos:** falta `ACCESS_FINE_LOCATION`, necesario para HU-05 CA4 (GNSS).

### 3.7 Calidad

- **CI** (`.github/workflows/ci.yml`):
  - Android solo ejecuta `testDebugUnitTest`, **sin Kover**.
  - No se ejecutan `test:rules` ni `test:integration`.
  - No hay lint ni `assembleDebug`.
  - El guardrail de dominio solo busca `androidx.compose.`; no detectaría `androidx.lifecycle` u otros.
  - El workflow solo corre contra `main`/`develop`, así que los PR apilados no tienen CI.
- **Pruebas ausentes:**
  - Rechazo de update en el conciliador.
  - Refresco de catálogos.
  - Hora de salida con reloj atrasado.
  - Deducción negativa.
  - UI en Compose (no hay ninguna).
  - Medición de ≤ 2 s.
- **Pruebas sobrantes:** `ExampleUnitTest`, `ExampleInstrumentedTest` y `SpikeOfflineRepositoryTest`, este último sobre `A/data/firestore/SpikeOfflineRepository.kt`, que solo se usa en su propia prueba.
- **TODO/FIXME:** ninguno en `android/app/src/main`.
- **Código muerto:**
  - `SpikeOfflineRepository`.
  - `GuardarRegistroOperativoUseCase` en producción.
  - `JornadaUiState.horaSalidaMillis` y `alCambiarHoraSalida`.
  - Los strings `sync_btn_forzar`, `jornada_hora_inicio`, `jornada_hora_salida` y **los 18 `msg_XX` de `strings.xml`**: la UI usa `AppMessage.texto` del dominio (0 usos de `R.string.msg_`).
- **Advertencias de compilación:** opt-in de `ExperimentalCoroutinesApi` en `ConciliadorSincronizacionTest.kt:160,181,206`.

### 3.8 Textos

- Los 18 textos de `res/values/strings.xml` y de `A/domain/model/AppMessage.kt` coinciden **exactamente** con `docs/messages-catalog.md`, incluidos MSG-17 y MSG-18. ✅
- Hay **dos fuentes de verdad**: el enum y `strings.xml`. La UI solo usa el enum.
- **22 textos fijos en el código** de presentación (ej.: "Lectura al terminar el turno", "+ Deducción", "Añadir", "Cancelar", "Toca para ingresar al módulo", "Monto total facturado / pactado (> 0.00)"). Además, `despacho_error_campos` y `alerta_pendientes_mensaje` son mensajes de validación **fuera del catálogo**, lo que viola su regla de "prohibido inventar mensajes".
- `sync_estado_offline` = "Sin conexión (Modo avión)" es inexacto: la falta de cobertura no es modo avión.

---

## 4. Tabla de hallazgos

| ID | HU/HT | Severidad | Evidencia | Recomendación | Esfuerzo |
| :--- | :--- | :--- | :--- | :--- | :--- |
| H-01 | Fase 0 / DoD | **Crítica** | `android/app/build.gradle.kts:90`, `report.xml` 0/0, `ci.yml:176` | Migrar Kover a ≥ 0.9.x compatible con AGP 9 (o JaCoCo con `enableUnitTestCoverage`), verificar que el XML tenga líneas > 0 y ejecutar `koverVerify` en el CI. | S |
| H-02 | HU-08 CA3 | **Crítica** | `ConciliadorSincronizacion.kt:113,130` | Guardar en la bitácora la operación y una huella (`estado` / `syncedAtServer` / hash). En la conciliación, comparar el contenido del servidor con el esperado y auditar `UPDATE`. | M |
| H-03 | HU-07 CA4 | **Alta** | `CatalogoRepositoryImpl.kt:33,66` | Usar `addSnapshotListener` (caché + servidor) o una lectura `Source.SERVER` al volver la red, y precargar todos los catálogos al iniciar sesión (resuelve también H-04). | S |
| H-04 | HU-07 CA2 | **Alta** | ídem | Precarga de `materiales`, `clientes`, `lugares`, `motivos` y `maquinaria` tras el login. | S |
| H-05 | HU-04 CA3 | **Alta** | `JornadaViewModel.kt:193`, `CalculadoraJornada.kt:62` | Quitar el clamp y el piso de 0,1 h, y definir una duración mínima con un mensaje del catálogo (decisión §8). | S |
| H-06 | Seguridad | **Alta** | `firestore.rules` (jornadas) | Validar la aritmética en las reglas (con tolerancia de 0,05) o recalcular en `procesarJornada` y marcar inconsistencias. Validar la forma de cada deducción. | M |
| H-07 | Arquitectura | **Alta** | `SyncModule.kt:114`; `JornadaRepositoryImpl.guardarJornada` | Hacer pasar Jornada y Despacho por `GuardarRegistroOperativoUseCase` (o extraer sus controles) para que se apliquen el estado de cuenta, el rol y la zona. | S |
| H-08 | HU-08 CA1/CA3 | Alta | `MenuPrincipalScreen.kt` | Lista local "Mis registros" con estado por registro (Pendiente / Sincronizado / Rechazado). | M |
| H-09 | HU-04 CA1 | Media | `JornadaRepositoryImpl.kt:129` | Sugerir el máximo entre `horometroActual` y el último `horometroFinal` local de esa máquina. Validar el inicial contra ese valor (observación 2). | S |
| H-10 | HU-04 CA4 | Media | `IniciarJornadaUseCase` | Restringir la jornada abierta por usuario en el servidor (documento índice `jornadasAbiertas/{uid}` o validación en `procesarJornada`). | M |
| H-11 | HU-03 CA2 | Media | `DespachoScreen.kt:231,337` | Resaltar también los valores ≤ 0 y sustituir `despacho_error_campos` por mensajes del catálogo. | S |
| H-12 | Presentación | Media | `SesionViewModel.kt:63,73` | Un solo `Job` de observación que se cancele al cambiar de sesión. | S |
| H-13 | Textos | Media | 22 literales fijos; `strings.xml` msg sin uso | Mapear `AppMessage` a `@StringRes` (o eliminar duplicados) y mover los literales a recursos. | S |
| H-14 | HU-04 CA2 | Media | `CierreJornadaScreen.kt:258` | Diálogo de confirmación con el resumen calculado (brutas, restadas, efectivas, Δ) antes de sellar. | S |
| H-15 | HU-05 (adelanto) | Media | `CierreJornadaScreen.kt:72,301,320` | El motivo se guarda como **nombre** (el esquema pide ID). `esFalla` es una casilla libre en vez de derivarse del motivo. Hay un "Almuerzo" fijo si el catálogo está vacío. Las deducciones viven en memoria hasta el cierre y **se pierden** si se mata la app. | M |
| H-16 | CI | Media | `ci.yml` | Agregar `test:rules` (emulador), lint y `assembleDebug`, y ampliar el guardrail a `androidx.` completo. | S |
| H-17 | HU-08 CA4 | Media | — | Instrumentar el cálculo de la TES (generados vs. sincronizados por `deviceId`) para HT-11. | M |
| H-18 | Handover | Baja | `handover-sprint-03.md` §2.1–3 | Corregir: Kover 0.8.3 (no 0.9.1); `horaSalida` (no `horaFin`); no existe `frenteExtraccion`; `UnidadMedida` = M3/VIAJES (sin TONELADA); `fechaHora`/`volquetaId` (no `fecha`/`volqueta`); el bloqueo de logout no es MSG-16; Kover no está en el CI. | S |
| H-19 | Calidad | Baja | `SpikeOfflineRepository`, `Example*Test` | Eliminar código y pruebas muertas. | S |
| H-20 | Dominio | Baja | `Jornada.kt:30`, `Despacho.kt:27` | Quitar los valores por defecto `System.currentTimeMillis()`. | S |
| H-21 | Docs | Baja | `docs/sync-protocol.md` | Eliminar los artefactos `[cite: 4, 6]`. | S |

---

## 5. Parte B: diagnóstico de las 5 observaciones del revisor

### 5.1 Autenticación offline

**Estado actual:**
- **Persistencia de la sesión:** es la del SDK de Firebase Auth (refresh token en almacenamiento privado de la app, gestionado por el SDK) más el perfil `usuarios/{uid}` leído **solo de la caché** (`AuthRepositoryImpl.kt:99`). SILMAY no usa Keystore, EncryptedSharedPreferences ni PIN; no guarda credenciales propias, lo cual está bien.
- **Token vencido sin red:** el ID token dura 1 h, pero la app no lo exige localmente. La operación continúa y las escrituras se encolan. Al volver la red, el SDK lo refresca.
- **Caducidad de la sesión offline:** **no existe**. Un equipo extraviado sigue operativo indefinidamente.
- **Cuenta desactivada:** el perfil en caché nunca se refresca después del login, así que `estado` queda en `true` y la app sigue capturando. Al sincronizar, las reglas (`isActive`) **rechazan todo**. Además, el SDK puede invalidar `currentUser` cuando falla el refresh (USER_DISABLED); en ese caso el conciliador (que exige `currentUser`) no audita, y **el trabajo legítimo previo a la baja se pierde sin rastro**.
- **Otros riesgos:** suplantación con un equipo prestado, porque no hay reautenticación local. El cambio de zona invalida los pendientes.

**Cambio mínimo viable (HU-17, propuesta):**
1. Al haber red, refrescar el perfil con `Source.SERVER` y el token (`getIdToken(true)`).
2. Caducidad offline configurable (ej. 72 h desde la última validación con el servidor), con la marca de tiempo guardada en EncryptedSharedPreferences/DataStore cifrado con Keystore. Al vencer, se bloquea la **captura nueva**, pero no la sincronización de pendientes.
3. PIN local de 4–6 dígitos para reabrir la app. Se guarda el hash PBKDF2 con sal en almacenamiento cifrado y se bloquea tras 5 intentos.
4. **Política de baja:** que las reglas acepten registros con `createdAtClient` anterior a la fecha de baja (requiere `fechaBaja` en `usuarios`), o que el conciliador los derive a la auditoría con estado "Rechazado-baja" para su revisión manual.

### 5.2 Sin discrecionalidad del operador

**Inventario de campos:**

| Campo | Pantalla | Origen actual | Riesgo |
| :--- | :--- | :--- | :--- |
| Máquina | Apertura | Catálogo (preselecciona la primera) | Bajo; la preselección induce error. |
| Lugar/frente | Apertura / Despacho | Catálogo (preselecciona el primero); heredado de la jornada si hay una abierta | Bajo. |
| Hora de inicio | Apertura | **Sistema** (`reloj.ahoraMillis()`, reloj del dispositivo) | **Manipulable** cambiando la hora del equipo. |
| Horómetro inicial | Apertura | **Digitado libre** (sugerido, editable; solo se valida ≥ 0) | **Alto**: no se valida contra el último de la máquina. |
| Hora de salida | Cierre | **Sistema** (reloj del dispositivo, clamp `inicio+1 s`) | Manipulable; el clamp oculta errores. |
| Horómetro final | Cierre | **Digitado libre** (> inicial) | **Alto**: Δ horómetro no se contrasta con las horas efectivas. |
| Deducciones: motivo | Cierre | Catálogo (guarda el nombre) | Medio. |
| Deducciones: duración | Cierre | **Digitado libre** (> 0 solo en la UI) | **Alto**: reduce las horas efectivas a voluntad. |
| Deducciones: "es falla" y severidad | Cierre | **Casilla y selección libres** | Medio: debería derivarse del motivo. |
| Descripción de la falla / observaciones | Cierre | Libre (≥ 10 si es falla) | Aceptable. |
| Material, cliente, volqueta | Despacho | Catálogo (preselecciona el primero) | Medio: un cliente preseleccionado por defecto en una venta. |
| Unidad, método de cobro | Despacho | Enum (por defecto m3 / efectivo) | Medio: el método de cobro por defecto afecta la rendición. |
| Cantidad | Despacho | **Digitado libre** (> 0; admite decimales en "viajes") | **Alto**. |
| Valor USD | Despacho | **Digitado libre** (> 0, `Double`, sin redondeo a 2 decimales) | **Crítico**: no hay lista de precios; el operador fija el precio. |
| Fecha y hora del despacho | Despacho | Sistema (reloj del dispositivo) | Manipulable. |

**Otros controles revisados:**
- **Edición o borrado de pendientes:** no hay UI para editar ni borrar, y las reglas prohíben el `delete`. Una jornada **abierta** sí es reescribible por completo desde el móvil hasta el cierre, aunque las reglas inmutabilizan `horaInicio`, `horometroInicial` y `maquinaId`.
- **Correlativo por dispositivo:** **no existe**. No se puede detectar un registro omitido o descartado (la observación de "omisiones" queda sin cubrir).
- **Horómetro contra el último de la máquina:** no se valida (H-09).
- **Δ horómetro contra horas efectivas:** no se valida.

**Cambio mínimo viable (HU-18, propuesta):**
1. **Tiempo confiable:** guardar en cada registro `elapsedRealtime` y el último offset servidor-dispositivo conocido (de `syncedAtServer` o de una lectura del servidor). Rechazar o marcar `relojSospechoso` si la hora retrocede respecto al último registro.
2. **Horómetro inicial:** bloquearlo con el máximo entre el último final local y `horometroActual`. Si el operador lo cambia, exigir un motivo y marcar `horometroAjustado: true` para revisión.
3. **Coherencia:** exigir `|Δhorómetro − horasBrutas| ≤ tolerancia` (parámetro en `parametros/sistema`); si no se cumple, el cierre queda marcado "observado-automático".
4. **Precio:** `valorUSD = cantidad × precioUnitario` del catálogo de materiales (nuevo campo `precioUSD` por unidad). Edición solo con motivo de descuento.
5. **Correlativo:** `secuenciaDispositivo` monotónico por `deviceId` en DataStore, enviado en cada documento, con detección de huecos en la web y en `procesarJornada`.
6. Sin preselección en cliente ni método de cobro.

### 5.3 Rendición de cuenta exacta

**Estado actual:** no existe ningún cierre ni arqueo. Los despachos registran `metodoCobro` y `valorUSD`; los gastos (HU-06) no están implementados y su CA3 solo pide un totalizador. No hay modelo para el efectivo recibido, la entrega a caja, el saldo inicial (caja chica), las transferencias con referencia ni las diferencias.

**Datos a agregar (propuesta, colección `cierresCaja`, UUID v4, mismos metadatos de control):**
- **Identificación y saldo:** `fechaOperativa` (America/Guayaquil), `userId`, `zona`, `saldoInicialUSD` (fondo de caja chica asignado).
- **Lo registrado en el sistema:**
  - `totalesSistema`: `{ efectivo, transferencia, credito }` de los despachos del día.
  - `totalGastosSistema` por rubro.
  - `despachosIds[]` y `gastosIds[]`, o un hash de la lista y su conteo, para que el cierre "congele" lo que cuadró.
- **Lo contado y las diferencias:**
  - `efectivoContadoUSD`: lo que digita el operador; es el **único** valor libre.
  - `diferenciaUSD`, calculado por el sistema: `saldoInicial + efectivo − gastosEfectivo − contado`.
  - `motivoDiferencia`, obligatorio si |diferencia| > 0,01.
  - `referenciaTransferencia` en cada despacho por transferencia.
- **Estado y reglas:**
  - `estado` (`cerrado` → `validado`/`observado` por el contador).
  - Después del cierre, **bloquear nuevos registros con fecha de ese día** para ese usuario.

### 5.4 Sincronización sin abrir la app

**Estado actual:**
- La sincronización ocurre **solo con el proceso vivo**: la cola del SDK de Firestore, `ConnectivityNetworkMonitor` (un `NetworkCallback` registrado mientras alguien colecciona el `Flow`) y el `ConciliadorSincronizacion` en un `CoroutineScope` de la `Application` (`SyncModule`).
- **No hay WorkManager** (no está la dependencia `work-runtime`), ni servicio en primer plano, ni `JobScheduler`.
- Si Android mata el proceso (Doze, App Standby Buckets, gestores de batería de Xiaomi, Huawei o Samsung), nada se envía hasta que el operador **abra la app** con red.

**Consecuencias:**
- **RNF-09 (TES ≥ 99 %):** está en riesgo. Los registros quedan semanas en el teléfono si el operador no abre la app al llegar a una zona con cobertura, o si pierde o daña el equipo.
- **ADR-0004:** el SDK es adecuado como cola, pero el ADR ya prevé "Room + WorkManager" como contingencia. Falta al menos el **disparador** en segundo plano.
- **RNF-04 (batería ≤ 15 %):** un `PeriodicWorkRequest` con `NetworkType.CONNECTED` y backoff exponencial consume poco. Un servicio en primer plano permanente lo violaría.

**Cambio mínimo viable (HT-13, propuesta):**
- `SincronizacionWorker` (`CoroutineWorker`, Hilt):
  - Se encola como `OneTimeWorkRequest` único (`KEEP`), con restricción de red, tras cada guardado.
  - Además, un periódico de 15 min.
  - El trabajo inicializa Firestore, llama a `waitForPendingWrites()` con timeout y ejecuta `conciliar()`.
  - Devuelve `Result.retry()` con backoff si quedan indeterminados.
- Documentar la exclusión de optimización de batería por fabricante en el runbook de despliegue (sin pedir `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` por defecto).
- Actualizar ADR-0004 y `sync-protocol.md`.

### 5.5 UX/UI (pantallas móviles)

**Auditoría:**
- **Tema:** plantilla Android Studio sin marca (`ui/theme/Color.kt`: Purple40/Pink40). `dynamicColor = true` (`Theme.kt:40`) hace que los colores dependan del fondo de pantalla de cada equipo: contraste impredecible y sin identidad. El modo oscuro sigue al sistema. Bajo sol, el `surfaceVariant` con alfa 0,6 de los módulos deshabilitados es casi ilegible.
- **Objetivos táctiles:**
  - Los chips de estado y "sincronizar" de `MenuPrincipalScreen.kt:119,139` miden ≈ 28–30 dp y el chip es clicable: **menos de 48 dp**.
  - "+ Deducción" usa padding vertical de 8 dp, ≈ 40 dp.
  - La `Checkbox` "¿Es avería?" no tiene `Modifier.toggleable` en la fila.
  - Los botones principales miden 50–52 dp: bien, aunque para guantes conviene ≥ 56–64 dp.
- **Guantes:** se usan teclados decimales para horómetro y cantidades, pero no hay pasos (+/−) ni teclas grandes. Los menús desplegables son pequeños.
- **Jerarquía:** el menú muestra módulos "Disponible en próximos sprints" con el mismo peso que los activos. En el cierre, el botón irreversible "Cerrar y Sellar" no tiene confirmación ni muestra el resultado calculado.
- **Estados:**
  - **Carga:** `CircularProgressIndicator` dentro del formulario, sin bloquear la entrada.
  - **Vacío:** si no hay catálogos, el `ExposedDropdownMenu` aparece vacío sin explicación (en el cierre, "Almuerzo" fijo).
  - **Error:** tarjeta con texto; sin acción de reintento.
- **Indicador de sincronización:** solo en el menú. Las pantallas de captura no lo muestran. No hay estado por registro ni "Rechazado".
- **Accesibilidad:** ningún `contentDescription` significativo, salvo "Eliminar" y "Volver". Los chips no tienen `semantics`, hay textos fijos y el contraste no está verificado.
- **Material 3:** usa `Card(onClick)` como chip en vez de `AssistChip`/`FilterChip`, y no usa `ExposedDropdownMenuBox` de forma consistente.
- **Login:** sin conmutador de visibilidad de la contraseña.
- **Español:**
  - "Sin conexión (Modo avión)" es inexacto.
  - "Cerrar y Sellar Jornada" está bien.
  - Se mezclan mayúsculas de título ("Registro de Despacho") con oraciones.
  - "Monto total facturado / pactado (> 0.00)" es técnico.

**Las 10 mejoras de mayor impacto:**
1. Tema propio SILMAY de alto contraste para exteriores (sin color dinámico; paleta con contraste ≥ 7:1 en texto principal; modo claro fijo con opción de "modo sol").
2. Barra de estado de sincronización persistente en **todas** las pantallas (sin red / N pendientes / último envío hh:mm / rechazados), con un chip de ≥ 48 dp.
3. Pantalla "Mis registros de hoy" con estado por registro (Pendiente / Sincronizado / Rechazado) y el motivo del rechazo.
4. Confirmación antes de sellar la jornada, con un resumen calculado (brutas, restadas, efectivas, Δ horómetro) y el aviso de que es irreversible.
5. Objetivos táctiles ≥ 56 dp en acciones primarias y ≥ 48 dp en todo elemento interactivo; filas enteras conmutables para las casillas.
6. Teclado y controles para guantes: campos numéricos grandes con +/− y valores sugeridos, sin preselección silenciosa en cliente, volqueta ni método de cobro.
7. Estados vacío, carga y error explícitos, con acción ("No hay catálogos descargados: conéctese y toque Reintentar").
8. Las deducciones se persisten mientras la jornada está abierta (HU-05) y se muestran en una tarjeta de "jornada en curso" desde el menú.
9. Módulos no disponibles ocultos (o en una sección colapsada) para reducir el ruido en el menú.
10. Textos: todos en `strings.xml`, mensajes del catálogo MSG, `contentDescription` en iconos y chips, y redacción en sentence case.

---

## 6. Deuda técnica consolidada

| Origen | Deuda | Prioridad |
| :--- | :--- | :--- |
| Sprint 1–2 (Fase 0) | Kover sin efecto y no presente en el CI; reglas e integración fuera del CI; sin lint | Crítica |
| Sprint 3 | Conciliador ciego a los updates; sin estado "Rechazado" | Crítica |
| Sprint 3 | Catálogos sin refresco ni precarga | Alta |
| Sprint 3 | Clamp de hora y piso de 0,1 h | Alta |
| Sprint 3 | `GuardarRegistroOperativoUseCase` saltado | Alta |
| Sprint 3 | Duplicidad `AppMessage` / `strings.xml`; 22 literales fijos | Media |
| Sprint 3 | Doble `collect` en `SesionViewModel` | Media |
| Sprint 3 | Código muerto (`Spike*`, `Example*`, `horaSalidaMillis`) | Baja |
| Sprint 2 | Respaldo de Auth abierto; restauración de Firestore no validada en la nube | Media |
| Docs | Handover del Sprint 3 con 7 inexactitudes (H-18); `[cite]` en `sync-protocol.md` | Baja |

## 7. Riesgos

| Riesgo | Prob. | Impacto | Mitigación |
| :--- | :--- | :--- | :--- |
| Pérdida silenciosa de cierres de jornada rechazados | Media | Alto (horas no facturadas, horómetro sin acumular) | H-02 en el Sprint 4. |
| TES < 99 % por la falta de sincronización en segundo plano | Alta | Alto (RNF-09, métrica de tesis) | HT-13. |
| Fraude o error en valor USD, horómetro y deducciones | Alta | Alto (rendición de cuentas) | HU-18 y precio por catálogo. |
| Captura de una cuenta dada de baja que se pierde al sincronizar | Media | Medio | Política de baja (HU-17). |
| Un gate de cobertura falso permite regresiones en el dominio | Alta | Medio | H-01. |
| Sobrecarga del Sprint 5 al diferir HU-10/HU-11 | Alta | Medio | Ver §8: decisión de alcance y posible ajuste del Sprint 5. |
| Fabricantes con ahorro agresivo de batería | Media | Medio | Runbook + WorkManager. |

---

## 8. Propuesta de alcance del Sprint 4 (11/12/2026 – 24/12/2026, 2 personas, ~25 pts)

### 8.1 Historias nuevas propuestas

**HT-14: Saneamiento de la deuda crítica del Sprint 3 (3 pts)**: H-01, H-02, H-03/H-04, H-05, H-07 y H-12.
- **CA1:** **Dado** que el CI ejecuta `koverVerify`, **cuando** el reporte de `domain` mide 0 líneas o menos del 70 %, **entonces** el job falla.
- **CA2:** **Dado** que un cierre de jornada es rechazado por las reglas, **cuando** el conciliador verifica, **entonces** detecta que el estado en el servidor sigue `abierta`, audita `UPDATE` y marca el registro local como "Rechazado".
- **CA3:** **Dado** que el administrador desactiva un ítem del catálogo, **cuando** el móvil recupera la red, **entonces** el ítem desaparece de la lista sin reinstalar la app.

**HT-13: Sincronización en segundo plano con WorkManager (5 pts)**, rol Operador/Supervisor (RNF-09, ADR-0004).
- **CA1:** **Dado** que hay registros pendientes y la app está cerrada, **cuando** el dispositivo recupera la red, **entonces** un `CoroutineWorker` con restricción `CONNECTED` transmite y concilia los pendientes sin abrir la app.
- **CA2:** **Dado** que el trabajo falla por un error transitorio, **cuando** se reprograma, **entonces** usa backoff exponencial y nunca duplica (UUID + `set()`).
- **CA3:** **Dado** que transcurre una jornada de 8 h con el trabajo periódico activo, **cuando** se mide la batería, **entonces** el consumo atribuible es menor de 2 % (presupuesto dentro de RNF-04).

**HU-17: Sesión offline segura (5 pts)**, rol Operador/Supervisor.
- **CA1:** **Dado** que el usuario no valida su sesión con el servidor durante más de N horas (parámetro, 72 h por defecto), **cuando** intenta crear un registro, **entonces** el sistema bloquea la captura nueva, permite sincronizar los pendientes y pide conexión.
- **CA2:** **Dado** que la app se reabre, **cuando** existe una sesión persistida, **entonces** solicita un PIN local (hash en almacenamiento cifrado con Keystore) y bloquea tras 5 intentos fallidos.
- **CA3:** **Dado** que la cuenta fue desactivada, **cuando** el dispositivo recupera la red, **entonces** la app refresca el perfil, muestra MSG-03, bloquea la captura y conserva los pendientes, que se auditan como "rechazado-baja" para su revisión.

**HU-18: Control sistémico de la captura en campo (8 pts)**, rol Operador/Supervisor (observación 2).
- **CA1:** **Dado** que el operador abre una jornada, **cuando** selecciona la máquina, **entonces** el horómetro inicial queda fijado al último valor conocido de esa máquina y solo puede ajustarse indicando un motivo (`horometroAjustado: true`).
- **CA2:** **Dado** que el operador cierra una jornada, **cuando** `|Δhorómetro − horasBrutas|` supera la tolerancia parametrizada, **entonces** la jornada se guarda marcada para revisión automática.
- **CA3:** **Dado** que el reloj del dispositivo retrocede respecto al último registro, **cuando** se intenta guardar, **entonces** el registro se marca `relojSospechoso` y conserva `elapsedRealtime` y el offset con el servidor.
- **CA4:** **Dado** cualquier registro operativo, **cuando** se guarda, **entonces** lleva `secuenciaDispositivo` correlativo y la web puede detectar huecos.
- **CA5:** **Dado** un despacho, **cuando** se elige material y unidad, **entonces** `valorUSD = cantidad × precioUnitario` del catálogo, y solo es editable con un motivo de descuento.

**HU-19: Cierre de caja diario del operador (5 pts)**, rol Operador/Supervisor, con validación del Contador en el Sprint 5 (observación 3).
- **CA1:** **Dado** que el operador terminó su día, **cuando** abre "Cierre de caja", **entonces** el sistema muestra los totales por método de cobro y los gastos por rubro calculados de sus registros del día, y solo pide el efectivo contado.
- **CA2:** **Dado** una diferencia mayor de 0,01 USD, **cuando** intenta cerrar, **entonces** se exige un motivo y la diferencia queda registrada.
- **CA3:** **Dado** un día con caja cerrada, **cuando** intenta registrar un despacho o un gasto con esa fecha, **entonces** el sistema lo impide.

**HU-20: Rediseño UX para campo (3 pts)**: tema de alto contraste, objetivos ≥ 48/56 dp, barra de sincronización persistente, confirmación de sellado, estados vacío y error, y textos en recursos (mejoras 1, 2, 4, 5, 7, 10 de §5.5).
- **CA1:** **Dado** cualquier pantalla de captura, **cuando** se audita con Accessibility Scanner, **entonces** no hay objetivos < 48 dp ni contraste < 4,5:1.
- **CA2:** **Dado** cualquier pantalla, **cuando** hay pendientes o rechazados, **entonces** la barra de estado los muestra.

### 8.2 Recomendación (25 pts)

| Incluir en el Sprint 4 | Pts | Justificación |
| :--- | :--- | :--- |
| HT-14 Deuda crítica del Sprint 3 | 3 | Sin esto, el DoD es falso y se pierden cierres. |
| HT-09 `procesarJornada` | 5 | Ruta crítica: alimenta `horometroActual` (necesario para HU-18 CA1) y las alertas. |
| HU-05 Novedades persistidas en la jornada abierta | 5 | Corrige H-15 (pérdida de deducciones) y reduce la discrecionalidad (falla derivada del motivo). |
| HU-06 Gastos diarios | 5 | Necesaria para la rendición de cuentas (HU-19). |
| HT-13 Sincronización en segundo plano | 5 | Riesgo directo sobre la TES ≥ 99 %, métrica de la tesis. |
| HU-20 UX de campo (parcial: tema, barra de sync, confirmación, ≥ 48 dp) | 2 | Bajo costo y alto impacto visible para el revisor. |
| **Total** | **25** | |

**Diferir al Sprint 5:** HU-10 (5) y HU-11 (5), web de mantenimiento y alertas, que dependen de HT-09 pero no bloquean la captura. También HU-17 (5), HU-18 (8), HU-19 (5) y el resto de HU-20 (1).

**Advertencia:** el Sprint 5 ya suma 27 pts. Con los diferidos llegaría a ≈ 56 pts, el doble de la capacidad. Hay que **elegir**: (a) recortar el Sprint 5 (HU-14 exportación, HT-11 parcial), (b) agregar un Sprint 6 o (c) priorizar las observaciones del revisor (HU-17/18/19) por encima de HU-10/HU-11 y HU-14. Esta es la decisión clave del bloque de preguntas.

**Alternativa "revisor primero" (25 pts):** HT-14 (3) + HT-13 (5) + HU-18 (8) + HU-05 (5) + HU-17 parcial con caducidad y PIN (4). Difiere HT-09, HU-06, HU-10 y HU-11. Su riesgo: HU-18 CA1 queda sin `horometroActual` del servidor, aunque puede apoyarse en el último cierre local.

---

## 9. Decisiones tomadas (23/11/2026)

| # | Tema | Decisión |
| :--- | :--- | :--- |
| D-1 | Alcance global | Se cumple **todo** el backlog base (specs de los Sprints 4 y 5) más lo necesario de las observaciones; el detalle de puntos queda en suspenso. |
| D-2 | Orden S4 / S5 | **Opción A (mixto).** S4: HT-14 deuda crítica + HT-09 + HU-05 + HU-06 + HT-13 WorkManager + HU-20 base. S5: HU-10, HU-11, HU-17, HU-18, HU-19 + el Sprint 5 original. |
| D-3 | Fix 2d55403 | Quitar el clamp `inicio+1 s` y el piso de 0,1 h. Duración menor de 0,1 h → bloqueo con **MSG-19** nuevo (texto por acordar). MSG-11 vuelve a funcionar. |
| D-4 | Precio del despacho | `valorUSD = cantidad × precioUnitario` del catálogo de materiales; solo editable con un motivo de descuento, que queda marcado para el contador. |
| D-5 | Caducidad de la sesión offline | 72 h sin validar con el servidor → se bloquea la captura nueva (se permite sincronizar). Parametrizable en `parametros/sistema`. |
| D-6 | PIN local | PIN de 4–6 dígitos, hash PBKDF2 con sal en almacenamiento cifrado con Keystore, bloqueo tras 5 intentos, definido en el primer login con red. |
| D-7 | Baja o cambio de zona con pendientes | Las reglas aceptan registros con `createdAtClient` anterior a `usuarios.fechaBaja` o a la fecha de cambio de zona; esos registros se marcan para revisión. |
| D-8 | Mensajes nuevos | Ampliar `docs/messages-catalog.md` desde **MSG-19** (duración mínima, sesión caducada, PIN bloqueado, logout con pendientes, campos incompletos, etc.), con aprobación en el PR; los literales actuales se migran a esos códigos. |
| D-9 | Control de cobertura | **JaCoCo nativo de AGP** (`enableUnitTestCoverage` + verificación ≥ 70 % filtrada a `domain`) en lugar de Kover; se ejecuta en el CI. |
| D-10 | Ramas | Apiladas como en el Sprint 2: `feature/sp4-*`, cada una sobre la anterior, empezando desde `feature/sp4-base`. El merge lo hace Bryan. |
| D-11 | Reparto | Este asistente planifica e implementa **todo** el Sprint 4; Bryan revisa y mergea. |

---

## 10. Re-planificación del Sprint 4 (23/11/2026, pendiente de aprobación)

**Nueva condición del usuario:** las 5 observaciones del revisor (HU-17, HU-18, HU-19, HT-13, HU-20) entran completas en el Sprint 4. **Esto reemplaza D-2.** HU-20 pasa a ser un rediseño corporativo y premium de móvil y web, con la guía de estilo `docs/propuestas/guia-estilo-silmay.md` aprobada antes de aplicarla.

### 10.1 Estimación con puntos reales

| ID | Historia | Pts | ¿Por qué entra? |
| :--- | :--- | :--- | :--- |
| HU-17 | Sesión offline segura: caducidad de 72 h, PIN con Keystore, refresco de perfil y token, política de baja/zona en reglas y `gestionarUsuario` (`fechaBaja`) | 5 | Observación 1 |
| HU-18 | Control sistémico: hora confiable (`elapsedRealtime` + offset + `relojSospechoso`), horómetro fijado con ajuste justificado, Δ horómetro vs. horas, `secuenciaDispositivo`, precio por catálogo con descuento justificado, sin preselecciones, **deducciones por "Pausar/Reanudar"** (duración calculada por el sistema; absorbe HU-05 CA1–CA3), reglas actualizadas | 13 | Observación 2 |
| HU-19 | Cierre de caja diario: `cierresCaja`, totales por método de cobro y por rubro, efectivo contado, diferencia con motivo, bloqueo del día cerrado, reglas | 5 | Observación 3 |
| HT-13 | Sincronización en segundo plano con WorkManager (único + periódico, backoff), ADR-0004 y `sync-protocol` | 3 | Observación 4 |
| HU-20 | Rediseño premium: sistema de diseño Compose (tema, tipografía, componentes), 6 pantallas móviles + "Mis registros" + barra de sincronización, tokens y layout web aplicados a las páginas existentes | 8 | Observación 5 |
| HU-06 | Gastos diarios (reutiliza la infraestructura offline) | 3 | Necesaria para HU-19 |
| HT-09 (parcial) | `procesarJornada`: recalcula y valida horas, acumula `horometroActual`, `procesada` (**sin** motor de alertas) | 3 | Necesaria para HU-18: horómetro autoritativo entre dispositivos y recálculo en el servidor |
| HT-14 | Deuda crítica: JaCoCo en CI, `test:rules` en CI, rechazo de updates, refresco/precarga de catálogos, quitar clamp/piso + MSG-19, `GuardarRegistroOperativoUseCase`, `SesionViewModel` | 5 | Prerrequisito: el precio por catálogo exige refresco; HU-18 parte del fix de hora; DoD real |
| **Total** | | **45** | |

### 10.2 Lo que se difiere al Sprint 5

HU-10 (5), HU-11 (5), la parte de alertas de HT-09 (2), HU-05 CA4 (GNSS) y el modo oscuro "Cabina" de HU-20.

### 10.3 Brecha de capacidad

Aun difiriendo todo lo que no exigen las observaciones, el mínimo es de **45 pts frente a ~25**. Ninguna combinación de diferimientos cabe en 25 sin recortar alguna observación. Opciones:

- **(R) Ventana previa + Sprint 4 ampliado:**
  - Del 24/11 al 10/12 se ejecuta HT-14, HT-13 y la base del sistema de diseño de HU-20 (≈ 11 pts), como cierre técnico del Sprint 3.
  - El Sprint 4 (11/12–24/12) queda en ≈ 34 pts.
  - Riesgo: sobrecompromiso de ≈ 35 %, mitigado porque la implementación la hace el asistente y Bryan solo revisa.
- **(S) Sprint 4 + Sprint 4b:** dividir en dos iteraciones (11/12–24/12 y 25/12–07/01) y desplazar el Sprint 5.
- **(T) Sprint 4 de 45 pts:** sin ventana previa; máximo riesgo de no cerrar.

### 10.4 Ajuste tras la respuesta del usuario (23/11/2026)

- **Guía de estilo aprobada:** paleta, Barlow Semi Condensed + Inter y logotipo provisional. El modo "Cabina" se difiere.
- **HT-14 se difiere al Sprint 5,** salvo tres piezas que son prerrequisito y se absorben en las historias que las necesitan:
  - El refresco y la precarga de catálogos van en HU-18, porque el precio por catálogo debe estar actualizado.
  - Quitar el clamp de hora y el piso de 0,1 h, junto con MSG-19, va en HU-18 (hora confiable).
  - La detección de updates rechazados va en HT-13 (el worker concilia). HT-13 pasa a 5 pts.
- **Se difieren con HT-14:**
  - JaCoCo + `test:rules` en el CI. **Riesgo: la DoD de cobertura sigue sin control automático un sprint más;** se medirá manualmente con JaCoCo en cada PR.
  - Refactor de `GuardarRegistroOperativoUseCase`.
  - Bug del doble `collect` en `SesionViewModel`.
  - Código muerto y correcciones del handover del Sprint 3.
- **Nuevo total del Sprint 4:** HU-17 5 + HU-18 13 + HU-19 5 + HT-13 5 + HU-20 8 + HU-06 3 + HT-09 parcial 3 = **42 pts**, todavía 17 sobre la capacidad.

### 10.5 Decisión final (24/11/2026)

El usuario acepta el **Sprint 4 de 42 pts** dentro del período 11/12–24/12, consciente del sobrecompromiso. La implementación la hace el asistente y Bryan revisa. El trabajo se ejecuta por fases en ramas apiladas, con auditoría al cierre de cada fase y una auditoría total al final.

| Fase | Rama | Historia | Pts |
| :--- | :--- | :--- | :--- |
| 1 | `feature/sp4-sync-segundo-plano` | HT-13 (+ detección de updates rechazados) | 5 |
| 2 | `feature/sp4-sistema-diseno` | HU-20a: sistema de diseño móvil (tema, tipografía, componentes, barra de sync) | — |
| 3 | `feature/sp4-procesar-jornada` | HT-09 parcial | 3 |
| 4 | `feature/sp4-control-sistemico` | HU-18 | 13 |
| 5 | `feature/sp4-gastos` | HU-06 | 3 |
| 6 | `feature/sp4-cierre-caja` | HU-19 | 5 |
| 7 | `feature/sp4-sesion-segura` | HU-17 | 5 |
| 8 | `feature/sp4-rediseno-ux` | HU-20b: aplicación del rediseño a móvil y web (HU-20 suma 8 pts entre 2 y 8) | 8 |
| 9 | — | Auditoría total + `handover-sprint-04.md` | — |
