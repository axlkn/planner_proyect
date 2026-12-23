# Datos de prueba manuales

Conjunto de datos de ejemplo para revisar manualmente todas las pantallas y reglas de negocio de Life Planner en el emulador. Se cargan en la base Room real de la app a través de `PlannerRepository` (las mismas validaciones, normalizaciones, transiciones de sesiones y recálculos que usa la UI), no con SQL directo.

El sembrador es la prueba instrumentada `DatosPruebaSeederTest` (`Planner/base/app/src/androidTest/java/com/example/planner/DatosPruebaSeederTest.kt`). Antes de sembrar borra la base existente para partir siempre de los mismos datos y, al terminar, comprueba con aserciones los conteos, progresos, pesos, estados y disponibilidad resultantes.

> **Seguridad:** `DatosPruebaSeederTest` se **omite** en una ejecución normal de `.\gradlew.bat :app:connectedDebugAndroidTest`. Solo actúa si se pasa el argumento de instrumentación `-e sembrarDatosDePrueba true`.

## Fechas dinámicas

Todos los datos se generan en relación con la fecha del dispositivo (`LocalDate.now()`), así que la semana actual, las fechas vencidas, la de hoy y las futuras siempre son correctas el día en que se siembra. En un emulador con fecha **23 de diciembre de 2026** (miércoles) los ciclos quedan así:

| Ciclo | Fechas | Cursos |
| --- | --- | --- |
| `2026-II` (actual) | 01-08-2026 → 31-01-2027 | 5 cursos |
| `2026-I` (pasado) | 01-02-2026 → 31-07-2026 | 2 cursos |
| `2027-I` (futuro) | 01-02-2027 → 31-07-2027 | sin cursos (estado vacío) |

En general: el ciclo actual contiene la fecha de hoy; el pasado termina el día anterior a que empiece el actual; el futuro empieza el día siguiente a que termine el actual. Si se siembra en el primer semestre, los nombres pasan a `año-I` (actual), `(año-1)-II` (pasado) y `año-II` (futuro).

**Conteos:** 3 ciclos, 7 cursos, 19 actividades, 16 subtareas, 15 sesiones, 7 días habituales (8 franjas) y 2 excepciones (2 franjas).

## Cobertura de pruebas

### Ciclos, cursos y estados vacíos

- Ciclo actual con 5 cursos y actividades, ciclo pasado con historial completado y ciclo futuro sin cursos.
- Curso sin actividades: `Inglés Técnico` solo tiene 2 actividades; `Álgebra Lineal` e `Historia de la Cultura` tienen 1 cada uno y están en el ciclo pasado.
- Actividades independientes (`cursoId = null`): una sin fecha límite y otra con fecha y progreso manual.
- Actividad sin descripción, sin esfuerzo estimado y sin fecha límite: `Renovar carnet universitario`.

### Actividades

| Actividad | Curso | Tipo / Prioridad / Estado | Fecha límite | Progreso y modo | Qué prueba |
| --- | --- | --- | --- | --- | --- |
| Leer capítulo 3: derivadas y aplicaciones | Cálculo II | Tarea / Alta / Pendiente | hoy + 2 | 25 % manual | Progreso manual sin unidades |
| Problema de optimización | Cálculo II | Tarea / Media / Pendiente | hoy − 6 | 40 % manual | **Vencida** con progreso manual |
| Informe de optimización | Cálculo II | Tarea / Media / En progreso | hoy + 11 | 65 % automático, **personalizado 50/30/20** | Pesos personalizados por subtarea; borrar/agregar una subtarea debe abrir el diálogo de reajuste |
| Examen parcial de Cálculo II | Cálculo II | Evaluación / Alta / En progreso | hoy + 7 | 83 % automático, **equitativo con unidades mixtas** (subtarea con sesiones + subtarea completada + sesión directa) | Fórmula `(50 + 100 + 100) / 3 = 83` |
| Proyecto integrador de POO | POO | Proyecto / Alta / En progreso | hoy + 14 | 40 % automático, **equitativo con 4 subtareas** | Reparto en vivo; subtareas con 100, 60, 0, 0 |
| Prácticas de laboratorio de POO | POO | Tarea / Media / En progreso | hoy + 12 | 70 % automático, **personalizado 70/30 por sesiones directas** | Pesos por sesión directa; sesión finalizada + pendiente |
| Entrega de práctica 1 de POO | POO | Tarea / Baja / Completada | hoy − 2 | 100 % manual | Completada con fecha pasada: **no** es vencida |
| Feria de proyectos del semestre | POO | Evento académico / Baja / Pendiente | hoy + 9 | 0 % manual | Tipo evento, sin descripción ni esfuerzo |
| Tarea de laboratorio de Física | Física Mecánica | Tarea / Alta / Pendiente | hoy − 3 | 50 % automático, equitativo (2 subtareas) | **Vencida** automática; subtarea pendiente con sesión futura |
| Exposición de dinámica rotacional | Física Mecánica | Evaluación / Media / En progreso | hoy + 4 | 35 % automático, equitativo (4 sesiones directas) | Sesión finalizada, **pausada con 40 %**, pendiente y **sin programar** |
| Repaso de cinemática | Física Mecánica | Tarea / Baja / En progreso | hoy + 5 | 0 % automático (2 sesiones) | Sesión **en marcha** (progreso 0 hasta pausar/finalizar) |
| Quiz de la unidad 2 | Inglés Técnico | Evaluación / Media / Pendiente | **hoy** | 0 % manual | Vence hoy y **todavía no** está vencida |
| Grabación de presentación oral | Inglés Técnico | Tarea / Baja / En progreso | hoy + 10 | 60 % manual | Progreso manual en estado En progreso |
| Renovar carnet universitario | — (independiente) | Tarea / Baja / Pendiente | sin fecha | 0 % manual | Independiente, sin fecha ni descripción ni esfuerzo |
| Entrega de formulario de beca | — (independiente) | Tarea / Alta / Pendiente | hoy + 3 | 10 % manual | Independiente con progreso manual bajo |
| Proyecto de investigación de Metodología | Metodología | Proyecto / Alta / En progreso | hoy + 8 | 53 % automático, equitativo entre 3 subtareas | Subtarea con sesiones y **pesos personalizados 60/40**; subtarea completada; subtarea pendiente |
| Entrega de anteproyecto | Metodología | Tarea / Alta / Pendiente | hoy + 6 | 100 % automático (2 subtareas completas) | **100 % sin cambiar el estado**: el progreso no modifica el estado manual |
| Ensayo sobre la Ilustración | Historia de la Cultura | Tarea / Media / Completada | pasado | 100 % manual | Historial de ciclo pasado |
| Examen final de Álgebra Lineal | Álgebra Lineal | Evaluación / Alta / Completada | pasado | 100 % manual | Historial de ciclo pasado |

Se cubren los 3 tipos (`Tarea`, `Evaluación`, `Proyecto`, `Evento académico`), las 3 prioridades y los 3 estados de actividad. Además hay actividades con descripción y sin descripción, con esfuerzo y sin esfuerzo, y con fecha límite y sin ella.

### Subtareas y pesos

| Subtarea | Actividad | Estado | Progreso | Peso / notas |
| --- | --- | --- | --- | --- |
| Recopilar datos y gráficas | Informe de optimización | Completada | 100 % | 50 % |
| Redactar análisis | Informe de optimización | En progreso | 50 % | 30 % |
| Revisión y entrega | Informe de optimización | Pendiente | 0 % | 20 % |
| Repasar límites y continuidad | Examen parcial de Cálculo II | En progreso | 50 % | Equitativo; 2 sesiones propias (1 finalizada, 1 pendiente) |
| Resolver examen de práctica | Examen parcial de Cálculo II | Completada | 100 % | Equitativo |
| Diseñar diagrama de clases | Proyecto integrador de POO | Completada | 100 % | Equitativo |
| Implementar modelo de datos | Proyecto integrador de POO | En progreso | 60 % | Equitativo |
| Escribir pruebas unitarias | Proyecto integrador de POO | Pendiente | 0 % | Equitativo |
| Documentar la API | Proyecto integrador de POO | Pendiente | 0 % | Equitativo |
| Armar el circuito de medición | Tarea de laboratorio de Física | Completada | 100 % | Equitativo |
| Tomar mediciones y tabular datos | Tarea de laboratorio de Física | Pendiente | 0 % | Equitativo; 1 sesión pendiente |
| Revisar fuentes bibliográficas | Proyecto de investigación de Metodología | Completada | 100 % | Equitativo |
| Redactar marco teórico | Proyecto de investigación de Metodología | En progreso | 60 % | **Sesiones con pesos 60/40** (una finalizada y una pendiente) |
| Preparar sustentación | Proyecto de investigación de Metodología | Pendiente | 0 % | Equitativo; 1 sesión pendiente |
| Definir pregunta de investigación | Entrega de anteproyecto | Completada | 100 % | Equitativo |
| Justificar el problema | Entrega de anteproyecto | Completada | 100 % | Equitativo |

### Sesiones y calendario

Con `hoy` = miércoles 23-12-2026, la semana mostrada es lun 21 → dom 27:

| Día | Hora | Sesión / asociación | Estado | Progreso |
| --- | --- | --- | --- | --- |
| hoy − 2 (lun 21) | 08:00–09:00 | Prácticas de laboratorio de POO (directa) | Finalizada | 100 % |
| hoy − 2 | 10:00–11:00 | Repasar límites y continuidad (subtarea) | Finalizada | 100 % |
| hoy − 2 | 15:00–16:30 | Examen parcial de Cálculo II (directa) | Finalizada | 100 % |
| hoy − 2 | 17:00–18:00 | Exposición de dinámica rotacional (directa) | Finalizada | 100 % |
| hoy − 1 (mar 22) | 15:00–16:00 | Redactar marco teórico (subtarea) | Finalizada | 100 % |
| **hoy (mié 23)** | 11:00–12:00 | Repaso de cinemática (directa) | **En marcha** | 0 % |
| **hoy** | 14:00–15:00 | Exposición de dinámica rotacional (directa) | **Pausada** | 40 % (parcial 40, 20 min trabajados) |
| **hoy** | 16:00–16:45 | Repasar límites y continuidad (subtarea) | Pendiente | 0 % |
| **hoy** | 18:00–19:30 | Prácticas de laboratorio de POO (directa) | Pendiente | 0 % |
| hoy + 1 (jue 24) | 15:00–16:00 | Redactar marco teórico (subtarea) | Pendiente | 0 % |
| hoy + 2 (vie 25) | 18:00–19:00 | Repaso de cinemática (directa) | Pendiente | 0 % |
| hoy + 3 (sáb 26) | 10:00–11:00 | Preparar sustentación (subtarea) | Pendiente | 0 % |
| hoy + 4 (dom 27) | 10:00–11:00 | Tomar mediciones y tabular datos (subtarea) | Pendiente | 0 % |
| hoy + 7 (mié 30) | 09:00–10:30 | Exposición de dinámica rotacional (directa) | Pendiente | 0 % |
| sin programar | — | Exposición de dinámica rotacional (directa) | Pendiente | 0 % |

Y en las fechas límite de actividades: **hoy** vence `Quiz de la unidad 2`; `Entrega de práctica 1 de POO` (completada) tiene fecha pasada; `Problema de optimización` y `Tarea de laboratorio de Física` son las **2 vencidas** de la franja superior.

Esto permite revisar:

- Vista **Semana** (lun 21–dom 27) con sesiones en distintos días/horas, una sesión **en marcha**, una **pausada**, finalizadas atenuadas y tachadas, marcadores de actividades con fecha límite y la franja de vencidas.
- Vista **Día** (hoy) con 4 sesiones + la actividad que vence hoy.
- Vista **Mes** (diciembre 2026) con varios días de 4 o más elementos: hoy tiene 5 elementos (4 sesiones + 1 fecha límite) y muestra **«+2 más»**; otros días con 3 elementos muestran «+N más» según corresponda.
- Franja **Sin programar (1)** compartida por las tres vistas.
- Navegación anterior/siguiente/Hoy y cambio de vista; la sesión del día +7 (`mié 30`) aparece al avanzar a la semana siguiente y al pulsar ese día en el mes.
- No hay sesiones superpuestas (los intervalos contiguos están permitidos).

### Disponibilidad

- **Horario habitual** (7 días asegurados):
  - Lunes 08:00–10:00 y 18:00–20:00
  - Martes 09:00–11:00
  - Miércoles 14:00–16:00 y 18:00–19:30
  - Jueves 08:00–10:00
  - Viernes 15:00–17:00
  - Sábado 09:00–12:00
  - Domingo **No disponible**
- **Excepciones**:
  - `hoy + 1` (mañana): 07:00–09:00 y 19:00–21:00 (horario propio distinto al habitual).
  - `hoy + 3`: **No disponible** (reemplaza el sábado habitual).

Casos útiles para probar avisos de conflicto al editar disponibilidad:

- Hoy (miércoles) hay sesiones a las 11:00 y 16:00 fuera del habitual, pero 14:00 y 18:00 dentro: al quitar el tramo 14:00–16:00 o 18:00–19:30 debe avisar de sesiones fuera de horario.
- `hoy + 1` tiene una sesión a las 15:00 fuera de la excepción 07:00–09:00 / 19:00–21:00: eliminar esa excepción debe avisar de conflicto (vuelve al habitual de jueves 08:00–10:00, donde 15:00 también está fuera).
- `hoy + 3` tiene una sesión a las 10:00 en un día marcado como no disponible por excepción.
- `hoy + 4` (domingo, no disponible habitual) tiene una sesión a las 10:00.

## Cómo cargar los datos en el emulador

Requisitos: emulador/dispositivo conectado (`adb devices` en `device`) y, si se parte de cero, haber compilado la app y la prueba instrumentada.

Desde `Planner/base` en PowerShell:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --console=plain

$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"

# Instalar la app y el APK de pruebas (sin desinstalar luego)
& $adb install -r app\build\outputs\apk\debug\app-debug.apk
& $adb install -r -t app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk

# (Opcional) partir de una app limpia; el sembrador ya borra la base de datos
& $adb shell pm clear com.example.planner

# Ejecutar SOLO el sembrador con el argumento que lo autoriza
& $adb shell am instrument -w -e sembrarDatosDePrueba true `
  -e class com.example.planner.DatosPruebaSeederTest `
  com.example.planner.test/androidx.test.runner.AndroidJUnitRunner

# Abrir la app con los datos ya cargados
& $adb shell am start -n com.example.planner/.MainActivity
```

Si todo va bien, la ejecución termina con `OK (1 test)` y en logcat queda `DatosPrueba: Datos de prueba cargados: ...`. El propio test verifica antes de terminar los conteos, progresos, modos de pesos, estados de sesión, condición de vencida y disponibilidad; si algo no coincide, falla.

### Volver a sembrar o limpiar

- **Volver a sembrar:** ejecutar de nuevo el comando `adb shell am instrument ...` (borra la base y carga el mismo conjunto, recalculando las fechas relativas a hoy).
- **Dejar la app vacía:** `adb shell pm clear com.example.planner` (o desinstalar la app).
- **Cuidado con `connectedDebugAndroidTest`:** Gradle instala, ejecuta las pruebas y desinstala/limpia la app al terminar, así que borra los datos sembrados. Si se corre la suite instrumentada, hay que volver a ejecutar la instalación + sembrado del bloque anterior. Las pruebas instrumentadas normales no siembran nada: la seeder se omite (SKIPPED) sin el argumento `-e sembrarDatosDePrueba true`.

## Notas

- La sesión `INCOMPLETA` del enum `EstadoSesion` no se siembra porque el repositorio/UI no ofrecen una transición pública a ese estado; queda reservada para compatibilidad.
- Las fechas y horas se guardan como `LocalDate`/`LocalDateTime` y la app las muestra con el formato del dispositivo (por eso en el emulador en inglés aparecen como `Dec 23, 2026`).
- Los datos son solo para pruebas manuales; no se incluyen en la app de producción ni se cargan automáticamente.
