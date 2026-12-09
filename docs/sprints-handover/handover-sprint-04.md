# Informe de Relevo Técnico — Sprint 4: Control sistémico, rendición de cuentas y sincronización en segundo plano

> **Documento vivo:** se actualizó al cerrar cada fase. Estado final: **las 9 fases completadas; sprint cerrado y auditado (24/11/2026).**

- **Período:** 11/12/2026 – 24/12/2026 (trabajo iniciado el 24/11/2026)
- **Desarrollador responsable:** Alejandro (`AlejandroR9AlphaCore`) con Claude Code; revisión y merge: Bryan (`papasfritasdev`)
- **Asistente IA utilizado:** Claude Code (Opus 5.5)
- **Puntos:** 42 comprometidos (sobre una capacidad de ~25, aceptado por el usuario). Fuente: `docs/sprints-handover/revision-sprint-03.md` §10.
- **Puntos completados:** 42 / 42 (la auditoría total de la Fase 9 no suma puntos)

---

## 1. Historias implementadas y estado

| Fase | ID | Título | Pts | Estado | Rama |
| :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | HT-13 | Sincronización en segundo plano + detección de updates rechazados | 5 | ✅ Completada | `feature/sp4-sync-segundo-plano` |
| 2 | HU-20a | Sistema de diseño móvil | — | ✅ Completada | `feature/sp4-sistema-diseno` |
| 3 | HT-09 (parcial) | `procesarJornada`: recálculo y horómetro | 3 | ✅ Completada | `feature/sp4-procesar-jornada` |
| 4 | HU-18 | Control sistémico de la captura | 13 | ✅ Completada | `feature/sp4-control-sistemico` |
| 5 | HU-06 | Gastos diarios | 3 | ✅ Completada | `feature/sp4-gastos` |
| 6 | HU-19 | Cierre de caja diario | 5 | ✅ Completada | `feature/sp4-cierre-caja` |
| 7 | HU-17 | Sesión offline segura | 5 | ✅ Completada | `feature/sp4-sesion-segura` |
| 8 | HU-20b | Rediseño de móvil y web | 8 | ✅ Completada | `feature/sp4-rediseno-ux` |
| 9 | — | Auditoría total del sprint | — | ✅ Completada | `feature/sp4-rediseno-ux` |

**Diferido al Sprint 5:**
- HU-10 y HU-11.
- Las alertas de HT-09.
- El GPS de HU-05.
- El modo "Cabina".
- La deuda HT-14 no imprescindible: JaCoCo y `test:rules` en el CI, el refactor de `GuardarRegistroOperativoUseCase`, el doble `collect` de `SesionViewModel`, el código muerto y las correcciones al handover del Sprint 3.

---

## 1.1 Auditoría total del sprint (Fase 9, 24/11/2026)

**Suites ejecutadas desde cero**, con `gradlew clean` y emuladores levantados por cada suite:

| Suite | Resultado |
| :--- | :--- |
| Android unit | **297/297** |
| Cobertura del dominio (JaCoCo) | **97,3 %** de líneas (mínimo exigido: 70 %) |
| Android instrumentadas (AVD Pixel_7 + emuladores) | **20/20** |
| Android lint | 0 errores. Quedan 2 avisos `PluralsCandidate` aceptados: el texto heredado "registro(s)" y "últimos 7 días", que es fijo |
| Security Rules | **98/98** |
| Functions unit / integración | **60/60** / **22/22** |
| Web unit / integración | **113/113** / **15/15**, `tsc` y `vite build` correctos |

**Restricciones de CLAUDE.md verificadas:**
- El paquete `domain` no importa Android, Compose, Firebase, Dagger ni `javax.inject`.
- No hay `add()` de Firestore: todo usa UUID v4 + `set()`.
- `allowBackup="false"`.
- Sin secretos versionados.
- Cobertura del dominio ≥ 70 %.

**Trazabilidad de las 5 observaciones del revisor:**

| Observación | Historia | Criterio verificado | Evidencia |
| :--- | :--- | :--- | :--- |
| 1. Sesión offline insegura | HU-17 | CA1 caducidad 72 h (parámetro), CA2 PIN PBKDF2 + Keystore con 5 intentos, CA3 baja → MSG-03 sin perder pendientes; política de baja y zona (D-7) | Fase 7: unit, reglas, integración y recorrido AVD completo (baja con un gasto offline aceptado y marcado) |
| 2. Discrecionalidad del operador | HU-18 | Hora confiable, horómetro fijado, Δ vs horas, correlativo, precio por catálogo, pausas con hora del sistema, sin preselecciones | Fase 4, y `procesarJornada` en la Fase 3 |
| 3. Rendición de cuentas exacta | HU-19 (+ HU-06) | Cuadre calculado, diferencia con motivo, día cerrado bloqueado; reglas que verifican la aritmética | Fases 5 y 6, con un cierre aceptado por las reglas en el AVD |
| 4. Sincronización solo con la app abierta | HT-13 | WorkManager con red, backoff, detección de updates rechazados | Fase 1 (instrumentada con la app cerrada) |
| 5. UX/UI de nivel corporativo | HU-20 | Sistema de diseño móvil, barra de sincronización, "Mis registros", web rediseñada, contraste y tamaños verificados | Fases 2 y 8 (AVD y Chrome sin interfaz) |

**Hallazgos de la auditoría total:**
1. **"0 despachos · 1 gastos" y textos similares** (lint `PluralsCandidate`). Se pasaron a plurales los conteos del cierre de caja, de la cuenta deshabilitada y del lector de pantalla del PIN.
2. **La CI no ejecuta cobertura, reglas ni instrumentadas.** Es la deuda HT-14 diferida al Sprint 5 por decisión del usuario. Mientras tanto, cada fase midió la cobertura con JaCoCo y corrió reglas e instrumentadas localmente.

**Decisiones pendientes del equipo:**
- **Aprobar los textos MSG-19 a MSG-34** (D-8). Están en `docs/messages-catalog.md` y en `web/src/domain/constants/messages.ts`.
- **Merge de la pila de ramas** (D-10), en este orden:
  1. `feature/sp4-base`
  2. `sync-segundo-plano`
  3. `sistema-diseno`
  4. `procesar-jornada`
  5. `control-sistemico`
  6. `gastos`
  7. `cierre-caja`
  8. `sesion-segura`
  9. `rediseno-ux`

  Cada rama contiene a la anterior; el commit WIP `ac2c2bc` está incluido y le sigue el commit final de la Fase 6.
- **Desplegar a producción en este orden:** reglas e índices, funciones (incluidos los 4 disparadores `marcarRevisionCuenta`) y `parametros/sistema` (`horasCaducidadSesionOffline`, `toleranciaHorometroHoras`). La app móvil va después.
- **Aviso a los operadores:** al actualizar la app se pedirá correo y contraseña una vez (MSG-34) para definir el PIN.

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

### Fase 2: HU-20a (sistema de diseño móvil, guía aprobada)
- **Tema** (`ui/theme/`):
  - `Color.kt`: paleta "Roca, acero y señalización" y colores de estado.
  - `Theme.kt`: esquema "Exterior" sin color dinámico ni modo oscuro del sistema.
  - `Type.kt`: Barlow Semi Condensed + Inter variable, con estilos de cifras tabulares.
  - `Dimensiones.kt`: 56/48 dp.
  - `Contraste.kt`: razón WCAG, verificada en pruebas.
- **Recursos:**
  - `res/font/`: Barlow Semi Condensed Medium/SemiBold/Bold e Inter variable (OFL).
  - `res/drawable/ic_ms_*`: 34 iconos Material Symbols Rounded, con contorno y relleno (Apache 2.0).
  - Licencias en `assets/licencias/`.
  - Ícono de la app con la marca provisional (talud ámbar sobre basalto).
  - Fondo de ventana arena.
- **Componentes** (`ui/componentes/`):
  - `BotonPrimario` (ámbar, 56 dp), `BotonSecundario`, `BotonPeligro`, `BotonTexto`.
  - `CampoTexto` (con modo contraseña) y `CampoNumerico` (−/+ de 56 dp; acepta coma o punto y guarda punto).
  - `CampoCalculado` (candado + "Calculado por el sistema").
  - `CampoSeleccion` (sin preselección: "Seleccione…").
  - `EtiquetaEstado` (Pendiente/Sincronizado/Rechazado/Observado), `MensajeEstado`, `EstadoVacio`, `IndicadorCarga`.
  - `TarjetaModulo`, `TarjetaSeccion`, `DialogoConfirmacion`, `DialogoAviso`.
  - `BarraSincronizacion`, `SilmayScaffold` (barra superior basalto + barra de sincronización), `LogoSilmay`/`MarcaTalud` e `IconosSilmay`.
- **Presentación:**
  - `presentation/comun/Formatos.kt`: hora America/Guayaquil, `1 234,5` y `USD 1 250,00`, normalización de entrada decimal.
  - `presentation/sincronizacion/ResumenSincronizacion.kt`: tono de la barra y `LocalBarraSincronizacion`, provisto por `SilmayNavHost`.
- **Pantallas:**
  - Login rediseñado.
  - Menú con tarjetas de módulo (se ocultan los módulos no implementados).
  - Apertura, Cierre y Despacho usan `SilmayScaffold`. Su contenido se rediseña en las Fases 4 y 8.
- **Sincronización** (dominio y datos):
  - `EstadoSincronizacion` (pendientes, rechazados, último envío).
  - `SincronizacionRepository.observarEstado` y `solicitarSincronizacion`.
  - La bitácora guarda la hora del último envío confirmado.
- **Deuda resuelta al pasar:**
  - `SesionViewModel` ya no depende de `ConciliadorSincronizacion` (capa de datos).
  - Se eliminó el doble `collect` de pendientes: un único `flatMapLatest` por usuario.
- **Pruebas:** Espresso 3.7.0 y `androidx.test.ext:junit` 1.3.0. La versión anterior falla en el AVD con Android 17 (`InputManager.getInstance`).

### Fase 3: HT-09 parcial (`procesarJornada`)
- `firebase/functions/src/procesarJornada.ts`:
  - Trigger v1 `onWrite` con `failurePolicy`.
  - `planificarProcesamiento` (pura): recálculo con redondeo half-even idéntico al móvil y motivos de revisión.
  - `procesarCierre`: transacción que relee la jornada, acumula el Δ recalculado en `maquinaria.horometroActual` y escribe `procesada`, `procesadaEn` y `validacionServidor`.
- `src/index.ts` la exporta.
- Pruebas:
  - `src/procesarJornada.test.ts`: 15 unitarias.
  - `test/integration/procesarJornada.integration.test.ts`: 6 contra el emulador, incluidas la reentrega, la concurrencia y valores alterados.
- Docs: `cloud-functions.md` §2.1 y `firebase-schema.md` §2.2.

### Fase 4: HU-18 (control sistémico, sin discrecionalidad del operador)

| CA | Cómo lo controla el sistema | Dónde |
| :--- | :--- | :--- |
| CA1 horómetro inicial | Referencia = máx(`maquinaria.horometroActual`, último cierre local); un valor distinto exige motivo (MSG-20) y marca revisión | `ObtenerHorometroReferenciaUseCase`, `IniciarJornadaUseCase`, reglas (`horometroAjustado` → motivo) |
| CA2 Δ horómetro vs horas | Efectivas − tol ≤ Δ ≤ brutas + tol (tol en `parametros/sistema`, 1 h por defecto); fuera de rango marca revisión en el móvil **y** en el servidor | `CalculadoraJornada.evaluarCoherenciaHorometro`, `procesarJornada` |
| CA3 hora confiable | Ancla = `iat` del token de Firebase (hora del servidor) + `elapsedRealtime`; reloj alterado > 5 min, o retroceso sin ancla, → `reloj-sospechoso`. Inicio, pausas, salida y despacho: hora del sistema, nunca digitada | `domain/tiempo/RelojConfiable.kt`, `data/tiempo/RelojConfiableAndroid.kt`, `TareasAlConectar` |
| CA4 correlativo | `secuenciaDispositivo` por instalación, persistente, seguro ante concurrencia; se libera si el guardado falla | `SecuenciaDispositivoPreferencias`; reglas exigen int ≥ 1 e inmutable |
| CA5 precio por catálogo | `valorUSD = cantidad × precio − descuento`; descuento solo con motivo (MSG-22/23); material sin precio (MSG-21); viajes enteros (MSG-26) | `CotizadorDespacho` (BigDecimal), reglas `valorDespachoCoherente` |
| Sin preselecciones | Máquina, frente, material, unidad, cliente, volqueta y método de cobro empiezan vacíos (MSG-24); tras guardar se limpia todo | `JornadaViewModel`, `DespachoViewModel`, `CampoSeleccion`/`SelectorOpciones` |
| Deducciones | "Pausar/Reanudar" con hora del sistema, persistidas al instante (ya no se pierden si se cierra la app); "es falla" la decide el catálogo; se guarda el ID del motivo | `PausarJornadaUseCase`, `ReanudarJornadaUseCase`, `ReglasPausa` |

- **También corregido** (deuda del Sprint 3 absorbida):
  - Se eliminaron el ajuste de hora de 2d55403 y el piso de 0,1 h. Una duración real menor a 6 min da MSG-19.
  - Catálogos: se descargan del servidor tras el login y al recuperar la red (`CatalogoRepository.actualizarDesdeServidor`, HU-07 CA2/CA4).
  - `Jornada`/`Despacho` ya no usan `System.currentTimeMillis()` por defecto en el dominio.
- **Mensajes nuevos:** MSG-19 a MSG-26 en `docs/messages-catalog.md`, `AppMessage` y `strings.xml`, **pendientes de tu aprobación (D-8)**.
- **Pantallas (sistema de diseño):**
  - `AperturaJornadaScreen`.
  - `JornadaEnCursoScreen`: reemplaza a `CierreJornadaScreen`; resumen, pausas, cierre en dos pasos con confirmación y cálculo del sistema.
  - `DespachoScreen`: valores calculados en vivo, descuento opcional con motivo.
  - Componentes nuevos: `SelectorOpciones` (se apila si el texto no cabe), `FilaInterruptor` y `CampoCalculado(compacto)`.
- **Servidor:**
  - Reglas: campos HU-18 de jornadas y despachos, aritmética del valor, catálogos con precio/`esFalla` y `toleranciaHorometroHoras`.
  - `procesarJornada`: coherencia Δ, `reloj-sospechoso` y `horometro-ajustado`.
  - `scripts/sembrar-catalogos.ts`: motivos con `esFalla` y "Otro"; precios de ejemplo solo en local.
- **Docs:** `firebase-schema.md` §2.2, §2.3, §2.10, §2.11 y `business-formulas.md` §1.2, §1.3, §5.

### Fase 5: HU-06 (gastos diarios)
- **Dominio:**
  - `Gasto` + `RubroGasto`: literales del esquema; `viáticos` lleva tilde, como exigen las reglas.
  - `DiaOperativo`: día en America/Guayaquil, independiente de la zona del teléfono.
  - `GastoRepository`.
  - `RegistrarGastoUseCase`: MSG-07 con `BigDecimal` a 2 decimales; MSG-24 para obligatorios; CA4 "otros" exige descripción; hora confiable y correlativo.
  - `ResumenGastos`: totales por método y rubro, en `BigDecimal`.
- **Datos:**
  - `GastoRepositoryImpl`: escucha en vivo con `MetadataChanges.INCLUDE`; el estado "Pendiente/Sincronizado" de cada registro sale de `hasPendingWrites`.
  - Consulta puntual para el cierre de caja.
- **Presentación:**
  - `GastosScreen`/`GastosViewModel`: totalizador del día (CA3), formulario sin preselecciones y lista del día con etiqueta de estado.
  - Módulo "Gastos diarios" habilitado en el menú.
- **Cambios de esquema** (para la rendición exacta, HU-19):
  - `metodoPago` nuevo (solo el efectivo sale de la caja).
  - `numeroComprobante` pasa a ser obligatorio.
  - Reglas e índices `gastos(userId, fechaHora)` y `despachos(userId, fechaHora)`.
- **`SelectorOpciones` mejorado:** una fila si cabe, luego 2 columnas y por último apilado.

### Fase 6: HU-19 (cierre de caja diario, rendición exacta)
- **Dominio:**
  - `CierreCaja`, `TotalesCaja` (por método, en `BigDecimal`) y `ResumenCaja` (efectivo esperado).
  - `CuadreCaja`: calcula con los registros del dispositivo, incluidos los no sincronizados; el saldo inicial es el saldo final del cierre anterior.
  - `ConsultarCajaDelDiaUseCase`.
  - `CerrarCajaUseCase`: el operador solo declara el efectivo contado y lo entregado. La diferencia la calcula el sistema y exige motivo desde 1 centavo (MSG-27); no se puede cerrar dos veces (MSG-28).
- **Bloqueo (CA3):** `RegistrarDespachoUseCase` y `RegistrarGastoUseCase` rechazan movimientos con la caja del día cerrada (MSG-28).
- **Datos:** `CierreCajaRepositoryImpl`, colección `cierresCaja` con UUID v4 + `set()`, y `DespachoRepository.listarDespachos` por rango.
- **Servidor:**
  - Reglas `cierresCaja`: aritmética completa, motivo obligatorio, entregado ≤ contado, listas de IDs que coinciden con las cantidades, inmutable salvo validación contable.
  - `registrarRechazo` acepta la colección `cierresCaja`; sin esto, un cierre rechazado nunca se habría podido auditar.
  - Índice `cierresCaja(userId, fecha)`.
- **Pantalla:** `CierreCajaScreen`, con cuadre calculado, diferencia en vivo, motivo, confirmación irreversible y vista del cierre ya hecho. Módulo "Cierre de caja" en el menú.
- **Mensajes:** MSG-27 y MSG-28, pendientes de aprobación (D-8).
- **Docs:** `firebase-schema.md` §2.13.

### Fase 7: HU-17 (sesión offline segura)
- **Dominio** (`domain/seguridad`, puro Kotlin, 100 % de líneas cubiertas salvo una):
  - `EstadoSesionLocal`, `AlmacenSesionSegura`, `ProtectorPin`, `GuardiaCaptura` y `PoliticaPin` (4–6 dígitos, sin "1111"/"1234"/"9876", 5 intentos).
  - `GestorSesionSegura`:
    - Acceso al reabrir: PIN, contraseña o cuenta deshabilitada.
    - Login exitoso, definición y verificación del PIN (comparación en tiempo constante y PBKDF2 fuera del hilo principal).
    - Revalidación con el servidor.
    - Caducidad parametrizable, que detecta el reloj atrasado.
- **Guardia de captura:** `IniciarJornada`, `RegistrarDespacho`, `RegistrarGasto` y `CerrarCaja` reciben `GuardiaCaptura`. Con la sesión caducada responden MSG-29; con la cuenta de baja, MSG-03; con la sesión revocada, MSG-34. Cerrar una jornada abierta y sincronizar siguen permitidos.
- **Datos:**
  - `ProtectorPinPbkdf2`: PBKDF2-HMAC-SHA256, 120 000 iteraciones, sal de 16 bytes.
  - `CifradorKeystore`: AES-256-GCM con clave en el Android Keystore.
  - `AlmacenSesionKeystore`: estado entero cifrado; un archivo alterado se descarta y exige login.
  - `AuthRepository.revalidarConServidor()`: token forzado y perfil `Source.SERVER`, con resultado Vigente, Desactivada, Revocada o SinRed.
  - `TareasAlConectar` revalida **antes** del ancla de hora y avisa si el SDK pierde la sesión.
- **Presentación:**
  - `SesionViewModel` con los estados `SolicitarPin`, `ConfigurarPin`, `RequiereContrasena(aviso)` y `CuentaDesactivada(uid)`.
  - `PinScreen` con teclado propio de 64 dp; `CuentaDesactivadaScreen` sin "Cerrar sesión", para conservar los pendientes.
  - Aviso en el login y rutas `pin`, `pin-crear` y `cuenta-desactivada`.
- **Servidor (D-7):**
  - `gestionarUsuario` escribe `fechaBaja` (y la elimina al reactivar), y `zonaAnterior` + `fechaCambioZona`.
  - Reglas: `puedeCapturar()` = cuenta activa **o** captura previa a la baja; `zonaDeCapturaValida()` acepta la zona anterior para lo previo al cambio. El titular lee sus registros aunque esté de baja, para evitar falsos rechazos. Parámetro `horasCaducidadSesionOffline` (entero 1–720).
  - Disparadores `marcarRevisionCuenta` (4 colecciones) → `revisionesCuenta/{coleccion}_{id}`, sin modificar el registro.
- **Mensajes:** MSG-29 a MSG-34, pendientes de aprobación (D-8).
- **Docs:** `firebase-schema` §2.1, §2.11 y §2.14; `sync-protocol` §5; `cloud-functions`; `messages-catalog`.

### Fase 8: HU-20b ("Mis registros" en el móvil y rediseño web)
- **Móvil, "Mis registros":**
  - Dominio: `RegistroPropio`, `EstadoEnvio`, `EntradaRegistro` (`Guardado` o `RechazoSinDatos`) y `ClasificadorRegistros`. El rechazo prevalece sobre el pendiente; un alta rechazada se lista con la constancia de la bitácora porque el SDK revierte el documento.
  - `ConsultarMisRegistrosUseCase`: últimos 7 días operativos; se recalcula cuando cambia la bitácora.
  - Datos: `MisRegistrosRepositoryImpl`, que lee la caché local (funciona sin red) con nombres de material del catálogo. `SincronizacionRepository.observarPendientesIds` y `descartarRechazado`; `BitacoraPendientes.descartarRechazado`.
  - Pantalla `MisRegistrosScreen`: filtros con conteo, tarjetas con icono, etiqueta de estado (icono + texto), explicación del rechazo y "Quitar de la lista" con confirmación. Módulo en el menú.
  - Con rechazados, **la barra de sincronización abre "Mis registros"** (`DatosBarraSincronizacion.onVerRegistros`), como pide la guía §5.
- **Web, rediseño corporativo** (guía aprobada):
  - `styles.css` reescrito con tokens: paleta Roca, acero y señalización; Barlow Semi Condensed + Inter **autoalojadas** en `public/fonts`, con sus licencias.
  - Menú lateral `grafito-800` con logotipo, iconos Material Symbols (los mismos trazos del móvil, `src/ui/Icono.tsx`) e indicador ámbar del módulo activo.
  - Inicio con tarjetas de módulo y estado vacío para los módulos futuros.
  - Login con banda de marca; tablas con cabecera `acero-700`, filas de 48 px, cifras a la derecha y semáforo de flota con texto (operativa en verde, mantenimiento en ámbar, inactiva en rojo).
  - Formato `2 500,0 h` igual al del móvil (`src/ui/formatos.ts`).
  - Foco visible de doble anillo; diseño adaptable bajo 900 px.
  - Se mantuvieron los nombres de clase, así que las páginas existentes no cambiaron su lógica.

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

### Fase 2 (24/11/2026)

| Verificación | Resultado |
| :--- | :--- |
| Android unit | **172/172** (154 + 18 nuevas: contraste WCAG de todos los pares de uso, formatos, tono de la barra, paso −/+, estado de sincronización por usuario, último envío) |
| Cobertura del dominio (JaCoCo) | **97,2 %** de líneas |
| Instrumentadas en el AVD | **14/14**: 9 de componentes (alturas ≥ 56/48 dp, textos de la barra en sus 4 tonos, −/+ y coma decimal, campo calculado sin `SetText`, selector sin preselección, contraseña, barra solo con sesión), 4 de sincronización y 1 de ejemplo |
| Auditoría visual en el AVD | Capturas del login, del menú (login real contra el emulador) y de Despacho en modo avión ("Sin señal · sin pendientes") |

**Hallazgos de la auditoría corregidos antes del commit:**
1. El `IconButton` de Material 3 mide 40 dp; el área táctil se amplía a 48 de forma invisible. Se fijó en 48 dp en "Volver" y "Mostrar contraseña", que es lo que exige la guía.
2. `DecimalFormat` con `double` redondeaba 12,345 a 12,34. Ahora usa `BigDecimal.valueOf`.

**Pendiente para fases siguientes:**
- Rediseño interno de Apertura, Cierre y Despacho (Fases 4 y 8).
- `alerta_pendientes_mensaje` y `despacho_error_campos` pasan al catálogo MSG (D-8).
- Se pueden borrar los `mipmap-*dpi/*.webp` heredados, que no se usan con minSdk 26.

### Fase 3 (24/11/2026)

| Verificación | Resultado |
| :--- | :--- |
| Functions unit | **50/50** (35 + 15) |
| Functions integración (emulador) | **19/19** (13 + 6): acumula y marca; reentrega sin doble suma; 2 jornadas en paralelo suman ambas; valores alterados marcados con el Δ recalculado; jornada abierta ignorada; máquina inexistente sin bucle |
| Reglas | **78/78** (sin cambios) |
| Prueba de punta a punta en el emulador de Functions (trigger real) | Jornada cerrada escrita en el emulador → procesada sola, coherente y horómetro 500 → 507,5; la autoescritura termina en 3 ms por la guardia |

**Hallazgos de la auditoría corregidos antes del commit:**
1. **Error real que solo apareció con el trigger desplegado en el emulador:** `instanceof admin.firestore.Timestamp` fallaba porque, en ese runtime, `admin.firestore` es un proxy sin `Timestamp`. Ahora se detecta por interfaz y hay una prueba unitaria.
2. **Sin reintentos**, un evento fallido dejaba la jornada sin procesar para siempre (se vio en el emulador). Se activó `failurePolicy`, que es seguro por la idempotencia.
3. **El pseudocódigo de `cloud-functions.md` tenía dos fallos:** leía `after` fuera de la transacción (doble suma ante una reentrega) y sumaba el Δ del cliente. Ninguno se replicó.

**Para el Sprint 5:** un barrido programado que reprocese las jornadas `cerrada` + `procesada == false` antiguas, como red de seguridad adicional a los reintentos.

### Fase 4 (24/11/2026)

| Verificación | Resultado |
| :--- | :--- |
| Android unit | **227/227** (172 + 55: hora confiable, apertura, pausas, cierre, cotizador, despacho, reloj y secuencia persistentes, tareas al conectar, repositorios, ViewModels) |
| Cobertura del dominio (JaCoCo) | **97,4 %** de líneas (usecase 97 %, model 98 %, tiempo 100 %, sync 100 %) |
| Instrumentadas (AVD + emuladores) | **14/14** |
| Reglas | **84/84** (78 + 6 de HU-18) |
| Functions unit / integración | **54/54** / **20/20** |
| Recorrido real en el AVD (login real contra emuladores con catálogos sembrados) | Apertura sin preselecciones (MSG-24 al intentar), referencia 2 500,0 h con candado, coma decimal normalizada → pausa por falla crítica (selector, descripción) sincronizada por el servidor (revisión 2) → reanudar → MSG-12 legítimo con una jornada de 7 min → cierre: diálogo con el cálculo del sistema → sellado: **`procesarJornada` procesó la jornada (revisión 4, coherente, falla crítica) y el horómetro de EX-01 pasó a 2 500,3** → despacho: precio 15,00 USD/m³, valor 187,50, descuento 7,50 → MSG-22 sin motivo → guardado aceptado por las reglas (correlativo 2) y formulario limpio |

**Hallazgos de la auditoría corregidos antes del commit:**
1. **MSG-19 se evaluaba sobre la duración ya redondeada:** 5,4 min pasaban como 0,1 h, mientras el mensaje dice "6 minutos". Ahora se compara la duración real; hay una prueba de 5 min 50 s.
2. **"Moderada" y "Transferencia" se partían en dos líneas** en el selector. Ahora el selector mide el texto real y, si no cabe, apila las opciones a ancho completo.
3. **La banda "Complete los campos" seguía visible tras completarlos.** Ahora cualquier cambio la retira, y las marcas por campo se mantienen.
4. **En el diálogo de cierre, la leyenda le quitaba ancho a la etiqueta.** Ahora `CampoCalculado(compacto)` muestra solo el candado y una leyenda común arriba.
5. **El fixture instrumentado de jornada no traía `controlTiempo`:** la regla nueva rechazó la apertura. Era la prueba, no la app; se corrigió el fixture.

**Limitaciones y notas:**
- La prueba de reloj alterado se cubre con pruebas unitarias y de integración. En el AVD no se puede cambiar la hora sin root.
- Los precios reales de los materiales los define la administración. Hasta HU-16 (catálogos web, Sprint 5) se cargan con el script; sin precio, el despacho se bloquea con MSG-21.
- Una jornada abierta con la versión del Sprint 3 (sin `secuenciaDispositivo`/`controlTiempo`) no se puede cerrar con la app nueva, porque las reglas lo impiden. Solo afecta datos de desarrollo.
- `GuardarRegistroOperativoUseCase` sigue sin uso (deuda HT-14, Sprint 5). Los casos de uso de jornada y despacho validan sesión y rol por su cuenta.

### Fase 5 (24/11/2026)

| Verificación | Resultado |
| :--- | :--- |
| Android unit | **239/239** (227 + 12) |
| Instrumentadas | **15/15** (14 + selector: sin preselección, selección única, ≥ 56 dp) |
| Reglas | **85/85** (84 + comprobante obligatorio, método de pago y control sistémico de gastos) |
| Recorrido en el AVD | Gasto en **modo avión** → total del día USD 45,50 al instante, etiqueta "Pendiente", barra "Sin señal · 1 pendiente" y formulario limpio → al reconectar: "Sincronizado", barra "Todo sincronizado · último envío 08:26" y documento aceptado por las reglas en el servidor |

**Hallazgo de la auditoría corregido:** los 4 rubros apilados ocupaban 4 × 56 dp. El selector ahora prueba primero una grilla de 2 columnas, más compacta y sin partir palabras.

### Fase 6 (24/11/2026)

| Verificación | Resultado |
| :--- | :--- |
| Android unit | **255/255** (+16: cuadre, cierre, MSG-27/28, bloqueo de despacho y gasto, repositorio, ViewModel) |
| Cobertura del dominio | **97,2 %** de líneas |
| Instrumentadas | **15/15** |
| Reglas | **92/92** (+7 de `cierresCaja`) |
| Functions unit | **55/55** (+ `cierresCaja` como colección auditable) |
| Recorrido en el AVD | Despacho en efectivo de 180 + gasto en efectivo de 40 → esperado 140,00 → contado 135 → diferencia −5,00 calculada en vivo y motivo exigido → entregado 130 → confirmación → **cierre aceptado por las reglas en el servidor** (saldo final 5,00) → un gasto posterior queda bloqueado con MSG-28 |

**Hallazgos de la auditoría corregidos antes del commit:**
1. **La pantalla del cierre mostraba el efectivo contado y lo entregado como "Calculado por el sistema",** pero son valores declarados. En un módulo de rendición de cuentas eso es falso. Se agregó `CampoCalculado(declarado)`, con icono de persona y "Declarado por el operador".
2. **La etiqueta "Pendiente" del cierre se confundía** con el estado de sincronización. Ahora dice "Pendiente de validación del contador".
3. **El motivo aparecía sin rótulo** y las etiquetas largas se partían. Ahora el motivo lleva "Motivo:" y la lista usa la variante compacta con una leyenda común.
4. **Mi ayudante del recorrido tocaba el título "Registrar despacho" en lugar del botón**, que estaba fuera de la pantalla. Era un error del ayudante, no de la app.

**Limitaciones:**
- El cierre es del día operativo actual: un día no cerrado no se puede cerrar después de la medianoche (se evaluará en el Sprint 5 con el contador).
- La unicidad "un cierre por usuario y día" se garantiza en el dispositivo, como la jornada única. Dos teléfonos del mismo operador podrían cerrar el mismo día; la web lo detectará en el Sprint 5.
- Las reglas no pueden impedir un despacho con fecha de un día ya cerrado (los IDs son UUID). La app lo bloquea y el contador ve los movimientos posteriores al cierre.

### Fase 7 (24/11/2026)

| Verificación | Resultado |
| :--- | :--- |
| Android unit | **289/289** (+34: gestor, PBKDF2 con el vector de RFC 7914, PIN, sesión, revalidación, guardia en 4 casos de uso) |
| Cobertura del dominio | **97,4 %** de líneas (`domain.seguridad` 93/94) |
| Instrumentadas | **19/19** (+4: almacén cifrado con el Keystore real; no deja nada en claro y detecta alteraciones) |
| Reglas | **98/98** (+6: baja, cambio de zona, lectura del titular, parámetro) |
| Functions unit / integración | **60/60** / **22/22** (`marcarRevisionCuenta`; `fechaBaja` y `zonaAnterior` en `gestionarUsuario`) |
| Recorrido en el AVD | Login → PIN trivial rechazado (MSG-30) → confirmación distinta (MSG-31) → PIN creado → reapertura con PIN → fallos con intentos restantes, que **persisten entre reinicios** → quinto fallo → login con MSG-33 → gasto **sin red** → **baja en el servidor** → red de vuelta → el gasto previo a la baja es **aceptado** y queda en `revisionesCuenta` (motivo `baja`), sin falso rechazo → al reabrir: MSG-03, captura bloqueada, "Todos sus registros ya fueron enviados" → login aún deshabilitado: MSG-03 → reactivación → login → PIN nuevo → menú |

**Hallazgos de la auditoría corregidos antes del commit:**
1. **Con la cuenta deshabilitada, al reabrir se veía un login vacío, sin MSG-03.** El primer token forzado, que era el del ancla de hora, recibía `USER_DISABLED` y Firebase cerraba la sesión del SDK antes de la revalidación. Ahora se revalida primero. Además, si el SDK pierde la sesión sin un logout voluntario, el estado local cifrado decide la pantalla: MSG-03 o MSG-34.
2. **El gasto aceptado de una cuenta recién dada de baja aparecía como "rechazado".** El conciliador lo verifica leyéndolo, y las reglas solo dejaban leer a cuentas activas. Es la deuda heredada anotada en la Fase 1. Se resolvió con `esTitularMovil()`: el titular lee sus registros, solo con un token aún vigente.
3. **Carrera al arrancar:** una baja informada mientras se resolvía la pantalla inicial se ignoraba. Ahora se reaplica el último estado local.
4. **`marcarRevisionCuenta` no modifica el registro marcado:** escribir en el documento habría roto los reintentos idempotentes del móvil (`isIdempotentRetry`).

**Limitaciones:**
- La revalidación ocurre al iniciar sesión, al reabrir la app o al recuperar la red, como máximo cada 10 min. Una baja se detecta en ese plazo.
- La caducidad CA1 se verificó con pruebas unitarias del reloj: esperar 72 h en el AVD no es viable. Usa la hora confiable de HU-18, y con el reloj del equipo atrasado bloquea.
- Lo capturado **después** de la baja, o con el token ya vencido, no puede subir: las reglas lo rechazan o el SDK no tiene credenciales. Queda en el equipo, que la pantalla pide entregar a la administración. Una reactivación temporal permite enviarlo y queda marcado en `revisionesCuenta`.
- Si otro usuario inicia sesión en el mismo equipo, el estado local de la cuenta anterior se reemplaza. Sus escrituras pendientes siguen en la cola del SDK de esa cuenta.

### Fase 8 (24/11/2026)

| Verificación | Resultado |
| :--- | :--- |
| Android unit | **297/297** (+8: clasificador, consulta reactiva, ViewModel, descarte en bitácora) |
| Cobertura del dominio | **97,3 %** de líneas |
| Instrumentadas | **20/20** (+1: la barra con rechazados abre "Mis registros") |
| Web | **113/113** pruebas, `tsc` sin errores, `vite build` correcto |
| Recorrido en el AVD | Gasto **sin red** → "Mis registros" lo muestra **Pendiente** → la zona cambia en el servidor → red de vuelta → el alta es **rechazada** (auditada como `PERMISSION_DENIED`) y aparece **Rechazado** con su explicación → tocar la barra abre "Mis registros" → "Quitar de la lista" con confirmación → "Sin registros · Todo sincronizado" |
| Recorrido web (Chrome sin interfaz vía CDP, 1440 px y 820 px) | Login, inicio, maquinaria, usuarios y módulo pendiente. Ningún control < 40 px ni botón sin nombre accesible |
| Contraste WCAG (calculado) | Texto ≥ 5,58:1 en todos los pares nuevos (menú 11,9; estados 5,6–6,8; cabecera de tabla 13,4; deshabilitado 6,5). Foco: basalto 18:1 sobre arena y ámbar 8,9:1 sobre grafito |

**Hallazgos de la auditoría corregidos antes del commit:**
1. **La prueba de paridad del catálogo de mensajes web fallaba desde la Fase 4:** MSG-19 a MSG-34 estaban en `messages-catalog.md` pero no en `web/src/domain/constants/messages.ts`. Las auditorías de las Fases 4 a 7 no corrieron la suite web, y la Fase 9 la incluye siempre. Corregido; los mensajes quedan pendientes de aprobación (D-8).
2. **Foco ámbar sobre fondo claro: 1,63:1**, por debajo del 3:1 de WCAG 1.4.11. Ahora es un doble anillo con contorno basalto.
3. **Tabla de maquinaria:** la columna de acciones se cortaba en 1440 px; `display: flex` en la celda rompía la tabla; "PBA-1234" se partía en el guion. Corregido con celdas en una línea, contenedor desplazable y acciones como celda de tabla.
4. **En pantalla angosta**, el menú lateral reservaba unos 200 px vacíos (la grilla estiraba la fila); **en el login**, la tarjeta se estiraba a toda la altura.
5. **"Requiere mantenimiento" se mostraba en verde.** El semáforo pasa a ámbar, con texto.
6. **Las horas salían como `2500.0 h`.** Ahora usan el formato de RNF-24 (`2 500,0 h`), con la misma regla de redondeo que el móvil.

**Limitaciones:**
- Un alta rechazada solo conserva en el equipo su colección, ID y momento: el SDK revierte el documento. La tarjeta muestra "Gasto · 7210B35D" sin monto. Guardar un resumen en la bitácora al capturar quedaría para el Sprint 5.
- "Mis registros" muestra lo guardado en **este** equipo; la vista consolidada por operador es web (monitoreo, Sprint 5).
- La verificación con Accessibility Scanner y axe (guía §9) se sustituyó por pruebas automáticas equivalentes: tamaños mínimos, nombres accesibles y contraste calculado. Conviene una pasada manual con esas herramientas antes de la entrega.

---

### Arreglos posteriores a la QA manual (01/12/2026)
Ramas apiladas sobre `feature/sp4-pruebas-manuales`, en este orden: `fix/hu02-edicion-sin-contrasena` → `fix/hu18-tope-horometro` → `fix/hu19-integridad-caja` → `fix/hu18-reloj-y-revalidacion`. El detalle de cada arreglo está en [`registro-defectos-sprint-04.md`](registro-defectos-sprint-04.md).
- **DEF-01** (web no editaba ni daba de baja sin contraseña): corregido en el cliente y en el servidor.
- **DEF-02** (horómetro inflable): el servidor retiene el exceso (`deltaRetenido`), el cierre exige motivo (MSG-37) y la apertura no baja del oficial (MSG-35) ni salta más de 24 h (MSG-36, `parametros/sistema.topeAjusteHorometroHoras`).
- **DEF-04 y DEF-05** (doble cierre de caja, saldo en 0 y dos jornadas abiertas): índices de unicidad `cierresCajaDia` y `jornadaAbierta` escritos en el mismo lote, más lecturas del servidor primero.
- **Despliegue:** las reglas nuevas exigen el índice en el mismo lote, así que una app anterior a estos arreglos ya **no** puede abrir jornadas ni cerrar caja. Hay que desplegar las reglas y la app juntas.
- **DEF-03 y OBS-08** (08/12, `fix/hu18-reloj-y-revalidacion`, apilada sobre `fix/hu19-integridad-caja`): un reloj adelantado sin ancla se marca `reloj-sospechoso` (adelanto contra el reloj monotónico, o pérdida de la hora del servidor tras reiniciar). El servidor marca `hora-futura` y limita el tope del horómetro a las horas hasta la recepción. La cuenta se revalida al volver a la app, cada 10 min con ella abierta y en cuanto el servidor rechaza una escritura.
- **Pendiente:** aprobar MSG-35 a MSG-37 (D-8); DEF-02 (d), la bandeja web de revisión (HU-15); DEF-04 (c) y (d), continuidad del saldo y registros posteriores al cierre en el servidor. Repetir a mano HO-07 y la prueba 12 del plan corto (OBS-08) con esta rama.

## 5. Puntos de integración y advertencias

- Toda escritura nueva del móvil debe pasar `MetadatosControl.revisionCliente`: 1 para altas, revisión actual + 1 para updates. Si no, las reglas la rechazan.
- Las pruebas de reglas usan `control()` con `revisionCliente: 1`. Los updates de jornada en las pruebas deben usar la revisión 2.
- Las pruebas instrumentadas que construyan `FirestoreRegistroOperativoRepository` deben pasar un `ProgramadorSincronizacion` falso, para no encolar WorkManager.
- Las pantallas nuevas deben usar `SilmayScaffold` (trae la barra de sincronización) y los componentes de `ui/componentes`. Sin colores ni tamaños sueltos; los textos van en `strings.xml`.
- Los campos numéricos guardan siempre punto decimal: los ViewModels pueden seguir usando `toDoubleOrNull()`.
- `maquinaria.horometroActual` ya avanza con cada cierre procesado: HU-18 puede usarlo como horómetro de referencia (junto con el último cierre local aún no sincronizado).
- Para leer el resultado del control en el servidor, usar `jornadas.validacionServidor` (la web lo mostrará en el Sprint 5).
- Todo caso de uso que **cree** un registro operativo debe recibir `GuardiaCaptura` (en producción, `GestorSesionSegura`) y consultarla tras validar la sesión (HU-17).
- Las pruebas de reglas que ejecutan `vitest -c vitest.rules.config.ts` contra un emulador ya levantado **borran sus datos** (`clearFirestore`): hay que volver a sembrar antes del recorrido en el AVD.
- Todo registro operativo nuevo (p. ej. gastos en la Fase 5, cierres de caja en la Fase 6) debe llevar `secuenciaDispositivo` (`SecuenciaDispositivoRepository.reservar()`, que se libera si el guardado falla) y `controlTiempo` (`RelojConfiable.marcar()`). La hora del evento nunca se digita.

---

## Protocolo de relevo humano (walkthrough)

La validación manual de los Sprints 3 y 4 se hace con dos documentos (rama `feature/sp4-pruebas-manuales`, solo documentación):

- **Guía de pruebas manuales:** [`guia-pruebas-manuales-sprint-04.md`](guia-pruebas-manuales-sprint-04.md). Incluye la preparación del entorno (emuladores `silmay-dev`, siembra, AVD Pixel_7 y Pixel_7a) y los bloques A–I con casillas, el MSG exacto esperado, dónde verificarlo y la evidencia que hay que guardar. Además: J, la aprobación de MSG-19 a MSG-34 (D-8); K, la matriz de las 5 observaciones del revisor; y L, las suites de la Fase 0.
- **Registro de defectos:** [`registro-defectos-sprint-04.md`](registro-defectos-sprint-04.md). Cada fallo lleva severidad, pasos, esperado frente a obtenido, evidencia, causa probable y arreglo propuesto. Los arreglos solo se implementan con aprobación y en una rama aparte.

**Fase 0 (24/11/2026), suites desde cero:** Android unit 297/297, dominio 97,31 %, lint con 0 errores, instrumentadas 20/20, reglas 98/98, Functions 60/60 y 22/22, Web 113/113 y 15/15, `tsc` y `vite build` correctos. La pila de ramas está en el orden de D-10. Las diferencias con este informe están en el registro (OBS-01 a OBS-04).
