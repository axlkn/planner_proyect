package com.example.planner.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.planner.data.model.Actividad
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.TipoActividad
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Prueba instrumentada de la migración 4 -> 5 contra una base SQLite REAL.
 *
 * Construye a mano el esquema v4 (sin las columnas de progreso/peso), inserta
 * filas y abre la base con Room aplicando [AppDatabase.MIGRACION_4_5] y
 * [AppDatabase.MIGRACION_5_6] hasta la versión actual v6; Room valida el
 * esquema resultante contra el generado para v6. Además se comprueba que las
 * filas existentes conservan sus datos, que ya no existe la columna
 * `progresoParcial` y que el cálculo automático funciona sobre la base migrada.
 */
@RunWith(AndroidJUnit4::class)
class Migracion4a5Test {

    private val contexto: Context get() = ApplicationProvider.getApplicationContext()
    private val nombreBase = "migracion_4_5_test.db"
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

    private fun crearBaseV4() {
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
                "CREATE TABLE IF NOT EXISTS `actividades` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `nombre` TEXT NOT NULL, `descripcion` TEXT, `tipo` TEXT NOT NULL, `cursoId` INTEGER, `fechaLimite` TEXT, `prioridad` TEXT NOT NULL, `esfuerzoEstimado` REAL, `estado` TEXT NOT NULL, FOREIGN KEY(`cursoId`) REFERENCES `cursos`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_actividades_cursoId` ON `actividades` (`cursoId`)"
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `subtareas` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `actividadId` INTEGER NOT NULL, `nombre` TEXT NOT NULL, `descripcion` TEXT, `estado` TEXT NOT NULL, `prioridad` TEXT NOT NULL, FOREIGN KEY(`actividadId`) REFERENCES `actividades`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
            )
            sqlite.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_subtareas_actividadId` ON `subtareas` (`actividadId`)"
            )
            sqlite.execSQL(
                "CREATE TABLE IF NOT EXISTS `sesiones` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `actividadId` INTEGER, `subtareaId` INTEGER, `fechaHoraProgramada` TEXT, `duracionPlanificadaMinutos` INTEGER, `estado` TEXT NOT NULL, `horaInicioReal` TEXT, `horaFinEsperada` TEXT, `tiempoTrabajadoMinutos` INTEGER NOT NULL, `progresoParcial` INTEGER, `inicioTramoActual` TEXT, FOREIGN KEY(`actividadId`) REFERENCES `actividades`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`subtareaId`) REFERENCES `subtareas`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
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
            // Datos previos a la migración: una actividad con subtarea y una
            // sesión directa (las sesiones se asocian a una u otra).
            sqlite.execSQL(
                "INSERT INTO `actividades` (`id`, `nombre`, `tipo`, `prioridad`, `estado`) VALUES (1, 'Informe', 'TAREA', 'MEDIA', 'EN_PROGRESO')"
            )
            sqlite.execSQL(
                "INSERT INTO `subtareas` (`id`, `actividadId`, `nombre`, `estado`, `prioridad`) VALUES (1, 1, 'Primera', 'PENDIENTE', 'MEDIA')"
            )
            sqlite.execSQL(
                "INSERT INTO `sesiones` (`id`, `subtareaId`, `estado`, `tiempoTrabajadoMinutos`) VALUES (1, 1, 'PENDIENTE', 0)"
            )
            sqlite.execSQL(
                "INSERT INTO `sesiones` (`id`, `actividadId`, `estado`, `tiempoTrabajadoMinutos`) VALUES (2, 1, 'PENDIENTE', 0)"
            )
            sqlite.version = 4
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
            AppDatabase.MIGRACION_4_5,
            AppDatabase.MIGRACION_5_6,
            AppDatabase.MIGRACION_6_7,
            AppDatabase.MIGRACION_7_8,
            AppDatabase.MIGRACION_8_9
        )
        .allowMainThreadQueries()
        .build()
        .also { db = it }

    @Test
    fun migracionesRegistradas_encadenanTodasLasVersionesHastaLaActual() {
        assertEquals(
            listOf(1 to 2, 2 to 3, 3 to 4, 4 to 5, 5 to 6, 6 to 7, 7 to 8, 8 to 9),
            AppDatabase.MIGRACIONES.map { it.startVersion to it.endVersion }
        )
    }

    @Test
    fun migracion4a5_conservaDatosYAplicaDefaultsYRecalculaProgreso() = runBlocking {
        crearBaseV4()
        val base = abrirMigrada()

        // La migración 5 -> 6 eliminó la columna obsoleta de sesiones.
        val columnasSesiones = mutableListOf<String>()
        base.openHelper.readableDatabase.query("PRAGMA table_info(`sesiones`)").use { cursor ->
            val nombreIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) columnasSesiones += cursor.getString(nombreIndex)
        }
        assertTrue("progresoParcial no debe existir en v6", "progresoParcial" !in columnasSesiones)
        assertTrue("progreso debe conservarse en v6", "progreso" in columnasSesiones)

        // Filas existentes: conservan sus datos y arrancan con progreso 0 / peso null.
        val actividad = base.actividadDao().getActividadById(1L)!!
        val subtarea = base.subtareaDao().getSubtareaById(1L)!!
        val sesionSubtarea = base.sesionDao().getSesionById(1L)!!
        val sesionDirecta = base.sesionDao().getSesionById(2L)!!
        assertEquals("Informe", actividad.nombre)
        assertEquals(0, actividad.progreso)
        assertEquals("Primera", subtarea.nombre)
        assertEquals(0, subtarea.progreso)
        assertNull(subtarea.pesoPorcentual)
        assertEquals(0, sesionSubtarea.progreso)
        assertNull(sesionSubtarea.pesoPorcentual)
        assertEquals(0, sesionDirecta.progreso)

        val repositorio = PlannerRepository(
            base.cicloDao(),
            base.cursoDao(),
            base.actividadDao(),
            base.subtareaDao(),
            base.sesionDao(),
            base.disponibilidadHabitualDao(),
            base.disponibilidadExcepcionDao(),
            base.bloqueDeClaseDao()
        )

        // Los campos nuevos aceptan escritura y el cálculo funciona tras migrar:
        // la sesión directa se pausa declarando 50 % de progreso y se fijan
        // pesos personalizados 60/40 entre la subtarea y la sesión directa.
        repositorio.iniciarSesion(2L, ahora)
        repositorio.pausarSesion(2L, 50, ahora.plusMinutes(10))
        assertEquals(50, base.sesionDao().getSesionById(2L)!!.progreso)
        // La subtarea tiene una sesión (al 0 %), así que su progreso es
        // calculado: sigue en 0 aunque se intente guardar uno manual.
        repositorio.updateSubtarea(subtarea.copy(progreso = 40))
        assertEquals(0, base.subtareaDao().getSubtareaById(1L)!!.progreso)
        repositorio.actualizarPesosActividad(
            1L,
            PesosActividad(
                porSubtarea = mapOf(1L to 60),
                porSesion = mapOf(2L to 40)
            )
        )
        val subtareaMigrada = base.subtareaDao().getSubtareaById(1L)!!
        assertEquals(0, subtareaMigrada.progreso)
        assertEquals(60, subtareaMigrada.pesoPorcentual)
        assertEquals(40, base.sesionDao().getSesionById(2L)!!.pesoPorcentual)
        // Actividad: 60 % * 0 + 40 % * 50 = 20.
        assertEquals(20, base.actividadDao().getActividadById(1L)!!.progreso)
        assertEquals(EstadoActividad.EN_PROGRESO, base.actividadDao().getActividadById(1L)!!.estado)

        // Una entidad nueva con los campos nuevos también se guarda bien.
        val nuevaId = repositorio.insertActividad(
            Actividad(
                nombre = "Nueva tras migrar",
                tipo = TipoActividad.TAREA,
                prioridad = PrioridadActividad.MEDIA,
                progreso = 25
            )
        )
        assertEquals(25, base.actividadDao().getActividadById(nuevaId)!!.progreso)
    }

    private val ahora = java.time.LocalDateTime.of(2026, 12, 22, 10, 0)
}
