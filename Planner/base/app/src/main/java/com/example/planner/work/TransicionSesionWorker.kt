package com.example.planner.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.planner.data.PlannerRepository
import java.time.LocalDateTime

/**
 * Worker que aplica RN-PLA-17: al ejecutarse consulta la sesión actual en la
 * base de datos a través del repositorio y, solo si sigue Pendiente y conserva
 * la programación que originó este trabajo, la marca como Incompleta.
 *
 * Si la sesión ya fue iniciada, editada, eliminada (incluidas las cascadas) o
 * cambió de estado, no modifica nada y termina con éxito. WorkManager descarta
 * el trabajo después de ejecutarse.
 */
class TransicionSesionWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
    private val repository: PlannerRepository
) : CoroutineWorker(appContext, workerParameters) {

    override suspend fun doWork(): Result {
        val sesionId = inputData.getLong(CLAVE_SESION_ID, -1L)
        if (sesionId <= 0L) return Result.failure()

        val disparoEsperado = inputData.getString(CLAVE_DISPARO)
            ?.let { texto ->
                try {
                    LocalDateTime.parse(texto)
                } catch (_: Exception) {
                    null
                }
            } ?: return Result.failure()

        repository.marcarSesionIncompletaSiPendiente(sesionId, disparoEsperado)
        return Result.success()
    }

    companion object {
        const val CLAVE_SESION_ID = "sesion_id"
        const val CLAVE_DISPARO = "disparo_iso"

        /** Nombre único y estable del trabajo de cada sesión. */
        fun nombreUnico(sesionId: Long): String = "incompleta_sesion_$sesionId"

        fun datosEntrada(sesionId: Long, disparo: LocalDateTime) = workDataOf(
            CLAVE_SESION_ID to sesionId,
            CLAVE_DISPARO to disparo.toString()
        )
    }
}
