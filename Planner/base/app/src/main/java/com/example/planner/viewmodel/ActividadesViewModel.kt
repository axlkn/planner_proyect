package com.example.planner.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.planner.data.PlannerRepository
import com.example.planner.data.ResumenEliminacionActividad
import com.example.planner.data.model.ActividadConCurso
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ActividadesUiState(
    val actividades: List<ActividadConCurso> = emptyList(),
    val nombreCursoFiltro: String? = null,
    val cargando: Boolean = true,
    val resumenAEliminar: ResumenEliminacionActividad? = null,
    val eliminando: Boolean = false,
    val mensajeError: String? = null
)

/**
 * ViewModel de la lista de actividades.
 *
 * @param cursoIdFiltro null -> todas las actividades (incluidas las
 * independientes). Con valor -> solo las de ese curso.
 *
 * Eliminar una actividad también pide confirmación (RF-ACT-003 / RN-ELI-01).
 * Antes de mostrar el diálogo se calcula cuántas subtareas se borrarán en
 * cascada; el borrado real lo ejecuta SQLite al confirmar.
 */
class ActividadesViewModel(
    private val repository: PlannerRepository,
    private val cursoIdFiltro: Long? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ActividadesUiState())
    val uiState: StateFlow<ActividadesUiState> = _uiState.asStateFlow()

    init {
        val flujo = if (cursoIdFiltro == null) {
            repository.getAllActividadesConCurso()
        } else {
            repository.getActividadesConCursoByCurso(cursoIdFiltro)
        }
        viewModelScope.launch {
            flujo.collect { lista ->
                _uiState.update { it.copy(actividades = lista, cargando = false) }
            }
        }
        if (cursoIdFiltro != null) {
            viewModelScope.launch {
                val nombre = repository.getCursoById(cursoIdFiltro)?.nombre
                _uiState.update { it.copy(nombreCursoFiltro = nombre) }
            }
        }
    }

    /** Calcula el resumen y abre el diálogo de confirmación; no borra todavía. */
    fun pedirEliminacion(registro: ActividadConCurso) {
        if (_uiState.value.eliminando) return
        viewModelScope.launch {
            try {
                val resumen = repository.obtenerResumenEliminacionActividad(registro.actividad)
                _uiState.update { it.copy(resumenAEliminar = resumen) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(mensajeError = "No se pudo preparar la eliminación. Inténtalo de nuevo.")
                }
            }
        }
    }

    fun cancelarEliminacion() {
        if (_uiState.value.eliminando) return
        _uiState.update { it.copy(resumenAEliminar = null) }
    }

    fun confirmarEliminacion() {
        val resumen = _uiState.value.resumenAEliminar ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(eliminando = true) }
            try {
                // La cascada a subtareas la ejecuta SQLite (ON DELETE CASCADE).
                repository.eliminarActividad(resumen.actividad)
                _uiState.update { it.copy(resumenAEliminar = null, eliminando = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        resumenAEliminar = null,
                        eliminando = false,
                        mensajeError = "No se pudo eliminar la actividad. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    fun consumirMensajeError() {
        _uiState.update { it.copy(mensajeError = null) }
    }
}
