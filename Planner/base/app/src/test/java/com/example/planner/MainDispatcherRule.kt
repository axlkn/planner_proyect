package com.example.planner

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/**
 * Regla de JUnit para pruebas de ViewModel en la JVM.
 *
 * viewModelScope usa Dispatchers.Main (que en la JVM de escritorio no existe).
 * Esta regla lo sustituye por un UnconfinedTestDispatcher: las corrutinas
 * arrancan de inmediato, así la prueba no necesita hilos reales de Android.
 * [scheduler] permite llamar a advanceUntilIdle() para vaciar tareas pendientes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule : TestWatcher() {
    private val dispatcher = UnconfinedTestDispatcher()
    val scheduler: TestCoroutineScheduler get() = dispatcher.scheduler

    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
