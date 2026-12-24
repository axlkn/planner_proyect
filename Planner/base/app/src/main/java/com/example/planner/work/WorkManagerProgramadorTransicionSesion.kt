package com.example.planner.work

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.planner.data.ProgramadorTransicionSesion
import com.example.planner.data.model.HORAS_INCOMPLETA_POR_AVISO_SESION
import com.example.planner.data.model.MINUTOS_AVISO_FIN_SESION
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * Implementación real de [ProgramadorTransicionSesion] basada en WorkManager.
 *
 * Cada sesión tiene un trabajo único llamado `incompleta_sesion_<id>`.
 * Se usa `enqueueUniqueWork(..., ExistingWorkPolicy.REPLACE)` en lugar de
 * buscar y cancelar manualmente el trabajo anterior: WorkManager garantiza de
 * forma atómica que solo quede el último trabajo programado para esa sesión,
 * incluso si dos reprogramaciones ocurren seguidas. Así no hay que consultar
 * el estado del trabajo previo ni preocuparse por carreras entre cancelar y
 * encolar.
 *
 * `WorkManager.getInstance` no se llama en el constructor (solo al programar o
 * cancelar) para evitar un ciclo con la inicialización de WorkManager.
 */
class WorkManagerProgramadorTransicionSesion(
    context: Context,
    private val reloj: () -> LocalDateTime = { LocalDateTime.now() }
) : ProgramadorTransicionSesion {

    private val applicationContext = context.applicationContext

    override fun programarIncompleta(sesionId: Long, fechaHoraDisparo: LocalDateTime) {
        val retrasoMs = Duration.between(reloj(), fechaHoraDisparo)
            .toMillis()
            .coerceAtLeast(0L)
        val solicitud = OneTimeWorkRequestBuilder<TransicionSesionWorker>()
            .setInitialDelay(retrasoMs, TimeUnit.MILLISECONDS)
            .setInputData(TransicionSesionWorker.datosEntrada(sesionId, fechaHoraDisparo))
            .addTag(TAG_TRANSICION_SESION)
            .build()

        WorkManager.getInstance(applicationContext).enqueueUniqueWork(
            TransicionSesionWorker.nombreUnico(sesionId),
            ExistingWorkPolicy.REPLACE,
            solicitud
        )
    }

    override fun cancelarIncompleta(sesionId: Long) {
        WorkManager.getInstance(applicationContext)
            .cancelUniqueWork(TransicionSesionWorker.nombreUnico(sesionId))
    }

    override fun programarAvisoSesion(sesionId: Long, fechaHoraDisparo: LocalDateTime) {
        val retrasoMs = retrasoHasta(fechaHoraDisparo)
        // El disparo es horaFinEsperada + 15 min; el Worker recibe la hora de
        // fin esperada para comprobar que no cambió antes de avisar.
        val horaFinEsperada = fechaHoraDisparo.minusMinutes(MINUTOS_AVISO_FIN_SESION)
        val solicitud = OneTimeWorkRequestBuilder<AvisoSesionWorker>()
            .setInitialDelay(retrasoMs, TimeUnit.MILLISECONDS)
            .setInputData(AvisoSesionWorker.datosEntrada(sesionId, horaFinEsperada))
            .addTag(TAG_AVISO_SESION)
            .build()

        WorkManager.getInstance(applicationContext).enqueueUniqueWork(
            AvisoSesionWorker.nombreUnico(sesionId),
            ExistingWorkPolicy.REPLACE,
            solicitud
        )
    }

    override fun cancelarAvisoSesion(sesionId: Long) {
        WorkManager.getInstance(applicationContext)
            .cancelUniqueWork(AvisoSesionWorker.nombreUnico(sesionId))
    }

    override fun programarIncompletaPorAviso(sesionId: Long, fechaHoraDisparo: LocalDateTime) {
        val retrasoMs = retrasoHasta(fechaHoraDisparo)
        // El disparo es aviso + 2 h; el Worker recibe el instante del aviso que
        // debe seguir vigente en la sesión para marcarla INCOMPLETA.
        val avisoEsperado = fechaHoraDisparo.minusHours(HORAS_INCOMPLETA_POR_AVISO_SESION)
        val solicitud = OneTimeWorkRequestBuilder<IncompletaPorAvisoSesionWorker>()
            .setInitialDelay(retrasoMs, TimeUnit.MILLISECONDS)
            .setInputData(IncompletaPorAvisoSesionWorker.datosEntrada(sesionId, avisoEsperado))
            .addTag(TAG_INCOMPLETA_POR_AVISO)
            .build()

        WorkManager.getInstance(applicationContext).enqueueUniqueWork(
            IncompletaPorAvisoSesionWorker.nombreUnico(sesionId),
            ExistingWorkPolicy.REPLACE,
            solicitud
        )
    }

    override fun cancelarIncompletaPorAviso(sesionId: Long) {
        WorkManager.getInstance(applicationContext)
            .cancelUniqueWork(IncompletaPorAvisoSesionWorker.nombreUnico(sesionId))
    }

    private fun retrasoHasta(fechaHoraDisparo: LocalDateTime): Long =
        Duration.between(reloj(), fechaHoraDisparo)
            .toMillis()
            .coerceAtLeast(0L)

    companion object {
        const val TAG_TRANSICION_SESION = "transicion_sesion_incompleta"
        const val TAG_AVISO_SESION = "aviso_fin_sesion"
        const val TAG_INCOMPLETA_POR_AVISO = "incompleta_por_aviso_sesion"
    }
}
