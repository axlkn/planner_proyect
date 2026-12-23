package com.example.planner.data.preferencias

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Preferencia de apariencia guardada en el dispositivo.
 *
 * - [AUTOMATICO]: sigue el tema claro/oscuro del sistema.
 * - [CLARO]: fuerza el tema claro.
 * - [OSCURO]: fuerza el tema oscuro.
 */
enum class ModoTema(val etiqueta: String) {
    AUTOMATICO("Automático (sistema)"),
    CLARO("Claro"),
    OSCURO("Oscuro");

    /** Resuelve si el tema debe ser oscuro dado el estado actual del sistema. */
    fun esOscuro(sistemaOscuro: Boolean): Boolean = when (this) {
        AUTOMATICO -> sistemaOscuro
        CLARO -> false
        OSCURO -> true
    }
}

/**
 * Guarda la preferencia de tema en SharedPreferences y la expone como
 * [StateFlow] para que la raíz de la app (Compose) reaccione al cambio.
 *
 * Es deliberadamente pequeña y sin dependencias extra; si más adelante se
 * añaden más ajustes de usuario puede migrarse a DataStore sin cambiar la API
 * que consumen la UI y el tema.
 */
class PreferenciasTema(contexto: Context) {

    private val prefs: SharedPreferences = contexto.applicationContext
        .getSharedPreferences(NOMBRE_ARCHIVO, Context.MODE_PRIVATE)

    private val _modoTema = MutableStateFlow(leerModoGuardado())
    val modoTema: StateFlow<ModoTema> = _modoTema.asStateFlow()

    fun establecerModoTema(modo: ModoTema) {
        if (_modoTema.value == modo) return
        prefs.edit().putString(CLAVE_MODO_TEMA, modo.name).apply()
        _modoTema.value = modo
    }

    private fun leerModoGuardado(): ModoTema {
        val guardado = prefs.getString(CLAVE_MODO_TEMA, null)
        return ModoTema.entries.firstOrNull { it.name == guardado } ?: ModoTema.AUTOMATICO
    }

    companion object {
        const val NOMBRE_ARCHIVO = "planner_preferencias"
        const val CLAVE_MODO_TEMA = "modo_tema"
    }
}
