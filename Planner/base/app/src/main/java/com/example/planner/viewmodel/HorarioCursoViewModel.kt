package com.example.planner.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.planner.data.PlannerRepository
import com.example.planner.data.model.BloqueDeClase
import com.example.planner.data.model.BloqueDeClaseCalendario
import com.example.planner.data.model.CicloAcademico
import com.example.planner.data.model.Curso
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.ModalidadBloque
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalTime

/**
 * Borrador del editor de un bloque de clase. [id] null = bloque nuevo. Las
 * horas se editan como texto HH:mm y solo se convierten a LocalTime al validar.
 */
data class EdicionBloque(
    val id: Long? = null,
    val diaSemana: DiaSemana = DiaSemana.LUNES,
    val horaInicio: String = "08:00",
    val horaFin: String = "09:00",
    val modalidad: ModalidadBloque? = null,
    val error: String? = null
)

/**
 * Bloque validado listo para guardar, junto a los bloques que se le superponen.
 * Mientras esto existe en el estado, el guardado está en pausa esperando que
 * el usuario elija "Guardar de todos modos" o "Cancelar".
 */
data class ConflictoBloque(
    val bloque: BloqueDeClase,
    val conflictos: List<BloqueDeClaseCalendario>
) {
    val esEdicion: Boolean get() = bloque.id != 0L
}

data class HorarioCursoUiState(
    val curso: Curso? = null,
    val ciclo: CicloAcademico? = null,
    val bloques: List<BloqueDeClase> = emptyList(),
    val cargando: Boolean = true,
    val edicion: EdicionBloque? = null,
    val guardando: Boolean = false,
    val conflictoPendiente: ConflictoBloque? = null,
    val bloqueAEliminar: BloqueDeClase? = null,
    val mensajeError: String? = null
)

/**
 * ViewModel de los bloques de clase ("Horario") de un curso.
 *
 * Un curso puede tener cero, uno o varios bloques; no se exige ninguno. Al
 * guardar (crear o editar) se consulta primero [PlannerRepository.buscarBloquesEnConflicto]:
 * si hay solapes con cualquier curso (incluido el propio) se expone el aviso en
 * [HorarioCursoUiState.conflictoPendiente] y NO se escribe hasta confirmar.
 * El aviso es orientativo: "Guardar de todos modos" persiste el bloque.
 */
class HorarioCursoViewModel(
    private val repository: PlannerRepository,
    private val cursoId: Long
) : ViewModel() {

    private val _uiState = MutableStateFlow(HorarioCursoUiState())
    val uiState: StateFlow<HorarioCursoUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val curso = repository.getCursoById(cursoId)
                val ciclo = if (curso != null) repository.getCicloDeCurso(cursoId) else null
                _uiState.update { it.copy(curso = curso, ciclo = ciclo, cargando = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        cargando = false,
                        mensajeError = "No se pudo cargar el horario del curso. Inténtalo de nuevo."
                    )
                }
            }
        }
        viewModelScope.launch {
            try {
                repository.observarBloquesDeCurso(cursoId).collect { bloques ->
                    _uiState.update { it.copy(bloques = bloques) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(mensajeError = "No se pudo cargar el horario del curso. Inténtalo de nuevo.")
                }
            }
        }
    }

    // ------------------------------------------------------------- Editor

    fun abrirNuevoBloque() {
        if (_uiState.value.guardando) return
        _uiState.update { it.copy(edicion = EdicionBloque()) }
    }

    fun abrirEdicionBloque(id: Long) {
        val estado = _uiState.value
        if (estado.guardando) return
        val bloque = estado.bloques.firstOrNull { it.id == id } ?: return
        _uiState.update {
            it.copy(
                edicion = EdicionBloque(
                    id = bloque.id,
                    diaSemana = bloque.diaSemana,
                    horaInicio = HorarioCursoViewModel.formatearHora(bloque.horaInicio),
                    horaFin = HorarioCursoViewModel.formatearHora(bloque.horaFin),
                    modalidad = bloque.modalidad
                ),
                bloqueAEliminar = null
            )
        }
    }

    fun cerrarEdicion() {
        if (_uiState.value.guardando) return
        _uiState.update { it.copy(edicion = null, conflictoPendiente = null) }
    }

    fun onDiaChange(diaSemana: DiaSemana) {
        _uiState.update { estado ->
            val edicion = estado.edicion ?: return@update estado
            estado.copy(edicion = edicion.copy(diaSemana = diaSemana, error = null))
        }
    }

    fun onHoraInicioChange(valor: String) {
        _uiState.update { estado ->
            val edicion = estado.edicion ?: return@update estado
            estado.copy(edicion = edicion.copy(horaInicio = valor, error = null))
        }
    }

    fun onHoraFinChange(valor: String) {
        _uiState.update { estado ->
            val edicion = estado.edicion ?: return@update estado
            estado.copy(edicion = edicion.copy(horaFin = valor, error = null))
        }
    }

    fun onModalidadChange(modalidad: ModalidadBloque?) {
        _uiState.update { estado ->
            val edicion = estado.edicion ?: return@update estado
            estado.copy(edicion = edicion.copy(modalidad = modalidad, error = null))
        }
    }

    // ------------------------------------------------------------- Guardar

    /**
     * Valida el borrador y busca solapes antes de escribir. Si hay conflictos
     * deja el guardado pendiente de confirmación; si no, persiste directamente.
     */
    fun guardarEdicion() {
        val estado = _uiState.value
        if (estado.guardando) return
        val edicion = estado.edicion ?: return
        val curso = estado.curso ?: return

        val inicio = SesionesViewModel.parsearHora(edicion.horaInicio)
        val fin = SesionesViewModel.parsearHora(edicion.horaFin)
        if (inicio == null || fin == null) {
            _uiState.update {
                it.copy(
                    edicion = edicion.copy(
                        error = "Usa horas válidas en formato HH:mm (24 h)."
                    )
                )
            }
            return
        }
        if (!inicio.isBefore(fin)) {
            _uiState.update {
                it.copy(
                    edicion = edicion.copy(
                        error = "La hora de fin debe ser posterior a la hora de inicio."
                    )
                )
            }
            return
        }

        val candidato = BloqueDeClase(
            id = edicion.id ?: 0L,
            cursoId = curso.id,
            diaSemana = edicion.diaSemana,
            horaInicio = inicio,
            horaFin = fin,
            modalidad = edicion.modalidad
        )
        _uiState.update {
            it.copy(
                edicion = edicion.copy(error = null),
                guardando = true,
                mensajeError = null
            )
        }
        viewModelScope.launch {
            try {
                val conflictos = repository.buscarBloquesEnConflicto(candidato)
                if (conflictos.isNotEmpty()) {
                    _uiState.update {
                        it.copy(
                            guardando = false,
                            conflictoPendiente = ConflictoBloque(candidato, conflictos)
                        )
                    }
                } else {
                    persistirBloque(candidato)
                    _uiState.update {
                        it.copy(
                            guardando = false,
                            conflictoPendiente = null,
                            edicion = null
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        guardando = false,
                        conflictoPendiente = null,
                        mensajeError = "No se pudo guardar el bloque de clase. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    /** Persiste el bloque pendiente tras aceptar el aviso de superposición. */
    fun confirmarGuardadoPendiente() {
        val estado = _uiState.value
        if (estado.guardando) return
        val conflicto = estado.conflictoPendiente ?: return
        _uiState.update { it.copy(guardando = true, mensajeError = null) }
        viewModelScope.launch {
            try {
                persistirBloque(conflicto.bloque)
                _uiState.update {
                    it.copy(
                        guardando = false,
                        conflictoPendiente = null,
                        edicion = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        guardando = false,
                        conflictoPendiente = null,
                        mensajeError = "No se pudo guardar el bloque de clase. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    /** Descarta el aviso sin guardar; el borrador sigue abierto para ajustarlo. */
    fun cancelarConflicto() {
        if (_uiState.value.guardando) return
        _uiState.update { it.copy(conflictoPendiente = null) }
    }

    private suspend fun persistirBloque(bloque: BloqueDeClase) {
        if (bloque.id == 0L) {
            repository.insertBloque(bloque)
        } else {
            repository.updateBloque(bloque)
        }
    }

    // ------------------------------------------------------------ Eliminar

    fun pedirEliminarBloque(bloque: BloqueDeClase) {
        if (_uiState.value.guardando) return
        _uiState.update { it.copy(bloqueAEliminar = bloque) }
    }

    fun cancelarEliminacion() {
        if (_uiState.value.guardando) return
        _uiState.update { it.copy(bloqueAEliminar = null) }
    }

    fun confirmarEliminacion() {
        val estado = _uiState.value
        if (estado.guardando) return
        val bloque = estado.bloqueAEliminar ?: return
        _uiState.update { it.copy(guardando = true, mensajeError = null) }
        viewModelScope.launch {
            try {
                repository.eliminarBloque(bloque)
                _uiState.update { actual ->
                    actual.copy(guardando = false, bloqueAEliminar = null).let { nuevo ->
                        if (nuevo.edicion?.id == bloque.id) nuevo.copy(edicion = null) else nuevo
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        guardando = false,
                        bloqueAEliminar = null,
                        mensajeError = "No se pudo eliminar el bloque de clase. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    fun consumirMensajeError() {
        _uiState.update { it.copy(mensajeError = null) }
    }

    companion object {
        fun formatearHora(hora: LocalTime): String = DisponibilidadViewModel.formatearHora(hora)
    }
}
