package com.example.planner.viewmodel

import com.example.planner.data.model.PrioridadActividad
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Pruebas de las funciones puras de validación de los tres formularios. */
class ValidacionesFormularioTest {

    // ------------------------------------------------------------- Ciclo

    @Test
    fun `ciclo valido no tiene errores`() {
        val errores = CicloFormViewModel.validar(
            nombre = "2026-I",
            fechaInicio = LocalDate.of(2026, 3, 1),
            fechaFin = LocalDate.of(2026, 7, 15)
        )
        assertFalse(errores.hayErrores)
    }

    @Test
    fun `ciclo con nombre vacio y fechas faltantes reporta los tres errores`() {
        val errores = CicloFormViewModel.validar(nombre = "   ", fechaInicio = null, fechaFin = null)
        assertNotNull(errores.nombre)
        assertNotNull(errores.fechaInicio)
        assertNotNull(errores.fechaFin)
        assertTrue(errores.hayErrores)
    }

    @Test
    fun `ciclo con fecha de fin anterior a la de inicio es invalido`() {
        val errores = CicloFormViewModel.validar(
            nombre = "2026-I",
            fechaInicio = LocalDate.of(2026, 7, 15),
            fechaFin = LocalDate.of(2026, 3, 1)
        )
        assertNotNull(errores.fechaFin)
        assertNull(errores.nombre)
        assertNull(errores.fechaInicio)
    }

    @Test
    fun `ciclo con fecha de inicio igual a la de fin es valido`() {
        val fecha = LocalDate.of(2026, 3, 1)
        val errores = CicloFormViewModel.validar(nombre = "Intensivo", fechaInicio = fecha, fechaFin = fecha)
        assertFalse(errores.hayErrores)
    }

    // ------------------------------------------------------------- Curso

    @Test
    fun `curso valido no tiene errores`() {
        val errores = CursoFormViewModel.validar(nombre = "Cálculo I", cicloId = 1L)
        assertFalse(errores.hayErrores)
    }

    @Test
    fun `curso sin nombre ni ciclo reporta ambos errores`() {
        val errores = CursoFormViewModel.validar(nombre = "", cicloId = null)
        assertNotNull(errores.nombre)
        assertNotNull(errores.cicloId)
    }

    // --------------------------------------------------------- Actividad

    @Test
    fun `actividad valida con prioridad elegida no tiene errores`() {
        val errores = ActividadFormViewModel.validar(
            nombre = "Informe 1",
            prioridad = PrioridadActividad.ALTA,
            esfuerzoTexto = ""
        )
        assertFalse(errores.hayErrores)
    }

    @Test
    fun `actividad sin prioridad es invalida porque debe elegirse manualmente`() {
        val errores = ActividadFormViewModel.validar(
            nombre = "Informe 1",
            prioridad = null,
            esfuerzoTexto = ""
        )
        assertNotNull(errores.prioridad)
        assertNull(errores.nombre)
        assertNull(errores.esfuerzoEstimado)
    }

    @Test
    fun `actividad con nombre vacio es invalida`() {
        val errores = ActividadFormViewModel.validar(
            nombre = "  ",
            prioridad = PrioridadActividad.BAJA,
            esfuerzoTexto = ""
        )
        assertNotNull(errores.nombre)
    }

    @Test
    fun `esfuerzo vacio es valido porque es opcional`() {
        assertFalse(
            ActividadFormViewModel.validar("X", PrioridadActividad.BAJA, "   ").hayErrores
        )
    }

    @Test
    fun `esfuerzo acepta punto y coma decimal`() {
        assertEquals(1.5, ActividadFormViewModel.parsearEsfuerzo("1.5"))
        assertEquals(1.5, ActividadFormViewModel.parsearEsfuerzo("1,5"))
        assertEquals(2.0, ActividadFormViewModel.parsearEsfuerzo(" 2 "))
    }

    @Test
    fun `esfuerzo rechaza texto negativo cero y no finitos`() {
        assertNull(ActividadFormViewModel.parsearEsfuerzo("dos horas"))
        assertNull(ActividadFormViewModel.parsearEsfuerzo("-1"))
        assertNull(ActividadFormViewModel.parsearEsfuerzo("0"))
        assertNull(ActividadFormViewModel.parsearEsfuerzo("NaN"))
        assertNull(ActividadFormViewModel.parsearEsfuerzo("Infinity"))
    }

    @Test
    fun `esfuerzo invalido reporta error en el campo`() {
        val errores = ActividadFormViewModel.validar("X", PrioridadActividad.MEDIA, "mucho")
        assertNotNull(errores.esfuerzoEstimado)
    }

    @Test
    fun `formatear esfuerzo quita el decimal en numeros enteros`() {
        assertEquals("", ActividadFormViewModel.formatearEsfuerzo(null))
        assertEquals("2", ActividadFormViewModel.formatearEsfuerzo(2.0))
        assertEquals("1.5", ActividadFormViewModel.formatearEsfuerzo(1.5))
    }

    // ---------------------------------------------------------- Subtarea

    @Test
    fun `subtarea valida con prioridad elegida no tiene errores`() {
        val errores = ActividadDetalleViewModel.validarSubtarea(
            nombre = "Investigar fuentes",
            prioridad = PrioridadActividad.MEDIA
        )
        assertFalse(errores.hayErrores)
    }

    @Test
    fun `subtarea sin nombre ni prioridad reporta ambos errores`() {
        val errores = ActividadDetalleViewModel.validarSubtarea(nombre = "  ", prioridad = null)
        assertNotNull(errores.nombre)
        assertNotNull(errores.prioridad)
        assertTrue(errores.hayErrores)
    }
}
