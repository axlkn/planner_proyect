package com.example.planner.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.planner.data.PesosActividad
import com.example.planner.data.PesosInvalidosException
import com.example.planner.data.PlannerRepository
import com.example.planner.data.ResumenEliminacionActividad
import com.example.planner.data.ResumenEliminacionSubtarea
import com.example.planner.data.TipoUnidadGrupo
import com.example.planner.data.UnidadGrupoInfo
import com.example.planner.data.model.Actividad
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.Sesion
import com.example.planner.data.model.Subtarea
import com.example.planner.data.model.UnidadProgreso
import com.example.planner.data.model.validarPesos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ErroresSubtarea(
    val nombre: String? = null,
    val prioridad: String? = null,
    val peso: String? = null,
    val progreso: String? = null,
    val general: String? = null
) {
    val hayErrores: Boolean
        get() = nombre != null || prioridad != null || peso != null ||
            progreso != null || general != null
}

/**
 * Estado del formulario simple de subtarea (crear y editar comparten campos).
 *
 * - [prioridad] empieza en null a propósito, igual que en Actividad: no hay
 *   valor por defecto, el usuario la elige manualmente.
 * - [estado] empieza en PENDIENTE y solo cambia por acción explícita.
 * - [pesoPorcentual] es texto opcional: vacío = sin peso explícito (modo
 *   equitativo del grupo de la actividad); con valor activa/usa el modo
 *   personalizado, donde todas las unidades deben sumar 100 %.
 * - [progreso] solo se edita manualmente cuando [tieneSesiones] es false; con
 *   sesiones, el repositorio recalcula el progreso automáticamente.
 */
data class FormularioSubtareaState(
    val visible: Boolean = false,
    val id: Long? = null,
    val nombre: String = "",
    val descripcion: String = "",
    val prioridad: PrioridadActividad? = null,
    val estado: EstadoActividad = EstadoActividad.PENDIENTE,
    val pesoPorcentual: String = "",
    val progreso: String = "0",
    val tieneSesiones: Boolean = false,
    val errores: ErroresSubtarea = ErroresSubtarea(),
    val guardando: Boolean = false
) {
    val esEdicion: Boolean get() = id != null
}

data class ActividadDetalleUiState(
    val actividad: Actividad? = null,
    val nombreCurso: String? = null,
    val subtareas: List<Subtarea> = emptyList(),
    val sesionesDeActividad: List<Sesion> = emptyList(),
    val cargando: Boolean = true,
    val noEncontrada: Boolean = false,
    val formulario: FormularioSubtareaState = FormularioSubtareaState(),
    val dialogoPesos: DialogoPesosState? = null,
    val resumenSubtareaAEliminar: ResumenEliminacionSubtarea? = null,
    val resumenActividadAEliminar: ResumenEliminacionActividad? = null,
    val eliminando: Boolean = false,
    val actividadEliminada: Boolean = false,
    val mensajeError: String? = null
)

/**
 * ViewModel de la pantalla de detalle de una actividad.
 *
 * Expone como StateFlow la actividad observada, su lista de subtareas y el
 * estado del formulario/diálogos. Regla clave: el progreso calculado de
 * actividad/subtarea NUNCA modifica su estado; cambiar el estado de una
 * subtarea (o completarlas todas) tampoco modifica el estado de la actividad.
 *
 * Los pesos personalizados se validan en el repositorio. Si una operación
 * (agregar, editar el peso o eliminar una unidad) deja el grupo de la actividad
 * con pesos que no suman 100 %, no se guarda nada: se abre [dialogoPesos] para
 * que el usuario reequilibre manualmente las unidades (o vuelva al reparto
 * equitativo) y confirme la operación completa de una sola vez.
 */
class ActividadDetalleViewModel(
    private val repository: PlannerRepository,
    private val actividadId: Long
) : ViewModel() {

    private val _uiState = MutableStateFlow(ActividadDetalleUiState())
    val uiState: StateFlow<ActividadDetalleUiState> = _uiState.asStateFlow()

    private sealed interface PendientePesos {
        data class GuardarSubtarea(val subtarea: Subtarea, val esNueva: Boolean) : PendientePesos
        data class EliminarSubtarea(val resumen: ResumenEliminacionSubtarea) : PendientePesos
    }

    private var pendientePesos: PendientePesos? = null

    init {
        viewModelScope.launch {
            repository.observarActividad(actividadId).collect { actividad ->
                val nombreCurso = actividad?.cursoId?.let { cursoId ->
                    repository.getCursoById(cursoId)?.nombre
                }
                _uiState.update { estado ->
                    estado.copy(
                        actividad = actividad,
                        nombreCurso = nombreCurso,
                        cargando = false,
                        // Tras confirmar la eliminación la pantalla se cierra;
                        // no debe parpadear el mensaje de "no encontrada".
                        noEncontrada = actividad == null && !estado.actividadEliminada
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.getSubtareasByActividad(actividadId).collect { lista ->
                _uiState.update { it.copy(subtareas = lista) }
            }
        }
        viewModelScope.launch {
            repository.observarSesionesDeActividad(actividadId).collect { lista ->
                _uiState.update { estado ->
                    val formulario = estado.formulario
                    val tieneSesiones = if (formulario.visible && formulario.id != null) {
                        lista.any { it.subtareaId == formulario.id }
                    } else {
                        estado.formulario.tieneSesiones
                    }
                    estado.copy(
                        sesionesDeActividad = lista,
                        formulario = if (formulario.visible && formulario.id != null) {
                            formulario.copy(tieneSesiones = tieneSesiones)
                        } else {
                            formulario
                        }
                    )
                }
            }
        }
    }

    // ---------------------------------------------------------- Formulario

    fun abrirFormularioNueva() {
        _uiState.update {
            it.copy(formulario = FormularioSubtareaState(visible = true, progreso = "0"))
        }
    }

    fun abrirFormularioEdicion(subtarea: Subtarea) {
        val tieneSesiones = _uiState.value.sesionesDeActividad.any { it.subtareaId == subtarea.id }
        _uiState.update {
            it.copy(
                formulario = FormularioSubtareaState(
                    visible = true,
                    id = subtarea.id,
                    nombre = subtarea.nombre,
                    descripcion = subtarea.descripcion.orEmpty(),
                    prioridad = subtarea.prioridad,
                    estado = subtarea.estado,
                    pesoPorcentual = subtarea.pesoPorcentual?.toString().orEmpty(),
                    progreso = subtarea.progreso.toString(),
                    tieneSesiones = tieneSesiones
                )
            )
        }
    }

    fun cerrarFormulario() {
        if (_uiState.value.formulario.guardando) return
        _uiState.update { it.copy(formulario = FormularioSubtareaState()) }
    }

    fun onNombreChange(valor: String) {
        _uiState.update {
            it.copy(
                formulario = it.formulario.copy(
                    nombre = valor,
                    errores = it.formulario.errores.copy(nombre = null, general = null)
                )
            )
        }
    }

    fun onDescripcionChange(valor: String) {
        _uiState.update {
            it.copy(
                formulario = it.formulario.copy(
                    descripcion = valor,
                    errores = it.formulario.errores.copy(general = null)
                )
            )
        }
    }

    fun onPrioridadChange(prioridad: PrioridadActividad) {
        _uiState.update {
            it.copy(
                formulario = it.formulario.copy(
                    prioridad = prioridad,
                    errores = it.formulario.errores.copy(prioridad = null, general = null)
                )
            )
        }
    }

    fun onEstadoChange(estado: EstadoActividad) {
        _uiState.update {
            it.copy(
                formulario = it.formulario.copy(
                    estado = estado,
                    errores = it.formulario.errores.copy(general = null)
                )
            )
        }
    }

    fun onPesoChange(valor: String) {
        _uiState.update {
            it.copy(
                formulario = it.formulario.copy(
                    pesoPorcentual = valor,
                    errores = it.formulario.errores.copy(peso = null, general = null)
                )
            )
        }
    }

    fun onProgresoChange(valor: String) {
        _uiState.update {
            it.copy(
                formulario = it.formulario.copy(
                    progreso = valor,
                    errores = it.formulario.errores.copy(progreso = null, general = null)
                )
            )
        }
    }

    fun guardarSubtarea() {
        val estadoActual = _uiState.value
        val form = estadoActual.formulario
        val actividad = estadoActual.actividad ?: return
        if (form.guardando) return

        val errores = validarSubtarea(
            nombre = form.nombre,
            prioridad = form.prioridad,
            pesoTexto = form.pesoPorcentual,
            progresoTexto = form.progreso,
            tieneSesiones = form.tieneSesiones
        )
        if (errores.hayErrores) {
            _uiState.update { it.copy(formulario = it.formulario.copy(errores = errores)) }
            return
        }
        val prioridad = form.prioridad ?: return
        val peso = form.pesoPorcentual.trim().takeIf { it.isNotEmpty() }?.toInt()
        val progreso = if (form.tieneSesiones) 0 else form.progreso.trim().toInt()
        val esNueva = form.id == null

        val subtarea = Subtarea(
            id = form.id ?: 0L,
            actividadId = actividad.id,
            nombre = form.nombre,
            descripcion = form.descripcion,
            estado = form.estado,
            prioridad = prioridad,
            progreso = progreso,
            pesoPorcentual = peso
        )

        viewModelScope.launch {
            _uiState.update { it.copy(formulario = it.formulario.copy(guardando = true)) }
            try {
                val actuales = repository.obtenerUnidadesActividad(actividad.id)
                val propuestas = construirPropuestasSubtarea(actuales, subtarea, esNueva)
                if (validarPesosUnidades(propuestas) == null) {
                    ejecutarGuardadoSubtarea(subtarea, esNueva, PesosActividad())
                    _uiState.update { it.copy(formulario = FormularioSubtareaState()) }
                } else {
                    val editables = propuestas.map { unidad ->
                        if (unidad.id == 0L) {
                            UnidadPesoEditable(
                                clave = CLAVE_NUEVA,
                                nombre = unidad.nombre,
                                pesoTexto = unidad.pesoPorcentual?.toString().orEmpty()
                            )
                        } else {
                            unidad.aEditable()
                        }
                    }
                    pendientePesos = PendientePesos.GuardarSubtarea(subtarea, esNueva)
                    _uiState.update {
                        it.copy(
                            formulario = it.formulario.copy(guardando = false),
                            dialogoPesos = DialogoPesosState(
                                titulo = "Ajustar pesos personalizados",
                                mensaje = mensajeReequilibrioSubtarea(esNueva),
                                unidades = editables,
                                textoConfirmar = if (esNueva) "Crear subtarea" else "Guardar cambios"
                            )
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        formulario = it.formulario.copy(
                            guardando = false,
                            errores = it.formulario.errores.copy(
                                general = "No se pudo guardar la subtarea. Inténtalo de nuevo."
                            )
                        )
                    )
                }
            }
        }
    }

    private suspend fun ejecutarGuardadoSubtarea(
        subtarea: Subtarea,
        esNueva: Boolean,
        pesosActividad: PesosActividad
    ) {
        if (esNueva) {
            repository.insertSubtareaConPesos(subtarea, pesosActividad)
        } else {
            repository.updateSubtareaConPesos(subtarea, pesosActividad)
        }
    }

    private fun construirPropuestasSubtarea(
        actuales: List<UnidadGrupoInfo>,
        subtarea: Subtarea,
        esNueva: Boolean
    ): List<UnidadGrupoInfo> {
        val editada = UnidadGrupoInfo(
            tipo = TipoUnidadGrupo.SUBTAREA,
            id = if (esNueva) 0L else subtarea.id,
            nombre = subtarea.nombre.trim().ifEmpty { "Nueva subtarea" },
            pesoPorcentual = subtarea.pesoPorcentual
        )
        if (esNueva) return actuales + editada
        val reemplazadas = actuales.map { unidad ->
            if (unidad.tipo == TipoUnidadGrupo.SUBTAREA && unidad.id == subtarea.id) editada else unidad
        }
        return if (reemplazadas.any { it.tipo == TipoUnidadGrupo.SUBTAREA && it.id == subtarea.id }) {
            reemplazadas
        } else {
            reemplazadas + editada
        }
    }

    private fun validarPesosUnidades(unidades: List<UnidadGrupoInfo>): String? =
        validarPesos(unidades.map { UnidadProgreso(it.pesoPorcentual, 0) }).error

    private fun mensajeReequilibrioSubtarea(esNueva: Boolean): String =
        if (esNueva) {
            "Para agregar esta subtarea con pesos personalizados, todas las unidades de la " +
                "actividad (subtareas y sesiones directas) deben tener un peso y sumar 100 %. " +
                "Ajusta los pesos o vuelve al reparto equitativo antes de continuar."
        } else {
            "Los pesos personalizados de la actividad deben sumar 100 %. Ajusta los pesos " +
                "de las unidades o vuelve al reparto equitativo antes de guardar."
        }

    // ----------------------------------------------------- Diálogo de pesos

    fun onDialogoPesosPesoChange(clave: String, texto: String) {
        _uiState.update { estado ->
            val dialogo = estado.dialogoPesos ?: return@update estado
            val unidades = dialogo.unidades.map { unidad ->
                if (unidad.clave == clave) unidad.copy(pesoTexto = texto) else unidad
            }
            estado.copy(dialogoPesos = dialogo.copy(unidades = unidades, error = null))
        }
    }

    fun onDialogoPesosEquitativo() {
        _uiState.update { estado ->
            val dialogo = estado.dialogoPesos ?: return@update estado
            val unidades = dialogo.unidades.map { it.copy(pesoTexto = "") }
            estado.copy(dialogoPesos = dialogo.copy(unidades = unidades, error = null))
        }
    }

    fun cancelarDialogoPesos() {
        val dialogo = _uiState.value.dialogoPesos ?: return
        if (dialogo.procesando) return
        pendientePesos = null
        _uiState.update { it.copy(dialogoPesos = null) }
    }

    fun confirmarDialogoPesos() {
        val estado = _uiState.value
        val dialogo = estado.dialogoPesos ?: return
        val pendiente = pendientePesos ?: return
        if (dialogo.procesando) return

        val validacion = validarPesosDialogo(dialogo.unidades)
        if (!validacion.esValida) {
            _uiState.update {
                it.copy(dialogoPesos = dialogo.copy(error = validacion.error))
            }
            return
        }
        val pesos = validacion.pesos

        when (pendiente) {
            is PendientePesos.GuardarSubtarea -> {
                val clavePropia = if (pendiente.esNueva) {
                    CLAVE_NUEVA
                } else {
                    claveSubtarea(pendiente.subtarea.id)
                }
                val indicePropio = dialogo.unidades.indexOfFirst { it.clave == clavePropia }
                val pesoPropio = if (indicePropio >= 0) {
                    pesos[indicePropio]
                } else {
                    pendiente.subtarea.pesoPorcentual
                }
                val subtarea = pendiente.subtarea.copy(pesoPorcentual = pesoPropio)
                val pesosActividad = construirPesosActividadDesdeDialogo(
                    unidades = dialogo.unidades,
                    pesos = pesos,
                    ignorarSubtareaId = if (pendiente.esNueva) null else pendiente.subtarea.id
                )
                viewModelScope.launch {
                    _uiState.update {
                        it.copy(dialogoPesos = it.dialogoPesos?.copy(procesando = true, error = null))
                    }
                    try {
                        ejecutarGuardadoSubtarea(subtarea, pendiente.esNueva, pesosActividad)
                        pendientePesos = null
                        _uiState.update {
                            it.copy(
                                dialogoPesos = null,
                                formulario = FormularioSubtareaState()
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: PesosInvalidosException) {
                        _uiState.update {
                            it.copy(
                                dialogoPesos = it.dialogoPesos?.copy(
                                    procesando = false,
                                    error = e.message
                                )
                            )
                        }
                    } catch (e: Exception) {
                        pendientePesos = null
                        _uiState.update {
                            it.copy(
                                dialogoPesos = null,
                                formulario = it.formulario.copy(
                                    guardando = false,
                                    errores = it.formulario.errores.copy(
                                        general = "No se pudo guardar la subtarea. Inténtalo de nuevo."
                                    )
                                )
                            )
                        }
                    }
                }
            }

            is PendientePesos.EliminarSubtarea -> {
                val pesosActividad = construirPesosActividadDesdeDialogo(
                    unidades = dialogo.unidades,
                    pesos = pesos
                )
                viewModelScope.launch {
                    _uiState.update {
                        it.copy(dialogoPesos = it.dialogoPesos?.copy(procesando = true, error = null))
                    }
                    try {
                        repository.eliminarSubtareaConPesos(pendiente.resumen.subtarea, pesosActividad)
                        pendientePesos = null
                        _uiState.update {
                            it.copy(
                                dialogoPesos = null,
                                resumenSubtareaAEliminar = null,
                                eliminando = false
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: PesosInvalidosException) {
                        _uiState.update {
                            it.copy(
                                dialogoPesos = it.dialogoPesos?.copy(
                                    procesando = false,
                                    error = e.message
                                )
                            )
                        }
                    } catch (e: Exception) {
                        pendientePesos = null
                        _uiState.update {
                            it.copy(
                                dialogoPesos = null,
                                eliminando = false,
                                mensajeError = "No se pudo eliminar la subtarea. Inténtalo de nuevo."
                            )
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------- Cambio de estado

    /**
     * Cambia el estado de una subtarea de forma explícita. No toca la
     * actividad: aunque todas las subtareas queden COMPLETADA, la actividad
     * conserva su estado actual.
     */
    fun cambiarEstado(subtarea: Subtarea, estado: EstadoActividad) {
        if (subtarea.estado == estado) return
        viewModelScope.launch {
            try {
                repository.cambiarEstadoSubtarea(subtarea.id, estado)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(mensajeError = "No se pudo cambiar el estado de la subtarea.")
                }
            }
        }
    }

    // --------------------------------------------------- Eliminar subtarea

    /** Calcula el resumen (sesiones en cascada) y abre el diálogo; no borra aún. */
    fun pedirEliminacionSubtarea(subtarea: Subtarea) {
        if (_uiState.value.eliminando) return
        viewModelScope.launch {
            try {
                val resumen = repository.obtenerResumenEliminacionSubtarea(subtarea)
                _uiState.update { it.copy(resumenSubtareaAEliminar = resumen) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(mensajeError = "No se pudo preparar la eliminación. Inténtalo de nuevo.")
                }
            }
        }
    }

    fun cancelarEliminacionSubtarea() {
        if (_uiState.value.eliminando) return
        _uiState.update { it.copy(resumenSubtareaAEliminar = null) }
    }

    fun confirmarEliminacionSubtarea() {
        val resumen = _uiState.value.resumenSubtareaAEliminar ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(eliminando = true) }
            try {
                val actuales = repository.obtenerUnidadesActividad(actividadId)
                val restantes = actuales.filterNot {
                    it.tipo == TipoUnidadGrupo.SUBTAREA && it.id == resumen.subtarea.id
                }
                if (validarPesosUnidades(restantes) != null) {
                    pendientePesos = PendientePesos.EliminarSubtarea(resumen)
                    _uiState.update {
                        it.copy(
                            resumenSubtareaAEliminar = null,
                            eliminando = false,
                            dialogoPesos = DialogoPesosState(
                                titulo = "Ajustar pesos personalizados",
                                mensaje = "Para eliminar «${resumen.subtarea.nombre}», las unidades " +
                                    "restantes de la actividad deben tener pesos que sumen 100 %. " +
                                    "Ajusta los pesos o vuelve al reparto equitativo antes de continuar.",
                                unidades = restantes.map { unidad -> unidad.aEditable() },
                                textoConfirmar = "Eliminar y continuar"
                            )
                        )
                    }
                } else {
                    // SQLite borra las sesiones de la subtarea en cascada.
                    repository.eliminarSubtarea(resumen.subtarea)
                    _uiState.update { it.copy(resumenSubtareaAEliminar = null, eliminando = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        resumenSubtareaAEliminar = null,
                        eliminando = false,
                        mensajeError = "No se pudo eliminar la subtarea. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    // --------------------------------------------------- Eliminar actividad

    /** Calcula el resumen (incluye subtareas) y abre el diálogo; no borra aún. */
    fun pedirEliminacionActividad() {
        val actividad = _uiState.value.actividad ?: return
        if (_uiState.value.eliminando) return
        viewModelScope.launch {
            try {
                val resumen = repository.obtenerResumenEliminacionActividad(actividad)
                _uiState.update { it.copy(resumenActividadAEliminar = resumen) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(mensajeError = "No se pudo preparar la eliminación. Inténtalo de nuevo.")
                }
            }
        }
    }

    fun cancelarEliminacionActividad() {
        if (_uiState.value.eliminando) return
        _uiState.update { it.copy(resumenActividadAEliminar = null) }
    }

    fun confirmarEliminacionActividad() {
        val resumen = _uiState.value.resumenActividadAEliminar ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(eliminando = true) }
            try {
                // SQLite borra las subtareas en cascada (FK ON DELETE CASCADE).
                repository.eliminarActividad(resumen.actividad)
                _uiState.update {
                    it.copy(
                        resumenActividadAEliminar = null,
                        eliminando = false,
                        actividadEliminada = true
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        resumenActividadAEliminar = null,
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

    companion object {
        /** Función pura para poder probar la validación sin Android. */
        fun validarSubtarea(
            nombre: String,
            prioridad: PrioridadActividad?,
            pesoTexto: String = "",
            progresoTexto: String = "0",
            tieneSesiones: Boolean = false
        ): ErroresSubtarea {
            var errores = ErroresSubtarea()
            if (nombre.isBlank()) {
                errores = errores.copy(nombre = "El nombre es obligatorio")
            }
            if (prioridad == null) {
                errores = errores.copy(prioridad = "Selecciona una prioridad manualmente")
            }
            val pesoLimpio = pesoTexto.trim()
            if (pesoLimpio.isNotEmpty()) {
                val peso = pesoLimpio.toIntOrNull()
                if (peso == null || peso !in 0..100) {
                    errores = errores.copy(peso = "El peso debe ser un número entero entre 0 y 100")
                }
            }
            if (!tieneSesiones) {
                val progreso = progresoTexto.trim().toIntOrNull()
                if (progreso == null || progreso !in 0..100) {
                    errores = errores.copy(progreso = "El progreso debe ser un número entero entre 0 y 100")
                }
            }
            return errores
        }
    }
}
