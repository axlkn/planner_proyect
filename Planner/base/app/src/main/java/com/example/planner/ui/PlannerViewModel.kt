package com.example.planner.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.planner.PlannerApplication
import com.example.planner.data.PlannerRepository

/**
 * Crea (o reutiliza) un ViewModel con dependencias manuales:
 *
 *   val vm: CiclosViewModel = plannerViewModel { CiclosViewModel(it) }
 *
 * - `viewModel()` lo asocia al ViewModelStoreOwner actual; dentro de un NavHost
 *   ese owner es la entrada de la pila de navegación (NavBackStackEntry), de
 *   modo que el ViewModel sobrevive a recomposiciones y cambios de
 *   configuración, y se limpia cuando esa pantalla sale de la pila.
 * - [key] permite distinguir instancias del mismo tipo si hiciera falta (p. ej.
 *   dos formularios de ciclo con ids distintos).
 * - El repositorio se toma de PlannerApplication (DI manual, sin Hilt).
 */
@Composable
inline fun <reified VM : ViewModel> plannerViewModel(
    key: String? = null,
    crossinline crear: (PlannerRepository) -> VM
): VM {
    val application = LocalContext.current.applicationContext as PlannerApplication
    return viewModel(
        key = key,
        factory = viewModelFactory {
            initializer<VM> { crear(application.repository) }
        }
    )
}
