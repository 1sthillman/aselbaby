package com.atel.data

import android.content.Context
import androidx.room.*
import java.util.*

/** Bebek profili */
@Entity(tableName = "baby_profile")
data class BabyProfile(
    @PrimaryKey val id: Int = 1,
    val name: String = "",
    val birthDate: Long = 0L,
    val photo: String = "", // base64 veya path
    val gender: String = "unknown" // male, female, unknown
)

/** Ağlama kayıtları */
@Entity(tableName = "cry_events")
data class CryEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val probability: Float = 0f,
    val duration: Int = 0, // saniye
    val confirmed: Boolean? = null, // null=bekliyor, true=doğru, false=yanlış
    val note: String = ""
)

/** Hatırlatmalar - İlaç, vitamin, mama vs */
@Entity(tableName = "reminders")
data class Reminder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val description: String = "",
    val type: String = "", // medicine, vitamin, food, diaper, other
    val icon: String = "💊",
    val hour: Int = 9, // 0-23
    val minute: Int = 0, // 0-59
    val time: String = "09:00", // HH:mm format
    val days: String = "1234567", // Pazartesi=1, Pazar=7
    val enabled: Boolean = true,
    val lastTriggered: Long = 0L,
    val notes: String = "",
    val notificationSound: String = "default", // default, custom resource name, or file uri
    val randomSound: Boolean = false
)

/** İstatistikler - Günlük özet */
@Entity(tableName = "daily_stats")
data class DailyStats(
    @PrimaryKey val date: String = "", // yyyy-MM-dd
    val cryCount: Int = 0,
    val totalCryDuration: Int = 0, // saniye
    val totalDurationMinutes: Int = 0, // dakika
    val averageCryDuration: Int = 0,
    val averageDurationMinutes: Int = 0, // dakika
    val longestCryDuration: Int = 0,
    val quietestHour: Int = -1, // 0-23
    val busiestHour: Int = -1,
    val falseAlarms: Int = 0
)

// DAOs
@Dao
interface BabyProfileDao {
    @Query("SELECT * FROM baby_profile WHERE id = 1")
    suspend fun getProfile(): BabyProfile?
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: BabyProfile)
}

@Dao
interface CryEventDao {
    @Query("SELECT * FROM cry_events ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentEvents(limit: Int = 50): List<CryEvent>
    
    @Query("SELECT * FROM cry_events WHERE DATE(timestamp/1000, 'unixepoch') = :date ORDER BY timestamp DESC")
    suspend fun getEventsByDate(date: String): List<CryEvent>
    
    @Query("SELECT * FROM cry_events WHERE timestamp >= :startTime AND timestamp <= :endTime ORDER BY timestamp DESC")
    suspend fun getEventsBetween(startTime: Long, endTime: Long): List<CryEvent>
    
    @Insert
    suspend fun insertEvent(event: CryEvent): Long
    
    @Update
    suspend fun updateEvent(event: CryEvent)
    
    @Query("SELECT COUNT(*) FROM cry_events WHERE timestamp >= :since")
    suspend fun getCountSince(since: Long): Int
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders ORDER BY time ASC")
    suspend fun getAllReminders(): List<Reminder>
    
    @Query("SELECT * FROM reminders WHERE enabled = 1")
    suspend fun getActiveReminders(): List<Reminder>
    
    @Insert
    suspend fun insertReminder(reminder: Reminder): Long
    
    @Update
    suspend fun updateReminder(reminder: Reminder)
    
    @Delete
    suspend fun deleteReminder(reminder: Reminder)
}

@Dao
interface DailyStatsDao {
    @Query("SELECT * FROM daily_stats ORDER BY date DESC LIMIT :days")
    suspend fun getRecentStats(days: Int = 7): List<DailyStats>
    
    @Query("SELECT * FROM daily_stats WHERE date = :date")
    suspend fun getStatsByDate(date: String): DailyStats?
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStats(stats: DailyStats)
}

@Database(
    entities = [BabyProfile::class, CryEvent::class, Reminder::class, DailyStats::class],
    version = 2,
    exportSchema = false
)
abstract class AselDatabase : RoomDatabase() {
    abstract fun babyProfileDao(): BabyProfileDao
    abstract fun cryEventDao(): CryEventDao
    abstract fun reminderDao(): ReminderDao
    abstract fun dailyStatsDao(): DailyStatsDao
    
    companion object {
        @Volatile private var INSTANCE: AselDatabase? = null
        
        fun getInstance(context: Context): AselDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AselDatabase::class.java,
                    "asel_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
