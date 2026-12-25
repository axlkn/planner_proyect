package com.example.planner.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.planner.data.PlannerRepository
import com.example.planner.data.model.AvisoVencimientoActividad
import com.example.planner.data.model.TipoAvisoActividad
import com.example.planner.data.model.textoNotificacion
import com.example.planner.notifications.NotificationHelper
import java.time.LocalDate
import java.time.LocalTime

/**
 * Worker único para los cuatro avisos de vencimiento de una actividad
 * (24 h, 12 h, 15 min y vencida). El tipo de aviso viaja como parámetro de
 * entrada en lugar de duplicar cuatro clases casi idénticas: el Worker
 * comparte la misma lectura de la base, las mismas guardas y el mismo armado
 * de la notificación, y solo cambia el texto y el nombre único del trabajo.
 *
 * Al ejecutarse:
 * 1. Relee la actividad actual en la base de datos a través del repositorio.
 * 2. Si la actividad no existe (fue eliminada o cayó por una cascada), está
 *    COMPLETADA o cambió su fecha/hora límite desde que se programó el trabajo,
 *    termina con éxito sin hacer nada.
 * 3. En otro caso muestra la notificación correspondiente con
 *    [NotificationHelper] (sin botones de acción) apuntando al detalle de la
 *    actividad. Nunca modifica el estado ni ningún otro dato de la actividad.
 */
class AvisoVencimientoActividadWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
    private val repository: PlannerRepository
) : CoroutineWorker(appContext, workerParameters) {

    override suspend fun doWork(): Result {
        val actividadId = inputData.getLong(CLAVE_ACTIVIDAD_ID, -1L)
        if (actividadId <= 0L) return Result.failure()

        val tipo = inputData.getString(CLAVE_TIPO)
            ?.let { clave -> TipoAvisoActividad.entries.firstOrNull { it.clave == clave } }
            ?: return Result.failure()

        val fechaLimite = inputData.getString(CLAVE_FECHA_LIMITE)
            ?.let { texto ->
                try {
                    LocalDate.parse(texto)
                } catch (_: Exception) {
                    null
                }
            } ?: return Result.failure()

        val horaLimiteTexto = inputData.getString(CLAVE_HORA_LIMITE).orEmpty()
        val horaLimite = if (horaLimiteTexto.isEmpty()) {
            null
        } else {
            try {
                LocalTime.parse(horaLimiteTexto)
            } catch (_: Exception) {
                return Result.failure()
            }
        }

        val aviso = repository.resolverAvisoVencimientoActividad(
            actividadId = actividadId,
            tipo = tipo,
            fechaLimiteEsperada = fechaLimite,
            horaLimiteEsperada = horaLimite
        ) ?: return Result.success()

        // RF-NOT-006: si no hay permiso, NotificationHelper omite la
        // notificación sin lanzar excepciones. El Worker no cambia el estado.
        NotificationHelper.mostrarNotificacion(
            contexto = applicationContext,
            notificacionId = NotificationHelper.idNotificacionActividad(actividadId, tipo),
            titulo = TITULO_NOTIFICACION,
            texto = tipo.textoNotificacion(aviso.nombreActividad),
            actividadId = actividadId,
            canal = NotificationHelper.CANAL_ACTIVIDADES
        )
        return Result.success()
    }

    companion object {
        const val CLAVE_ACTIVIDAD_ID = "actividad_id"
        const val CLAVE_TIPO = "tipo_aviso"
        const val CLAVE_FECHA_LIMITE = "fecha_limite_iso"
        const val CLAVE_HORA_LIMITE = "hora_limite_iso"

        const val TITULO_NOTIFICACION = "Recordatorio de actividad"

        fun datosEntrada(
            actividadId: Long,
            aviso: AvisoVencimientoActividad
        ) = workDataOf(
            CLAVE_ACTIVIDAD_ID to actividadId,
            CLAVE_TIPO to aviso.tipo.clave,
            CLAVE_FECHA_LIMITE to aviso.fechaLimite.toString(),
            CLAVE_HORA_LIMITE to aviso.horaLimite?.toString().orEmpty()
        )
    }
}
