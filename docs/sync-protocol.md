# Protocolo de Persistencia y Sincronización Diferida (Offline-First) — SILMAY

Este documento especifica el pipeline técnico de seis etapas para la captura de datos en mina, almacenamiento local seguro y transmisión asíncrona hacia Firebase[cite: 4, 6].

---

## 1. Principio Arquitectónico Fundamental

> **Condición Normal:** En las canteras y frentes de trabajo de SILMAY, la ausencia de cobertura celular o Wi-Fi es la condición ordinaria de operación[cite: 4, 6]. 
> La aplicación Android debe ser 100% operativa en modo avión tras el primer inicio de sesión[cite: 5, 6]. La red actúa únicamente como un bus de transporte asíncrono y diferido[cite: 4, 6].

---

## 2. Pipeline de Transmisión de Datos en 6 Etapas

[Etapa 1: Captura Local]
↓ Validaciones de dominio en cliente (horas, horómetros, montos)
[Etapa 2: Persistencia Inmediata en Disco]
↓ Inserción atómica en caché del SDK con UUID v4 (Confirmación <= 2 s)
[Etapa 3: Cola y Transmisión Asíncrona (FIFO)]
↓ Monitor de red detecta enlace y vacía mutaciones con backoff exponencial
[Etapa 4: Barrera de Seguridad Server-Side]
↓ Security Rules validan JWT, Custom Claim 'role', titularidad y schema
[Etapa 5: Procesamiento Serverless]
↓ Cloud Function 'procesarJornada' recalcula horas y acumula horómetro
[Etapa 6: Consumo Web Reactivo]
Plataforma React recibe cambios vía TLS/WebSockets en tiempo real

*(Flujo de pipeline de seis etapas definido en la arquitectura técnica de SILMAY[cite: 4, 6]).*

---

## 3. Concurrencia, Idempotencia y Prevención de Conflictos (ADR-0004 y ADR-0005)

1. **Aislamiento por Titularidad de Dispositivo:**
   * No existen conflictos de edición concurrente entre operadores[cite: 4]. Cada registro operativo (`jornada`, `despacho`, `gasto`) es generado y firmado por un único terminal móvil y un único usuario[cite: 4, 6].
2. **Inmutabilidad de Registros Cerrados:**
   * Una vez que una jornada se marca como `estado: 'cerrada'` en el móvil, queda estrictamente sellada[cite: 4, 6]. Las Security Rules de Firestore rechazan cualquier intento posterior de modificación de sus campos operativos[cite: 4].
3. **Idempotencia Estricta con UUID v4:**
   * Queda estrictamente prohibido usar IDs autoincrementales o `collection.add()`[cite: 4].
   * Al pulsar "Guardar" en la app móvil, el código genera un UUID v4 criptográfico y persiste el documento mediante `set()`[cite: 4, 5, 6]. Si la señal se corta durante el envío de la mutación y el SDK reintenta transmitir el paquete, Firestore sobrescribe el documento existente con datos idénticos sin generar jamás un registro duplicado (RNF-11)[cite: 4, 6].
4. **Campos Segregados en Validación Contable:**
   * Las Security Rules permiten al rol `contador` modificar únicamente los campos `['estadoValidacion', 'validadoPor', 'fechaValidacion', 'comentarioValidacion']`[cite: 4]. El contador jamás puede alterar cantidades, valores USD ni horómetros capturados en campo[cite: 4, 5, 6].

5. **Detección y auditoría de rechazos en Android (HT-07):**
   * El `Task` de `set()` solo se completa con el acuse del servidor y su callback se pierde si la app se cierra antes; el SDK reenvía la mutación en la sesión siguiente y, si las reglas la rechazan, la descarta en silencio.
   * Por eso cada alta confirmada en disco se anota en una bitácora local (`BitacoraPendientes`). El `ConciliadorSincronizacion` espera `waitForPendingWrites()` (que incluye escrituras de sesiones anteriores) y lee cada documento con `Source.SERVER`: si existe, se aceptó; si no existe o su lectura es denegada (las reglas solo permiten leer registros propios existentes), fue rechazado y se audita con la callable `registrarRechazo` (`origen: 'android'`).
   * Se ejecuta al iniciar o restaurar la sesión y tras cada guardado; ante errores transitorios reintenta con backoff exponencial (30 s a 15 min).
6. **Detección de actualizaciones rechazadas y estado "Rechazado" (HT-13, HU-08 CA3):**
   * Cada documento operativo lleva `revisionCliente` (1 al crear, +1 por cada actualización desde el móvil; las reglas exigen exactamente +1). La bitácora guarda la revisión de cada escritura.
   * Tras `waitForPendingWrites()`, si el documento existe pero su revisión en el servidor es menor que la escrita, la actualización fue rechazada (p. ej. el cierre de una jornada): se audita con operación `update` y el registro queda en la lista local de **Rechazados** visible para el usuario. Antes de HT-13 estos rechazos pasaban por confirmados.
   * La lista de pendientes se toma antes de esperar la cola: una escritura agregada durante la espera se verifica en la ronda siguiente (evita tomarla por rechazada antes de que llegue).
   * Un `Mutex` impide dos conciliaciones simultáneas (proceso en primer plano + worker) y, con ello, auditorías duplicadas.
7. **Sincronización con la app cerrada (HT-13, RNF-09):**
   * `SincronizacionWorker` (WorkManager + Hilt) se encola como trabajo único `silmay-sync-inmediata` (política KEEP) tras cada guardado y como periódico `silmay-sync-periodica` cada 15 min, ambos con restricción `CONNECTED` y backoff exponencial desde 30 s.
   * Al ejecutarse, el proceso inicializa Firestore, cuya cola persistente se transmite sola; el worker espera la cola (máx. 4 min por ronda, hasta 3 rondas) y concilia. Devuelve `retry` si quedan pendientes sin resolver.
   * WorkManager respeta Doze y sobrevive a reinicios. En fabricantes con ahorro de batería agresivo puede requerirse excluir la app de la optimización de batería (runbook de despliegue).

---

## 4. Ciclo de Vida y Transición de Estados de la Jornada

* **Estado 1: ABIERTA (Captura en Campo):**
  * Registrada por el operador al comenzar turno[cite: 4, 5, 6].
  * Permite añadir deducciones o novedades[cite: 4, 6].
  * Regla estricta: No se permite tener más de 1 jornada abierta simultáneamente por usuario (`MSG-14`)[cite: 4, 5, 6].
* **Estado 2: CERRADA (Inmutable en Móvil):**
  * El operador registra `horaSalida`, `horometroFinal` y observaciones[cite: 4, 6].
  * Se computan localmente `horasEfectivas` y `deltaHorometro`[cite: 4, 6].
  * Pasa a la cola local de sincronización diferida como documento de solo lectura[cite: 4, 6].
* **Estado 3: PROCESADA (Consolidada en Backend):**
  * Una vez transmitida a Firestore, la Cloud Function `procesarJornada` detecta el documento con `estado == 'cerrada'` y `procesada == false`[cite: 4, 6].
  * En una transacción ACID, la Cloud Function suma el `deltaHorometro` en el documento respectivo de `maquinaria`, genera notificaciones si `tieneFallaCritica == true` y marca `procesada = true`[cite: 4, 6]. Esto previene recálculos dobles ante reintentos de red[cite: 4, 6].

---

## 5. Control de Desconexión de Sesión (RNF-04)

* **Primer Inicio de Sesión:** Exige obligatoriamente conectividad para validar credenciales en Firebase Authentication y descargar Custom Claims (`MSG-02` si no hay enlace)[cite: 5, 6].
* **Persistencia de Sesión:** Firebase SDK persiste el refresh token y los catálogos maestros en disco local[cite: 4, 6]. La expiración del access token tras períodos prolongados sin red se refresca de forma transparente apenas se recupera el enlace[cite: 4].
* **Sesión offline segura (Sprint 4, HU-17):**
  * **PIN local (CA2, D-6):** tras cada login con correo y contraseña se define un PIN de 4 a 6 dígitos, sin secuencias triviales. Se guarda solo su derivación PBKDF2-HMAC-SHA256 (120 000 iteraciones, sal de 16 bytes), dentro de un estado cifrado con AES-256-GCM cuya clave vive en el Android Keystore. Al reabrir la app se pide el PIN. Tras 5 fallos consecutivos, que persisten entre reinicios, se exige correo y contraseña (MSG-33), lo que requiere red.
  * **Caducidad (CA1, D-5):** cada login y cada revalidación con red registran la última validación con la hora confiable (HU-18). Pasadas `parametros/sistema.horasCaducidadSesionOffline` horas (72 por defecto), o si el reloj del equipo se atrasó, la captura nueva se bloquea con MSG-29. Sincronizar los pendientes y cerrar una jornada ya abierta siguen permitidos.
  * **Revalidación (CA3):** al iniciar sesión o recuperar la red (como máximo cada 10 min, o al reabrir la app), `TareasAlConectar` fuerza un token nuevo y relee `usuarios/{uid}` desde el servidor. Lo hace **antes** de renovar el ancla de hora, porque Firebase cierra la sesión del SDK ante `USER_DISABLED` y así el motivo se captura primero. Si la cuenta está de baja, el móvil muestra MSG-03 y bloquea la captura. La sesión no se cierra: los pendientes y su bitácora se conservan. Si la sesión fue revocada (por ejemplo, por un cambio de rol) o el SDK la perdió sin causa conocida, se exige correo y contraseña (MSG-34).
  * **Baja o cambio de zona con pendientes (D-7):** las reglas aceptan lo capturado antes de `fechaBaja` o de `fechaCambioZona` (con la zona anterior), mientras el token siga vigente, y `marcarRevisionCuenta` lo registra en `revisionesCuenta`. El titular puede leer sus registros aunque esté de baja, para que el conciliador confirme lo que subió y no lo tome por rechazado.
* **Protección ante Cierre de Sesión Accidental:** Si el operador intenta cerrar sesión teniendo documentos con estado pendiente de sincronización en disco, la aplicación debe alertar al usuario y bloquear la acción para evitar la purga accidental de datos no respaldados[cite: 5, 6].

---

## 6. Métrica de Calidad: Tasa de Entregabilidad de Sincronización (TES)

Para auditar el cumplimiento del requerimiento **RNF-09** ($TES \ge 99.0\%$)[cite: 5, 6]:
* Cada documento contiene `createdAtClient` (timestamp local de origen) y `syncedAtServer` (serverTimestamp al tocar Firestore)[cite: 4, 6].
* La diferencia temporal entre ambos atributos permite calcular la latencia media de transporte diferido en las auditorías de post-test de la minera SILMAY[cite: 5, 6].