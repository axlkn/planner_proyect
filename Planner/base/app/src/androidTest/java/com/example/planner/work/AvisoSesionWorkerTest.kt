package com.example.planner.work

import android.content.Context
import android.util.Log
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestDriver
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import com.example.planner.data.AppDatabase
import com.example.planner.data.PlannerRepository
import com.example.planner.data.model.Actividad
import com.example.planner.data.model.EstadoSesion
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.Sesion
import com.example.planner.data.model.TipoActividad
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

/**
 * Pruebas instrumentadas de RN-PLA-19/20/21 con WorkManager real en modo de
 * prueba: trabajo único `aviso_sesion_<id>` y `incompleta_por_aviso_sesion_<id>`,
 * reemplazo al editar duración, cancelación en cambios de estado/confirmación y
 * guardas de ambos Workers releyendo la base.
 */
@RunWith(AndroidJUnit4::class)
class AvisoSesionWorkerTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repositorio: PlannerRepository
    private lateinit var workManager: WorkManager
    private lateinit var testDriver: TestDriver

    @Before
    fun setUp() {
        runBlocking {
            context = ApplicationProvider.getApplicationContext()
            db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            repositorio = PlannerRepository(
                db.cicloDao(),
                db.cursoDao(),
                db.actividadDao(),
                db.subtareaDao(),
                db.sesionDao(),
                db.disponibilidadHabitualDao(),
                db.disponibilidadExcepcionDao(),
                db.bloqueDeClaseDao(),
                WorkManagerProgramadorTransicionSesion(context)
            )
            val configuracion = Configuration.Builder()
                .setMinimumLoggingLevel(Log.DEBUG)
                .setExecutor(SynchronousExecutor())
                .setWorkerFactory(PlannerWorkerFactory { repositorio })
                .build()
            WorkManagerTestInitHelper.initializeTestWorkManager(context, configuracion)
            workManager = WorkManager.getInstance(context)
            testDriver = requireNotNull(WorkManagerTestInitHelper.getTestDriver(context))
            workManager.cancelAllWork().result.get()
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            workManager.cancelAllWork().result.get()
            db.close()
        }
    }

    // ------------------------------------------------------------- Helpers

    private suspend fun crearSesion(duracionPlanificadaMinutos: Int? = 60): Sesion {
        val actividad = Actividad(
            nombre = "Informe",
            tipo = TipoActividad.TAREA,
            prioridad = PrioridadActividad.MEDIA
        ).let { it.copy(id = repositorio.insertActividad(it)) }
        return Sesion(
            actividadId = actividad.id,
            duracionPlanificadaMinutos = duracionPlanificadaMinutos
        ).let { it.copy(id = repositorio.insertSesion(it)) }
    }

    private fun trabajosDe(nombreUnico: String): List<WorkInfo> =
        workManager.getWorkInfosForUniqueWork(nombreUnico).get()

    private fun trabajoActivo(nombreUnico: String): WorkInfo? =
        trabajosDe(nombreUnico).firstOrNull {
            it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING
        }

    private fun avisoActivo(sesionId: Long): WorkInfo? =
        trabajoActivo(AvisoSesionWorker.nombreUnico(sesionId))

    private fun fallbackActivo(sesionId: Long): WorkInfo? =
        trabajoActivo(IncompletaPorAvisoSesionWorker.nombreUnico(sesionId))

    private fun esperarHasta(timeoutMs: Long = 10_000L, condicion: () -> Boolean) {
        val limite = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < limite) {
            if (condicion()) return
            Thread.sleep(25)
        }
        assertTrue("La condición no se cumplió dentro del tiempo esperado", condicion())
    }

    private suspend fun sesionActual(id: Long): Sesion? = db.sesionDao().getSesionById(id)

    // --------------------------------------------------------------- Pruebas

    @Test
    fun iniciarConDuracionProgramaAvisoUnicoYDisparaNotificacionYFallback() = runBlocking {
        val sesion = crearSesion(duracionPlanificadaMinutos = 60)
        val inicio = LocalDateTime.now().withNano(0)
        repositorio.iniciarSesion(sesion.id, ahora = inicio)

        esperarHasta { avisoActivo(sesion.id) != null }
        val trabajoAviso = requireNotNull(avisoActivo(sesion.id))
        assertNull(fallbackActivo(sesion.id))

        testDriver.setInitialDelayMet(trabajoAviso.id)
        esperarHasta {
            trabajosDe(AvisoSesionWorker.nombreUnico(sesion.id))
                .firstOrNull { it.id == trabajoAviso.id }?.state == WorkInfo.State.SUCCEEDED
        }

        val conAviso = requireNotNull(sesionActual(sesion.id))
        assertEquals(EstadoSesion.EN_MARCHA, conAviso.estado)
        assertNotNull(conAviso.avisoFinalizacionEn)
        assertEquals(inicio.plusMinutes(60), conAviso.horaFinEsperada)

        esperarHasta { fallbackActivo(sesion.id) != null }
        val trabajoFallback = requireNotNull(fallbackActivo(sesion.id))

        testDriver.setInitialDelayMet(trabajoFallback.id)
        esperarHasta {
            trabajosDe(IncompletaPorAvisoSesionWorker.nombreUnico(sesion.id))
                .firstOrNull { it.id == trabajoFallback.id }?.state == WorkInfo.State.SUCCEEDED
        }

        val incompleta = requireNotNull(sesionActual(sesion.id))
        assertEquals(EstadoSesion.INCOMPLETA, incompleta.estado)
        assertNull(incompleta.avisoFinalizacionEn)
        assertNull(incompleta.inicioTramoActual)
    }

    @Test
    fun iniciarSinDuracionNoProgramaAviso() = runBlocking {
        val sesion = crearSesion(duracionPlanificadaMinutos = null)

        repositorio.iniciarSesion(sesion.id, ahora = LocalDateTime.now().withNano(0))

        Thread.sleep(150)
        assertNull(avisoActivo(sesion.id))
        assertNull(fallbackActivo(sesion.id))
        assertEquals(EstadoSesion.EN_MARCHA, sesionActual(sesion.id)?.estado)
    }

    @Test
    fun editarDuracionEnMarchaReemplazaElTrabajoDeAviso() = runBlocking {
        val sesion = crearSesion(duracionPlanificadaMinutos = 60)
        repositorio.iniciarSesion(sesion.id, ahora = LocalDateTime.now().withNano(0))
        esperarHasta { avisoActivo(sesion.id) != null }
        val anterior = requireNotNull(avisoActivo(sesion.id))

        val actual = requireNotNull(sesionActual(sesion.id))
        repositorio.updateSesion(actual.copy(duracionPlanificadaMinutos = 120))

        esperarHasta {
            val activo = avisoActivo(sesion.id)
            activo != null && activo.id != anterior.id
        }
        val activos = trabajosDe(AvisoSesionWorker.nombreUnico(sesion.id)).filter {
            it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING
        }
        assertEquals(1, activos.size)
        assertNotEquals(anterior.id, activos.single().id)
        val viejo = trabajosDe(AvisoSesionWorker.nombreUnico(sesion.id))
            .firstOrNull { it.id == anterior.id }
        assertTrue(viejo == null || viejo.state == WorkInfo.State.CANCELLED)
        assertEquals(
            actual.horaInicioReal!!.plusMinutes(120),
            sesionActual(sesion.id)?.horaFinEsperada
        )
    }

    @Test
    fun pausarYFinalizarCancelanAvisoYFallback() = runBlocking {
        val sesion = crearSesion(duracionPlanificadaMinutos = 60)
        repositorio.iniciarSesion(sesion.id, ahora = LocalDateTime.now().withNano(0))
        esperarHasta { avisoActivo(sesion.id) != null }

        repositorio.pausarSesion(sesion.id, progreso = 30, ahora = LocalDateTime.now())
        esperarHasta {
            trabajosDe(AvisoSesionWorker.nombreUnico(sesion.id)).none {
                it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING
            }
        }
        assertNull(avisoActivo(sesion.id))
        assertNull(fallbackActivo(sesion.id))

        // Reanudar no reprograma el aviso; finalizar permanece sin trabajos activos.
        repositorio.reanudarSesion(sesion.id, ahora = LocalDateTime.now())
        repositorio.finalizarSesion(sesion.id, ahora = LocalDateTime.now())
        Thread.sleep(150)
        assertNull(avisoActivo(sesion.id))
        assertNull(fallbackActivo(sesion.id))
        assertEquals(EstadoSesion.FINALIZADA, sesionActual(sesion.id)?.estado)
    }

    @Test
    fun confirmarContinuarCancelaFallbackYConservaEnMarcha() = runBlocking {
        val sesion = crearSesion(duracionPlanificadaMinutos = 60)
        repoIniciarYMostrarAviso(sesion.id)
        val conAviso = requireNotNull(sesionActual(sesion.id))
        val finEsperado = conAviso.horaFinEsperada
        esperarHasta { fallbackActivo(sesion.id) != null }
        val trabajoFallback = requireNotNull(fallbackActivo(sesion.id))

        val confirmada = repositorio.confirmarContinuarSesion(sesion.id)

        assertTrue(confirmada)
        esperarHasta {
            trabajosDe(IncompletaPorAvisoSesionWorker.nombreUnico(sesion.id))
                .firstOrNull { it.id == trabajoFallback.id }?.state == WorkInfo.State.CANCELLED
        }
        val actual = requireNotNull(sesionActual(sesion.id))
        assertEquals(EstadoSesion.EN_MARCHA, actual.estado)
        assertNull(actual.avisoFinalizacionEn)
        assertEquals(finEsperado, actual.horaFinEsperada)
        assertNull(fallbackActivo(sesion.id))
        assertNull(avisoActivo(sesion.id))
    }

    @Test
    fun avisoWorkerNoHaceNadaSiCambioLaHoraFinEsperada() = runBlocking {
        val sesion = crearSesion(duracionPlanificadaMinutos = 60)
        repositorio.iniciarSesion(sesion.id, ahora = LocalDateTime.now().withNano(0))
        esperarHasta { avisoActivo(sesion.id) != null }
        val trabajo = requireNotNull(avisoActivo(sesion.id))

        // Cambio directo en la base (sin pasar por el repositorio) para simular
        // una edición que dejó el trabajo anterior obsoleto.
        val actual = requireNotNull(sesionActual(sesion.id))
        db.sesionDao().updateSesion(
            actual.copy(horaFinEsperada = actual.horaFinEsperada?.plusMinutes(30))
        )

        testDriver.setInitialDelayMet(trabajo.id)
        esperarHasta {
            trabajosDe(AvisoSesionWorker.nombreUnico(sesion.id))
                .firstOrNull { it.id == trabajo.id }?.state == WorkInfo.State.SUCCEEDED
        }
        Thread.sleep(150)
        assertNull(sesionActual(sesion.id)?.avisoFinalizacionEn)
        assertNull(fallbackActivo(sesion.id))
    }

    @Test
    fun fallbackNoHaceNadaSiElAvisoFueLimpiadoPorConfirmacion() = runBlocking {
        val sesion = crearSesion(duracionPlanificadaMinutos = 60)
        repoIniciarYMostrarAviso(sesion.id)
        val aviso = requireNotNull(sesionActual(sesion.id)?.avisoFinalizacionEn)
        esperarHasta { fallbackActivo(sesion.id) != null }

        // Confirmación sin cancelación del trabajo (simula carrera): además se
        // encola un fallback obsoleto con el aviso anterior.
        val actual = requireNotNull(sesionActual(sesion.id))
        db.sesionDao().updateSesion(actual.copy(avisoFinalizacionEn = null))
        val obsoleto = OneTimeWorkRequestBuilder<IncompletaPorAvisoSesionWorker>()
            .setInputData(IncompletaPorAvisoSesionWorker.datosEntrada(sesion.id, aviso))
            .build()
        workManager.enqueueUniqueWork(
            IncompletaPorAvisoSesionWorker.nombreUnico(sesion.id),
            ExistingWorkPolicy.REPLACE,
            obsoleto
        ).result.get()
        esperarHasta {
            trabajosDe(IncompletaPorAvisoSesionWorker.nombreUnico(sesion.id))
                .any { it.id == obsoleto.id }
        }
        val estadoObsoleto = trabajosDe(IncompletaPorAvisoSesionWorker.nombreUnico(sesion.id))
            .first { it.id == obsoleto.id }.state
        if (estadoObsoleto == WorkInfo.State.ENQUEUED || estadoObsoleto == WorkInfo.State.RUNNING) {
            testDriver.setInitialDelayMet(obsoleto.id)
        }
        esperarHasta {
            trabajosDe(IncompletaPorAvisoSesionWorker.nombreUnico(sesion.id))
                .firstOrNull { it.id == obsoleto.id }?.state == WorkInfo.State.SUCCEEDED
        }

        assertEquals(EstadoSesion.EN_MARCHA, sesionActual(sesion.id)?.estado)
    }

    @Test
    fun workersFallanConEntradaInvalidaYNoModificanLaSesion() = runBlocking {
        val sesion = crearSesion(duracionPlanificadaMinutos = 60)
        val invalidoAviso = OneTimeWorkRequestBuilder<AvisoSesionWorker>()
            .setInputData(
                workDataOf(
                    AvisoSesionWorker.CLAVE_SESION_ID to sesion.id,
                    AvisoSesionWorker.CLAVE_HORA_FIN_ESPERADA to "fecha-invalida"
                )
            )
            .build()
        workManager.enqueueUniqueWork(
            AvisoSesionWorker.nombreUnico(sesion.id),
            ExistingWorkPolicy.REPLACE,
            invalidoAviso
        ).result.get()
        esperarHasta {
            trabajosDe(AvisoSesionWorker.nombreUnico(sesion.id))
                .firstOrNull { it.id == invalidoAviso.id }?.state == WorkInfo.State.FAILED
        }

        val invalidoFallback = OneTimeWorkRequestBuilder<IncompletaPorAvisoSesionWorker>()
            .setInputData(
                workDataOf(
                    IncompletaPorAvisoSesionWorker.CLAVE_SESION_ID to sesion.id,
                    IncompletaPorAvisoSesionWorker.CLAVE_AVISO to "fecha-invalida"
                )
            )
            .build()
        workManager.enqueueUniqueWork(
            IncompletaPorAvisoSesionWorker.nombreUnico(sesion.id),
            ExistingWorkPolicy.REPLACE,
            invalidoFallback
        ).result.get()
        esperarHasta {
            trabajosDe(IncompletaPorAvisoSesionWorker.nombreUnico(sesion.id))
                .firstOrNull { it.id == invalidoFallback.id }?.state == WorkInfo.State.FAILED
        }

        assertEquals(EstadoSesion.PENDIENTE, sesionActual(sesion.id)?.estado)
        assertNull(sesionActual(sesion.id)?.avisoFinalizacionEn)
    }

    private suspend fun repoIniciarYMostrarAviso(sesionId: Long) {
        repositorio.iniciarSesion(sesionId, ahora = LocalDateTime.now().withNano(0))
        esperarHasta { avisoActivo(sesionId) != null }
        val trabajo = requireNotNull(avisoActivo(sesionId))
        testDriver.setInitialDelayMet(trabajo.id)
        esperarHasta {
            trabajosDe(AvisoSesionWorker.nombreUnico(sesionId))
                .firstOrNull { it.id == trabajo.id }?.state == WorkInfo.State.SUCCEEDED
        }
    }
}
