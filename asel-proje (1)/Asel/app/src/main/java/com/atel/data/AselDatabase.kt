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

/** Büyüme kayıtları - Boy, kilo, baş çevresi */
@Entity(tableName = "growth_records")
data class GrowthRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long = System.currentTimeMillis(),
    val weightKg: Float = 0f, // kilogram
    val heightCm: Float = 0f, // santimetre
    val headCircumferenceCm: Float = 0f, // baş çevresi
    val notes: String = "",
    val ageInDays: Int = 0 // WHO percentile hesabı için
)

/** Milestone kayıtları - İlk gülümseme, adım, kelime vb */
@Entity(tableName = "milestones")
data class Milestone(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String = "", // smile, roll, sit, crawl, stand, walk, word, tooth, etc.
    val title: String = "",
    val description: String = "",
    val date: Long = System.currentTimeMillis(),
    val ageInDays: Int = 0,
    val photos: String = "", // JSON array of photo paths
    val celebrated: Boolean = false
)

/** Hatırlatma geçmişi - Tamamlanan/atlanan */
@Entity(tableName = "reminder_history")
data class ReminderHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val reminderId: Long = 0,
    val reminderTitle: String = "",
    val reminderType: String = "",
    val scheduledTime: Long = 0L, // planlanan zaman
    val completedTime: Long? = null, // tamamlandıysa gerçek zaman
    val status: String = "completed", // completed, skipped, missed
    val notes: String = ""
)

/** Aşı kayıtları */
@Entity(tableName = "vaccinations")
data class Vaccination(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "", // BCG, Hepatit B, KKK vb
    val scheduledDate: Long = 0L,
    val completedDate: Long? = null,
    val location: String = "", // hastane/sağlık ocağı
    val notes: String = "",
    val nextDose: Long? = null // bir sonraki doz varsa
)

/** Diş çıkarma takibi */
@Entity(tableName = "teeth")
data class ToothRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val toothNumber: Int = 0, // 1-20 (süt dişleri)
    val toothName: String = "", // "Alt çene orta kesici sol"
    val dateEmerged: Long = System.currentTimeMillis(),
    val ageInDays: Int = 0,
    val notes: String = ""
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

@Dao
interface GrowthRecordDao {
    @Query("SELECT * FROM growth_records ORDER BY date DESC")
    suspend fun getAllRecords(): List<GrowthRecord>
    
    @Query("SELECT * FROM growth_records ORDER BY date DESC LIMIT 1")
    suspend fun getLatestRecord(): GrowthRecord?
    
    @Insert
    suspend fun insertRecord(record: GrowthRecord): Long
    
    @Update
    suspend fun updateRecord(record: GrowthRecord)
    
    @Delete
    suspend fun deleteRecord(record: GrowthRecord)
}

@Dao
interface MilestoneDao {
    @Query("SELECT * FROM milestones ORDER BY date DESC")
    suspend fun getAllMilestones(): List<Milestone>
    
    @Query("SELECT * FROM milestones WHERE type = :type ORDER BY date DESC")
    suspend fun getMilestonesByType(type: String): List<Milestone>
    
    @Insert
    suspend fun insertMilestone(milestone: Milestone): Long
    
    @Update
    suspend fun updateMilestone(milestone: Milestone)
    
    @Delete
    suspend fun deleteMilestone(milestone: Milestone)
}

@Dao
interface ReminderHistoryDao {
    @Query("SELECT * FROM reminder_history ORDER BY scheduledTime DESC LIMIT :limit")
    suspend fun getRecentHistory(limit: Int = 100): List<ReminderHistory>
    
    // V2 FIX: getAllHistory metodu eklendi
    @Query("SELECT * FROM reminder_history ORDER BY scheduledTime DESC")
    suspend fun getAllHistory(): List<ReminderHistory>
    
    @Query("SELECT * FROM reminder_history WHERE reminderId = :reminderId ORDER BY scheduledTime DESC")
    suspend fun getHistoryForReminder(reminderId: Long): List<ReminderHistory>
    
    @Query("SELECT * FROM reminder_history WHERE DATE(scheduledTime/1000, 'unixepoch') = :date ORDER BY scheduledTime DESC")
    suspend fun getHistoryByDate(date: String): List<ReminderHistory>
    
    @Insert
    suspend fun insertHistory(history: ReminderHistory): Long
    
    // V2 FIX: updateHistory metodu eklendi
    @Update
    suspend fun updateHistory(history: ReminderHistory)
    
    @Query("DELETE FROM reminder_history WHERE scheduledTime < :beforeTimestamp")
    suspend fun deleteOldHistory(beforeTimestamp: Long)
}

@Dao
interface VaccinationDao {
    @Query("SELECT * FROM vaccinations ORDER BY scheduledDate ASC")
    suspend fun getAllVaccinations(): List<Vaccination>
    
    @Query("SELECT * FROM vaccinations WHERE completedDate IS NULL ORDER BY scheduledDate ASC")
    suspend fun getPendingVaccinations(): List<Vaccination>
    
    @Insert
    suspend fun insertVaccination(vaccination: Vaccination): Long
    
    @Update
    suspend fun updateVaccination(vaccination: Vaccination)
    
    @Delete
    suspend fun deleteVaccination(vaccination: Vaccination)
}

@Dao
interface ToothRecordDao {
    @Query("SELECT * FROM teeth ORDER BY dateEmerged DESC")
    suspend fun getAllTeeth(): List<ToothRecord>
    
    @Query("SELECT COUNT(*) FROM teeth")
    suspend fun getToothCount(): Int
    
    @Insert
    suspend fun insertTooth(tooth: ToothRecord): Long
    
    @Delete
    suspend fun deleteTooth(tooth: ToothRecord)
}

@Database(
    entities = [
        BabyProfile::class,
        CryEvent::class,
        Reminder::class,
        DailyStats::class,
        GrowthRecord::class,
        Milestone::class,
        ReminderHistory::class,
        Vaccination::class,
        ToothRecord::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AselDatabase : RoomDatabase() {
    abstract fun babyProfileDao(): BabyProfileDao
    abstract fun cryEventDao(): CryEventDao
    abstract fun reminderDao(): ReminderDao
    abstract fun dailyStatsDao(): DailyStatsDao
    abstract fun growthRecordDao(): GrowthRecordDao
    abstract fun milestoneDao(): MilestoneDao
    abstract fun reminderHistoryDao(): ReminderHistoryDao
    abstract fun vaccinationDao(): VaccinationDao
    abstract fun toothRecordDao(): ToothRecordDao
    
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
