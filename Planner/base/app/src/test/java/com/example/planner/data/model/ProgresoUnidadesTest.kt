package com.example.planner.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas puras del cálculo de progreso ponderado y del modo de pesos. */
class ProgresoUnidadesTest {

    @Test
    fun `sin unidades no hay progreso calculable y el modo queda equitativo`() {
        val resultado = calcularProgresoUnidades(emptyList())

        assertEquals(ModoPesos.EQUITATIVO, resultado.modo)
        assertNull(resultado.progreso)
        assertTrue(resultado.pesosEfectivos.isEmpty())
        assertTrue(resultado.esValido)
        assertNull(resultado.error)
    }

    @Test
    fun `detecta modo equitativo cuando todos los pesos son null`() {
        val unidades = listOf(
            UnidadProgreso(pesoPorcentual = null, progreso = 100),
            UnidadProgreso(pesoPorcentual = null, progreso = 0)
        )

        assertEquals(ModoPesos.EQUITATIVO, detectarModoPesos(unidades))
        val resultado = calcularProgresoUnidades(unidades)
        assertEquals(ModoPesos.EQUITATIVO, resultado.modo)
        assertEquals(50, resultado.progreso)
        assertEquals(listOf(50.0, 50.0), resultado.pesosEfectivos)
        assertTrue(resultado.esValido)
    }

    @Test
    fun `modo equitativo reparte 100 entre todas las unidades en tiempo de ejecucion`() {
        val resultado = calcularProgresoUnidades(
            listOf(
                UnidadProgreso(null, 100),
                UnidadProgreso(null, 100),
                UnidadProgreso(null, 0)
            )
        )

        assertEquals(ModoPesos.EQUITATIVO, resultado.modo)
        assertEquals(67, resultado.progreso) // 200 / 3 = 66.67 -> 67
        assertEquals(3, resultado.pesosEfectivos.size)
        resultado.pesosEfectivos.forEach { peso ->
            assertEquals(100.0 / 3.0, peso, 0.0001)
        }
    }

    @Test
    fun `modo equitativo con una sola unidad usa su completitud completa`() {
        val resultado = calcularProgresoUnidades(listOf(UnidadProgreso(null, 42)))

        assertEquals(ModoPesos.EQUITATIVO, resultado.modo)
        assertEquals(42, resultado.progreso)
        assertEquals(listOf(100.0), resultado.pesosEfectivos)
    }

    @Test
    fun `un solo peso explicito activa modo personalizado`() {
        val unidades = listOf(
            UnidadProgreso(pesoPorcentual = 40, progreso = 100),
            UnidadProgreso(pesoPorcentual = null, progreso = 100)
        )

        assertEquals(ModoPesos.PERSONALIZADO, detectarModoPesos(unidades))
        val validacion = validarPesos(unidades)
        assertEquals(ModoPesos.PERSONALIZADO, validacion.modo)
        assertFalse(validacion.esValida)
        assertNotNull(validacion.error)
        assertNull(calcularProgresoUnidades(unidades).progreso)
    }

    @Test
    fun `pesos personalizados validos calculan la suma ponderada`() {
        val resultado = calcularProgresoUnidades(
            listOf(
                UnidadProgreso(pesoPorcentual = 30, progreso = 100),
                UnidadProgreso(pesoPorcentual = 70, progreso = 50)
            )
        )

        assertEquals(ModoPesos.PERSONALIZADO, resultado.modo)
        assertEquals(65, resultado.progreso) // 0.3 * 100 + 0.7 * 50 = 65
        assertEquals(listOf(30.0, 70.0), resultado.pesosEfectivos)
        assertTrue(resultado.esValido)
    }

    @Test
    fun `redondea al entero mas cercano en modo personalizado`() {
        val resultado = calcularProgresoUnidades(
            listOf(
                UnidadProgreso(pesoPorcentual = 33, progreso = 100),
                UnidadProgreso(pesoPorcentual = 33, progreso = 100),
                UnidadProgreso(pesoPorcentual = 34, progreso = 0)
            )
        )

        // 66 / 100 * 100 = 66 -> exacto; 34 * 0 = 0
        assertEquals(66, resultado.progreso)

        val medio = calcularProgresoUnidades(
            listOf(
                UnidadProgreso(pesoPorcentual = 50, progreso = 51),
                UnidadProgreso(pesoPorcentual = 50, progreso = 50)
            )
        )
        // 50.5 -> 51 (redondeo al más cercano)
        assertEquals(51, medio.progreso)
    }

    @Test
    fun `suma distinta de 100 en modo personalizado es invalida`() {
        for (suma in listOf(0, 99, 101)) {
            val unidades = listOf(
                UnidadProgreso(pesoPorcentual = suma, progreso = 100),
                UnidadProgreso(pesoPorcentual = 0, progreso = 0)
            )
            val resultado = calcularProgresoUnidades(unidades)
            assertEquals(ModoPesos.PERSONALIZADO, resultado.modo)
            assertFalse(resultado.esValido)
            assertNull(resultado.progreso)
            assertTrue(resultado.error!!.contains("100"))
        }
    }

    @Test
    fun `rechaza pesos negativos o mayores que 100`() {
        for (peso in listOf(-1, 101)) {
            val resultado = calcularProgresoUnidades(
                listOf(UnidadProgreso(pesoPorcentual = peso, progreso = 50))
            )
            assertFalse(resultado.esValido)
            assertNull(resultado.progreso)
            assertNotNull(resultado.error)
        }
    }

    @Test
    fun `acepta peso 0 como explicito si el resto suma 100`() {
        val resultado = calcularProgresoUnidades(
            listOf(
                UnidadProgreso(pesoPorcentual = 100, progreso = 80),
                UnidadProgreso(pesoPorcentual = 0, progreso = 10)
            )
        )

        assertEquals(ModoPesos.PERSONALIZADO, resultado.modo)
        assertTrue(resultado.esValido)
        assertEquals(80, resultado.progreso)
    }

    @Test
    fun `acota completitudes fuera de rango a 0 y 100`() {
        val resultado = calcularProgresoUnidades(
            listOf(
                UnidadProgreso(null, -20),
                UnidadProgreso(null, 150)
            )
        )

        assertEquals(50, resultado.progreso)
    }
}
