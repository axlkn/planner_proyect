package com.example.planner.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.planner.data.PlannerRepository
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.DisponibilidadExcepcionConIntervalos
import com.example.planner.data.model.DisponibilidadHabitualConIntervalos
import com.example.planner.data.model.EstadoDisponibilidadDia
import com.example.planner.data.model.IntervaloExcepcion
import com.example.planner.data.model.IntervaloHabitual
import com.example.planner.data.model.RangoHorario
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Un día de la semana con su configuración habitual ya guardada. */
data class DiaDisponibilidad(
    val diaSemana: DiaSemana,
    val noDisponible: Boolean,
    val intervalos: List<RangoHorario>
)

/** Una excepción puntual ya guardada, con su id y sus intervalos. */
data class ExcepcionDisponibilidad(
    val id: Long,
    val fecha: LocalDate,
    val noDisponible: Boolean,
    val intervalos: List<RangoHorario>
)

/** Borrador editable de una franja: las horas se guardan como texto "HH:mm". */
data class IntervaloEdicion(
    val horaInicio: String = "08:00",
    val horaFin: String = "09:00"
)

/**
 * Borrador de edición de un día habitual. No se persiste hasta pulsar Guardar;
 * si el guardado tiene conflicto, se conserva abierto mientras se decide.
 */
data class EdicionDiaHabitual(
    val diaSemana: DiaSemana,
    val noDisponible: Boolean,
    val intervalos: List<IntervaloEdicion>,
    val error: String? = null
)

/**
 * Borrador de edición de una excepción. [id] null = nueva excepción; si existe,
 * la fecha se mantiene fija (solo se editan noDisponible e intervalos).
 */
data class EdicionExcepcion(
    val id: Long? = null,
    val fecha: LocalDate? = null,
    val noDisponible: Boolean = false,
    val intervalos: List<IntervaloEdicion> = emptyList(),
    val error: String? = null
)

/**
 * Estado único de la pantalla de disponibilidad.
 *
 * - [disponibilidadHabitual] contiene los 7 días (LUNES..DOMINGO).
 * - [excepciones] contiene las fechas con excepción ordenadas.
 * - [confirmacionPendiente] es el resultado del chequeo de conflicto que la UI
 *   debe mostrar antes de confirmar el guardado definitivo; el cambio todavía
 *   NO se ha aplicado.
 */
data class DisponibilidadUiState(
    val cargando: Boolean = true,
    val disponibilidadHabitual: List<DiaDisponibilidad> = emptyList(),
    val excepciones: List<ExcepcionDisponibilidad> = emptyList(),
    val edicionDia: EdicionDiaHabitual? = null,
    val edicionExcepcion: EdicionExcepcion? = null,
    val confirmacionPendiente: ConflictoDisponibilidad? = null,
    val guardando: Boolean = false,
    val mensajeError: String? = null
)

/**
 * ViewModel de Disponibilidad personal.
 *
 * Flujo de guardado con advertencia:
 * 1. La UI edita un borrador (día habitual o excepción) y llama a
 *    [guardarDiaEditado], [guardarExcepcionEditada] o [pedirEliminarExcepcion].
 * 2. El ViewModel valida el borrador y construye un [CambioDisponibilidadPendiente].
 * 3. Antes de escribir nada, consulta la disponibilidad actual y las sesiones
 *    programadas del ámbito afectado (día de la semana o fecha) y calcula con
 *    [calcularSesionesAfectadas] las sesiones que quedarían sin cobertura.
 * 4. Si hay afectadas, guarda el resultado en [DisponibilidadUiState.confirmacionPendiente]
 *    y NO aplica el cambio. La UI muestra el diálogo con "Guardar de todos modos"
 *    y "Cancelar". [confirmarCambioPendiente] aplica el cambio; [cancelarCambioPendiente]
 *    solo descarta el aviso y conserva el borrador.
 * 5. Si no hay conflicto, aplica el cambio directamente.
 *
 * Guardar disponibilidad nunca modifica sesiones: solo escribe en las tablas de
 * disponibilidad. Crear o editar sesiones fuera de horario sigue sin advertir.
 */
class DisponibilidadViewModel(
    private val repository: PlannerRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DisponibilidadUiState())
    val uiState: StateFlow<DisponibilidadUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                repository.asegurarDisponibilidadHabitual()
                combine(
                    repository.observarDisponibilidadHabitual(),
                    repository.observarExcepcionesDisponibilidad()
                ) { habituales, excepciones ->
                    habituales.aDias() to excepciones.aExcepciones()
                }.collect { (dias, excepciones) ->
                    _uiState.update {
                        it.copy(
                            disponibilidadHabitual = dias,
                            excepciones = excepciones,
                            cargando = false
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        cargando = false,
                        mensajeError = "No se pudo cargar la disponibilidad. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    // ------------------------------------------------------ Edición habitual

    fun abrirEdicionDia(diaSemana: DiaSemana) {
        val estado = _uiState.value
        if (estado.guardando) return
        val dia = estado.disponibilidadHabitual.firstOrNull { it.diaSemana == diaSemana } ?: return
        _uiState.update {
            it.copy(
                edicionDia = EdicionDiaHabitual(
                    diaSemana = dia.diaSemana,
                    noDisponible = dia.noDisponible,
                    intervalos = dia.intervalos.map { rango ->
                        IntervaloEdicion(
                            horaInicio = formatearHora(rango.horaInicio),
                            horaFin = formatearHora(rango.horaFin)
                        )
                    }
                ),
                edicionExcepcion = null
            )
        }
    }

    fun cerrarEdicionDia() {
        if (_uiState.value.guardando) return
        _uiState.update { it.copy(edicionDia = null) }
    }

    fun onNoDisponibleDiaChange(noDisponible: Boolean) {
        _uiState.update { estado ->
            val edicion = estado.edicionDia ?: return@update estado
            estado.copy(edicionDia = edicion.copy(noDisponible = noDisponible, error = null))
        }
    }

    fun agregarIntervaloDia() {
        _uiState.update { estado ->
            val edicion = estado.edicionDia ?: return@update estado
            estado.copy(
                edicionDia = edicion.copy(
                    intervalos = edicion.intervalos + nuevoIntervaloEdicion(edicion.intervalos),
                    error = null
                )
            )
        }
    }

    fun onInicioIntervaloDiaChange(indice: Int, valor: String) {
        _uiState.update { estado ->
            val edicion = estado.edicionDia ?: return@update estado
            estado.copy(
                edicionDia = edicion.copy(
                    intervalos = edicion.intervalos.reemplazar(indice) { it.copy(horaInicio = valor) },
                    error = null
                )
            )
        }
    }

    fun onFinIntervaloDiaChange(indice: Int, valor: String) {
        _uiState.update { estado ->
            val edicion = estado.edicionDia ?: return@update estado
            estado.copy(
                edicionDia = edicion.copy(
                    intervalos = edicion.intervalos.reemplazar(indice) { it.copy(horaFin = valor) },
                    error = null
                )
            )
        }
    }

    fun quitarIntervaloDia(indice: Int) {
        _uiState.update { estado ->
            val edicion = estado.edicionDia ?: return@update estado
            if (indice !in edicion.intervalos.indices) return@update estado
            estado.copy(
                edicionDia = edicion.copy(
                    intervalos = edicion.intervalos.filterIndexed { i, _ -> i != indice },
                    error = null
                )
            )
        }
    }

    /**
     * Valida el borrador del día y lanza el chequeo de conflicto. Si no hay
     * sesiones afectadas guarda de inmediato; si las hay, deja el cambio en
     * [DisponibilidadUiState.confirmacionPendiente] a la espera de confirmación.
     */
    fun guardarDiaEditado() {
        val estado = _uiState.value
        if (estado.guardando) return
        val edicion = estado.edicionDia ?: return

        val intervalos = if (edicion.noDisponible) {
            emptyList()
        } else {
            val (rangos, error) = parsearIntervalos(edicion.intervalos)
            if (error != null) {
                _uiState.update { it.copy(edicionDia = edicion.copy(error = error)) }
                return
            }
            rangos
        }
        val cambio = CambioDisponibilidadPendiente.GuardarDiaHabitual(
            diaSemana = edicion.diaSemana,
            noDisponible = edicion.noDisponible,
            intervalos = intervalos
        )
        _uiState.update { it.copy(edicionDia = edicion.copy(error = null)) }
        procesarCambio(cambio)
    }

    // ----------------------------------------------------------- Excepciones

    fun abrirNuevaExcepcion() {
        if (_uiState.value.guardando) return
        _uiState.update {
            it.copy(
                edicionExcepcion = EdicionExcepcion(),
                edicionDia = null
            )
        }
    }

    fun abrirEdicionExcepcion(id: Long) {
        val estado = _uiState.value
        if (estado.guardando) return
        val excepcion = estado.excepciones.firstOrNull { it.id == id } ?: return
        _uiState.update {
            it.copy(
                edicionExcepcion = EdicionExcepcion(
                    id = excepcion.id,
                    fecha = excepcion.fecha,
                    noDisponible = excepcion.noDisponible,
                    intervalos = excepcion.intervalos.map { rango ->
                        IntervaloEdicion(
                            horaInicio = formatearHora(rango.horaInicio),
                            horaFin = formatearHora(rango.horaFin)
                        )
                    }
                ),
                edicionDia = null
            )
        }
    }

    fun cerrarEdicionExcepcion() {
        if (_uiState.value.guardando) return
        _uiState.update { it.copy(edicionExcepcion = null) }
    }

    fun onFechaExcepcionChange(fecha: LocalDate) {
        _uiState.update { estado ->
            val edicion = estado.edicionExcepcion ?: return@update estado
            if (edicion.id != null) return@update estado
            estado.copy(edicionExcepcion = edicion.copy(fecha = fecha, error = null))
        }
    }

    fun onNoDisponibleExcepcionChange(noDisponible: Boolean) {
        _uiState.update { estado ->
            val edicion = estado.edicionExcepcion ?: return@update estado
            estado.copy(edicionExcepcion = edicion.copy(noDisponible = noDisponible, error = null))
        }
    }

    fun agregarIntervaloExcepcion() {
        _uiState.update { estado ->
            val edicion = estado.edicionExcepcion ?: return@update estado
            estado.copy(
                edicionExcepcion = edicion.copy(
                    intervalos = edicion.intervalos + nuevoIntervaloEdicion(edicion.intervalos),
                    error = null
                )
            )
        }
    }

    fun onInicioIntervaloExcepcionChange(indice: Int, valor: String) {
        _uiState.update { estado ->
            val edicion = estado.edicionExcepcion ?: return@update estado
            estado.copy(
                edicionExcepcion = edicion.copy(
                    intervalos = edicion.intervalos.reemplazar(indice) { it.copy(horaInicio = valor) },
                    error = null
                )
            )
        }
    }

    fun onFinIntervaloExcepcionChange(indice: Int, valor: String) {
        _uiState.update { estado ->
            val edicion = estado.edicionExcepcion ?: return@update estado
            estado.copy(
                edicionExcepcion = edicion.copy(
                    intervalos = edicion.intervalos.reemplazar(indice) { it.copy(horaFin = valor) },
                    error = null
                )
            )
        }
    }

    fun quitarIntervaloExcepcion(indice: Int) {
        _uiState.update { estado ->
            val edicion = estado.edicionExcepcion ?: return@update estado
            if (indice !in edicion.intervalos.indices) return@update estado
            estado.copy(
                edicionExcepcion = edicion.copy(
                    intervalos = edicion.intervalos.filterIndexed { i, _ -> i != indice },
                    error = null
                )
            )
        }
    }

    fun guardarExcepcionEditada() {
        val estado = _uiState.value
        if (estado.guardando) return
        val edicion = estado.edicionExcepcion ?: return

        val fecha = edicion.fecha
        if (fecha == null) {
            _uiState.update {
                it.copy(
                    edicionExcepcion = edicion.copy(
                        error = "Selecciona una fecha para la excepción."
                    )
                )
            }
            return
        }
        if (estado.excepciones.any { it.fecha == fecha && it.id != edicion.id }) {
            _uiState.update {
                it.copy(
                    edicionExcepcion = edicion.copy(
                        error = "Ya existe una excepción para esa fecha. Edítala desde la lista."
                    )
                )
            }
            return
        }

        val intervalos = if (edicion.noDisponible) {
            emptyList()
        } else {
            val (rangos, error) = parsearIntervalos(edicion.intervalos)
            if (error != null) {
                _uiState.update { it.copy(edicionExcepcion = edicion.copy(error = error)) }
                return
            }
            rangos
        }
        val cambio = CambioDisponibilidadPendiente.GuardarExcepcion(
            fecha = fecha,
            noDisponible = edicion.noDisponible,
            intervalos = intervalos
        )
        _uiState.update { it.copy(edicionExcepcion = edicion.copy(error = null)) }
        procesarCambio(cambio)
    }

    /** Pide eliminar una excepción; si al volver al habitual hay conflicto, avisa antes. */
    fun pedirEliminarExcepcion(id: Long) {
        val estado = _uiState.value
        if (estado.guardando) return
        val excepcion = estado.excepciones.firstOrNull { it.id == id } ?: return
        procesarCambio(
            CambioDisponibilidadPendiente.EliminarExcepcion(id = excepcion.id, fecha = excepcion.fecha)
        )
    }

    // ------------------------------------------------- Confirmación de aviso

    /** Aplica el cambio que estaba esperando confirmación en el diálogo de advertencia. */
    fun confirmarCambioPendiente() {
        val estado = _uiState.value
        if (estado.guardando) return
        val conflicto = estado.confirmacionPendiente ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(guardando = true, mensajeError = null) }
            try {
                persistir(conflicto.cambio)
                _uiState.update { actual ->
                    actual.copy(guardando = false, confirmacionPendiente = null)
                        .cerrarEditoresPara(conflicto.cambio)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        guardando = false,
                        confirmacionPendiente = null,
                        mensajeError = "No se pudo guardar la disponibilidad. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    /** Descarta el aviso sin guardar; el borrador sigue abierto para ajustarlo. */
    fun cancelarCambioPendiente() {
        if (_uiState.value.guardando) return
        _uiState.update { it.copy(confirmacionPendiente = null) }
    }

    fun consumirMensajeError() {
        _uiState.update { it.copy(mensajeError = null) }
    }

    // ------------------------------------------------------------ Interno

    private fun procesarCambio(cambio: CambioDisponibilidadPendiente) {
        viewModelScope.launch {
            _uiState.update { it.copy(guardando = true, mensajeError = null) }
            try {
                val conflicto = calcularConflicto(cambio)
                if (conflicto.sesionesAfectadas.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            guardando = false,
                            confirmacionPendiente = conflicto
                        )
                    }
                } else {
                    persistir(cambio)
                    _uiState.update { actual ->
                        actual.copy(guardando = false, confirmacionPendiente = null)
                            .cerrarEditoresPara(cambio)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        guardando = false,
                        confirmacionPendiente = null,
                        mensajeError = "No se pudo guardar la disponibilidad. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    private suspend fun calcularConflicto(cambio: CambioDisponibilidadPendiente): ConflictoDisponibilidad {
        val habituales = repository.getDisponibilidadHabitualCompleta().associate { relacion ->
            relacion.disponibilidad.diaSemana to EstadoDisponibilidadDia(
                noDisponible = relacion.disponibilidad.noDisponible,
                intervalos = relacion.intervalos.aRangosHabitual()
            )
        }
        val excepciones = repository.getExcepcionesDisponibilidadCompletas().associate { relacion ->
            relacion.excepcion.fecha to EstadoDisponibilidadDia(
                noDisponible = relacion.excepcion.noDisponible,
                intervalos = relacion.intervalos.aRangosExcepcion()
            )
        }
        val sesiones = when (cambio) {
            is CambioDisponibilidadPendiente.GuardarDiaHabitual ->
                repository.getSesionesProgramadasEnDiaSemana(cambio.diaSemana)
            is CambioDisponibilidadPendiente.GuardarExcepcion ->
                repository.getSesionesProgramadasEnFecha(cambio.fecha)
            is CambioDisponibilidadPendiente.EliminarExcepcion ->
                repository.getSesionesProgramadasEnFecha(cambio.fecha)
        }
        return ConflictoDisponibilidad(
            cambio = cambio,
            sesionesAfectadas = calcularSesionesAfectadas(
                cambio = cambio,
                habituales = habituales,
                excepciones = excepciones,
                sesionesProgramadas = sesiones
            )
        )
    }

    /**
     * Única escritura de disponibilidad. No toca sesiones: solo llama a los
     * métodos de guardado/borrado de los DAOs de disponibilidad del repositorio.
     */
    private suspend fun persistir(cambio: CambioDisponibilidadPendiente) {
        when (cambio) {
            is CambioDisponibilidadPendiente.GuardarDiaHabitual ->
                repository.guardarDiaHabitual(
                    diaSemana = cambio.diaSemana,
                    noDisponible = cambio.noDisponible,
                    intervalos = cambio.intervalos
                )
            is CambioDisponibilidadPendiente.GuardarExcepcion ->
                repository.guardarExcepcion(
                    fecha = cambio.fecha,
                    noDisponible = cambio.noDisponible,
                    intervalos = cambio.intervalos
                )
            is CambioDisponibilidadPendiente.EliminarExcepcion ->
                repository.eliminarExcepcion(cambio.id)
        }
    }

    private fun DisponibilidadUiState.cerrarEditoresPara(
        cambio: CambioDisponibilidadPendiente
    ): DisponibilidadUiState = when (cambio) {
        is CambioDisponibilidadPendiente.GuardarDiaHabitual -> copy(edicionDia = null)
        is CambioDisponibilidadPendiente.GuardarExcepcion -> copy(edicionExcepcion = null)
        is CambioDisponibilidadPendiente.EliminarExcepcion -> this
    }

    companion object {
        private val FORMATO_HORA: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

        fun formatearHora(hora: LocalTime): String = hora.format(FORMATO_HORA)

        /**
         * Valida las horas del borrador. Vacío de intervalos es válido (un día
         * disponible sin franjas no cubre nada, igual que uno no disponible a
         * efectos de cobertura). Reutiliza el parseo HH:mm de [SesionesViewModel].
         */
        internal fun parsearIntervalos(
            intervalos: List<IntervaloEdicion>
        ): Pair<List<RangoHorario>, String?> {
            val rangos = mutableListOf<RangoHorario>()
            intervalos.forEachIndexed { indice, texto ->
                val inicio = SesionesViewModel.parsearHora(texto.horaInicio)
                val fin = SesionesViewModel.parsearHora(texto.horaFin)
                if (inicio == null || fin == null) {
                    return emptyList<RangoHorario>() to
                        "Intervalo ${indice + 1}: usa horas válidas en formato HH:mm (24 h)."
                }
                if (!inicio.isBefore(fin)) {
                    return emptyList<RangoHorario>() to
                        "Intervalo ${indice + 1}: la hora de fin debe ser posterior a la de inicio."
                }
                rangos += RangoHorario(horaInicio = inicio, horaFin = fin)
            }
            return rangos.sortedWith(
                compareBy<RangoHorario> { it.horaInicio }.thenBy { it.horaFin }
            ) to null
        }

        private fun nuevoIntervaloEdicion(actuales: List<IntervaloEdicion>): IntervaloEdicion {
            val ultimoFin = actuales.lastOrNull()?.horaFin?.let { SesionesViewModel.parsearHora(it) }
            val inicio = ultimoFin ?: LocalTime.of(8, 0)
            val fin = if (inicio.isBefore(LocalTime.of(22, 0))) {
                inicio.plusHours(1)
            } else {
                LocalTime.of(23, 59)
            }
            return IntervaloEdicion(
                horaInicio = formatearHora(inicio),
                horaFin = formatearHora(fin)
            )
        }
    }
}

// ------------------------------------------------------ Mapeos de estado

private fun List<DisponibilidadHabitualConIntervalos>.aDias(): List<DiaDisponibilidad> =
    map { relacion ->
        DiaDisponibilidad(
            diaSemana = relacion.disponibilidad.diaSemana,
            noDisponible = relacion.disponibilidad.noDisponible,
            intervalos = relacion.intervalos.aRangosHabitual()
        )
    }.sortedBy { it.diaSemana.ordinal }

private fun List<DisponibilidadExcepcionConIntervalos>.aExcepciones(): List<ExcepcionDisponibilidad> =
    map { relacion ->
        ExcepcionDisponibilidad(
            id = relacion.excepcion.id,
            fecha = relacion.excepcion.fecha,
            noDisponible = relacion.excepcion.noDisponible,
            intervalos = relacion.intervalos.aRangosExcepcion()
        )
    }.sortedBy { it.fecha }

private fun List<IntervaloHabitual>.aRangosHabitual(): List<RangoHorario> =
    sortedWith(compareBy<IntervaloHabitual> { it.horaInicio }.thenBy { it.horaFin })
        .map { RangoHorario(it.horaInicio, it.horaFin) }

private fun List<IntervaloExcepcion>.aRangosExcepcion(): List<RangoHorario> =
    sortedWith(compareBy<IntervaloExcepcion> { it.horaInicio }.thenBy { it.horaFin })
        .map { RangoHorario(it.horaInicio, it.horaFin) }

private fun <T> List<T>.reemplazar(indice: Int, transformar: (T) -> T): List<T> {
    if (indice !in indices) return this
    return mapIndexed { i, valor -> if (i == indice) transformar(valor) else valor }
}
