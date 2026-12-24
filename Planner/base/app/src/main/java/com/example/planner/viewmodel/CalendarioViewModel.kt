package com.example.planner.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.planner.data.PlannerRepository
import com.example.planner.data.model.ActividadConCurso
import com.example.planner.data.model.SesionCalendario
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

/** Vistas disponibles del calendario. Comparten la misma fecha de referencia. */
enum class VistaCalendario { SEMANA, DIA, MES }

/** Rango de días que consulta cada vista, con ambos extremos inclusive. */
data class RangoCalendario(val inicio: LocalDate, val fin: LocalDate)

/**
 * Traduce la vista activa + fecha de referencia al rango de días que se pide a
 * las consultas de rango del repositorio:
 * - SEMANA: lunes..domingo de la semana que contiene la fecha.
 * - DIA: la fecha y la fecha.
 * - MES: día 1..último día del mes que contiene la fecha (mes natural).
 */
fun rangoCalendario(vista: VistaCalendario, fechaReferencia: LocalDate): RangoCalendario =
    when (vista) {
        VistaCalendario.SEMANA -> SemanaCalendario.de(fechaReferencia).let {
            RangoCalendario(it.inicio, it.fin)
        }
        VistaCalendario.DIA -> RangoCalendario(fechaReferencia, fechaReferencia)
        VistaCalendario.MES -> MesCalendario.de(fechaReferencia).let {
            RangoCalendario(it.inicio, it.fin)
        }
    }

/**
 * Semana visible del calendario: lunes a domingo.
 *
 * Se usa el lunes como primer día (norma ISO y calendario habitual en
 * español). [inicio] siempre es lunes; [fin] es el domingo de esa semana.
 */
data class SemanaCalendario(val inicio: LocalDate) {
    val fin: LocalDate get() = inicio.plusDays(6)
    val dias: List<LocalDate> get() = (0..6).map { inicio.plusDays(it.toLong()) }

    companion object {
        /** Semana que contiene [fecha], empezando en el lunes anterior o ese mismo día. */
        fun de(fecha: LocalDate): SemanaCalendario =
            SemanaCalendario(fecha.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
    }
}

/**
 * Mes visible del calendario.
 *
 * [inicio] es siempre el día 1 del mes. [inicioGrilla] y [finGrilla] amplían el
 * rango a semanas completas de lunes a domingo para dibujar la grilla de
 * calendario de pared: los días de meses vecinos se muestran atenuados en los
 * bordes. Las consultas de datos del mes usan [inicio]..[fin] (solo el mes
 * natural); los días vecinos de la grilla se consultan al abrir su vista diaria.
 */
data class MesCalendario(val inicio: LocalDate) {
    val fin: LocalDate get() = inicio.withDayOfMonth(inicio.lengthOfMonth())
    val inicioGrilla: LocalDate
        get() = inicio.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val finGrilla: LocalDate
        get() = fin.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))

    /** Todas las celdas de la grilla (múltiplo de 7, de lunes a domingo). */
    val diasGrilla: List<LocalDate>
        get() {
            val total = (finGrilla.toEpochDay() - inicioGrilla.toEpochDay() + 1).toInt()
            return (0 until total).map { inicioGrilla.plusDays(it.toLong()) }
        }

    /** Filas de la grilla; cada fila tiene siempre 7 días (lunes a domingo). */
    val semanas: List<List<LocalDate>> get() = diasGrilla.chunked(7)

    fun contiene(fecha: LocalDate): Boolean = !fecha.isBefore(inicio) && !fecha.isAfter(fin)

    companion object {
        fun de(fecha: LocalDate): MesCalendario =
            MesCalendario(fecha.withDayOfMonth(1))
    }
}

/**
 * Estado único de la pantalla de calendario.
 *
 * [fechaReferencia] es la fecha compartida por las tres vistas:
 * - En SEMANA, la semana visible es la que contiene esa fecha; si se navega de
 *   semana se conserva el día de la semana de la referencia.
 * - En DIA, es el día mostrado.
 * - En MES, es el mes que contiene esa fecha; navegar de mes arrastra el día
 *   de la referencia (LocalDate.plusMonths/minusMonths lo ajusta si no existe).
 *
 * Las listas [sesionesEnRango] y [actividadesEnRango] corresponden al rango de
 * la vista activa (semana, día o mes), calculado con la misma consulta de
 * rango del repositorio. [sesionesSinProgramar] y [actividadesVencidas] son
 * independientes de la vista y se reutilizan en todas.
 *
 * Se conservan `sesionesEnSemana` / `actividadesEnSemana` como alias de solo
 * lectura para la vista semanal (compatibilidad con el código y pruebas de la
 * entrega anterior).
 */
data class CalendarioUiState(
    val vistaActiva: VistaCalendario = VistaCalendario.SEMANA,
    val fechaReferencia: LocalDate = LocalDate.now(),
    val hoy: LocalDate = LocalDate.now(),
    /** Sesiones programadas en el rango de la vista activa. */
    val sesionesEnRango: List<SesionCalendario> = emptyList(),
    /** Actividades con fecha límite en el rango de la vista activa. */
    val actividadesEnRango: List<ActividadConCurso> = emptyList(),
    /**
     * Ocurrencias de bloques de clase derivadas para cada fecha del rango de la
     * vista activa, ya filtradas por la vigencia del ciclo de su curso.
     */
    val bloquesClaseEnRango: List<BloqueClaseCalendario> = emptyList(),
    /** Sesiones sin fechaHoraProgramada (sección "Sin programar", común a todas las vistas). */
    val sesionesSinProgramar: List<SesionCalendario> = emptyList(),
    /** Actividades vencidas (fecha límite pasada y estado != COMPLETADA). */
    val actividadesVencidas: List<ActividadConCurso> = emptyList(),
    val cargando: Boolean = true
) {
    val semana: SemanaCalendario get() = SemanaCalendario.de(fechaReferencia)
    val mes: MesCalendario get() = MesCalendario.de(fechaReferencia)
    val dia: LocalDate get() = fechaReferencia
    val rango: RangoCalendario get() = rangoCalendario(vistaActiva, fechaReferencia)

    val sesionesEnSemana: List<SesionCalendario>
        get() = if (vistaActiva == VistaCalendario.SEMANA) sesionesEnRango else emptyList()
    val actividadesEnSemana: List<ActividadConCurso>
        get() = if (vistaActiva == VistaCalendario.SEMANA) actividadesEnRango else emptyList()
}

/** Contenido que se recalcula cada vez que cambia la vista o la referencia. */
private data class ContenidoCalendario(
    val vista: VistaCalendario,
    val fechaReferencia: LocalDate,
    val sesiones: List<SesionCalendario>,
    val actividades: List<ActividadConCurso>,
    val sinProgramar: List<SesionCalendario>,
    val vencidas: List<ActividadConCurso>,
    val bloquesClase: List<BloqueClaseCalendario>
)

/** Clave que dispara las consultas: vista activa + fecha de referencia. */
private data class NavegacionCalendario(
    val vista: VistaCalendario,
    val fechaReferencia: LocalDate
)

/**
 * ViewModel de las vistas semanal, diaria y mensual del calendario.
 *
 * Fuente única de navegación: [_navegacion] guarda la vista activa y la fecha
 * de referencia. Al cambiar cualquiera de las dos, flatMapLatest cancela la
 * escucha anterior y vuelve a pedir a Room el rango correspondiente usando las
 * mismas consultas de rango ya existentes:
 * - SEMANA: [lunes, domingo] -> sesiones [lunes 00:00, lunes siguiente 00:00)
 * - DIA: [día, día] -> sesiones [día 00:00, día siguiente 00:00)
 * - MES: [día 1, último día del mes] -> sesiones del mes natural
 *
 * Las sesiones sin programar y las actividades vencidas se observan siempre y
 * no dependen de la vista. [reloj] se inyecta para pruebas deterministas.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CalendarioViewModel(
    private val repository: PlannerRepository,
    private val reloj: () -> LocalDateTime = { LocalDateTime.now() }
) : ViewModel() {

    private val hoyInicial: LocalDate = reloj().toLocalDate()

    private val _navegacion = MutableStateFlow(
        NavegacionCalendario(VistaCalendario.SEMANA, hoyInicial)
    )

    private val _uiState = MutableStateFlow(
        CalendarioUiState(
            vistaActiva = VistaCalendario.SEMANA,
            fechaReferencia = hoyInicial,
            hoy = hoyInicial,
            cargando = true
        )
    )
    val uiState: StateFlow<CalendarioUiState> = _uiState.asStateFlow()

    /** Alias de solo lectura de la semana que contiene la fecha de referencia. */
    val semanaVisible: StateFlow<SemanaCalendario> =
        _uiState.map { it.semana }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = SemanaCalendario.de(hoyInicial)
        )

    init {
        viewModelScope.launch {
            _navegacion
                .flatMapLatest { nav -> flujoContenido(nav) }
                .collect { contenido ->
                    _uiState.update { estado ->
                        // Protección contra una emisión tardía de una vista/fecha
                        // anterior si el usuario navega muy rápido.
                        if (estado.vistaActiva != contenido.vista ||
                            estado.fechaReferencia != contenido.fechaReferencia
                        ) {
                            estado
                        } else {
                            estado.copy(
                                sesionesEnRango = contenido.sesiones,
                                actividadesEnRango = contenido.actividades,
                                bloquesClaseEnRango = contenido.bloquesClase,
                                sesionesSinProgramar = contenido.sinProgramar,
                                actividadesVencidas = contenido.vencidas,
                                cargando = false
                            )
                        }
                    }
                }
        }
    }

    private fun flujoContenido(nav: NavegacionCalendario): Flow<ContenidoCalendario> {
        val rango = rangoCalendario(nav.vista, nav.fechaReferencia)
        val inicioSesiones = rango.inicio.atStartOfDay()
        val finExclusivoSesiones = rango.fin.plusDays(1).atStartOfDay()
        val hoy = reloj().toLocalDate()
        return combine(
            repository.observarSesionesProgramadasEnRango(inicioSesiones, finExclusivoSesiones),
            repository.observarActividadesConFechaLimiteEnRango(rango.inicio, rango.fin),
            repository.observarSesionesSinProgramar(),
            repository.observarActividadesVencidas(hoy),
            repository.observarBloquesCalendarioEnRango(rango.inicio, rango.fin)
        ) { sesiones, actividades, sinProgramar, vencidas, bloques ->
            ContenidoCalendario(
                vista = nav.vista,
                fechaReferencia = nav.fechaReferencia,
                sesiones = sesiones,
                actividades = actividades,
                sinProgramar = sinProgramar,
                vencidas = vencidas,
                bloquesClase = construirBloquesClaseEnRango(
                    bloques = bloques,
                    inicio = rango.inicio,
                    fin = rango.fin
                )
            )
        }
    }

    // ------------------------------------------------------------- Vistas

    /**
     * Cambia entre Semana / Día / Mes conservando [CalendarioUiState.fechaReferencia].
     * No mueve la fecha: solo cambia cómo se interpreta (semana/día/mes que la contienen).
     */
    fun cambiarVista(vista: VistaCalendario) {
        navegarA(vista, _navegacion.value.fechaReferencia)
    }

    /**
     * Atajo de la vista mensual: al tocar un día de la grilla se abre la vista
     * diaria de esa fecha. Se actualizan vista y referencia a la vez para lanzar
     * una sola consulta (la del día) y no pasar por el mes intermedio.
     */
    fun abrirDia(fecha: LocalDate) {
        navegarA(VistaCalendario.DIA, fecha)
    }

    // --------------------------------------------------------- Navegación

    /** Retrocede una semana conservando el día de la semana de la referencia. */
    fun semanaAnterior() {
        navegarA(VistaCalendario.SEMANA, _navegacion.value.fechaReferencia.minusWeeks(1))
    }

    fun semanaSiguiente() {
        navegarA(VistaCalendario.SEMANA, _navegacion.value.fechaReferencia.plusWeeks(1))
    }

    fun diaAnterior() {
        navegarA(VistaCalendario.DIA, _navegacion.value.fechaReferencia.minusDays(1))
    }

    fun diaSiguiente() {
        navegarA(VistaCalendario.DIA, _navegacion.value.fechaReferencia.plusDays(1))
    }

    fun mesAnterior() {
        navegarA(VistaCalendario.MES, _navegacion.value.fechaReferencia.minusMonths(1))
    }

    fun mesSiguiente() {
        navegarA(VistaCalendario.MES, _navegacion.value.fechaReferencia.plusMonths(1))
    }

    /**
     * Vuelve a la fecha actual del reloj sin cambiar la vista activa: en
     * Semana abre la semana que contiene hoy, en Día abre hoy y en Mes abre el
     * mes actual.
     */
    fun irAHoy() {
        val hoy = reloj().toLocalDate()
        _uiState.update { it.copy(hoy = hoy) }
        navegarA(_navegacion.value.vista, hoy)
    }

    private fun navegarA(vista: VistaCalendario, fechaReferencia: LocalDate) {
        val nav = NavegacionCalendario(vista, fechaReferencia)
        if (nav == _navegacion.value) return
        // Se actualiza primero el estado visible (cabecera y rango) y luego el
        // disparador de las consultas, para no mostrar datos del rango anterior
        // bajo el título nuevo.
        _uiState.update {
            it.copy(
                vistaActiva = vista,
                fechaReferencia = fechaReferencia,
                sesionesEnRango = emptyList(),
                actividadesEnRango = emptyList(),
                bloquesClaseEnRango = emptyList(),
                cargando = true
            )
        }
        _navegacion.value = nav
    }
}
