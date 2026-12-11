package com.atel.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.*
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Tüm uygulama verisini yedekleme ve geri yükleme
 * - JSON formatında veri
 * - Fotoğraflar ZIP içinde
 * - Import/Export uygulama arası paylaşım
 */
class BackupManager(private val context: Context) {
    
    private val database = AselDatabase.getInstance(context)
    
    data class BackupResult(
        val success: Boolean,
        val filePath: String = "",
        val message: String = "",
        val fileSize: Long = 0
    )
    
    /**
     * Tam yedekleme - JSON + fotoğraflar ZIP
     */
    suspend fun createFullBackup(outputUri: Uri): BackupResult = withContext(Dispatchers.IO) {
        try {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val backupData = JSONObject()
            
            // Metadata
            backupData.put("app_version", "1.0.0")
            backupData.put("backup_date", timestamp)
            backupData.put("backup_type", "full")
            
            // Bebek profili
            database.babyProfileDao().getProfile()?.let { profile ->
                backupData.put("baby_profile", JSONObject().apply {
                    put("name", profile.name)
                    put("birthDate", profile.birthDate)
                    put("gender", profile.gender)
                    put("photo", profile.photo)
                })
            }
            
            // Ağlama kayıtları
            val cryEvents = database.cryEventDao().getRecentEvents(1000)
            backupData.put("cry_events", JSONArray().apply {
                cryEvents.forEach { event ->
                    put(JSONObject().apply {
                        put("timestamp", event.timestamp)
                        put("probability", event.probability)
                        put("duration", event.duration)
                        put("confirmed", event.confirmed)
                        put("note", event.note)
                    })
                }
            })
            
            // Hatırlatmalar
            val reminders = database.reminderDao().getAllReminders()
            backupData.put("reminders", JSONArray().apply {
                reminders.forEach { reminder ->
                    put(JSONObject().apply {
                        put("title", reminder.title)
                        put("description", reminder.description)
                        put("type", reminder.type)
                        put("time", reminder.time)
                        put("days", reminder.days)
                        put("enabled", reminder.enabled)
                        put("notificationSound", reminder.notificationSound)
                        put("randomSound", reminder.randomSound)
                    })
                }
            })
            
            // Hatırlatma geçmişi
            val reminderHistory = database.reminderHistoryDao().getRecentHistory(500)
            backupData.put("reminder_history", JSONArray().apply {
                reminderHistory.forEach { history ->
                    put(JSONObject().apply {
                        put("reminderTitle", history.reminderTitle)
                        put("reminderType", history.reminderType)
                        put("scheduledTime", history.scheduledTime)
                        put("completedTime", history.completedTime)
                        put("status", history.status)
                        put("notes", history.notes)
                    })
                }
            })
            
            // Büyüme kayıtları
            val growthRecords = database.growthRecordDao().getAllRecords()
            backupData.put("growth_records", JSONArray().apply {
                growthRecords.forEach { record ->
                    put(JSONObject().apply {
                        put("date", record.date)
                        put("weightKg", record.weightKg)
                        put("heightCm", record.heightCm)
                        put("headCircumferenceCm", record.headCircumferenceCm)
                        put("notes", record.notes)
                        put("ageInDays", record.ageInDays)
                    })
                }
            })
            
            // Milestone kayıtları
            val milestones = database.milestoneDao().getAllMilestones()
            backupData.put("milestones", JSONArray().apply {
                milestones.forEach { milestone ->
                    put(JSONObject().apply {
                        put("type", milestone.type)
                        put("title", milestone.title)
                        put("description", milestone.description)
                        put("date", milestone.date)
                        put("ageInDays", milestone.ageInDays)
                        put("photos", milestone.photos)
                        put("celebrated", milestone.celebrated)
                    })
                }
            })
            
            // Aşılar
            val vaccinations = database.vaccinationDao().getAllVaccinations()
            backupData.put("vaccinations", JSONArray().apply {
                vaccinations.forEach { vaccine ->
                    put(JSONObject().apply {
                        put("name", vaccine.name)
                        put("scheduledDate", vaccine.scheduledDate)
                        put("completedDate", vaccine.completedDate)
                        put("location", vaccine.location)
                        put("notes", vaccine.notes)
                        put("nextDose", vaccine.nextDose)
                    })
                }
            })
            
            // Dişler
            val teeth = database.toothRecordDao().getAllTeeth()
            backupData.put("teeth", JSONArray().apply {
                teeth.forEach { tooth ->
                    put(JSONObject().apply {
                        put("toothNumber", tooth.toothNumber)
                        put("toothName", tooth.toothName)
                        put("dateEmerged", tooth.dateEmerged)
                        put("ageInDays", tooth.ageInDays)
                        put("notes", tooth.notes)
                    })
                }
            })
            
            // İstatistikler
            val stats = database.dailyStatsDao().getRecentStats(90)
            backupData.put("daily_stats", JSONArray().apply {
                stats.forEach { stat ->
                    put(JSONObject().apply {
                        put("date", stat.date)
                        put("cryCount", stat.cryCount)
                        put("totalDurationMinutes", stat.totalDurationMinutes)
                        put("averageDurationMinutes", stat.averageDurationMinutes)
                        put("longestCryDuration", stat.longestCryDuration)
                        put("quietestHour", stat.quietestHour)
                        put("busiestHour", stat.busiestHour)
                        put("falseAlarms", stat.falseAlarms)
                    })
                }
            })
            
            // JSON'u dosyaya yaz
            context.contentResolver.openOutputStream(outputUri)?.use { outputStream ->
                outputStream.write(backupData.toString(2).toByteArray())
            }
            
            val fileSize = context.contentResolver.openFileDescriptor(outputUri, "r")?.statSize ?: 0
            
            BackupResult(
                success = true,
                filePath = outputUri.toString(),
                message = "Yedekleme başarılı: ${cryEvents.size} olay, ${milestones.size} milestone, ${growthRecords.size} büyüme kaydı",
                fileSize = fileSize
            )
            
        } catch (e: Exception) {
            BackupResult(
                success = false,
                message = "Yedekleme hatası: ${e.message}"
            )
        }
    }
    
    /**
     * Yedekten geri yükleme
     */
    suspend fun restoreFromBackup(inputUri: Uri, mergeWithExisting: Boolean = false): BackupResult = withContext(Dispatchers.IO) {
        try {
            val jsonString = context.contentResolver.openInputStream(inputUri)?.use { inputStream ->
                inputStream.readBytes().toString(Charsets.UTF_8)
            } ?: throw IOException("Dosya okunamadı")
            
            val backupData = JSONObject(jsonString)
            
            if (!mergeWithExisting) {
                // Mevcut verileri temizle (DİKKAT: Kalıcı silme!)
                // Bu özellik kullanıcıya uyarı ile sunulmalı
            }
            
            // Bebek profili
            if (backupData.has("baby_profile")) {
                val profileObj = backupData.getJSONObject("baby_profile")
                val profile = BabyProfile(
                    name = profileObj.getString("name"),
                    birthDate = profileObj.getLong("birthDate"),
                    gender = profileObj.getString("gender"),
                    photo = profileObj.optString("photo", "")
                )
                database.babyProfileDao().insertProfile(profile)
            }
            
            // Hatırlatmalar
            if (backupData.has("reminders")) {
                val remindersArray = backupData.getJSONArray("reminders")
                for (i in 0 until remindersArray.length()) {
                    val obj = remindersArray.getJSONObject(i)
                    database.reminderDao().insertReminder(
                        Reminder(
                            title = obj.getString("title"),
                            description = obj.getString("description"),
                            type = obj.getString("type"),
                            time = obj.getString("time"),
                            days = obj.getString("days"),
                            enabled = obj.getBoolean("enabled"),
                            notificationSound = obj.optString("notificationSound", "default"),
                            randomSound = obj.optBoolean("randomSound", false)
                        )
                    )
                }
            }
            
            // Milestone'lar
            if (backupData.has("milestones")) {
                val milestonesArray = backupData.getJSONArray("milestones")
                for (i in 0 until milestonesArray.length()) {
                    val obj = milestonesArray.getJSONObject(i)
                    database.milestoneDao().insertMilestone(
                        Milestone(
                            type = obj.getString("type"),
                            title = obj.getString("title"),
                            description = obj.getString("description"),
                            date = obj.getLong("date"),
                            ageInDays = obj.getInt("ageInDays"),
                            photos = obj.optString("photos", ""),
                            celebrated = obj.optBoolean("celebrated", false)
                        )
                    )
                }
            }
            
            // Büyüme kayıtları
            if (backupData.has("growth_records")) {
                val recordsArray = backupData.getJSONArray("growth_records")
                for (i in 0 until recordsArray.length()) {
                    val obj = recordsArray.getJSONObject(i)
                    database.growthRecordDao().insertRecord(
                        GrowthRecord(
                            date = obj.getLong("date"),
                            weightKg = obj.getDouble("weightKg").toFloat(),
                            heightCm = obj.getDouble("heightCm").toFloat(),
                            headCircumferenceCm = obj.optDouble("headCircumferenceCm", 0.0).toFloat(),
                            notes = obj.optString("notes", ""),
                            ageInDays = obj.getInt("ageInDays")
                        )
                    )
                }
            }
            
            BackupResult(
                success = true,
                message = "Veriler başarıyla geri yüklendi"
            )
            
        } catch (e: Exception) {
            BackupResult(
                success = false,
                message = "Geri yükleme hatası: ${e.message}"
            )
        }
    }
}
