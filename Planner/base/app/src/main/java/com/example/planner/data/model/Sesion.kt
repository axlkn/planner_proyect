package com.example.planner.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDateTime

/**
 * Sesión de trabajo asociada a una Actividad o a una Subtarea.
 *
 * Decisiones de modelado:
 * - [actividadId] y [subtareaId] son ambas opcionales en SQLite, pero la regla
 *   de integridad exige que EXACTAMENTE UNA esté presente (nunca las dos ni
 *   ninguna). Se valida en el repositorio antes de guardar; no se puede
 *   expresar con una FK de Room, así que es una invariante de dominio.
 * - Ambas FK usan ON DELETE CASCADE: al borrar una actividad o subtarea, sus
 *   sesiones se eliminan con ella (SQLite también encadena actividad ->
 *   subtarea -> sesión). Si se usara SET NULL quedarían sesiones huérfanas,
 *   que violan la regla anterior.
 * - [fechaHoraProgramada] y [duracionPlanificadaMinutos] son opcionales: una
 *   sesión sin fecha queda "no programada" y no participa en la detección de
 *   superposición (sin inicio o sin duración el intervalo es indeterminado).
 * - [horaFinEsperada] se calcula al iniciar con duración planificada y también
 *   se recalcula si se edita la duración mientras la sesión está EN_MARCHA.
 *   No se recalcula al pausar/reanudar.
 * - [avisoFinalizacionEn] es la marca del aviso de fin de sesión (RN-PLA-19/20):
 *   `null` = no hay aviso pendiente de respuesta; valor = se mostró el aviso en
 *   ese instante y se espera la confirmación del usuario antes de marcar la
 *   sesión como INCOMPLETA.
 * - [progreso] es la ÚNICA fuente de verdad del avance de la sesión (0..100):
 *   arranca en 0, al pausar se sobrescribe con el porcentaje que declare el
 *   usuario en el diálogo (si lo deja vacío se conserva el anterior) y al
 *   finalizar pasa a 100. Nunca se infiere del tiempo trabajado.
 * - [inicioTramoActual] es un campo interno (no se muestra en la UI) que marca
 *   el comienzo del tramo de trabajo activo. Sin él, con solo los campos del
 *   modelo no se podría acumular tiempo entre pausar y reanudar sin un timer:
 *   [horaInicioReal] conserva el inicio original y este campo aporta el ancla
 *   del tramo en curso. Se limpia al pausar/finalizar.
 * - [estado] es un enum persistido por nombre; cambia por acciones manuales
 *   (iniciar/pausar/reanudar/finalizar) y, automáticamente, de PENDIENTE a
 *   INCOMPLETA mediante WorkManager si no se inicia dentro de las 2 horas
 *   posteriores a [fechaHoraProgramada] (RN-PLA-17).
 */
@Entity(
    tableName = "sesiones",
    foreignKeys = [
        ForeignKey(
            entity = Actividad::class,
            parentColumns = ["id"],
            childColumns = ["actividadId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Subtarea::class,
            parentColumns = ["id"],
            childColumns = ["subtareaId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("actividadId"), Index("subtareaId")]
)
data class Sesion(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val actividadId: Long? = null,
    val subtareaId: Long? = null,
    val fechaHoraProgramada: LocalDateTime? = null,
    val duracionPlanificadaMinutos: Int? = null,
    val estado: EstadoSesion = EstadoSesion.PENDIENTE,
    val horaInicioReal: LocalDateTime? = null,
    val horaFinEsperada: LocalDateTime? = null,
    val tiempoTrabajadoMinutos: Int = 0,
    val inicioTramoActual: LocalDateTime? = null,
    /**
     * Avance de la sesión como unidad (0..100), única fuente de verdad. Se
     * inicializa en 0, al pausar el porcentaje declarado la sobrescribe y al
     * finalizar pasa a 100.
     */
    @ColumnInfo(defaultValue = "0")
    val progreso: Int = 0,
    /**
     * Peso de esta sesión dentro de su grupo (las sesiones de una subtarea o
     * las sesiones directas de una actividad). `null` = reparto equitativo.
     */
    val pesoPorcentual: Int? = null,
    /**
     * Marca del aviso de fin de sesión: `null` = sin aviso pendiente; con valor
     * = se mostró el aviso en ese instante y la sesión sigue EN_MARCHA a la
     * espera de que el usuario confirme que continúa (RN-PLA-19/20).
     */
    val avisoFinalizacionEn: LocalDateTime? = null
)

/**
 * ¿Se solapan en el tiempo dos sesiones programadas?
 *
 * Solo participan las sesiones que tienen fechaHoraProgramada Y duración
 * planificada (> 0): si falta cualquiera de las dos, el intervalo no se puede
 * determinar y no bloquea. Los intervalos se tratan como semiabiertos
 * [inicio, fin): una sesión que termina a las 11:00 y otra que empieza a las
 * 11:00 NO se superponen. La comparación es estricta, por eso "tocar" el
 * borde está permitido, pero cualquier solapamiento real se bloquea.
 */
fun Sesion.seSuperponeCon(otra: Sesion): Boolean {
    val inicio = fechaHoraProgramada ?: return false
    val duracion = duracionPlanificadaMinutos?.takeIf { it > 0 } ?: return false
    val otroInicio = otra.fechaHoraProgramada ?: return false
    val otraDuracion = otra.duracionPlanificadaMinutos?.takeIf { it > 0 } ?: return false
    val fin = inicio.plusMinutes(duracion.toLong())
    val otroFin = otroInicio.plusMinutes(otraDuracion.toLong())
    return inicio.isBefore(otroFin) && otroInicio.isBefore(fin)
}
