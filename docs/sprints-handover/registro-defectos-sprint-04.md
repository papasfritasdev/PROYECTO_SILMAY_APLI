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
| — | — | — | *(sin defectos registrados todavía)* | — | — | — | — | — | — |

---

## 2. Observaciones de la Fase 0 (verificación previa, 24/11/2026)

No son defectos de la app, pero conviene registrarlas.

| ID | Tipo | Severidad | Observación | Evidencia | Propuesta | Estado |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| OBS-01 | Documentación | Baja | El handover §1.1 dice que lint deja "2 avisos `PluralsCandidate`". La corrida desde cero da **0 errores y 104 avisos**: 2 `PluralsCandidate` (los aceptados), 74 `UnusedResources`, 14 `GradleDependency`, 11 `NewerVersionAvailable`, 1 `OldTargetApi`, 1 `RedundantLabel` y 1 `AndroidGradlePluginVersion`. No hay errores; la cifra del handover solo describe una categoría | `android/app/build/reports/lint-results-debug.xml` | Precisar la línea del handover ("0 errores; 104 avisos, de los cuales 2 `PluralsCandidate` aceptados"). En el Sprint 5 (HT-14), limpiar los `UnusedResources` (p. ej. los `mipmap-*dpi/*.webp` heredados, ya anotados en la Fase 2) | Abierto |
| OBS-02 | Datos de entorno | Baja | En el emulador vivo, `contador@silmay.ec` y `supervisor@silmay.ec` tienen el claim **`role: operador`**. La `auditoria` muestra que la web envió `rol: 'operador'` al crearlos. La zona del contador es texto libre ("Cantera - Riobamba"). En cambio, `a@silmay.ec` se creó bien como supervisor: el selector de rol funciona, así que lo más probable es que no se cambiara el valor por defecto del formulario | `auditoria` (CREATE del 25/11 02:59 y 03:01 UTC) | Corregir el rol desde la web (Usuarios → Editar) antes del bloque H (paso 0.9 de la guía). Si al editar el rol **no** se guarda, pasa a ser un defecto de HU-02 | Abierto |
| OBS-03 | Datos de entorno | Baja | La siembra no incluye `maquinaria`: no hay ni `EX-01` ni `VOL-01`, así que no se puede abrir una jornada ni registrar un despacho. `scripts/` no tiene un script de maquinaria (en las fases del Sprint 4 se sembró por REST) | `snap.mjs summary`: sin colección `maquinaria` | El asistente la siembra en el paso 0.7. Para el Sprint 5: agregar `scripts/sembrar-maquinaria.ts --local` | Abierto |
| OBS-04 | Infraestructura de pruebas | Baja | `test:rules` (`firestore.rules.test.ts:197`) y la integración web (`web/src/test/emuladores.ts`) tienen fijado `projectId: 'silmay-dev'` y borran Auth y Firestore. Corridas contra los emuladores del recorrido manual destruyen la siembra. La integración de Functions ya acepta `GCLOUD_PROJECT` | `firebase/functions/test/rules/firestore.rules.test.ts:197,209` | Aceptar `GCLOUD_PROJECT` también en reglas y web (p. ej. `demo-silmay-pruebas`). En esta sesión se mitigó con `emulators:exec` aislado (puertos 8180/9199) y la instantánea `snap.mjs` | Abierto |

---

## 3. Sugerencias de Accessibility Scanner y axe

| ID | Herramienta | Pantalla | Sugerencia | Severidad | Decisión |
| :--- | :--- | :--- | :--- | :--- | :--- |
| — | — | — | *(se llena en H-09 y H-17)* | — | — |
