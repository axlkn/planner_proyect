package com.example.planner

import android.app.Application
import androidx.room.Room
import com.example.planner.data.AppDatabase
import com.example.planner.data.PlannerRepository
import com.example.planner.data.preferencias.PreferenciasTema

/**
 * Application = punto de entrada del proceso. Aquí se construyen una sola vez
 * la base de datos y el repositorio (inyección de dependencias manual).
 *
 * Es la alternativa sencilla a Hilt/Dagger para un proyecto de aprendizaje:
 * los ViewModels reciben el repositorio por constructor y las pruebas pueden
 * pasarles otro.
 */
class PlannerApplication : Application() {

    val database: AppDatabase by lazy {
        Room.databaseBuilder(this, AppDatabase::class.java, AppDatabase.NOMBRE_BASE_DATOS)
            .addMigrations(*AppDatabase.MIGRACIONES)
            .build()
    }

    /** Preferencia guardada de apariencia (Automático / Claro / Oscuro). */
    val preferenciasTema: PreferenciasTema by lazy {
        PreferenciasTema(this)
    }

    val repository: PlannerRepository by lazy {
        PlannerRepository(
            cicloDao = database.cicloDao(),
            cursoDao = database.cursoDao(),
            actividadDao = database.actividadDao(),
            subtareaDao = database.subtareaDao(),
            sesionDao = database.sesionDao(),
            disponibilidadHabitualDao = database.disponibilidadHabitualDao(),
            disponibilidadExcepcionDao = database.disponibilidadExcepcionDao(),
            bloqueDeClaseDao = database.bloqueDeClaseDao()
        )
    }
}
