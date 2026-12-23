package com.example.planner.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.planner.data.PlannerRepository
import com.example.planner.data.ResumenEliminacionCiclo
import com.example.planner.data.model.CicloAcademico
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Estado inmutable que observa la pantalla de ciclos.
 *
 * [eliminacionPendiente] != null significa "hay un diálogo de confirmación
 * abierto con este resumen". Mientras sea null, no se borra nada.
 */
data class CiclosUiState(
    val ciclos: List<CicloAcademico> = emptyList(),
    val cargando: Boolean = true,
    val eliminacionPendiente: ResumenEliminacionCiclo? = null,
    val eliminando: Boolean = false,
    val mensajeError: String? = null
)

/**
 * ViewModel de la lista de ciclos.
 *
 * Flujo de eliminación en dos pasos (RN-ELI-01..03):
 * 1. pedirEliminacion(): consulta cuántos cursos y actividades dependen del
 *    ciclo y guarda ese resumen en el estado -> la UI abre el diálogo.
 * 2. confirmarEliminacion(): solo entonces se llama al repositorio para borrar.
 *    cancelarEliminacion() limpia el resumen sin tocar la base de datos.
 */
class CiclosViewModel(private val repository: PlannerRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(CiclosUiState())
    val uiState: StateFlow<CiclosUiState> = _uiState.asStateFlow()

    init {
        // La lista es un Flow de Room: se actualiza sola tras cada alta/baja/edición.
        viewModelScope.launch {
            repository.getAllCiclos().collect { ciclos ->
                _uiState.update { it.copy(ciclos = ciclos, cargando = false) }
            }
        }
    }

    fun pedirEliminacion(ciclo: CicloAcademico) {
        viewModelScope.launch {
            try {
                val resumen = repository.obtenerResumenEliminacionCiclo(ciclo)
                _uiState.update { it.copy(eliminacionPendiente = resumen) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(mensajeError = "No se pudo preparar la eliminación del ciclo. Inténtalo de nuevo.")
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
                repository.eliminarCiclo(resumen.ciclo)
                _uiState.update { it.copy(eliminacionPendiente = null, eliminando = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        eliminacionPendiente = null,
                        eliminando = false,
                        mensajeError = "No se pudo eliminar el ciclo. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    fun consumirMensajeError() {
        _uiState.update { it.copy(mensajeError = null) }
    }
}
