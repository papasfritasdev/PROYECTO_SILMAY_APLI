# Guía de Pruebas Manuales — Sprints 3 y 4

> Valida a mano lo construido en los Sprints 3 (regresión) y 4 (HT-13, HU-18, HT-09, HU-06, HU-19, HU-17 y HU-20) sobre **Firebase Emulator Suite**, sin nube.
> Rama: `feature/sp4-rediseno-ux` (la última de la pila; contiene todo). Esta guía vive en `feature/sp4-pruebas-manuales`, que solo agrega documentación.
> Las referencias `archivo:línea` corresponden a `9974b56` (24/11/2026). Las rutas Android son relativas a `android/app/src/main/java/ec/silmay/app/`.
> Defectos encontrados: [`registro-defectos-sprint-04.md`](registro-defectos-sprint-04.md).

**Cómo usar esta guía**
- Marca ☐ → ☑ al pasar, ☒ si falla (anota el ID en el registro de defectos) y ⊘ si no se pudo ejecutar.
- **Evidencia:** guárdala en `evidencias-s4/<ID>.png` (o `.txt`/`.json`), en una carpeta fuera del repositorio. Las capturas del AVD las saca el asistente con `adb exec-out screencap -p`.
- **Reparto:** el asistente automatiza el entorno, la siembra, adb, las consultas a Firestore/Auth y logcat. La persona solo toca la pantalla del AVD o del navegador.
- **Modo avión:** lo activa el asistente (`adb shell cmd connectivity airplane-mode enable|disable`) o la persona desde los ajustes rápidos. Las dos vías son equivalentes.

---

## 0. Preparación del entorno (una vez por sesión)

Abre 3 terminales PowerShell en la raíz del repo (`C:\Users\mcnek\PROYECTO_SILMAY_APLI`).

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$adb = "$env:ANDROID_HOME\platform-tools\adb.exe"   # adb no está en el PATH
```

| Paso | Terminal | Comando / acción | Resultado esperado |
| :--- | :--- | :--- | :--- |
| 0.1 | T1 | `git checkout feature/sp4-rediseno-ux` | Árbol limpio en `9974b56` |
| 0.2 | T1 | `npm --prefix firebase/functions run build` | Compila sin errores |
| 0.3 | T1 | `firebase emulators:start --only auth,firestore,functions --project silmay-dev` | "All emulators ready!" y carga `gestionarUsuario`, `registrarRechazo`, `respaldoMensual`, `procesarJornada` y los 4 `marcarRevisionCuenta*` |
| 0.4 | T2 | `cd scripts; npm run crear-admin:local` | `admin@silmay.ec` / `Silmay2026!Admin` |
| 0.5 | T2 | `npx tsx crear-operador-prueba.ts --local` | `operador@silmay.ec` / `Silmay2026!Operador`, zona `cantera-banos` |
| 0.6 | T2 | `npm run sembrar-catalogos:local` | Materiales **con precio** (Arena fina 15/120, Arena normal 12/96, Piedra 18/144, Ripio 10/80 USD por m³/viaje), motivos con `esFalla` (incluido "Otro"), rubros, frentes, clientes y `parametros/sistema` |
| 0.7 | — (asistente) | Maquinaria vía REST con `Bearer owner`: `EX-01` (excavadora CAT 320, horómetro base y actual **2 500,0**, intervalo 250, próximo 2 750,0, `operativa`) y `VOL-01` (volqueta, placa `PBA-1234`, `operativa`) | `maquinaria/EX-01` y `maquinaria/VOL-01` en Emulator UI |
| 0.8 | T3 | `cd web; npm run dev` | Vite en `http://localhost:5173` |
| 0.9 | Navegador | Login web `admin@silmay.ec` → Usuarios → "Nuevo usuario": `contador@silmay.ec` (cédula `1704567898`, rol **contador**) y `supervisor@silmay.ec` (cédula `0903123453`, rol **supervisor**, zona `cantera-banos`) | Emulator UI → Authentication → *Custom claims* `{"role":"contador"}` / `{"role":"supervisor"}` |
| 0.10 | — (asistente) | Arranca el AVD **Pixel_7** (`emulator -avd Pixel_7`) e instala: `cd android; .\gradlew installDebug` | `emulator-5554` en `adb devices`; app sin sesión |
| 0.11 | — (asistente) | Solo para G-00: AVD **Pixel_7a** (`emulator-5556`), app instalada y cuenta `operador.caducidad@silmay.ec` creada con `gestionarUsuario` | Segundo AVD listo |

- **Emulator UI:** `http://127.0.0.1:4000` (pestañas *Authentication*, *Firestore*, *Logs*). Pestaña **Requests** de Firestore: muestra cada ALLOW/DENY de las reglas.
- **Los emuladores no guardan datos entre sesiones.** Si se reinician, repite 0.4–0.7 y 0.9. Las suites `test:rules` e integración web **borran** Auth y Firestore de `silmay-dev`. El asistente guarda una instantánea antes de correrlas (`snap.mjs save`) y la restaura después (`snap.mjs restore`), con los mismos UID, contraseñas y claims.
- **AVD Pixel_7:** Android 17 (`sdk_gphone16k_x86_64`), imagen con Play Store, build `user` y **sin root**. La hora se cambia a mano en Ajustes (C-15).
- `connectedDebugAndroidTest` **desinstala la app** al terminar: hay que reinstalar (0.10) y volver a iniciar sesión.
- **Evitar dos AVD con la misma cuenta.** El Pixel_7a se reserva a la prueba larga G-00, con una cuenta propia.

**Credenciales de la siembra estándar** (solo emulador)

| Cuenta | Contraseña | Rol / zona | Uso |
| :--- | :--- | :--- | :--- |
| `admin@silmay.ec` | `Silmay2026!Admin` | admin | Web: usuarios, maquinaria, bajas |
| `operador@silmay.ec` | `Silmay2026!Operador` | operador / `cantera-banos` | AVD Pixel_7 (casi todo) |
| `supervisor@silmay.ec` | `Silmay2026!Super` | supervisor / `cantera-banos` | Regresión de rol en el móvil |
| `contador@silmay.ec` | `Silmay2026!Conta` | contador | Web (solo lectura de módulos) |
| `operador.caducidad@silmay.ec` | `Cadu2026x` | operador / `cantera-banos` | AVD Pixel_7a (G-00) |

PIN de trabajo en todas las pruebas: **`2580`**. Datos fijos: máquina `EX-01`, volqueta `VOL-01`, frente `Frente 1`, cliente `Constructora Demo`.

> Si la sesión reutiliza cuentas ya creadas con otras contraseñas, el asistente las informa por chat. No se versionan en este documento.

**Inventario de la sesión del 25/11/2026** (cuentas del emulador vivo)
- `admin@silmay.ec` (admin).
- `operador@silmay.ec` (operador, `cantera-banos`).
- `contador@silmay.ec` (contador, zona "Cantera - Riobamba").
- `supervisor@silmay.ec` (supervisor, `cantera-banos`).
- `a@silmay.ec` (supervisor, `mina-banos`, sembrada a mano por el usuario).
- `operador.caducidad@silmay.ec` (se crea para G-00).

Los roles de contador y supervisor se corrigieron con el **workaround de siembra** de OBS-02: claims y `usuarios/{uid}.rol` directo en el emulador, sin `auditoria`.

**Mientras DEF-01 esté abierto** (la web no guarda ediciones sin contraseña ni bajas), las acciones de admin de G-07 (baja), G-09 (reactivación) y G-11a/b (cambio de zona) las ejecuta el asistente. Llama a la callable `gestionarUsuario` con el token del admin y **sin la clave `password`**, que es exactamente lo que haría la web ya corregida. Así se prueba el servidor y la app: la función escribe `fechaBaja`, `zonaAnterior` y `auditoria`. El botón de la web se intenta igual en cada caso y su fallo se anota contra DEF-01.

---

## Ejecución recomendada (orden y tiempos)

1. **G-00 primero** (Pixel_7a, 65 min de espera en paralelo).
2. Luego A → B → C → D → E → F → G (resto) → H → I, en el Pixel_7.
3. Al final, J y K (decisiones y matriz).

El asistente hace una pausa cada 6 pruebas.

---

## A. Regresión del Sprint 3 (HU-07, HU-03, HU-04, HU-08)

### A.1 HU-07 — Uso sin conexión

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ A-01 | **Primer login sin red.** App recién instalada. Activa el modo avión. Login con `operador@silmay.ec` | **MSG-02** `Se requiere conexión a Internet para el registro inicial de su cuenta en este dispositivo.` y sigue en el login | Pantalla. Emulator UI → Authentication: `lastSignInTime` del operador sin cambios. `data/repository/AuthRepositoryImpl.kt:66` | `A-01.png` |
| ☐ A-02 | Quita el modo avión. Repite el login. Crea el PIN `2580` y confírmalo | Pantalla "Cree su PIN de acceso" → "Confirme su PIN" → **Menú del Operador** con "Zona asignada: cantera-banos" y la barra de sincronización bajo la barra superior | Pantalla. Authentication: `lastSignInTime` actualizado | `A-02.png` |
| ☐ A-03 | **Catálogos precargados.** Activa el modo avión. Abre Despachos, Jornada y Gastos | Material: Arena fina, Arena normal, Piedra, Ripio. Cliente: Cliente Contado, Constructora Demo. Frente: Frente 1, Frente 2, Rio Pastaza. Máquina: EX-01. Volqueta: VOL-01 · Placa PBA-1234. Rubros: los 4. Barra "Sin señal · sin pendientes" | Pantalla. `data/repository/CatalogoRepositoryImpl.kt:28` (caché local) | `A-03-despacho.png`, `A-03-gastos.png` |
| ☐ A-04 | **Catálogos actualizados al volver la red (CA4).** Con el modo avión aún activo, el asistente crea el material `grava` ("Grava", 14/112 USD) en el servidor. Quita el modo avión, espera la barra "Todo sincronizado" y vuelve a abrir Despachos (sin cerrar sesión) | "Grava" aparece en Material; al elegirla con m³, el precio unitario es 14,00 | Pantalla. Firestore `catalogos/materiales/items/grava`. `CatalogoRepositoryImpl` (`actualizarDesdeServidor`) | `A-04.png` |
| ☐ A-05 | **Bloqueo de logout con pendientes (CA3).** Modo avión. Registra un gasto (Combustible, 10, Efectivo, comprobante `A05-001`, EX-01). Menú → "Cerrar sesión" | Diálogo "Registros pendientes de sincronización": `Tiene 1 registro(s) pendiente(s) de subir a la nube. Conéctese a Internet para enviarlos antes de cerrar sesión y evitar la pérdida de datos.` Botón "Entendido". La sesión **no** se cierra | Pantalla. `presentation/menu/MenuPrincipalScreen.kt:70` | `A-05.png` |
| ☐ A-06 | Quita el modo avión. Espera "Todo sincronizado · último envío HH:MM" y pulsa "Cerrar sesión". Vuelve a entrar con correo, contraseña y PIN nuevo `2580` | Cierra sesión sin diálogo. El gasto `A05-001` está en el servidor | Firestore `gastos` (`numeroComprobante == "A05-001"`, `syncedAtServer` con valor) | `A-06.json` (documento) |

### A.2 HU-03 — Despacho de pétreos

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ A-07 | **Despacho en línea.** Arena fina · m³ · `12,5` · Constructora Demo · VOL-01 · Frente 1 · Efectivo → "Registrar despacho" | Precio unitario `USD 15,00`, Valor según catálogo `USD 187,50` y Total a cobrar `USD 187,50`, los tres con candado. Mensaje "Despacho guardado en el dispositivo." y formulario vacío | Firestore `despachos/{uuid}`: `uuid` = ID, `cantidad 12.5`, `precioUnitarioUSD 15`, `valorCatalogoUSD 187.5`, `descuentoUSD 0`, `valorUSD 187.5`, `estadoValidacion 'pendiente'`, `revisionCliente 1`, `userId`, `deviceId`, `zona`, `createdAtClient`, `syncedAtServer` | `A-07.png`, `A-07.json` |
| ☐ A-08 | **Validación de cantidad.** Mismo formulario con cantidad `0` | **MSG-24** `Complete todos los campos obligatorios para continuar.`. En el Sprint 4 la cantidad 0 cuenta como dato faltante; MSG-07 queda para un total ≤ 0 | `domain/usecase/RegistrarDespachoUseCase.kt:68` | `A-08.png` |
| ☐ A-09 | **Guardado offline (CA1).** Modo avión. Despacho Piedra · m³ · 2 · Cliente Contado · VOL-01 · Frente 2 · Transferencia | Se guarda al instante. Barra "Sin señal · 1 pendiente". En "Mis registros", el despacho aparece como **Pendiente** | Pantalla. Al quitar el modo avión, el documento llega a Firestore | `A-09.png` |
| ☐ A-10 | *(Opcional)* **MSG-04, memoria llena.** El asistente llena el almacenamiento: `adb shell dd if=/dev/zero of=/sdcard/relleno bs=1048576 count=<libre>`. Intenta registrar un gasto. Al terminar, se borra `/sdcard/relleno` | **MSG-04** `Memoria insuficiente en el dispositivo para guardar el registro.` | `data/repository/FirestoreRegistroOperativoRepository.kt:96-100` | `A-10.png` (si no se logra llenar, ⊘ y se anota el motivo) |

### A.3 HU-04 — Jornada de maquinaria

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ A-11 | **Apertura.** Jornada → Máquina EX-01, Frente 1 | Horómetro inicial `2 500,0` con candado y "Último valor registrado para esta máquina.". La hora de inicio la pone el sistema y no se edita. "Iniciar jornada" lleva a "Jornada en curso" | Firestore `jornadas/{uuid}`: `estado 'abierta'`, `horometroInicial 2500`, `horometroReferencia 2500`, `horometroAjustado false`, `procesada false`, `revisionCliente 1`, `controlTiempo.fuente 'servidor'` | `A-11.png`, `A-11.json` |
| ☐ A-12 | **Jornada única (CA4).** Vuelve al menú y entra otra vez a Jornada | Abre directamente "Jornada en curso". No se puede abrir una segunda. MSG-14 `Tiene una jornada abierta. Finalícela antes de iniciar otra.` solo aparece si se intenta abrir otra (lo cubren las unitarias) | `domain/usecase/IniciarJornadaUseCase.kt:73` | `A-12.png` |
| ☐ A-13 | **Novedad de falla (MSG-06).** "Registrar pausa o novedad" → Motivo "Falla hidráulica" → Severidad "Crítica" → Descripción `Fuga` → "Pausar ahora". Luego cambia la descripción a `Fuga en manguera principal` | 1.º: **MSG-06** `La descripción de la novedad debe tener al menos 10 caracteres.` (ayuda "Mínimo 10 caracteres (4/10)."). 2.º: "En pausa: Falla hidráulica desde las HH:MM" | Firestore: `deducciones[0]` con `motivo 'falla-hidraulica'`, `esFalla true`, `severidad 'critica'`, `inicio` con valor y `fin null`; `tieneFallaCritica true`; `revisionCliente 2` | `A-13.png` |
| ☐ A-14 | "Reanudar trabajo". Espera a que la jornada dure ≥ 7 min con la pausa incluida. "Revisar y cerrar jornada" con horómetro final `2 499,0` | **MSG-05** `El horómetro final no puede ser menor al horómetro inicial. Por favor verifique el tablero de la máquina.` | `domain/model/CalculadoraJornada.kt:57` | `A-14.png` |
| ☐ A-15 | **MSG-12.** En otra jornada, pausa "Almuerzo" casi toda la duración (pausa de 7 min en una jornada de 8 min) e intenta cerrar | **MSG-12** `Las horas restadas no pueden superar la duración de la jornada.` | `CalculadoraJornada.kt:67,80` | `A-15.png` |
| ☐ A-16 | **MSG-11** (hora de salida ≤ inicio) | No se alcanza desde la UI: la hora de salida la pone el sistema (HU-18). Lo cubre `CalculadoraJornadaTest`. Marca ⊘ con esa justificación | `CalculadoraJornada.kt:52` | — |

### A.4 HU-08 — Sincronización automática

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ A-17 | **Reanudación automática (CA1).** Modo avión. 3 gastos (comprobantes `A17-1`, `A17-2`, `A17-3`). Quita el modo avión con la app abierta | Barra "Sin señal · 3 pendientes" → "Enviando" → "Todo sincronizado · último envío HH:MM", sin tocar nada | Firestore `gastos`: 3 documentos con `syncedAtServer` | `A-17.png` |
| ☐ A-18 | **Idempotencia (CA2).** Repite A-17 con 2 gastos (`A18-1`, `A18-2`), alternando el modo avión 3 veces en 10 s mientras envía | Exactamente 2 documentos, sin duplicados. Ningún `PERMISSION_DENIED` en `auditoria` | Consulta del asistente: `gastos` por `numeroComprobante` (1 por valor). Reglas `isIdempotentRetry` en `firebase/firestore.rules:157` | `A-18.txt` |
| ☐ A-19 | **Rechazo auditado (CA3).** Se ejecuta dentro de G-11b (alta capturada **después** de un cambio de zona) | `auditoria`: `accion 'PERMISSION_DENIED'`, `coleccion 'gastos'`, `detalle.origen 'android'`, `detalle.operacion 'create'` | `data/sync/ConciliadorSincronizacion.kt:43` | Ver G-11b |

---

## B. HT-13 — Sincronización en segundo plano

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ B-01 | **Trabajo programado.** Con sesión iniciada, el asistente ejecuta `adb shell dumpsys jobscheduler` filtrado por `ec.silmay.app` | Un job de WorkManager (`SystemJobService`) con restricción de red (`CONNECTIVITY`), periódico de 15 min (`silmay-sync-periodica`) | `data/sync/ProgramadorSincronizacion.kt:28-55` | `B-01.txt` |
| ☐ B-02 | **Envío con la app cerrada de verdad.** Modo avión. Registra 1 despacho (Ripio · m³ · 3 · Efectivo) y 1 gasto (Viáticos, 8,50, `B02-1`). **Desliza la app fuera de Recientes.** El asistente confirma `adb shell pidof ec.silmay.app` vacío y quita el modo avión **sin abrir la app**. Espera hasta 2 min | El proceso se levanta solo. Logcat: `WM-WorkerWrapper … Worker result SUCCESS for Work [ … SincronizacionWorker … ]`. Los 2 documentos aparecen en Firestore con `syncedAtServer` **sin abrir la app** | `adb logcat -v time -s WM-WorkerWrapper WM-Processor WM-SystemJobService`, `pidof`, Firestore | `B-02-logcat.txt`, `B-02.json` |
| ☐ B-03 | *(Informativa)* **Forzar detención.** Repite B-02, pero con `adb shell am force-stop ec.silmay.app` en lugar de deslizar | **No** sincroniza hasta abrir la app: Android cancela los jobs de una app detenida a la fuerza. Es comportamiento de la plataforma, **no un defecto**. Al abrir la app sube todo | Logcat sin `Worker result`; Firestore sin los documentos hasta abrir | `B-03.txt` |
| ☐ B-04 | **Backoff.** El asistente muestra el job del trabajo inmediato en `dumpsys jobscheduler` tras un guardado | Política de reintento **exponencial con 30 s iniciales** (`backoff … 30000`). El reintento dinámico (servidor inalcanzable con red) no se provoca: exigiría detener el emulador de Firestore, que esta sesión no reinicia. Lo cubre `EjecutorSincronizacionTest` (`REINTENTAR` ante timeout o excepción) | `ProgramadorSincronizacion.kt:41,52`; `data/sync/EjecutorSincronizacion.kt:36-56` | `B-04.txt` |
| ☐ B-05 | **Cierre de jornada rechazado.** (1) Abre una jornada EX-01 en línea y espera "Todo sincronizado". (2) Modo avión. (3) El asistente cambia **en el servidor** `horometroInicial` de esa jornada de 2 500 a 2 400 (corrección hecha en la oficina). (4) Espera ≥ 7 min, cierra con horómetro final `2 508,0` y "Sellar jornada". (5) Desliza la app fuera de Recientes. (6) El asistente quita el modo avión **sin abrirla** | El worker envía el cierre y las reglas lo **rechazan**: no se puede cambiar `horometroInicial`, que es inmutable. En el servidor la jornada sigue `abierta` con `revisionCliente` sin subir. `auditoria`: `PERMISSION_DENIED` con `coleccion 'jornadas'` y `detalle.operacion 'update'` | Firestore `jornadas/{id}` y `auditoria`; logcat del worker. `domain/sync/ResolucionPendiente.kt:8` (revisión del servidor < escrita ⇒ rechazado); reglas `firestore.rules:298-306` | `B-05-servidor.json`, `B-05-logcat.txt` |
| ☐ B-06 | Abre la app (PIN) | Barra "1 registro rechazado · revise sus registros" → al tocarla abre "Mis registros" con la jornada **Rechazado** y el texto `El servidor no aceptó el último cambio de este registro; conserva su versión anterior. Ya quedó en la auditoría: informe a su supervisor.` | Pantalla | `B-06.png` |

---

## C. HU-18 — Control sistémico de la captura

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ C-01 | **Sin preselecciones.** Abre Apertura, Despacho y Gastos sin tocar nada y pulsa el botón principal de cada uno | Todos los selectores muestran "Seleccione…". Sale **MSG-24** `Complete todos los campos obligatorios para continuar.` y los campos faltantes quedan marcados. La banda desaparece al cambiar cualquier campo | `presentation/jornada/JornadaViewModel.kt:144`, `presentation/despacho/DespachoViewModel.kt:156`, `domain/usecase/RegistrarGastoUseCase.kt:68` | `C-01-apertura.png`, `C-01-despacho.png`, `C-01-gastos.png` |
| ☐ C-02 | **Horómetro fijado.** Apertura con EX-01 e intenta escribir en "Horómetro inicial" | El campo no recibe texto: candado y "Calculado por el sistema". La referencia es máx(`maquinaria.horometroActual`, último cierre local) | `domain/usecase/ObtenerHorometroReferenciaUseCase.kt:14` | `C-02.png` |
| ☐ C-03 | **Ajuste con motivo.** Activa "El tablero muestra otro valor" → Horómetro en el tablero `2 503,5` → "Iniciar jornada" sin motivo. Luego motivo `Tablero reemplazado en taller` | 1.º **MSG-20** `Indique el motivo por el que el horómetro difiere del último registrado para esta máquina.`. 2.º Abre, con la ayuda "La jornada quedará marcada para revisión." | Firestore: `horometroInicial 2503.5`, `horometroReferencia` = referencia, `horometroAjustado true`, `motivoAjusteHorometro`, `requiereRevision true`, `motivosRevision ['horometro-ajustado']`. `IniciarJornadaUseCase.kt:83` | `C-03.png`, `C-03.json` |
| ☐ C-04 | **Δ horómetro mayor que la jornada.** Con la jornada de C-03 abierta ≥ 7 min, cierra con horómetro final = inicial + `5,0` | El diálogo "Confirmar cierre" muestra horas brutas, restadas, efectivas y Δ con candado, y "Quedará marcada para revisión: el motor marcó más horas que la jornada." (tolerancia 1 h de `parametros/sistema.toleranciaHorometroHoras`). Sellar | Firestore: `motivosRevision` incluye `delta-supera-jornada`. `domain/model/CalculadoraJornada.kt:109` | `C-04.png` |
| ☐ C-05 | **Δ menor que las horas efectivas.** El asistente pone `toleranciaHorometroHoras = 0.1`. Reconecta para refrescar los parámetros. Jornada de ≥ 20 min sin pausas, cerrada con Δ `0,1`. Al terminar, el asistente vuelve el valor a `1` | Diálogo: "… el motor marcó menos horas que las efectivas." y `motivosRevision` con `delta-inferior-a-horas-efectivas` | Firestore `jornadas`, `parametros/sistema` | `C-05.png` |
| ☐ C-06 | **Correlativo sin huecos.** Al final de C, el asistente lista todos los documentos de este `deviceId` (`jornadas`, `despachos`, `gastos`, `cierresCaja`) ordenados por `secuenciaDispositivo` | Secuencia 1…n **sin huecos ni repetidos**. Los intentos con MSG de error **no** consumen número | `data/device/SecuenciaDispositivoPreferencias.kt:12` | `C-06.txt` |
| ☐ C-07 | **Precio por catálogo.** Despacho Piedra · m³ · `10` | Precio unitario `USD 18,00`, valor `USD 180,00`, total `USD 180,00`. Cambia a Viajes · `2`: `USD 144,00` → `USD 288,00`. Todo en vivo y con candado | `RegistrarDespachoUseCase.kt:54` (`CotizadorDespacho`) | `C-07.png` |
| ☐ C-08 | **Viajes enteros.** Viajes · `1,5` → Registrar | **MSG-26** `La cantidad en viajes debe ser un número entero.` | `RegistrarDespachoUseCase.kt:69` | `C-08.png` |
| ☐ C-09 | **Descuento.** Piedra · m³ · 10 → "Aplicar descuento": (a) `10` sin motivo; (b) `180` con motivo; (c) `10` con motivo `Cliente frecuente` | (a) **MSG-22** `Indique el motivo del descuento aplicado.` (b) **MSG-23** `El descuento no puede ser negativo ni igualar o superar el valor del despacho.` (c) Total `USD 170,00`, guardado | Firestore: `valorCatalogoUSD 180`, `descuentoUSD 10`, `motivoDescuento`, `valorUSD 170`. Reglas `valorDespachoCoherente` en `firestore.rules:327` | `C-09a.png`, `C-09b.png`, `C-09c.json` |
| ☐ C-10 | **Material sin precio.** El asistente deja `precioViajeUSD = null` en Ripio. Reconecta. Despacho Ripio · Viajes. Al terminar, se restaura el precio | **MSG-21** `El material seleccionado no tiene precio registrado en el catálogo. Contacte con la administración.` y no se puede registrar | `DespachoViewModel.kt:140`, `RegistrarDespachoUseCase.kt:71` | `C-10.png` |
| ☐ C-11 | **Pausas con hora del sistema.** Pausa "Almuerzo" → "Pausar ahora"; tras 2 min, "Reanudar trabajo" | "En pausa: Almuerzo desde las HH:MM" (hora actual). Luego la fila "HH:MM – HH:MM · 0,0 h". Ningún campo de hora ni de duración para escribir | Firestore `deducciones[]`: `inicio`, `fin`, `duracionHoras` calculada. `domain/usecase/PausasJornadaUseCase.kt:63` | `C-11.png` |
| ☐ C-12 | **Pausa sobre pausa.** Con una pausa en curso, busca cómo registrar otra | Solo se ofrece "Reanudar trabajo". MSG-25 `Ya hay una pausa en curso. Reanude el trabajo antes de registrar otra.` lo cubren las unitarias, porque la UI no permite el caso | `PausasJornadaUseCase.kt:71` | `C-12.png` |
| ☐ C-13 | **Duración < 6 min.** Abre una jornada y ciérrala a los 2 min | **MSG-19** `La jornada debe durar al menos 6 minutos para poder cerrarse.` (se compara la duración real, no la redondeada) | `CalculadoraJornada.kt:73` | `C-13.png` |
| ☐ C-14 | **La hora nunca se edita.** Recorre Apertura (hora de inicio), el diálogo de cierre (hora de salida), Despacho y Gastos | No hay ningún campo de hora editable. La hora de inicio y la de salida son calculadas (candado) | Pantallas | `C-14.png` |
| ☐ C-15 | **Reloj alterado (adelantado).** En línea, en el AVD: Ajustes → Sistema → Fecha y hora → desactiva "Establecer la hora automáticamente" → adelanta la hora **+10 min**. Vuelve a la app y registra un gasto (`C15-1`). Repite **atrasando −10 min** respecto de la hora real (`C15-2`). Restablece la hora automática | Se guardan sin aviso al operador. `fechaHora` = **hora real** del servidor, no la del teléfono | Firestore `gastos`: `controlTiempo.fuente 'servidor'`, `desfaseMs ≈ ±600000`, **`sospechoso true`**. En una jornada abierta así: `requiereRevision true` y `motivosRevision` con `reloj-sospechoso`. `domain/tiempo/RelojConfiable.kt:57,79` | `C-15.json`, captura de Ajustes |
| ☐ C-16 | *(Opcional)* **Reloj atrasado sin ancla.** Modo avión. Reinicia el AVD (el ancla se pierde). Atrasa la hora 30 min y registra un gasto (`C16-1`). Quita el modo avión | `controlTiempo.fuente 'dispositivo'` y `sospechoso true` (el reloj retrocedió respecto de la última marca) | Firestore `gastos`. `RelojConfiable.kt:83` | `C-16.json` |

> Si el AVD no permite cambiar la hora (opción gris o revertida), marca C-15 y C-16 como ⊘ y guarda la captura de Ajustes. La alternativa es `adb root` + `date`, que esta imagen con Play Store (build `user`) **no** permite. La lógica la cubren `CalculoTiempoConfiableTest` y la integración de `procesarJornada`.

---

## D. HT-09 — `procesarJornada` (recálculo en el servidor)

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ D-01 | Tras sellar en línea la jornada de C-04, el asistente lee la jornada y la máquina | `procesada true`, `procesadaEn` (timestamp) y `validacionServidor` = {`coherente`, `motivos`, `horasBrutas`, `horasRestadas`, `horasEfectivas`, `deltaHorometro`, `horometroMaquinaAntes`, `horometroMaquinaDespues`}. Los valores del cliente no cambian. `maquinaria/EX-01.horometroActual` sube exactamente el Δ recalculado | Firestore `jornadas/{id}`, `maquinaria/EX-01`; Emulator UI → Logs (`procesarJornada`). `firebase/functions/src/procesarJornada.ts:259` | `D-01.json` |
| ☐ D-02 | **Reentrega sin doble suma.** El asistente reescribe la jornada procesada (mismo contenido, nuevo `onWrite`) | `horometroActual` **no** cambia. El log muestra la guardia (`procesada` ya true) | Firestore `maquinaria/EX-01`; Logs | `D-02.txt` |
| ☐ D-03 | **Valores incoherentes.** El asistente escribe, como Admin SDK, una jornada cerrada de EX-01 con `horasBrutas 5.0` que no coincide con `horaSalida − horaInicio` (0,5 h) | `validacionServidor.coherente false` y `motivos` con `horas-brutas-difieren`. El horómetro acumula el **Δ recalculado**, no el declarado | Firestore | `D-03.json` |
| ☐ D-04 | **El servidor alimenta la referencia.** Abre una jornada nueva con EX-01 | El horómetro inicial sugerido es el `horometroActual` que dejó D-01/D-03 | Pantalla de Apertura | `D-04.png` |

---

## E. HU-06 — Gastos diarios

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ E-01 | **Total del día.** Gasto Combustible · `45,50` · Efectivo · `001-001-0001234` · EX-01. Luego Repuestos · `12,25` · Transferencia · `E01-2` · VOL-01 | "Total gastado hoy" **`USD 57,75`** al instante (sumando los gastos de hoy de pruebas anteriores, si los hay), con el desglose por método. Ambos aparecen en "Registrados hoy" | Pantalla. `domain/usecase/RegistrarGastoUseCase.kt:43` | `E-01.png` |
| ☐ E-02 | **Monto inválido.** Monto `0` | **MSG-07** `Ingrese un valor monetario válido.` | `RegistrarGastoUseCase.kt:77` | `E-02.png` |
| ☐ E-03 | **"Otros" exige descripción.** Rubro Otros, sin descripción | **MSG-24** y el campo "Descripción" marcado ("Obligatoria para el rubro «Otros»."). Con `Compra de candado para bodega` se guarda | `RegistrarGastoUseCase.kt:71` | `E-03.png` |
| ☐ E-04 | **Comprobante obligatorio.** Cualquier gasto sin "N.º de comprobante" | **MSG-24** | `RegistrarGastoUseCase.kt:68` | `E-04.png` |
| ☐ E-05 | **Etiqueta de estado.** Modo avión → gasto Viáticos · `6,00` · `E05-1` → la tarjeta dice **Pendiente**. Quita el modo avión | Cambia sola a **Sincronizado**, con icono y texto, no solo color | Pantalla. `data/repository/GastoRepositoryImpl.kt` (`hasPendingWrites`) | `E-05-pendiente.png`, `E-05-sincronizado.png` |
| ☐ E-06 | El asistente lee el gasto de E-05 | `rubro 'viáticos'` (con tilde), `metodoPago`, `numeroComprobante`, `unidadId`, `secuenciaDispositivo`, `controlTiempo` y `estadoValidacion 'pendiente'` | Firestore `gastos/{uuid}` | `E-06.json` |

---

## F. HU-19 — Cierre de caja diario

Preparación (F-00, asistente): inserta en el servidor un cierre del **día anterior** del operador con `saldoFinalUSD 25.00`, para probar el arrastre del saldo. Se usa un día de prueba limpio. Si ya hubo despachos o gastos hoy, los cálculos esperados los ajusta el asistente con lo que haya en Firestore.

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ F-01 | **Cuadre calculado.** Registra un despacho Piedra · m³ · 10 · **Efectivo** (180,00) y un gasto **Efectivo** de 40,00 (`F01-1`). Abre "Cierre de caja" | "Saldo inicial (cierre anterior)" **25,00**, Cobrado en efectivo 180,00 y Gastos pagados en efectivo 40,00, todo calculado (candado). **Efectivo esperado = 25 + 180 − 40 = `USD 165,00`**. Conteos en plural ("1 despacho", "1 gasto") | Pantalla. `domain/usecase/CierreCajaUseCase.kt:34` (`CuadreCaja`) | `F-01.png` |
| ☐ F-02 | **Diferencia con motivo.** Efectivo contado `160` → "Revisar y cerrar caja" sin motivo | Diferencia **`USD −5,00`** en vivo y "El efectivo contado no coincide con el esperado. Explique el motivo.". Al intentar: **MSG-27** `Indique el motivo de la diferencia entre el efectivo contado y el esperado.` | `CierreCajaUseCase.kt:141`; `presentation/caja/CierreCajaViewModel.kt:74` | `F-02.png` |
| ☐ F-03 | **Entregado > contado.** Entregado a la administración `200` | **MSG-07** `Ingrese un valor monetario válido.` | `CierreCajaUseCase.kt:126` | `F-03.png` |
| ☐ F-04 | Motivo `Faltante por cambio`, entregado `150` → "Revisar y cerrar caja" → diálogo "Confirmar cierre de caja" → "Cerrar caja" | Saldo para el siguiente cierre `USD 10,00`. Aviso "Al cerrar la caja no podrá registrar más despachos ni gastos hoy.". Después: "La caja de este día ya está cerrada." y "Pendiente de validación del contador." | Firestore `cierresCaja/{uuid}`: `saldoInicialUSD 25`, `efectivoEsperadoUSD 165`, `efectivoContadoUSD 160`, `diferenciaUSD -5`, `motivoDiferencia`, `entregadoUSD 150`, `saldoFinalUSD 10`, `despachosIds`/`gastosIds` con la misma longitud que las cantidades. Pestaña Requests: **ALLOW** | `F-04.png`, `F-04.json` |
| ☐ F-05 | **No cerrar dos veces.** Vuelve a entrar a "Cierre de caja" | Vista de solo lectura del cierre; no hay botón para cerrar otra vez. MSG-28 en un segundo cierre lo cubren las unitarias (`CierreCajaUseCase.kt:132`) | Pantalla | `F-05.png` |
| ☐ F-06 | **Bloqueo de movimientos.** Intenta registrar un despacho y un gasto | **MSG-28** `La caja de este día ya fue cerrada. No se pueden registrar más cobros ni gastos con esta fecha.` en los dos | `RegistrarDespachoUseCase.kt:168`, `RegistrarGastoUseCase.kt:81` | `F-06-despacho.png`, `F-06-gasto.png` |
| ☐ F-07 | **Saldo inicial = saldo final anterior.** Lo demuestra F-01 (25,00 sale del cierre de F-00). El cierre de mañana partiría de 10,00 (F-04), lo que no se puede ver sin cambiar la hora del servidor | F-01 muestra 25,00 | `cierresCaja` de F-00 y F-04 | Ver F-01 |

---

## G. HU-17 — Sesión offline segura

### G.0 Prueba larga de caducidad (iniciarla al principio, en el Pixel_7a)

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ G-00a | El asistente pone `parametros/sistema.horasCaducidadSesionOffline = 1`. En el **Pixel_7a**: login con `operador.caducidad@silmay.ec`, PIN `2580`, y un gasto en línea (`G00-1`). Anota la hora (**T0**) | Gasto sincronizado. La app descargó el parámetro al iniciar sesión | Firestore `parametros/sistema`, `gastos` | `G-00a.png` |
| ☐ G-00b | Modo avión en el Pixel_7a. A los 5 min, gasto `G00-2` | Se guarda como **Pendiente**: la sesión aún es válida | Pantalla | `G-00b.png` |
| ☐ G-00c | **No reinicies ni apagues el Pixel_7a.** Déjalo encendido y sin red hasta **T0 + 61 min**. Intenta un gasto, un despacho y abrir una jornada | **MSG-29** `Su sesión sin conexión caducó. Conéctese a Internet para seguir registrando; sus registros pendientes se seguirán enviando.` en los tres | `domain/seguridad/GestorSesionSegura.kt:163-175` | `G-00c.png` |
| ☐ G-00d | Quita el modo avión | `G00-2` sube: **sincronizar sigue permitido**. Tras la revalidación, se puede volver a capturar. Al terminar, el asistente restaura `horasCaducidadSesionOffline = 72` | Firestore `gastos` (`G00-2`) | `G-00d.png`, `G-00d.json` |

> Mientras corre, el parámetro en 1 h también afecta al Pixel_7: no lo dejes más de 60 min sin red. Al recuperar la red, la app revalida como máximo cada 10 min.

### G.1 PIN, intentos, baja y cambio de zona (Pixel_7)

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ G-01 | **PIN trivial.** Tras un login nuevo, al crear el PIN: `1234`, `1111` y `9876` | **MSG-30** `El PIN debe tener de 4 a 6 dígitos y no ser una secuencia simple (como 1111 o 1234).` en los tres | `domain/seguridad/SesionSegura.kt:52` (`PoliticaPin`) | `G-01.png` |
| ☐ G-02 | **Confirmación distinta.** `2580` y luego `2581` | **MSG-31** `Los PIN ingresados no coinciden.` Repite con `2580` / `2580` → menú | `GestorSesionSegura.kt:105` | `G-02.png` |
| ☐ G-03 | **Reapertura con PIN.** Desliza la app fuera de Recientes y ábrela. Ingresa `2580` | "Ingrese su PIN" → menú, sin pedir contraseña. Funciona también en modo avión | `presentation/pin/PinScreen.kt:53` | `G-03.png` |
| ☐ G-04 | **Intentos que persisten.** PIN `0000` dos veces. Desliza la app, ábrela y falla una vez más | **MSG-32** `PIN incorrecto.` con "Intentos restantes: 4" y luego 3. **Tras reabrir**, el contador sigue y el siguiente fallo deja "Intentos restantes: 2" | Pantalla. `data/seguridad/AlmacenSesionKeystore.kt:70` (estado cifrado) | `G-04-antes.png`, `G-04-despues.png` |
| ☐ G-05 | **Bloqueo.** Falla hasta el quinto intento | **MSG-33** `PIN bloqueado tras 5 intentos fallidos. Inicie sesión con su correo y contraseña (requiere conexión).` y pasa al login. Con correo, contraseña y red → crear PIN nuevo | `GestorSesionSegura.kt:89`; `presentation/sesion/SesionViewModel.kt:176` | `G-05.png` |
| ☐ G-06 | **Olvidé mi PIN.** En "Ingrese su PIN", toca "Olvidé mi PIN: usar correo y contraseña" | Login con **MSG-34** `Por seguridad, inicie sesión con su correo y contraseña (requiere conexión).` | `SesionViewModel.kt:172` | `G-06.png` |
| ☐ G-07 | **Baja con captura previa sin red.** Modo avión → gasto `G07-1` (20,00). En la web (admin) → Usuarios → "Dar de baja" a `operador@silmay.ec`. Quita el modo avión con la app abierta | El gasto **se acepta**: existe en `gastos`, sin falso rechazo. Se crea `revisionesCuenta/gastos_{id}` con `motivo 'baja'`, `fechaBaja` y `estado 'pendiente'`. La app pasa a "Cuenta deshabilitada" con MSG-03 y "Todos sus registros ya fueron enviados al servidor." | Firestore `gastos`, `revisionesCuenta`, `usuarios/{uid}.fechaBaja`. `firebase/functions/src/marcarRevisionCuenta.ts:15`; reglas `capturaPreviaABaja` (`firestore.rules:122`) | `G-07.png`, `G-07.json` |
| ☐ G-08 | **MSG-03 al reabrir.** Desliza la app y ábrela | Pantalla "Cuenta deshabilitada": **MSG-03** `Cuenta deshabilitada. Contacte con la administración de SILMAY.`, "No puede crear registros nuevos…" y sin botón "Cerrar sesión" | `presentation/sesion/CuentaDesactivadaScreen.kt:45` | `G-08.png` |
| ☐ G-09 | **Reactivación.** Web → "Reactivar". En la app: "Iniciar sesión si su cuenta fue reactivada" → login → PIN nuevo | Llega al menú y puede capturar. `usuarios/{uid}.fechaBaja` desaparece | Firestore `usuarios/{uid}`; `firebase/functions/src/gestionarUsuario.ts` | `G-09.png` |
| ☐ G-10 | **MSG-34 en el primer login tras actualizar.** El asistente instala la app del Sprint 3 (`main`, compilada en un worktree del scratchpad). Login con el operador. Luego instala encima la del Sprint 4 (`adb install -r`, sin borrar datos) y la abre | Login con **MSG-34**: la sesión del Sprint 3 no tiene PIN. Tras el login → "Cree su PIN de acceso" | `GestorSesionSegura.kt:86` | `G-10.png` |
| ☐ G-11a | **Cambio de zona con pendientes (previo).** Modo avión → gasto `G11-1`. Web (admin) → edita al operador: zona `cantera-banos` → `cantera-norte`. Quita el modo avión | `G11-1` **aceptado** con `zona 'cantera-banos'`. `revisionesCuenta/gastos_{id}` con `motivo 'cambio-zona'`. `usuarios/{uid}` con `zonaAnterior 'cantera-banos'` y `fechaCambioZona` | Firestore. Reglas `zonaDeCapturaValida` (`firestore.rules:112`) | `G-11a.json` |
| ☐ G-11b | **Cambio de zona con pendientes (posterior).** Modo avión antes de que la app conozca la zona nueva. El asistente vuelve a cambiar la zona en el servidor (→ `cantera-sur`). Gasto `G11-2`. Quita el modo avión | `G11-2` **rechazado** (capturado después del cambio, con la zona vieja). Auditado como en A-19. "Mis registros": **Rechazado** con `El servidor no aceptó este registro y no se guardó. Ya quedó en la auditoría: si corresponde, vuelva a registrarlo o informe a su supervisor.` Al terminar, el asistente devuelve la zona a `cantera-banos` | Firestore `auditoria`; pantalla | `G-11b.png`, `G-11b-auditoria.json` |

---

## H. HU-20 — Experiencia de usuario corporativa

### H.1 Móvil (Pixel_7)

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ H-01 | **"Mis registros".** Abre el módulo tras las pruebas anteriores | "Lo capturado en este equipo en los últimos 7 días y su estado de envío.". Filtros con conteo: Todos (n), Pendientes (n), Rechazados (n), Enviados (n). Cada tarjeta lleva un icono y la etiqueta Pendiente, Sincronizado o Rechazado, con icono y texto | `presentation/registros/MisRegistrosScreen.kt:86`; `domain/model/MisRegistros.kt:52` | `H-01.png` |
| ☐ H-02 | **Quitar rechazado.** En un rechazado (G-11b): "Quitar de la lista" → "Cancelar"; luego otra vez → "Quitar" | Diálogo "¿Quitar el rechazo de la lista?" con "Hágalo solo si ya lo revisó. El rechazo sigue registrado en la auditoría del servidor.". Cancelar no hace nada; Quitar lo retira y la barra deja de avisar. `auditoria` conserva el rechazo | Pantalla; Firestore `auditoria` | `H-02.png` |
| ☐ H-03 | **Barra de sincronización en todas las pantallas.** Recorre Menú, Apertura, Jornada en curso, Despacho, Gastos, Cierre de caja y Mis registros en sus 4 estados: sin red, enviando, sincronizado y con rechazo | Barra bajo la barra superior basalto en cada pantalla con sesión. Textos: "Sin señal · sin pendientes" / "Sin señal · N pendientes", "Enviando", "Todo sincronizado · último envío HH:MM", "1 registro rechazado · revise sus registros" | `ui/componentes/BarraSincronizacion.kt:40` | `H-03-*.png` (una por estado) |
| ☐ H-04 | **La barra con rechazados abre "Mis registros".** Con un rechazado vigente, toca la barra desde Gastos. Sin rechazados, toca "Sincronizar ahora" | Con rechazados navega a "Mis registros". Sin rechazados, sincroniza y se queda en la pantalla | `DatosBarraSincronizacion.onVerRegistros` | `H-04.png` |
| ☐ H-05 | **Confirmación antes de sellar.** "Revisar y cerrar jornada" → "Cancelar" | El diálogo "Confirmar cierre" con "Al sellar, la jornada ya no podrá modificarse." no cierra nada al cancelar. La jornada sigue en curso | `presentation/jornada/JornadaEnCursoScreen.kt:58` | `H-05.png` |
| ☐ H-06 | **Estados vacío, carga y error.** Vacío: "Mis registros" → filtro Rechazados sin elementos ("Sin registros" / "No hay registros con este estado en los últimos días."), Gastos de un día nuevo ("Aún no registra gastos hoy."). Carga: indicador al iniciar sesión. Error: login con contraseña errónea (MSG-01) | Cada estado con icono, título y texto del catálogo; ningún texto técnico | Pantalla | `H-06-*.png` |
| ☐ H-07 | **Tamaños táctiles.** El asistente vuelca la jerarquía (`uiautomator dump`) en Login, Menú, Despacho, Gastos, Cierre de caja, PIN y Mis registros, y mide los `bounds` (densidad 420 dpi: 56 dp = 147 px, 48 dp = 126 px) | Botones principales ≥ 56 dp. Íconos, selectores y teclas ≥ 48 dp. Teclado del PIN de 64 dp | Volcado XML + cálculo | `H-07.txt` |
| ☐ H-08 | **Contraste en pantalla real.** Con el brillo del AVD al 100 % y al 30 %, mira Despacho, Gastos y Cierre de caja | Todo legible: cifras tabulares, candados distinguibles y estados con icono más texto | Visual | `H-08-*.png` |
| ☐ H-09 | **Accessibility Scanner.** Play Store del AVD (requiere una cuenta de Google) → instala "Accessibility Scanner" → actívalo → escanea Login, Menú, Despacho, Gastos, Cierre de caja, PIN y Mis registros | Sin hallazgos de tamaño táctil, contraste ni etiqueta. Anota cada sugerencia en el registro de defectos (severidad baja si es cosmética) | App Scanner | `H-09-*.png` (informe por pantalla) |

### H.2 Web (`http://localhost:5173`)

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ H-10 | **Login a 1440 px.** Ventana de 1440 × 900. Abre `/login` y usa una contraseña errónea | Banda de marca, tarjeta sin estirarse a toda la altura y **MSG-01** `Credenciales no válidas. Revise su usuario o contraseña.` | `web/src/features/auth/LoginPage.tsx:10` | `H-10.png` |
| ☐ H-11 | **Inicio (admin).** Login admin | Menú lateral grafito con logotipo, iconos y el indicador ámbar del módulo activo. Tarjetas de módulo. Monitoreo, Reportería, Alertas y Catálogos muestran el **estado vacío** de "módulo pendiente" | `web/src/features/panel/InicioPage.tsx:8`, `ModuloPendiente.tsx:6` | `H-11.png`, `H-11-pendiente.png` |
| ☐ H-12 | **Maquinaria.** Abre el módulo | Cabecera `acero-700`, filas de 48 px y cifras a la derecha con el formato **`2 500,0 h`**. Semáforo con texto: operativa en verde, mantenimiento en ámbar e inactiva en rojo. "PBA-1234" no se parte. Las acciones no se cortan a 1440 px | `web/src/features/maquinaria/MaquinariaPage.tsx:23`; `web/src/ui/formatos.ts` | `H-12.png` |
| ☐ H-13 | **Usuarios.** Abre el módulo y edita un usuario (por ejemplo, el cargo del supervisor, **sin contraseña**) | Tabla legible, formulario con foco visible y cambio guardado (`auditoria` `UPDATE`). **Hoy falla por DEF-01** (MSG-18); se revalida tras el arreglo | `web/src/features/usuarios/UsuariosPage.tsx:26` | `H-13.png` |
| ☐ H-14 | **820 px.** Repite H-11 a H-13 con la ventana a 820 px (o DevTools en modo dispositivo, 820 × 1180) | Diseño adaptable: el menú no reserva un hueco vacío de unos 200 px, la tabla se desplaza dentro de su contenedor y el login sigue centrado | `web/src/styles.css` (bajo 900 px) | `H-14-*.png` |
| ☐ H-15 | **Fuentes autoalojadas.** DevTools → Network → filtro "Font" → recarga | Barlow Semi Condensed e Inter se sirven desde `localhost:5173/fonts/…`. **Ninguna** petición a `fonts.googleapis.com` ni `fonts.gstatic.com` | `web/src/styles.css:8-22`, `web/public/fonts` | `H-15.png` |
| ☐ H-16 | **Foco visible.** Recorre con Tab el login, el menú lateral y la tabla de maquinaria | Doble anillo visible en todo control: basalto sobre arena y ámbar sobre grafito. Nunca se pierde el foco | `web/src/styles.css:111,117` | `H-16.png` |
| ☐ H-17 | **axe DevTools.** Extensión axe → "Scan all of my page" en login, inicio, maquinaria y usuarios | 0 problemas críticos o serios. Anota los moderados en el registro | Extensión axe | `H-17-*.png` |
| ☐ H-18 | **Rol contador (regresión).** Login `contador@silmay.ec`. Entra a `/usuarios` a mano | Solo Monitoreo, Validación, Reportería y Alertas. `/usuarios` redirige a `/` | `web/src/domain/navigation/modulosPorRol.ts` | `H-18.png` |

---

## I. Robustez y rendimiento

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ I-01 | **Matar la app durante una captura.** (a) Llena un despacho sin guardar y desliza la app. (b) Llena otro y, justo al tocar "Registrar despacho", el asistente ejecuta `adb shell am kill ec.silmay.app`. (c) Con una pausa en curso, mata la app | (a) Al reabrir, el formulario está vacío y no queda ningún registro parcial. (b) El registro existe **completo** o **no existe**; nunca a medias, y el correlativo sin huecos. (c) Al reabrir sigue "En pausa: … desde las HH:MM" | Firestore y "Mis registros" | `I-01.txt` |
| ☐ I-02 | **Reiniciar el AVD con pendientes.** Modo avión → 3 gastos (`I02-1..3`) → `adb reboot` → abre la app (PIN, sin red) → "Mis registros" → quita el modo avión | Tras reiniciar, los 3 aparecen **Pendiente**. Al volver la red suben sin duplicarse | Firestore (3 documentos) | `I-02.png`, `I-02.txt` |
| ☐ I-03 | **50 registros offline (RNF-10).** Modo avión. El asistente registra **50 gastos** automatizando la UI (`I03-01…50`, 1,00 a 50,00 USD). Luego quita el modo avión y cronometra hasta "Todo sincronizado" | 50 documentos, ninguno duplicado y correlativo continuo. "Total gastado hoy" correcto (Σ 1..50 = **1 275,00** más lo previo). El tiempo de vaciado queda documentado | Consulta del asistente; logcat del worker | `I-03.txt` (tiempos y conteos) |
| ☐ I-04 | **Guardado local (RNF-01, p95 ≤ 2 s).** Modo avión. 10 gastos seguidos tocando "Registrar gasto" | **p95 ≤ 2,0 s** desde que se levanta el dedo hasta que aparece "Gasto guardado en el dispositivo." | Método abajo | `I-04.txt` (10 tiempos, p50 y p95) |

**Método propuesto para I-04:** el asistente corre en el host dos lectores en paralelo con marca de tiempo del host:
1. `adb shell getevent -lt /dev/input/event*`: marca el `BTN_TOUCH UP` del toque.
2. `adb shell uiautomator events`: marca el primer evento de accesibilidad con el texto "Gasto guardado en el dispositivo.".

Cada muestra es la diferencia entre ambos. El error del método (latencia de adb) ronda ±30 ms, despreciable frente a 2 s. Si `uiautomator events` no está disponible en Android 17, el respaldo es sondear `uiautomator dump` (resolución ≈ 1 s, cota superior) y se informa así.

---

## J. Aprobación de mensajes MSG-19 a MSG-34 (decisión D-8)

Marca **Aprobar** o escribe el texto propuesto en **Modificar**. El texto se cambia en un solo commit en `docs/messages-catalog.md`, `strings.xml` y `web/src/domain/constants/messages.ts`, con la prueba de paridad.

| Código | Texto actual | Dónde aparece | Prueba | Aprobar | Modificar (texto propuesto) |
| :--- | :--- | :--- | :--- | :--- | :--- |
| MSG-19 | La jornada debe durar al menos 6 minutos para poder cerrarse. | Cierre de jornada | C-13 | ☐ | ☐ ______ |
| MSG-20 | Indique el motivo por el que el horómetro difiere del último registrado para esta máquina. | Apertura (ajuste de horómetro) | C-03 | ☐ | ☐ ______ |
| MSG-21 | El material seleccionado no tiene precio registrado en el catálogo. Contacte con la administración. | Despacho | C-10 | ☐ | ☐ ______ |
| MSG-22 | Indique el motivo del descuento aplicado. | Despacho (descuento) | C-09a | ☐ | ☐ ______ |
| MSG-23 | El descuento no puede ser negativo ni igualar o superar el valor del despacho. | Despacho (descuento) | C-09b | ☐ | ☐ ______ |
| MSG-24 | Complete todos los campos obligatorios para continuar. | Apertura, pausa, despacho, gastos | C-01, A-08, E-03, E-04 | ☐ | ☐ ______ |
| MSG-25 | Ya hay una pausa en curso. Reanude el trabajo antes de registrar otra. | Jornada en curso (solo unitarias) | C-12 | ☐ | ☐ ______ |
| MSG-26 | La cantidad en viajes debe ser un número entero. | Despacho | C-08 | ☐ | ☐ ______ |
| MSG-27 | Indique el motivo de la diferencia entre el efectivo contado y el esperado. | Cierre de caja | F-02 | ☐ | ☐ ______ |
| MSG-28 | La caja de este día ya fue cerrada. No se pueden registrar más cobros ni gastos con esta fecha. | Despacho y gastos con caja cerrada | F-06 | ☐ | ☐ ______ |
| MSG-29 | Su sesión sin conexión caducó. Conéctese a Internet para seguir registrando; sus registros pendientes se seguirán enviando. | Toda captura nueva | G-00c | ☐ | ☐ ______ |
| MSG-30 | El PIN debe tener de 4 a 6 dígitos y no ser una secuencia simple (como 1111 o 1234). | Crear PIN | G-01 | ☐ | ☐ ______ |
| MSG-31 | Los PIN ingresados no coinciden. | Confirmar PIN | G-02 | ☐ | ☐ ______ |
| MSG-32 | PIN incorrecto. | Ingresar PIN (con "Intentos restantes: N") | G-04 | ☐ | ☐ ______ |
| MSG-33 | PIN bloqueado tras 5 intentos fallidos. Inicie sesión con su correo y contraseña (requiere conexión). | Quinto fallo → login | G-05 | ☐ | ☐ ______ |
| MSG-34 | Por seguridad, inicie sesión con su correo y contraseña (requiere conexión). | Login tras actualizar, revocación u "Olvidé mi PIN" | G-06, G-10 | ☐ | ☐ ______ |

Pendientes de D-8 que hoy están fuera del catálogo: `alerta_pendientes_mensaje` (A-05, con el plural "registro(s)", aviso de lint `PluralsCandidate`) y `despacho_error_campos`. Decidir si pasan al catálogo como MSG-35/36. ☐ Sí ☐ No

---

## K. Matriz de aceptación del revisor (5 observaciones)

| # | Observación del revisor | Historia | Pruebas que la demuestran | Evidencia para el informe de tesis |
| :--- | :--- | :--- | :--- | :--- |
| 1 | Sesión offline insegura | HU-17 | G-00a–d (caducidad parametrizable), G-01–G-06 (PIN PBKDF2 + Keystore, 5 intentos persistentes, MSG-30 a MSG-34), G-07–G-09 (baja sin perder pendientes, `revisionesCuenta`), G-10, G-11a/b | `G-00c.png` (MSG-29), `G-00d.json` (pendiente enviado tras caducar), `G-04-antes/despues.png`, `G-05.png`, `G-07.json` (`revisionesCuenta` con motivo `baja`), `G-08.png` |
| 2 | Discrecionalidad del operador | HU-18 + HT-09 | C-01–C-16, D-01–D-04 | `C-01-*.png` (sin preselección), `C-03.json` (ajuste con motivo), `C-06.txt` (correlativo), `C-09c.json` (aritmética del precio), `C-15.json` (`sospechoso true` con la hora real), `D-01.json` (`validacionServidor` y horómetro), `D-03.json` (incoherencia detectada) |
| 3 | Rendición de cuentas exacta | HU-19 + HU-06 | E-01–E-06, F-01–F-07 | `F-01.png` (cuadre calculado), `F-02.png` (MSG-27), `F-04.json` (cierre aceptado por las reglas, con la aritmética), `F-06-*.png` (MSG-28), `E-06.json` |
| 4 | Sincronización solo con la app abierta | HT-13 (+ HU-08) | B-01–B-06, A-17, A-18, I-02, I-03 | `B-02-logcat.txt` (worker con la app cerrada), `B-02.json`, `B-05-servidor.json` + `B-06.png` (update rechazado y visible), `I-03.txt` (50 registros) |
| 5 | UX/UI de nivel corporativo | HU-20 | H-01–H-18, I-04 | `H-03-*.png` (barra en cada pantalla), `H-07.txt` (medidas), `H-09-*.png` (Scanner), `H-12.png` + `H-14-*.png` (web 1440/820), `H-17-*.png` (axe), `I-04.txt` (p95) |

---

## L. Suites automáticas (Fase 0, 24/11/2026, desde cero)

| Suite | Comando | Handover | Obtenido |
| :--- | :--- | :--- | :--- |
| Android unit + cobertura | `cd android; .\gradlew clean createDebugUnitTestCoverageReport --init-script cov.init.gradle` (init-script local: `android.buildTypes.debug.enableUnitTestCoverage = true`) | 297 · 97,3 % | **297/297** · dominio **1 049/1 078 líneas = 97,31 %** |
| Android lint | `.\gradlew lintDebug` | 0 errores, "2 avisos" | **0 errores, 104 avisos**: 2 `PluralsCandidate` + 74 `UnusedResources` + 28 de versiones y dependencias (ver OBS-01 en el registro) |
| Android instrumentadas | `.\gradlew connectedDebugAndroidTest` (AVD + emuladores) | 20 | **20/20** |
| Security Rules | `npm run test:rules` (en Fase 0: `emulators:exec` con config aislada en puertos 8180/9199) | 98 | **98/98** |
| Functions unit / integración | `npm test` / `npm run test:integration` (igual que la anterior) | 60 / 22 | **60/60** / **22/22** |
| Web unit / integración | `npm test` / `vitest -c vitest.integration.config.ts` contra los emuladores vivos | 113 / 15 | **113/113** / **15/15** |
| Web `tsc` + `vite build` | `npm run build` | OK | **OK** |

---

## M. Qué no se puede probar en esta sesión

- **Backoff dinámico** (B-04): exige un servidor inalcanzable con la red activa. Se evidencia por configuración y unitarias.
- **Caducidad real de 72 h:** se prueba con el parámetro en 1 h (G-00), que es el mismo código.
- **Saldo inicial del día siguiente** con un cierre real de hoy: la hora confiable viene del servidor y no se puede adelantar. Se prueba con un cierre previo insertado (F-00/F-01).
- **MSG-11, MSG-14, MSG-25 y MSG-28 en un segundo cierre:** la UI ya impide esos casos. Los cubren las unitarias.
- **Despliegue, alertas de HT-09, HU-10, HU-11 y GPS:** fuera del alcance del Sprint 4 (diferidos al Sprint 5).
