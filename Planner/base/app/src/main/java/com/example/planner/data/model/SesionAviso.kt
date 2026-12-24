package com.example.planner.data.model

import java.time.LocalDateTime

/**
 * RN-PLA-19/20: aviso de fin de sesión.
 *
 * - Al iniciar una sesión EN_MARCHA con duración planificada se programa un
 *   aviso 15 minutos después de [Sesion.horaFinEsperada].
 * - Cuando el aviso se muestra se guarda [Sesion.avisoFinalizacionEn] y se
 *   programa la transición automática a INCOMPLETA 2 horas después de ESE
 *   aviso (no después de la hora de fin esperada).
 */
const val MINUTOS_AVISO_FIN_SESION: Long = 15L
const val HORAS_INCOMPLETA_POR_AVISO_SESION: Long = 2L

/**
 * Momento en el que debe mostrarse el aviso de fin de sesión, o `null` si no
 * corresponde programarlo:
 * - solo aplica a sesiones EN_MARCHA;
 * - requiere [Sesion.horaFinEsperada] (hay duración/planificación conocida);
 * - una vez mostrado el aviso ([Sesion.avisoFinalizacionEn] != null) no se
 *   vuelve a programar el mismo aviso mientras se espera la respuesta.
 */
fun Sesion.fechaHoraAvisoFinalizacion(): LocalDateTime? {
    if (estado != EstadoSesion.EN_MARCHA) return null
    if (avisoFinalizacionEn != null) return null
    val finEsperado = horaFinEsperada ?: return null
    return finEsperado.plusMinutes(MINUTOS_AVISO_FIN_SESION)
}

/**
 * Momento en el que la sesión pasa automáticamente a INCOMPLETA por no haber
 * respondido al aviso, o `null` si no hay aviso pendiente:
 * - solo aplica a sesiones EN_MARCHA con [Sesion.avisoFinalizacionEn];
 * - el disparo es exactamente avisoFinalizacionEn + 2 horas (RN-PLA-20).
 */
fun Sesion.fechaHoraIncompletaPorAviso(): LocalDateTime? {
    if (estado != EstadoSesion.EN_MARCHA) return null
    val aviso = avisoFinalizacionEn ?: return null
    return aviso.plusHours(HORAS_INCOMPLETA_POR_AVISO_SESION)
}
