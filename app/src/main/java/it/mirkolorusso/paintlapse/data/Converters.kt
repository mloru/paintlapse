package it.mirkolorusso.paintlapse.data

import androidx.room.TypeConverter
import java.time.Instant
import java.time.LocalDate

/** Room sa salvare solo tipi semplici: qui si dice come convertire gli altri. */
class Converters {
    @TypeConverter
    fun instantToMillis(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun millisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    /** Un giorno senza ora né fuso: si salva il numero di giorni dal 1970. */
    @TypeConverter
    fun dateToEpochDay(value: LocalDate?): Long? = value?.toEpochDay()

    @TypeConverter
    fun epochDayToDate(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)

    @TypeConverter
    fun statusToCode(value: PaintingStatus): String = value.code

    @TypeConverter
    fun codeToStatus(value: String): PaintingStatus = PaintingStatus.fromCode(value)
}
