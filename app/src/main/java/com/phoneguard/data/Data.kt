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
import kotlinx.coroutines.flow.Flow

const val TRIGGER_WRONG_PASSWORD = "WRONG_PASSWORD"
const val TRIGGER_TEST = "TEST"

const val EMAIL_OFF = "OFF"
const val EMAIL_PENDING = "PENDING"
const val EMAIL_SENT = "SENT"
const val EMAIL_FAILED = "FAILED"

/** One caught attempt: when, photo, where, and whether the email went out. */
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

@Database(entities = [Intrusion::class], version = 1, exportSchema = false)
abstract class GuardDatabase : RoomDatabase() {
    abstract fun intrusions(): IntrusionDao

    companion object {
        @Volatile
        private var instance: GuardDatabase? = null

        fun get(context: Context): GuardDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext, GuardDatabase::class.java, "phoneguard.db")
                    .build().also { instance = it }
            }
    }
}
