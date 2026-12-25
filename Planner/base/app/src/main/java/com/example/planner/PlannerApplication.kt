package com.example.planner

import android.app.Application
import androidx.room.Room
import androidx.work.Configuration
import com.example.planner.data.AppDatabase
import com.example.planner.data.PlannerRepository
import com.example.planner.data.preferencias.PreferenciasNotificaciones
import com.example.planner.data.preferencias.PreferenciasTema
import com.example.planner.notifications.NotificationHelper
import com.example.planner.work.PlannerWorkerFactory
import com.example.planner.work.WorkManagerProgramadorTransicionSesion

/**
 * Application = punto de entrada del proceso. Aquí se construyen una sola vez
 * la base de datos y el repositorio (inyección de dependencias manual).
 *
 * Es la alternativa sencilla a Hilt/Dagger para un proyecto de aprendizaje:
 * los ViewModels reciben el repositorio por constructor y las pruebas pueden
 * pasarles otro.
 *
 * Implementa [Configuration.Provider] para que WorkManager se inicialice bajo
 * demanda con [PlannerWorkerFactory] y pueda inyectar el repositorio en
 * [com.example.planner.work.TransicionSesionWorker]. El inicializador
 * automático de WorkManager se desactiva en el manifiesto. La lambda del
 * proveedor es perezosa: no construye el repositorio durante la inicialización.
 */
class PlannerApplication : Application(), Configuration.Provider {

    override fun onCreate() {
        super.onCreate()
        // Los canales deben existir antes de cualquier notificación; es idempotente.
        NotificationHelper.crearCanalSesiones(this)
        NotificationHelper.crearCanalActividades(this)
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(PlannerWorkerFactory { repository })
            .build()

    val database: AppDatabase by lazy {
        Room.databaseBuilder(this, AppDatabase::class.java, AppDatabase.NOMBRE_BASE_DATOS)
            .addMigrations(*AppDatabase.MIGRACIONES)
            .build()
    }

    /** Preferencia guardada de apariencia (Automático / Claro / Oscuro). */
    val preferenciasTema: PreferenciasTema by lazy {
        PreferenciasTema(this)
    }

    /** Recuerda si ya se pidió el permiso de notificaciones. */
    val preferenciasNotificaciones: PreferenciasNotificaciones by lazy {
        PreferenciasNotificaciones(this)
    }

    val repository: PlannerRepository by lazy {
        // La misma implementación de WorkManager atiende los trabajos de
        // sesiones y los avisos de vencimiento de actividades.
        val programador = WorkManagerProgramadorTransicionSesion(applicationContext)
        PlannerRepository(
            cicloDao = database.cicloDao(),
            cursoDao = database.cursoDao(),
            actividadDao = database.actividadDao(),
            subtareaDao = database.subtareaDao(),
            sesionDao = database.sesionDao(),
            disponibilidadHabitualDao = database.disponibilidadHabitualDao(),
            disponibilidadExcepcionDao = database.disponibilidadExcepcionDao(),
            bloqueDeClaseDao = database.bloqueDeClaseDao(),
            programadorTransicion = programador,
            programadorAvisoActividad = programador
        )
    }
}
