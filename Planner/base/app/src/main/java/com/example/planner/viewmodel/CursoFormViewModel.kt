package com.example.planner.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.planner.data.PlannerRepository
import com.example.planner.data.model.CicloAcademico
import com.example.planner.data.model.Curso
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ErroresCurso(
    val nombre: String? = null,
    val cicloId: String? = null,
    val general: String? = null
) {
    val hayErrores: Boolean
        get() = nombre != null || cicloId != null || general != null
}

data class CursoFormState(
    val id: Long? = null,
    val nombre: String = "",
    val cicloId: Long? = null,
    val ciclosDisponibles: List<CicloAcademico> = emptyList(),
    val errores: ErroresCurso = ErroresCurso(),
    val cargando: Boolean = false,
    val guardando: Boolean = false,
    val guardado: Boolean = false,
    val noEncontrado: Boolean = false
) {
    val esEdicion: Boolean get() = id != null
}

/**
 * @param cursoId null para crear un curso; id existente para editarlo.
 * @param cicloIdInicial ciclo preseleccionado al crear un curso desde la
 * pantalla de un ciclo. Al editar se ignora: el ciclo se carga del curso.
 */
class CursoFormViewModel(
    private val repository: PlannerRepository,
    private val cursoId: Long?,
    private val cicloIdInicial: Long?
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CursoFormState(cicloId = cicloIdInicial, cargando = cursoId != null)
    )
    val uiState: StateFlow<CursoFormState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.getAllCiclos().collect { ciclos ->
                _uiState.update { it.copy(ciclosDisponibles = ciclos) }
            }
        }
        if (cursoId != null) {
            viewModelScope.launch {
                val curso = repository.getCursoById(cursoId)
                _uiState.update { estado ->
                    if (curso == null) {
                        estado.copy(cargando = false, noEncontrado = true)
                    } else {
                        estado.copy(
                            id = curso.id,
                            nombre = curso.nombre,
                            cicloId = curso.cicloId,
                            cargando = false
                        )
                    }
                }
            }
        }
    }

    fun onNombreChange(valor: String) {
        _uiState.update { it.copy(nombre = valor, errores = it.errores.copy(nombre = null, general = null)) }
    }

    /** Mover un curso de ciclo actualiza solo su cicloId; sus actividades no se borran. */
    fun onCicloChange(cicloId: Long) {
        _uiState.update { it.copy(cicloId = cicloId, errores = it.errores.copy(cicloId = null, general = null)) }
    }

    fun guardar() {
        val actual = _uiState.value
        if (actual.guardando || actual.cargando) return

        val errores = validar(actual.nombre, actual.cicloId)
        if (errores.hayErrores) {
            _uiState.update { it.copy(errores = errores) }
            return
        }
        val cicloId = actual.cicloId ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(guardando = true) }
            try {
                if (actual.id == null) {
                    repository.insertCurso(Curso(cicloId = cicloId, nombre = actual.nombre))
                } else {
                    repository.updateCurso(Curso(id = actual.id, cicloId = cicloId, nombre = actual.nombre))
                }
                _uiState.update { it.copy(guardando = false, guardado = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        guardando = false,
                        errores = it.errores.copy(
                            general = "No se pudo guardar el curso. Verifica que el ciclo elegido siga existiendo."
                        )
                    )
                }
            }
        }
    }

    companion object {
        fun validar(nombre: String, cicloId: Long?): ErroresCurso {
            var errores = ErroresCurso()
            if (nombre.isBlank()) {
                errores = errores.copy(nombre = "El nombre es obligatorio")
            }
            if (cicloId == null) {
                errores = errores.copy(cicloId = "Selecciona un ciclo académico")
            }
            return errores
        }
    }
}
