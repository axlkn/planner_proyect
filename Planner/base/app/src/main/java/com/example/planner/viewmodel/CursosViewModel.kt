package com.example.planner.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.planner.data.PlannerRepository
import com.example.planner.data.ResumenEliminacionCurso
import com.example.planner.data.model.CicloAcademico
import com.example.planner.data.model.Curso
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CursosUiState(
    val ciclo: CicloAcademico? = null,
    val cursos: List<Curso> = emptyList(),
    val cargando: Boolean = true,
    val eliminacionPendiente: ResumenEliminacionCurso? = null,
    val eliminando: Boolean = false,
    val mensajeError: String? = null
)

/**
 * ViewModel de los cursos de un ciclo concreto.
 *
 * `combine` une dos Flows de Room (todos los ciclos y los cursos del ciclo)
 * para obtener en un mismo estado el nombre del ciclo y su lista de cursos.
 */
class CursosViewModel(
    private val repository: PlannerRepository,
    private val cicloId: Long
) : ViewModel() {

    private val _uiState = MutableStateFlow(CursosUiState())
    val uiState: StateFlow<CursosUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                repository.getAllCiclos(),
                repository.getCursosByCiclo(cicloId)
            ) { ciclos, cursos -> ciclos.firstOrNull { it.id == cicloId } to cursos }
                .collect { (ciclo, cursos) ->
                    _uiState.update { it.copy(ciclo = ciclo, cursos = cursos, cargando = false) }
                }
        }
    }

    fun pedirEliminacion(curso: Curso) {
        viewModelScope.launch {
            try {
                val resumen = repository.obtenerResumenEliminacionCurso(curso)
                _uiState.update { it.copy(eliminacionPendiente = resumen) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(mensajeError = "No se pudo preparar la eliminación del curso. Inténtalo de nuevo.")
                }
            }
        }
    }

    fun cancelarEliminacion() {
        if (_uiState.value.eliminando) return
        _uiState.update { it.copy(eliminacionPendiente = null) }
    }

    fun confirmarEliminacion() {
        val resumen = _uiState.value.eliminacionPendiente ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(eliminando = true) }
            try {
                repository.eliminarCurso(resumen.curso)
                _uiState.update { it.copy(eliminacionPendiente = null, eliminando = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        eliminacionPendiente = null,
                        eliminando = false,
                        mensajeError = "No se pudo eliminar el curso. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    fun consumirMensajeError() {
        _uiState.update { it.copy(mensajeError = null) }
    }
}
