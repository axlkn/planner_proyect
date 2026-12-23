package com.example.planner.viewmodel

import com.example.planner.data.PesosActividad
import com.example.planner.data.TipoUnidadGrupo
import com.example.planner.data.UnidadGrupoInfo
import com.example.planner.data.model.MENSAJE_PESO_RANGO
import com.example.planner.data.model.UnidadProgreso
import com.example.planner.data.model.validarPesos

/**
 * Fila editable de un grupo de pesos dentro del diálogo de reequilibrio.
 * [clave] identifica la unidad: `subtarea:<id>`, `sesion:<id>` o `nueva`.
 */
data class UnidadPesoEditable(
    val clave: String,
    val nombre: String,
    val pesoTexto: String
)

data class DialogoPesosState(
    val titulo: String,
    val mensaje: String,
    val unidades: List<UnidadPesoEditable>,
    val textoConfirmar: String = "Guardar y continuar",
    val error: String? = null,
    val procesando: Boolean = false
)

data class ValidacionDialogoPesos(
    val pesos: List<Int?> = emptyList(),
    val error: String? = null
) {
    val esValida: Boolean get() = error == null
}

fun validarPesosDialogo(unidades: List<UnidadPesoEditable>): ValidacionDialogoPesos {
    val pesos = mutableListOf<Int?>()
    for (unidad in unidades) {
        val texto = unidad.pesoTexto.trim()
        if (texto.isEmpty()) {
            pesos += null
            continue
        }
        val valor = texto.toIntOrNull()
        if (valor == null || valor !in 0..100) {
            return ValidacionDialogoPesos(error = MENSAJE_PESO_RANGO)
        }
        pesos += valor
    }
    val validacion = validarPesos(pesos.map { UnidadProgreso(pesoPorcentual = it, progreso = 0) })
    return ValidacionDialogoPesos(
        pesos = pesos,
        error = validacion.error
    )
}

fun sumaPesosTexto(unidades: List<UnidadPesoEditable>): Int? {
    val textos = unidades.map { it.pesoTexto.trim() }
    if (textos.any { it.isEmpty() }) return null
    val numeros = textos.map { it.toIntOrNull() ?: return null }
    return numeros.sum()
}

fun claveSubtarea(id: Long): String = "subtarea:$id"
fun claveSesion(id: Long): String = "sesion:$id"
const val CLAVE_NUEVA = "nueva"

fun UnidadGrupoInfo.aEditable(): UnidadPesoEditable = UnidadPesoEditable(
    clave = when (tipo) {
        TipoUnidadGrupo.SUBTAREA -> claveSubtarea(id)
        TipoUnidadGrupo.SESION_DIRECTA,
        TipoUnidadGrupo.SESION_SUBTAREA -> claveSesion(id)
    },
    nombre = nombre,
    pesoTexto = pesoPorcentual?.toString().orEmpty()
)

/**
 * Convierte las filas del diálogo en los mapas que espera el repositorio.
 * Las entradas con `id == null` o `ignorarId` se omiten porque corresponden a
 * la unidad nueva o a la que se está guardando/editando directamente.
 */
fun construirPesosActividadDesdeDialogo(
    unidades: List<UnidadPesoEditable>,
    pesos: List<Int?>,
    ignorarSubtareaId: Long? = null,
    ignorarSesionId: Long? = null
): PesosActividad {
    val porSubtarea = mutableMapOf<Long, Int?>()
    val porSesion = mutableMapOf<Long, Int?>()
    unidades.forEachIndexed { indice, unidad ->
        if (indice !in pesos.indices) return@forEachIndexed
        val peso = pesos[indice]
        val clave = unidad.clave
        if (clave.startsWith("subtarea:")) {
            val id = clave.removePrefix("subtarea:").toLongOrNull() ?: return@forEachIndexed
            if (id != ignorarSubtareaId) porSubtarea[id] = peso
        } else if (clave.startsWith("sesion:")) {
            val id = clave.removePrefix("sesion:").toLongOrNull() ?: return@forEachIndexed
            if (id != ignorarSesionId) porSesion[id] = peso
        }
    }
    return PesosActividad(porSesion = porSesion, porSubtarea = porSubtarea)
}

fun construirPesosSubtareaDesdeDialogo(
    unidades: List<UnidadPesoEditable>,
    pesos: List<Int?>,
    ignorarSesionId: Long? = null
): Map<Long, Int?> {
    val resultado = mutableMapOf<Long, Int?>()
    unidades.forEachIndexed { indice, unidad ->
        if (indice !in pesos.indices) return@forEachIndexed
        if (!unidad.clave.startsWith("sesion:")) return@forEachIndexed
        val id = unidad.clave.removePrefix("sesion:").toLongOrNull() ?: return@forEachIndexed
        if (id != ignorarSesionId) {
            resultado[id] = pesos[indice]
        }
    }
    return resultado
}

fun unidadesValidas(unidades: List<UnidadGrupoInfo>): Boolean =
    validarPesos(unidades.map { UnidadProgreso(it.pesoPorcentual, 0) }).esValida

fun mensajeErrorPesos(unidades: List<UnidadGrupoInfo>): String? =
    validarPesos(unidades.map { UnidadProgreso(it.pesoPorcentual, 0) }).error
