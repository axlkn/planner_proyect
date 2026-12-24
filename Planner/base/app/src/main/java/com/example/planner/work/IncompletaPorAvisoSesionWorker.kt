package com.example.planner.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.planner.data.PlannerRepository
import java.time.LocalDateTime

/**
 * Segundo Worker del aviso de fin de sesión (RN-PLA-20).
 *
 * Se programa 2 horas después de mostrado el aviso. Al ejecutarse relee la
 * sesión y solo la marca INCOMPLETA si sigue EN_MARCHA y
 * [com.example.planner.data.model.Sesion.avisoFinalizacionEn] conserva el
 * valor que originó este trabajo. Si el usuario confirmó que continúa (la
 * marca se limpió), pausó, finalizó o eliminó la sesión, no hace nada y
 * termina con éxito.
 */
class IncompletaPorAvisoSesionWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
    private val repository: PlannerRepository
) : CoroutineWorker(appContext, workerParameters) {

    override suspend fun doWork(): Result {
        val sesionId = inputData.getLong(CLAVE_SESION_ID, -1L)
        if (sesionId <= 0L) return Result.failure()

        val avisoEsperado = inputData.getString(CLAVE_AVISO)
            ?.let { texto ->
                try {
                    LocalDateTime.parse(texto)
                } catch (_: Exception) {
                    null
                }
            } ?: return Result.failure()

        repository.marcarSesionIncompletaPorAviso(sesionId, avisoEsperado)
        return Result.success()
    }

    companion object {
        const val CLAVE_SESION_ID = "sesion_id"
        const val CLAVE_AVISO = "aviso_iso"

        /** Nombre único y estable de la transición por aviso de cada sesión. */
        fun nombreUnico(sesionId: Long): String = "incompleta_por_aviso_sesion_$sesionId"

        fun datosEntrada(sesionId: Long, avisoEsperado: LocalDateTime) = workDataOf(
            CLAVE_SESION_ID to sesionId,
            CLAVE_AVISO to avisoEsperado.toString()
        )
    }
}
