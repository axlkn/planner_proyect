package com.example.planner.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.planner.data.PlannerRepository
import com.example.planner.data.model.CicloAcademico
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Errores por campo del formulario de ciclo. null = sin error en ese campo. */
data class ErroresCiclo(
    val nombre: String? = null,
    val fechaInicio: String? = null,
    val fechaFin: String? = null,
    val general: String? = null
) {
    val hayErrores: Boolean
        get() = nombre != null || fechaInicio != null || fechaFin != null || general != null
}

/**
 * Estado del formulario. [id] == null -> creación; [id] != null -> edición.
 * [fechaInicio]/[fechaFin] son nullables a propósito: una fecha es obligatoria,
 * así que el formulario empieza vacío y la validación lo hace explícito.
 */
data class CicloFormState(
    val id: Long? = null,
    val nombre: String = "",
    val fechaInicio: LocalDate? = null,
    val fechaFin: LocalDate? = null,
    val errores: ErroresCiclo = ErroresCiclo(),
    val cargando: Boolean = false,
    val guardando: Boolean = false,
    val guardado: Boolean = false,
    val noEncontrado: Boolean = false
) {
    val esEdicion: Boolean get() = id != null
}

/**
 * @param cicloId null para crear un ciclo nuevo; id existente para editarlo.
 */
class CicloFormViewModel(
    private val repository: PlannerRepository,
    private val cicloId: Long?
) : ViewModel() {

    private val _uiState = MutableStateFlow(CicloFormState(cargando = cicloId != null))
    val uiState: StateFlow<CicloFormState> = _uiState.asStateFlow()

    init {
        if (cicloId != null) {
            viewModelScope.launch {
                val ciclo = repository.getCicloById(cicloId)
                _uiState.update { estado ->
                    if (ciclo == null) {
                        estado.copy(cargando = false, noEncontrado = true)
                    } else {
                        estado.copy(
                            id = ciclo.id,
                            nombre = ciclo.nombre,
                            fechaInicio = ciclo.fechaInicio,
                            fechaFin = ciclo.fechaFin,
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

    fun onFechaInicioChange(fecha: LocalDate) {
        _uiState.update { it.copy(fechaInicio = fecha, errores = it.errores.copy(fechaInicio = null, general = null)) }
    }

    fun onFechaFinChange(fecha: LocalDate) {
        _uiState.update { it.copy(fechaFin = fecha, errores = it.errores.copy(fechaFin = null, general = null)) }
    }

    fun guardar() {
        val actual = _uiState.value
        if (actual.guardando || actual.cargando) return

        val errores = validar(actual.nombre, actual.fechaInicio, actual.fechaFin)
        if (errores.hayErrores) {
            _uiState.update { it.copy(errores = errores) }
            return
        }
        val fechaInicio = actual.fechaInicio ?: return
        val fechaFin = actual.fechaFin ?: return

        viewModelScope.launch {
            _uiState.update { it.copy(guardando = true) }
            try {
                if (actual.id == null) {
                    repository.insertCiclo(
                        CicloAcademico(nombre = actual.nombre, fechaInicio = fechaInicio, fechaFin = fechaFin)
                    )
                } else {
                    repository.updateCiclo(
                        CicloAcademico(id = actual.id, nombre = actual.nombre, fechaInicio = fechaInicio, fechaFin = fechaFin)
                    )
                }
                _uiState.update { it.copy(guardando = false, guardado = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        guardando = false,
                        errores = it.errores.copy(general = "No se pudo guardar el ciclo. Inténtalo de nuevo.")
                    )
                }
            }
        }
    }

    companion object {
        /** Función pura (sin Android); las pruebas unitarias la llaman directamente. */
        fun validar(nombre: String, fechaInicio: LocalDate?, fechaFin: LocalDate?): ErroresCiclo {
            var errores = ErroresCiclo()
            if (nombre.isBlank()) {
                errores = errores.copy(nombre = "El nombre es obligatorio")
            }
            if (fechaInicio == null) {
                errores = errores.copy(fechaInicio = "La fecha de inicio es obligatoria")
            }
            if (fechaFin == null) {
                errores = errores.copy(fechaFin = "La fecha de fin es obligatoria")
            }
            if (fechaInicio != null && fechaFin != null && fechaFin.isBefore(fechaInicio)) {
                errores = errores.copy(fechaFin = "La fecha de fin no puede ser anterior a la de inicio")
            }
            return errores
        }
    }
}
