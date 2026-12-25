package com.example.planner.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.planner.data.dao.ActividadDao
import com.example.planner.data.dao.BloqueDeClaseDao
import com.example.planner.data.dao.CicloDao
import com.example.planner.data.dao.CursoDao
import com.example.planner.data.dao.DisponibilidadExcepcionDao
import com.example.planner.data.dao.DisponibilidadHabitualDao
import com.example.planner.data.dao.SesionDao
import com.example.planner.data.dao.SubtareaDao
import com.example.planner.data.model.Actividad
import com.example.planner.data.model.BloqueDeClase
import com.example.planner.data.model.CicloAcademico
import com.example.planner.data.model.Curso
import com.example.planner.data.model.DisponibilidadExcepcion
import com.example.planner.data.model.DisponibilidadHabitual
import com.example.planner.data.model.IntervaloExcepcion
import com.example.planner.data.model.IntervaloHabitual
import com.example.planner.data.model.Sesion
import com.example.planner.data.model.Subtarea

/**
 * Base de datos Room. Agrupa las diez entidades, sus DAOs y los conversores
 * de tipos (LocalDate/LocalTime/LocalDateTime <-> TEXT ISO).
 *
 * La instancia se crea una sola vez en PlannerApplication. Así las pruebas
 * pueden construir una base en memoria con Room.inMemoryDatabaseBuilder sin
 * chocar con un singleton estático.
 *
 * Versiones:
 * - v2: se agregó `subtareas` (Actividad 1:N Subtarea) con [MIGRACION_1_2].
 * - v3: se agregó `sesiones` (Actividad/Subtarea 1:N Sesion) con
 *   [MIGRACION_2_3]. Ninguna migración borra datos: una instalación con v1 o
 *   v2 conserva ciclos, cursos, actividades y subtareas.
 * - v4: se agregó la disponibilidad personal (horario habitual por día de la
 *   semana, excepciones por fecha y sus intervalos) con [MIGRACION_3_4], que
 *   además siembra las 7 filas habituales. Sesiones y calendario conservan sus
 *   datos y consultas.
 * - v5: se agregó el progreso y los pesos porcentuales para el cálculo
 *   automático de Actividad/Subtarea a partir de sus unidades, con
 *   [MIGRACION_4_5]. Las filas existentes conservan sus datos y arrancan con
 *   progreso 0 y sin pesos personalizados (modo equitativo).
 * - v6: se elimina la columna obsoleta `progresoParcial` de `sesiones` con
 *   [MIGRACION_5_6]: `progreso` queda como única fuente de verdad del avance
 *   de una sesión. Las filas existentes conservan todos sus datos (incluido su
 *   `progreso`).
 * - v7: se agrega `bloques_de_clase` (bloques recurrentes por curso) con
 *   [MIGRACION_6_7]. Ninguna migración borra datos: los cursos existentes
 *   simplemente pueden tener cero bloques.
 * - v8: se agrega `avisoFinalizacionEn` (TEXT nullable) a `sesiones` con
 *   [MIGRACION_7_8] para el aviso de fin de sesión (RN-PLA-19/20). Las filas
 *   existentes arrancan con la marca en NULL (sin aviso pendiente).
 * - v9: se agrega `horaLimite` (TEXT nullable) a `actividades` con
 *   [MIGRACION_8_9] para la hora opcional de la fecha límite. Las filas
 *   existentes conservan su fecha límite y quedan con `horaLimite` en NULL
 *   (vence al final de ese día para los avisos de vencimiento).
 *
 * exportSchema = false: no se exporta el historial JSON de esquemas. Las
 * migraciones están escritas a mano y Room las valida contra el esquema
 * generado al abrir la base (si no coinciden, lanza una excepción en lugar de
 * corromper datos).
 */
@Database(
    entities = [
        CicloAcademico::class,
        Curso::class,
        Actividad::class,
        Subtarea::class,
        Sesion::class,
        DisponibilidadHabitual::class,
        IntervaloHabitual::class,
        DisponibilidadExcepcion::class,
        IntervaloExcepcion::class,
        BloqueDeClase::class
    ],
    version = 9,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun cicloDao(): CicloDao
    abstract fun cursoDao(): CursoDao
    abstract fun actividadDao(): ActividadDao
    abstract fun subtareaDao(): SubtareaDao
    abstract fun sesionDao(): SesionDao
    abstract fun disponibilidadHabitualDao(): DisponibilidadHabitualDao
    abstract fun disponibilidadExcepcionDao(): DisponibilidadExcepcionDao
    abstract fun bloqueDeClaseDao(): BloqueDeClaseDao

    companion object {
        /** Nombre del archivo Room en el almacenamiento privado de la app. */
        const val NOMBRE_BASE_DATOS = "planner_database"

        /**
         * Migración 1 -> 2: agrega la tabla de subtareas con su FK a actividades.
         *
         * El SQL debe coincidir EXACTAMENTE con el que Room genera para la
         * entidad [Subtarea] (columnas, tipos, NOT NULL, PK autogenerada, FK con
         * ON DELETE CASCADE e índice). Room compara el esquema resultante con el
         * esperado al abrir la base y falla si hay diferencias.
         */
        val MIGRACION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `subtareas` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `actividadId` INTEGER NOT NULL,
                        `nombre` TEXT NOT NULL,
                        `descripcion` TEXT,
                        `estado` TEXT NOT NULL,
                        `prioridad` TEXT NOT NULL,
                        FOREIGN KEY(`actividadId`) REFERENCES `actividades`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_subtareas_actividadId` " +
                        "ON `subtareas` (`actividadId`)"
                )
            }
        }

        /**
         * Migración 2 -> 3: agrega la tabla de sesiones con dos FK opcionales
         * (actividadId y subtareaId) y sus índices. La regla "una actividad O
         * una subtarea, nunca ambas ni ninguna" no se puede imponer con una
         * restricción simple de Room/SQLite que use FK e índices; se valida en
         * el repositorio antes de guardar.
         */
        val MIGRACION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sesiones` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `actividadId` INTEGER,
                        `subtareaId` INTEGER,
                        `fechaHoraProgramada` TEXT,
                        `duracionPlanificadaMinutos` INTEGER,
                        `estado` TEXT NOT NULL,
                        `horaInicioReal` TEXT,
                        `horaFinEsperada` TEXT,
                        `tiempoTrabajadoMinutos` INTEGER NOT NULL,
                        `progresoParcial` INTEGER,
                        `inicioTramoActual` TEXT,
                        FOREIGN KEY(`actividadId`) REFERENCES `actividades`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`subtareaId`) REFERENCES `subtareas`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sesiones_actividadId` " +
                        "ON `sesiones` (`actividadId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sesiones_subtareaId` " +
                        "ON `sesiones` (`subtareaId`)"
                )
            }
        }

        /**
         * Migración 3 -> 4: agrega las cuatro tablas de disponibilidad
         * personal (horario habitual por día de la semana, excepciones por
         * fecha y sus intervalos) con sus FK ON DELETE CASCADE e índices
         * únicos/ordinarios, y siembra las 7 filas habituales. El SQL coincide
         * con el esquema que Room genera para las entidades de
         * `data/model/Disponibilidad.kt`.
         */
        val MIGRACION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `disponibilidad_habitual` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `diaSemana` TEXT NOT NULL,
                        `noDisponible` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_disponibilidad_habitual_diaSemana` " +
                        "ON `disponibilidad_habitual` (`diaSemana`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `intervalos_habituales` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `disponibilidadHabitualId` INTEGER NOT NULL,
                        `horaInicio` TEXT NOT NULL,
                        `horaFin` TEXT NOT NULL,
                        FOREIGN KEY(`disponibilidadHabitualId`) REFERENCES `disponibilidad_habitual`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_intervalos_habituales_disponibilidadHabitualId` " +
                        "ON `intervalos_habituales` (`disponibilidadHabitualId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `disponibilidad_excepciones` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `fecha` TEXT NOT NULL,
                        `noDisponible` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_disponibilidad_excepciones_fecha` " +
                        "ON `disponibilidad_excepciones` (`fecha`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `intervalos_excepcion` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `disponibilidadExcepcionId` INTEGER NOT NULL,
                        `horaInicio` TEXT NOT NULL,
                        `horaFin` TEXT NOT NULL,
                        FOREIGN KEY(`disponibilidadExcepcionId`) REFERENCES `disponibilidad_excepciones`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_intervalos_excepcion_disponibilidadExcepcionId` " +
                        "ON `intervalos_excepcion` (`disponibilidadExcepcionId`)"
                )
                db.execSQL(
                    """
                    INSERT INTO `disponibilidad_habitual` (`diaSemana`, `noDisponible`) VALUES
                        ('LUNES', 0),
                        ('MARTES', 0),
                        ('MIERCOLES', 0),
                        ('JUEVES', 0),
                        ('VIERNES', 0),
                        ('SABADO', 0),
                        ('DOMINGO', 0)
                    """.trimIndent()
                )
            }
        }

        /**
         * Migración 4 -> 5: agrega el progreso (0..100) a actividades,
         * subtareas y sesiones, y el peso porcentual opcional a subtareas y
         * sesiones. Las columnas NOT NULL llevan DEFAULT 0 para que las filas
         * existentes sean válidas; los pesos quedan NULL (modo equitativo).
         */
        val MIGRACION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `actividades` ADD COLUMN `progreso` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `subtareas` ADD COLUMN `progreso` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `subtareas` ADD COLUMN `pesoPorcentual` INTEGER"
                )
                db.execSQL(
                    "ALTER TABLE `sesiones` ADD COLUMN `progreso` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `sesiones` ADD COLUMN `pesoPorcentual` INTEGER"
                )
            }
        }

        /**
         * Migración 5 -> 6: elimina la columna `progresoParcial` de `sesiones`
         * (ya no es un campo del modelo; `progreso` es la única fuente de
         * verdad del avance). SQLite no tiene un DROP COLUMN seguro en todas
         * las versiones soportadas, así que se recrea la tabla sin esa columna,
         * se copian los datos existentes (incluido `progreso`) y se recrean los
         * índices. El SQL coincide con el esquema generado por Room para
         * [Sesion].
         */
        val MIGRACION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sesiones_nueva` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `actividadId` INTEGER,
                        `subtareaId` INTEGER,
                        `fechaHoraProgramada` TEXT,
                        `duracionPlanificadaMinutos` INTEGER,
                        `estado` TEXT NOT NULL,
                        `horaInicioReal` TEXT,
                        `horaFinEsperada` TEXT,
                        `tiempoTrabajadoMinutos` INTEGER NOT NULL,
                        `inicioTramoActual` TEXT,
                        `progreso` INTEGER NOT NULL DEFAULT 0,
                        `pesoPorcentual` INTEGER,
                        FOREIGN KEY(`actividadId`) REFERENCES `actividades`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`subtareaId`) REFERENCES `subtareas`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `sesiones_nueva` (
                        `id`, `actividadId`, `subtareaId`, `fechaHoraProgramada`,
                        `duracionPlanificadaMinutos`, `estado`, `horaInicioReal`,
                        `horaFinEsperada`, `tiempoTrabajadoMinutos`,
                        `inicioTramoActual`, `progreso`, `pesoPorcentual`
                    )
                    SELECT
                        `id`, `actividadId`, `subtareaId`, `fechaHoraProgramada`,
                        `duracionPlanificadaMinutos`, `estado`, `horaInicioReal`,
                        `horaFinEsperada`, `tiempoTrabajadoMinutos`,
                        `inicioTramoActual`, `progreso`, `pesoPorcentual`
                    FROM `sesiones`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `sesiones`")
                db.execSQL("ALTER TABLE `sesiones_nueva` RENAME TO `sesiones`")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sesiones_actividadId` " +
                        "ON `sesiones` (`actividadId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_sesiones_subtareaId` " +
                        "ON `sesiones` (`subtareaId`)"
                )
            }
        }

        /**
         * Migración 6 -> 7: agrega la tabla `bloques_de_clase` con FK al curso
         * ON DELETE CASCADE y su índice. El SQL coincide con el esquema generado
         * por Room para [BloqueDeClase]. No transforma ni borra filas previas.
         */
        val MIGRACION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bloques_de_clase` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `cursoId` INTEGER NOT NULL,
                        `diaSemana` TEXT NOT NULL,
                        `horaInicio` TEXT NOT NULL,
                        `horaFin` TEXT NOT NULL,
                        `modalidad` TEXT,
                        FOREIGN KEY(`cursoId`) REFERENCES `cursos`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_bloques_de_clase_cursoId` " +
                        "ON `bloques_de_clase` (`cursoId`)"
                )
            }
        }

        /**
         * Migración 7 -> 8: agrega la columna nullable `avisoFinalizacionEn`
         * a `sesiones` para el aviso de fin de sesión (RN-PLA-19/20). Las
         * sesiones existentes conservan todos sus datos y quedan sin aviso
         * pendiente (NULL).
         */
        val MIGRACION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `sesiones` ADD COLUMN `avisoFinalizacionEn` TEXT"
                )
            }
        }

        /**
         * Migración 8 -> 9: agrega la columna nullable `horaLimite` a
         * `actividades` (hora opcional de la fecha límite). Las actividades
         * existentes conservan todos sus datos y quedan con la hora en NULL
         * (vencimiento al final del día).
         */
        val MIGRACION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `actividades` ADD COLUMN `horaLimite` TEXT"
                )
            }
        }

        /**
         * Lista ordenada de todas las migraciones hasta la versión actual.
         * `PlannerApplication` la registra completa; la prueba de migraciones
         * comprueba que encadene sin huecos. Se declara al final para que las
         * migraciones ya estén inicializadas.
         */
        val MIGRACIONES: Array<Migration> = arrayOf(
            MIGRACION_1_2,
            MIGRACION_2_3,
            MIGRACION_3_4,
            MIGRACION_4_5,
            MIGRACION_5_6,
            MIGRACION_6_7,
            MIGRACION_7_8,
            MIGRACION_8_9
        )
    }
}
