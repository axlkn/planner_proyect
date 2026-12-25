package com.example.planner.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.planner.data.model.EstadoSesion
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prueba instrumentada de la migración 5 -> 6 contra SQLite real:
 * se elimina la columna obsoleta `progresoParcial` de `sesiones` y se conserva
 * intacto el resto de la fila (incluido `progreso`, que pasa a ser la única
 * fuente de verdad del avance de la sesión). Room valida el esquema v6 al abrir.
 */
@RunWith(AndroidJUnit4::class)
class Migracion5a6Test {

    private val contexto: Context get() = ApplicationProvider.getApplicationContext()
    private val nombreBase = "migracion_5_6_test.db"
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

    private fun crearBaseV5() {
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
                "CREATE TABLE IF NOT EXISTS `sesiones` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `actividadId` INTEGER, `subtareaId` INTEGER, `fechaHoraProgramada` TEXT, `duracionPlanificadaMinutos` INTEGER, `estado` TEXT NOT NULL, `horaInicioReal` TEXT, `horaFinEsperada` TEXT, `tiempoTrabajadoMinutos` INTEGER NOT NULL, `progresoParcial` INTEGER, `inicioTramoActual` TEXT, `progreso` INTEGER NOT NULL DEFAULT 0, `pesoPorcentual` INTEGER, FOREIGN KEY(`actividadId`) REFERENCES `actividades`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`subtareaId`) REFERENCES `subtareas`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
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
            // Datos v5: una actividad con subtarea y dos sesiones. En la sesión 1
            // el valor viejo de progresoParcial (40) difiere del progreso real
            // (70): tras migrar solo debe quedar el progreso real.
            sqlite.execSQL(
                "INSERT INTO `actividades` (`id`, `nombre`, `tipo`, `prioridad`, `estado`, `progreso`) VALUES (1, 'Informe', 'TAREA', 'MEDIA', 'EN_PROGRESO', 70)"
            )
            sqlite.execSQL(
                "INSERT INTO `subtareas` (`id`, `actividadId`, `nombre`, `estado`, `prioridad`, `progreso`) VALUES (1, 1, 'Primera', 'EN_PROGRESO', 'MEDIA', 70)"
            )
            sqlite.execSQL(
                "INSERT INTO `sesiones` (`id`, `subtareaId`, `estado`, `tiempoTrabajadoMinutos`, `progresoParcial`, `progreso`, `pesoPorcentual`) VALUES (1, 1, 'PAUSADA', 25, 40, 70, 60)"
            )
            sqlite.execSQL(
                "INSERT INTO `sesiones` (`id`, `actividadId`, `estado`, `tiempoTrabajadoMinutos`, `progresoParcial`, `progreso`) VALUES (2, 1, 'FINALIZADA', 45, 60, 100)"
            )
            sqlite.version = 5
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
            AppDatabase.MIGRACION_5_6,
            AppDatabase.MIGRACION_6_7,
            AppDatabase.MIGRACION_7_8,
            AppDatabase.MIGRACION_8_9
        )
        .allowMainThreadQueries()
        .build()
        .also { db = it }

    @Test
    fun migracion5a6_eliminaProgresoParcialYConservaProgresoYDemasDatos() = runBlocking {
        crearBaseV5()
        val base = abrirMigrada()

        val columnas = mutableListOf<String>()
        base.openHelper.readableDatabase.query("PRAGMA table_info(`sesiones`)").use { cursor ->
            val nombreIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) columnas += cursor.getString(nombreIndex)
        }
        assertFalse("progresoParcial debe eliminarse", "progresoParcial" in columnas)
        assertTrue("progreso debe permanecer", "progreso" in columnas)

        val sesionPausada = base.sesionDao().getSesionById(1L)!!
        assertEquals(EstadoSesion.PAUSADA, sesionPausada.estado)
        assertEquals(25, sesionPausada.tiempoTrabajadoMinutos)
        assertEquals(70, sesionPausada.progreso)
        assertEquals(60, sesionPausada.pesoPorcentual)
        assertEquals(1L, sesionPausada.subtareaId)

        val sesionFinalizada = base.sesionDao().getSesionById(2L)!!
        assertEquals(EstadoSesion.FINALIZADA, sesionFinalizada.estado)
        assertEquals(100, sesionFinalizada.progreso)
        assertEquals(1L, sesionFinalizada.actividadId)

        val indices = mutableListOf<String>()
        base.openHelper.readableDatabase.query("PRAGMA index_list(`sesiones`)").use { cursor ->
            val nombreIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) indices += cursor.getString(nombreIndex)
        }
        assertTrue("index_sesiones_actividadId" in indices)
        assertTrue("index_sesiones_subtareaId" in indices)

        // La tabla migrada sigue admitiendo inserciones con id autogenerado.
        val nuevaId = base.sesionDao().insertSesion(
            com.example.planner.data.model.Sesion(
                actividadId = 1L,
                estado = EstadoSesion.PENDIENTE
            )
        )
        assertEquals(3L, nuevaId)
    }
}
