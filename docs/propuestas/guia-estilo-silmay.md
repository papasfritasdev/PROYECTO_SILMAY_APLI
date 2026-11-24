# Guía de estilo SILMAY v0.1 (propuesta, pendiente de aprobación)

- **Estado:** APROBADA el 23/11/2026 (paleta "Roca, acero y señalización", Barlow Semi Condensed + Inter, logotipo provisional tipográfico). El modo "Cabina" se difiere al Sprint 5. Se aplica cuando se apruebe el plan del Sprint 4.
- **Alcance:** app móvil (Jetpack Compose, Material 3) y plataforma web (React + CSS con variables).
- **Fecha:** 23/11/2026

---

## 1. Concepto: "Roca, acero y señalización"

SILMAY trabaja con material pétreo y maquinaria pesada. La identidad parte de tres referencias del sitio de trabajo:

- **Roca y basalto:** neutros minerales cálidos, sobrios y sin brillo. Transmiten solidez.
- **Acero:** grafito y azul acero para la estructura de la interfaz. Comunican rigor y confianza, como corresponde a una herramienta de control y rendición de cuentas.
- **Señalización de seguridad:** ámbar de maquinaria, usado **solo** como acento de acción y de atención. Nunca decorativo.

**Tono "premium corporativo":** pocos colores, mucho aire, tipografía firme y números protagonistas. Sin degradados, sombras exageradas ni ilustraciones caricaturescas.

**Principio rector en campo:** *legible a pleno sol, operable con guantes y sin ambigüedad*. Cada pantalla de captura responde tres preguntas:
1. ¿Qué estoy registrando?
2. ¿Qué calculó el sistema?
3. ¿Ya se envió?

---

## 2. Paleta (contraste WCAG calculado)

### 2.1 Colores base

| Token | Hex | Uso | Contraste |
| :--- | :--- | :--- | :--- |
| `basalto-900` | `#14171A` | Texto principal; fondo de la barra superior móvil | 18,0:1 sobre blanco |
| `grafito-800` | `#1C2126` | Superficie de modo "cabina" (oscuro), menú lateral web | Blanco encima: 16,2:1 |
| `acero-700` | `#24303C` | Encabezados web, chips neutros | Blanco encima: 13,4:1 |
| `pizarra-600` | `#4A525C` | Texto secundario, iconos inactivos | 7,9:1 sobre blanco · 7,1:1 sobre `arena-50` |
| `piedra-300` | `#C9C4BA` | Bordes y divisores (no se usa para texto) | Decorativo |
| `arena-50` | `#F4F2EE` | Fondo general (blanco cálido, reduce el deslumbramiento frente al blanco puro) | Texto basalto: 16,1:1 |
| `blanco` | `#FFFFFF` | Tarjetas y campos | — |
| **`ambar-500`** | `#F2B705` | **Acento único:** botón primario, foco, selección | Texto basalto encima: 9,9:1 · **prohibido como texto sobre blanco (1,8:1)** |
| `azul-acero-600` | `#1F4E79` | Enlaces y acción primaria en web (se conserva el color actual) | Blanco encima: 8,7:1 |

### 2.2 Estados semánticos

Todos tienen ≥ 4,5:1 y se usan siempre junto con un **icono y un texto**, nunca con el color solo.

| Estado | Hex | Uso |
| :--- | :--- | :--- |
| `exito-700` | `#1B6B3A` (6,5:1) | Sincronizado, operativa, semáforo verde |
| `atencion-800` | `#7A4B00` (7,4:1 con texto blanco); fondo `#FFF4D6` | Pendiente, próximo mantenimiento, semáforo amarillo |
| `peligro-700` | `#A8321E` (6,7:1) | Rechazado, falla crítica, mantenimiento vencido, diferencia de caja |
| `info-600` | `#1F4E79` | Informativo |

### 2.3 Modos

- **"Exterior" (predeterminado en móvil):** fondo `arena-50`, tarjetas blancas, texto `basalto-900`, bordes de 1,5 dp en `pizarra-600` en los campos editables.
- **"Cabina" (oscuro, opcional):** para turnos nocturnos. Se activa manualmente y no sigue al sistema.
- **Se desactiva el color dinámico (Material You):** la identidad no puede depender del fondo de pantalla del teléfono.

---

## 3. Tipografía

| Rol | Familia | Peso / tamaño móvil | Peso / tamaño web |
| :--- | :--- | :--- | :--- |
| Títulos y cifras grandes | **Barlow Semi Condensed** (OFL), de carácter industrial, propio de la rotulación de maquinaria | SemiBold 24–28 sp | SemiBold 24–32 px |
| Texto e interfaz | **Inter** (OFL), muy legible en tamaños pequeños | Regular/Medium 16 sp mínimo (campos 18 sp) | 15–16 px |
| Números (horómetro, USD, horas) | Inter con cifras tabulares (`tnum`) | Medium 20–32 sp | 16–24 px |

- Las fuentes se **empaquetan** (`res/font` en Android; autoalojadas en web) para que funcionen sin conexión y sin depender de una CDN.
- **Escala móvil:** 12 (solo pies de página) / 14 / 16 / 18 / 22 / 28 / 36 sp. Nunca menos de 14 sp en información operativa.
- **Formato de los números:** `1 234,5 h`, `USD 1 250,00`, fecha `DD/MM/AAAA`, hora `HH:mm` (RNF-24).

---

## 4. Iconografía del sector

- **Base:** Material Symbols *Rounded*, peso 500, relleno al estar activo (licencia Apache 2.0).
- **Iconos mapeados:**

| Concepto | Icono |
| :--- | :--- |
| Maquinaria / cargadora | `front_loader` |
| Volqueta | `local_shipping` |
| Jornada / horómetro | `speed`, `timer` |
| Frente de extracción | `landslide` |
| Despacho | `conveyor_belt` / `inventory_2` |
| Gastos | `receipt_long` |
| Caja | `point_of_sale`, `payments` |
| Sincronización | `cloud_done`, `cloud_upload`, `cloud_off`, `sync_problem` |
| Falla | `build_circle` / `warning` |

- **Set propio mínimo:** 4 SVG lineales (excavadora, pila de pétreo, horómetro analógico, frente con talud) con el mismo trazo de 2 px y esquinas redondeadas, para no mezclar estilos.
- **Tamaño de los iconos:** 24 dp, y 32 dp en tarjetas de módulo. Siempre con `contentDescription`.

---

## 5. Componentes y medidas

| Componente | Especificación |
| :--- | :--- |
| Objetivo táctil | **≥ 56 dp en acciones primarias**, ≥ 48 dp en todo lo interactivo (uso con guantes). Separación mínima de 8 dp. |
| Botón primario (móvil) | Relleno `ambar-500`, texto `basalto-900`, 56–64 dp de alto, ancho completo, radio de 12 dp, con icono a la izquierda. Uno solo por pantalla. |
| Botón secundario | Contorno de 1,5 dp `basalto-900`, misma altura. |
| Botón destructivo o irreversible | Abre un diálogo de confirmación con resumen; la acción final va en `peligro-700`. |
| Campos | Etiqueta encima (no flotante), 18 sp, alto ≥ 56 dp. Los **valores calculados por el sistema** llevan fondo `arena-50`, candado y la leyenda "Calculado por el sistema". |
| Selector numérico | Campo grande con botones −/+ de 56 dp para cantidades y duraciones. |
| Tarjeta de módulo | Blanca, radio de 16 dp, icono de 32 dp, título y estado (ej. "Jornada en curso · 03:12 h"). |
| Barra de estado de sincronización | Fija bajo la barra superior en **todas** las pantallas: icono + texto ("Sin señal · 4 pendientes · último envío 14:05"); se toca para abrir "Mis registros". Altura de 48 dp. |
| Etiqueta de estado de registro | Pendiente (ámbar) · Sincronizado (verde) · Rechazado (rojo) · Observado (azul). Icono + texto. |
| Semáforo de flota (web) | Punto de 12 px + etiqueta textual + horas restantes; nunca solo color. |
| Tablas web | Encabezado `acero-700` con texto blanco, filas de 48 px, cifras alineadas a la derecha en `tnum`, filtros en una barra superior fija. |
| Estados vacío, carga y error | Ilustración lineal mínima + mensaje del catálogo MSG + acción ("Reintentar", "Conectarse para descargar catálogos"). Esqueletos de carga en web; en móvil, un indicador lineal bajo la barra. |

---

## 6. Jerarquía y patrones de pantalla

- **Móvil:**
  - Una tarea por pantalla.
  - Arriba, el contexto (máquina, frente y operador); en medio, solo los datos que el operador **debe** aportar; abajo, el resumen calculado y el botón primario fijo.
  - Sin preselecciones silenciosas en cliente, volqueta ni método de cobro.
- **Menú móvil:** tarjeta grande "Jornada en curso" (o "Iniciar jornada") en primer lugar, seguida de Despacho, Gastos, Cierre de caja y Mis registros. Los módulos no habilitados no se muestran.
- **Web:**
  - Menú lateral `grafito-800` con logotipo.
  - Área de contenido `arena-50`.
  - Encabezado de página con el título en Barlow, migas de pan y la acción principal a la derecha.
  - Densidad media. Ancho máximo de lectura de 1 280 px.

---

## 7. Redacción

- Español de Ecuador, en segunda persona formal ("Registre", "Verifique").
- Mayúscula solo inicial ("Cierre de jornada").
- Los mensajes de validación salen **solo** del catálogo MSG; las ayudas, de `strings.xml` o del módulo de textos web.
- Verbos concretos en los botones: "Iniciar jornada", "Sellar jornada", "Registrar despacho", "Cerrar caja".

---

## 8. Marca

- **Logotipo provisional tipográfico:** "SILMAY" en Barlow Semi Condensed Bold, con un trazo de talud estilizado en `ambar-500` sobre la "A". Se sustituye si SILMAY aporta un logotipo oficial.
- **Icono de app:** monograma "S" con talud, en ámbar sobre basalto. El ícono adaptativo se genera desde un vector.

---

## 9. Criterios de verificación (DoD de UX)

1. Accessibility Scanner (móvil) y axe (web) sin errores de contraste ni de objetivos táctiles.
2. Prueba en exterior: lectura a pleno sol con brillo automático, sin errores al capturar una jornada completa.
3. Prueba con guantes de trabajo: completar apertura, despacho y cierre sin toques erróneos.
4. Capturas antes y después de cada pantalla en el PR.

---

## 10. Decisiones que necesito de ti

1. ¿Apruebas la paleta "Roca, acero y señalización" con el ámbar como único acento?
2. ¿Barlow Semi Condensed + Inter, o prefieres una sola familia?
3. ¿SILMAY tiene un logotipo oficial, o uso el provisional tipográfico?
4. En móvil, ¿el modo "Cabina" (oscuro) entra en este sprint o se difiere?
