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
import com.example.planner.data.model.AvisoVencimientoActividad
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.TipoActividad
import com.example.planner.data.model.TipoAvisoActividad
import com.example.planner.data.model.nombreUnicoAvisoActividad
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
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Pruebas instrumentadas de los avisos de vencimiento de Actividad con
 * WorkManager real en modo de prueba: trabajos únicos por actividad y tipo,
 * reemplazo al reprogramar, cancelación al completar/eliminar y guardas del
 * Worker único releyendo la base sin cambiar el estado.
 */
@RunWith(AndroidJUnit4::class)
class AvisoVencimientoActividadWorkerTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repositorio: PlannerRepository
    private lateinit var workManager: WorkManager
    private lateinit var testDriver: TestDriver

    private val todosLosTipos = TipoAvisoActividad.entries

    @Before
    fun setUp() {
        runBlocking {
            context = ApplicationProvider.getApplicationContext()
            db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            val programador = WorkManagerProgramadorTransicionSesion(context)
            repositorio = PlannerRepository(
                db.cicloDao(),
                db.cursoDao(),
                db.actividadDao(),
                db.subtareaDao(),
                db.sesionDao(),
                db.disponibilidadHabitualDao(),
                db.disponibilidadExcepcionDao(),
                db.bloqueDeClaseDao(),
                programadorTransicion = programador,
                programadorAvisoActividad = programador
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

    private fun fechaFutura(): LocalDate = LocalDate.now().plusDays(10)

    private fun ahora(): LocalDateTime = LocalDateTime.now().withNano(0)

    private suspend fun crearActividad(
        fechaLimite: LocalDate? = fechaFutura(),
        horaLimite: LocalTime? = LocalTime.of(10, 0),
        estado: EstadoActividad = EstadoActividad.PENDIENTE
    ): Actividad {
        val actividad = Actividad(
            nombre = "Informe",
            tipo = TipoActividad.TAREA,
            fechaLimite = fechaLimite,
            horaLimite = horaLimite,
            prioridad = PrioridadActividad.MEDIA,
            estado = estado
        )
        return actividad.copy(
            id = repositorio.insertActividad(actividad, ahora())
        )
    }

    private fun trabajosDe(actividadId: Long, tipo: TipoAvisoActividad): List<WorkInfo> =
        workManager
            .getWorkInfosForUniqueWork(nombreUnicoAvisoActividad(actividadId, tipo))
            .get()

    private fun trabajoActivo(actividadId: Long, tipo: TipoAvisoActividad): WorkInfo? =
        trabajosDe(actividadId, tipo).firstOrNull {
            it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING
        }

    private fun activosDe(actividadId: Long): Map<TipoAvisoActividad, WorkInfo> =
        todosLosTipos.mapNotNull { tipo ->
            trabajoActivo(actividadId, tipo)?.let { tipo to it }
        }.toMap()

    private fun esperarHasta(timeoutMs: Long = 10_000L, condicion: () -> Boolean) {
        val limite = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < limite) {
            if (condicion()) return
            Thread.sleep(25)
        }
        assertTrue("La condición no se cumplió dentro del tiempo esperado", condicion())
    }

    private suspend fun actividadActual(id: Long): Actividad? =
        db.actividadDao().getActividadById(id)

    // ---------------------------------------------------------- Programación

    @Test
    fun crearConHoraProgramaCuatroTrabajosUnicos() = runBlocking {
        val actividad = crearActividad(horaLimite = LocalTime.of(10, 0))

        esperarHasta { activosDe(actividad.id).size == 4 }
        assertEquals(todosLosTipos.toSet(), activosDe(actividad.id).keys)

        val trabajo = activosDe(actividad.id).getValue(TipoAvisoActividad.VENCIDA)
        assertTrue(
            WorkManagerProgramadorTransicionSesion.TAG_AVISO_ACTIVIDAD in trabajo.tags
        )
        assertNotNull(trabajo.id)
    }

    @Test
    fun crearSinHoraProgramaTresTrabajosYNoDeQuinceMinutos() = runBlocking {
        val actividad = crearActividad(horaLimite = null)

        esperarHasta { activosDe(actividad.id).size == 3 }
        assertEquals(
            setOf(
                TipoAvisoActividad.VEINTICUATRO_HORAS,
                TipoAvisoActividad.DOCE_HORAS,
                TipoAvisoActividad.VENCIDA
            ),
            activosDe(actividad.id).keys
        )
        assertNull(trabajoActivo(actividad.id, TipoAvisoActividad.QUINCE_MINUTOS))
    }

    @Test
    fun crearSinFechaNoProgramaNingunTrabajo() = runBlocking {
        val actividad = crearActividad(fechaLimite = null, horaLimite = null)

        Thread.sleep(150)
        assertTrue(activosDe(actividad.id).isEmpty())
    }

    // ------------------------------------------------- Reprogramación/cancelación

    @Test
    fun editarFechaReemplazaLosTrabajosActivos() = runBlocking {
        val actividad = crearActividad()
        esperarHasta { activosDe(actividad.id).size == 4 }
        val anteriores = activosDe(actividad.id).mapValues { it.value.id }
        val guardada = requireNotNull(actividadActual(actividad.id))

        repositorio.updateActividad(
            guardada.copy(fechaLimite = guardada.fechaLimite!!.plusDays(1)),
            ahora()
        )

        esperarHasta {
            val actuales = activosDe(actividad.id)
            actuales.size == 4 && actuales.all { (tipo, info) ->
                info.id != anteriores.getValue(tipo)
            }
        }
        val activos = activosDe(actividad.id)
        assertEquals(4, activos.size)
        activos.forEach { (tipo, info) ->
            assertNotEquals(anteriores.getValue(tipo), info.id)
        }
        assertEquals(1, trabajosDe(actividad.id, TipoAvisoActividad.VENCIDA).count {
            it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING
        })
    }

    @Test
    fun editarParaQuitarHoraCancelaElTrabajoDeQuinceMinutos() = runBlocking {
        val actividad = crearActividad(horaLimite = LocalTime.of(10, 0))
        esperarHasta { activosDe(actividad.id).size == 4 }
        val guardada = requireNotNull(actividadActual(actividad.id))

        repositorio.updateActividad(guardada.copy(horaLimite = null), ahora())

        esperarHasta {
            activosDe(actividad.id).size == 3 &&
                trabajoActivo(actividad.id, TipoAvisoActividad.QUINCE_MINUTOS) == null
        }
        assertNull(trabajoActivo(actividad.id, TipoAvisoActividad.QUINCE_MINUTOS))
    }

    @Test
    fun marcarCompletadaCancelaLosCuatroTrabajos() = runBlocking {
        val actividad = crearActividad()
        esperarHasta { activosDe(actividad.id).size == 4 }
        val guardada = requireNotNull(actividadActual(actividad.id))

        repositorio.updateActividad(
            guardada.copy(estado = EstadoActividad.COMPLETADA),
            ahora()
        )

        esperarHasta { activosDe(actividad.id).isEmpty() }
        assertEquals(
            EstadoActividad.COMPLETADA,
            actividadActual(actividad.id)?.estado
        )
    }

    @Test
    fun eliminarActividadCancelaLosCuatroTrabajos() = runBlocking {
        val actividad = crearActividad()
        esperarHasta { activosDe(actividad.id).size == 4 }
        val guardada = requireNotNull(actividadActual(actividad.id))

        repositorio.eliminarActividad(guardada)

        esperarHasta { activosDe(actividad.id).isEmpty() }
        assertNull(actividadActual(actividad.id))
    }

    // ---------------------------------------------------------- Worker guardas

    @Test
    fun workerNoAvisaSiCambioLaFechaOEstaCompletadaYNoModificaElEstado() = runBlocking {
        val actividad = crearActividad()
        esperarHasta { activosDe(actividad.id).size == 4 }
        val guardada = requireNotNull(actividadActual(actividad.id))

        // Cambio directo en la base (sin pasar por el repositorio) para simular
        // un trabajo obsoleto que sigue vivo.
        db.actividadDao().updateActividad(
            guardada.copy(fechaLimite = guardada.fechaLimite!!.plusDays(2))
        )
        val trabajoObsoleto = requireNotNull(
            trabajoActivo(actividad.id, TipoAvisoActividad.VENCIDA)
        )
        testDriver.setInitialDelayMet(trabajoObsoleto.id)
        esperarHasta {
            trabajosDe(actividad.id, TipoAvisoActividad.VENCIDA)
                .firstOrNull { it.id == trabajoObsoleto.id }?.state == WorkInfo.State.SUCCEEDED
        }
        assertEquals(
            guardada.fechaLimite!!.plusDays(2),
            actividadActual(actividad.id)?.fechaLimite
        )
        assertEquals(EstadoActividad.PENDIENTE, actividadActual(actividad.id)?.estado)

        // Completada directa en la base: el Worker tampoco avisa ni cambia nada.
        db.actividadDao().updateActividad(
            requireNotNull(actividadActual(actividad.id))
                .copy(fechaLimite = guardada.fechaLimite, estado = EstadoActividad.COMPLETADA)
        )
        val trabajoCompletada = OneTimeWorkRequestBuilder<AvisoVencimientoActividadWorker>()
            .setInputData(
                AvisoVencimientoActividadWorker.datosEntrada(
                    actividad.id,
                    AvisoVencimientoActividad(
                        tipo = TipoAvisoActividad.DOCE_HORAS,
                        fechaHoraDisparo = LocalDateTime.now(),
                        fechaLimite = guardada.fechaLimite!!,
                        horaLimite = guardada.horaLimite
                    )
                )
            )
            .build()
        workManager.enqueueUniqueWork(
            nombreUnicoAvisoActividad(actividad.id, TipoAvisoActividad.DOCE_HORAS),
            ExistingWorkPolicy.REPLACE,
            trabajoCompletada
        ).result.get()
        esperarHasta {
            trabajosDe(actividad.id, TipoAvisoActividad.DOCE_HORAS)
                .firstOrNull { it.id == trabajoCompletada.id }?.state == WorkInfo.State.SUCCEEDED
        }
        assertEquals(EstadoActividad.COMPLETADA, actividadActual(actividad.id)?.estado)
    }

    @Test
    fun workerConActividadInexistenteTerminaConExito() = runBlocking {
        val aviso = AvisoVencimientoActividad(
            tipo = TipoAvisoActividad.VENCIDA,
            fechaHoraDisparo = LocalDateTime.now(),
            fechaLimite = LocalDate.now(),
            horaLimite = LocalTime.of(10, 0)
        )
        val trabajo = OneTimeWorkRequestBuilder<AvisoVencimientoActividadWorker>()
            .setInputData(AvisoVencimientoActividadWorker.datosEntrada(999L, aviso))
            .build()
        workManager.enqueueUniqueWork(
            nombreUnicoAvisoActividad(999L, aviso.tipo),
            ExistingWorkPolicy.REPLACE,
            trabajo
        ).result.get()

        esperarHasta {
            workManager.getWorkInfosForUniqueWork(
                nombreUnicoAvisoActividad(999L, aviso.tipo)
            ).get().firstOrNull { it.id == trabajo.id }?.state == WorkInfo.State.SUCCEEDED
        }
        assertTrue(db.actividadDao().getActividadById(999L) == null)
    }

    @Test
    fun workerConEntradaInvalidaFallaYNoModificaLaActividad() = runBlocking {
        val actividad = crearActividad(horaLimite = null)
        val invalido = OneTimeWorkRequestBuilder<AvisoVencimientoActividadWorker>()
            .setInputData(
                workDataOf(
                    AvisoVencimientoActividadWorker.CLAVE_ACTIVIDAD_ID to actividad.id,
                    AvisoVencimientoActividadWorker.CLAVE_TIPO to "tipo-inexistente",
                    AvisoVencimientoActividadWorker.CLAVE_FECHA_LIMITE to "fecha-invalida",
                    AvisoVencimientoActividadWorker.CLAVE_HORA_LIMITE to ""
                )
            )
            .build()
        workManager.enqueueUniqueWork(
            nombreUnicoAvisoActividad(actividad.id, TipoAvisoActividad.VENCIDA),
            ExistingWorkPolicy.REPLACE,
            invalido
        ).result.get()

        esperarHasta {
            trabajosDe(actividad.id, TipoAvisoActividad.VENCIDA)
                .firstOrNull { it.id == invalido.id }?.state == WorkInfo.State.FAILED
        }
        val actual = requireNotNull(actividadActual(actividad.id))
        assertEquals(EstadoActividad.PENDIENTE, actual.estado)
        assertEquals(actividad.fechaLimite, actual.fechaLimite)
        assertNull(actual.horaLimite)
    }

    @Test
    fun workerNoModificaLaActividadAlMostrarLaNotificacion() = runBlocking {
        val actividad = crearActividad(fechaLimite = LocalDate.now(), horaLimite = LocalTime.of(23, 59))
        // Aseguramos que el aviso vencida exista para poder dispararlo.
        val aviso = AvisoVencimientoActividad(
            tipo = TipoAvisoActividad.VENCIDA,
            fechaHoraDisparo = LocalDateTime.now(),
            fechaLimite = actividad.fechaLimite!!,
            horaLimite = actividad.horaLimite
        )
        val trabajo = OneTimeWorkRequestBuilder<AvisoVencimientoActividadWorker>()
            .setInputData(AvisoVencimientoActividadWorker.datosEntrada(actividad.id, aviso))
            .build()
        workManager.enqueueUniqueWork(
            nombreUnicoAvisoActividad(actividad.id, aviso.tipo),
            ExistingWorkPolicy.REPLACE,
            trabajo
        ).result.get()
        esperarHasta {
            trabajosDe(actividad.id, aviso.tipo)
                .firstOrNull { it.id == trabajo.id }?.state == WorkInfo.State.SUCCEEDED
        }

        val actual = requireNotNull(actividadActual(actividad.id))
        assertEquals(actividad, actual)
    }
}
