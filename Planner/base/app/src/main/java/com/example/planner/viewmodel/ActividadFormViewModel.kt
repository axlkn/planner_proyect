package com.example.planner.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.planner.data.PlannerRepository
import com.example.planner.data.model.Actividad
import com.example.planner.data.model.CursoConCiclo
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.TipoActividad
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

data class ErroresActividad(
    val nombre: String? = null,
    val prioridad: String? = null,
    val esfuerzoEstimado: String? = null,
    val progreso: String? = null,
    val horaLimite: String? = null,
    val general: String? = null
) {
    val hayErrores: Boolean
        get() = nombre != null || prioridad != null || esfuerzoEstimado != null ||
            progreso != null || horaLimite != null || general != null
}

/**
 * Estado del formulario de actividad.
 *
 * Decisiones sobre los campos manuales (regla de negocio):
 * - [prioridad] empieza en null a propósito: NO hay valor por defecto. El
 *   usuario debe elegirla explícitamente; si guarda sin elegir, se muestra un
 *   error. Así el sistema nunca la asigna "automáticamente".
 * - [estado] empieza en PENDIENTE, que es el estado inicial definido por el
 *   SRS para una actividad nueva. Solo cambia cuando el usuario lo cambia en el
 *   selector; ninguna otra acción (fecha, prioridad, etc.) lo modifica.
 * - [tipo] sí tiene valor inicial (TAREA) porque es obligatorio y no está
 *   sujeto a la regla de asignación manual.
 * - [esfuerzoEstimado] es texto porque el usuario escribe libremente (admite
 *   coma o punto decimal); se convierte a Double? al validar/guardar.
 */
data class ActividadFormState(
    val id: Long? = null,
    val nombre: String = "",
    val descripcion: String = "",
    val tipo: TipoActividad = TipoActividad.TAREA,
    val cursoId: Long? = null,
    val fechaLimite: LocalDate? = null,
    /** Hora opcional de la fecha límite; solo puede tener valor si hay fecha. */
    val horaLimite: LocalTime? = null,
    val prioridad: PrioridadActividad? = null,
    val esfuerzoEstimado: String = "",
    val estado: EstadoActividad = EstadoActividad.PENDIENTE,
    /**
     * Progreso manual (0..100) cuando la actividad no tiene unidades. Si
     * [tieneUnidades] es true se muestra como calculado y el repositorio lo
     * recalcula; el valor de este campo se ignora al guardar.
     */
    val progreso: String = "0",
    val tieneUnidades: Boolean = false,
    val cursosDisponibles: List<CursoConCiclo> = emptyList(),
    val errores: ErroresActividad = ErroresActividad(),
    val cargando: Boolean = false,
    val guardando: Boolean = false,
    val guardado: Boolean = false,
    val noEncontrado: Boolean = false
) {
    val esEdicion: Boolean get() = id != null
}

/**
 * @param actividadId null para crear; id existente para editar.
 * @param cursoIdInicial curso preseleccionado al crear desde la pantalla de un
 * curso. null = actividad independiente por defecto (el usuario puede cambiar).
 */
class ActividadFormViewModel(
    private val repository: PlannerRepository,
    private val actividadId: Long?,
    cursoIdInicial: Long?
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ActividadFormState(cursoId = cursoIdInicial, cargando = actividadId != null)
    )
    val uiState: StateFlow<ActividadFormState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.getAllCursosConCiclo().collect { cursos ->
                _uiState.update { it.copy(cursosDisponibles = cursos) }
            }
        }
        if (actividadId != null) {
            viewModelScope.launch {
                val actividad = repository.getActividadById(actividadId)
                val tieneUnidades = if (actividad == null) {
                    false
                } else {
                    repository.actividadTieneUnidades(actividad.id)
                }
                _uiState.update { estado ->
                    if (actividad == null) {
                        estado.copy(cargando = false, noEncontrado = true)
                    } else {
                        estado.copy(
                            id = actividad.id,
                            nombre = actividad.nombre,
                            descripcion = actividad.descripcion.orEmpty(),
                            tipo = actividad.tipo,
                            cursoId = actividad.cursoId,
                            fechaLimite = actividad.fechaLimite,
                            horaLimite = actividad.horaLimite,
                            prioridad = actividad.prioridad,
                            esfuerzoEstimado = formatearEsfuerzo(actividad.esfuerzoEstimado),
                            estado = actividad.estado,
                            progreso = actividad.progreso.toString(),
                            tieneUnidades = tieneUnidades,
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

    fun onDescripcionChange(valor: String) {
        _uiState.update { it.copy(descripcion = valor, errores = it.errores.copy(general = null)) }
    }

    fun onTipoChange(tipo: TipoActividad) {
        _uiState.update { it.copy(tipo = tipo, errores = it.errores.copy(general = null)) }
    }

    /** null = sin curso (actividad independiente). */
    fun onCursoChange(cursoId: Long?) {
        _uiState.update { it.copy(cursoId = cursoId, errores = it.errores.copy(general = null)) }
    }

    fun onFechaLimiteChange(fecha: LocalDate) {
        _uiState.update {
            it.copy(
                fechaLimite = fecha,
                errores = it.errores.copy(horaLimite = null, general = null)
            )
        }
    }

    /** Al quitar la fecha límite también se quita la hora (invariante del modelo). */
    fun onLimpiarFechaLimite() {
        _uiState.update {
            it.copy(
                fechaLimite = null,
                horaLimite = null,
                errores = it.errores.copy(horaLimite = null, general = null)
            )
        }
    }

    /** La hora solo se acepta si ya hay una fecha límite elegida. */
    fun onHoraLimiteChange(hora: LocalTime) {
        _uiState.update { estado ->
            if (estado.fechaLimite == null) {
                estado
            } else {
                estado.copy(
                    horaLimite = hora,
                    errores = estado.errores.copy(horaLimite = null, general = null)
                )
            }
        }
    }

    fun onLimpiarHoraLimite() {
        _uiState.update {
            it.copy(
                horaLimite = null,
                errores = it.errores.copy(horaLimite = null, general = null)
            )
        }
    }

    fun onPrioridadChange(prioridad: PrioridadActividad) {
        _uiState.update { it.copy(prioridad = prioridad, errores = it.errores.copy(prioridad = null, general = null)) }
    }

    fun onEsfuerzoChange(valor: String) {
        _uiState.update {
            it.copy(esfuerzoEstimado = valor, errores = it.errores.copy(esfuerzoEstimado = null, general = null))
        }
    }

    fun onEstadoChange(estado: EstadoActividad) {
        _uiState.update { it.copy(estado = estado, errores = it.errores.copy(general = null)) }
    }

    fun onProgresoChange(valor: String) {
        _uiState.update {
            it.copy(
                progreso = valor,
                errores = it.errores.copy(progreso = null, general = null)
            )
        }
    }

    fun guardar() {
        val actual = _uiState.value
        if (actual.guardando || actual.cargando) return

        val errores = validar(
            nombre = actual.nombre,
            prioridad = actual.prioridad,
            esfuerzoTexto = actual.esfuerzoEstimado,
            progresoTexto = actual.progreso,
            tieneUnidades = actual.tieneUnidades,
            fechaLimite = actual.fechaLimite,
            horaLimite = actual.horaLimite
        )
        if (errores.hayErrores) {
            _uiState.update { it.copy(errores = errores) }
            return
        }
        val prioridad = actual.prioridad ?: return
        val progreso = if (actual.tieneUnidades) 0 else actual.progreso.trim().toInt()

        viewModelScope.launch {
            _uiState.update { it.copy(guardando = true) }
            try {
                // La actividad se construye con los valores que el usuario dejó
                // en el formulario: ni la prioridad ni el estado se recalculan.
                val actividad = Actividad(
                    id = actual.id ?: 0L,
                    nombre = actual.nombre,
                    descripcion = actual.descripcion,
                    tipo = actual.tipo,
                    cursoId = actual.cursoId,
                    fechaLimite = actual.fechaLimite,
                    horaLimite = actual.horaLimite,
                    prioridad = prioridad,
                    esfuerzoEstimado = parsearEsfuerzo(actual.esfuerzoEstimado),
                    estado = actual.estado,
                    progreso = progreso
                )
                if (actual.id == null) {
                    repository.insertActividad(actividad)
                } else {
                    repository.updateActividad(actividad)
                }
                _uiState.update { it.copy(guardando = false, guardado = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        guardando = false,
                        errores = it.errores.copy(
                            general = "No se pudo guardar la actividad. Verifica que el curso elegido siga existiendo."
                        )
                    )
                }
            }
        }
    }

    companion object {
        /**
         * Convierte el texto del formulario a número. Devuelve null si está
         * vacío o no es un número finito mayor que 0.
         * Acepta coma decimal ("1,5") además de punto ("1.5").
         */
        fun parsearEsfuerzo(texto: String): Double? {
            val limpio = texto.trim().replace(',', '.')
            if (limpio.isEmpty()) return null
            val valor = limpio.toDoubleOrNull() ?: return null
            return valor.takeIf { it.isFinite() && it > 0.0 }
        }

        /** Formatea un Double para mostrarlo en el campo de texto: 2.0 -> "2", 1.5 -> "1.5". */
        fun formatearEsfuerzo(valor: Double?): String {
            if (valor == null) return ""
            return if (valor % 1.0 == 0.0) valor.toLong().toString() else valor.toString()
        }

        /** Función pura para poder probar la validación sin Android. */
        fun validar(
            nombre: String,
            prioridad: PrioridadActividad?,
            esfuerzoTexto: String,
            progresoTexto: String = "0",
            tieneUnidades: Boolean = false,
            fechaLimite: LocalDate? = null,
            horaLimite: LocalTime? = null
        ): ErroresActividad {
            var errores = ErroresActividad()
            if (nombre.isBlank()) {
                errores = errores.copy(nombre = "El nombre es obligatorio")
            }
            if (prioridad == null) {
                errores = errores.copy(prioridad = "Selecciona una prioridad manualmente")
            }
            if (esfuerzoTexto.isNotBlank() && parsearEsfuerzo(esfuerzoTexto) == null) {
                errores = errores.copy(esfuerzoEstimado = "Debe ser un número mayor que 0 (ej.: 2 o 1.5)")
            }
            if (horaLimite != null && fechaLimite == null) {
                errores = errores.copy(
                    horaLimite = "Indica una fecha límite antes de elegir una hora"
                )
            }
            if (!tieneUnidades) {
                val progreso = progresoTexto.trim().toIntOrNull()
                if (progreso == null || progreso !in 0..100) {
                    errores = errores.copy(progreso = "El progreso debe ser un número entero entre 0 y 100")
                }
            }
            return errores
        }
    }
}
