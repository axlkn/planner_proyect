package com.example.planner.data.model

/**
 * Enumeraciones del dominio de actividades.
 *
 * Room las persiste automáticamente como texto usando el NOMBRE de la constante
 * (p. ej. "EN_PROGRESO"). Por eso conviene no renombrar constantes ya guardadas
 * sin una migración que actualice los valores existentes.
 *
 * Sus etiquetas para mostrar en la interfaz viven en ui/ (no aquí): el modelo
 * de datos no debería depender de cómo se presenta la información.
 */
enum class TipoActividad {
    TAREA, PROYECTO, EVALUACION, EVENTO_ACADEMICO
}

enum class PrioridadActividad {
    BAJA, MEDIA, ALTA
}

enum class EstadoActividad {
    PENDIENTE, EN_PROGRESO, COMPLETADA
}

/**
 * Estados de una sesión de trabajo.
 *
 * INCOMPLETA ya forma parte del enum para no romper la representación
 * persistida cuando la segunda entrega (WorkManager) la use; en esta entrega
 * ningún flujo automático la asigna.
 */
enum class EstadoSesion {
    PENDIENTE, EN_MARCHA, PAUSADA, FINALIZADA, INCOMPLETA
}

/**
 * Días de la semana para la disponibilidad habitual. Se persiste por nombre,
 * igual que el resto de enums; el orden coincide con lunes..domingo.
 */
enum class DiaSemana {
    LUNES, MARTES, MIERCOLES, JUEVES, VIERNES, SABADO, DOMINGO
}

/**
 * Modalidad opcional de un bloque de clase. Se persiste por nombre; `null`
 * significa "sin modalidad indicada".
 */
enum class ModalidadBloque {
    PRESENCIAL, VIRTUAL
}
