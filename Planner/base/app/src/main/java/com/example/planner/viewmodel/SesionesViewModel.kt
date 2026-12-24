package com.example.planner.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.planner.data.PesosActividad
import com.example.planner.data.PesosInvalidosException
import com.example.planner.data.PlannerRepository
import com.example.planner.data.SesionSuperpuestaException
import com.example.planner.data.TipoUnidadGrupo
import com.example.planner.data.UnidadGrupoInfo
import com.example.planner.data.model.Actividad
import com.example.planner.data.model.ActividadConCurso
import com.example.planner.data.model.BloqueDeClaseCalendario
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
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

data class ErroresSesion(
    val asociacion: String? = null,
    val fechaHora: String? = null,
    val duracion: String? = null,
    val peso: String? = null,
    val superposicion: String? = null,
    val general: String? = null
) {
    val hayErrores: Boolean
        get() = asociacion != null || fechaHora != null || duracion != null ||
            peso != null || superposicion != null || general != null
}

/**
 * Resultado puro de validar el formulario de sesión, para probarlo sin Android.
 * [fechaHoraProgramada] queda null si el formulario está vacío (sesión no
 * programada); [duracionPlanificadaMinutos] queda null si no se indicó duración.
 */
data class ValidacionSesion(
    val errores: ErroresSesion = ErroresSesion(),
    val fechaHoraProgramada: LocalDateTime? = null,
    val duracionPlanificadaMinutos: Int? = null
)

/**
 * Aviso no bloqueante de una sesión programada que coincide en horario con
 * bloques de clase vigentes (Regla 2). Mientras existe en el estado, la sesión
 * ya fue validada (incluida la superposición bloqueante con otras sesiones)
 * pero todavía NO se ha guardado.
 */
data class ConflictoBloquesSesion(
    val sesion: Sesion,
    val conflictos: List<BloqueDeClaseCalendario>
)

/**
 * Estado del formulario de sesión (crear y editar comparten campos).
 *
 * - En el detalle de una actividad la actividad está fijada por la pantalla y
 *   la asociación se modela con [subtareaId]: null = sesión de la actividad
 *   completa; id = sesión de esa subtarea.
 * - En el formulario abierto desde el calendario la actividad no está fijada:
 *   [actividadSeleccionadaId] guarda la actividad elegida y [subtareaId] su
 *   subtarea opcional. Así nunca se envían ambas FK a la vez.
 * - [fechaProgramada] y [horaProgramada] son opcionales; si se usan, deben ir
 *   juntas para formar una fecha-hora completa.
 * - [duracionMinutos] es texto libre que se valida como entero > 0.
 * - [pesoPorcentual] es texto opcional: vacío = sin peso explícito (grupo en
 *   modo equitativo); con valor, el grupo pasa a modo personalizado y todas
 *   sus unidades deben tener peso y sumar 100 %.
 */
data class FormularioSesionState(
    val visible: Boolean = false,
    val id: Long? = null,
    val subtareaId: Long? = null,
    val actividadSeleccionadaId: Long? = null,
    val fechaProgramada: LocalDate? = null,
    val horaProgramada: String = "",
    val duracionMinutos: String = "",
    val pesoPorcentual: String = "",
    val errores: ErroresSesion = ErroresSesion(),
    val guardando: Boolean = false
) {
    val esEdicion: Boolean get() = id != null
}

/**
 * Diálogo de pausa: es el único momento en que se puede declarar/actualizar
 * el progreso de la sesión. El campo se valida como entero 0..100 o vacío (null).
 */
data class PausaPendienteState(
    val sesion: Sesion,
    val progreso: String = "",
    val error: String? = null,
    val guardando: Boolean = false
)

data class SesionesUiState(
    val sesiones: List<Sesion> = emptyList(),
    val subtareas: List<Subtarea> = emptyList(),
    /** Solo se usa en el formulario global abierto desde el calendario. */
    val actividades: List<ActividadConCurso> = emptyList(),
    val cargando: Boolean = true,
    val formulario: FormularioSesionState = FormularioSesionState(),
    val conflictoBloques: ConflictoBloquesSesion? = null,
    val dialogoPesos: DialogoPesosState? = null,
    val pausaPendiente: PausaPendienteState? = null,
    val sesionAEliminar: Sesion? = null,
    val eliminando: Boolean = false,
    val sesionGuardada: Boolean = false,
    /** Mensaje cálido tras confirmar que sigue trabajando (RN-PLA-21). */
    val mensajeAviso: String? = null,
    val mensajeError: String? = null
)

/**
 * ViewModel de las sesiones de una actividad (incluye las de sus subtareas).
 *
 * También se reutiliza, con [actividadId] = null, como formulario de creación
 * abierto desde el espacio libre del calendario: en ese modo no observa las
 * sesiones de una actividad concreta, sino todas las actividades y subtareas
 * para que el usuario elija la asociación. La validación y el guardado siguen
 * pasando por el mismo [PlannerRepository] (XOR + superposición + pesos).
 *
 * Expone el estado como StateFlow y separa cada acción manual en su propia
 * función: [iniciarSesion], [pedirPausa]/[confirmarPausa], [reanudarSesion] y
 * [finalizarSesion]. Los cambios manuales de estado los dispara el usuario y
 * la única transición automática por tiempo (PENDIENTE -> INCOMPLETA a las 2 h
 * de la hora programada, RN-PLA-17) la aplica WorkManager en segundo plano a
 * través del repositorio; el Flow de sesiones hace que la UI se actualice sola.
 * [reloj] se inyecta para que las pruebas puedan fijar el momento exacto de
 * inicio/pausa/fin.
 *
 * Pesos: si agregar, editar o eliminar una sesión deja su grupo (sesiones de
 * una subtarea, o subtareas + sesiones directas de una actividad) con pesos
 * personalizados que no suman 100 %, no se guarda nada y se abre
 * [SesionesUiState.dialogoPesos] para reequilibrar el grupo en una sola
 * operación atómica. Nunca se redistribuyen pesos automáticamente.
 */
class SesionesViewModel(
    private val repository: PlannerRepository,
    private val actividadId: Long?,
    private val fechaHoraInicial: LocalDateTime? = null,
    private val reloj: () -> LocalDateTime = { LocalDateTime.now() }
) : ViewModel() {

    private val esFormularioGlobal: Boolean = actividadId == null

    private val _uiState = MutableStateFlow(SesionesUiState())
    val uiState: StateFlow<SesionesUiState> = _uiState.asStateFlow()

    private sealed interface GrupoSesion {
        data class DeSubtarea(val subtareaId: Long) : GrupoSesion
        data class DeActividad(val actividadId: Long) : GrupoSesion
    }

    private data class PendienteGuardadoSesion(
        val sesion: Sesion,
        val existente: Sesion?,
        val esNueva: Boolean,
        val pesosActividad: PesosActividad = PesosActividad(),
        val pesosSubtarea: Map<Long, Int?> = emptyMap()
    )

    private data class ContextoDialogoPesos(
        val tipo: TipoDialogo,
        val grupo: GrupoSesion,
        val esGrupoOrigen: Boolean = false
    )

    private enum class TipoDialogo { GUARDAR, ELIMINAR }

    private var pendienteGuardado: PendienteGuardadoSesion? = null
    private var sesionPendienteAvisoBloques: PendienteGuardadoSesion? = null
    private var contextoDialogo: ContextoDialogoPesos? = null
    private var sesionPendienteEliminar: Sesion? = null

    init {
        if (actividadId != null) {
            viewModelScope.launch {
                repository.observarSesionesDeActividad(actividadId).collect { lista ->
                    _uiState.update { it.copy(sesiones = lista, cargando = false) }
                }
            }
            viewModelScope.launch {
                repository.getSubtareasByActividad(actividadId).collect { lista ->
                    _uiState.update { it.copy(subtareas = lista) }
                }
            }
        } else {
            viewModelScope.launch {
                repository.getAllActividadesConCurso().collect { lista ->
                    _uiState.update { it.copy(actividades = lista, cargando = false) }
                }
            }
            viewModelScope.launch {
                repository.observarTodasLasSubtareas().collect { lista ->
                    _uiState.update { it.copy(subtareas = lista) }
                }
            }
        }
        if (esFormularioGlobal) {
            // El formulario global (calendario) siempre se abre al entrar.
            abrirFormularioNueva(fechaHoraInicial = fechaHoraInicial)
        } else if (fechaHoraInicial != null) {
            abrirFormularioNueva(fechaHoraInicial = fechaHoraInicial)
        }
    }

    // ------------------------------------------------------------- Formulario

    fun abrirFormularioNueva(
        subtareaId: Long? = null,
        fechaHoraInicial: LocalDateTime? = null,
        actividadSeleccionadaId: Long? = null
    ) {
        sesionPendienteAvisoBloques = null
        _uiState.update {
            it.copy(
                conflictoBloques = null,
                formulario = FormularioSesionState(
                    visible = true,
                    subtareaId = subtareaId,
                    actividadSeleccionadaId = actividadSeleccionadaId
                        ?: if (!esFormularioGlobal) actividadId else null,
                    fechaProgramada = fechaHoraInicial?.toLocalDate(),
                    horaProgramada = fechaHoraInicial?.toLocalTime()?.format(FORMATO_HORA).orEmpty()
                ),
                sesionGuardada = false
            )
        }
    }

    fun abrirFormularioEdicion(sesion: Sesion) {
        val fechaHora = sesion.fechaHoraProgramada
        sesionPendienteAvisoBloques = null
        _uiState.update {
            it.copy(
                conflictoBloques = null,
                formulario = FormularioSesionState(
                    visible = true,
                    id = sesion.id,
                    subtareaId = sesion.subtareaId,
                    actividadSeleccionadaId = sesion.actividadId ?: actividadId,
                    fechaProgramada = fechaHora?.toLocalDate(),
                    horaProgramada = fechaHora?.toLocalTime()?.format(FORMATO_HORA).orEmpty(),
                    duracionMinutos = sesion.duracionPlanificadaMinutos?.toString().orEmpty(),
                    pesoPorcentual = sesion.pesoPorcentual?.toString().orEmpty()
                ),
                sesionGuardada = false
            )
        }
    }

    fun cerrarFormulario() {
        if (_uiState.value.formulario.guardando) return
        sesionPendienteAvisoBloques = null
        _uiState.update { it.copy(formulario = FormularioSesionState(), conflictoBloques = null) }
    }

    /** Cambia la actividad en el formulario global; limpia la subtarea anterior. */
    fun onActividadChange(nuevaActividadId: Long?) {
        _uiState.update {
            it.copy(
                formulario = it.formulario.copy(
                    actividadSeleccionadaId = nuevaActividadId,
                    subtareaId = null,
                    errores = it.formulario.errores.copy(asociacion = null, general = null)
                )
            )
        }
    }

    fun onSubtareaChange(subtareaId: Long?) {
        _uiState.update {
            it.copy(
                formulario = it.formulario.copy(
                    subtareaId = subtareaId,
                    errores = it.formulario.errores.copy(asociacion = null, general = null)
                )
            )
        }
    }

    fun onFechaChange(fecha: LocalDate) {
        _uiState.update {
            it.copy(
                formulario = it.formulario.copy(
                    fechaProgramada = fecha,
                    errores = it.formulario.errores.copy(fechaHora = null, superposicion = null, general = null)
                )
            )
        }
    }

    fun onHoraChange(valor: String) {
        _uiState.update {
            it.copy(
                formulario = it.formulario.copy(
                    horaProgramada = valor,
                    errores = it.formulario.errores.copy(fechaHora = null, superposicion = null, general = null)
                )
            )
        }
    }

    fun onLimpiarFechaHora() {
        _uiState.update {
            it.copy(
                formulario = it.formulario.copy(
                    fechaProgramada = null,
                    horaProgramada = "",
                    errores = it.formulario.errores.copy(fechaHora = null, superposicion = null, general = null)
                )
            )
        }
    }

    fun onDuracionChange(valor: String) {
        _uiState.update {
            it.copy(
                formulario = it.formulario.copy(
                    duracionMinutos = valor,
                    errores = it.formulario.errores.copy(duracion = null, superposicion = null, general = null)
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

    fun guardarSesion() {
        val actual = _uiState.value
        val form = actual.formulario
        if (form.guardando || actual.dialogoPesos != null || actual.conflictoBloques != null) return

        val actividadEfectiva = if (esFormularioGlobal) form.actividadSeleccionadaId else actividadId
        val subtareasDeActividad = if (actividadEfectiva == null) {
            emptyList()
        } else {
            actual.subtareas.filter { it.actividadId == actividadEfectiva }
        }
        val validacion = validarFormulario(
            subtareaId = form.subtareaId,
            subtareas = subtareasDeActividad,
            fecha = form.fechaProgramada,
            horaTexto = form.horaProgramada,
            duracionTexto = form.duracionMinutos,
            actividadSeleccionadaId = actividadEfectiva,
            actividades = if (esFormularioGlobal) actual.actividades.map { it.actividad } else null,
            pesoTexto = form.pesoPorcentual
        )
        if (validacion.errores.hayErrores) {
            _uiState.update { it.copy(formulario = it.formulario.copy(errores = validacion.errores)) }
            return
        }
        val actividadParaGuardar = actividadEfectiva ?: return
        val peso = form.pesoPorcentual.trim().takeIf { it.isNotEmpty() }?.toInt()

        viewModelScope.launch {
            _uiState.update { it.copy(formulario = it.formulario.copy(guardando = true)) }
            try {
                val existente = form.id?.let { repository.getSesionById(it) }
                val candidata = Sesion(
                    id = form.id ?: 0L,
                    actividadId = if (form.subtareaId == null) actividadParaGuardar else null,
                    subtareaId = form.subtareaId,
                    fechaHoraProgramada = validacion.fechaHoraProgramada,
                    duracionPlanificadaMinutos = validacion.duracionPlanificadaMinutos,
                    pesoPorcentual = peso
                )
                val pendiente = PendienteGuardadoSesion(
                    sesion = candidata,
                    existente = existente,
                    esNueva = form.id == null
                )
                // La superposición sesión-sesión sigue siendo bloqueante y se
                // comprueba ANTES de cualquier aviso no bloqueante.
                repository.validarSesionSinSuperposicion(candidata)
                val fechaHora = candidata.fechaHoraProgramada
                val conflictosBloques = if (fechaHora != null) {
                    repository.buscarBloquesEnConflictoConSesion(
                        fechaHoraProgramada = fechaHora,
                        duracionMinutos = candidata.duracionPlanificadaMinutos
                    )
                } else {
                    emptyList()
                }
                if (conflictosBloques.isNotEmpty()) {
                    sesionPendienteAvisoBloques = pendiente
                    _uiState.update {
                        it.copy(
                            formulario = it.formulario.copy(guardando = false),
                            conflictoBloques = ConflictoBloquesSesion(
                                sesion = candidata,
                                conflictos = conflictosBloques
                            )
                        )
                    }
                } else {
                    continuarGuardadoSesion(pendiente)
                }
            } catch (e: SesionSuperpuestaException) {
                _uiState.update {
                    it.copy(
                        formulario = it.formulario.copy(
                            guardando = false,
                            errores = it.formulario.errores.copy(
                                superposicion = "Se superpone con otra sesión existente en ese horario. " +
                                    "Elige otro horario o ajusta la duración."
                            )
                        )
                    )
                }
            } catch (e: PesosInvalidosException) {
                _uiState.update {
                    it.copy(
                        formulario = it.formulario.copy(
                            guardando = false,
                            errores = it.formulario.errores.copy(general = e.message)
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        formulario = it.formulario.copy(
                            guardando = false,
                            errores = it.formulario.errores.copy(
                                general = "No se pudo guardar la sesión. Inténtalo de nuevo."
                            )
                        )
                    )
                }
            }
        }
    }

    /** Persiste la sesión tras aceptar el aviso de coincidencia con bloques de clase. */
    fun confirmarGuardadoConBloques() {
        val estado = _uiState.value
        if (estado.formulario.guardando) return
        if (estado.conflictoBloques == null) return
        val pendiente = sesionPendienteAvisoBloques ?: return
        sesionPendienteAvisoBloques = null
        _uiState.update {
            it.copy(
                conflictoBloques = null,
                formulario = it.formulario.copy(guardando = true, errores = it.formulario.errores.copy(general = null))
            )
        }
        viewModelScope.launch {
            try {
                continuarGuardadoSesion(pendiente)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        formulario = it.formulario.copy(
                            guardando = false,
                            errores = it.formulario.errores.copy(
                                general = "No se pudo guardar la sesión. Inténtalo de nuevo."
                            )
                        )
                    )
                }
            }
        }
    }

    /** Descarta el aviso sin guardar; el formulario sigue abierto para ajustarlo. */
    fun cancelarGuardadoConBloques() {
        if (_uiState.value.formulario.guardando) return
        sesionPendienteAvisoBloques = null
        _uiState.update { it.copy(conflictoBloques = null) }
    }

    private suspend fun continuarGuardadoSesion(inicial: PendienteGuardadoSesion) {
        var pendiente = inicial

        // 1) Si se edita y cambia la asociación, primero se valida el grupo de
        // origen sin la sesión que se muda. Nunca se reequilibra solo.
        val existente = pendiente.existente
        if (existente != null && cambioDeAsociacion(existente, pendiente.sesion)) {
            val grupoOrigen = grupoDeSesion(existente) ?: return
            val unidadesOrigen = unidadesDeGrupo(grupoOrigen)
            val restantes = aplicarAjustes(unidadesOrigen, pendiente).filterNot { unidad ->
                esSesionDeUnidad(unidad, existente.id)
            }
            if (validarPesosUnidades(restantes) != null) {
                pendienteGuardado = pendiente
                mostrarDialogoPesos(
                    contexto = ContextoDialogoPesos(
                        tipo = TipoDialogo.GUARDAR,
                        grupo = grupoOrigen,
                        esGrupoOrigen = true
                    ),
                    unidades = restantes,
                    mensaje = "Al mover esta sesión, las unidades que quedan en su grupo de origen " +
                        "deben tener pesos que sumen 100 %. Ajusta los pesos o vuelve al reparto " +
                        "equitativo antes de continuar."
                )
                return
            }
        }

        // 2) Se valida el grupo de destino con la sesión nueva/editada incluida.
        val grupoDestino = grupoDeSesion(pendiente.sesion) ?: return
        val unidadesDestino = aplicarAjustes(unidadesDeGrupo(grupoDestino), pendiente)
        val propuestasDestino = construirPropuestasSesion(
            actuales = unidadesDestino,
            sesion = pendiente.sesion,
            esNueva = pendiente.esNueva,
            grupo = grupoDestino
        )
        if (validarPesosUnidades(propuestasDestino) != null) {
            pendienteGuardado = pendiente
            mostrarDialogoPesos(
                contexto = ContextoDialogoPesos(
                    tipo = TipoDialogo.GUARDAR,
                    grupo = grupoDestino,
                    esGrupoOrigen = false
                ),
                unidades = propuestasDestino,
                mensaje = if (pendiente.esNueva) {
                    "Para agregar esta sesión con pesos personalizados, todas las unidades del " +
                        "grupo deben tener un peso y sumar 100 %. Ajusta los pesos o vuelve al " +
                        "reparto equitativo antes de continuar."
                } else {
                    "Los pesos personalizados del grupo deben sumar 100 %. Ajusta los pesos de " +
                        "las unidades o vuelve al reparto equitativo antes de guardar."
                }
            )
            return
        }

        // 3) Validación de superposición y guardado real.
        try {
            if (pendiente.esNueva) {
                repository.insertSesionConPesos(
                    pendiente.sesion,
                    pendiente.pesosActividad,
                    pendiente.pesosSubtarea
                )
            } else {
                repository.updateSesionConPesos(
                    pendiente.sesion,
                    pendiente.pesosActividad,
                    pendiente.pesosSubtarea
                )
            }
            pendienteGuardado = null
            contextoDialogo = null
            _uiState.update {
                it.copy(
                    formulario = FormularioSesionState(),
                    dialogoPesos = null,
                    sesionGuardada = true
                )
            }
        } catch (e: SesionSuperpuestaException) {
            pendienteGuardado = null
            contextoDialogo = null
            _uiState.update {
                it.copy(
                    dialogoPesos = null,
                    formulario = it.formulario.copy(
                        guardando = false,
                        errores = it.formulario.errores.copy(
                            superposicion = "Se superpone con otra sesión existente en ese horario. " +
                                "Elige otro horario o ajusta la duración."
                        )
                    )
                )
            }
        } catch (e: PesosInvalidosException) {
            _uiState.update { estado ->
                val mensaje = e.message ?: "Los pesos del grupo no son válidos"
                if (estado.dialogoPesos != null) {
                    estado.copy(
                        formulario = estado.formulario.copy(guardando = false),
                        dialogoPesos = estado.dialogoPesos.copy(
                            procesando = false,
                            error = mensaje
                        )
                    )
                } else {
                    estado.copy(
                        formulario = estado.formulario.copy(
                            guardando = false,
                            errores = estado.formulario.errores.copy(general = mensaje)
                        )
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            pendienteGuardado = null
            contextoDialogo = null
            _uiState.update {
                it.copy(
                    dialogoPesos = null,
                    formulario = it.formulario.copy(
                        guardando = false,
                        errores = it.formulario.errores.copy(
                            general = "No se pudo guardar la sesión. Inténtalo de nuevo."
                        )
                    )
                )
            }
        }
    }

    private fun mostrarDialogoPesos(
        contexto: ContextoDialogoPesos,
        unidades: List<UnidadGrupoInfo>,
        mensaje: String
    ) {
        val editables = unidades.map { unidad ->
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
        contextoDialogo = contexto
        _uiState.update {
            it.copy(
                formulario = it.formulario.copy(guardando = false),
                dialogoPesos = DialogoPesosState(
                    titulo = "Ajustar pesos personalizados",
                    mensaje = mensaje,
                    unidades = editables,
                    textoConfirmar = if (contexto.tipo == TipoDialogo.ELIMINAR) {
                        "Eliminar y continuar"
                    } else {
                        "Guardar y continuar"
                    }
                )
            )
        }
    }

    private fun cambioDeAsociacion(anterior: Sesion, nueva: Sesion): Boolean =
        anterior.actividadId != nueva.actividadId || anterior.subtareaId != nueva.subtareaId

    private fun grupoDeSesion(sesion: Sesion): GrupoSesion? = when {
        sesion.subtareaId != null -> GrupoSesion.DeSubtarea(sesion.subtareaId)
        sesion.actividadId != null -> GrupoSesion.DeActividad(sesion.actividadId)
        else -> null
    }

    private suspend fun unidadesDeGrupo(grupo: GrupoSesion): List<UnidadGrupoInfo> = when (grupo) {
        is GrupoSesion.DeSubtarea -> repository.obtenerUnidadesSubtarea(grupo.subtareaId)
        is GrupoSesion.DeActividad -> repository.obtenerUnidadesActividad(grupo.actividadId)
    }

    private fun aplicarAjustes(
        unidades: List<UnidadGrupoInfo>,
        pendiente: PendienteGuardadoSesion
    ): List<UnidadGrupoInfo> = unidades.map { unidad ->
        when (unidad.tipo) {
            TipoUnidadGrupo.SUBTAREA -> {
                if (pendiente.pesosActividad.porSubtarea.containsKey(unidad.id)) {
                    unidad.copy(pesoPorcentual = pendiente.pesosActividad.porSubtarea[unidad.id])
                } else unidad
            }
            TipoUnidadGrupo.SESION_DIRECTA -> {
                if (pendiente.pesosActividad.porSesion.containsKey(unidad.id)) {
                    unidad.copy(pesoPorcentual = pendiente.pesosActividad.porSesion[unidad.id])
                } else unidad
            }
            TipoUnidadGrupo.SESION_SUBTAREA -> {
                if (pendiente.pesosSubtarea.containsKey(unidad.id)) {
                    unidad.copy(pesoPorcentual = pendiente.pesosSubtarea[unidad.id])
                } else unidad
            }
        }
    }

    private fun esSesionDeUnidad(unidad: UnidadGrupoInfo, sesionId: Long): Boolean =
        unidad.id == sesionId &&
            (unidad.tipo == TipoUnidadGrupo.SESION_DIRECTA || unidad.tipo == TipoUnidadGrupo.SESION_SUBTAREA)

    private fun construirPropuestasSesion(
        actuales: List<UnidadGrupoInfo>,
        sesion: Sesion,
        esNueva: Boolean,
        grupo: GrupoSesion
    ): List<UnidadGrupoInfo> {
        val tipo = if (grupo is GrupoSesion.DeSubtarea) {
            TipoUnidadGrupo.SESION_SUBTAREA
        } else {
            TipoUnidadGrupo.SESION_DIRECTA
        }
        if (esNueva) {
            return actuales + UnidadGrupoInfo(
                tipo = tipo,
                id = 0L,
                nombre = "Nueva sesión",
                pesoPorcentual = sesion.pesoPorcentual
            )
        }
        var encontrada = false
        val reemplazadas = actuales.map { unidad ->
            if (unidad.tipo == tipo && unidad.id == sesion.id) {
                encontrada = true
                unidad.copy(nombre = unidad.nombre, pesoPorcentual = sesion.pesoPorcentual)
            } else {
                unidad
            }
        }
        return if (encontrada) {
            reemplazadas
        } else {
            reemplazadas + UnidadGrupoInfo(
                tipo = tipo,
                id = sesion.id,
                nombre = "Sesión #${sesion.id}",
                pesoPorcentual = sesion.pesoPorcentual
            )
        }
    }

    private fun validarPesosUnidades(unidades: List<UnidadGrupoInfo>): String? =
        validarPesos(unidades.map { UnidadProgreso(it.pesoPorcentual, 0) }).error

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
        pendienteGuardado = null
        sesionPendienteEliminar = null
        contextoDialogo = null
        _uiState.update { it.copy(dialogoPesos = null) }
    }

    fun confirmarDialogoPesos() {
        val estado = _uiState.value
        val dialogo = estado.dialogoPesos ?: return
        val contexto = contextoDialogo ?: return
        if (dialogo.procesando) return

        val validacion = validarPesosDialogo(dialogo.unidades)
        if (!validacion.esValida) {
            _uiState.update {
                it.copy(dialogoPesos = dialogo.copy(error = validacion.error))
            }
            return
        }
        val pesos = validacion.pesos

        when (contexto.tipo) {
            TipoDialogo.GUARDAR -> {
                val pendiente = pendienteGuardado ?: return
                var actualizado = pendiente
                if (!contexto.esGrupoOrigen) {
                    val clavePropia = if (pendiente.esNueva) {
                        CLAVE_NUEVA
                    } else {
                        claveSesion(pendiente.sesion.id)
                    }
                    val indicePropio = dialogo.unidades.indexOfFirst { it.clave == clavePropia }
                    val pesoPropio = if (indicePropio >= 0) {
                        pesos[indicePropio]
                    } else {
                        pendiente.sesion.pesoPorcentual
                    }
                    actualizado = actualizado.copy(
                        sesion = pendiente.sesion.copy(pesoPorcentual = pesoPropio)
                    )
                }
                val ignorarId = if (!contexto.esGrupoOrigen && !pendiente.esNueva) {
                    pendiente.sesion.id
                } else {
                    null
                }
                actualizado = when (val grupo = contexto.grupo) {
                    is GrupoSesion.DeSubtarea -> actualizado.copy(
                        pesosSubtarea = actualizado.pesosSubtarea +
                            construirPesosSubtareaDesdeDialogo(
                                unidades = dialogo.unidades,
                                pesos = pesos,
                                ignorarSesionId = ignorarId
                            )
                    )
                    is GrupoSesion.DeActividad -> {
                        val nuevos = construirPesosActividadDesdeDialogo(
                            unidades = dialogo.unidades,
                            pesos = pesos,
                            ignorarSesionId = ignorarId
                        )
                        actualizado.copy(
                            pesosActividad = PesosActividad(
                                porSesion = actualizado.pesosActividad.porSesion + nuevos.porSesion,
                                porSubtarea = actualizado.pesosActividad.porSubtarea + nuevos.porSubtarea
                            )
                        )
                    }
                }
                pendienteGuardado = actualizado
                viewModelScope.launch {
                    _uiState.update {
                        it.copy(
                            dialogoPesos = it.dialogoPesos?.copy(procesando = true, error = null),
                            formulario = it.formulario.copy(guardando = true)
                        )
                    }
                    try {
                        continuarGuardadoSesion(actualizado)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        pendienteGuardado = null
                        contextoDialogo = null
                        _uiState.update {
                            it.copy(
                                dialogoPesos = null,
                                formulario = it.formulario.copy(
                                    guardando = false,
                                    errores = it.formulario.errores.copy(
                                        general = "No se pudo guardar la sesión. Inténtalo de nuevo."
                                    )
                                )
                            )
                        }
                    }
                }
            }

            TipoDialogo.ELIMINAR -> {
                val sesion = sesionPendienteEliminar ?: return
                val pesosActividad = if (contexto.grupo is GrupoSesion.DeActividad) {
                    construirPesosActividadDesdeDialogo(dialogo.unidades, pesos)
                } else {
                    PesosActividad()
                }
                val pesosSubtarea = if (contexto.grupo is GrupoSesion.DeSubtarea) {
                    construirPesosSubtareaDesdeDialogo(dialogo.unidades, pesos)
                } else {
                    emptyMap()
                }
                viewModelScope.launch {
                    _uiState.update {
                        it.copy(dialogoPesos = it.dialogoPesos?.copy(procesando = true, error = null))
                    }
                    try {
                        repository.eliminarSesionConPesos(sesion, pesosActividad, pesosSubtarea)
                        sesionPendienteEliminar = null
                        contextoDialogo = null
                        _uiState.update {
                            it.copy(
                                dialogoPesos = null,
                                sesionAEliminar = null,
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
                        sesionPendienteEliminar = null
                        contextoDialogo = null
                        _uiState.update {
                            it.copy(
                                dialogoPesos = null,
                                eliminando = false,
                                mensajeError = "No se pudo eliminar la sesión. Inténtalo de nuevo."
                            )
                        }
                    }
                }
            }
        }
    }

    // --------------------------------------------------- Acciones manuales

    /** Iniciar: registra hora real, calcula fin esperado y pasa a EN_MARCHA. */
    fun iniciarSesion(sesion: Sesion) {
        ejecutarAccion("No se pudo iniciar la sesión.") {
            repository.iniciarSesion(sesion.id, reloj())
        }
    }

    /** Pausar: primero se pide el progreso (%) en un diálogo y se guarda en `progreso`. */
    fun pedirPausa(sesion: Sesion) {
        if (_uiState.value.pausaPendiente != null) return
        _uiState.update {
            it.copy(
                pausaPendiente = PausaPendienteState(
                    sesion = sesion,
                    // El campo arranca vacío: vacío conserva el progreso actual y
                    // evita que al teclear se concatene con el valor anterior.
                    progreso = ""
                )
            )
        }
    }

    fun onProgresoPausaChange(valor: String) {
        _uiState.update { estado ->
            val pendiente = estado.pausaPendiente ?: return@update estado
            estado.copy(pausaPendiente = pendiente.copy(progreso = valor, error = null))
        }
    }

    fun cancelarPausa() {
        val pendiente = _uiState.value.pausaPendiente ?: return
        if (pendiente.guardando) return
        _uiState.update { it.copy(pausaPendiente = null) }
    }

    fun confirmarPausa() {
        val pendiente = _uiState.value.pausaPendiente ?: return
        if (pendiente.guardando) return
        val texto = pendiente.progreso.trim()
        val progreso = if (texto.isEmpty()) null else texto.toIntOrNull()
        if (texto.isNotEmpty() && (progreso == null || progreso !in 0..100)) {
            _uiState.update {
                it.copy(
                    pausaPendiente = pendiente.copy(
                        error = "El progreso debe ser un número entero entre 0 y 100"
                    )
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(pausaPendiente = (it.pausaPendiente ?: pendiente).copy(guardando = true))
            }
            try {
                repository.pausarSesion(pendiente.sesion.id, progreso, reloj())
                _uiState.update { it.copy(pausaPendiente = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        pausaPendiente = null,
                        mensajeError = "No se pudo pausar la sesión."
                    )
                }
            }
        }
    }

    fun reanudarSesion(sesion: Sesion) {
        ejecutarAccion("No se pudo reanudar la sesión.") {
            repository.reanudarSesion(sesion.id, reloj())
        }
    }

    fun finalizarSesion(sesion: Sesion) {
        ejecutarAccion("No se pudo finalizar la sesión.") {
            repository.finalizarSesion(sesion.id, reloj())
        }
    }

    /**
     * RN-PLA-21: el usuario confirma en la app que sigue trabajando tras el
     * aviso de fin de sesión. Limpia el aviso y cancela la transición a
     * INCOMPLETA en el repositorio; conserva EN_MARCHA y la misma
     * horaFinEsperada (no la recalcula) y muestra una motivación breve con
     * recordatorio de descanso.
     */
    fun confirmarContinuarSesion(sesion: Sesion) {
        viewModelScope.launch {
            try {
                val confirmada = repository.confirmarContinuarSesion(sesion.id)
                if (confirmada) {
                    _uiState.update { it.copy(mensajeAviso = MENSAJE_MOTIVACION_DESCANSO) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(mensajeError = "No se pudo confirmar la sesión.") }
            }
        }
    }

    fun consumirMensajeAviso() {
        _uiState.update { it.copy(mensajeAviso = null) }
    }

    // ----------------------------------------------------- Eliminar sesión

    fun pedirEliminacionSesion(sesion: Sesion) {
        if (_uiState.value.eliminando) return
        _uiState.update { it.copy(sesionAEliminar = sesion) }
    }

    fun cancelarEliminacionSesion() {
        if (_uiState.value.eliminando) return
        _uiState.update { it.copy(sesionAEliminar = null) }
    }

    fun confirmarEliminacionSesion() {
        val sesion = _uiState.value.sesionAEliminar ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(eliminando = true) }
            try {
                val grupo = grupoDeSesion(sesion)
                val restantes = if (grupo != null) {
                    unidadesDeGrupo(grupo).filterNot { unidad ->
                        esSesionDeUnidad(unidad, sesion.id)
                    }
                } else {
                    emptyList()
                }
                if (grupo != null && validarPesosUnidades(restantes) != null) {
                    sesionPendienteEliminar = sesion
                    _uiState.update {
                        it.copy(
                            sesionAEliminar = null,
                            eliminando = false
                        )
                    }
                    mostrarDialogoPesos(
                        contexto = ContextoDialogoPesos(tipo = TipoDialogo.ELIMINAR, grupo = grupo),
                        unidades = restantes,
                        mensaje = "Para eliminar esta sesión, las unidades restantes de su grupo " +
                            "deben tener pesos que sumen 100 %. Ajusta los pesos o vuelve al " +
                            "reparto equitativo antes de continuar."
                    )
                } else {
                    repository.eliminarSesion(sesion)
                    _uiState.update { it.copy(sesionAEliminar = null, eliminando = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        sesionAEliminar = null,
                        eliminando = false,
                        mensajeError = "No se pudo eliminar la sesión. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    fun consumirMensajeError() {
        _uiState.update { it.copy(mensajeError = null) }
    }

    /** El formulario global lo usa para volver atrás una sola vez tras guardar. */
    fun consumirSesionGuardada() {
        _uiState.update { it.copy(sesionGuardada = false) }
    }

    private fun ejecutarAccion(mensajeError: String, accion: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                accion()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(mensajeError = mensajeError) }
            }
        }
    }

    companion object {
        /** RN-PLA-21: texto libre breve de motivación + recordatorio de descanso. */
        const val MENSAJE_MOTIVACION_DESCANSO =
            "¡Vas muy bien! Sigue con calma y recuerda tomarte un breve descanso para recargar energía."

        private val FORMATO_HORA: DateTimeFormatter =
            DateTimeFormatter.ofPattern("HH:mm").withResolverStyle(ResolverStyle.STRICT)

        /**
         * Valida el formulario y construye la fecha-hora programada y la
         * duración. Reglas:
         * - En modo global ([actividades] != null) la actividad elegida debe
         *   existir; si es null, la actividad está fijada por la pantalla de
         *   detalle y no se valida aquí.
         * - La subtarea elegida (si hay) debe seguir existiendo en la actividad.
         * - Fecha y hora son ambas opcionales, pero si se usa una se exige la
         *   otra y la hora debe ser HH:mm válida (24 h).
         * - Duración vacía = sin duración; si hay valor debe ser entero > 0.
         * - Peso vacío = sin peso explícito; si hay valor debe ser entero 0..100.
         * La superposición y la suma de pesos personalizados necesitan consultar
         * la base, así que las valida el repositorio al guardar.
         */
        fun validarFormulario(
            subtareaId: Long?,
            subtareas: List<Subtarea>,
            fecha: LocalDate?,
            horaTexto: String,
            duracionTexto: String,
            actividadSeleccionadaId: Long? = null,
            actividades: List<Actividad>? = null,
            pesoTexto: String = ""
        ): ValidacionSesion {
            var errores = ErroresSesion()

            if (actividades != null) {
                if (actividadSeleccionadaId == null) {
                    errores = errores.copy(asociacion = "Selecciona una actividad")
                } else if (actividades.none { it.id == actividadSeleccionadaId }) {
                    errores = errores.copy(asociacion = "La actividad seleccionada ya no existe")
                }
            }

            if (subtareaId != null && subtareas.none { it.id == subtareaId }) {
                if (errores.asociacion == null) {
                    errores = errores.copy(asociacion = "La subtarea seleccionada ya no existe")
                }
            }

            var fechaHora: LocalDateTime? = null
            val hora = horaTexto.trim()
            when {
                fecha == null && hora.isEmpty() -> Unit
                fecha == null -> {
                    errores = errores.copy(fechaHora = "Selecciona una fecha o borra la hora indicada")
                }
                hora.isEmpty() -> {
                    errores = errores.copy(fechaHora = "Indica la hora (HH:mm) o quita la fecha")
                }
                else -> {
                    val horaParseada = parsearHora(hora)
                    if (horaParseada == null) {
                        errores = errores.copy(
                            fechaHora = "Hora inválida. Usa el formato de 24 h HH:mm (ej.: 09:30)"
                        )
                    } else {
                        fechaHora = LocalDateTime.of(fecha, horaParseada)
                    }
                }
            }

            var duracion: Int? = null
            val textoDuracion = duracionTexto.trim()
            if (textoDuracion.isNotEmpty()) {
                val valor = textoDuracion.toIntOrNull()
                if (valor == null || valor <= 0) {
                    errores = errores.copy(
                        duracion = "Debe ser un número entero mayor que 0 (minutos)"
                    )
                } else {
                    duracion = valor
                }
            }

            val pesoLimpio = pesoTexto.trim()
            if (pesoLimpio.isNotEmpty()) {
                val peso = pesoLimpio.toIntOrNull()
                if (peso == null || peso !in 0..100) {
                    errores = errores.copy(
                        peso = "El peso debe ser un número entero entre 0 y 100"
                    )
                }
            }

            return ValidacionSesion(
                errores = errores,
                fechaHoraProgramada = fechaHora,
                duracionPlanificadaMinutos = duracion
            )
        }

        /** Acepta "9:30" y "09:30"; rechaza horas fuera de rango o formatos raros. */
        fun parsearHora(texto: String): LocalTime? {
            val limpio = texto.trim()
            if (!Regex("""\d{1,2}:\d{2}""").matches(limpio)) return null
            val normalizado = limpio.padStart(5, '0')
            return try {
                LocalTime.parse(normalizado, FORMATO_HORA)
            } catch (e: Exception) {
                null
            }
        }
    }
}
