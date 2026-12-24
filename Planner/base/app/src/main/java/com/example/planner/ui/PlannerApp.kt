package com.example.planner.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.planner.PlannerApplication
import com.example.planner.ui.actividades.ActividadDetalleScreen
import com.example.planner.ui.actividades.ActividadFormScreen
import com.example.planner.ui.actividades.ActividadesScreen
import com.example.planner.ui.actividades.SesionFormScreen
import com.example.planner.ui.calendario.CalendarioScreen
import com.example.planner.ui.ciclos.CicloFormScreen
import com.example.planner.ui.ciclos.CiclosScreen
import com.example.planner.ui.cursos.CursoFormScreen
import com.example.planner.ui.cursos.CursosScreen
import com.example.planner.ui.cursos.HorarioCursoScreen
import com.example.planner.ui.disponibilidad.DisponibilidadScreen
import com.example.planner.ui.theme.LocalCambiarModoTema
import com.example.planner.ui.theme.LocalModoTema
import com.example.planner.ui.theme.PlannerTheme
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Rutas de navegación (Navigation Compose con rutas de texto).
 *
 * Los formularios usan UNA ruta para crear y editar. El id viaja como query
 * argument opcional; si falta o vale SIN_ID (-1), el ViewModel entiende que es
 * una creación. Los ids reales de Room empiezan en 1, así que -1 nunca choca.
 */
object Rutas {
    const val CICLOS = "ciclos"
    const val CICLO_FORM = "ciclos/form?cicloId={cicloId}"
    const val CURSOS = "ciclos/{cicloId}/cursos"
    const val CURSO_FORM = "cursos/form?cursoId={cursoId}&cicloId={cicloId}"
    const val HORARIO_CURSO = "cursos/{cursoId}/horario"
    const val CALENDARIO = "calendario"
    const val DISPONIBILIDAD = "disponibilidad"
    const val ACTIVIDADES = "actividades?cursoId={cursoId}"
    const val ACTIVIDAD_DETALLE = "actividades/detalle/{actividadId}"
    const val ACTIVIDAD_FORM = "actividades/form?actividadId={actividadId}&cursoId={cursoId}"
    const val SESION_FORM = "sesiones/form?fecha={fecha}&hora={hora}"

    const val ARG_CICLO_ID = "cicloId"
    const val ARG_CURSO_ID = "cursoId"
    const val ARG_ACTIVIDAD_ID = "actividadId"
    const val ARG_FECHA = "fecha"
    const val ARG_HORA = "hora"

    const val SIN_ID = -1L

    private val FORMATO_HORA: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun cicloForm(cicloId: Long? = null): String = "ciclos/form?$ARG_CICLO_ID=${cicloId ?: SIN_ID}"

    fun cursosDeCiclo(cicloId: Long): String = "ciclos/$cicloId/cursos"

    fun cursoForm(cursoId: Long? = null, cicloId: Long? = null): String =
        "cursos/form?$ARG_CURSO_ID=${cursoId ?: SIN_ID}&$ARG_CICLO_ID=${cicloId ?: SIN_ID}"

    fun horarioCurso(cursoId: Long): String = "cursos/$cursoId/horario"

    fun actividades(cursoId: Long? = null): String =
        if (cursoId == null) "actividades" else "actividades?$ARG_CURSO_ID=$cursoId"

    fun actividadDetalle(actividadId: Long): String = "actividades/detalle/$actividadId"

    fun actividadForm(actividadId: Long? = null, cursoId: Long? = null): String =
        "actividades/form?$ARG_ACTIVIDAD_ID=${actividadId ?: SIN_ID}&$ARG_CURSO_ID=${cursoId ?: SIN_ID}"

    /** Abre el formulario global de sesión con fecha y hora precargadas. */
    fun sesionForm(fechaHora: LocalDateTime): String {
        val fecha = fechaHora.toLocalDate().toString()
        val hora = fechaHora.toLocalTime().format(FORMATO_HORA)
        return "sesiones/form?$ARG_FECHA=$fecha&$ARG_HORA=$hora"
    }
}

/**
 * Raíz de la UI: tema + NavHost con todas las pantallas.
 *
 * Grafo de navegación:
 *   ciclos (inicio, pestaña)
 *     ├─ ciclos/form?cicloId=...        (crear/editar ciclo)
 *     └─ ciclos/{id}/cursos             (lista de cursos del ciclo)
 *           ├─ cursos/form?cursoId=...&cicloId=...
 *           └─ actividades?cursoId={id} (filtradas por curso)
 *   actividades?cursoId=...             (pestaña; sin cursoId = todas)
 *     ├─ actividades/detalle/{id}        (detalle + subtareas de la actividad)
 *     └─ actividades/form?actividadId=...&cursoId=...
 */
@Composable
fun PlannerApp(
    actividadIdDesdeNotificacion: Long? = null,
    onActividadNotificacionConsumida: () -> Unit = {}
) {
    val contexto = LocalContext.current
    val preferenciasTema = remember(contexto) {
        (contexto.applicationContext as PlannerApplication).preferenciasTema
    }
    val modoTema by preferenciasTema.modoTema.collectAsStateWithLifecycle()
    val sistemaOscuro = isSystemInDarkTheme()
    val darkTheme = modoTema.esOscuro(sistemaOscuro)

    CompositionLocalProvider(
        LocalModoTema provides modoTema,
        LocalCambiarModoTema provides preferenciasTema::establecerModoTema
    ) {
        PlannerTheme(darkTheme = darkTheme) {
            val navController = rememberNavController()

            // Si la app se abrió desde una notificación (RF-NOT-004), abrir el
            // detalle de la actividad/subtarea relacionada una sola vez.
            LaunchedEffect(actividadIdDesdeNotificacion) {
                val actividadId = actividadIdDesdeNotificacion ?: return@LaunchedEffect
                navController.navigate(Rutas.actividadDetalle(actividadId)) {
                    launchSingleTop = true
                }
                onActividadNotificacionConsumida()
            }

            NavHost(navController = navController, startDestination = Rutas.CICLOS) {

            composable(Rutas.CICLOS) {
                CiclosScreen(
                    onNuevoCiclo = { navController.navigate(Rutas.cicloForm()) },
                    onEditarCiclo = { id -> navController.navigate(Rutas.cicloForm(id)) },
                    onVerCursos = { id -> navController.navigate(Rutas.cursosDeCiclo(id)) },
                    onIrACiclos = { navController.navegarAPestana(Rutas.CICLOS) },
                    onIrACalendario = { navController.navegarAPestana(Rutas.CALENDARIO) },
                    onIrAActividades = { navController.navegarAPestana(Rutas.actividades()) },
                    onIrADisponibilidad = { navController.navegarAPestana(Rutas.DISPONIBILIDAD) }
                )
            }

            composable(Rutas.CALENDARIO) {
                CalendarioScreen(
                    onAbrirActividad = { id -> navController.navigate(Rutas.actividadDetalle(id)) },
                    onCrearSesionEn = { fechaHora ->
                        navController.navigate(Rutas.sesionForm(fechaHora))
                    },
                    onIrACiclos = { navController.navegarAPestana(Rutas.CICLOS) },
                    onIrACalendario = { navController.navegarAPestana(Rutas.CALENDARIO) },
                    onIrAActividades = { navController.navegarAPestana(Rutas.actividades()) },
                    onIrADisponibilidad = { navController.navegarAPestana(Rutas.DISPONIBILIDAD) }
                )
            }

            composable(Rutas.DISPONIBILIDAD) {
                DisponibilidadScreen(
                    onIrACiclos = { navController.navegarAPestana(Rutas.CICLOS) },
                    onIrACalendario = { navController.navegarAPestana(Rutas.CALENDARIO) },
                    onIrAActividades = { navController.navegarAPestana(Rutas.actividades()) },
                    onIrADisponibilidad = { navController.navegarAPestana(Rutas.DISPONIBILIDAD) }
                )
            }

            composable(
                route = Rutas.CICLO_FORM,
                arguments = listOf(
                    navArgument(Rutas.ARG_CICLO_ID) {
                        type = NavType.LongType
                        defaultValue = Rutas.SIN_ID
                    }
                )
            ) { entrada ->
                val cicloId = entrada.arguments
                    ?.getLong(Rutas.ARG_CICLO_ID)
                    ?.takeIf { it != Rutas.SIN_ID }
                CicloFormScreen(
                    cicloId = cicloId,
                    onVolver = { navController.popBackStack() }
                )
            }

            composable(
                route = Rutas.CURSOS,
                arguments = listOf(navArgument(Rutas.ARG_CICLO_ID) { type = NavType.LongType })
            ) { entrada ->
                val cicloId = entrada.arguments?.getLong(Rutas.ARG_CICLO_ID) ?: return@composable
                CursosScreen(
                    cicloId = cicloId,
                    onVolver = { navController.popBackStack() },
                    onNuevoCurso = { navController.navigate(Rutas.cursoForm(cicloId = cicloId)) },
                    onEditarCurso = { id -> navController.navigate(Rutas.cursoForm(cursoId = id)) },
                    onVerActividades = { id -> navController.navigate(Rutas.actividades(cursoId = id)) },
                    onVerHorario = { id -> navController.navigate(Rutas.horarioCurso(id)) }
                )
            }

            composable(
                route = Rutas.HORARIO_CURSO,
                arguments = listOf(navArgument(Rutas.ARG_CURSO_ID) { type = NavType.LongType })
            ) { entrada ->
                val cursoId = entrada.arguments?.getLong(Rutas.ARG_CURSO_ID) ?: return@composable
                HorarioCursoScreen(
                    cursoId = cursoId,
                    onVolver = { navController.popBackStack() }
                )
            }

            composable(
                route = Rutas.CURSO_FORM,
                arguments = listOf(
                    navArgument(Rutas.ARG_CURSO_ID) {
                        type = NavType.LongType
                        defaultValue = Rutas.SIN_ID
                    },
                    navArgument(Rutas.ARG_CICLO_ID) {
                        type = NavType.LongType
                        defaultValue = Rutas.SIN_ID
                    }
                )
            ) { entrada ->
                val cursoId = entrada.arguments
                    ?.getLong(Rutas.ARG_CURSO_ID)
                    ?.takeIf { it != Rutas.SIN_ID }
                val cicloId = entrada.arguments
                    ?.getLong(Rutas.ARG_CICLO_ID)
                    ?.takeIf { it != Rutas.SIN_ID }
                CursoFormScreen(
                    cursoId = cursoId,
                    cicloIdInicial = cicloId,
                    onVolver = { navController.popBackStack() }
                )
            }

            composable(
                route = Rutas.ACTIVIDADES,
                arguments = listOf(
                    navArgument(Rutas.ARG_CURSO_ID) {
                        type = NavType.LongType
                        defaultValue = Rutas.SIN_ID
                    }
                )
            ) { entrada ->
                val cursoId = entrada.arguments
                    ?.getLong(Rutas.ARG_CURSO_ID)
                    ?.takeIf { it != Rutas.SIN_ID }
                ActividadesScreen(
                    cursoIdFiltro = cursoId,
                    onNuevaActividad = { navController.navigate(Rutas.actividadForm(cursoId = cursoId)) },
                    onAbrirDetalle = { id -> navController.navigate(Rutas.actividadDetalle(id)) },
                    onEditarActividad = { id -> navController.navigate(Rutas.actividadForm(actividadId = id)) },
                    onVerTodas = { navController.navegarAPestana(Rutas.actividades()) },
                    onVolver = { navController.popBackStack() },
                    onIrACiclos = { navController.navegarAPestana(Rutas.CICLOS) },
                    onIrACalendario = { navController.navegarAPestana(Rutas.CALENDARIO) },
                    onIrAActividades = { navController.navegarAPestana(Rutas.actividades()) },
                    onIrADisponibilidad = { navController.navegarAPestana(Rutas.DISPONIBILIDAD) }
                )
            }

            composable(
                route = Rutas.SESION_FORM,
                arguments = listOf(
                    navArgument(Rutas.ARG_FECHA) {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                    navArgument(Rutas.ARG_HORA) {
                        type = NavType.StringType
                        defaultValue = ""
                    }
                )
            ) { entrada ->
                val fecha = entrada.arguments?.getString(Rutas.ARG_FECHA).orEmpty()
                val hora = entrada.arguments?.getString(Rutas.ARG_HORA).orEmpty()
                val fechaHoraInicial = runCatching {
                    LocalDateTime.of(LocalDate.parse(fecha), LocalTime.parse(hora))
                }.getOrNull()
                SesionFormScreen(
                    fechaHoraInicial = fechaHoraInicial,
                    onVolver = { navController.popBackStack() }
                )
            }

            composable(
                route = Rutas.ACTIVIDAD_DETALLE,
                arguments = listOf(navArgument(Rutas.ARG_ACTIVIDAD_ID) { type = NavType.LongType })
            ) { entrada ->
                val actividadId = entrada.arguments?.getLong(Rutas.ARG_ACTIVIDAD_ID) ?: return@composable
                ActividadDetalleScreen(
                    actividadId = actividadId,
                    onVolver = { navController.popBackStack() },
                    onEditarActividad = { id -> navController.navigate(Rutas.actividadForm(actividadId = id)) }
                )
            }

            composable(
                route = Rutas.ACTIVIDAD_FORM,
                arguments = listOf(
                    navArgument(Rutas.ARG_ACTIVIDAD_ID) {
                        type = NavType.LongType
                        defaultValue = Rutas.SIN_ID
                    },
                    navArgument(Rutas.ARG_CURSO_ID) {
                        type = NavType.LongType
                        defaultValue = Rutas.SIN_ID
                    }
                )
            ) { entrada ->
                val actividadId = entrada.arguments
                    ?.getLong(Rutas.ARG_ACTIVIDAD_ID)
                    ?.takeIf { it != Rutas.SIN_ID }
                val cursoId = entrada.arguments
                    ?.getLong(Rutas.ARG_CURSO_ID)
                    ?.takeIf { it != Rutas.SIN_ID }
                ActividadFormScreen(
                    actividadId = actividadId,
                    cursoIdInicial = cursoId,
                    onVolver = { navController.popBackStack() }
                )
            }
        }
        }
    }
}

/**
 * Navegación entre pestañas de primer nivel.
 *
 * popUpTo(startDestination) limpia las pantallas secundarias apiladas (p. ej.
 * si se pulsa "Actividades" desde la lista filtrada de un curso) y deja la
 * pila en una pestaña raíz. launchSingleTop evita duplicar la pestaña si ya
 * está arriba.
 */
private fun NavHostController.navegarAPestana(ruta: String) {
    navigate(ruta) {
        popUpTo(graph.startDestinationId) { inclusive = false }
        launchSingleTop = true
    }
}
