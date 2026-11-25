# Guía de Pruebas Manuales — Sistema completo (web + móvil + servidor)

> Recorrido de regresión de **todo** lo construido en los Sprints 1 a 4 sobre **Firebase Emulator Suite** (`silmay-dev`), sin nube.
> Rama probada: `feature/sp4-rediseno-ux` (`9974b56`). La guía vive en `feature/sp4-pruebas-manuales` (solo documentación).
> Amplía [`guia-pruebas-manuales-sprint-04.md`](guia-pruebas-manuales-sprint-04.md) (S4) y [`guia-pruebas-manuales-sprint-02.md`](guia-pruebas-manuales-sprint-02.md) (S2). Entre paréntesis se indica la prueba equivalente de esas guías, p. ej. *(S4 C-07)*.
> Agrega dos bloques de **integridad** pedidos el 25/11/2026: **HO (horómetro)** y **CJ (cierre de caja)**.
> Defectos: [`registro-defectos-sprint-04.md`](registro-defectos-sprint-04.md). Rutas Android relativas a `android/app/src/main/java/ec/silmay/app/`.

**Cómo usar esta guía**
- Marca ☐ → ☑ si pasa, ☒ si falla (con el ID de defecto) y ⊘ si no se pudo ejecutar (con el motivo).
- **"Esperado"** es lo que exige el requisito. Si el análisis de código ya anticipa que fallará, la fila dice **"Hoy (DEF-nn)"** con lo que se espera observar. Así la prueba confirma o descarta el defecto.
- **Reparto:** el asistente se encarga del entorno, la siembra, adb, las consultas a Firestore y Auth, logcat y las capturas (`adb exec-out screencap`). La persona solo toca la pantalla del AVD o del navegador.
- **Evidencia:** `evidencias-completa/<ID>.png|json|txt`, fuera del repositorio.
- El asistente presenta **una prueba a la vez** y hace una pausa cada 6.

---

## 0. Preparación

El entorno es el de la guía S4 §0 (emuladores auth/firestore/functions en `silmay-dev`, web en `http://localhost:5173`, Emulator UI en `http://127.0.0.1:4000`).

| Paso | Quién | Acción | Resultado esperado |
| :--- | :--- | :--- | :--- |
| 0.1 | Asistente | Comprueba los puertos 4000, 8080, 9099, 5001 y 5173 y `adb devices` | Todo abierto; `emulator-5554` (Pixel_7) y `emulator-5556` (Pixel_7a) en `device` |
| 0.2 | Asistente | `snap.mjs save` (instantánea de Auth + Firestore) | Punto de restauración antes de las pruebas destructivas |
| 0.3 | Asistente | Verifica la siembra: 6 cuentas, `EX-01` y `VOL-01`, catálogos con precio y `parametros/sistema` | Resumen por chat |
| 0.4 | Asistente | Siembra para CJ: cierre del **día anterior** de `operador@silmay.ec` con `saldoFinalUSD 25.00` *(S4 F-00)* | `cierresCaja` con fecha de ayer |

**Cuentas** (las contraseñas no se versionan: son las del inventario que el asistente entrega por chat; con la siembra estándar, las de S4 §0)

| Cuenta | Rol / zona | Dónde se usa |
| :--- | :--- | :--- |
| `admin@silmay.ec` | admin / administracion | Web (usuarios, maquinaria); en el móvil → MSG-13 |
| `contador@silmay.ec` | contador | Web (solo lectura); en el móvil → MSG-13 |
| `supervisor@silmay.ec` | supervisor / cantera-banos | Móvil (menú supervisor); en la web → MSG-13 |
| `a@silmay.ec` | supervisor / mina-banos | Móvil: segundo supervisor de otra zona |
| `operador@silmay.ec` | operador / cantera-banos | Pixel_7: casi todas las pruebas móviles |
| `operador.caducidad@silmay.ec` | operador / cantera-banos | Pixel_7a: MA-00 y pruebas de dos equipos (HO-12, CJ-12) |

PIN de trabajo: **`2580`**. Datos fijos: `EX-01`, `VOL-01`, frente `Frente 1`, cliente `Constructora Demo`.

> **Primer arranque de la app:** tras el login, la app **siempre** pide "Cree su PIN de acceso" y luego "Confirme su PIN". Es lo esperado (HU-17), no un error. Si la app se cierra en ese punto, al abrirla vuelve a esa pantalla.

**Mientras DEF-01 esté abierto**, las bajas, reactivaciones y cambios de zona sin contraseña los ejecuta el asistente con la callable `gestionarUsuario`, sin la clave `password`. El botón de la web se intenta igual y su fallo se anota.

### Orden recomendado y duración

| Orden | Bloque | Pruebas | Tiempo | Notas |
| :--- | :--- | :--- | :--- | :--- |
| 1 | **MA-00** caducidad (Pixel_7a) | 4 | 65 min en paralelo | Arrancarla primero |
| 2 | **WA** Web · acceso y sesión | 11 | 20 min (+30 de WA-09 en paralelo) | |
| 3 | **WU** Web · usuarios | 13 | 30 min | DEF-01 |
| 4 | **WM** Web · maquinaria | 11 | 25 min | |
| 5 | **WP** Web · panel y UX | 8 | 25 min | |
| 6 | **MA** Móvil · acceso, PIN y sesión | 19 | 50 min | |
| 7 | **MC** Móvil · catálogos offline | 3 | 10 min | |
| 8 | **MJ** Móvil · jornada | 14 | 60 min | Esperas de 7 min: intercalar con MD |
| 9 | **HO** Móvil · integridad del horómetro | 12 | 90 min | **Nuevo.** Esperas de 7 min |
| 10 | **MD** Móvil · despacho | 11 | 25 min | |
| 11 | **MG** Móvil · gastos | 8 | 15 min | |
| 12 | **MS** Móvil · sincronización | 9 | 40 min | |
| 13 | **MR** Móvil · Mis registros y UX | 9 | 35 min | |
| 14 | **MX** Robustez y rendimiento | 4 | 30 min | |
| 15 | **MT** Seguridad de plataforma | 3 | 5 min | |
| 16 | **SV** Servidor | 8 | 20 min | |
| 17 | **CJ** Móvil · cierre de caja e integridad | 16 | 50 min | **Nuevo. Siempre al final del día:** cerrar la caja bloquea despachos y gastos de `operador@` hasta mañana |
| | **Total** | **163** | **≈ 10 h** (2 jornadas) | |

---

## WA. Web · Acceso y sesión (HT-08, HU-01b, RNF-07)

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☑ WA-01 | Sin sesión, abre `http://localhost:5173/usuarios` *(S2 W-01)* | Redirige a `/login` | `web/src/features/auth/RutaProtegida.tsx` | `WA-01.png` |
| ☑ WA-02 | Login `admin@silmay.ec` *(S2 W-02)* | Panel con Monitoreo, Reportería, Alertas, Usuarios, Maquinaria y Catálogos | `web/src/domain/navigation/modulosPorRol.ts:22` | `WA-02.png` |
| ☑ WA-03 (Chrome; Firefox privado ⇒ OBS-07) | Contraseña errónea *(S4 H-10)* | **MSG-01** `Credenciales no válidas. Revise su usuario o contraseña.` | `web/src/data/repository/FirebaseAuthRepository.ts` | `WA-03.png` |
| ☑ WA-04 | Login `operador@silmay.ec` en la web *(S2 W-03)* | **MSG-13** `Esta plataforma no está habilitada para su rol.` y no entra | `IniciarSesionWebUseCase.ts` | `WA-04.png` |
| ☑ WA-05 | Login `supervisor@silmay.ec` en la web | **MSG-13** (el supervisor solo usa el móvil) | `modulosPorRol.ts` (sin módulos) | `WA-05.png` |
| ☑ WA-06 | Login `contador@silmay.ec`. Escribe a mano `/usuarios` y `/maquinaria` *(S2 W-17, W-25)* | Solo Monitoreo, Validación, Reportería y Alertas. Las dos rutas redirigen a `/` | `modulosPorRol.ts:23` | `WA-06.png` |
| ☐ WA-07 | Como admin, F5 *(S2 W-06)* | Sigue autenticado | `RestaurarSesionWebUseCase.ts` | — |
| ☐ WA-08 | "Cerrar sesión" y luego el botón Atrás del navegador | Va a `/login`; Atrás no vuelve a mostrar datos del panel | `AuthContext.tsx` | `WA-08.png` |
| ☐ WA-09 | **Inactividad (RNF-07)**: sesión de admin en una ventana aparte sin tocarla **30 min** *(S2 W-07)* | Se cierra sola y vuelve a `/login` | `web/src/hooks/useInactividad.ts` | `WA-09.png` |
| ☐ WA-10 | Login web de una cuenta **dada de baja** (se prepara en WU-09) | **MSG-03** `Cuenta deshabilitada. Contacte con la administración de SILMAY.` | `FirebaseAuthRepository.ts` (`user-disabled`) | `WA-10.png` |
| ☐ WA-11 | **Sin red:** DevTools → Network → **Offline** → login | **MSG-18** `No se pudo completar la operación. Intente nuevamente.` (no MSG-01). Vuelve a "No throttling" | `FirebaseAuthRepository.ts` | `WA-11.png` |

## WU. Web · Usuarios (HU-02)

Como admin → **Usuarios**.

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ WU-01 | Abre el módulo | Tabla con las 6 cuentas: rol, zona y estado con texto | `UsuariosPage.tsx` | `WU-01.png` |
| ☐ WU-02 | **Alta.** "Nuevo usuario": `Operador Web`, cédula `1109876548`, teléfono `0991234567`, `operador.web@silmay.ec`, contraseña `Opweb2026x`, zona `cantera-banos`, cargo `Operador`, rol **operador** → Guardar | Aparece activo en la tabla | Auth (claim `{"role":"operador"}`), `usuarios/{uid}` con `estado true` | `WU-02.png` |
| ☐ WU-03 | **Rol elegido = rol guardado.** Repite el alta con rol **supervisor** (`sup.web@silmay.ec`, cédula `0105551238`) y comprueba **antes de guardar** que el selector muestra Supervisor | Claim `{"role":"supervisor"}`. Si queda `operador`, se registra (OBS-02 sugiere que el valor por defecto se confunde) | Auth, `usuarios`, `auditoria` (`CREATE` con `rol`) | `WU-03.json` |
| ☐ WU-04 | **Validaciones:** cédula `1234567890`, teléfono `123`, contraseña `abc`, correo `x@` *(S2 W-10)* | Cada campo marcado con su ayuda y **Guardar deshabilitado** | `validarUsuario.ts`, `identidad.ts` | `WU-04.png` |
| ☐ WU-05 | **Correo duplicado** `contador@silmay.ec` con otra cédula válida *(S2 W-11)* | **MSG-17** `Ya existe un usuario registrado con ese correo o cédula.` | `gestionarUsuario.ts` | `WU-05.png` |
| ☐ WU-06 | **Cédula duplicada** `1109876548` con correo nuevo | **MSG-17** | ídem | `WU-06.png` |
| ☐ WU-07 | **Editar sin contraseña:** cargo del supervisor → Guardar *(S4 H-13)* | Se guarda y queda un `UPDATE` en `auditoria`. **Hoy (DEF-01):** MSG-18, nada cambia | Network (`POST gestionarUsuario` 400) | `WU-07.png` |
| ☐ WU-08 | **Editar con contraseña nueva:** cambia el rol de `operador.web` a **supervisor** y pon contraseña `Opweb2026y` | Se guarda. Claim `supervisor`. En el móvil, `operador.web` entra con la contraseña nueva al **menú de supervisor** | Auth, `auditoria`, móvil | `WU-08.png` |
| ☐ WU-09 | **Baja** de `operador.web` *(S2 W-12)* | Estado inactivo, Auth *disabled*, `fechaBaja`. **Hoy (DEF-01):** MSG-18. El asistente la ejecuta por la callable para seguir | Auth, `usuarios` | `WU-09.png` |
| ☐ WU-10 | **Reactivar** `operador.web` *(S2 W-13)* | Activo; `fechaBaja` desaparece. **Hoy (DEF-01):** MSG-18; lo hace el asistente | `usuarios` | `WU-10.png` |
| ☐ WU-11 | **Autoprotección** en la fila del admin *(S2 W-14)* | "Dar de baja" deshabilitado y el rol bloqueado al editarse | `UsuariosPage.tsx`, `UsuarioFormulario.tsx` | `WU-11.png` |
| ☐ WU-12 | **Auditoría** *(S2 W-16)* | Un documento por alta, edición o baja: `accion`, `usuarioId` = UID del admin, `fecha` y antes/después | `auditoria` | `WU-12.json` |
| ☐ WU-13 | **Sesión revocada en el móvil.** Con `operador.web` dentro del móvil, el asistente lo da de baja. Abre la app con red | Pasa a "Cuenta deshabilitada" (MSG-03) | Pantalla | `WU-13.png` |

## WM. Web · Maquinaria (HU-09)

Como admin → **Maquinaria**. Usa `EX-02` y `VOL-02`: `EX-01` y `VOL-01` las usa el móvil.

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ WM-01 | Abre el módulo *(S4 H-12)* | `EX-01` con `2 500,0 h` (o lo que deje HO), próximo `2 750,0 h` y semáforo con texto | `MaquinariaPage.tsx` | `WM-01.png` |
| ☐ WM-02 | **Alta** `EX-02` (CAT 336, excavadora, base `1200.5`, intervalo `250`) *(S2 W-18)* | Mientras escribes: próximo **1 450,5 h**. Se guarda `operativa` | `maquinaria/EX-02` | `WM-02.png` |
| ☐ WM-03 | **Volqueta sin placa** `VOL-02`; luego placa `AB-12` | Guardar deshabilitado en los dos casos. Con `PCC-0456` se guarda | `validarMaquina.ts` | `WM-03.png` |
| ☐ WM-04 | **Código duplicado** `ex-01` *(S2 W-20)* | **MSG-09** `Ya existe una unidad de maquinaria registrada con ese código/placa.` y `EX-01` intacta | `FirebaseMaquinariaRepository.ts` | `WM-04.png` |
| ☐ WM-05 | **Placa duplicada** `pba1234` | **MSG-09** | ídem | `WM-05.png` |
| ☐ WM-06 | **Límites:** base `-1`, intervalo `0`, base `abc` | Guardar deshabilitado | `validarMaquina.ts` | `WM-06.png` |
| ☐ WM-07 | **Editar** `EX-02` *(S2 W-22)* | Código, horómetro base e intervalo **no** editables; marca y modelo sí | `MaquinaFormulario.tsx` | `WM-07.png` |
| ☐ WM-08 | **Baja** de `EX-02`; en el móvil (con red) abre Apertura de jornada | `EX-02` `inactiva` (rojo con texto). En el móvil **no** se ofrece una máquina inactiva | `maquinaria/EX-02`; selector del móvil | `WM-08.png`, `WM-08-movil.png` |
| ☐ WM-09 | **Reactivar** `EX-02` *(S2 W-23)* | `operativa`, o `requiere_mantenimiento` si ya alcanzó el límite | `flota.ts` (`estadoAlReactivar`) | `WM-09.png` |
| ☐ WM-10 | **El horómetro se actualiza desde el campo.** Tras HO-06, recarga | `EX-01` muestra el `horometroActual` que dejó `procesarJornada` | `maquinaria/EX-01` | `WM-10.png` |
| ☐ WM-11 | *(Opcional)* **Protección en el servidor.** Dos admins: el segundo, en incógnito, deja `EX-03` sin guardar; el primero lo da de baja (asistente, DEF-01); el segundo guarda *(S2 W-24)* | **MSG-13**; no se crea; `auditoria` con `PERMISSION_DENIED` y `coleccion maquinaria` | Reglas, `auditoria` | `WM-11.json` |

## WP. Web · Panel y UX (HU-20)

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ WP-01 | **Inicio admin** *(S4 H-11)* | Menú lateral grafito con el indicador del módulo activo y tarjetas de módulo | `InicioPage.tsx` | `WP-01.png` |
| ☐ WP-02 | Abre Monitoreo, Reportería, Alertas y Catálogos | Estado vacío "módulo pendiente" en los 4, sin errores | `ModuloPendiente.tsx` | `WP-02.png` |
| ☐ WP-03 | **Login a 1440 × 900** | Banda de marca y tarjeta centrada | `LoginPage.tsx` | `WP-03.png` |
| ☐ WP-04 | **820 px** en Login, Inicio, Usuarios y Maquinaria *(S4 H-14)* | Sin huecos; las tablas se desplazan dentro de su contenedor | `styles.css` | `WP-04-*.png` |
| ☐ WP-05 | **Fuentes autoalojadas** *(S4 H-15)* | Solo `localhost:5173/fonts/…`; nada de Google Fonts | DevTools → Network | `WP-05.png` |
| ☐ WP-06 | **Foco con Tab** *(S4 H-16)* | Doble anillo visible en todo control | — | `WP-06.png` |
| ☐ WP-07 | **axe** en login, inicio, maquinaria y usuarios *(S4 H-17)* | 0 críticos o serios | Extensión axe | `WP-07-*.png` |
| ☐ WP-08 | **Consola limpia:** recorre todos los módulos con DevTools → Console | Sin errores ni avisos rojos | Consola | `WP-08.png` |

---

## MA. Móvil · Acceso, PIN y sesión (HU-01a, HU-07, HU-17)

### MA-00 Caducidad de la sesión offline (Pixel_7a, en paralelo) *(S4 G-00a–d)*

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☑ MA-00a (T0 = 06:17 GMT del AVD; ver OBS-05/06) | `horasCaducidadSesionOffline = 1` (asistente). Login `operador.caducidad@silmay.ec` → crear PIN `2580` → gasto en línea `G00-1` (Combustible, 5, Efectivo, EX-01). Anota **T0** | Menú del Operador; gasto **Sincronizado** | `gastos`, `parametros/sistema` | `MA-00a.png` |
| ☑ MA-00b | Modo avión; a T0 + 5 min, gasto `G00-2` | **Pendiente**: la sesión sigue válida | Pantalla | `MA-00b.png` |
| ☐ MA-00c | Sin reiniciar el equipo, a **T0 + 61 min**: gasto, despacho y jornada | **MSG-29** `Su sesión sin conexión caducó. Conéctese a Internet para seguir registrando; sus registros pendientes se seguirán enviando.` en los tres | `GestorSesionSegura.kt:163-175` | `MA-00c.png` |
| ☐ MA-00d | Quita el modo avión | `G00-2` sube y se puede volver a capturar. El asistente restaura el parámetro a **72** | `gastos` | `MA-00d.png` |

### MA-01…19 (Pixel_7)

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ MA-01 | **Primer login sin red** *(S4 A-01)* | **MSG-02** `Se requiere conexión a Internet para el registro inicial de su cuenta en este dispositivo.` | `AuthRepositoryImpl.kt:66` | `MA-01.png` |
| ☐ MA-02 | Con red: login `operador@`, contraseña errónea | **MSG-01** | `IniciarSesionUseCase.kt` | `MA-02.png` |
| ☐ MA-03 | Login `admin@silmay.ec` y luego `contador@silmay.ec` | **MSG-13** en los dos | `Rol.habilitadoEnMovil` | `MA-03.png` |
| ☐ MA-04 | **PIN trivial** `1234`, `1111`, `9876` *(S4 G-01)* | **MSG-30** `El PIN debe tener de 4 a 6 dígitos y no ser una secuencia simple (como 1111 o 1234).` | `SesionSegura.kt:52` | `MA-04.png` |
| ☐ MA-05 | **Confirmación distinta** `2580` / `2581`; luego `2580` / `2580` *(S4 G-02)* | **MSG-31** `Los PIN ingresados no coinciden.` → luego Menú del Operador con "Zona asignada: cantera-banos" | `GestorSesionSegura.kt:105` | `MA-05.png` |
| ☐ MA-06 | **Reapertura con PIN** con red y en modo avión *(S4 G-03)* | "Ingrese su PIN" → menú, sin contraseña | `PinScreen.kt` | `MA-06.png` |
| ☐ MA-07 | **Intentos persistentes:** `0000` ×2, reabrir, `0000` *(S4 G-04)* | **MSG-32** `PIN incorrecto.`: restantes 4 → 3 → (tras reabrir) 2 | `AlmacenSesionKeystore.kt:70` | `MA-07.png` |
| ☐ MA-08 | **Bloqueo** al 5.º fallo *(S4 G-05)* | **MSG-33** `PIN bloqueado tras 5 intentos fallidos. Inicie sesión con su correo y contraseña (requiere conexión).` → login → PIN nuevo | `GestorSesionSegura.kt:89` | `MA-08.png` |
| ☐ MA-09 | **Olvidé mi PIN** *(S4 G-06)* | **MSG-34** `Por seguridad, inicie sesión con su correo y contraseña (requiere conexión).` | `SesionViewModel.kt:172` | `MA-09.png` |
| ☐ MA-10 | **Logout con pendientes:** modo avión → gasto `MA10-1` → Cerrar sesión *(S4 A-05)* | Diálogo "Registros pendientes de sincronización" y la sesión **no** se cierra | `MenuPrincipalScreen.kt:70` | `MA-10.png` |
| ☐ MA-11 | Con red, espera "Todo sincronizado" → Cerrar sesión *(S4 A-06)* | Cierra sin diálogo; `MA10-1` en el servidor | `gastos` | `MA-11.json` |
| ☐ MA-12 | **Supervisor en el móvil:** login `supervisor@silmay.ec` | "Menú del Supervisor" con su zona; solo las opciones de su rol | `MenuPrincipalScreen.kt:51` | `MA-12.png` |
| ☐ MA-13 | **Supervisor de otra zona:** login `a@silmay.ec`. Abre "Mis registros" | Zona `mina-banos`; no ve registros de `cantera-banos` | Pantalla; reglas `canReadOperational` | `MA-13.png` |
| ☐ MA-14 | **Baja con captura previa sin red** *(S4 G-07)* | Gasto aceptado; `revisionesCuenta/gastos_{id}` con `motivo 'baja'`; la app pasa a "Cuenta deshabilitada" | `revisionesCuenta`, `usuarios` | `MA-14.json` |
| ☐ MA-15 | **MSG-03 al reabrir** *(S4 G-08)* | **MSG-03** y sin botón "Cerrar sesión" | `CuentaDesactivadaScreen.kt` | `MA-15.png` |
| ☐ MA-16 | **Reactivación** *(S4 G-09)* | Login → PIN nuevo → menú | `usuarios/{uid}` | `MA-16.png` |
| ☐ MA-17 | **Cambio de zona con captura previa** *(S4 G-11a)* | Aceptado con la zona vieja y `revisionesCuenta` con `motivo 'cambio-zona'` | `firestore.rules:112` | `MA-17.json` |
| ☐ MA-18 | **Cambio de zona con captura posterior** *(S4 G-11b)* | **Rechazado** y auditado; "Mis registros" lo muestra como Rechazado | `auditoria` | `MA-18.png` |
| ☐ MA-19 | *(Opcional)* **Actualización desde el Sprint 3** *(S4 G-10)* | MSG-34 → crear PIN | `GestorSesionSegura.kt:86` | `MA-19.png` |

## MC. Móvil · Catálogos y uso sin conexión (HU-07)

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ MC-01 | Modo avión: abre Despacho, Jornada y Gastos *(S4 A-03)* | Catálogos completos desde la caché; barra "Sin señal · sin pendientes" | `CatalogoRepositoryImpl.kt:28` | `MC-01.png` |
| ☐ MC-02 | En modo avión, el asistente crea "Grava" (14/112). Quita el modo avión *(S4 A-04)* | "Grava" aparece con precio 14,00 sin cerrar sesión | `catalogos/materiales/items/grava` | `MC-02.png` |
| ☐ MC-03 | El asistente sube el precio de Piedra a 20 m³. Con red, abre Despacho | El precio nuevo se aplica a despachos nuevos; los anteriores conservan 18,00. Al terminar se restaura | `despachos` | `MC-03.png` |

## MJ. Móvil · Jornada de maquinaria (HU-04, HU-18)

> Cada cierre exige **≥ 6 min** de jornada (MSG-19). Mientras esperas, avanza con MD o MG.

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ MJ-01 | **Sin preselecciones:** "Iniciar jornada" sin elegir nada *(S4 C-01)* | **MSG-24** `Complete todos los campos obligatorios para continuar.` y campos marcados | `JornadaViewModel.kt:144` | `MJ-01.png` |
| ☐ MJ-02 | **Apertura** EX-01, Frente 1 *(S4 A-11, C-02)* | Horómetro inicial = referencia, con candado; hora de inicio del sistema | `jornadas/{uuid}` (`estado 'abierta'`, `horometroReferencia`, `controlTiempo.fuente 'servidor'`) | `MJ-02.png` |
| ☐ MJ-03 | **Jornada única:** vuelve a entrar a Jornada *(S4 A-12)* | Abre "Jornada en curso"; no se puede abrir otra | `IniciarJornadaUseCase.kt:73` | `MJ-03.png` |
| ☐ MJ-04 | **Pausa con hora del sistema:** Almuerzo → Pausar; 2 min → Reanudar *(S4 C-11)* | "En pausa: Almuerzo desde las HH:MM" y luego una fila con la duración; nada editable | `deducciones[]` | `MJ-04.png` |
| ☐ MJ-05 | **Pausa sobre pausa** *(S4 C-12)* | Solo se ofrece "Reanudar trabajo" | `PausasJornadaUseCase.kt:71` | `MJ-05.png` |
| ☐ MJ-06 | **Falla con descripción corta:** Falla hidráulica · Crítica · `Fuga`; luego `Fuga en manguera principal` *(S4 A-13)* | **MSG-06** `La descripción de la novedad debe tener al menos 10 caracteres.` → luego "En pausa" | `tieneFallaCritica true` | `MJ-06.png` |
| ☐ MJ-07 | **Cierre antes de 6 min** (jornada nueva a los 2 min) *(S4 C-13)* | **MSG-19** `La jornada debe durar al menos 6 minutos para poder cerrarse.` | `CalculadoraJornada.kt:73` | `MJ-07.png` |
| ☐ MJ-08 | **Horómetro final menor** (inicial − 1) *(S4 A-14)* | **MSG-05** `El horómetro final no puede ser menor al horómetro inicial. Por favor verifique el tablero de la máquina.` | `CalculadoraJornada.kt:57` | `MJ-08.png` |
| ☐ MJ-09 | **Horómetro final igual** al inicial | **MSG-05** (debe ser mayor) | ídem | `MJ-09.png` |
| ☐ MJ-10 | **Pausas ≥ duración:** pausa de 7 min en una jornada de 8 *(S4 A-15)* | **MSG-12** `Las horas restadas no pueden superar la duración de la jornada.` | `CalculadoraJornada.kt:80` | `MJ-10.png` |
| ☐ MJ-11 | **Confirmar cierre → Cancelar** *(S4 H-05)* | No se cierra nada; sigue en curso | `JornadaEnCursoScreen.kt:58` | `MJ-11.png` |
| ☐ MJ-12 | **Cierre normal:** jornada de ≥ 7 min, Δ coherente (+0,1) → Sellar | Diálogo con brutas, restadas, efectivas y Δ con candado y **sin** aviso de revisión. `estado 'cerrada'`, `revisionCliente` +1 | `jornadas`; `procesarJornada` | `MJ-12.png`, `MJ-12.json` |
| ☐ MJ-13 | **Ajuste con motivo:** "El tablero muestra otro valor" referencia + 3,5 sin motivo; luego con motivo *(S4 C-03)* | **MSG-20** `Indique el motivo por el que el horómetro difiere del último registrado para esta máquina.` → abre marcada (`horometro-ajustado`) | `IniciarJornadaUseCase.kt:83` | `MJ-13.json` |
| ☐ MJ-14 | **Reloj del teléfono ± 10 min con red** *(S4 C-15)* | `fechaHora` = hora real; `controlTiempo.sospechoso true`; en una jornada: `reloj-sospechoso` | `RelojConfiable.kt:57` | `MJ-14.json` |

## HO. Móvil · Integridad del horómetro (nuevo, 25/11/2026)

**Objetivo:** comprobar si el horómetro puede inflarse sin límite, varias veces seguidas o ignorando el tiempo real.

**Antes de empezar:** el asistente anota `maquinaria/EX-01.horometroActual` (**R**). Al terminar el bloque lo restaura a **R**, para no contaminar las demás pruebas.

| ID | Prueba | Esperado (requisito) | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ HO-01 | **Δ excesivo en una jornada corta.** Abre EX-01 (inicial R). Espera 7 min. "Revisar y cerrar jornada" con horómetro final **R + 100** | El sistema **no** debe aceptar 100 h de motor en 7 min de jornada sin bloqueo o justificación, ni cargarlas al horómetro oficial. **Hoy (DEF-02):** el diálogo dice "Quedará marcada para revisión: el motor marcó más horas que la jornada.", sella y `EX-01` sube a **R + 100** | Diálogo; `jornadas` (`motivosRevision ['delta-supera-jornada']`, `validacionServidor`); `maquinaria/EX-01.horometroActual` antes y después | `HO-01.png`, `HO-01.json` |
| ☐ HO-02 | **Repetición encadenada.** Repite HO-01 dos veces más (inicial sugerido = valor inflado; final + 100 cada vez) | Tras el primer caso anómalo, el sistema debe impedir o retener los siguientes. **Hoy (DEF-02):** cada jornada suma 100 h → EX-01 en **R + 300** en ~25 min; la referencia sugerida sube cada vez | `maquinaria/EX-01`; Apertura (horómetro sugerido) | `HO-02.txt` (antes/después por jornada) |
| ☐ HO-03 | **Valor absurdo.** Cierre con horómetro final `999999,9` | Tope o rechazo. **Hoy:** se espera que lo acepte (DEF-02); anota si la entrada limita los dígitos | Pantalla; `jornadas` | `HO-03.png` |
| ☐ HO-04 | **Ajuste inicial al alza sin tope.** Apertura → "El tablero muestra otro valor" = **R + 5000** con motivo `prueba` | Tope configurable o validación de supervisor. **Hoy (DEF-02):** abre marcada `horometro-ajustado` sin más | `jornadas` | `HO-04.json` |
| ☐ HO-05 | **Retroceso del horómetro.** Apertura con el tablero en **R − 500** y motivo | El horómetro no retrocede (business-formulas §1.3): debe rechazarse. **Hoy (DEF-02):** se acepta con motivo; al cerrar, el servidor marca `horometro-inicial-difiere-de-maquina` y **suma el Δ igual** | `jornadas`; `validacionServidor.motivos` | `HO-05.json` |
| ☐ HO-06 | **Control positivo:** jornada de ~12 min reales sin pausas, Δ `0,2` | Sin aviso de revisión; `validacionServidor.coherente true`; EX-01 sube exactamente 0,2 | `jornadas`, `maquinaria` | `HO-06.json` |
| ☐ HO-07 | **Reloj adelantado sin ancla (tras reiniciar).** Abre una jornada con red. Modo avión. El asistente ejecuta `adb reboot`. Desactiva la hora automática y adelanta **+5 h**. Abre la app (PIN) y cierra con Δ `5,0`. Restablece la hora automática y la red | La hora de salida no debe salir del reloj del teléfono sin marca. **Hoy (DEF-03):** horas brutas ≈ 5 h, Δ "coherente", **sin** `reloj-sospechoso` ni revisión | `jornadas` (`controlTiempoCierre.fuente 'dispositivo'`, `sospechoso false`, `horasBrutas`); `validacionServidor` | `HO-07.json`, captura de Ajustes |
| ☐ HO-08 | **Reloj adelantado con ancla (control).** Con red, sin reiniciar: adelanta +3 h, cierra una jornada de 7 min con Δ 0,1 | Horas brutas ≈ 0,1 (hora real del servidor); `controlTiempoCierre.sospechoso true`; `reloj-sospechoso` | `RelojConfiable.kt:57` | `HO-08.json` |
| ☐ HO-09 | **Formato de entrada.** Final `2500,47`, letras, negativo y vacío | Se guarda `2 500,5`; letras y signo no se pueden escribir; vacío → **MSG-24** | `CerrarJornadaUseCase` (`redondearUnDecimal`) | `HO-09.png` |
| ☐ HO-10 | **¿Quién ve las jornadas marcadas?** Busca en la web (admin y contador) las jornadas de HO-01 a HO-05 | Debe existir una bandeja de "jornadas en revisión". **Hoy (DEF-02 d):** no existe (Monitoreo es "módulo pendiente"); la marca no la ve nadie | Web | `HO-10.png` |
| ☐ HO-11 | **Impacto en el mantenimiento.** Tras HO-02, Maquinaria en la web | Con `horometroActual ≥ próximo` (2 750), la unidad pasa a `requiere_mantenimiento` (rojo). **Hoy:** sigue "Operativa": el cambio automático es de HU-10, diferida al Sprint 5. Se anota como observación | Web Maquinaria | `HO-11.png` |
| ☐ HO-12 | **Misma máquina, dos operadores a la vez.** Pixel_7 (`operador@`) y Pixel_7a (`operador.caducidad@`) abren EX-01 casi a la vez; los dos cierran a los 7 min con Δ 0,1 | Una máquina no puede estar en dos jornadas a la vez: debe impedirse o marcarse. **Hoy (análisis):** las dos se abren con la misma referencia; la segunda en procesarse queda `horometro-inicial-difiere-de-maquina` y **las dos suman** | `jornadas`, `maquinaria/EX-01` | `HO-12.json` |

> Al terminar HO: el asistente restaura `EX-01.horometroActual = R` y anota en el registro las jornadas de prueba creadas.

## MD. Móvil · Despacho de pétreos (HU-03, HU-18)

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ MD-01 | **Sin preselecciones** *(S4 C-01)* | **MSG-24** | `DespachoViewModel.kt:156` | `MD-01.png` |
| ☐ MD-02 | **En línea:** Arena fina · m³ · `12,5` · Constructora Demo · VOL-01 · Frente 1 · Efectivo *(S4 A-07)* | Precio `USD 15,00`, valor `USD 187,50` y total `USD 187,50` con candado; "Despacho guardado en el dispositivo." | `despachos/{uuid}` | `MD-02.json` |
| ☐ MD-03 | **Cantidad 0** *(S4 A-08)* | **MSG-24** | `RegistrarDespachoUseCase.kt:68` | `MD-03.png` |
| ☐ MD-04 | **Viajes `1,5`** *(S4 C-08)* | **MSG-26** `La cantidad en viajes debe ser un número entero.` | `:69` | `MD-04.png` |
| ☐ MD-05 | **Precio en vivo:** Piedra m³ 10 → Viajes 2 *(S4 C-07)* | 180,00 → 288,00 al instante | `CotizadorDespacho` | `MD-05.png` |
| ☐ MD-06 | **Descuento** (a) sin motivo, (b) = valor, (c) 10 con motivo *(S4 C-09)* | **MSG-22** `Indique el motivo del descuento aplicado.` / **MSG-23** `El descuento no puede ser negativo ni igualar o superar el valor del despacho.` / total 170,00 | `valorDespachoCoherente` | `MD-06.json` |
| ☐ MD-07 | **Material sin precio** (Ripio viaje = null) *(S4 C-10)* | **MSG-21** `El material seleccionado no tiene precio registrado en el catálogo. Contacte con la administración.` | `:71` | `MD-07.png` |
| ☐ MD-08 | **Offline:** Piedra · m³ · 2 · Transferencia *(S4 A-09)* | Se guarda al instante como **Pendiente** y sube al volver la red | `despachos` | `MD-08.png` |
| ☐ MD-09 | **Crédito:** Arena normal · m³ · 5 · Crédito | Se guarda; no suma al efectivo de la caja (CJ-02) | `despachos.metodoCobro 'credito'` | `MD-09.json` |
| ☐ MD-10 | **Cantidad extrema** `99999` m³ | Debe existir un límite razonable o una confirmación. Se anota lo que ocurra (sin tope ⇒ observación) | `despachos` | `MD-10.png` |
| ☐ MD-11 | *(Opcional)* **Memoria llena** *(S4 A-10)* | **MSG-04** `Memoria insuficiente en el dispositivo para guardar el registro.` | `FirestoreRegistroOperativoRepository.kt:96` | `MD-11.png` |

## MG. Móvil · Gastos diarios (HU-06)

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ MG-01 | **Total del día:** Combustible 45,50 Efectivo + Repuestos 12,25 Transferencia *(S4 E-01)* | "Total gastado hoy" suma +57,75, con el desglose por método | `RegistrarGastoUseCase.kt:43` | `MG-01.png` |
| ☐ MG-02 | **Monto 0** y **monto negativo** *(S4 E-02)* | **MSG-07** `Ingrese un valor monetario válido.` | `:77` | `MG-02.png` |
| ☐ MG-03 | **"Otros" sin descripción** *(S4 E-03)* | **MSG-24** y "Obligatoria para el rubro «Otros»." | `:71` | `MG-03.png` |
| ☐ MG-04 | **Sin comprobante** *(S4 E-04)* | **MSG-24** | `:68` | `MG-04.png` |
| ☐ MG-05 | **Comprobante repetido:** dos gastos con `MG05-1` | Debería advertirse el duplicado. Se anota lo que ocurra (si se aceptan los dos ⇒ observación) | `gastos` | `MG-05.txt` |
| ☐ MG-06 | **Decimales:** monto `10,005` | Se guarda redondeado a 2 decimales (10,01 o 10,00, según la regla); anota cuál | `gastos.montoUSD` | `MG-06.json` |
| ☐ MG-07 | **Etiqueta Pendiente → Sincronizado** *(S4 E-05)* | Cambia sola, con icono y texto | `GastoRepositoryImpl.kt` | `MG-07.png` |
| ☐ MG-08 | **Documento completo** *(S4 E-06)* | `rubro`, `metodoPago`, `numeroComprobante`, `unidadId`, `secuenciaDispositivo`, `controlTiempo` y `estadoValidacion 'pendiente'` | `gastos/{uuid}` | `MG-08.json` |

## MS. Móvil · Sincronización (HU-08, HT-07, HT-13)

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ MS-01 | **Reanudación automática:** 3 gastos sin red, red con la app abierta *(S4 A-17)* | "Sin señal · 3 pendientes" → "Enviando" → "Todo sincronizado" | `gastos` | `MS-01.png` |
| ☐ MS-02 | **Idempotencia:** alterna el modo avión 3 veces en 10 s mientras envía *(S4 A-18)* | Sin duplicados | `gastos` por comprobante | `MS-02.txt` |
| ☐ MS-03 | **Trabajo programado** *(S4 B-01)* | Job periódico de 15 min con restricción de red | `dumpsys jobscheduler` | `MS-03.txt` |
| ☐ MS-04 | **App cerrada (deslizada):** despacho + gasto sin red, deslizar, red *(S4 B-02)* | Suben **sin abrir la app** (`Worker result SUCCESS`) | logcat, `pidof` | `MS-04.txt` |
| ☐ MS-05 | *(Informativa)* **Forzar detención** *(S4 B-03)* | No sube hasta abrir la app (comportamiento de Android) | logcat | `MS-05.txt` |
| ☐ MS-06 | **Backoff** *(S4 B-04)* | Exponencial, 30 s | `dumpsys` | `MS-06.txt` |
| ☐ MS-07 | **Cierre de jornada rechazado** *(S4 B-05)* | `PERMISSION_DENIED` en `auditoria` (`jornadas`, `update`) | `auditoria` | `MS-07.json` |
| ☐ MS-08 | **Barra con rechazo** *(S4 B-06)* | "1 registro rechazado · revise sus registros" → Mis registros | Pantalla | `MS-08.png` |
| ☐ MS-09 | **Correlativo sin huecos** al final del día *(S4 C-06)* | `secuenciaDispositivo` 1…n sin huecos ni repetidos | Consulta del asistente | `MS-09.txt` |

## MR. Móvil · Mis registros y experiencia de usuario (HU-20)

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ MR-01 | **Mis registros** con filtros *(S4 H-01)* | Todos, Pendientes, Rechazados y Enviados con conteo; etiqueta con icono y texto | `MisRegistrosScreen.kt` | `MR-01.png` |
| ☐ MR-02 | **Quitar rechazado** → Cancelar / Quitar *(S4 H-02)* | Diálogo; `auditoria` conserva el rechazo | Pantalla | `MR-02.png` |
| ☐ MR-03 | **Barra en todas las pantallas** y sus 4 estados *(S4 H-03)* | Textos exactos en cada pantalla con sesión | `BarraSincronizacion.kt` | `MR-03-*.png` |
| ☐ MR-04 | **La barra abre Mis registros** *(S4 H-04)* | Con rechazados navega; sin ellos sincroniza | — | `MR-04.png` |
| ☐ MR-05 | **Estados vacío, carga y error** *(S4 H-06)* | Icono, título y texto del catálogo | Pantalla | `MR-05-*.png` |
| ☐ MR-06 | **Tamaños táctiles** *(S4 H-07)* | Botones ≥ 56 dp; resto ≥ 48 dp | `uiautomator dump` | `MR-06.txt` |
| ☐ MR-07 | **Contraste** al 100 % y al 30 % de brillo *(S4 H-08)* | Legible | Visual | `MR-07-*.png` |
| ☐ MR-08 | **Accessibility Scanner** *(S4 H-09)* | Sin hallazgos graves | App | `MR-08-*.png` |
| ☐ MR-09 | **Rotación y fuente grande:** Ajustes → tamaño de fuente máximo; recorre Despacho y Caja en vertical y horizontal | Nada se corta ni se superpone; los montos siguen visibles | Visual | `MR-09-*.png` |

## MX. Robustez y rendimiento

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ MX-01 | **Matar la app durante una captura** *(S4 I-01)* | Registro completo o inexistente; la pausa persiste | Firestore | `MX-01.txt` |
| ☐ MX-02 | **Reiniciar el AVD con pendientes** *(S4 I-02)* | Los 3 siguen Pendiente y suben sin duplicarse | Firestore | `MX-02.txt` |
| ☐ MX-03 | **50 registros offline** *(S4 I-03)* | 50 sin duplicados; total correcto | Consulta | `MX-03.txt` |
| ☐ MX-04 | **Guardado local p95 ≤ 2 s** *(S4 I-04)* | p95 ≤ 2,0 s | getevent + uiautomator | `MX-04.txt` |

## MT. Seguridad de la plataforma móvil (RNF-05)

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ MT-01 | Manifiesto *(S2 B-01)* | `allowBackup="false"`, `dataExtractionRules`, `fullBackupContent` | `AndroidManifest.xml` | `MT-01.txt` |
| ☐ MT-02 | `adb shell bmgr backupnow ec.silmay.app` *(S2 B-02)* | No respalda nada | Salida | `MT-02.txt` |
| ☐ MT-03 | Configuración de red de debug *(S2 B-03)* | Texto plano solo hacia `10.0.2.2`, `localhost` y `127.0.0.1` | `network_security_config.xml` | — |

## SV. Servidor (HT-09, HT-05, HT-12)

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ SV-01 | **procesarJornada** tras MJ-12 *(S4 D-01)* | `procesada true`, `validacionServidor` completo y el horómetro sube el Δ recalculado | `jornadas`, `maquinaria` | `SV-01.json` |
| ☐ SV-02 | **Reentrega** *(S4 D-02)* | No suma dos veces | `maquinaria` | `SV-02.txt` |
| ☐ SV-03 | **Valores del cliente incoherentes** *(S4 D-03)* | `coherente false`, `horas-brutas-difieren`; acumula el Δ recalculado | `jornadas` | `SV-03.json` |
| ☐ SV-04 | **La referencia la alimenta el servidor** *(S4 D-04)* | El horómetro sugerido = `horometroActual` | Apertura | `SV-04.png` |
| ☐ SV-05 | **Reglas visibles:** pestaña Requests durante MD-02 y CJ-07 | ALLOW en las escrituras válidas; DENY en MS-07 y MA-18 | Emulator UI → Firestore → Requests | `SV-05.png` |
| ☐ SV-06 | **Escritura directa prohibida:** con el token de `operador@`, el asistente intenta editar `maquinaria/EX-01.horometroActual` y borrar un gasto | DENY en los dos (`allow delete: if false`; maquinaria solo admin) | Respuesta REST 403 | `SV-06.txt` |
| ☐ SV-07 | **Respaldo mensual** *(S2 H-02, H-03)* | `respaldoMensual` cargada (pubsub ignorado en el emulador); cron `0 3 1 * *` America/Guayaquil | Log de emuladores; `respaldoMensual.ts` | `SV-07.txt` |
| ☐ SV-08 | **Suites automáticas** (ver S4 §L) | Unit 297, reglas 98, Functions 60/22, web 113/15, instrumentadas 20 | Fase 0 | S4 §L |

---

## CJ. Móvil · Cierre de caja e integridad (HU-19) — **al final del día**

Cuenta `operador@silmay.ec` en el Pixel_7, salvo que se indique otra. El cierre del día anterior (paso 0.4) tiene `saldoFinalUSD 25.00`. El asistente ajusta los esperados con los despachos y gastos de hoy que ya existan.

| ID | Prueba | Esperado | Dónde verificarlo | Evidencia |
| :--- | :--- | :--- | :--- | :--- |
| ☐ CJ-01 | **Cuadre calculado.** Abre "Cierre de caja" *(S4 F-01)* | Saldo inicial **25,00** (cierre anterior); cobrado en efectivo, gastos en efectivo y **efectivo esperado = 25 + cobrado − gastos**, todo con candado; conteos en plural | `CierreCajaUseCase.kt:34` | `CJ-01.png` |
| ☐ CJ-02 | **Solo el efectivo cuenta.** Revisa que el despacho a crédito (MD-09), el de transferencia (MD-08) y el gasto por transferencia (MG-01) aparecen en sus totales pero **no** cambian el efectivo esperado | Esperado = saldo + cobrado en efectivo − gastos en efectivo | `CierreCaja.kt:58` | `CJ-02.png` |
| ☐ CJ-03 | **Faltante sin motivo:** contado = esperado − 5 *(S4 F-02)* | Diferencia **−5,00** en vivo; **MSG-27** `Indique el motivo de la diferencia entre el efectivo contado y el esperado.` | `:141` | `CJ-03.png` |
| ☐ CJ-04 | **Sobrante sin motivo:** contado = esperado + 5 | Diferencia **+5,00**; **MSG-27** (también exige motivo) | `:141` | `CJ-04.png` |
| ☐ CJ-05 | **Diferencia de medio centavo:** contado = esperado + 0,004 | Redondea a 2 decimales: diferencia 0,00, **sin** exigir motivo | `UMBRAL_DIFERENCIA` | `CJ-05.png` |
| ☐ CJ-06 | **Entregado > contado**, entregado negativo y contado vacío *(S4 F-03)* | **MSG-07** `Ingrese un valor monetario válido.` | `:126` | `CJ-06.png` |
| ☐ CJ-07 | **Cierre válido:** contado = esperado − 5, motivo `Faltante por cambio`, entregado = contado − 10 → Revisar → **Cerrar caja** *(S4 F-04)* | Saldo para el siguiente cierre **10,00**; "La caja de este día ya está cerrada."; documento con la aritmética exacta; Requests **ALLOW** | `cierresCaja/{uuid}` | `CJ-07.png`, `CJ-07.json` |
| ☐ CJ-08 | **Solo lectura:** vuelve a entrar *(S4 F-05)* | Resumen del cierre sin botón para cerrar otra vez | Pantalla | `CJ-08.png` |
| ☐ CJ-09 | **Bloqueo de movimientos:** despacho y gasto *(S4 F-06)* | **MSG-28** `La caja de este día ya fue cerrada. No se pueden registrar más cobros ni gastos con esta fecha.` | `RegistrarDespachoUseCase.kt:168`, `RegistrarGastoUseCase.kt:81` | `CJ-09.png` |
| ☐ CJ-10 | **Cierre sin conexión** (Pixel_7a, `operador.caducidad@`, tras MA-00): un despacho en efectivo, modo avión, cierre, red | Se guarda Pendiente y sube con **ALLOW**; el saldo inicial es 0,00 (no tiene cierres previos) | `cierresCaja` | `CJ-10.json` |
| ☐ CJ-11 | **Borrar datos de la app tras cerrar.** El asistente ejecuta `adb shell pm clear ec.silmay.app` en el Pixel_7 (sin pendientes: verificar antes). Login `operador@` → PIN → "Cierre de caja" | La caja de hoy figura **cerrada** y no se puede volver a cerrar; los movimientos siguen bloqueados (MSG-28). **Hoy (DEF-04, análisis):** la caché vacía hace que figure **abierta**, con saldo inicial **0,00** y totales en 0 | Pantalla; `cierresCaja` (¿un segundo documento del mismo día?) | `CJ-11.png` |
| ☐ CJ-12 | **Segundo cierre del mismo día.** Si CJ-11 permitió cerrar: registra un gasto en efectivo de 5 y cierra la caja | Imposible: un solo cierre por operador y día. **Hoy (DEF-04):** se espera un **segundo `cierresCaja`** con la misma `fecha`, aceptado por las reglas (ALLOW) | `cierresCaja` filtrado por `userId` y `fecha` | `CJ-12.json` |
| ☐ CJ-13 | **Movimiento posterior al cierre desde otro equipo.** Con la caja de `operador@` cerrada, inicia sesión con `operador@` en el Pixel_7a y registra un despacho en efectivo | Rechazado (o marcado) por ser posterior al cierre. **Hoy (DEF-04):** como la caché del Pixel_7a no tiene el cierre, se acepta y no figura en ningún cierre | `despachos`; `cierresCaja.despachosIds` | `CJ-13.json` |
| ☐ CJ-14 | **Saldo inicial inventado (servidor).** El asistente crea, con el token de `operador@` y vía REST, un cierre de mañana con aritmética coherente pero `saldoInicialUSD 999.00` | Las reglas deben exigir saldo inicial = saldo final del cierre anterior (10,00). **Hoy (DEF-04):** ALLOW. El documento se borra después con el Admin del emulador | Respuesta REST; Requests | `CJ-14.txt` |
| ☐ CJ-15 | **Arrastre del saldo:** el saldo inicial 25,00 de CJ-01 vino del cierre de ayer *(S4 F-07)* | Coincide con `saldoFinalUSD` del cierre de la preparación 0.4 | `cierresCaja` | Ver CJ-01 |
| ☐ CJ-16 | **Validación por el contador:** como contador, busca en la web el cierre de CJ-07 | **Hoy:** no hay pantalla (HU-13, Sprint 5). Observación: nadie revisa todavía los cierres ni sus diferencias | Web | `CJ-16.png` |

---

## Mensajes, matriz del revisor y qué no se puede probar

- **Aprobación de MSG-19 a MSG-34:** tabla de la guía S4 §J (sin cambios). Si DEF-02 o DEF-04 se aprueban para arreglo, harán falta mensajes nuevos (p. ej. "El horómetro final excede el tiempo transcurrido de la jornada" y "Conéctese a Internet para cerrar la caja"), que pasarían por la misma aprobación.
- **Matriz del revisor:** S4 §K. Este recorrido agrega las evidencias de HO y CJ a las observaciones 2 (discrecionalidad) y 3 (rendición de cuentas).
- **No probable aquí:** el backoff dinámico, la caducidad real de 72 h (se prueba con 1 h), el saldo del día siguiente con la hora real, el despliegue, las alertas (HU-11), el semáforo automático (HU-10), Monitoreo, Validación y Reportería (Sprint 5).

## Registro de resultados por bloque

| Bloque | Total | ☑ Pasa | ☒ Falla | ⊘ No ejecutada | Defectos |
| :--- | :--- | :--- | :--- | :--- | :--- |
| MA-00 | 4 | | | | |
| WA | 11 | | | | |
| WU | 13 | | | | DEF-01 |
| WM | 11 | | | | |
| WP | 8 | | | | |
| MA | 19 | | | | |
| MC | 3 | | | | |
| MJ | 14 | | | | |
| HO | 12 | | | | DEF-02, DEF-03 |
| MD | 11 | | | | |
| MG | 8 | | | | |
| MS | 9 | | | | |
| MR | 9 | | | | |
| MX | 4 | | | | |
| MT | 3 | | | | |
| SV | 8 | | | | |
| CJ | 16 | | | | DEF-04 |
| **Total** | **163** | | | | |

---

## Resultado del plan corto (25/11/2026, 08:40–09:58)

Por falta de tiempo, el usuario pidió validar solo lo más importante: 14 pruebas que cubren las 5 observaciones del revisor y los defectos por confirmar. Entorno: emuladores reiniciados y datos restaurados de la copia del 25/11; AVD arrancados en frío con zona `America/Guayaquil`. Ese día los seriales se invirtieron: Pixel_7 = `emulator-5556`, Pixel_7a = `emulator-5554`.

| # | Prueba (equivalente) | Resultado | Evidencia / defecto |
| :--- | :--- | :--- | :--- |
| 1 | MA-00a: login, PIN y gasto `G00-3` en línea (Pixel_7a, T0 08:42) | ☑ | `controlTiempo.sospechoso false`, desfase 0,3 s: OBS-06 era un artefacto del *quickboot* |
| 2 | MJ-03 tras borrar los datos: ¿ve la jornada abierta del servidor? | ☒ | **DEF-05** |
| 3 | Abrir una segunda jornada EX-01 | ☒ | **DEF-05**: 2 jornadas `abierta` del mismo usuario (`c38a954c`, `a55ce33b`) |
| 4 | MD-05/06: precio de catálogo y descuento (MSG-22, MSG-23, total 170,00) | ☑ | Observación: el motivo es texto libre (acepta "sin motivo") |
| 5 | HO-01: cierre con Δ 100 en 0,2 h | ☒ | **DEF-02 confirmado**: `delta-supera-jornada`, `coherente false` y EX-01 2 500 → 2 600 (restaurado a 2 500) |
| 6 | MS-04: sincronización con la app cerrada | ☑ | `Worker result SUCCESS` 09:02:48; `MS04-1` en el servidor sin abrir la app |
| 7 | MA-07/08: intentos de PIN persistentes y bloqueo (MSG-32, MSG-33) | ☑ | — |
| 8 | CJ-01/CJ-11: cuadre tras borrar los datos de la app | ☒ | **DEF-04 confirmado**: saldo inicial 0 (esperado 25), transferencia 0 (720), gastos 8,50 (58,50), esperado 331,50 (306,50) |
| 9 | CJ-03/CJ-07: diferencia, MSG-27 y cierre | ☑ | `cierresCaja/0d7e00ab`, saldo final 6,50, ALLOW |
| 10 | CJ-09: MSG-28 en despacho y gasto | ☑ | Nada nuevo en el servidor |
| 11 | CJ-12/CJ-14: segundo cierre del mismo día | ☒ | **DEF-04**: `cierresCaja/ca25e4f3` aceptado con saldo inicial 0; demuestra también que no se valida la continuidad del saldo |
| 12 | MA-14: baja con jornada pendiente sin red | ☑ (con observación) | Jornada `8e8f3855` aceptada; `revisionesCuenta` con `motivo 'baja'`. **OBS-08**: la app no se bloquea hasta reabrirla (revalidación cada 10 min) |
| 13 | MA-16 + MR-03: reactivación y barra de sincronización | ☑ | — |
| 14 | MA-00c/d: caducidad (MSG-29) y envío al reconectar | ☑ | `G00-4` en el servidor 09:58:33; parámetro restaurado a 72 h |

**Totales:** 9 ☑ · 5 ☒ (DEF-02 ×1, DEF-04 ×2, DEF-05 ×2) · 1 observación nueva (OBS-08).

**Lo que la web no muestra:** hoy no hay ninguna pantalla para ver jornadas, despachos, gastos ni cierres (Monitoreo, Validación y Reportería son "módulo pendiente", Sprint 5). Lo único que se refleja es el horómetro actual de cada máquina. Toda la actividad del operador se verifica en la Emulator UI (`http://127.0.0.1:4000/firestore`).

**Respaldo de los datos de la sesión:** `C:\Users\mcnek\silmay-qa-respaldos\datos-2026-11-25-0955.json`, fuera del repositorio. Se restaura con `snap.mjs restore`.
