package com.example.planner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.planner.ui.PlannerApp

/**
 * Única Activity de la app (single-activity). Todo lo demás son pantallas
 * Compose gestionadas por Navigation Compose dentro de PlannerApp.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PlannerApp()
        }
    }
}
