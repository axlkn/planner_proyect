package com.example.planner.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.planner.data.model.EstadoSesion
import com.example.planner.data.model.Sesion
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

/**
 * Prueba instrumentada de la migración 7 -> 8 contra SQLite real:
 * se agrega la columna nullable `avisoFinalizacionEn` a `sesiones` sin tocar
 * los datos existentes (quedan con NULL = sin aviso pendiente). Room valida el
 * esquema v8 al abrir.
 */
@RunWith(AndroidJUnit4::class)
class Migracion7a8Test {

    private val contexto: Context get() = ApplicationProvider.getApplicationContext()
    private val nombreBase = "migracion_7_8_test.db"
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

    private fun crearBaseV7() {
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
                "CREATE TABLE IF NOT EXISTS `bloques_de_clase` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `cursoId` INTEGER NOT NULL, `diaSemana` TEXT NOT NULL, `horaInicio` TEXT NOT NULL, `horaFin` TEXT NOT NULL, `modalidad` TEXT, FOREIGN KEY(`cursoId`) REFERENCES `cursos`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_bloques_de_clase_cursoId` ON `bloques_de_clase` (`cursoId`)"
            )
            sqlite.execSQL(
                "INSERT INTO `disponibilidad_habitual` (`diaSemana`, `noDisponible`) VALUES ('LUNES', 0), ('MARTES', 0), ('MIERCOLES', 0), ('JUEVES', 0), ('VIERNES', 0), ('SABADO', 0), ('DOMINGO', 0)"
            )
            // Datos v7: una actividad y una sesión EN_MARCHA que deben sobrevivir
            // intactas y quedar sin aviso pendiente tras la migración.
            sqlite.execSQL(
                "INSERT INTO `actividades` (`id`, `nombre`, `tipo`, `prioridad`, `estado`, `progreso`) VALUES (1, 'Informe', 'TAREA', 'MEDIA', 'EN_PROGRESO', 40)"
            )
            sqlite.execSQL(
                "INSERT INTO `sesiones` (`id`, `actividadId`, `duracionPlanificadaMinutos`, `estado`, `horaInicioReal`, `horaFinEsperada`, `tiempoTrabajadoMinutos`, `inicioTramoActual`, `progreso`) VALUES (1, 1, 45, 'EN_MARCHA', '2026-12-21T10:00', '2026-12-21T10:45', 0, '2026-12-21T10:00', 40)"
            )
            sqlite.version = 7
        } finally {
            sqlite.close()
        }
    }

    private fun abrirMigrada(): AppDatabase = Room.databaseBuilder(
        contexto,
        AppDatabase::class.java,
        nombreBase
    )
        .addMigrations(AppDatabase.MIGRACION_7_8, AppDatabase.MIGRACION_8_9)
        .allowMainThreadQueries()
        .build()
        .also { db = it }

    @Test
    fun migracion7a8_agregaColumnaNullableYConservaLosDatos() = runBlocking {
        crearBaseV7()
        val base = abrirMigrada()

        val columnas = mutableListOf<String>()
        base.openHelper.readableDatabase.query("PRAGMA table_info(`sesiones`)").use { cursor ->
            val nombreIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) columnas += cursor.getString(nombreIndex)
        }
        assertTrue("avisoFinalizacionEn debe existir", "avisoFinalizacionEn" in columnas)
        assertTrue("progreso debe permanecer", "progreso" in columnas)

        val existente = base.sesionDao().getSesionById(1L)!!
        assertEquals(EstadoSesion.EN_MARCHA, existente.estado)
        assertEquals(45, existente.duracionPlanificadaMinutos)
        assertEquals(LocalDateTime.of(2026, 12, 21, 10, 45), existente.horaFinEsperada)
        assertNull(existente.avisoFinalizacionEn)

        // La columna nueva persiste valores ISO y acepta NULL en inserciones.
        val aviso = LocalDateTime.of(2026, 12, 21, 11, 0)
        val nuevaId = base.sesionDao().insertSesion(
            Sesion(actividadId = 1L, estado = EstadoSesion.EN_MARCHA, avisoFinalizacionEn = aviso)
        )
        assertEquals(aviso, base.sesionDao().getSesionById(nuevaId)?.avisoFinalizacionEn)
        assertEquals(2L, nuevaId)
    }
}
