# Catálogo Oficial de Mensajes del Sistema SILMAY (UI y Validaciones)

Este catálogo define los textos literales que deben desplegarse en pantalla ante eventos de validación, errores y control de flujo.

> **Regla de Desarrollo:** Queda estrictamente prohibido que la aplicación móvil o la plataforma web muestren mensajes hardcodeados o inventados. Todo mensaje debe corresponder a esta tabla canónica.

---

| Código | Texto Exacto en Pantalla | Disparador / Origen Técnico | Módulos Asociados |
| :--- | :--- | :--- | :--- |
| **MSG-01** | `Credenciales no válidas. Revise su usuario o contraseña.` | Error en inicio de sesión (mensaje opaco sin revelar campo erróneo). | M7 (RF-01 / CU-01) |
| **MSG-02** | `Se requiere conexión a Internet para el registro inicial de su cuenta en este dispositivo.` | Primer login sin red en la aplicación móvil. | M7 (RF-04 / CU-01) |
| **MSG-03** | `Cuenta deshabilitada. Contacte con la administración de SILMAY.` | Intento de autenticación con una cuenta marcada como `estado: false`. | M7 (RF-03 / CU-01) |
| **MSG-04** | `Memoria insuficiente en el dispositivo para guardar el registro.` | Espacio de almacenamiento local lleno en el dispositivo móvil. | M2 (RF-13 / CU-02) |
| **MSG-05** | `El horómetro final no puede ser menor al horómetro inicial. Por favor verifique el tablero de la máquina.` | Inconsistencia en horómetro final durante el cierre de jornada (`horometroFinal <= horometroInicial`). | M1 (RF-09 / CU-03) |
| **MSG-06** | `La descripción de la novedad debe tener al menos 10 caracteres.` | Descripción de falla técnica o avería con longitud insuficiente (`length < 10`). | M1 (RF-08 / CU-04) |
| **MSG-07** | `Ingrese un valor monetario válido.` | Monto inválido o menor/igual a cero en registro de egreso operativo (`montoUSD <= 0`). | M3 (RF-14 / CU-05) |
| **MSG-08** | `No se encontraron despachos ni movimientos operativos registrados en el período seleccionado.` | Generación de consolidación mensual sin registros coincidentes en las fechas. | M6 (RF-25 / CU-10) |
| **MSG-09** | `Ya existe una unidad de maquinaria registrada con ese código/placa.` | Duplicidad en `codigoInterno` o `placa` al registrar maquinaria o volqueta. | M8 (RF-30 / CU-12) |
| **MSG-10** | `No existen movimientos que coincidan con los filtros seleccionados.` | Búsqueda o filtrado en grillas web de monitoreo sin resultados coincidentes. | M5 (RF-22 / CU-08) |
| **MSG-11** | `La hora de salida debe ser posterior a la hora de inicio de la jornada.` | Cierre de jornada con `horaSalida <= horaInicio`. | M1 (RF-09 / CU-03) |
| **MSG-12** | `Las horas restadas no pueden superar la duración de la jornada.` | Sumatoria de deducciones (`sum(horasRestadas) >= horasBrutas`). | M1 (RF-09 / CU-03) |
| **MSG-13** | `Esta plataforma no está habilitada para su rol.` | Intento de login de Operador/Supervisor en Web, o de Contador/Admin en Móvil. | M7 (RF-02 / CU-01) |
| **MSG-14** | `Tiene una jornada abierta. Finalícela antes de iniciar otra.` | Intento de abrir una nueva jornada cuando el operador ya tiene una en estado `abierta`. | M1 (RF-06 / CU-03) |
| **MSG-15** | `Registre un comentario para marcar el registro como Observado.` | Intento de guardar una observación financiera en contabilidad sin redactar justificación. | M5 (RF-24 / CU-09) |
| **MSG-16** | `Ya existe un registro con ese valor en el catálogo.` | Duplicidad de nombre al agregar un nuevo ítem en `catalogos/{tipo}/items`. | M8 (RF-32 / CU-13) |
| **MSG-17** | `Ya existe un usuario registrado con ese correo o cédula.` | Duplicidad de `email` o `cedula` al crear o actualizar una cuenta en `usuarios` (`gestionarUsuario` responde `already-exists`). Agregado en Sprint 2 por acuerdo del equipo (HU-02 CA2). | M7 (RF-05 / CU-11) |
| **MSG-18** | `No se pudo completar la operación. Intente nuevamente.` | Fallo inesperado del servidor o de red al guardar o autenticar (p. ej. `internal`, `unavailable`, `auth/network-request-failed` en web). Agregado en Sprint 2 por acuerdo del equipo. | M5–M8 (Web) |
| **MSG-19** | `La jornada debe durar al menos 6 minutos para poder cerrarse.` | Cierre de jornada con duración menor a 0,1 h (`horasBrutas < 0.1`). Reemplaza el piso de 0,1 h y el ajuste de hora del Sprint 3. Agregado en Sprint 4 (HU-18); **pendiente de aprobación del equipo** (decisión D-8). | M1 (RF-09 / CU-03) |
| **MSG-20** | `Indique el motivo por el que el horómetro difiere del último registrado para esta máquina.` | Apertura con horómetro inicial distinto al de referencia sin justificación (HU-18 CA1). Agregado en Sprint 4 (HU-18); **pendiente de aprobación del equipo** (decisión D-8). | M1 (RF-06 / CU-03) |
| **MSG-21** | `El material seleccionado no tiene precio registrado en el catálogo. Contacte con la administración.` | Despacho de un material sin precio de catálogo para la unidad elegida (HU-18 CA5). Agregado en Sprint 4 (HU-18); **pendiente de aprobación del equipo** (decisión D-8). | M2 (RF-11 / CU-02) |
| **MSG-22** | `Indique el motivo del descuento aplicado.` | Despacho con `descuentoUSD > 0` sin `motivoDescuento` (HU-18 CA5). Agregado en Sprint 4 (HU-18); **pendiente de aprobación del equipo** (decisión D-8). | M2 (RF-11 / CU-02) |
| **MSG-23** | `El descuento no puede ser negativo ni igualar o superar el valor del despacho.` | Descuento fuera de rango (`descuentoUSD < 0` o `>= valorCatalogoUSD`) (HU-18 CA5). Agregado en Sprint 4 (HU-18); **pendiente de aprobación del equipo** (decisión D-8). | M2 (RF-11 / CU-02) |
| **MSG-24** | `Complete todos los campos obligatorios para continuar.` | Formulario de captura con selecciones o datos obligatorios vacíos (sin preselección, HU-18). Agregado en Sprint 4 (HU-18); **pendiente de aprobación del equipo** (decisión D-8). | M1–M3 (Móvil) |
| **MSG-25** | `Ya hay una pausa en curso. Reanude el trabajo antes de registrar otra.` | Intento de registrar una pausa o novedad con otra pausa abierta (HU-18). Agregado en Sprint 4 (HU-18); **pendiente de aprobación del equipo** (decisión D-8). | M1 (RF-07 / CU-04) |
| **MSG-26** | `La cantidad en viajes debe ser un número entero.` | Despacho en `viajes` con cantidad decimal (business-formulas §5). Agregado en Sprint 4 (HU-18); **pendiente de aprobación del equipo** (decisión D-8). | M2 (RF-11 / CU-02) |
| **MSG-27** | `Indique el motivo de la diferencia entre el efectivo contado y el esperado.` | Cierre de caja con `|diferenciaUSD| ≥ 0,01` sin `motivoDiferencia` (HU-19 CA2). Agregado en Sprint 4 (HU-19); **pendiente de aprobación del equipo** (decisión D-8). | M3 (RF-15 / CU-05) |
| **MSG-28** | `La caja de este día ya fue cerrada. No se pueden registrar más cobros ni gastos con esta fecha.` | Despacho, gasto o segundo cierre en un día con caja cerrada (HU-19 CA3). Agregado en Sprint 4 (HU-19); **pendiente de aprobación del equipo** (decisión D-8). | M2–M3 (Móvil) |
| **MSG-29** | `Su sesión sin conexión caducó. Conéctese a Internet para seguir registrando; sus registros pendientes se seguirán enviando.` | Intento de crear un registro tras más de `horasCaducidadSesionOffline` horas (72 por defecto) sin validar la cuenta con el servidor, o con el reloj del equipo atrasado (HU-17 CA1). Agregado en Sprint 4 (HU-17); **pendiente de aprobación del equipo** (decisión D-8). | M1–M3 (Móvil) |
| **MSG-30** | `El PIN debe tener de 4 a 6 dígitos y no ser una secuencia simple (como 1111 o 1234).` | Definición de un PIN con formato inválido o trivial (D-6). Agregado en Sprint 4 (HU-17); **pendiente de aprobación del equipo** (decisión D-8). | M7 (Móvil) |
| **MSG-31** | `Los PIN ingresados no coinciden.` | Confirmación del PIN distinta del primero (D-6). Agregado en Sprint 4 (HU-17); **pendiente de aprobación del equipo** (decisión D-8). | M7 (Móvil) |
| **MSG-32** | `PIN incorrecto.` | PIN erróneo al reabrir la app; se muestran los intentos restantes (HU-17 CA2). Agregado en Sprint 4 (HU-17); **pendiente de aprobación del equipo** (decisión D-8). | M7 (Móvil) |
| **MSG-33** | `PIN bloqueado tras 5 intentos fallidos. Inicie sesión con su correo y contraseña (requiere conexión).` | Quinto fallo consecutivo del PIN (HU-17 CA2). Agregado en Sprint 4 (HU-17); **pendiente de aprobación del equipo** (decisión D-8). | M7 (Móvil) |
| **MSG-34** | `Por seguridad, inicie sesión con su correo y contraseña (requiere conexión).` | Sesión sin PIN (anterior a HU-17), revocada por el servidor u "Olvidé mi PIN". Agregado en Sprint 4 (HU-17); **pendiente de aprobación del equipo** (decisión D-8). | M7 (Móvil) |
| **MSG-35** | `El horómetro no puede ser menor que el último registrado para esta máquina.` | Apertura de jornada con un horómetro declarado menor que el oficial de la máquina (`maquinaria.horometroActual`; el horómetro no retrocede). Agregado en DEF-02 (01/12/2026); **pendiente de aprobación del equipo** (decisión D-8). | M1 (RF-07 / CU-04) |
| **MSG-36** | `El horómetro supera el máximo permitido sobre el último registrado. Verifique el tablero o comuníquese con su supervisor.` | Apertura con un horómetro declarado mayor que referencia + `topeAjusteHorometroHoras` (24 h por defecto). Agregado en DEF-02 (01/12/2026); **pendiente de aprobación del equipo** (decisión D-8). | M1 (RF-07 / CU-04) |
| **MSG-37** | `El motor marcó más horas que la jornada. Indique el motivo; el exceso quedará retenido hasta que se revise.` | Cierre con Δ horómetro > horas brutas + tolerancia sin `motivoExcesoHorometro`. Agregado en DEF-02 (01/12/2026); **pendiente de aprobación del equipo** (decisión D-8). | M1 (RF-09 / CU-04) |

---

## Implementación Técnica Recomendada

- **En Android (Kotlin):** Representar estos mensajes como un `enum class AppMessage(val code: String, val messageRes: Int)` referenciando `res/values/strings.xml` para soporte de UI en Jetpack Compose.
- **En Web (TypeScript):** Representar como un objeto inmutable de constantes tipadas `APP_MESSAGES[code]` dentro de `src/domain/constants/messages.ts`.