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
 * Pruebas instrumentadas de RN-PLA-17 con WorkManager real en modo de prueba
 * (`WorkManagerTestInitHelper`): verifican el trabajo único por sesión, el
 * retraso controlado con `TestDriver`, la inyección del repositorio mediante
 * [PlannerWorkerFactory] y la cancelación/no-op en los casos que corresponden.
 */
@RunWith(AndroidJUnit4::class)
class TransicionSesionWorkerTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repositorio: PlannerRepository
    private lateinit var workManager: WorkManager
    private lateinit var testDriver: TestDriver

    @Before
    fun setUp() = runBlocking {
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
        // Limpia trabajos activos que pudieran quedar de una prueba anterior
        // que reutilice el mismo nombre único (los ids de sesión empiezan en 1).
        workManager.cancelAllWork().result.get()
        esperarHasta {
            workManager.getWorkInfosForUniqueWork(
                TransicionSesionWorker.nombreUnico(1L)
            ).get().none { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING }
        }
    }

    @After
    fun tearDown() = runBlocking {
        workManager.cancelAllWork().result.get()
        db.close()
    }

    // ------------------------------------------------------------- Helpers

    private suspend fun crearSesionProgramada(
        duracionPlanificadaMinutos: Int? = null
    ): Pair<Actividad, Sesion> {
        val actividad = Actividad(
            nombre = "Informe",
            tipo = TipoActividad.TAREA,
            prioridad = PrioridadActividad.MEDIA
        ).let { it.copy(id = repositorio.insertActividad(it)) }
        val fecha = LocalDateTime.now().plusDays(1).withNano(0)
        val sesion = Sesion(
            actividadId = actividad.id,
            fechaHoraProgramada = fecha,
            duracionPlanificadaMinutos = duracionPlanificadaMinutos
        ).let { it.copy(id = repositorio.insertSesion(it)) }
        return actividad to sesion
    }

    private fun trabajosDe(sesionId: Long): List<WorkInfo> =
        workManager
            .getWorkInfosForUniqueWork(TransicionSesionWorker.nombreUnico(sesionId))
            .get()

    private fun trabajoActivo(sesionId: Long): WorkInfo? =
        trabajosDe(sesionId).firstOrNull {
            it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING
        }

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
    fun programaTrabajoUnicoYAlCumplirseElRetrasoPasaPendienteAIncompleta() =
        runBlocking {
            val (_, sesion) = crearSesionProgramada(duracionPlanificadaMinutos = null)

            esperarHasta { trabajoActivo(sesion.id) != null }
            val trabajo = requireNotNull(trabajoActivo(sesion.id))
            assertEquals(EstadoSesion.PENDIENTE, sesionActual(sesion.id)?.estado)

            testDriver.setInitialDelayMet(trabajo.id)
            esperarHasta {
                trabajosDe(sesion.id).firstOrNull { it.id == trabajo.id }?.state ==
                    WorkInfo.State.SUCCEEDED
            }

            assertEquals(EstadoSesion.INCOMPLETA, sesionActual(sesion.id)?.estado)
            // Sin duración planificada también transiciona: solo importa la fecha.
            assertNull(sesionActual(sesion.id)?.duracionPlanificadaMinutos)
        }

    @Test
    fun iniciarSesionCancelaElTrabajoYNoSeEjecutaLaTransicion() = runBlocking {
        val (_, sesion) = crearSesionProgramada()
        esperarHasta { trabajoActivo(sesion.id) != null }
        val trabajo = requireNotNull(trabajoActivo(sesion.id))

        repositorio.iniciarSesion(sesion.id, ahora = LocalDateTime.now())

        esperarHasta {
            trabajosDe(sesion.id).firstOrNull { it.id == trabajo.id }?.state ==
                WorkInfo.State.CANCELLED
        }
        Thread.sleep(150)
        assertEquals(EstadoSesion.EN_MARCHA, sesionActual(sesion.id)?.estado)
        assertNull(trabajoActivo(sesion.id))
    }

    @Test
    fun eliminarSesionCancelaElTrabajo() = runBlocking {
        val (_, sesion) = crearSesionProgramada()
        esperarHasta { trabajoActivo(sesion.id) != null }
        val trabajo = requireNotNull(trabajoActivo(sesion.id))

        repositorio.eliminarSesion(sesion)

        esperarHasta {
            trabajosDe(sesion.id).firstOrNull { it.id == trabajo.id }?.state ==
                WorkInfo.State.CANCELLED
        }
        assertNull(sesionActual(sesion.id))
        assertNull(trabajoActivo(sesion.id))
    }

    @Test
    fun editarFechaReemplazaElTrabajoAnteriorPorUnoNuevo() = runBlocking {
        val (_, sesion) = crearSesionProgramada()
        esperarHasta { trabajoActivo(sesion.id) != null }
        val trabajoAnterior = requireNotNull(trabajoActivo(sesion.id))

        repositorio.updateSesion(
            sesion.copy(fechaHoraProgramada = sesion.fechaHoraProgramada!!.plusDays(1))
        )

        esperarHasta {
            val activo = trabajoActivo(sesion.id)
            activo != null && activo.id != trabajoAnterior.id
        }
        val activos = trabajosDe(sesion.id).filter {
            it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING
        }
        assertEquals(1, activos.size)
        val trabajoNuevo = activos.single()
        assertNotEquals(trabajoAnterior.id, trabajoNuevo.id)
        // REPLACE elimina/cancela el anterior de forma atómica.
        val anterior = trabajosDe(sesion.id).firstOrNull { it.id == trabajoAnterior.id }
        assertTrue(anterior == null || anterior.state == WorkInfo.State.CANCELLED)

        testDriver.setInitialDelayMet(trabajoNuevo.id)
        esperarHasta {
            trabajosDe(sesion.id).firstOrNull { it.id == trabajoNuevo.id }?.state ==
                WorkInfo.State.SUCCEEDED
        }
        assertEquals(EstadoSesion.INCOMPLETA, sesionActual(sesion.id)?.estado)
    }

    @Test
    fun workerNoHaceNadaSiLaSesionYaCambioDeEstadoPorOtroCamino() =
        runBlocking {
            val (_, sesion) = crearSesionProgramada()
            esperarHasta { trabajoActivo(sesion.id) != null }
            val trabajo = requireNotNull(trabajoActivo(sesion.id))

            // Simula un cambio de estado sin pasar por la cancelación del repositorio.
            val actual = requireNotNull(sesionActual(sesion.id))
            db.sesionDao().updateSesion(actual.copy(estado = EstadoSesion.EN_MARCHA))

            testDriver.setInitialDelayMet(trabajo.id)
            esperarHasta {
                trabajosDe(sesion.id).firstOrNull { it.id == trabajo.id }?.state ==
                    WorkInfo.State.SUCCEEDED
            }

            assertEquals(EstadoSesion.EN_MARCHA, sesionActual(sesion.id)?.estado)
        }

    @Test
    fun workerNoHaceNadaSiLaSesionDesaparecioPorUnaCascada() = runBlocking {
        val (actividad, sesion) = crearSesionProgramada()
        esperarHasta { trabajoActivo(sesion.id) != null }
        val trabajo = requireNotNull(trabajoActivo(sesion.id))
        assertNotNull(sesionActual(sesion.id))

        // Borrado directo (equivale a una cascada SQLite): no cancela el trabajo.
        db.actividadDao().deleteActividad(actividad)
        assertNull(sesionActual(sesion.id))

        testDriver.setInitialDelayMet(trabajo.id)
        esperarHasta {
            trabajosDe(sesion.id).firstOrNull { it.id == trabajo.id }?.state ==
                WorkInfo.State.SUCCEEDED
        }

        assertNull(sesionActual(sesion.id))
    }

    @Test
    fun workerFallaSiElDisparoEsperadoNoEsValidoYNoModificaLaSesion() = runBlocking {
        val (_, sesion) = crearSesionProgramada()
        esperarHasta { trabajoActivo(sesion.id) != null }

        val invalido = OneTimeWorkRequestBuilder<TransicionSesionWorker>()
            .setInputData(
                workDataOf(
                    TransicionSesionWorker.CLAVE_SESION_ID to sesion.id,
                    TransicionSesionWorker.CLAVE_DISPARO to "fecha-invalida"
                )
            )
            .build()
        workManager.enqueueUniqueWork(
            TransicionSesionWorker.nombreUnico(sesion.id),
            ExistingWorkPolicy.REPLACE,
            invalido
        ).result.get()

        esperarHasta {
            trabajosDe(sesion.id).firstOrNull { it.id == invalido.id }?.state ==
                WorkInfo.State.FAILED
        }
        assertEquals(EstadoSesion.PENDIENTE, sesionActual(sesion.id)?.estado)
    }
}
