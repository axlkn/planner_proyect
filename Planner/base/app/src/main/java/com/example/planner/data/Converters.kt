package com.example.planner.data

import androidx.room.TypeConverter
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * SQLite no tiene un tipo "fecha". Room pide TypeConverters para guardar
 * java.time.LocalDate y LocalDateTime como TEXT en formato ISO.
 *
 * Se elige ISO y no un timestamp numérico porque:
 * - ordena alfabéticamente igual que cronológicamente (para LocalDateTime
 *   dentro del mismo formato ISO_LOCAL_DATE_TIME),
 * - no depende de la zona horaria del dispositivo,
 * - es legible al inspeccionar la base de datos.
 *
 * LocalDateTime no tiene zona horaria: se guarda tal como la eligió el usuario
 * (hora local "de pared"), sin convertir a UTC, para que "las 10:00" siga
 * siendo "las 10:00" aunque cambie la zona del dispositivo.
 */
class Converters {

    @TypeConverter
    fun fromLocalDate(fecha: LocalDate?): String? = fecha?.format(DateTimeFormatter.ISO_LOCAL_DATE)

    @TypeConverter
    fun toLocalDate(texto: String?): LocalDate? = texto?.let { LocalDate.parse(it, DateTimeFormatter.ISO_LOCAL_DATE) }

    @TypeConverter
    fun fromLocalDateTime(fecha: LocalDateTime?): String? =
        fecha?.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

    @TypeConverter
    fun toLocalDateTime(texto: String?): LocalDateTime? =
        texto?.let { LocalDateTime.parse(it, DateTimeFormatter.ISO_LOCAL_DATE_TIME) }

    /** Horas de los intervalos de disponibilidad (p. ej. "08:00" o "08:30:00"). */
    @TypeConverter
    fun fromLocalTime(hora: LocalTime?): String? =
        hora?.format(DateTimeFormatter.ISO_LOCAL_TIME)

    @TypeConverter
    fun toLocalTime(texto: String?): LocalTime? =
        texto?.let { LocalTime.parse(it, DateTimeFormatter.ISO_LOCAL_TIME) }
}
