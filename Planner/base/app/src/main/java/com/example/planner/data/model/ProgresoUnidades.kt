package com.example.planner.data.model

import kotlin.math.roundToInt

/**
 * Lógica pura de cálculo de progreso ponderado de Actividad y Subtarea a partir
 * de sus "unidades".
 *
 * - Unidades de una Subtarea: sus Sesiones (completitud = `Sesion.progreso`).
 * - Unidades de una Actividad: sus Subtareas + sus Sesiones directas
 *   (completitud de una Subtarea = su `progreso` ya calculado; de una Sesión
 *   directa = su `Sesion.progreso`).
 *
 * El modo NO se guarda en la base de datos: se deriva en vivo de los pesos del
 * grupo:
 * - todas las unidades con `pesoPorcentual == null` -> EQUITATIVO (100 % se
 *   reparte por igual en tiempo de ejecución, sin escribir pesos);
 * - al menos una unidad con peso explícito -> PERSONALIZADO, y entonces TODAS
 *   deben tener peso explícito (0..100) y la suma debe ser exactamente 100.
 *
 * Si el modo personalizado es inválido la función devuelve `progreso = null`
 * para no mostrar ni guardar un cálculo engañoso; la UI/repositorio deben
 * mostrar el error de validación.
 */
enum class ModoPesos { EQUITATIVO, PERSONALIZADO }

data class UnidadProgreso(
    val pesoPorcentual: Int?,
    val progreso: Int
)

data class ValidacionPesos(
    val modo: ModoPesos,
    /** Suma de los pesos explícitamente definidos; null si el modo es equitativo. */
    val sumaPesosPersonalizados: Int?,
    val esValida: Boolean,
    val error: String?
)

data class ResultadoProgresoUnidades(
    val modo: ModoPesos,
    /** Progreso calculado 0..100, o null si no hay unidades o los pesos son inválidos. */
    val progreso: Int?,
    /** Peso efectivo (real) de cada unidad en el orden recibido. */
    val pesosEfectivos: List<Double>,
    val validacion: ValidacionPesos
) {
    val esValido: Boolean get() = validacion.esValida
    val error: String? get() = validacion.error
}

const val PESO_TOTAL_PORCENTUAL = 100
const val MENSAJE_PESO_RANGO = "Cada peso debe ser un número entero entre 0 y 100 %."
const val MENSAJE_PESOS_INCOMPLETOS =
    "Completa el peso de todas las unidades para usar pesos personalizados; deben sumar 100 %"

fun detectarModoPesos(unidades: List<UnidadProgreso>): ModoPesos =
    if (unidades.isEmpty() || unidades.all { it.pesoPorcentual == null }) {
        ModoPesos.EQUITATIVO
    } else {
        ModoPesos.PERSONALIZADO
    }

fun validarPesos(unidades: List<UnidadProgreso>): ValidacionPesos {
    val modo = detectarModoPesos(unidades)
    if (modo == ModoPesos.EQUITATIVO) {
        return ValidacionPesos(
            modo = ModoPesos.EQUITATIVO,
            sumaPesosPersonalizados = null,
            esValida = true,
            error = null
        )
    }

    val definidos = unidades.mapNotNull { it.pesoPorcentual }
    val suma = definidos.sum()
    val hayPesoInvalido = unidades.any { unidad ->
        unidad.pesoPorcentual != null && unidad.pesoPorcentual !in 0..PESO_TOTAL_PORCENTUAL
    }
    val hayPesoFaltante = unidades.any { it.pesoPorcentual == null }

    return when {
        hayPesoInvalido -> ValidacionPesos(
            modo = ModoPesos.PERSONALIZADO,
            sumaPesosPersonalizados = suma,
            esValida = false,
            error = MENSAJE_PESO_RANGO
        )
        hayPesoFaltante -> ValidacionPesos(
            modo = ModoPesos.PERSONALIZADO,
            sumaPesosPersonalizados = suma,
            esValida = false,
            error = "$MENSAJE_PESOS_INCOMPLETOS (suma actual: $suma %)."
        )
        suma != PESO_TOTAL_PORCENTUAL -> ValidacionPesos(
            modo = ModoPesos.PERSONALIZADO,
            sumaPesosPersonalizados = suma,
            esValida = false,
            error = "Los pesos personalizados deben sumar 100 % (suma actual: $suma %)."
        )
        else -> ValidacionPesos(
            modo = ModoPesos.PERSONALIZADO,
            sumaPesosPersonalizados = suma,
            esValida = true,
            error = null
        )
    }
}

fun calcularProgresoUnidades(unidades: List<UnidadProgreso>): ResultadoProgresoUnidades {
    val modo = detectarModoPesos(unidades)
    val validacion = validarPesos(unidades)

    if (unidades.isEmpty()) {
        return ResultadoProgresoUnidades(
            modo = ModoPesos.EQUITATIVO,
            progreso = null,
            pesosEfectivos = emptyList(),
            validacion = validacion
        )
    }

    if (!validacion.esValida) {
        return ResultadoProgresoUnidades(
            modo = modo,
            progreso = null,
            pesosEfectivos = emptyList(),
            validacion = validacion
        )
    }

    val completitudes = unidades.map { it.progreso.coerceIn(0, PESO_TOTAL_PORCENTUAL) }
    return when (modo) {
        ModoPesos.EQUITATIVO -> {
            val peso = PESO_TOTAL_PORCENTUAL.toDouble() / unidades.size
            val promedio = completitudes.sum().toDouble() / unidades.size
            ResultadoProgresoUnidades(
                modo = ModoPesos.EQUITATIVO,
                progreso = promedio.roundToInt().coerceIn(0, PESO_TOTAL_PORCENTUAL),
                pesosEfectivos = List(unidades.size) { peso },
                validacion = validacion
            )
        }
        ModoPesos.PERSONALIZADO -> {
            val pesos = unidades.map { (it.pesoPorcentual ?: 0).toDouble() }
            val ponderado = unidades.indices.sumOf { indice ->
                pesos[indice] * completitudes[indice]
            } / PESO_TOTAL_PORCENTUAL.toDouble()
            ResultadoProgresoUnidades(
                modo = ModoPesos.PERSONALIZADO,
                progreso = ponderado.roundToInt().coerceIn(0, PESO_TOTAL_PORCENTUAL),
                pesosEfectivos = pesos,
                validacion = validacion
            )
        }
    }
}
