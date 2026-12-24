package com.example.planner.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.planner.data.PlannerRepository
import com.example.planner.notifications.NotificationHelper
import java.time.LocalDateTime

/**
 * Primer Worker del aviso de fin de sesión (RN-PLA-19/20).
 *
 * Relee la sesión en la base de datos a través del repositorio y solo actúa si
 * sigue EN_MARCHA y conserva exactamente la [com.example.planner.data.model.Sesion.horaFinEsperada]
 * que originó este trabajo. En ese caso:
 * 1. muestra la notificación sin botones de acción (RF-NOT-004/005),
 * 2. guarda `avisoFinalizacionEn = ahora`,
 * 3. programa el trabajo único `incompleta_por_aviso_sesion_<id>` a las 2 h.
 *
 * Si el permiso de notificaciones no está concedido, [NotificationHelper]
 * omite la notificación sin lanzar excepciones (RF-NOT-006) y el Worker sigue
 * con el guardado y la programación. Si la sesión cambió de estado o se
 * reprogramó, no hace nada y termina con éxito.
 */
class AvisoSesionWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
    private val repository: PlannerRepository,
    private val reloj: () -> LocalDateTime = { LocalDateTime.now() }
) : CoroutineWorker(appContext, workerParameters) {

    override suspend fun doWork(): Result {
        val sesionId = inputData.getLong(CLAVE_SESION_ID, -1L)
        if (sesionId <= 0L) return Result.failure()

        val horaFinEsperada = inputData.getString(CLAVE_HORA_FIN_ESPERADA)
            ?.let { texto ->
                try {
                    LocalDateTime.parse(texto)
                } catch (_: Exception) {
                    null
                }
            } ?: return Result.failure()

        val aviso = repository.registrarAvisoFinalizacionSesion(
            sesionId = sesionId,
            horaFinEsperada = horaFinEsperada,
            ahora = reloj()
        ) ?: return Result.success()

        // RF-NOT-006: si no hay permiso simplemente no se muestra; el estado y
        // la programación ya quedaron aplicados en el repositorio.
        NotificationHelper.mostrarNotificacion(
            contexto = applicationContext,
            notificacionId = NotificationHelper.idNotificacionSesion(sesionId),
            titulo = TITULO_NOTIFICACION,
            texto = textoNotificacion(aviso.nombreActividadOSubtarea),
            actividadId = aviso.actividadId
        )
        return Result.success()
    }

    companion object {
        const val CLAVE_SESION_ID = "sesion_id"
        const val CLAVE_HORA_FIN_ESPERADA = "hora_fin_esperada_iso"

        const val TITULO_NOTIFICACION = "Sesión en marcha"

        fun textoNotificacion(nombreActividadOSubtarea: String): String =
            "¿Sigues trabajando en $nombreActividadOSubtarea?"

        /** Nombre único y estable del aviso de cada sesión (RN-PLA-19). */
        fun nombreUnico(sesionId: Long): String = "aviso_sesion_$sesionId"

        fun datosEntrada(sesionId: Long, horaFinEsperada: LocalDateTime) = workDataOf(
            CLAVE_SESION_ID to sesionId,
            CLAVE_HORA_FIN_ESPERADA to horaFinEsperada.toString()
        )
    }
}
