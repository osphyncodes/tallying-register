package com.example.tallyingregister.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class DatabaseConverters {
    @TypeConverter
    fun frequencyToString(value: ReportingFrequency): String = value.name

    @TypeConverter
    fun stringToFrequency(value: String): ReportingFrequency = ReportingFrequency.valueOf(value)

    @TypeConverter
    fun statusToString(value: PeriodStatus): String = value.name

    @TypeConverter
    fun stringToStatus(value: String): PeriodStatus = PeriodStatus.valueOf(value)
}

@Database(
    entities = [
        ProjectEntity::class,
        SectionEntity::class,
        ElementEntity::class,
        ReportingPeriodEntity::class,
        TallyCountEntity::class,
        TallyEventEntity::class,
        ProjectTemplateEntity::class,
        TemplateSectionEntity::class,
        TemplateElementEntity::class
    ],
    version = 1,
    exportSchema = true
)
@TypeConverters(DatabaseConverters::class)
abstract class TallyDatabase : RoomDatabase() {
    abstract fun tallyDao(): TallyDao

    companion object {
        @Volatile
        private var instance: TallyDatabase? = null

        fun getInstance(context: Context): TallyDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TallyDatabase::class.java,
                    "tally-register.db"
                ).build().also { instance = it }
            }
    }
}
