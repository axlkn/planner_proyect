package com.example.planner.data

import com.example.planner.data.model.Actividad
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.Sesion
import com.example.planner.data.model.Subtarea
import com.example.planner.data.model.TipoActividad
import com.example.planner.viewmodel.FakeActividadDao
import com.example.planner.viewmodel.FakeBloqueDeClaseDao
import com.example.planner.viewmodel.FakeCicloDao
import com.example.planner.viewmodel.FakeCursoDao
import com.example.planner.viewmodel.FakeDisponibilidadExcepcionDao
import com.example.planner.viewmodel.FakeDisponibilidadHabitualDao
import com.example.planner.viewmodel.FakePlannerDatabase
import com.example.planner.viewmodel.FakeSesionDao
import com.example.planner.viewmodel.FakeSubtareaDao
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime

/**
 * Pruebas de integración (repositorio + base falsa) del progreso automático
 * basado en unidades, los pesos equitativos/personalizados y las invariantes
 * de estado. La lógica pura de cálculo se prueba en ProgresoUnidadesTest.
 */
class ProgresoRepositoryTest {

    private lateinit var db: FakePlannerDatabase
    private lateinit var repositorio: PlannerRepository

    @Before
    fun setUp() {
        db = FakePlannerDatabase()
        repositorio = PlannerRepository(
            FakeCicloDao(db),
            FakeCursoDao(db),
            FakeActividadDao(db),
            FakeSubtareaDao(db),
            FakeSesionDao(db),
            FakeDisponibilidadHabitualDao(db),
            FakeDisponibilidadExcepcionDao(db),
            FakeBloqueDeClaseDao(db)
        )
    }

    private suspend fun actividad(id: Long): Actividad = repositorio.getActividadById(id)!!
    private suspend fun subtarea(id: Long): Subtarea = repositorio.getSubtareaById(id)!!
    private fun sesion(id: Long): Sesion = db.sesiones.value.first { it.id == id }

    // ------------------------------------------------------------ Modo equitativo

    @Test
    fun `modo equitativo reparte el 100 por igual entre subtareas y sesiones directas`() = runBlocking {
        val act = db.sembrarActividad("Informe")
        val sub1 = db.sembrarSubtarea(act.id, "A", progreso = 20)
        val sub2 = db.sembrarSubtarea(act.id, "B", progreso = 80)
        val directa = db.sembrarSesion(actividadId = act.id, progreso = 50)

        repositorio.actualizarPesosActividad(act.id, PesosActividad())

        // (20 + 80 + 50) / 3 = 50, sin guardar pesos explícitos.
        assertEquals(50, actividad(act.id).progreso)
        assertNull(subtarea(sub1.id).pesoPorcentual)
        assertNull(subtarea(sub2.id).pesoPorcentual)
        assertNull(sesion(directa.id).pesoPorcentual)
    }

    @Test
    fun `una subtarea usa sus sesiones y la actividad usa la subtarea como una sola unidad`() = runBlocking {
        val act = db.sembrarActividad("Informe")
        val sub = db.sembrarSubtarea(act.id, "A")
        db.sembrarSesion(subtareaId = sub.id, progreso = 100)
        db.sembrarSesion(subtareaId = sub.id, progreso = 0)
        db.sembrarSesion(actividadId = act.id, progreso = 100)

        repositorio.actualizarPesosSubtarea(sub.id, emptyMap())

        // La subtarea promedia sus 2 sesiones: 50. La actividad tiene 2 unidades
        // (la subtarea al 50 y la sesión directa al 100), no 3: 75.
        assertEquals(50, subtarea(sub.id).progreso)
        assertEquals(75, actividad(act.id).progreso)
    }

    @Test
    fun `agregar una unidad en modo equitativo no abre dialogo y recalcula en vivo`() = runBlocking {
        val act = db.sembrarActividad("Informe")
        db.sembrarSubtarea(act.id, "A", progreso = 100)

        val nuevaId = repositorio.insertSubtarea(
            Subtarea(
                actividadId = act.id,
                nombre = "B",
                prioridad = PrioridadActividad.MEDIA,
                progreso = 0
            )
        )

        assertEquals(50, actividad(act.id).progreso)
        assertNull(subtarea(nuevaId).pesoPorcentual)
    }

    // ---------------------------------------------------------- Modo personalizado

    @Test
    fun `modo personalizado calcula la suma ponderada de las unidades`() = runBlocking {
        val act = db.sembrarActividad("Informe")
        db.sembrarSubtarea(act.id, "A", progreso = 50, pesoPorcentual = 70)
        db.sembrarSesion(actividadId = act.id, progreso = 100, pesoPorcentual = 30)

        repositorio.actualizarPesosActividad(act.id, PesosActividad())

        // 70 % * 50 + 30 % * 100 = 35 + 30 = 65
        assertEquals(65, actividad(act.id).progreso)
    }

    @Test
    fun `pesos personalizados invalidos se rechazan sin escribir nada`() = runBlocking {
        val act = db.sembrarActividad("Informe", progreso = 77)
        val sub1 = db.sembrarSubtarea(act.id, "A", progreso = 100, pesoPorcentual = 60)
        val sub2 = db.sembrarSubtarea(act.id, "B", progreso = 0, pesoPorcentual = 30)

        // Suma 90: inválida.
        assertThrows(PesosInvalidosException::class.java) {
            runBlocking { repositorio.actualizarPesosActividad(act.id, PesosActividad()) }
        }
        assertEquals(60, subtarea(sub1.id).pesoPorcentual)
        assertEquals(30, subtarea(sub2.id).pesoPorcentual)
        assertEquals(77, actividad(act.id).progreso)

        // Ajuste explícito que tampoco suma 100: inválido y atómico.
        assertThrows(PesosInvalidosException::class.java) {
            runBlocking {
                repositorio.actualizarPesosActividad(
                    act.id,
                    PesosActividad(porSubtarea = mapOf(sub1.id to 70, sub2.id to 20))
                )
            }
        }
        assertEquals(60, subtarea(sub1.id).pesoPorcentual)
        assertEquals(30, subtarea(sub2.id).pesoPorcentual)

        // Un peso explícito y otro vacío -> modo personalizado incompleto.
        assertThrows(PesosInvalidosException::class.java) {
            runBlocking {
                repositorio.actualizarPesosActividad(
                    act.id,
                    PesosActividad(porSubtarea = mapOf(sub1.id to 100, sub2.id to null))
                )
            }
        }
        assertEquals(60, subtarea(sub1.id).pesoPorcentual)
        assertEquals(30, subtarea(sub2.id).pesoPorcentual)

        // Ajuste válido: se guarda y recalcula.
        repositorio.actualizarPesosActividad(
            act.id,
            PesosActividad(porSubtarea = mapOf(sub1.id to 70, sub2.id to 30))
        )
        assertEquals(70, subtarea(sub1.id).pesoPorcentual)
        assertEquals(30, subtarea(sub2.id).pesoPorcentual)
        assertEquals(70, actividad(act.id).progreso)
    }

    @Test
    fun `agregar una unidad en modo personalizado exige ajustar los pesos existentes`() = runBlocking {
        val act = db.sembrarActividad("Informe")
        val sub1 = db.sembrarSubtarea(act.id, "A", progreso = 50, pesoPorcentual = 100)
        val nueva = Subtarea(
            actividadId = act.id,
            nombre = "B",
            prioridad = PrioridadActividad.MEDIA,
            progreso = 0,
            pesoPorcentual = 20
        )

        // La nueva unidad tiene peso 20, pero la existente sigue con 100 -> 120.
        assertThrows(PesosInvalidosException::class.java) {
            runBlocking { repositorio.insertSubtarea(nueva) }
        }
        assertEquals(1, db.subtareas.value.size)

        // Ajuste atómico: existente a 80, nueva con 20 -> 100.
        val nuevaId = repositorio.insertSubtareaConPesos(
            nueva,
            PesosActividad(porSubtarea = mapOf(sub1.id to 80))
        )
        assertEquals(2, db.subtareas.value.size)
        assertEquals(80, subtarea(sub1.id).pesoPorcentual)
        assertEquals(20, subtarea(nuevaId).pesoPorcentual)
        // 80 % * 50 + 20 % * 0 = 40
        assertEquals(40, actividad(act.id).progreso)
    }

    @Test
    fun `eliminar una unidad en modo personalizado exige que las restantes sumen 100`() = runBlocking {
        val act = db.sembrarActividad("Informe")
        val sub1 = db.sembrarSubtarea(act.id, "A", progreso = 100, pesoPorcentual = 60)
        val sub2 = db.sembrarSubtarea(act.id, "B", progreso = 0, pesoPorcentual = 40)
        repositorio.actualizarPesosActividad(act.id, PesosActividad())
        assertEquals(60, actividad(act.id).progreso)

        // Al quedar solo A con 60 %, el grupo personalizado es inválido.
        assertThrows(PesosInvalidosException::class.java) {
            runBlocking { repositorio.eliminarSubtarea(sub2) }
        }
        assertEquals(2, db.subtareas.value.size)

        repositorio.eliminarSubtareaConPesos(
            sub2,
            PesosActividad(porSubtarea = mapOf(sub1.id to 100))
        )
        assertEquals(listOf(sub1.id), db.subtareas.value.map { it.id })
        assertEquals(100, subtarea(sub1.id).pesoPorcentual)
        assertEquals(100, actividad(act.id).progreso)
    }

    // --------------------------------------------------- Progreso de sesiones

    @Test
    fun `pausar con progreso declarado sobrescribe la sesion y recalcula subtarea y actividad`() = runBlocking {
        val act = db.sembrarActividad("Informe", estado = EstadoActividad.PENDIENTE)
        val sub = db.sembrarSubtarea(
            act.id,
            "A",
            estado = EstadoActividad.EN_PROGRESO,
            pesoPorcentual = 100
        )
        val s1 = repositorio.insertSesion(Sesion(subtareaId = sub.id))
        val s2 = repositorio.insertSesion(Sesion(subtareaId = sub.id))
        val inicio = LocalDateTime.of(2026, 12, 21, 10, 0)

        repositorio.iniciarSesion(s1, inicio)
        repositorio.pausarSesion(s1, 40, inicio.plusMinutes(10))
        assertEquals(40, sesion(s1).progreso)
        assertEquals(20, subtarea(sub.id).progreso) // (40 + 0) / 2
        assertEquals(20, actividad(act.id).progreso)

        // Pesos personalizados en la subtarea: 25 % y 75 %.
        repositorio.actualizarPesosSubtarea(sub.id, mapOf(s1 to 25, s2 to 75))
        assertEquals(10, subtarea(sub.id).progreso) // 25 % * 40 = 10
        assertEquals(10, actividad(act.id).progreso)

        repositorio.iniciarSesion(s2, inicio.plusMinutes(20))
        repositorio.finalizarSesion(s2, inicio.plusMinutes(30))
        assertEquals(100, sesion(s2).progreso)
        assertEquals(85, subtarea(sub.id).progreso) // 25 % * 40 + 75 % * 100 = 85
        assertEquals(85, actividad(act.id).progreso)
        // El progreso calculado NUNCA cambia el estado.
        assertEquals(EstadoActividad.EN_PROGRESO, subtarea(sub.id).estado)
        assertEquals(EstadoActividad.PENDIENTE, actividad(act.id).estado)
    }

    @Test
    fun `pausar sin declarar progreso conserva el progreso previo de la sesion`() = runBlocking {
        val act = db.sembrarActividad("Informe", estado = EstadoActividad.PENDIENTE)
        val sesionId = repositorio.insertSesion(Sesion(actividadId = act.id))
        val inicio = LocalDateTime.of(2026, 12, 21, 10, 0)

        repositorio.iniciarSesion(sesionId, inicio)
        repositorio.pausarSesion(sesionId, 40, inicio.plusMinutes(10))
        assertEquals(40, sesion(sesionId).progreso)
        assertEquals(40, actividad(act.id).progreso)

        // Blank (null) conserva el progreso previo de 40.
        repositorio.reanudarSesion(sesionId, inicio.plusMinutes(20))
        repositorio.pausarSesion(sesionId, null, inicio.plusMinutes(30))
        val trasBlank = sesion(sesionId)
        assertEquals(40, trasBlank.progreso)
        assertEquals(40, actividad(act.id).progreso)

        // Un nuevo parcial declarado sobrescribe el anterior (no suma).
        repositorio.reanudarSesion(sesionId, inicio.plusMinutes(40))
        repositorio.pausarSesion(sesionId, 70, inicio.plusMinutes(50))
        assertEquals(70, sesion(sesionId).progreso)
        assertEquals(70, actividad(act.id).progreso)

        // Finalizar lleva la sesión a 100 y recalcula, sin completar la actividad.
        repositorio.finalizarSesion(sesionId, inicio.plusMinutes(60))
        assertEquals(100, sesion(sesionId).progreso)
        assertEquals(100, actividad(act.id).progreso)
        assertEquals(EstadoActividad.EN_PROGRESO, actividad(act.id).estado)
    }

    // ------------------------------------------------- Progreso manual y estados

    @Test
    fun `el progreso es manual solo cuando no hay unidades`() = runBlocking {
        val actId = repositorio.insertActividad(
            Actividad(
                nombre = "Manual",
                tipo = TipoActividad.TAREA,
                prioridad = PrioridadActividad.MEDIA,
                progreso = 20
            )
        )
        assertEquals(20, actividad(actId).progreso)
        repositorio.updateActividad(actividad(actId).copy(progreso = 35))
        assertEquals(35, actividad(actId).progreso)

        // Al agregar una subtarea (sin sesiones) su progreso manual es la unidad
        // de la actividad; editar la actividad con unidades ignora el valor manual.
        val subId = repositorio.insertSubtarea(
            Subtarea(
                actividadId = actId,
                nombre = "Sub",
                prioridad = PrioridadActividad.MEDIA,
                progreso = 30
            )
        )
        assertEquals(30, subtarea(subId).progreso)
        assertEquals(30, actividad(actId).progreso)
        repositorio.updateActividad(actividad(actId).copy(progreso = 99))
        assertEquals(30, actividad(actId).progreso)
        repositorio.updateSubtarea(subtarea(subId).copy(progreso = 45))
        assertEquals(45, subtarea(subId).progreso)
        assertEquals(45, actividad(actId).progreso)

        // Al agregar una sesión a la subtarea, su progreso pasa a ser calculado.
        val sesionId = repositorio.insertSesion(Sesion(subtareaId = subId))
        assertEquals(0, subtarea(subId).progreso)
        assertEquals(0, actividad(actId).progreso)
        val inicio = LocalDateTime.of(2026, 12, 21, 10, 0)
        repositorio.iniciarSesion(sesionId, inicio)
        repositorio.pausarSesion(sesionId, 80, inicio.plusMinutes(10))
        assertEquals(80, subtarea(subId).progreso)
        assertEquals(80, actividad(actId).progreso)
        repositorio.updateSubtarea(subtarea(subId).copy(progreso = 99))
        assertEquals(80, subtarea(subId).progreso)

        // Al eliminar la última unidad, el progreso almacenado queda como manual.
        repositorio.eliminarSubtarea(subtarea(subId))
        assertEquals(80, actividad(actId).progreso)
        repositorio.updateActividad(actividad(actId).copy(progreso = 25))
        assertEquals(25, actividad(actId).progreso)
    }

    @Test
    fun `mover una sesion entre subtareas valida origen y destino y recalcula ambos`() = runBlocking {
        val act = db.sembrarActividad("Informe")
        val a = db.sembrarSubtarea(act.id, "A", progreso = 80)
        val b = db.sembrarSubtarea(act.id, "B", progreso = 20)
        val sa = db.sembrarSesion(subtareaId = a.id, progreso = 80, pesoPorcentual = 100)
        val sb = db.sembrarSesion(subtareaId = b.id, progreso = 20, pesoPorcentual = 100)

        // Mover sa con peso 20 al grupo de B (que ya tiene sb con 100) suma 120.
        assertThrows(PesosInvalidosException::class.java) {
            runBlocking {
                repositorio.updateSesion(sa.copy(subtareaId = b.id, pesoPorcentual = 20))
            }
        }
        assertEquals(a.id, sesion(sa.id).subtareaId)
        assertEquals(100, sesion(sb.id).pesoPorcentual)

        // Ajuste atómico: sb baja a 80 y la sesión movida queda con 20.
        repositorio.updateSesionConPesos(
            sa.copy(subtareaId = b.id, pesoPorcentual = 20),
            pesosSubtarea = mapOf(sb.id to 80)
        )
        assertEquals(b.id, sesion(sa.id).subtareaId)
        assertEquals(20, sesion(sa.id).pesoPorcentual)
        assertEquals(80, sesion(sb.id).pesoPorcentual)
        // B: 80 % * 20 + 20 % * 80 = 16 + 16 = 32. A conserva su último
        // progreso almacenado (80) al quedarse sin sesiones.
        assertEquals(32, subtarea(b.id).progreso)
        assertEquals(80, subtarea(a.id).progreso)
        // Actividad en modo equitativo: (80 + 32) / 2 = 56.
        assertEquals(56, actividad(act.id).progreso)
    }

    @Test
    fun `no guarda progresos manuales fuera de rango`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repositorio.insertActividad(
                    Actividad(
                        nombre = "Inválida",
                        tipo = TipoActividad.TAREA,
                        prioridad = PrioridadActividad.MEDIA,
                        progreso = 101
                    )
                )
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repositorio.insertSubtarea(
                    Subtarea(
                        actividadId = 1L,
                        nombre = "Inválida",
                        prioridad = PrioridadActividad.MEDIA,
                        progreso = -1
                    )
                )
            }
        }
    }
}
