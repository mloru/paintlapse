package it.mirkolorusso.paintlapse.data

import androidx.room.TypeConverter
import java.time.Instant

/** Room sa salvare solo tipi semplici: qui si dice come convertire gli altri. */
class Converters {
    @TypeConverter
    fun instantToMillis(value: Instant?): Long? = value?.toEpochMilli()

    @TypeConverter
    fun millisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)

    @TypeConverter
    fun statusToCode(value: PaintingStatus): String = value.code

    @TypeConverter
    fun codeToStatus(value: String): PaintingStatus = PaintingStatus.fromCode(value)
}
