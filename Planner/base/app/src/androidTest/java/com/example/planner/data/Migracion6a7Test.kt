package com.example.planner.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.planner.data.model.BloqueDeClase
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.ModalidadBloque
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalTime

/**
 * Prueba instrumentada de la migración 6 -> 7 contra SQLite real:
 * se crea `bloques_de_clase` con su índice y FK ON DELETE CASCADE a `cursos`,
 * sin tocar los datos existentes. Los cursos migrados simplemente tienen cero
 * bloques. Room valida el esquema final (v8, incluyendo la migración 7 -> 8)
 * al abrir.
 */
@RunWith(AndroidJUnit4::class)
class Migracion6a7Test {

    private val contexto: Context get() = ApplicationProvider.getApplicationContext()
    private val nombreBase = "migracion_6_7_test.db"
    private var db: AppDatabase? = null

    @Before
    fun limpiarBasePrevia() {
        contexto.deleteDatabase(nombreBase)
    }

    @After
    fun cerrarYLimpiar() {
        db?.close()
        db = null
        contexto.deleteDatabase(nombreBase)
    }

    private fun crearBaseV6() {
        val archivo = contexto.getDatabasePath(nombreBase)
        archivo.parentFile?.mkdirs()
        val sqlite: SQLiteDatabase = SQLiteDatabase.openOrCreateDatabase(archivo, null)
        try {
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `ciclos_academicos` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `nombre` TEXT NOT NULL, `fechaInicio` TEXT NOT NULL, `fechaFin` TEXT NOT NULL)"
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `cursos` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `cicloId` INTEGER NOT NULL, `nombre` TEXT NOT NULL, FOREIGN KEY(`cicloId`) REFERENCES `ciclos_academicos`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            sqlite.execSQL("CREATE INDEX IF NOT EXISTS `index_cursos_cicloId` ON `cursos` (`cicloId`)")
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `actividades` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `nombre` TEXT NOT NULL, `descripcion` TEXT, `tipo` TEXT NOT NULL, `cursoId` INTEGER, `fechaLimite` TEXT, `prioridad` TEXT NOT NULL, `esfuerzoEstimado` REAL, `estado` TEXT NOT NULL, `progreso` INTEGER NOT NULL DEFAULT 0, FOREIGN KEY(`cursoId`) REFERENCES `cursos`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_actividades_cursoId` ON `actividades` (`cursoId`)"
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `subtareas` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `actividadId` INTEGER NOT NULL, `nombre` TEXT NOT NULL, `descripcion` TEXT, `estado` TEXT NOT NULL, `prioridad` TEXT NOT NULL, `progreso` INTEGER NOT NULL DEFAULT 0, `pesoPorcentual` INTEGER, FOREIGN KEY(`actividadId`) REFERENCES `actividades`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_subtareas_actividadId` ON `subtareas` (`actividadId`)"
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `sesiones` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `actividadId` INTEGER, `subtareaId` INTEGER, `fechaHoraProgramada` TEXT, `duracionPlanificadaMinutos` INTEGER, `estado` TEXT NOT NULL, `horaInicioReal` TEXT, `horaFinEsperada` TEXT, `tiempoTrabajadoMinutos` INTEGER NOT NULL, `inicioTramoActual` TEXT, `progreso` INTEGER NOT NULL DEFAULT 0, `pesoPorcentual` INTEGER, FOREIGN KEY(`actividadId`) REFERENCES `actividades`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`subtareaId`) REFERENCES `subtareas`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_sesiones_actividadId` ON `sesiones` (`actividadId`)"
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_sesiones_subtareaId` ON `sesiones` (`subtareaId`)"
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `disponibilidad_habitual` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `diaSemana` TEXT NOT NULL, `noDisponible` INTEGER NOT NULL)"
            )
            sqlite.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_disponibilidad_habitual_diaSemana` ON `disponibilidad_habitual` (`diaSemana`)"
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `intervalos_habituales` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `disponibilidadHabitualId` INTEGER NOT NULL, `horaInicio` TEXT NOT NULL, `horaFin` TEXT NOT NULL, FOREIGN KEY(`disponibilidadHabitualId`) REFERENCES `disponibilidad_habitual`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_intervalos_habituales_disponibilidadHabitualId` ON `intervalos_habituales` (`disponibilidadHabitualId`)"
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `disponibilidad_excepciones` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fecha` TEXT NOT NULL, `noDisponible` INTEGER NOT NULL)"
            )
            sqlite.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_disponibilidad_excepciones_fecha` ON `disponibilidad_excepciones` (`fecha`)"
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `intervalos_excepcion` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `disponibilidadExcepcionId` INTEGER NOT NULL, `horaInicio` TEXT NOT NULL, `horaFin` TEXT NOT NULL, FOREIGN KEY(`disponibilidadExcepcionId`) REFERENCES `disponibilidad_excepciones`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_intervalos_excepcion_disponibilidadExcepcionId` ON `intervalos_excepcion` (`disponibilidadExcepcionId`)"
            )
            sqlite.execSQL(
                "INSERT INTO `disponibilidad_habitual` (`diaSemana`, `noDisponible`) VALUES ('LUNES', 0), ('MARTES', 0), ('MIERCOLES', 0), ('JUEVES', 0), ('VIERNES', 0), ('SABADO', 0), ('DOMINGO', 0)"
            )
            // Datos v6: un ciclo, un curso y una actividad que deben sobrevivir
            // intactos a la migración.
            sqlite.execSQL(
                "INSERT INTO `ciclos_academicos` (`id`, `nombre`, `fechaInicio`, `fechaFin`) VALUES (1, '2026-I', '2026-03-01', '2026-07-15')"
            )
            sqlite.execSQL(
                "INSERT INTO `cursos` (`id`, `cicloId`, `nombre`) VALUES (1, 1, 'Álgebra')"
            )
            sqlite.execSQL(
                "INSERT INTO `actividades` (`id`, `nombre`, `tipo`, `cursoId`, `prioridad`, `estado`, `progreso`) VALUES (1, 'Informe', 'TAREA', 1, 'MEDIA', 'PENDIENTE', 0)"
            )
            sqlite.version = 6
        } finally {
            sqlite.close()
        }
    }

    private fun abrirMigrada(): AppDatabase = Room.databaseBuilder(
        contexto,
        AppDatabase::class.java,
        nombreBase
    )
        .addMigrations(
            AppDatabase.MIGRACION_6_7,
            AppDatabase.MIGRACION_7_8,
            AppDatabase.MIGRACION_8_9
        )
        .allowMainThreadQueries()
        .build()
        .also { db = it }

    @Test
    fun migracion6a7_creaTablaIndiceYConservaLosDatos() = runBlocking {
        crearBaseV6()
        val base = abrirMigrada()

        val columnas = mutableListOf<String>()
        base.openHelper.readableDatabase.query("PRAGMA table_info(`bloques_de_clase`)").use { cursor ->
            val nombreIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) columnas += cursor.getString(nombreIndex)
        }
        assertEquals(
            listOf("id", "cursoId", "diaSemana", "horaInicio", "horaFin", "modalidad"),
            columnas
        )

        val indices = mutableListOf<String>()
        base.openHelper.readableDatabase.query("PRAGMA index_list(`bloques_de_clase`)").use { cursor ->
            val nombreIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) indices += cursor.getString(nombreIndex)
        }
        assertTrue("index_bloques_de_clase_cursoId" in indices)

        // Los datos existentes siguen ahí y el curso migrado no tiene bloques.
        assertNotNull(base.cicloDao().getCicloById(1L))
        assertEquals("Álgebra", base.cursoDao().getCursoById(1L)?.nombre)
        assertNotNull(base.actividadDao().getActividadById(1L))
        assertTrue(base.bloqueDeClaseDao().getBloquesDeCurso(1L).isEmpty())

        // La tabla nueva admite inserciones con id autogenerado y conserva enums,
        // horas y modalidad opcional.
        val bloque = BloqueDeClase(
            cursoId = 1L,
            diaSemana = DiaSemana.MIERCOLES,
            horaInicio = LocalTime.of(10, 0),
            horaFin = LocalTime.of(12, 0),
            modalidad = ModalidadBloque.VIRTUAL
        )
        val id = base.bloqueDeClaseDao().insertBloque(bloque)
        assertEquals(bloque.copy(id = id), base.bloqueDeClaseDao().getBloqueById(id))

        val conContexto = base.bloqueDeClaseDao()
            .observarBloquesConContextoEnRango(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 7, 15))
            .first()
        assertEquals(1, conContexto.size)
        assertEquals("Álgebra", conContexto.single().nombreCurso)
        assertEquals(LocalDate.of(2026, 3, 1), conContexto.single().fechaInicioCiclo)
        assertEquals(LocalDate.of(2026, 7, 15), conContexto.single().fechaFinCiclo)
    }

    @Test
    fun migracion6a7_fkRechazaCursoInexistenteYBorraEnCascada() = runBlocking {
        crearBaseV6()
        val base = abrirMigrada()

        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking {
                base.bloqueDeClaseDao().insertBloque(
                    BloqueDeClase(
                        cursoId = 999L,
                        diaSemana = DiaSemana.LUNES,
                        horaInicio = LocalTime.of(8, 0),
                        horaFin = LocalTime.of(9, 0)
                    )
                )
            }
        }

        val id = base.bloqueDeClaseDao().insertBloque(
            BloqueDeClase(
                cursoId = 1L,
                diaSemana = DiaSemana.LUNES,
                horaInicio = LocalTime.of(8, 0),
                horaFin = LocalTime.of(9, 0)
            )
        )
        base.openHelper.writableDatabase.execSQL("DELETE FROM `cursos` WHERE `id` = 1")
        assertNull(base.bloqueDeClaseDao().getBloqueById(id))
        assertTrue(base.bloqueDeClaseDao().getBloquesConContexto().isEmpty())
    }
}
