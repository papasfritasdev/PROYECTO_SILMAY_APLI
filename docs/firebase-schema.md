# Esquema Canónico de Cloud Firestore — Sistema SILMAY

Este documento define las 12 colecciones de Cloud Firestore en la región `southamerica-east1`, especificando sus atributos, tipos de datos, llaves primarias y reglas de integridad.

---

## 1. Reglas Globales de Integridad y Tipado

- **ID de Documento Mandatorio:** Todo documento generado en clientes móviles (`jornadas`, `despachos`, `gastos`) debe usar como Document ID un **UUID v4** generado en el dispositivo y guardarse con `.document(uuidV4).set(...)`. Prohibido el uso de `.add()`.
- **Campos de Control Obligatorios:** Las tres colecciones operativas (`jornadas`, `despachos`, `gastos`) deben contener obligatoriamente estos 6 atributos:
  - `uuid` (string): Identificador único universal coincidente con el ID del documento.
  - `createdAtClient` (timestamp local): Fecha y hora exacta del guardado en disco en el dispositivo.
  - `syncedAtServer` (FieldValue.serverTimestamp()): Fecha y hora de recepción en la nube.
  - `userId` (string): UID del usuario autenticado autor del registro.
  - `deviceId` (string): Identificador único del dispositivo móvil emisor.
  - `zona` (string): Zona operativa heredada de la asignación del usuario (`zonaAsignada`).
  - `revisionCliente` (integer, HT-13): número de escrituras del móvil sobre el documento: `1` al crearlo y exactamente `+1` en cada actualización (las Security Rules lo exigen). Permite detectar tras sincronizar una actualización rechazada (revisión del servidor menor que la escrita). Los documentos anteriores a HT-13 no lo tienen y equivalen a `1`; Cloud Functions no lo modifica.

---

## 2. Inventario Canónico de las 12 Colecciones

### 2.1 Colección `usuarios`
Gestión de cuentas y perfiles autoritativos.
- `uid` (string, PK): Coincide con el UID de Firebase Authentication.
- `nombres` (string): Nombres y apellidos completos.
- `cedula` (string): Cédula ecuatoriana válida de 10 dígitos (única en el sistema).
- `telefono` (string): Teléfono de contacto (acceso restringido a Admin).
- `email` (string): Correo electrónico institucional único.
- `rol` (string enum): `'operador' | 'supervisor' | 'contador' | 'admin'` (asignado como Custom Claim).
- `tipoLicencia` (string | null): Tipo de licencia de conducir en caso de aplicar.
- `zonaAsignada` (string): Frente operativo asignado (ej. `'cantera-banos'`).
- `cargo` (string): Título o puesto de trabajo.
- `estado` (boolean): `true` (activo) o `false` (baja lógica / deshabilitado).
- `fechaBaja` (timestamp, opcional, Sprint 4, HU-17/D-7): la escribe `gestionarUsuario` al dar de baja la cuenta y la elimina al reactivarla. Las reglas aceptan de una cuenta dada de baja solo lo capturado antes (`createdAtClient < fechaBaja`), mientras su token siga vigente.
- `zonaAnterior` (string) y `fechaCambioZona` (timestamp), opcionales (Sprint 4, HU-17/D-7): los escribe `gestionarUsuario` al cambiar `zonaAsignada`. Las reglas aceptan la zona anterior solo para lo capturado antes del cambio.

### 2.2 Colección `jornadas`
Registro de turnos de maquinaria pesada.
- `uuid` (string, PK): UUID v4.
- `maquinaId` (string): Llave foránea que referencia al documento en `maquinaria`.
- `lugarId` (string): Llave foránea hacia `catalogos/lugares/items`.
- `horaInicio` (timestamp): Registro de inicio de la jornada.
- `horaSalida` (timestamp | null): Registro de fin (obligatorio `horaSalida > horaInicio`).
- `horometroInicial` (number, 1 decimal): Lectura de horómetro al iniciar.
- `horometroFinal` (number, 1 decimal | null): Lectura final (`horometroFinal > horometroInicial`).
- `horasBrutas` (number, 1 decimal | null): `horaSalida - horaInicio`.
- `horasRestadas` (number, 1 decimal): Sumatoria total de tiempos improductivos.
- `horasEfectivas` (number, 1 decimal | null): `horasBrutas - horasRestadas`.
- `deltaHorometro` (number, 1 decimal | null): `horometroFinal - horometroInicial`.
- `observaciones` (string | null): Comentarios del turno.
- `estado` (string enum): `'abierta' | 'cerrada'` (cerrada es inmutable desde el móvil).
- `tieneFallaCritica` (boolean): `true` si al menos una deducción tiene motivo de falla con severidad crítica.
- `notificadaFalla` (boolean): `false` por defecto; Cloud Functions la marca `true` tras generar la alerta.
- `procesada` (boolean): `false` por defecto; Cloud Functions la marca `true` tras acumular el horómetro.
- `procesadaEn` (timestamp, solo servidor): momento en que `procesarJornada` procesó el cierre.
- `validacionServidor` (map, solo servidor, Sprint 4): recálculo autoritativo de `procesarJornada`: `coherente` (bool), `motivos` (array de códigos: `horas-brutas-difieren`, `horas-restadas-difieren`, `horas-efectivas-difieren`, `delta-horometro-difiere`, `deduccion-invalida`, `restadas-superan-brutas`, `salida-no-posterior`, `horometro-final-no-mayor`, `horometro-inicial-difiere-de-maquina`, `maquina-inexistente`, `datos-incompletos`, `delta-supera-jornada`, `delta-inferior-a-horas-efectivas`, `reloj-sospechoso`, `horometro-ajustado` y `hora-futura`: un sello de inicio o salida posterior en más de 5 min a la recepción en el servidor (DEF-03)), `horasBrutas`, `horasRestadas`, `horasEfectivas`, `deltaHorometro`, `horometroMaquinaAntes`, `horometroMaquinaDespues`, `deltaAcumulado` y `deltaRetenido` (DEF-02: se suma a la máquina como máximo `horasBrutas + toleranciaHorometroHoras`; el exceso queda retenido para revisión. Con `hora-futura`, el tope usa las horas hasta la recepción en lugar de `horasBrutas`). Los valores capturados por el cliente no se modifican.
- `deducciones` (array of maps): Arreglo embebido de tiempos improductivos:
  - `id` (string): UUID v4 local.
  - `motivo` (string): ID o código del catálogo de motivos.
  - `duracionHoras` (number, 1 decimal): Duración mayor a cero.
  - `esFalla` (boolean): `true` si es falla mecánica/hidráulica/neumáticos.
  - `severidad` (string enum | null): `'leve' | 'moderada' | 'critica'`.
  - `descripcion` (string | null): Descripción detallada (mínimo 10 caracteres si es falla).
  - `coordenadas` (map | null): `{ lat: number, lng: number }` capturadas puntualmente.
  - `inicio` (timestamp | null, Sprint 4): inicio de la pausa ("Pausar"), con hora confiable.
  - `fin` (timestamp | null, Sprint 4): fin de la pausa ("Reanudar"); `null` mientras está en curso. `duracionHoras` lo calcula el sistema a partir de ambos (HU-18).
  - Nota: `motivo` guarda el **ID** del catálogo `motivos` (no el nombre) y `esFalla` se deriva del catálogo.
- **Control sistémico (HU-18, Sprint 4):**
  - `secuenciaDispositivo` (integer ≥ 1, inmutable): correlativo del dispositivo para detectar registros omitidos.
  - `controlTiempo` (map, inmutable): evidencia de la hora de inicio `{ fuente: 'servidor' | 'dispositivo', elapsedRealtimeMs, desfaseMs | null, sospechoso: bool }`.
  - `controlTiempoCierre` (map | null): igual para la hora de salida (obligatorio si `estado == 'cerrada'`).
  - `horometroReferencia` (number | null, inmutable): último horómetro conocido de la máquina al abrir.
  - `horometroAjustado` (bool, inmutable) y `motivoAjusteHorometro` (string | null, inmutable; obligatorio si se ajustó). El valor declarado no puede ser menor que `maquinaria.horometroActual` (MSG-35) ni superarla en más de `topeAjusteHorometroHoras` (MSG-36); lo valida el móvil (DEF-02).
  - `motivoExcesoHorometro` (string | null, DEF-02): obligatorio (no vacío) si `motivosRevision` contiene `delta-supera-jornada` (MSG-37); lo exigen las reglas.
  - `requiereRevision` (bool) y `motivosRevision` (array de códigos: `reloj-sospechoso`, `horometro-ajustado`, `delta-supera-jornada`, `delta-inferior-a-horas-efectivas`).
- Campos de control: `userId`, `deviceId`, `zona`, `createdAtClient`, `syncedAtServer`, `revisionCliente`.

### 2.3 Colección `despachos`
Registro offline de ventas y salidas de material pétreo.
- `uuid` (string, PK): UUID v4.
- `materialId` (string): Referencia a `catalogos/materiales/items`.
- `unidadMedida` (string enum): `'m3' | 'viajes'`.
- `cantidad` (number): Cantidad despachada (`> 0`).
- `clienteId` (string): Referencia a `catalogos/clientes/items`.
- `volquetaId` (string): Referencia a `maquinaria` donde `tipoEquipo == 'volqueta'`.
- `lugarId` (string): Frente de extracción de origen.
- `metodoCobro` (string enum): `'efectivo' | 'transferencia' | 'credito'`.
- `valorUSD` (number, 2 decimales): Monto total facturado o pactado (`> 0`).
- `fechaHora` (timestamp): Momento de la emisión.
- `estadoValidacion` (string enum): `'pendiente' | 'validado' | 'observado'`.
- `validadoPor` (string | null): UID del Contador que revisó el registro.
- `fechaValidacion` (timestamp | null): Fecha de la validación contable.
- `comentarioValidacion` (string | null): Justificación (obligatoria si es `'observado'`).
- **Valor calculado por el sistema (HU-18 CA5, Sprint 4):**
  - `precioUnitarioUSD` (number > 0): precio del catálogo de materiales para la unidad elegida.
  - `valorCatalogoUSD` (number > 0): `cantidad × precioUnitarioUSD`, redondeado a 2 decimales.
  - `descuentoUSD` (number ≥ 0 y < `valorCatalogoUSD`) y `motivoDescuento` (string | null, obligatorio si hay descuento).
  - `valorUSD = valorCatalogoUSD − descuentoUSD`. Las reglas verifican la aritmética (±0,005) y que los `viajes` sean enteros.
  - `secuenciaDispositivo` (integer ≥ 1) y `controlTiempo` (map), como en `jornadas`.
- Campos de control: `userId`, `deviceId`, `zona`, `createdAtClient`, `syncedAtServer`, `revisionCliente`.

### 2.4 Colección `gastos`
Captura de egresos de campo.
- `uuid` (string, PK): UUID v4.
- `rubro` (string enum): `'combustible' | 'viáticos' | 'repuestos' | 'otros'`.
- `descripcion` (string | null): Detalle del gasto (obligatorio si `rubro == 'otros'`).
- `montoUSD` (number, 2 decimales): Monto positivo (`> 0`).
- `numeroComprobante` (string, **obligatorio desde Sprint 4**): Número de nota de venta o factura física (rendición exacta, HU-19).
- `unidadId` (string): Maquinaria o volqueta receptora del gasto.
- `metodoPago` (string enum, Sprint 4): `'efectivo' | 'transferencia' | 'credito'`. Solo los pagos en efectivo salen del fondo de caja del operador (cierre de caja, HU-19).
- `secuenciaDispositivo` (integer ≥ 1) y `controlTiempo` (map), como en `jornadas` (HU-18).
- `fechaHora` (timestamp): Momento del desembolso.
- `estadoValidacion` (string enum): `'pendiente' | 'validado' | 'observado'`.
- `validadoPor` (string | null), `fechaValidacion` (timestamp | null), `comentarioValidacion` (string | null).
- Campos de control: `userId`, `deviceId`, `zona`, `createdAtClient`, `syncedAtServer`, `revisionCliente`.

### 2.5 Colección `maquinaria`
Inventario unificado de equipos pesados y volquetas.
- `codigoInterno` (string, PK/Unique): Código de flota (ej. `'EX-01'`, `'VOL-03'`).
- `placa` (string | null, Unique): Placa vehicular (obligatoria en volquetas).
- `marca` (string), `modelo` (string).
- `tipoEquipo` (string enum): `'excavadora' | 'cargadora' | 'retroexcavadora' | 'tractocamión' | 'volqueta'`.
- `horometroBase` (number, 1 decimal): Horómetro con el que ingresó al sistema.
- `horometroActual` (number, 1 decimal): Horómetro acumulado actualizado por Cloud Functions o mantenimientos.
- `intervaloMantenimiento` (number): Horas de ciclo preventivo (ej. 250 o 500 horas).
- `proximoMantenimientoHoras` (number, 1 decimal): Umbral de parada técnica.
- `estado` (string enum): `'operativa' | 'requiere_mantenimiento' | 'inactiva'`.

### 2.6 Colección `mantenimientos`
Historial de servicios mecánicos preventivos o correctivos.
- `id` (string, PK): UUID v4.
- `maquinaId` (string): Referencia al documento en `maquinaria`.
- `fecha` (timestamp): Fecha del servicio ejecutado.
- `costoUSD` (number, 2 decimales): Valor total del mantenimiento.
- `repuestos` (array of strings): Lista de partes o consumibles sustituidos.
- `horometroServicio` (number, 1 decimal): Horómetro al momento del servicio.
- `nuevoLimite` (number, 1 decimal): `horometroServicio + intervaloMantenimiento` (se actualiza en `maquinaria.proximoMantenimientoHoras`).
- `realizadoPor` (string): Responsable del taller o mecánico.

### 2.7 Colección `notificaciones`
Alertas generadas automáticamente por Cloud Functions.
- `id` (string, PK): ID determinista generado en backend (`falla_{jornadaUuid}` o `maint_{maquinaId}_{horometro}`).
- `tipo` (string enum): `'falla_critica' | 'mantenimiento'`.
- `referenciaId` (string): ID de la jornada o de la maquinaria causante.
- `mensaje` (string): Descripción técnica de la alerta.
- `severidad` (string enum): `'advertencia' | 'critica'`.
- `fecha` (timestamp): Momento de emisión.
- `atendida` (boolean): `false` por defecto.
- `atendidaPor` (string | null): UID del Administrador que atendió la alerta.

### 2.8 Colección `conciliaciones`
Cierres mensuales de exactitud contable.
- `periodo` (string, PK): Formato `'YYYY-MM'`.
- `tipo` (string enum): `'despachos' | 'gastos'`.
- `registrosValidados` (number): Total de registros aprobados en el sistema.
- `eventosReales` (number): Conteo extraído de la bitácora física.
- `pReg` (number, 2 decimales): `(registrosValidados / eventosReales) * 100`.
- `contadorId` (string): UID del Contador actuante.
- `fecha` (timestamp): Momento de la conciliación.

### 2.9 Colección `consolidados`
Reportes gerenciales mensuales generados por Cloud Functions.
- `id` (string, PK): Formato `'periodo_YYYY_MM'`.
- `periodoInicio` (timestamp), `periodoFin` (timestamp).
- `totalesMaterial` (map of numbers): Sumatoria de m3/viajes por tipo de material.
- `ingresosPorCliente` (map of numbers): Facturación por cliente.
- `ingresosPorMetodo` (map of numbers): Desglose por efectivo, transferencia y crédito.
- `horasPorEquipo` (map of numbers): Horas acumuladas por máquina.
- `horasPorOperador` (map of numbers): Horas acumuladas por operador.
- `horasRestadasPorMotivo` (map of numbers): Tiempos improductivos clasificados.
- `gastosPorRubro` (map of numbers): Desglose financiero de egresos.
- `resultadoOperativo` (number, 2 decimales): Ingresos totales - Gastos totales.
- `generadoEn` (timestamp), `generadoPor` (string).
- `estado` (string enum): `'borrador' | 'aprobado'`.
- `aprobadoPor` (string | null), `fechaAprobacion` (timestamp | null).

### 2.10 Colección `catalogos/{tipo}/items`
Catálogos maestros del sistema (tipos: `materiales`, `clientes`, `lugares`, `rubros`, `motivos`).
- `id` (string, PK): Slug o ID único.
- `nombre` (string, Unique por tipo): Denominación del elemento.
- `activo` (boolean): `true` (vigente) o `false` (baja lógica; prohibido borrar registros).
- Solo `materiales` (HU-18 CA5, Sprint 4): `precioM3USD` y `precioViajeUSD` (number ≥ 0 | null), precio de venta por unidad. Sin precio para la unidad elegida, la app bloquea el despacho (MSG-21).
- Solo `motivos` (HU-18, Sprint 4): `esFalla` (boolean). La condición de falla la decide el catálogo, no el operador; sin el campo se usan los IDs `falla-mecanica`, `falla-hidraulica`, `neumaticos`.

### 2.11 Colección `parametros`
Configuraciones globales del sistema (documento único `sistema`).
- `umbralProximoMantenimiento` (number, rango 0.0 - 1.0): Por defecto `0.90`.
- `zonaHoraria` (string): Por defecto `'America/Guayaquil'`.
- `toleranciaHorometroHoras` (number > 0, opcional, Sprint 4): margen de coherencia Δ horómetro vs horas (HU-18 CA2). Por defecto `1.0`.
- `topeAjusteHorometroHoras` (number > 0, opcional, DEF-02): máximo que el horómetro declarado al abrir una jornada puede superar a la referencia. Por defecto `24.0`.
- `horasCaducidadSesionOffline` (integer 1–720, opcional, Sprint 4): horas sin validar la cuenta con el servidor tras las que el móvil bloquea la captura nueva (HU-17 CA1, D-5). Por defecto `72`.

### 2.12 Colección `auditoria`
Bitácora inmutable append-only gestionada exclusivamente por Cloud Functions.
- `id` (string, PK): ID autogenerado.
- `accion` (string): `'CREATE' | 'UPDATE' | 'PERMISSION_DENIED'`.
- `coleccion` (string): Nombre de la colección afectada.
- `documentoId` (string): ID del documento involucrado.
- `usuarioId` (string | null): UID del emisor de la petición.
- `detalle` (map): Metadatos adicionales o diff del cambio.
- `fecha` (FieldValue.serverTimestamp()): Marca de tiempo inalterable del servidor.

---

## 3. Índices Compuestos Mandatorios (`firestore.indexes.json`)

Para garantizar que las consultas web reactivas y los filtros multicriterio no fallen ni ejecuten escaneos globales:

1. **`jornadas`:** `userId` (ASC), `createdAtClient` (DESC)
2. **`despachos`:** `estadoValidacion` (ASC), `fechaHora` (DESC)
3. **`despachos`:** `clienteId` (ASC), `fechaHora` (DESC)
4. **`gastos`:** `rubro` (ASC), `fechaHora` (DESC)
5. **`jornadas`:** `maquinaId` (ASC), `horaInicio` (DESC)

### 2.13 Colección `cierresCaja` (Sprint 4, HU-19)
Cierre de caja diario del operador (rendición de cuentas). UUID v4 de cliente con `set()`; inmutable desde el móvil; el contador lo valida (Sprint 5, HU-13).
- `fecha` (string `AAAA-MM-DD`): día operativo en America/Guayaquil.
- `saldoInicialUSD` (number ≥ 0): `saldoFinalUSD` del cierre anterior del usuario (0 si no hay), calculado por el sistema.
- `cobradoEfectivoUSD`, `cobradoTransferenciaUSD`, `cobradoCreditoUSD` (number ≥ 0): despachos del día por `metodoCobro`.
- `gastosEfectivoUSD`, `gastosTransferenciaUSD`, `gastosCreditoUSD` (number ≥ 0): gastos del día por `metodoPago`.
- `cantidadDespachos`, `cantidadGastos` (integer) y `despachosIds`, `gastosIds` (array): registros que se cuadraron (el tamaño de cada lista debe igualar su cantidad).
- `efectivoEsperadoUSD` = `saldoInicialUSD + cobradoEfectivoUSD − gastosEfectivoUSD`.
- `efectivoContadoUSD` (number ≥ 0, **declarado** por el operador) y `diferenciaUSD` = contado − esperado.
- `motivoDiferencia` (string | null): obligatorio si `|diferenciaUSD| ≥ 0,01` (MSG-27).
- `entregadoUSD` (number, 0 ≤ entregado ≤ contado, **declarado**) y `saldoFinalUSD` = contado − entregado.
- Campos de validación contable (`estadoValidacion`, `validadoPor`, `fechaValidacion`, `comentarioValidacion`), control sistémico (`secuenciaDispositivo`, `controlTiempo`) y campos de control (`uuid`, `createdAtClient`, `syncedAtServer`, `userId`, `deviceId`, `zona`, `revisionCliente`).
- Las Security Rules verifican toda la aritmética (±0,005). Con la caja del día cerrada, la app no registra más despachos ni gastos con esa fecha (MSG-28).

### 2.14 Colección `revisionesCuenta` (Sprint 4, HU-17 / D-7)
Registros que llegaron al servidor desde una cuenta dada de baja, con la zona cambiada o inexistente. La escriben solo los disparadores `marcarRevisionCuenta` (Admin SDK) al crearse un documento en `jornadas`, `despachos`, `gastos` o `cierresCaja`; el registro original no se modifica, para no romper los reintentos idempotentes del móvil. Lectura: Admin y Contador.
- ID determinista `{coleccion}_{registroId}` (un reintento del disparador no duplica la marca).
- `coleccion`, `registroId`, `userId`, `zona`, `createdAtClient`: identifican el registro.
- `motivo` (string enum): `'baja' | 'cambio-zona' | 'usuario-inexistente'`.
- `fechaBaja`, `zonaAsignada`, `fechaCambioZona`: estado de la cuenta al marcar.
- `estado` (string): `'pendiente'` (la revisión del contador llega en el Sprint 5).
- `marcadoEn` (timestamp de servidor).


### 2.15 Índices de unicidad `jornadaAbierta` y `cierresCajaDia` (DEF-04, DEF-05)
Documentos de ID determinista que el móvil escribe **en el mismo lote** (`WriteBatch`) que el registro operativo. Si otro equipo (o la misma cuenta tras reinstalar la app) ya reservó el índice, las Security Rules rechazan el lote completo, y la conciliación lo muestra como rechazado. El registro conserva su UUID v4; el índice solo impide el duplicado.
- **`jornadaAbierta/{userId}`** `{ jornadaId, userId }`: una sola jornada abierta por operador (HU-04 CA4, MSG-14). Lo crea la apertura (`jornadas` en estado `abierta` exige que el índice apunte a ella tras el lote) y lo borra el cierre (una jornada pasa a `cerrada` solo si el índice deja de apuntar a ella). No se puede borrar mientras su jornada siga abierta. Lectura: titular, supervisor de la zona de la jornada, admin y contador.
- **`cierresCajaDia/{userId}_{fecha}`** `{ cierreId, userId, fecha, zona }`: un cierre de caja por operador y día operativo (HU-19 CA3). `cierresCaja` exige que el índice del día apunte al cierre tras el lote. Inmutable y sin borrado. Lectura: titular, supervisor de su zona, admin y contador.
- Un reintento del mismo lote reescribe el índice idéntico (se acepta). Las jornadas abiertas o los cierres anteriores a estos índices no los tienen; el cierre de una jornada sin índice se acepta igual.
- **Lecturas de control en el móvil:** jornada abierta, cierre del día, último cierre y despachos o gastos del día se consultan primero en el servidor (espera de 5 s) y, sin red, en la caché. Así una app reinstalada ve la jornada abierta y el saldo del día anterior.
