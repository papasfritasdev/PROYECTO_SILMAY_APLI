# Registro de Defectos — Pruebas manuales de los Sprints 3 y 4

> Acompaña a [`guia-pruebas-manuales-sprint-04.md`](guia-pruebas-manuales-sprint-04.md). Rama probada: `feature/sp4-rediseno-ux` (`9974b56`).
> **Regla de la sesión:** durante las pruebas no se modifica código. Cada defecto lleva un arreglo propuesto, que se implementa solo con aprobación y en una rama aparte.

**Severidad**
- **Crítica:** pérdida de datos, falla de seguridad o bloqueo de una observación del revisor.
- **Alta:** un criterio de aceptación no se cumple.
- **Media:** funciona, pero con un error visible o una regla incompleta.
- **Baja:** cosmético, de documentación o de entorno de pruebas.

**Estados:** Abierto · Aprobado para arreglo · Corregido (rama/commit) · Descartado (con motivo).

---

## 1. Defectos

| ID | Prueba | Severidad | Pasos | Esperado | Obtenido | Evidencia | Causa probable | Arreglo propuesto | Estado |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| DEF-01 | H-13, G-07, G-09, G-11 (HU-02 CA3) | **Alta** | Web como admin → Usuarios → "Editar" a `supervisor@silmay.ec` → rol Supervisor, **Contraseña vacía** → Guardar. O bien "Dar de baja" a cualquier usuario | El perfil se actualiza (cambio de rol o baja lógica) y queda un `UPDATE` en `auditoria` | Banda **MSG-18** `No se pudo completar la operación. Intente nuevamente.` y nada cambia. **Ningún campo está inválido** en el cliente: `validarUsuario` da `[]` para los 5 perfiles y `aria-invalid=false` en todos los campos. Consola: sin errores. Network: `OPTIONS 204` y `POST …/southamerica-east1/gestionarUsuario` → **HTTP 400** en 25 ms. Respuesta directa de la función: `{"error":{"message":"La contraseña debe tener al menos 8 caracteres e incluir letras y números.","status":"INVALID_ARGUMENT"}}`. Logs de Functions en el emulador: ninguna línea (un `HttpsError invalid-argument` se devuelve al cliente sin registrarse). Solo funcionan las ediciones **con** contraseña nueva | Reproducción en Chrome (25/11/2026), `scratchpad/repro-hu02.mjs`: la misma llamada con `password: null` da 400; sin la clave `password` da 200 | (1) `normalizarUsuario` (`web/src/domain/validation/validarUsuario.ts`, `password: password.length > 0 ? password : undefined`) deja `password: undefined`, y el SDK web de Functions lo serializa como **`null`** (`encode(undefined) → null` en `@firebase/functions`). (2) `gestionarUsuario.ts:94` trata `null` como contraseña informada (`data.password !== undefined && data.password !== ""`) y `esContrasenaValida(null)` falla. (3) La prueba de integración de la baja (`FirebaseUsuariosRepository.integration.test.ts:91`) **elimina la clave** antes de llamar al repositorio y no pasa por `GuardarUsuarioUseCase`/`normalizarUsuario`, así que no detecta el fallo. Regresión desde el Sprint 2 (HU-02); el Sprint 4 no tocó estos archivos | (a) Web: omitir la clave si está vacía (`...(password ? { password } : {})`). (b) Servidor, defensa en profundidad: `contrasenaInformada = typeof data.password === "string" && data.password !== ""` (null equivale a no informada). (c) Prueba de integración que llame a `GuardarUsuarioUseCase.ejecutar`/`cambiarEstado` sin contraseña. (d) Prueba unitaria de `validarPayload` con `password: null`. Rama propuesta: `fix/hu02-edicion-sin-contrasena` desde `feature/sp4-rediseno-ux` | Abierto |

---

## 2. Observaciones de la Fase 0 (verificación previa, 24/11/2026)

No son defectos de la app, pero conviene registrarlas.

| ID | Tipo | Severidad | Observación | Evidencia | Propuesta | Estado |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| OBS-01 | Documentación | Baja | El handover §1.1 dice que lint deja "2 avisos `PluralsCandidate`". La corrida desde cero da **0 errores y 104 avisos**: 2 `PluralsCandidate` (los aceptados), 74 `UnusedResources`, 14 `GradleDependency`, 11 `NewerVersionAvailable`, 1 `OldTargetApi`, 1 `RedundantLabel` y 1 `AndroidGradlePluginVersion`. No hay errores; la cifra del handover solo describe una categoría | `android/app/build/reports/lint-results-debug.xml` | Precisar la línea del handover ("0 errores; 104 avisos, de los cuales 2 `PluralsCandidate` aceptados"). En el Sprint 5 (HT-14), limpiar los `UnusedResources` (p. ej. los `mipmap-*dpi/*.webp` heredados, ya anotados en la Fase 2) | Abierto |
| OBS-02 | Datos de entorno | Baja | En el emulador vivo, `contador@silmay.ec` y `supervisor@silmay.ec` tienen el claim **`role: operador`**. La `auditoria` muestra que la web envió `rol: 'operador'` al crearlos. La zona del contador es texto libre ("Cantera - Riobamba"). En cambio, `a@silmay.ec` se creó bien como supervisor: el selector de rol funciona, así que lo más probable es que no se cambiara el valor por defecto del formulario | `auditoria` (CREATE del 25/11 02:59 y 03:01 UTC) | La edición del rol desde la web falla: es **DEF-01**. **Workaround de siembra (25/11, no es un arreglo):** `scratchpad/siembra-workaround.mjs` fija el claim `role` en el emulador de Auth (`accounts:update` con `customAttributes`) y `usuarios/{uid}.rol` (PATCH con `Bearer owner`): contador → `contador`, supervisor → `supervisor`. Esto **no** deja entrada en `auditoria`. `a@silmay.ec` (supervisor, `mina-banos`), sembrada a mano por el usuario, ya tenía su rol correcto | Mitigado con el workaround |
| OBS-03 | Datos de entorno | Baja | La siembra no incluye `maquinaria`: no hay ni `EX-01` ni `VOL-01`, así que no se puede abrir una jornada ni registrar un despacho. `scripts/` no tiene un script de maquinaria (en las fases del Sprint 4 se sembró por REST) | `snap.mjs summary`: sin colección `maquinaria` | El asistente la siembra en el paso 0.7. Para el Sprint 5: agregar `scripts/sembrar-maquinaria.ts --local` | Resuelto en la siembra (25/11): `EX-01` (excavadora CAT 320, 2 500,0 h, intervalo 250, próximo 2 750,0) y `VOL-01` (volqueta Hino GH, placa `PBA-1234`, 0,0 h, intervalo 500), creadas con el token del admin a través de las reglas (ALLOW) |
| OBS-04 | Infraestructura de pruebas | Baja | `test:rules` (`firestore.rules.test.ts:197`) y la integración web (`web/src/test/emuladores.ts`) tienen fijado `projectId: 'silmay-dev'` y borran Auth y Firestore. Corridas contra los emuladores del recorrido manual destruyen la siembra. La integración de Functions ya acepta `GCLOUD_PROJECT` | `firebase/functions/test/rules/firestore.rules.test.ts:197,209` | Aceptar `GCLOUD_PROJECT` también en reglas y web (p. ej. `demo-silmay-pruebas`). En esta sesión se mitigó con `emulators:exec` aislado (puertos 8180/9199) y la instantánea `snap.mjs` | Abierto |

---

## 3. Sugerencias de Accessibility Scanner y axe

| ID | Herramienta | Pantalla | Sugerencia | Severidad | Decisión |
| :--- | :--- | :--- | :--- | :--- | :--- |
| — | — | — | *(se llena en H-09 y H-17)* | — | — |
