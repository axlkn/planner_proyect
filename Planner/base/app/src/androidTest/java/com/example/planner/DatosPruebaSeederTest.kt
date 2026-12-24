package com.example.planner

import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.planner.data.AppDatabase
import com.example.planner.data.PesosActividad
import com.example.planner.data.PlannerRepository
import com.example.planner.data.model.Actividad
import com.example.planner.data.model.BloqueDeClase
import com.example.planner.data.model.CicloAcademico
import com.example.planner.data.model.Curso
import com.example.planner.data.model.DiaSemana
import com.example.planner.data.model.EstadoActividad
import com.example.planner.data.model.EstadoSesion
import com.example.planner.data.model.ModalidadBloque
import com.example.planner.data.model.PrioridadActividad
import com.example.planner.data.model.RangoHorario
import com.example.planner.data.model.Sesion
import com.example.planner.data.model.Subtarea
import com.example.planner.data.model.TipoActividad
import com.example.planner.data.model.estaVencida
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Siembra en la base REAL de la app un conjunto completo de datos de prueba
 * para revisar manualmente todas las pantallas y reglas de negocio.
 *
 * El sembrado se hace a través de [PlannerRepository], igual que la UI, para
 * que se apliquen las validaciones, normalizaciones, transiciones de sesiones
 * y recálculos de progreso reales. Antes de sembrar se borra la base existente
 * para partir siempre de los mismos datos y conteos.
 *
 * Por seguridad esta prueba se OMITE en una ejecución normal de
 * `connectedDebugAndroidTest`: solo actúa si se pasa el argumento de
 * instrumentación `sembrarDatosDePrueba=true`. Ver `DATOS_DE_PRUEBA.md`.
 */
@RunWith(AndroidJUnit4::class)
class DatosPruebaSeederTest {

    private lateinit var app: PlannerApplication
    private lateinit var repo: PlannerRepository

    @Test
    fun sembrarDatosDePrueba(): Unit = runBlocking {
        val argumentos = InstrumentationRegistry.getArguments()
        assumeTrue(
            "Sembrado omitido. Ejecuta con -e sembrarDatosDePrueba true para cargar los datos.",
            argumentos.getString(ARGUMENTO_SEMBRAR) == "true"
        )

        app = ApplicationProvider.getApplicationContext()
        // La base se abre de forma perezosa en PlannerApplication: borrarla
        // antes de tocar app.repository garantiza un archivo v5 limpio.
        app.deleteDatabase(AppDatabase.NOMBRE_BASE_DATOS)
        repo = app.repository

        val hoy = LocalDate.now()
        sembrar(hoy)
        verificar(hoy)

        Log.i(
            TAG,
            "Datos de prueba cargados: 3 ciclos, 7 cursos, 8 bloques de clase, " +
                "19 actividades, 16 subtareas y 15 sesiones."
        )
    }

    // ------------------------------------------------------------- Sembrado

    private suspend fun sembrar(hoy: LocalDate) {
        val inicioActual =
            if (hoy.monthValue >= 7) LocalDate.of(hoy.year, 8, 1) else LocalDate.of(hoy.year, 2, 1)
        val finActual = inicioActual.plusMonths(6).minusDays(1)
        val inicioPasado = inicioActual.minusMonths(6)
        val finPasado = inicioActual.minusDays(1)
        val inicioFuturo = finActual.plusDays(1)
        val finFuturo = inicioFuturo.plusMonths(6).minusDays(1)

        // ---- Ciclos y cursos -------------------------------------------------
        val cicloActual = crearCiclo(nombreSemestre(inicioActual), inicioActual, finActual)
        val cicloPasado = crearCiclo(nombreSemestre(inicioPasado), inicioPasado, finPasado)
        crearCiclo(nombreSemestre(inicioFuturo), inicioFuturo, finFuturo) // sin cursos: estado vacío de Cursos

        val cursoCalculo = crearCurso(cicloActual.id, "Cálculo II")
        val cursoPoo = crearCurso(cicloActual.id, "Programación Orientada a Objetos")
        val cursoFisica = crearCurso(cicloActual.id, "Física Mecánica")
        val cursoIngles = crearCurso(cicloActual.id, "Inglés Técnico")
        val cursoMetodologia = crearCurso(cicloActual.id, "Metodología de la Investigación")
        val cursoAlgebra = crearCurso(cicloPasado.id, "Álgebra Lineal")
        val cursoHistoria = crearCurso(cicloPasado.id, "Historia de la Cultura")

        // ---- Bloques de clase (horario recurrente por curso) ------------------
        // Física el lunes 09:00–11:00 se solapa con Cálculo el lunes 08:00–10:00
        // a propósito para poder ver el aviso no bloqueante al guardar.
        repo.insertBloque(
            BloqueDeClase(
                cursoId = cursoCalculo.id,
                diaSemana = DiaSemana.LUNES,
                horaInicio = hora(8),
                horaFin = hora(10),
                modalidad = ModalidadBloque.PRESENCIAL
            )
        )
        repo.insertBloque(
            BloqueDeClase(
                cursoId = cursoCalculo.id,
                diaSemana = DiaSemana.MIERCOLES,
                horaInicio = hora(8),
                horaFin = hora(10),
                modalidad = ModalidadBloque.PRESENCIAL
            )
        )
        repo.insertBloque(
            BloqueDeClase(
                cursoId = cursoPoo.id,
                diaSemana = DiaSemana.MARTES,
                horaInicio = hora(10),
                horaFin = hora(12),
                modalidad = ModalidadBloque.VIRTUAL
            )
        )
        repo.insertBloque(
            BloqueDeClase(
                cursoId = cursoPoo.id,
                diaSemana = DiaSemana.JUEVES,
                horaInicio = hora(10),
                horaFin = hora(12),
                modalidad = ModalidadBloque.PRESENCIAL
            )
        )
        repo.insertBloque(
            BloqueDeClase(
                cursoId = cursoFisica.id,
                diaSemana = DiaSemana.LUNES,
                horaInicio = hora(9),
                horaFin = hora(11),
                modalidad = ModalidadBloque.PRESENCIAL
            )
        )
        repo.insertBloque(
            BloqueDeClase(
                cursoId = cursoIngles.id,
                diaSemana = DiaSemana.MARTES,
                horaInicio = hora(8),
                horaFin = hora(9, 30),
                modalidad = ModalidadBloque.VIRTUAL
            )
        )
        repo.insertBloque(
            BloqueDeClase(
                cursoId = cursoMetodologia.id,
                diaSemana = DiaSemana.VIERNES,
                horaInicio = hora(14),
                horaFin = hora(16),
                modalidad = ModalidadBloque.PRESENCIAL
            )
        )
        // Bloque del ciclo pasado: vigente solo en su ciclo, no debe aparecer en
        // el calendario del ciclo actual.
        repo.insertBloque(
            BloqueDeClase(
                cursoId = cursoAlgebra.id,
                diaSemana = DiaSemana.MIERCOLES,
                horaInicio = hora(10),
                horaFin = hora(12)
            )
        )

        // ---- Cálculo II ------------------------------------------------------
        // Progreso manual (sin unidades).
        crearActividad(
            nombre = "Leer capítulo 3: derivadas y aplicaciones",
            descripcion = "Capítulo 3 del libro de texto; tomar notas para el quiz.",
            tipo = TipoActividad.TAREA,
            cursoId = cursoCalculo.id,
            fechaLimite = hoy.plusDays(2),
            prioridad = PrioridadActividad.ALTA,
            estado = EstadoActividad.PENDIENTE,
            esfuerzo = 2.0,
            progreso = 25
        )
        // Vencida con progreso manual.
        crearActividad(
            nombre = "Problema de optimización",
            descripcion = "Aplicación de máximos y mínimos con contexto real.",
            tipo = TipoActividad.TAREA,
            cursoId = cursoCalculo.id,
            fechaLimite = hoy.minusDays(6),
            prioridad = PrioridadActividad.MEDIA,
            estado = EstadoActividad.PENDIENTE,
            esfuerzo = 1.5,
            progreso = 40
        )
        // Automática con subtareas y pesos personalizados 50/30/20 -> 65 %.
        val informeOptimizacion = crearActividad(
            nombre = "Informe de optimización",
            descripcion = "Informe con datos, gráficas y análisis de resultados.",
            tipo = TipoActividad.TAREA,
            cursoId = cursoCalculo.id,
            fechaLimite = hoy.plusDays(11),
            prioridad = PrioridadActividad.MEDIA,
            estado = EstadoActividad.EN_PROGRESO,
            esfuerzo = 6.0
        )
        val datosInforme = crearSubtarea(
            actividadId = informeOptimizacion.id,
            nombre = "Recopilar datos y gráficas",
            estado = EstadoActividad.COMPLETADA,
            prioridad = PrioridadActividad.MEDIA,
            progreso = 100
        )
        val analisisInforme = crearSubtarea(
            actividadId = informeOptimizacion.id,
            nombre = "Redactar análisis",
            estado = EstadoActividad.EN_PROGRESO,
            prioridad = PrioridadActividad.MEDIA,
            progreso = 50
        )
        val revisionInforme = crearSubtarea(
            actividadId = informeOptimizacion.id,
            nombre = "Revisión y entrega",
            estado = EstadoActividad.PENDIENTE,
            prioridad = PrioridadActividad.BAJA,
            progreso = 0
        )
        repo.actualizarPesosActividad(
            informeOptimizacion.id,
            PesosActividad(
                porSubtarea = mapOf(
                    datosInforme.id to 50,
                    analisisInforme.id to 30,
                    revisionInforme.id to 20
                )
            )
        )

        // Automática con unidades mixtas (2 subtareas + 1 sesión directa) en
        // modo equitativo -> (50 + 100 + 100) / 3 = 83 %.
        val examenCalculo = crearActividad(
            nombre = "Examen parcial de Cálculo II",
            descripcion = "Incluye límites, continuidad y derivadas.",
            tipo = TipoActividad.EVALUACION,
            cursoId = cursoCalculo.id,
            fechaLimite = hoy.plusDays(7),
            prioridad = PrioridadActividad.ALTA,
            estado = EstadoActividad.EN_PROGRESO,
            esfuerzo = 6.0
        )
        val repasarLimites = crearSubtarea(
            actividadId = examenCalculo.id,
            nombre = "Repasar límites y continuidad",
            estado = EstadoActividad.EN_PROGRESO,
            prioridad = PrioridadActividad.MEDIA
        )
        val sesionRepasoLimites = crearSesion(
            subtareaId = repasarLimites.id,
            fecha = hoy.minusDays(2),
            hora = hora(10),
            duracion = 60
        )
        finalizarSesion(sesionRepasoLimites, en(hoy.minusDays(2), 10), minutos = 60)
        crearSesion(
            subtareaId = repasarLimites.id,
            fecha = hoy,
            hora = hora(16),
            duracion = 45
        )
        crearSubtarea(
            actividadId = examenCalculo.id,
            nombre = "Resolver examen de práctica",
            estado = EstadoActividad.COMPLETADA,
            prioridad = PrioridadActividad.ALTA,
            progreso = 100
        )
        val sesionDirectaExamen = crearSesion(
            actividadId = examenCalculo.id,
            fecha = hoy.minusDays(2),
            hora = hora(15),
            duracion = 90
        )
        finalizarSesion(sesionDirectaExamen, en(hoy.minusDays(2), 15), minutos = 90)

        // ---- Programación Orientada a Objetos --------------------------------
        // Automática equitativa entre 4 subtareas -> (100 + 60 + 0 + 0) / 4 = 40 %.
        val proyectoPoo = crearActividad(
            nombre = "Proyecto integrador de POO",
            descripcion = "Aplicación de escritorio con arquitectura por capas.",
            tipo = TipoActividad.PROYECTO,
            cursoId = cursoPoo.id,
            fechaLimite = hoy.plusDays(14),
            prioridad = PrioridadActividad.ALTA,
            estado = EstadoActividad.EN_PROGRESO,
            esfuerzo = 10.0
        )
        crearSubtarea(
            actividadId = proyectoPoo.id,
            nombre = "Diseñar diagrama de clases",
            estado = EstadoActividad.COMPLETADA,
            prioridad = PrioridadActividad.ALTA,
            progreso = 100
        )
        crearSubtarea(
            actividadId = proyectoPoo.id,
            nombre = "Implementar modelo de datos",
            estado = EstadoActividad.EN_PROGRESO,
            prioridad = PrioridadActividad.MEDIA,
            progreso = 60
        )
        crearSubtarea(
            actividadId = proyectoPoo.id,
            nombre = "Escribir pruebas unitarias",
            estado = EstadoActividad.PENDIENTE,
            prioridad = PrioridadActividad.MEDIA,
            progreso = 0
        )
        crearSubtarea(
            actividadId = proyectoPoo.id,
            nombre = "Documentar la API",
            estado = EstadoActividad.PENDIENTE,
            prioridad = PrioridadActividad.BAJA,
            progreso = 0
        )

        // Automática solo con sesiones directas y pesos personalizados 70/30 -> 70 %.
        val practicasPoo = crearActividad(
            nombre = "Prácticas de laboratorio de POO",
            descripcion = "Ejercicios guiados de herencia y polimorfismo.",
            tipo = TipoActividad.TAREA,
            cursoId = cursoPoo.id,
            fechaLimite = hoy.plusDays(12),
            prioridad = PrioridadActividad.MEDIA,
            estado = EstadoActividad.EN_PROGRESO,
            esfuerzo = 4.0
        )
        val sesionPracticaUno = crearSesion(
            actividadId = practicasPoo.id,
            fecha = hoy.minusDays(2),
            hora = hora(8),
            duracion = 60
        )
        finalizarSesion(sesionPracticaUno, en(hoy.minusDays(2), 8), minutos = 60)
        val sesionPracticaDos = crearSesion(
            actividadId = practicasPoo.id,
            fecha = hoy,
            hora = hora(18),
            duracion = 90
        )
        repo.actualizarPesosActividad(
            practicasPoo.id,
            PesosActividad(
                porSesion = mapOf(
                    sesionPracticaUno.id to 70,
                    sesionPracticaDos.id to 30
                )
            )
        )

        // Completada con fecha límite pasada: NO es "Vencida".
        crearActividad(
            nombre = "Entrega de práctica 1 de POO",
            descripcion = "Práctica entregada y calificada.",
            tipo = TipoActividad.TAREA,
            cursoId = cursoPoo.id,
            fechaLimite = hoy.minusDays(2),
            prioridad = PrioridadActividad.BAJA,
            estado = EstadoActividad.COMPLETADA,
            esfuerzo = 1.5,
            progreso = 100
        )
        // Evento académico sin esfuerzo ni descripción.
        crearActividad(
            nombre = "Feria de proyectos del semestre",
            tipo = TipoActividad.EVENTO_ACADEMICO,
            cursoId = cursoPoo.id,
            fechaLimite = hoy.plusDays(9),
            prioridad = PrioridadActividad.BAJA
        )

        // ---- Física Mecánica -------------------------------------------------
        // Vencida, automática equitativa entre 2 subtareas -> 50 %.
        val laboratorioFisica = crearActividad(
            nombre = "Tarea de laboratorio de Física",
            descripcion = "Práctica de medición de circuitos.",
            tipo = TipoActividad.TAREA,
            cursoId = cursoFisica.id,
            fechaLimite = hoy.minusDays(3),
            prioridad = PrioridadActividad.ALTA,
            estado = EstadoActividad.PENDIENTE,
            esfuerzo = 3.0
        )
        crearSubtarea(
            actividadId = laboratorioFisica.id,
            nombre = "Armar el circuito de medición",
            estado = EstadoActividad.COMPLETADA,
            prioridad = PrioridadActividad.ALTA,
            progreso = 100
        )
        val tomarMediciones = crearSubtarea(
            actividadId = laboratorioFisica.id,
            nombre = "Tomar mediciones y tabular datos",
            estado = EstadoActividad.PENDIENTE,
            prioridad = PrioridadActividad.ALTA,
            progreso = 0
        )
        crearSesion(
            subtareaId = tomarMediciones.id,
            fecha = hoy.plusDays(4),
            hora = hora(10),
            duracion = 60
        )

        // Automática equitativa solo con sesiones directas -> (100 + 40 + 0 + 0) / 4 = 35 %.
        // Incluye una sesión pausada con progreso 40 % y una sin programar.
        val exposicionFisica = crearActividad(
            nombre = "Exposición de dinámica rotacional",
            descripcion = "Presentación con demostración experimental.",
            tipo = TipoActividad.EVALUACION,
            cursoId = cursoFisica.id,
            fechaLimite = hoy.plusDays(4),
            prioridad = PrioridadActividad.MEDIA,
            estado = EstadoActividad.EN_PROGRESO,
            esfuerzo = 5.0
        )
        val sesionExpoUno = crearSesion(
            actividadId = exposicionFisica.id,
            fecha = hoy.minusDays(2),
            hora = hora(17),
            duracion = 60
        )
        finalizarSesion(sesionExpoUno, en(hoy.minusDays(2), 17), minutos = 60)
        val sesionExpoDos = crearSesion(
            actividadId = exposicionFisica.id,
            fecha = hoy,
            hora = hora(14),
            duracion = 60
        )
        pausarSesion(sesionExpoDos, en(hoy, 14), progreso = 40, minutosTrabajados = 20)
        crearSesion(
            actividadId = exposicionFisica.id,
            fecha = hoy.plusDays(7),
            hora = hora(9),
            duracion = 90
        )
        crearSesion(actividadId = exposicionFisica.id, duracion = 45) // sin programar

        // Sesión en marcha: el progreso de la sesión y de la actividad sigue en 0
        // hasta pausar o finalizar (no se infiere del tiempo).
        val repasoCinematica = crearActividad(
            nombre = "Repaso de cinemática",
            descripcion = "Fórmulas y ejercicios de repaso.",
            tipo = TipoActividad.TAREA,
            cursoId = cursoFisica.id,
            fechaLimite = hoy.plusDays(5),
            prioridad = PrioridadActividad.BAJA,
            estado = EstadoActividad.EN_PROGRESO,
            esfuerzo = 1.0
        )
        val sesionRepasoEnMarcha = crearSesion(
            actividadId = repasoCinematica.id,
            fecha = hoy,
            hora = hora(11),
            duracion = 60
        )
        repo.iniciarSesion(sesionRepasoEnMarcha.id, en(hoy, 11))
        crearSesion(
            actividadId = repasoCinematica.id,
            fecha = hoy.plusDays(2),
            hora = hora(18),
            duracion = 60
        )

        // ---- Inglés Técnico --------------------------------------------------
        // Vence hoy: todavía NO está vencida.
        crearActividad(
            nombre = "Quiz de la unidad 2",
            descripcion = "Evaluación en línea de vocabulario y gramática.",
            tipo = TipoActividad.EVALUACION,
            cursoId = cursoIngles.id,
            fechaLimite = hoy,
            prioridad = PrioridadActividad.MEDIA,
            estado = EstadoActividad.PENDIENTE,
            esfuerzo = 1.0
        )
        crearActividad(
            nombre = "Grabación de presentación oral",
            descripcion = "Subir el audio a la plataforma del curso.",
            tipo = TipoActividad.TAREA,
            cursoId = cursoIngles.id,
            fechaLimite = hoy.plusDays(10),
            prioridad = PrioridadActividad.BAJA,
            estado = EstadoActividad.EN_PROGRESO,
            esfuerzo = 2.5,
            progreso = 60
        )

        // ---- Actividades independientes (cursoId = null) ---------------------
        crearActividad(
            nombre = "Renovar carnet universitario",
            tipo = TipoActividad.TAREA,
            prioridad = PrioridadActividad.BAJA,
            estado = EstadoActividad.PENDIENTE
        )
        crearActividad(
            nombre = "Entrega de formulario de beca",
            descripcion = "Adjuntar certificado de notas y documento de identidad.",
            tipo = TipoActividad.TAREA,
            fechaLimite = hoy.plusDays(3),
            prioridad = PrioridadActividad.ALTA,
            estado = EstadoActividad.PENDIENTE,
            esfuerzo = 1.0,
            progreso = 10
        )

        // ---- Metodología de la Investigación ---------------------------------
        // Subtarea con sesiones y pesos personalizados 60/40 -> 60 %.
        // Actividad equitativa entre sus 3 subtareas -> (100 + 60 + 0) / 3 = 53 %.
        val proyectoMetodologia = crearActividad(
            nombre = "Proyecto de investigación de Metodología",
            descripcion = "Artículo de revisión con fuentes académicas.",
            tipo = TipoActividad.PROYECTO,
            cursoId = cursoMetodologia.id,
            fechaLimite = hoy.plusDays(8),
            prioridad = PrioridadActividad.ALTA,
            estado = EstadoActividad.EN_PROGRESO,
            esfuerzo = 8.0
        )
        crearSubtarea(
            actividadId = proyectoMetodologia.id,
            nombre = "Revisar fuentes bibliográficas",
            estado = EstadoActividad.COMPLETADA,
            prioridad = PrioridadActividad.MEDIA,
            progreso = 100
        )
        val redactarMarco = crearSubtarea(
            actividadId = proyectoMetodologia.id,
            nombre = "Redactar marco teórico",
            estado = EstadoActividad.EN_PROGRESO,
            prioridad = PrioridadActividad.MEDIA
        )
        val sesionMarcoUno = crearSesion(
            subtareaId = redactarMarco.id,
            fecha = hoy.minusDays(1),
            hora = hora(15),
            duracion = 60
        )
        finalizarSesion(sesionMarcoUno, en(hoy.minusDays(1), 15), minutos = 60)
        val sesionMarcoDos = crearSesion(
            subtareaId = redactarMarco.id,
            fecha = hoy.plusDays(1),
            hora = hora(15),
            duracion = 60
        )
        repo.actualizarPesosSubtarea(
            redactarMarco.id,
            mapOf(sesionMarcoUno.id to 60, sesionMarcoDos.id to 40)
        )
        val prepararSustentacion = crearSubtarea(
            actividadId = proyectoMetodologia.id,
            nombre = "Preparar sustentación",
            estado = EstadoActividad.PENDIENTE,
            prioridad = PrioridadActividad.BAJA
        )
        crearSesion(
            subtareaId = prepararSustentacion.id,
            fecha = hoy.plusDays(3),
            hora = hora(10),
            duracion = 60
        )

        // Todas las unidades al 100 %, pero el estado sigue PENDIENTE:
        // el progreso automático nunca cambia el estado manual.
        val anteproyecto = crearActividad(
            nombre = "Entrega de anteproyecto",
            descripcion = "Todas sus subtareas están completas; el estado se cambia a mano.",
            tipo = TipoActividad.TAREA,
            cursoId = cursoMetodologia.id,
            fechaLimite = hoy.plusDays(6),
            prioridad = PrioridadActividad.ALTA,
            estado = EstadoActividad.PENDIENTE,
            esfuerzo = 3.0
        )
        crearSubtarea(
            actividadId = anteproyecto.id,
            nombre = "Definir pregunta de investigación",
            estado = EstadoActividad.COMPLETADA,
            prioridad = PrioridadActividad.ALTA,
            progreso = 100
        )
        crearSubtarea(
            actividadId = anteproyecto.id,
            nombre = "Justificar el problema",
            estado = EstadoActividad.COMPLETADA,
            prioridad = PrioridadActividad.MEDIA,
            progreso = 100
        )

        // ---- Ciclo pasado: historial -----------------------------------------
        crearActividad(
            nombre = "Ensayo sobre la Ilustración",
            descripcion = "Ensayo final del curso.",
            tipo = TipoActividad.TAREA,
            cursoId = cursoHistoria.id,
            fechaLimite = finPasado.minusDays(15),
            prioridad = PrioridadActividad.MEDIA,
            estado = EstadoActividad.COMPLETADA,
            esfuerzo = 4.0,
            progreso = 100
        )
        crearActividad(
            nombre = "Examen final de Álgebra Lineal",
            tipo = TipoActividad.EVALUACION,
            cursoId = cursoAlgebra.id,
            fechaLimite = finPasado.minusDays(5),
            prioridad = PrioridadActividad.ALTA,
            estado = EstadoActividad.COMPLETADA,
            esfuerzo = 5.0,
            progreso = 100
        )

        // ---- Disponibilidad --------------------------------------------------
        repo.asegurarDisponibilidadHabitual()
        repo.guardarDiaHabitual(
            diaSemana = DiaSemana.LUNES,
            noDisponible = false,
            intervalos = listOf(
                RangoHorario(hora(8), hora(10)),
                RangoHorario(hora(18), hora(20))
            )
        )
        repo.guardarDiaHabitual(
            diaSemana = DiaSemana.MARTES,
            noDisponible = false,
            intervalos = listOf(RangoHorario(hora(9), hora(11)))
        )
        repo.guardarDiaHabitual(
            diaSemana = DiaSemana.MIERCOLES,
            noDisponible = false,
            intervalos = listOf(
                RangoHorario(hora(14), hora(16)),
                RangoHorario(hora(18), hora(19, 30))
            )
        )
        repo.guardarDiaHabitual(
            diaSemana = DiaSemana.JUEVES,
            noDisponible = false,
            intervalos = listOf(RangoHorario(hora(8), hora(10)))
        )
        repo.guardarDiaHabitual(
            diaSemana = DiaSemana.VIERNES,
            noDisponible = false,
            intervalos = listOf(RangoHorario(hora(15), hora(17)))
        )
        repo.guardarDiaHabitual(
            diaSemana = DiaSemana.SABADO,
            noDisponible = false,
            intervalos = listOf(RangoHorario(hora(9), hora(12)))
        )
        repo.guardarDiaHabitual(
            diaSemana = DiaSemana.DOMINGO,
            noDisponible = true,
            intervalos = emptyList()
        )
        // Excepción con horario propio (mañana) y excepción de día no disponible.
        repo.guardarExcepcion(
            fecha = hoy.plusDays(1),
            noDisponible = false,
            intervalos = listOf(
                RangoHorario(hora(7), hora(9)),
                RangoHorario(hora(19), hora(21))
            )
        )
        repo.guardarExcepcion(
            fecha = hoy.plusDays(3),
            noDisponible = true,
            intervalos = emptyList()
        )
    }

    // ---------------------------------------------------------- Verificación

    private suspend fun verificar(hoy: LocalDate) {
        assertEquals(3, contar("ciclos_academicos"))
        assertEquals(7, contar("cursos"))
        assertEquals(8, contar("bloques_de_clase"))
        assertEquals(19, contar("actividades"))
        assertEquals(16, contar("subtareas"))
        assertEquals(15, contar("sesiones"))
        assertEquals(7, contar("disponibilidad_habitual"))
        assertEquals(8, contar("intervalos_habituales"))
        assertEquals(2, contar("disponibilidad_excepciones"))
        assertEquals(2, contar("intervalos_excepcion"))

        val ciclos = repo.getAllCiclos().first()
        assertEquals(3, ciclos.size)
        val cicloFuturo = ciclos.first { it.fechaInicio.isAfter(hoy) }
        assertTrue(repo.getCursosByCiclo(cicloFuturo.id).first().isEmpty())
        assertEquals(7, repo.getAllCursosConCiclo().first().size)

        val actividades = repo.getAllActividadesConCurso().first().associateBy { it.actividad.nombre }
        assertEquals(19, actividades.size)
        fun actividad(nombre: String): Actividad = actividades.getValue(nombre).actividad

        // Cobertura de tipos, prioridades y estados.
        val todas = actividades.values.map { it.actividad }
        assertEquals(TipoActividad.entries.toSet(), todas.map { it.tipo }.toSet())
        assertEquals(PrioridadActividad.entries.toSet(), todas.map { it.prioridad }.toSet())
        assertEquals(EstadoActividad.entries.toSet(), todas.map { it.estado }.toSet())

        // Progreso manual (sin unidades).
        assertEquals(25, actividad("Leer capítulo 3: derivadas y aplicaciones").progreso)
        assertEquals(40, actividad("Problema de optimización").progreso)
        assertEquals(10, actividad("Entrega de formulario de beca").progreso)
        assertEquals(60, actividad("Grabación de presentación oral").progreso)
        assertEquals(0, actividad("Renovar carnet universitario").progreso)
        assertNull(actividad("Renovar carnet universitario").fechaLimite)
        assertNull(actividades.getValue("Renovar carnet universitario").nombreCurso)

        // Progreso automático equitativo, personalizado y mixto.
        assertEquals(40, actividad("Proyecto integrador de POO").progreso)
        assertEquals(70, actividad("Prácticas de laboratorio de POO").progreso)
        assertEquals(83, actividad("Examen parcial de Cálculo II").progreso)
        assertEquals(50, actividad("Tarea de laboratorio de Física").progreso)
        assertEquals(35, actividad("Exposición de dinámica rotacional").progreso)
        assertEquals(0, actividad("Repaso de cinemática").progreso)
        assertEquals(53, actividad("Proyecto de investigación de Metodología").progreso)
        assertEquals(65, actividad("Informe de optimización").progreso)

        // El progreso nunca cambia el estado manual.
        assertEquals(100, actividad("Entrega de anteproyecto").progreso)
        assertEquals(EstadoActividad.PENDIENTE, actividad("Entrega de anteproyecto").estado)
        assertEquals(0, actividad("Repaso de cinemática").progreso)
        assertEquals(EstadoActividad.EN_PROGRESO, actividad("Repaso de cinemática").estado)

        // Condición "Vencida": pasada y no completada; hoy aún no vence;
        // completada con fecha pasada no es vencida.
        assertEquals(hoy, actividad("Quiz de la unidad 2").fechaLimite)
        assertFalse(actividad("Quiz de la unidad 2").estaVencida(hoy))
        assertTrue(actividad("Tarea de laboratorio de Física").estaVencida(hoy))
        assertTrue(actividad("Problema de optimización").estaVencida(hoy))
        assertFalse(actividad("Entrega de práctica 1 de POO").estaVencida(hoy))
        assertTrue(actividad("Ensayo sobre la Ilustración").fechaLimite!!.isBefore(hoy))
        assertFalse(actividad("Ensayo sobre la Ilustración").estaVencida(hoy))

        // Subtareas: manuales y calculadas desde sus sesiones.
        val subtareas = repo.observarTodasLasSubtareas().first().associateBy { it.nombre }
        assertEquals(16, subtareas.size)
        assertEquals(50, subtareas.getValue("Repasar límites y continuidad").progreso)
        assertEquals(60, subtareas.getValue("Redactar marco teórico").progreso)

        // Pesos persistidos por grupo.
        assertEquals(
            setOf(50, 30, 20),
            repo.obtenerUnidadesActividad(actividad("Informe de optimización").id)
                .mapNotNull { it.pesoPorcentual }.toSet()
        )
        assertEquals(
            setOf(70, 30),
            repo.obtenerUnidadesActividad(actividad("Prácticas de laboratorio de POO").id)
                .mapNotNull { it.pesoPorcentual }.toSet()
        )
        assertEquals(
            setOf(60, 40),
            repo.obtenerUnidadesSubtarea(subtareas.getValue("Redactar marco teórico").id)
                .mapNotNull { it.pesoPorcentual }.toSet()
        )
        assertTrue(
            repo.obtenerUnidadesActividad(actividad("Proyecto integrador de POO").id)
                .all { it.pesoPorcentual == null }
        )

        // Estados de sesión y progreso.
        val sesionesExpo = repo.observarSesionesDeActividad(
            actividad("Exposición de dinámica rotacional").id
        ).first()
        assertEquals(4, sesionesExpo.size)
        assertEquals(
            1,
            sesionesExpo.count { it.estado == EstadoSesion.FINALIZADA && it.progreso == 100 }
        )
        val pausada = sesionesExpo.single { it.estado == EstadoSesion.PAUSADA }
        assertEquals(40, pausada.progreso)
        assertEquals(20, pausada.tiempoTrabajadoMinutos)
        assertEquals(
            1,
            sesionesExpo.count {
                it.fechaHoraProgramada == null && it.estado == EstadoSesion.PENDIENTE
            }
        )

        val sesionesRepaso = repo.observarSesionesDeActividad(actividad("Repaso de cinemática").id).first()
        val enMarcha = sesionesRepaso.single { it.estado == EstadoSesion.EN_MARCHA }
        assertEquals(0, enMarcha.progreso)
        assertTrue(enMarcha.horaInicioReal != null && enMarcha.horaFinEsperada != null)

        val sinProgramar = repo.observarSesionesSinProgramar().first()
        assertEquals(1, sinProgramar.size)
        assertEquals("Exposición de dinámica rotacional", sinProgramar.single().nombreActividad)

        // Disponibilidad habitual y excepciones.
        val habitual = repo.getDisponibilidadHabitualCompleta()
        assertEquals(7, habitual.size)
        assertTrue(
            habitual.first { it.disponibilidad.diaSemana == DiaSemana.DOMINGO }.intervalos.isEmpty()
        )
        assertTrue(
            habitual.first { it.disponibilidad.diaSemana == DiaSemana.DOMINGO }
                .disponibilidad.noDisponible
        )
        assertEquals(
            2,
            habitual.first { it.disponibilidad.diaSemana == DiaSemana.LUNES }.intervalos.size
        )
        val excepciones = repo.getExcepcionesDisponibilidadCompletas()
        assertEquals(2, excepciones.size)
        assertEquals(
            2,
            excepciones.first { it.excepcion.fecha == hoy.plusDays(1) }.intervalos.size
        )
        assertTrue(
            excepciones.first { it.excepcion.fecha == hoy.plusDays(3) }.excepcion.noDisponible
        )

        // Bloques de clase: 2 de Cálculo II, 1 del ciclo pasado y aviso de
        // superposición entre Cálculo y Física los lunes.
        val cursos = repo.getAllCursosConCiclo().first().associateBy { it.curso.nombre }
        val calculo = cursos.getValue("Cálculo II").curso
        val fisica = cursos.getValue("Física Mecánica").curso
        assertEquals(2, repo.getBloquesDeCurso(calculo.id).size)
        assertEquals(1, repo.getBloquesDeCurso(fisica.id).size)
        val conflicto = repo.buscarBloquesEnConflicto(
            BloqueDeClase(
                cursoId = calculo.id,
                diaSemana = DiaSemana.LUNES,
                horaInicio = hora(9),
                horaFin = hora(10)
            )
        )
        assertTrue(conflicto.any { it.nombreCurso == "Física Mecánica" })
        // En el día de hoy solo entran los bloques del ciclo actual (7).
        assertEquals(
            7,
            repo.observarBloquesCalendarioEnRango(hoy, hoy).first().size
        )
    }

    // -------------------------------------------------------------- Helpers

    private suspend fun crearCiclo(nombre: String, inicio: LocalDate, fin: LocalDate): CicloAcademico {
        val id = repo.insertCiclo(CicloAcademico(nombre = nombre, fechaInicio = inicio, fechaFin = fin))
        return repo.getCicloById(id)!!
    }

    private suspend fun crearCurso(cicloId: Long, nombre: String): Curso {
        val id = repo.insertCurso(Curso(cicloId = cicloId, nombre = nombre))
        return repo.getCursoById(id)!!
    }

    private suspend fun crearActividad(
        nombre: String,
        descripcion: String? = null,
        tipo: TipoActividad,
        cursoId: Long? = null,
        fechaLimite: LocalDate? = null,
        prioridad: PrioridadActividad,
        estado: EstadoActividad = EstadoActividad.PENDIENTE,
        esfuerzo: Double? = null,
        progreso: Int = 0
    ): Actividad {
        val id = repo.insertActividad(
            Actividad(
                nombre = nombre,
                descripcion = descripcion,
                tipo = tipo,
                cursoId = cursoId,
                fechaLimite = fechaLimite,
                prioridad = prioridad,
                esfuerzoEstimado = esfuerzo,
                estado = estado,
                progreso = progreso
            )
        )
        return repo.getActividadById(id)!!
    }

    private suspend fun crearSubtarea(
        actividadId: Long,
        nombre: String,
        estado: EstadoActividad = EstadoActividad.PENDIENTE,
        prioridad: PrioridadActividad,
        progreso: Int = 0,
        descripcion: String? = null
    ): Subtarea {
        val id = repo.insertSubtarea(
            Subtarea(
                actividadId = actividadId,
                nombre = nombre,
                descripcion = descripcion,
                estado = estado,
                prioridad = prioridad,
                progreso = progreso
            )
        )
        return repo.getSubtareaById(id)!!
    }

    private suspend fun crearSesion(
        actividadId: Long? = null,
        subtareaId: Long? = null,
        fecha: LocalDate? = null,
        hora: LocalTime? = null,
        duracion: Int? = null
    ): Sesion {
        val inicio = if (fecha != null && hora != null) LocalDateTime.of(fecha, hora) else null
        val id = repo.insertSesion(
            Sesion(
                actividadId = actividadId,
                subtareaId = subtareaId,
                fechaHoraProgramada = inicio,
                duracionPlanificadaMinutos = duracion
            )
        )
        return repo.getSesionById(id)!!
    }

    private suspend fun finalizarSesion(sesion: Sesion, inicio: LocalDateTime, minutos: Int) {
        repo.iniciarSesion(sesion.id, inicio)
        repo.finalizarSesion(sesion.id, inicio.plusMinutes(minutos.toLong()))
    }

    private suspend fun pausarSesion(
        sesion: Sesion,
        inicio: LocalDateTime,
        progreso: Int,
        minutosTrabajados: Int
    ) {
        repo.iniciarSesion(sesion.id, inicio)
        repo.pausarSesion(
            id = sesion.id,
            progreso = progreso,
            ahora = inicio.plusMinutes(minutosTrabajados.toLong())
        )
    }

    private fun contar(tabla: String): Int =
        app.database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $tabla").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    private fun nombreSemestre(inicio: LocalDate): String =
        "${inicio.year}-${if (inicio.monthValue <= 6) "I" else "II"}"

    private fun hora(h: Int, m: Int = 0): LocalTime = LocalTime.of(h, m)

    private fun en(dia: LocalDate, h: Int, m: Int = 0): LocalDateTime = LocalDateTime.of(dia, hora(h, m))

    private companion object {
        const val ARGUMENTO_SEMBRAR = "sembrarDatosDePrueba"
        const val TAG = "DatosPrueba"
    }
}
