package com.phoneguard.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

const val TRIGGER_WRONG_PASSWORD = "WRONG_PASSWORD"
const val TRIGGER_UNLOCK_AFTER_FAIL = "UNLOCK_AFTER_FAIL"
const val TRIGGER_LOW_BATTERY = "LOW_BATTERY"
const val TRIGGER_TEST = "TEST"

// Delivery status, used for both email and Telegram.
const val EMAIL_OFF = "OFF"
const val EMAIL_PENDING = "PENDING"
const val EMAIL_SENT = "SENT"
const val EMAIL_FAILED = "FAILED"

/** One alert: when, photo, where, and whether the email / Telegram message went out. */
@Entity(tableName = "intrusions")
data class Intrusion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val trigger: String,
    val failedAttempts: Int,
    val photoPath: String?,
    val latitude: Double?,
    val longitude: Double?,
    val accuracyMeters: Float?,
    val emailStatus: String,
    val emailError: String? = null,
    /** Added in version 2. Null = Telegram was not used. */
    val telegramStatus: String? = null,
    val telegramError: String? = null,
    /** Extra info, e.g. "Battery 9%". */
    val note: String? = null,
) {
    fun mapsLink(): String? =
        if (latitude != null && longitude != null) "https://maps.google.com/?q=$latitude,$longitude" else null
}

@Dao
interface IntrusionDao {
    @Query("SELECT * FROM intrusions ORDER BY time DESC")
    fun observeAll(): Flow<List<Intrusion>>

    @Query("SELECT * FROM intrusions WHERE id = :id")
    fun observe(id: Long): Flow<Intrusion?>

    @Query("SELECT * FROM intrusions WHERE id = :id")
    suspend fun get(id: Long): Intrusion?

    @Insert
    suspend fun insert(item: Intrusion): Long

    @Update
    suspend fun update(item: Intrusion)

    @Query("DELETE FROM intrusions WHERE id = :id")
    suspend fun delete(id: Long)
}

/** Version 1 → 2: adds Telegram status and a note column. Keeps all existing photos and records. */
private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE intrusions ADD COLUMN telegramStatus TEXT")
        db.execSQL("ALTER TABLE intrusions ADD COLUMN telegramError TEXT")
        db.execSQL("ALTER TABLE intrusions ADD COLUMN note TEXT")
    }
}

@Database(entities = [Intrusion::class], version = 2, exportSchema = false)
abstract class GuardDatabase : RoomDatabase() {
    abstract fun intrusions(): IntrusionDao

    companion object {
        @Volatile
        private var instance: GuardDatabase? = null

        fun get(context: Context): GuardDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext, GuardDatabase::class.java, "phoneguard.db")
                    .addMigrations(MIGRATION_1_2)
                    .build().also { instance = it }
            }
    }
}
