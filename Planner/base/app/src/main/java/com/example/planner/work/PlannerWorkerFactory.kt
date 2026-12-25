package com.example.planner.work

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import com.example.planner.data.PlannerRepository

/**
 * Fábrica de Workers que inyecta el [PlannerRepository] en los Workers que lo
 * necesitan. El repositorio se obtiene mediante una lambda perezosa para no
 * construir la base de datos mientras WorkManager se inicializa al arrancar la
 * app (evita un ciclo de inicialización).
 *
 * Para cualquier otro Worker devuelve `null` y WorkManager usa su fábrica por
 * defecto.
 */
class PlannerWorkerFactory(
    private val proveedorRepositorio: () -> PlannerRepository
) : WorkerFactory() {

    override fun createWorker(
        appContext: Context,
        workerClassName: String,
        workerParameters: WorkerParameters
    ): ListenableWorker? {
        return when (workerClassName) {
            TransicionSesionWorker::class.java.name -> TransicionSesionWorker(
                appContext = appContext,
                workerParameters = workerParameters,
                repository = proveedorRepositorio()
            )
            AvisoSesionWorker::class.java.name -> AvisoSesionWorker(
                appContext = appContext,
                workerParameters = workerParameters,
                repository = proveedorRepositorio()
            )
            IncompletaPorAvisoSesionWorker::class.java.name -> IncompletaPorAvisoSesionWorker(
                appContext = appContext,
                workerParameters = workerParameters,
                repository = proveedorRepositorio()
            )
            AvisoVencimientoActividadWorker::class.java.name -> AvisoVencimientoActividadWorker(
                appContext = appContext,
                workerParameters = workerParameters,
                repository = proveedorRepositorio()
            )
            else -> null
        }
    }
}
