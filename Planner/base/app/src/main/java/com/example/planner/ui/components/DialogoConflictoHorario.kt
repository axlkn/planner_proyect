package com.example.planner.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.planner.data.model.BloqueDeClaseCalendario

/**
 * Diálogo de advertencia por superposición de horarios con bloques de clase.
 * Reutiliza [ConfirmarEliminacionDialog] con el patrón de aviso no bloqueante
 * ("Guardar de todos modos" / "Cancelar") y sirve tanto para bloques contra
 * bloques (Reglas 1 y 3) como para sesiones contra bloques (Regla 2).
 *
 * El texto [mensaje] explica el contexto; debajo se listan los bloques que se
 * superponen con su curso, día, horario y modalidad (si la tiene). Confirmar
 * nunca es obligatorio: el usuario decide si guarda igualmente.
 */
@Composable
fun DialogoConflictoHorario(
    titulo: String,
    mensaje: String,
    conflictos: List<BloqueDeClaseCalendario>,
    guardando: Boolean,
    onConfirmar: () -> Unit,
    onCancelar: () -> Unit,
    textoConfirmar: String = "Guardar de todos modos",
    textoEnCurso: String = "Guardando…"
) {
    ConfirmarEliminacionDialog(
        titulo = titulo,
        mensaje = mensaje,
        onConfirmar = onConfirmar,
        onCancelar = onCancelar,
        eliminando = guardando,
        textoConfirmar = textoConfirmar,
        textoEnCurso = textoEnCurso,
        contenido = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                conflictos.forEach { conflicto -> BloqueConflictivoItem(conflicto) }
            }
        }
    )
}

@Composable
private fun BloqueConflictivoItem(conflicto: BloqueDeClaseCalendario) {
    val bloque = conflicto.bloque
    val modalidad = bloque.modalidad?.let { " · ${it.etiqueta()}" }.orEmpty()
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = conflicto.nombreCurso,
            style = MaterialTheme.typography.titleSmall
        )
        Text(
            text = "${bloque.diaSemana.etiqueta()} ${bloque.comoRangoHorario()}$modalidad",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
