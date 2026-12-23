# Life Planner — Academic Planner

Aplicación móvil para organizar la vida académica: ciclos, cursos, actividades, sesiones de estudio, calendario y seguimiento de progreso. Es el primer módulo de **Life Planner**, un planificador de vida más amplio que eventualmente cubrirá también las áreas personal y laboral.

## Estado del proyecto

- **Especificación:** SRS v1 aprobado (21/12/2026) — línea base funcional, resultado de una revisión analítica sobre el borrador v0.2 que resolvió contradicciones y ambigüedades pendientes.
- **Etapa actual:** implementación del primer recorte funcional (ver [Alcance de la primera versión](#alcance-de-la-primera-versión)).
- **Pendientes bloqueantes antes de diseño de arquitectura completo:** alcance del modo sin conexión, resolución de conflictos multi-dispositivo y comportamiento de temporizadores con la app inactiva (P-06, P-07, P-08 del SRS).

## Alcance de la primera versión

Este primer recorte cubre solo:

- **Ciclos académicos:** crear, editar, eliminar (en cascada, con confirmación), consultar, fecha de inicio/fin, historial.
- **Cursos:** crear, editar, eliminar (en cascada, con confirmación), consultar, asociados a un ciclo.
- **Actividades:** crear, editar, eliminar (en cascada, con confirmación), consultar, prioridad manual, fecha límite opcional, asociación opcional a un curso (actividad independiente).
- **Subtareas:** ver, crear, editar, cambiar estado (manual) y eliminar desde el detalle de una actividad; al eliminar la actividad se borran en cascada con confirmación previa. Su estado es independiente del de la actividad.
- **Sesiones (entrega 1):** crear, editar y eliminar sesiones asociadas a una actividad o a una subtarea (nunca ambas), con fecha/hora programada y duración planificada opcionales. Incluye transiciones manuales iniciar → pausar → reanudar → finalizar, progreso de la sesión declarado al pausar (única fuente de verdad del avance) y bloqueo de superposición de horarios. Sin temporizadores, notificaciones ni transiciones automáticas.
- **Progreso automático por unidades y pesos:** el progreso (%) de una subtarea se calcula a partir de sus sesiones y el de una actividad a partir de sus subtareas y sesiones directas. Cada grupo usa reparto equitativo por defecto (100 % entre sus unidades, calculado en vivo sin guardar pesos) o pesos personalizados explícitos (0..100 que deben sumar exactamente 100 %); si una operación deja el grupo personalizado inválido, se pide reequilibrar en un diálogo antes de continuar y nunca se redistribuye solo. Sin unidades, el progreso es manual. Al pausar una sesión declarando un progreso, ese valor sobrescribe su avance (`progreso`); al finalizarla queda al 100 %. El progreso calculado nunca cambia el estado de actividades ni subtareas.
- **Calendario (vistas semanal, diaria y mensual con selector compartido):** selector visible Semana / Día / Mes que conserva una fecha de referencia común al cambiar de vista. La vista semanal es una rejilla de 7 columnas (lunes a domingo) por filas de hora; la diaria es una línea temporal vertical de un solo día con las 24 horas y más texto por sesión (nombre de actividad/subtarea y hora inicio–fin); la mensual es una grilla tradicional de semanas × días donde cada celda muestra solo nombres de actividades y sesiones (truncados con "+N más"), diferencia actividades vencidas y completadas y al pulsar un día abre su vista diaria. Todas comparten las sesiones programadas posicionadas por día/hora/duración, los marcadores de actividades con fecha límite, la franja de actividades vencidas, la sección "Sin programar" y navegación anterior / siguiente / Hoy. Pulsar una sesión o actividad abre el detalle de su actividad; pulsar un hueco libre (semanal/diaria) abre el formulario de creación de sesión con fecha y hora precargadas, reutilizando validaciones y repositorio. Sin arrastrar y soltar.
- **Disponibilidad personal:** pantalla única con "Horario habitual" (7 días de la semana con franjas horarias editables o marca de día no disponible) y "Excepciones" (fechas puntuales que reemplazan el horario habitual solo para esa fecha). Antes de guardar un cambio que deje alguna sesión ya programada sin cobertura se muestra un aviso con las sesiones afectadas y los botones "Guardar de todos modos" y "Cancelar"; guardar disponibilidad nunca modifica sesiones existentes ni restringe crear sesiones fuera del horario.

Fuera de alcance por ahora: bloques de horario de clase, arrastrar y soltar en el calendario, temporizadores/notificaciones/WorkManager y transiciones automáticas de sesiones (segunda entrega), periodos de descanso, seguimiento, dashboard, revisión semanal, modo sin conexión y sincronización multi-dispositivo. Se incorporan progresivamente en recortes posteriores, siguiendo el orden de las etapas descritas en la sección 14 del SRS.

## Stack técnico

- **Lenguaje:** Kotlin
- **UI:** Jetpack Compose
- **Persistencia local:** Room (SQLite)
- **Patrón de arquitectura:** ViewModel + estado observable (MVVM)
- **IDE:** Android Studio

## Estructura del modelo de datos (primer recorte)

```
CicloAcademico (1) ──< (N) Curso (1) ──< (N) Actividad (1) ──< (N) Subtarea
                                              │                     │
                                              └──────< (N) Sesion >─┘   (una sola de las dos)
```

- Un ciclo académico agrupa varios cursos; cada curso pertenece a un único ciclo.
- Un curso puede tener varias actividades; una actividad también puede ser independiente (sin curso asociado).
- Una actividad puede tener cero o varias subtareas; cada subtarea pertenece obligatoriamente a una actividad.
- El estado de una subtarea es independiente del estado de su actividad: no hay propagación automática en ningún sentido.
- Las subtareas no tienen fecha límite propia por ahora.
- Una sesión pertenece **exactamente a una** actividad o a una subtarea (nunca a ambas ni a ninguna). Guarda `fechaHoraProgramada?`, `duracionPlanificadaMinutos?`, `estado` (`PENDIENTE`, `EN_MARCHA`, `PAUSADA`, `FINALIZADA`, `INCOMPLETA`), `horaInicioReal?`, `horaFinEsperada?`, `tiempoTrabajadoMinutos`, `progreso` (avance 0..100 de la sesión como unidad, única fuente de verdad, por defecto 0) y `pesoPorcentual?` (peso explícito 0..100 dentro del grupo, `null` = reparto equitativo). `INCOMPLETA` existe en el modelo para la segunda entrega, pero ningún flujo de esta entrega la asigna.
- `Actividad` guarda `progreso` (0..100) y `Subtarea` guarda `progreso` (0..100) y `pesoPorcentual?`. El progreso de una subtarea o actividad con unidades es calculado y se recalcula en el repositorio; solo es editable a mano cuando no tiene unidades. El modo de pesos (equitativo/personalizado) no se guarda: se deriva en vivo de si todos los pesos del grupo son `null` o no.

Disponibilidad personal (independiente del árbol de ciclos y sesiones):

```
DisponibilidadHabitual (1 fila fija por día de la semana, 7 en total)
   └──< (N) IntervaloHabitual   (FK CASCADE; horaInicio, horaFin)
DisponibilidadExcepcion (fecha única)
   └──< (N) IntervaloExcepcion   (FK CASCADE; horaInicio, horaFin)
```

- `DisponibilidadHabitual` tiene `diaSemana` (`LUNES..DOMINGO`, único) y `noDisponible`; si es `true` no conserva intervalos activos. `IntervaloHabitual` guarda `horaInicio` y `horaFin` (`LocalTime`, persistidas como texto ISO).
- `DisponibilidadExcepcion` tiene `fecha` única y `noDisponible`; sus intervalos viven en `IntervaloExcepcion`. Una excepción reemplaza por completo al horario habitual solo para su fecha exacta.
- No existe el concepto de "periodos de descanso". Guardar disponibilidad nunca modifica actividades, subtareas ni sesiones.

## Arquitectura del primer recorte

El proyecto Android (Gradle) vive en la subcarpeta [`Planner/base`](Planner/base). Es una app de una sola `Activity` con Jetpack Compose y MVVM por capas:

```
app/src/main/java/com/example/planner/
├── PlannerApplication.kt        Application: crea la base Room y el repositorio (DI manual, sin Hilt)
├── MainActivity.kt              Única Activity; monta PlannerApp() (tema + navegación)
├── data/
│   ├── model/                   Entidades Room (@Entity), enums y proyecciones de consulta
│   │   ├── CicloAcademico.kt    id, nombre, fechaInicio, fechaFin
│   │   ├── Curso.kt             id, cicloId (FK -> CicloAcademico, ON DELETE CASCADE), nombre
│   │   ├── Actividad.kt         id, nombre, descripcion?, tipo, cursoId? (FK -> Curso, ON DELETE CASCADE,
│   │   │                        null = actividad independiente), fechaLimite?, prioridad, esfuerzoEstimado?, estado,
│   │   │                        progreso (0..100)
│   │   │                        + extensión estaVencida(hoy) calculada, nunca almacenada
│   │   ├── Subtarea.kt          id, actividadId (FK -> Actividad, ON DELETE CASCADE, obligatoria), nombre,
│   │   │                        descripcion?, estado, prioridad (reutiliza los enums de Actividad),
│   │   │                        progreso (0..100), pesoPorcentual? (0..100, null = equitativo)
│   │   ├── Sesion.kt            id, actividadId? (FK -> Actividad, CASCADE), subtareaId? (FK -> Subtarea,
│   │   │                        CASCADE), fechaHoraProgramada?, duracionPlanificadaMinutos?, estado,
│   │   │                        horaInicioReal?, horaFinEsperada?, tiempoTrabajadoMinutos,
│   │   │                        inicioTramoActual? (ancla interna del tramo activo), progreso (0..100),
│   │   │                        pesoPorcentual? (0..100, null = equitativo)
│   │   │                        + seSuperponeCon(otra) pura para detectar solapamientos
│   │   ├── ProgresoUnidades.kt  Lógica pura del progreso ponderado: ModoPesos, UnidadProgreso,
│   │   │                        detectarModoPesos, validarPesos (reglas de suma 100 % y pesos
│   │   │                        completos) y calcularProgresoUnidades (fórmula, redondeo y pesos efectivos)
│   │   ├── Disponibilidad.kt    DisponibilidadHabitual, IntervaloHabitual, DisponibilidadExcepcion,
│   │   │                        IntervaloExcepcion, RangoHorario, EstadoDisponibilidadDia y DiaSemana
│   │   ├── Enums.kt             TipoActividad, PrioridadActividad, EstadoActividad, EstadoSesion, DiaSemana
│   │   └── Relaciones.kt        ActividadConCurso, CursoConCiclo, SesionCalendario, disponibilidad con intervalos
│   ├── dao/                     CicloDao, CursoDao, ActividadDao, SubtareaDao, SesionDao,
│   │                            DisponibilidadHabitualDao, DisponibilidadExcepcionDao (suspend + Flow)
│   │                            con consultas de rango para el calendario y de sesiones por día/fecha para conflictos
│   ├── AppDatabase.kt           @Database Room (v6) + Migrations 1 -> 2 (subtareas), 2 -> 3 (sesiones), 3 -> 4
│   │                            (tablas de disponibilidad + siembra de los 7 días habituales), 4 -> 5
│   │                            (progreso y pesos porcentuales) y 5 -> 6 (elimina `progresoParcial`), sin singleton
│   ├── Converters.kt            LocalDate, LocalTime y LocalDateTime <-> TEXT ISO
│   └── PlannerRepository.kt     Único punto de entrada a los DAOs: normaliza textos, valida invariantes
│                                (incluida la asociación XOR, la superposición de sesiones, las franjas de
│                                disponibilidad y los pesos porcentuales), aplica las transiciones manuales
│                                de sesión, recalcula el progreso derivado de Actividad/Subtarea, calcula
│                                resúmenes, guarda disponibilidad (asegurando los 7 días) y ejecuta borrados
├── viewmodel/
│   ├── CiclosViewModel.kt / CicloFormViewModel.kt
│   ├── CursosViewModel.kt / CursoFormViewModel.kt
│   ├── ActividadesViewModel.kt / ActividadFormViewModel.kt
│   ├── ActividadDetalleViewModel.kt   Actividad + subtareas + formulario/diálogos de la pantalla de detalle
│   ├── SesionesViewModel.kt           Sesiones de una actividad y sus subtareas: StateFlow, formulario
│   │    inline, iniciar/pausar/reanudar/finalizar/eliminar separados y diálogo de progreso al pausar.
│   │    Con actividadId = null actúa como formulario global de creación desde el calendario (elige
│   │    actividad/subtarea y mantiene la misma validación y guardado).
│   ├── CalendarioViewModel.kt         Vista activa (Semana/Día/Mes) + fecha de referencia compartida; rango de
│   │    consulta según la vista, sesiones y actividades del rango, sesiones sin programar, actividades
│   │    vencidas, navegación por vista y "Hoy" que conserva la vista activa
│   ├── CalendarioPosicion.kt          Reglas puras de posición/tamaño de bloques, agrupación por día y
│   │    resumen truncado de celdas del mes (solo nombres, vencidas/completadas, "+N más")
│   ├── DisponibilidadConflicto.kt     CambioDisponibilidadPendiente, ConflictoDisponibilidad y reglas puras
│   │    de disponibilidad efectiva (excepción sobre habitual) y de sesiones que quedarían sin cobertura
│   ├── DisponibilidadViewModel.kt     Horario habitual (7 días) + excepciones, borradores de edición,
│   │    guardado con chequeo previo de conflicto y confirmación/cancelación pendiente
│   ├── DialogoPesos.kt                Estado/parseo/validación del diálogo de reequilibrio de pesos y
│   │    conversión de filas editables a los mapas de ajuste del repositorio
│   │    Cada uno expone un único StateFlow<UiState> inmutable.
└── ui/
    ├── PlannerApp.kt            NavHost + rutas (Rutas, incluida sesiones/form?fecha=...&hora=...)
    ├── PlannerViewModel.kt      Helper plannerViewModel { VM(repo) } con viewModelFactory
    ├── navigation/              BarraNavegacion (pestañas Ciclos / Calendario / Actividades / Disponibilidad)
    ├── components/              Diálogo de confirmación reutilizable (contenido y textos configurables), selector
    │                            de fecha, desplegable, etiquetas, estados (EstadoBadge y SelectorEstadoActividad),
    │                            BarraProgreso (compacta/grande) y DialogoAjustePesos (reequilibrio de pesos con
    │                            total/error en vivo y opción de reparto equitativo)
    ├── ciclos/                  CiclosScreen, CicloFormScreen
    ├── cursos/                  CursosScreen, CursoFormScreen
    ├── actividades/             ActividadesScreen, ActividadDetalleScreen (+ SesionesActividadUi: formulario,
    │                            tarjeta de sesión y diálogo de pausa), ActividadFormScreen, SesionFormScreen
    ├── calendario/              CalendarioScreen (selector Semana/Día/Mes, vistas semanal, diaria y mensual,
    │                            marcadores, vencidas y sin programar compartidas)
    ├── disponibilidad/          DisponibilidadScreen (secciones Horario habitual y Excepciones, editores de
    │                            franjas y diálogo de conflicto con sesiones afectadas)
    └── theme/                   Color.kt (paletas clara/oscura y colores de estado), Theme.kt (ColorScheme,
                                 EstadoColors vía LocalEstadoColors, PlannerTheme.estado, locales de modo de tema),
                                 Type.kt (Nunito descargable para títulos + sans-serif del sistema para cuerpo),
                                 Shape.kt (esquinas redondeadas 8/12/18/24/28 dp)
```

`data/preferencias/PreferenciasTema.kt` guarda en `SharedPreferences` la preferencia de apariencia (`AUTOMATICO`, `CLARO`, `OSCURO`) y la expone como `StateFlow`; la raíz de la app la aplica a `PlannerTheme`. La barra superior (`ui/navigation/BarraSuperior.kt`) incluye un botón de ajustes con menú desplegable para cambiar el modo desde cualquier pantalla.

Flujo de navegación:

```
ciclos (inicio, pestaña) ──► ciclos/form (crear/editar) ──► ciclos/{id}/cursos
                                                               ├─► cursos/form (crear/editar)
                                                               └─► actividades?cursoId={id}
calendario (pestaña) ──► actividades/detalle/{id} (al pulsar sesión o actividad)
   ├─► sesiones/form?fecha=...&hora=... (al pulsar hueco libre; formulario global con fecha/hora precargadas)
   └─► vista diaria de un día (al pulsar una celda de la vista mensual; cambia la vista, no navega de pantalla)
actividades (pestaña) ──► actividades/detalle/{id} (subtareas + sesiones)
                             └─► actividades/form (crear/editar)
disponibilidad (pestaña)   (pantalla única: horario habitual + excepciones; sin subrutas)
```

### Eliminación en cascada (RN-ELI-01..05)

- El borrado **nunca** lo hace la UI directamente ni el repositorio "a mano": lo ejecuta SQLite mediante `ON DELETE CASCADE` (`PRAGMA foreign_keys = ON`, que Room activa).
  - Borrar un ciclo elimina sus cursos, las actividades de esos cursos, las subtareas de esas actividades y las sesiones de actividades y subtareas.
  - Borrar un curso elimina las actividades de ese curso, sus subtareas y las sesiones de todas ellas.
  - Borrar una actividad elimina sus subtareas y las sesiones de la actividad y de sus subtareas.
  - Borrar una subtarea elimina solo sus sesiones.
  - Las actividades independientes (`cursoId = null`) y las de otros cursos/ciclos, y sus subtareas y sesiones, **no se tocan**.
- Antes de borrar, el repositorio calcula un **resumen** (`ResumenEliminacionCiclo`, `ResumenEliminacionCurso`, `ResumenEliminacionActividad` o `ResumenEliminacionSubtarea`) con los conteos de lo que se borrará en cascada, incluidas las subtareas y las sesiones. La UI muestra un diálogo de confirmación explícito con ese resumen (el mismo `ConfirmarEliminacionDialog` para todos los casos); solo al confirmar se llama a `eliminarCiclo` / `eliminarCurso` / `eliminarActividad` / `eliminarSubtarea`.
- Los DAOs usan `OnConflictStrategy.ABORT` en `@Insert` (y `@Update`): `REPLACE` haría un borrado + inserción y, con `ON DELETE CASCADE`, borraría los hijos al reinsertar un padre con el mismo id.
- La eliminación de una subtarea individual y de una sesión individual también pasan por el mismo diálogo de confirmación.
- La base de datos sube a versión 6 con `AppDatabase.MIGRACION_1_2` (tabla `subtareas`), `AppDatabase.MIGRACION_2_3` (tabla `sesiones`, dos FK opcionales e índices), `AppDatabase.MIGRACION_3_4` (tablas de disponibilidad, índices únicos y siembra de los 7 días habituales), `AppDatabase.MIGRACION_4_5` (columnas `progreso` en actividades/subtareas/sesiones y `pesoPorcentual` en subtareas/sesiones) y `AppDatabase.MIGRACION_5_6` (recrea `sesiones` sin la columna obsoleta `progresoParcial`, conservando todos los datos), sin borrar los datos existentes de versiones anteriores.

### Decisiones y supuestos a confirmar

Estos puntos no quedaban cerrados del todo en el SRS y se resolvieron así (documentados también en el código):

1. **`esfuerzoEstimado`** se guarda como `Double?` y se asume que la unidad es **horas**. El formulario pide "Esfuerzo estimado en horas", acepta coma o punto decimal ("1,5" o "1.5") y exige un número finito mayor que 0; vacío se guarda como `null`. Si la unidad prevista es otra (minutos, "pomodoros", etc.), solo cambia la etiqueta/formatos de la UI.
2. **Prioridad manual sin valor por defecto:** al crear una actividad la prioridad empieza vacía y es obligatoria; el usuario debe elegirla. El sistema nunca la calcula ni la cambia. `estado` empieza en `PENDIENTE` y solo cambia con una acción explícita; `tipo` sí tiene valor inicial `TAREA`.
3. **"Vencida"** es una condición calculada, no un estado guardado: `fechaLimite != null && fechaLimite < hoy && estado != COMPLETADA`. Una actividad cuya fecha límite es **hoy** todavía no está vencida (se compara estrictamente anterior a hoy). "Hoy" es la fecha local del dispositivo.
4. **Mover un curso a otro ciclo** al editarlo está permitido y conserva sus actividades (es un `UPDATE` de la FK, no dispara la cascada).
5. **Fechas de ciclo:** inicio y fin son obligatorias y `fechaFin >= fechaInicio` (mismo día permitido).
6. **Formatos:** las fechas visibles usan el formato localizado del dispositivo (`DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)`), cumpliendo la regla de formatos regionales del SRS; los textos de la interfaz están en español.
7. **Sin conexión/sincronización:** fuera de alcance de este recorte; la app es 100 % local con Room.
8. **Esquema:** base en versión 6 con migraciones manuales `MIGRACION_1_2` (tabla `subtareas`), `MIGRACION_2_3` (tabla `sesiones`), `MIGRACION_3_4` (disponibilidad + siembra), `MIGRACION_4_5` (progreso y pesos) y `MIGRACION_5_6` (eliminación de `progresoParcial`); `exportSchema = false` sigue activo (no se exportan JSON de esquemas). Room valida las migraciones contra el esquema generado al abrir la base.
9. **Subtareas y enums:** se reutilizan `EstadoActividad` y `PrioridadActividad` (mismos valores y misma representación en base de datos), en vez de duplicar enums. La prioridad de la subtarea es manual y obligatoria (sin valor por defecto), igual que en Actividad; el estado inicial es `PENDIENTE`.
10. **Estados independientes:** el estado de una subtarea y el de su actividad no se propagan en ningún sentido. Completar todas las subtareas no completa la actividad; completar la actividad no completa sus subtareas. El estado solo cambia por acción explícita del usuario.
11. **Cascada de subtareas:** la FK `actividadId` es obligatoria y `ON DELETE CASCADE`. Nunca se borran subtareas a mano desde la UI/repositorio; prevalece el resumen + confirmación y después SQLite ejecuta la cascada.
12. **Sin fecha límite en subtareas:** no se agregó campo de fecha porque la especificación aún no lo define.

### Sesiones (entrega 1: CRUD + transiciones manuales)

13. **Asociación exclusiva (XOR):** una sesión debe apuntar a una `actividadId` o a una `subtareaId`, nunca a ambas ni a ninguna. SQLite no puede expresar esa regla con FK simples, así que se valida en `PlannerRepository.normalizarSesion` antes de guardar (en creación y edición). En la UI el formulario elige "Actividad completa" o una subtarea de la actividad en curso, de modo que no puede construir una sesión con las dos FK. Ambas FK usan `ON DELETE CASCADE`: si se usara `SET NULL` quedarían sesiones huérfanas, que violan la regla.
14. **Superposición de horarios (bloqueo, no aviso):** al crear o editar una sesión que tiene `fechaHoraProgramada` y `duracionPlanificadaMinutos` (> 0), el repositorio consulta las demás sesiones con horario (`SesionDao.getSesionesConHorario(excluirId)`) y lanza `SesionSuperpuestaException` si alguna se solapa con la nueva. La UI la muestra como error en el formulario y no guarda nada. El intervalo de cada sesión es semiabierto `[inicio, inicio + duración)`: tocar el borde (una termina justo cuando empieza otra) está permitido. Las sesiones sin fecha o sin duración no tienen intervalo determinable y no bloquean ni son bloqueadas. En edición la sesión se excluye a sí misma (`id != excluirId`). La comparación fina se hace en Kotlin (`Sesion.seSuperponeCon`) en vez de con funciones de fecha de SQLite para que sea determinista y comprobable con pruebas puras; la consulta SQL solo prefiltra filas candidatas.
15. **Duración editable en cualquier momento:** `updateSesion` solo cambia asociación, fecha/hora programada, duración planificada y peso porcentual; el estado, los campos de ejecución (`horaInicioReal`, `horaFinEsperada`, `tiempoTrabajadoMinutos`, `inicioTramoActual`) y el `progreso` de la sesión se conservan siempre del registro existente. Al editar una sesión ya iniciada, la duración nueva no recalcula `horaFinEsperada` (se calculó al iniciar y no se recalcula automáticamente), pero un cambio de peso sí recalcula el progreso derivado de subtarea/actividad.
16. **Sesión nueva siempre `PENDIENTE`:** `insertSesion` ignora/limpia cualquier estado, progreso o marca de ejecución que llegue en el objeto y guarda `estado = PENDIENTE`, horas reales en `null`, `tiempoTrabajadoMinutos = 0`, `progreso = 0` e `inicioTramoActual = null`.
17. **Acumulación de tiempo sin timers:** como esta entrega no usa temporizadores ni WorkManager, `tiempoTrabajadoMinutos` se calcula únicamente en acciones manuales a partir de marcas de tiempo guardadas. `inicioTramoActual` es un campo interno (no visible en la UI) que marca el inicio del tramo activo: al iniciar se fija en `horaInicioReal`; al pausar se suman los minutos transcurridos desde `inicioTramoActual` hasta "ahora" y se limpia; al reanudar se fija en "ahora" sin tocar el tiempo acumulado; al finalizar, si está `EN_MARCHA`, suma el tramo activo, y si está `PAUSADA`, conserva lo acumulado. Los minutos se truncan con `Duration.toMinutes()` y un reloj invertido se acota a 0. `horaInicioReal` conserva siempre el primer inicio; `horaFinEsperada = horaInicioReal + duración` solo se calcula al iniciar y solo si hay duración planificada. Las transiciones inválidas (p. ej. pausar una `PENDIENTE`) se rechazan con `IllegalArgumentException` en el repositorio.
18. **Progreso de sesión único:** `Sesion.progreso` es la única fuente de verdad del avance de una sesión (0..100); no existe un campo separado de progreso parcial. Al pausar se abre un diálogo con un campo opcional que arranca vacío (el texto de ayuda indica el progreso actual y que vacío lo conserva): el valor ingresado se escribe directamente en `progreso` y lo **sobrescribe**, disparando el recálculo de subtarea/actividad; si se deja vacío (`null`) se conserva el `progreso` anterior. El porcentaje nunca se infiere de `tiempoTrabajadoMinutos` ni de la duración, y se valida en rango tanto en el ViewModel como en el repositorio. Reanudar conserva el progreso y finalizar lo deja en 100.
19. **Propagación permitida y límites:** al **iniciar** una sesión, si su actividad o subtarea asociada está `PENDIENTE`, pasa a `EN_PROGRESO` mediante un `UPDATE ... WHERE estado = 'PENDIENTE'` (no pisa `COMPLETADA` ni otros estados). Si la sesión pertenece a una subtarea, no se propaga a la actividad padre. Pausar, reanudar y **finalizar** no cambian el estado de actividades ni subtareas: finalizar nunca completa automáticamente nada, aunque el progreso calculado llegue a 100 %.
20. **`INCOMPLETA` reservada:** el enum y la columna existen desde ahora para no romper la representación persistida cuando la segunda entrega (WorkManager) la use; en esta entrega ninguna acción la asigna. La UI no muestra botones para `FINALIZADA`/`INCOMPLETA` salvo Editar/Eliminar.
21. **Borrar una sesión no toca lo asociado:** eliminar una sesión (en cualquier estado, incluida `PENDIENTE`) solo borra esa fila; no modifica estado, esfuerzo ni existencia de la actividad o subtarea. La confirmación lo aclara. En sentido contrario, borrar actividad/subtarea sí elimina sus sesiones en cascada y el resumen previo lo indica.
22. **Fecha-hora local sin zona:** `LocalDateTime` se persiste como texto ISO (`ISO_LOCAL_DATE_TIME`) sin convertir a UTC, para que "las 10:00" sigan siendo las 10:00 aunque cambie la zona del dispositivo; mismo criterio que las fechas (`LocalDate`). En el formulario, fecha y hora son opcionales pero van juntas: si se indica una se exige la otra; la hora se escribe como `HH:mm` (se acepta `9:30` o `09:30`, 24 h). El listado del detalle incluye las sesiones directas de la actividad y las de sus subtareas, con las programadas ordenadas cronológicamente y las no programadas al final.

### Calendario (vistas semanal, diaria y mensual con selector)

23. **Estado compartido vista activa + fecha de referencia:** `CalendarioViewModel` guarda un único `NavegacionCalendario(vista, fechaReferencia)` privado que dispara las consultas con `flatMapLatest` y lo refleja en `CalendarioUiState` (`vistaActiva` y `fechaReferencia`). El selector Semana / Día / Mes solo llama a `cambiarVista(vista)` y **conserva la fecha de referencia**: si en Semana se está en el martes 22, Día muestra ese mismo martes y Mes abre el mes que lo contiene. La navegación anterior/siguiente es por vista (`semanaAnterior/Siguiente`, `diaAnterior/Siguiente`, `mesAnterior/Siguiente`) y desplaza la referencia en la unidad correspondiente; "Hoy" salta a la fecha actual del reloj inyectado sin cambiar la vista activa. Al cambiar vista o referencia se vacían las listas del rango y se cancela la escucha anterior con `flatMapLatest` (con protección contra emisiones tardías), para no mostrar datos del rango previo bajo el título nuevo. Los alias `sesionesEnSemana`/`actividadesEnSemana` se conservan para la vista semanal.
24. **Rangos de consulta por vista:** la función pura `rangoCalendario(vista, fechaReferencia)` traduce el estado a un rango inclusivo: Semana = lunes..domingo (`SemanaCalendario.de`), Día = la fecha..la fecha, Mes = día 1..último día del mes natural (`MesCalendario.de`). Las tres vistas usan las mismas consultas de rango del repositorio: sesiones programadas en `[inicio 00:00, fin+1 00:00)` sobre `fechaHoraProgramada` (el día/mes siguiente a las 00:00 no se cuela) y actividades con fecha límite en `[inicio, fin]` sobre `fechaLimite`. Las sesiones sin programar y las actividades vencidas se observan siempre y son independientes de la vista y de la fecha de referencia.
25. **Vista diaria:** línea temporal vertical con las 24 filas de hora del día de referencia (arranca desplazada a las 07:00, igual que la semanal) usando los mismos bloques de sesión y marcadores de actividades filtrados a ese día. Reutiliza `construirBloquesSesion(sesiones, dia)` y las franjas compartidas `FranjaVencidas` / `SeccionSinProgramar`. Los bloques diarios son más altos (`ALTO_HORA_DIA`) y muestran más texto: título de la sesión (nombre de la actividad o "Subtarea: X"), actividad padre si es una subtarea y rango horario `HH:mm – HH:mm` (`textoHorarioBloque`, con `24:00` si el bloque se recorta a medianoche). Pulsar un hueco libre abre el formulario global con ese día y hora; pulsar una sesión o marcador abre el detalle de su actividad padre.
26. **Vista mensual:** grilla tradicional de semanas de lunes a domingo (`MesCalendario.semanas`), ampliada a semanas completas con los días de meses vecinos atenuados. Las consultas traen solo el mes natural; los días vecinos se pueden pulsar y abren su vista diaria (que carga sus propios datos). Cada celda muestra solo nombres: primero actividades con fecha límite y después sesiones en orden horario, sin horas ni posicionamiento. Se muestran como máximo `MAX_ITEMS_POR_DIA_MES = 3` elementos y el resto se resume con "+N más". Las actividades vencidas usan color de error y las completadas se ven apagadas y tachadas; las sesiones usan el color de bloque de sesión. Pulsar cualquier día cambia a la vista diaria de esa fecha (`abrirDia`), no abre detalle ni formulario.
27. **Posición y tamaño de sesiones en la rejilla (decisión no obvia):** cada sesión se coloca en la columna (semana) o fila horaria (día) del **día de su hora de inicio** y a la altura de sus minutos desde medianoche (0..1439), con altura proporcional a su duración planificada. Si la sesión no tiene duración (o es <= 0), se dibuja con una altura mínima visual equivalente a 30 minutos (`DURACION_MINIMA_VISUAL_MINUTOS`) para que siga siendo legible y pulsable; una duración real menor que 30 min también usa ese mínimo. Una sesión que cruza la medianoche (p. ej. domingo 23:30 con 120 min) se recorta al final de su día (medianoche) en vez de partirse en dos columnas, porque la sesión es una unidad y su día es el de inicio. La colocación no permite solapamientos porque el repositorio ya los bloquea al guardar; aun así los bloques se ordenan por minuto de inicio e id para un orden estable. La aritmética vive en `CalendarioPosicion.kt` (funciones puras como `construirBloquesSesionEnRango` y `textoHorarioBloque`) y está probada en la JVM.
28. **Actividades como marcadores/nombres, no como bloques horarios:** en semanal y diaria, las actividades con `fechaLimite` se muestran como marcadores en la cabecera del día correspondiente, encima de la rejilla horaria y fuera de las filas de hora. Las completadas se ven apagadas y con texto tachado; las vencidas usan color de error. En la vista mensual aparecen como texto con nombre dentro de la celda del día. Una actividad sin fecha límite nunca aparece como marcador en el calendario aunque tenga sesiones asociadas; sus sesiones sí se muestran. Las sesiones muestran el nombre de la subtarea si son de subtarea (resuelto por `SesionCalendario` con un JOIN que evita consultas N+1).
29. **Actividades vencidas siempre visibles:** para que una fecha límite pasada no desaparezca al mirar la semana, el día o el mes actual, se muestran en una franja propia "Actividades vencidas" alimentada por la consulta `fechaLimite < hoy AND estado != COMPLETADA`, independiente de la vista/fecha visible y compartida por las tres vistas. Pulsarlas abre su detalle. Las completadas no cuentan como vencidas, aunque su fecha haya pasado.
30. **Reutilización del formulario de sesión desde el hueco libre:** pulsar una celda libre de la rejilla semanal o diaria navega a `sesiones/form?fecha=...&hora=...` con ese día y esa hora (en punto) precargados. Esa pantalla reutiliza el mismo `SesionesViewModel` y el mismo `FormularioSesion` que el detalle de actividad, pero en modo global (`actividadId = null`): primero se elige la actividad y opcionalmente una subtarea suya; nunca se pueden enviar ambas FK. La validación de asociación, fecha/hora, duración y superposición sigue en `SesionesViewModel.validarFormulario` y `PlannerRepository.insertSesion`, sin lógica duplicada. La sección "Sin programar" (compartida por las tres vistas) lista las sesiones con `fechaHoraProgramada == null`; pulsar una sesión programada o sin programar abre el detalle de su actividad padre (las de subtarea resuelven la actividad dueña).
31. **Sin arrastrar y soltar:** fuera de alcance en esta entrega; las interacciones son pulsar un hueco libre (crear sesión), un bloque/marcador (abrir detalle), un día del mes (abrir su vista diaria) o el selector/navegación.

### Disponibilidad personal (horario habitual + excepciones)

32. **Modelo y siembra:** cuatro tablas (`disponibilidad_habitual`, `intervalos_habituales`, `disponibilidad_excepciones`, `intervalos_excepcion`). `diaSemana` y `fecha` tienen índice único; los intervalos usan FK `ON DELETE CASCADE` sobre su padre. El repositorio garantiza las 7 filas habituales (una por `LUNES..DOMINGO`, disponibles y sin franjas por defecto) con `insertarHabitualSiFalta` (`INSERT OR IGNORE`), idempotente y sin pisar configuración guardada; la migración 3 -> 4 también las siembra. Marcar un día o excepción como `noDisponible = true` deja cero intervalos activos (el guardado los elimina). `LocalTime` se persiste como texto ISO (`HH:mm` o `HH:mm:ss`).
33. **Excepciones por fecha:** una sola excepción por fecha (`fecha` única + upsert transaccional que reemplaza sus intervalos). Para calcular la disponibilidad efectiva de una fecha, si existe excepción se usa **solo** esa excepción (con sus franjas o `noDisponible`); si no, se usa la fila habitual de su día de la semana. No existe "periodo de descanso".
34. **Regla de conflicto previa al guardado (advertencia, no bloqueo):** antes de escribir, el ViewModel construye un `CambioDisponibilidadPendiente` (guardar día habitual, guardar excepción o eliminar excepción), consulta la disponibilidad actual y las sesiones programadas del ámbito (`getSesionesProgramadasEnDiaSemana` o `getSesionesProgramadasEnFecha`) y aplica `calcularSesionesAfectadas`. Una sesión está afectada si está programada (las no programadas no cuentan), su fecha/hora cae en el ámbito del cambio y su hora de inicio queda fuera de las franjas resultantes o el día/fecha queda no disponible. Las franjas se tratan como semiabiertas `[inicio, fin)` y se evalúa la hora de inicio de `fechaHoraProgramada`. Al cambiar el horario habitual se ignoran las fechas que tienen excepción (la excepción prevalece y ese cambio no altera su cobertura); al eliminar una excepción se comprueba la vuelta al habitual. Si hay sesiones afectadas, el cambio **no** se persiste: queda en `DisponibilidadUiState.confirmacionPendiente` y la UI reutiliza `ConfirmarEliminacionDialog` (con contenido adicional y textos configurables) con la lista de sesiones y los botones "Guardar de todos modos" y "Cancelar". Confirmar persiste el cambio; cancelar descarta el aviso y conserva el borrador. Sin conflicto se guarda de inmediato.
35. **Las sesiones nunca se modifican solas:** las operaciones de disponibilidad solo escriben en las tablas de disponibilidad. Las sesiones afectadas conservan su fecha, duración y estado; crear o editar sesiones fuera del horario no muestra ninguna advertencia ni restricción (la disponibilidad no se consulta desde el flujo de sesiones).
36. **Consultas reutilizadas:** los conflictos reutilizan el mismo JOIN de contexto de actividad/subtarea que el calendario (`SesionDao.getSesionesProgramadasEnRango` en versión suspendida para una fecha y `getSesionesProgramadasEnDiaSemana`). El día de la semana se filtra en SQLite con `strftime('%w', fechaHoraProgramada)` sobre el texto ISO; la traducción a la convención de SQLite queda encapsulada en el repositorio. Las sesiones programadas sin actividad padre no entran por el `INNER JOIN` existente.
37. **Pantalla única:** cuarta pestaña "Disponibilidad" (barra inferior con Ciclos / Calendario / Actividades / Disponibilidad). Dos secciones: "Horario habitual" (7 tarjetas editables con interruptor "No disponible", alta/baja de franjas `HH:mm` validadas con fin posterior al inicio) y "Excepciones" (lista de fechas con editar/eliminar y alta con selector de fecha, rechazando fechas duplicadas). Los borradores no se persisten hasta pulsar Guardar; los errores de validación se muestran en el editor.

### Tema visual (entrega 1: fundamentos; entrega 2: migración de pantallas)

38. **Paletas fijas (sin dynamic color):** `Color.kt` define las paletas clara (fondo papel `#F7F5F0`, superficie `#EFECE4`, verde bosque `#2D5A43`, tierra `#C47D3B`, texto `#1F2421`) y oscura (fondo `#121714`, superficie `#1C231F`, verde salvia `#6FA382`, tierra `#D99552`, texto `#EDEAE1`), más tonos de apoyo para completar todos los roles de `ColorScheme`. `Theme.kt` construye `LightColorScheme`/`DarkColorScheme` y los aplica en `PlannerTheme(darkTheme = ...)`.
39. **Colores semánticos de estado:** `EstadoColors` (`bloqueClase`, `sesionEstudio`, `finalizada`, `pendiente`, `pausada`, `incompleta`, `vencida`) se provee con `LocalEstadoColors` y se consume como `PlannerTheme.estado.pendiente`, etc. Reglas documentadas en `Theme.kt`: `vencida` (rojo-óxido) solo para urgencia y nunca para prioridad manual; los colores de estado se usan como fondo de chip o borde con texto principal encima, no como color de texto directo; completados con opacidad 50-60 % y texto tachado.
40. **Tipografía y formas:** títulos/etiquetas con **Nunito** (`GoogleFont("Nunito")` vía fuentes descargables de Compose y `ui-text-google-fonts`, con `font_certs.xml`) y cuerpo con `FontFamily.SansSerif`; se sobreescriben los estilos estándar de Material 3. `PlannerShapes` usa esquinas redondeadas generosas (small 12 dp, medium 18 dp, large 24 dp, extraLarge 28 dp).
41. **Apariencia guardada (Claro / Oscuro / Automático):** `PreferenciasTema` (SharedPreferences) expone `modoTema: StateFlow<ModoTema>`; `PlannerApp` resuelve el tema con `ModoTema.esOscuro(isSystemInDarkTheme())` y provee `LocalModoTema` / `LocalCambiarModoTema`. El botón de ajustes de la barra superior abre un menú con las tres opciones, marca la activa y persiste el cambio de inmediato. La preferencia por defecto es Automático (sigue al sistema).
42. **Primera entrega:** se aplicó el tema a la barra superior (`PlannerTopAppBar`, que reemplaza el `TopAppBar` de las pantallas) y a la barra de navegación (`BarraNavegacion`, con superficie del tema, indicador verde salvia, texto principal/secundario y divisor sutil). El resto de pantallas se migró en la segunda entrega (decisiones 51-55).

### Progreso automático por unidades y pesos

43. **Unidades de cada nivel:** las unidades de una **subtarea** son sus sesiones (`subtareaId`); la completitud de cada una es `Sesion.progreso` (0..100). Las unidades de una **actividad** son sus subtareas (completitud = el `Subtarea.progreso` ya calculado) **más** sus sesiones directas (`actividadId` con `subtareaId == null`, completitud = `Sesion.progreso`). Las sesiones que pertenecen a una subtarea no cuentan como unidad directa de la actividad: la subtarea las resume en un único valor.
44. **Fórmula y redondeo:** `progreso_padre = Σ (peso_efectivo_i × completitud_i)`, con el resultado redondeado al entero más cercano y acotado a 0..100. En modo equitativo el peso efectivo es `100 / n` calculado en memoria (nunca se persiste); en modo personalizado se usan los pesos explícitos. La lógica pura vive en `data/model/ProgresoUnidades.kt` y se prueba en JVM sin Android.
45. **Modo derivado en vivo (no almacenado):** si **todas** las unidades del grupo tienen `pesoPorcentual == null`, el grupo está en modo equitativo y el 100 % se reparte por igual. En cuanto **cualquier** unidad del grupo tiene un peso explícito, todo el grupo pasa a modo personalizado: **todas** las unidades deben tener peso explícito (entero 0..100) y la suma debe ser exactamente 100 %. Un grupo personalizado con pesos faltantes o suma distinta de 100 % es inválido: se muestra el error de validación, el repositorio lanza `PesosInvalidosException` y no se escribe nada; nunca se reequilibra en silencio.
46. **Agregar/eliminar/editar unidades:** en modo equitativo, agregar o quitar una unidad no abre ningún diálogo y el reparto se recalcula en vivo. En modo personalizado, si la operación deja el grupo destino (o el grupo de origen, al mover una sesión) con suma distinta de 100 % o con pesos incompletos, **no se guarda nada**: se abre `DialogoAjustePesos` con un campo editable por unidad (las existentes y la nueva), total y validación en vivo, confirmación deshabilitada hasta que sea válido, opción «Usar reparto equitativo» (borra todos los pesos) y cancelar (vuelve al formulario sin guardar). Confirmar aplica el alta/edición/baja y los pesos ajustados en una sola operación atómica del repositorio (`insert/update/eliminar...ConPesos` y mapas `PesosActividad` / `pesosSubtarea`), sin pasar por estados intermedios inválidos. Mover una sesión entre grupos valida y, si hace falta, pide ajustar primero el origen y luego el destino.
47. **Progreso manual solo sin unidades:** una actividad sin subtareas ni sesiones directas, o una subtarea sin sesiones, muestra un campo de progreso editable (0..100) que se guarda tal cual. En cuanto existen unidades, el progreso pasa a ser calculado y la UI muestra una nota de cálculo automático; los intentos de escribir un valor manual se ignoran en el repositorio. Si se elimina la última unidad, se conserva como valor manual el último progreso almacenado (no se reinicia a 0).
48. **Sesiones como unidades:** al pausar declarando un progreso se sobrescribe `Sesion.progreso`; en blanco se conserva el anterior; al finalizar se fija en 100; una sesión nueva nace con `progreso = 0`. Cualquier cambio de completitud o de pesos recalcula la subtarea (si aplica) y la actividad padre.
49. **Invariante de estado:** el progreso calculado **nunca** modifica `estado` de actividades ni subtareas. Llegar al 100 % no completa automáticamente la actividad ni la subtarea; el estado solo cambia por acciones explícitas del usuario (o la promoción `PENDIENTE → EN_PROGRESO` al iniciar una sesión, ya existente). La UI muestra el porcentaje y el peso (equitativo/personalizado) en tarjetas y detalles de actividad, subtareas y sesiones.
50. **Migración 4 -> 5:** `MIGRACION_4_5` agrega `progreso` (`INTEGER NOT NULL DEFAULT 0`) a `actividades`, `subtareas` y `sesiones`, y `pesoPorcentual` (`INTEGER`, nullable) a `subtareas` y `sesiones`. Las filas existentes conservan sus datos y arrancan con progreso 0 y modo equitativo; la prueba instrumentada `Migracion4a5Test` construye una base v4 real, migra y verifica datos, defaults y recálculo.

### Tema visual (entrega 2: migración de pantallas existentes)

51. **Componentes reutilizables:** se añadieron `TarjetaPlanner` (tarjeta base con `MaterialTheme.shapes.medium` redondeado y elevación suave de 1 dp, sin bordes duros) y `BarraProgreso` (barra `LinearProgressIndicator` redondeada + porcentaje numérico al lado; `primary` mientras está en curso y token `finalizada` de `EstadoColors` al 100 %, con el número siempre en `onSurface`). Todas las tarjetas, formularios y editores de Ciclos, Cursos, Actividades/Subtareas, Sesiones, Calendario y Disponibilidad usan `TarjetaPlanner`, con separaciones amplias (16-20 dp) y tipografía de `MaterialTheme.typography` sin tamaños manuales.
52. **Chips de estado y urgencia:** `EtiquetaEstado`, `EtiquetaEstadoSesion` y `EtiquetaVencida` usan el token semántico correspondiente como fondo suavizado (alfa 0.22) y el texto principal encima, nunca el color de estado como texto directo. `EtiquetaEstado` deja Pendiente/En progreso en tonos neutros y Completada en el verde `finalizada`. **Vencida** (rojo-óxido) es la única condición que usa el token de urgencia. La prioridad se muestra con `EtiquetaPrioridad` en tono neutro, sin colores de estado.
53. **Progreso en toda la UI:** el porcentaje de progreso de actividades, subtareas, sesiones y el calculado automáticamente en el formulario se muestra siempre con `BarraProgreso`; se reemplazaron todos los textos planos de porcentaje de progreso. Los campos de progreso manual y los textos de peso/validación se conservan como entradas/ayudas.
54. **Completados y calendario:** elementos completados/finalizados se atenúan al 55 % de opacidad y tachan el título donde aplica (listas de actividades, subtareas, sesiones y marcadores del calendario), en lugar de usar un color fuerte. Los bloques de sesión y los ítems del mes toman su color de `PlannerTheme.estado` según `EstadoSesion` (sin constantes de color duplicadas); los bloques de clase quedan reservados al token `bloqueClase` para una entrega futura. Los tonos rojos de error desaparecen de las etiquetas de disponibilidad ("No disponible" pasa a tono neutro).
55. **Pruebas:** `ThemeVisualTest` añade la comprobación de que `BarraProgreso` muestra el porcentaje numérico, acota el rango a 0..100 y que las etiquetas de estado, vencida y prioridad muestran sus textos.
56. **Datos de prueba manuales:** `DatosPruebaSeederTest` (instrumentada) borra la base de la app y la siembra a través de `PlannerRepository` con ciclos (actual, pasado y futuro vacío), cursos, actividades manuales/automáticas (equitativas, personalizadas y con unidades mixtas), subtareas con y sin sesiones, sesiones en todos los estados alcanzables (incluidas en marcha, pausada, finalizada y sin programar) y disponibilidad habitual con excepciones, usando fechas relativas a hoy; luego verifica por aserciones conteos, progresos, pesos, estados, vencidas y disponibilidad. Por seguridad se omite (SKIPPED) si no se pasa el argumento de instrumentación `-e sembrarDatosDePrueba true`, de modo que `connectedDebugAndroidTest` no toca los datos de la app. El conjunto completo y el comando de carga están en `DATOS_DE_PRUEBA.md`. Además, `PlannerApplication` registra la lista completa `AppDatabase.MIGRACIONES` (incluidas `MIGRACION_4_5` y `MIGRACION_5_6`) y `Migracion4a5Test` comprueba que la cadena 1→2→3→4→5→6 esté completa.

### Diseño (tercera entrega: paleta, badges y progreso)

57. **Progreso de sesión unificado (corrección):** se eliminó el campo persistido `progresoParcial` de `Sesion`; `progreso` es ahora la única fuente de verdad del avance. El diálogo de pausa sigue pidiendo un porcentaje y lo escribe directo en `progreso` (sobrescribe; vacío conserva el actual), al finalizar queda en 100 y la tarjeta de sesión muestra una sola barra leyendo `progreso` (se eliminó la barra redundante de "Progreso parcial" que quedaba con el valor de la última pausa). `MIGRACION_5_6` recrea la tabla `sesiones` sin `progresoParcial` conservando todos los datos y `Migracion5a6Test` lo verifica sobre SQLite real.
58. **Corrección de regresiones detectadas tras la Parte 0:** el campo de progreso del diálogo de pausa arranca vacío (no precargado con el progreso anterior), para que teclear un número no se concatene con el valor previo (p. ej. `0` + `50` → `500` inválido) e impida pausar; el texto de ayuda muestra el progreso actual y que vacío lo conserva, y la acción IME "Hecho" confirma el diálogo. En el detalle de actividad, `ActividadDetalleScreen` ahora hace scroll automático de la `LazyColumn` hasta el formulario inline cuando se abre (crear o editar), porque al editar una tarjeta situada más abajo el formulario quedaba insertado fuera de la vista y parecía que "Editar" no hacía nada. Cambiar la asociación de una sesión en un grupo con pesos personalizados sigue pasando por el diálogo de reequilibrio (regla de pesos: nunca se redistribuye solo).
59. **Selector manual de estado (Parte A):** se creó `SelectorEstadoActividad` en `ui/components/SelectorEstado.kt`, usado en los tres lugares donde se elige manualmente el estado de una actividad/subtarea: las tarjetas de subtarea de `ActividadDetalleScreen` (sustituye los `FilterChip`), el formulario inline de subtarea y `ActividadFormScreen` (sustituyen los desplegables "Estado (manual)"). Las opciones no seleccionadas son planas y neutras (texto en `onSurfaceVariant` sobre fondo neutro `surfaceContainerLow`, sin ícono ni color de estado); únicamente la opción seleccionada se dibuja con `EstadoBadge` completo (ícono + `colorTexto` + fondo del color de estado al 10 %). Cada opción mide al menos 48 dp de área táctil, usa `Modifier.selectable` con rol `RadioButton` dentro de `selectableGroup` (semántica de selección para accesibilidad) y la fila se desplaza horizontalmente si no cabe. Las etiquetas y textos de ayuda de los formularios se conservan.
60. **Barra de progreso rediseñada (Parte B):** `BarraProgreso` se reimplementó con `Canvas` y dos tamaños (`TamanoBarraProgreso.COMPACTA` por defecto, ~12 dp con porcentaje en negrita a la derecha; `TamanoBarraProgreso.GRANDE`, ~20 dp con número grande `titleLarge` a la izquierda). La pista es un tono elevado del tema (`surfaceVariant`; al 100 % se tiñe con `finalizada` al 22 %), nunca gris plano. El relleno es un degradado horizontal de `colorScheme.primary` al nuevo token `PlannerTheme.progreso.primarioClaro` (`LightPrimaryClaro`/`DarkPrimaryClaro` en `Color.kt`, expuestos vía `ProgresoColors`), sin relleno en 0 % y sin colores de estado para rangos bajos. Solo `GRANDE` muestra marcas discretas en 25/50/75 % y el mensaje por bandas: 0 "Aún sin empezar", 1–24 "¡Buen comienzo!", 25–49 "Vas avanzando", 50–74 "¡Ya pasaste la mitad!", 75–99 "¡Casi listo!", 100 "¡Completado!" (`mensajeProgreso`). Al 100 % el relleno pasa a `finalizada`, aparece un ícono de check y un resplandor suave; hay un pulso breve (escala + halo) solo al cruzar de <100 a 100, nunca en recomposiciones ni al abrir ya completado. El relleno anima al aparecer y en cada cambio (~600 ms) y se desactiva con valor directo y sin pulso cuando las animaciones del sistema están apagadas (`MotionDurationScale == 0`). Semántica: `contentDescription = "Progreso: N por ciento"` y `progressBarRangeInfo` 0..100. Se actualizaron todos los usos: `GRANDE` en la tarjeta de actividad del detalle (`ActividadDetalleScreen`) y `COMPACTA` en la lista de actividades, tarjetas de subtarea y de sesión, y progreso calculado del formulario de actividad; todos leen el campo `progreso` (actividad, subtarea, sesión o estado calculado).

## Cómo correr el proyecto

Requisitos: Android Studio reciente (JDK 17+, incluido en el JBR de Android Studio), Android SDK con `compileSdk 36` y un emulador/dispositivo con **Android 8.0 (API 26) o superior**.

Desde Android Studio:

1. Clonar el repositorio.
2. Abrir en Android Studio la carpeta **`Planner/base`** (no la raíz del repositorio; ahí está el proyecto Gradle).
3. Sincronizar Gradle.
4. Ejecutar en un emulador o dispositivo físico.

Desde línea de comandos (PowerShell, desde `Planner/base`):

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"   # o el JDK 17+ que uses
.\gradlew.bat :app:assembleDebug          # genera app/build/outputs/apk/debug/app-debug.apk
.\gradlew.bat :app:installDebug           # instala en el emulador/dispositivo conectado
```

Notas de toolchain (si Gradle se queja de versiones): el catálogo `gradle/libs.versions.toml` fija Kotlin `2.2.10`, KSP `2.3.16` (compatible con el Kotlin integrado de AGP 9), Compose BOM `2026.02.01`, Navigation `2.9.8`, Room `2.8.5`, Lifecycle `2.10.0`, AGP `9.1.1`. Son versiones ya verificadas juntas; no actualices una sin revisar las demás.

## Pruebas

```powershell
# Pruebas unitarias en la JVM (rápidas, sin emulador)
.\gradlew.bat :app:testDebugUnitTest

# Pruebas instrumentadas (requieren emulador o dispositivo conectado)
.\gradlew.bat :app:connectedDebugAndroidTest
```

Los datos de ejemplo para probar manualmente en el emulador (qué cubre cada registro y cómo cargarlos) están en [`DATOS_DE_PRUEBA.md`](DATOS_DE_PRUEBA.md).

- **Unitarias (`app/src/test/`)**: reglas puras y ViewModels con una base falsa en memoria.
  - `ActividadReglasTest`: condición "Vencida" (fecha pasada, hoy, futura, sin fecha, completada).
  - `SesionReglasTest`: superposición de sesiones (solapamiento parcial, contenida, bordes contiguos permitidos, sin fecha/sin duración/duración no positiva no bloquean).
  - `ProgresoUnidadesTest`: lógica pura de progreso y pesos (sin unidades, modo equitativo con división en vivo, modo personalizado ponderado, redondeo y acotado 0..100, pesos faltantes/fuera de rango/suma distinta de 100 inválidos, `pesosEfectivos` y detección de modo).
  - `ProgresoRepositoryTest`: integración repositorio + base falsa (reparto equitativo entre subtareas y sesiones directas, subtarea como una sola unidad, alta/baja/edición en modo equitativo sin diálogo, cálculo ponderado personalizado, rechazo atómico de sumas inválidas/incompletas sin escribir nada, ajustes atómicos de pesos al agregar/eliminar/mover, pausa que sobrescribe y pausa en blanco que conserva, finalizar al 100 % sin completar estados, progreso manual solo sin unidades, eliminación de la última unidad y validación de rango).
  - `ValidacionesFormularioTest`: validaciones de los formularios (ciclo, curso, actividad y subtarea) y parseo/formato de esfuerzo.
  - `CiclosViewModelTest`, `CursosViewModelTest`, `ActividadesViewModelTest`: diálogo de confirmación (no borra hasta confirmar), cascada, preservación de actividades independientes/de otros cursos y ciclos, resumen de subtareas antes de borrar una actividad.
  - `ActividadDetalleViewModelTest`: crear/editar/eliminar subtareas, validación de prioridad manual, estados independientes (completar todas las subtareas no completa la actividad y viceversa), resumen y cascada al eliminar la actividad, conteo de subtareas y sesiones en resúmenes de ciclo/curso. Incluye progreso manual de subtarea sin sesiones, progreso calculado ignorando el manual con sesiones, alta en modo equitativo sin diálogo, diálogo de reequilibrio al agregar/eliminar en modo personalizado con validación en vivo, ajuste atómico y cancelación sin guardar.
  - `SesionesViewModelTest`: formulario inline (fecha/hora opcionales pero juntas, duración > 0, subtarea vigente), error de superposición sin guardar, edición con precarga y cambio de duración en marcha, flujo manual iniciar → pausar → reanudar → finalizar con reloj inyectado, validación del progreso en el diálogo de pausa (que arranca vacío aunque haya progreso previo), transición inválida informada y eliminación con confirmación sin afectar a la actividad/subtarea. Incluye el formulario global del calendario: precarga de fecha/hora, exigencia de actividad, guardado con subtarea (XOR), error de superposición y rechazo de subtarea de otra actividad. También cubre la actualización de progreso al pausar/finalizar sin completar estados, el diálogo de reequilibrio al agregar/eliminar sesiones en modo personalizado (y sin diálogo en equitativo) y la resolución origen→destino al mover una sesión entre subtareas.
  - `CalendarioPosicionTest`: minutos desde medianoche, duración mínima visual, posición por día/hora, recorte a medianoche, exclusión de sesiones sin programar o fuera de rango, orden y agrupación de bloques y marcadores por día, `MesCalendario` (grilla completa de lunes a domingo), `rangoCalendario` para Semana/Día/Mes, bloques por día o rango inclusivo, formato de minutos y rango horario (`24:00` al recortar a medianoche), y resumen mensual truncado con "+N más", orden actividades→sesiones y marcas de vencida/completada.
  - `CalendarioViewModelTest`: semana lunes-domingo que contiene hoy, filtrado de sesiones y actividades por rango (incluido el borde semiabierto del lunes siguiente y la exclusión de actividades sin fecha límite), resolución de actividad padre y subtarea, actividades vencidas visibles frente a completadas, navegación anterior/siguiente/Hoy con reloj inyectado, recambio de contenido al navegar, cambio de vista Semana↔Día↔Mes conservando la referencia y consultando el rango de cada una, navegación diaria/mensual, "Hoy" que conserva la vista activa, apertura de la vista diaria desde un día de la grilla mensual (incluido un día de mes vecino), bordes de los rangos de día/mes y franjas comunes (sin programar/vencidas) independientes de la vista.
  - `DisponibilidadViewModelTest`: siembra de los 7 días, alta/orden/validación de franjas, día no disponible, excepción que reemplaza el habitual solo en su fecha, fechas con excepción ignoradas al cambiar el habitual, aviso de conflicto (franja semiabierta, solo sesiones programadas, sesiones de ese día/fecha), "Guardar de todos modos" vs "Cancelar" sin persistir antes de confirmar, eliminación de excepción con/sin conflicto al volver al habitual, rechazo de fechas duplicadas, edición de excepción y creación de sesión fuera de horario sin aviso; además comprueba que las sesiones existentes no cambian.
  - `ModoTemaTest`: resolución de `Automático` según el tema del sistema y de `Claro`/`Oscuro` forzados, independientes del sistema.
  - `CicloFormViewModelTest`, `CursoFormViewModelTest`, `ActividadFormViewModelTest`: creación/edición, prioridad manual obligatoria, estado no recalculado, mover curso de ciclo, actividad independiente. `ActividadFormViewModelTest` cubre además el progreso manual sin unidades (validación 0..100) y el progreso calculado e ignorado al editar una actividad con unidades.
  - `PlannerRepositoryTest`: invariantes del repositorio (nombres, fechas, esfuerzo, subtareas, asociación XOR y duración de sesiones), normalización, superposición al crear/editar (incluida la exclusión de sí misma), edición que conserva el estado de ejecución, transiciones manuales (propagación a `EN_PROGRESO` solo desde `PENDIENTE` y solo al iniciar, subtarea no propaga a la actividad, finalizar no completa), acumulación de tiempo entre pausas, progreso de sesión declarado al pausar (sobrescribe, en blanco conserva y finalizar deja 100), transiciones inválidas y borrado de sesión sin efectos laterales. Incluye disponibilidad: siembra idempotente, franjas ordenadas, descarte de intervalos al marcar no disponible, validación inicio < fin, upsert de excepción sin duplicar fecha, borrado de excepción con sus intervalos y consulta de sesiones programadas por fecha/día de semana.
- **Instrumentadas (`app/src/androidTest/`)**: `PlannerDatabaseTest` contra Room/SQLite real en memoria: `ON DELETE CASCADE` (incluidas las cascadas de actividad → subtareas y ciclo → subtareas, y de actividad/subtarea/curso/ciclo → sesiones), preservación de independientes y de otros ciclos, resúmenes de eliminación sin efecto lateral y con conteo de subtareas y sesiones, `ABORT` en inserción con id repetido (regresión de `REPLACE`), claves foráneas (subtarea → actividad y sesión → actividad/subtarea), estados de subtarea independientes del estado de la actividad, guardado/lectura de sesión con `LocalDateTime` y enums (`INCOMPLETA` incluida), rechazo de sesión sin asociación o con ambas, superposición real al crear/editar con sesiones contiguas permitidas, persistencia del flujo iniciar/pausar/reanudar/finalizar sin completar asociados, orden de listado (sesiones programadas primero y sin fecha al final, incluyendo las de subtareas; subtareas por id), proyecciones JOIN y consultas de rango del calendario (sesiones programadas en `[lunes 00:00, lunes siguiente 00:00)` con contexto de actividad/subtarea y bordes excluidos, sesiones sin programar, actividades con fecha límite en la semana con su curso y actividades vencidas excluyendo completadas). Añade disponibilidad: siembra de 7 días, franjas ordenadas, `noDisponible` sin intervalos, upsert por fecha única con restricción SQLite, cascada al borrar excepción/fila habitual, y consultas SQL de sesiones por día de semana (`strftime`) y por fecha exacta. `ThemeVisualTest` comprueba que `PlannerTheme` expone la paleta y los colores de estado claros/oscuros, que la barra superior muestra el selector de apariencia y cambia el modo, que `PreferenciasTema` persiste la preferencia entre instancias, y que los componentes migrados (`BarraProgreso`, etiquetas de estado, vencida y prioridad) muestran sus textos y acotan el progreso; además `SelectorEstadoActividad` expone como seleccionada solo la opción activa, cambia la selección al pulsar y usa semántica de selección. Tras la Parte B, `ThemeVisualTest` verifica en `BarraProgreso` el percentage visible, el acotado 0..100, `contentDescription` y `progressBarRangeInfo` (incluida la variante `GRANDE` con sus mensajes por banda); `BarraProgresoMensajeTest` (JVM) comprueba las bandas de `mensajeProgreso` en los bordes 0/1/24/25/49/50/74/75/99/100 y valores fuera de rango. `Migracion4a5Test` crea una base SQLite v4 real con filas, aplica `AppDatabase.MIGRACION_4_5` y `AppDatabase.MIGRACION_5_6`, comprueba que Room valida el esquema v6, que los datos existentes conservan sus valores con progreso 0 y pesos `null`, que la columna `progresoParcial` ya no existe, y que tras migrar se pueden guardar progresos/pesos y recalcular actividades y subtareas; además verifica que `AppDatabase.MIGRACIONES` encadena las versiones 1→2→3→4→5→6. `Migracion5a6Test` crea una base v5 real con `progresoParcial` y `progreso` distintos, aplica `MIGRACION_5_6` y comprueba que se elimina la columna, se conservan `progreso`, pesos, tiempos, estado, FK e índices y que la tabla sigue admitiendo altas. `DatosPruebaSeederTest` carga el conjunto de datos de prueba manuales en la base real de la app a través del repositorio y comprueba sus invariantes; se omite salvo que se ejecute con `-e sembrarDatosDePrueba true` (ver `DATOS_DE_PRUEBA.md`).

## Documentación

La especificación funcional completa (SRS v1) vive fuera de este repositorio, como documento de referencia para el modelado y las pruebas de aceptación. Cada requisito funcional referenciado en commits o issues usa su código tal como aparece en el SRS (por ejemplo, `RF-ORG-001`, `RF-ACT-005`, `RN-PLA-17`).

## Roadmap

1. ~~SRS v1 aprobado~~
2. Resolver pendientes arquitectónicos bloqueantes (modo sin conexión, sincronización, temporizadores en background)
3. Modelado conceptual completo y criterios de aceptación
4. Diseño UX/UI
5. Arquitectura técnica definitiva
6. Construcción progresiva por módulos, empezando por este primer recorte
