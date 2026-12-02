package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "lab_sessions")
data class LabSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val sourceLabel: String,
    val scenarioId: String,
    val createdAtMs: Long = System.currentTimeMillis(),
    val durationSec: Float = 0f,
    val sampleCount: Int = 0,
    val pidSummary: String = "",
    val channelsJson: String = "[]",
    val snapshotCsv: String = "",
    val sha256Hash: String = ""
)

@Entity(
    tableName = "lab_markers",
    foreignKeys = [
        ForeignKey(
            entity = LabSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class LabMarkerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val timestampMs: Long = System.currentTimeMillis(),
    val elapsedSec: Float,
    val note: String,
    val channelSnapshot: String
)

@Dao
interface LabSessionDao {
    @Query("SELECT * FROM lab_sessions ORDER BY createdAtMs DESC")
    fun observeAllSessions(): Flow<List<LabSessionEntity>>

    @Query("SELECT * FROM lab_sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: Long): LabSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: LabSessionEntity): Long

    @Query("UPDATE lab_sessions SET sha256Hash = :hash WHERE id = :id")
    suspend fun updateSha256(id: Long, hash: String)

    @Query("DELETE FROM lab_sessions WHERE id = :id")
    suspend fun deleteSessionById(id: Long)
}

@Dao
interface LabMarkerDao {
    @Query("SELECT * FROM lab_markers WHERE sessionId = :sessionId ORDER BY timestampMs DESC")
    fun observeMarkersForSession(sessionId: Long): Flow<List<LabMarkerEntity>>

    @Query("SELECT * FROM lab_markers ORDER BY timestampMs DESC LIMIT 100")
    fun observeRecentMarkers(): Flow<List<LabMarkerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMarker(marker: LabMarkerEntity): Long

    @Query("DELETE FROM lab_markers WHERE id = :id")
    suspend fun deleteMarker(id: Long)
}

@Database(
    entities = [LabSessionEntity::class, LabMarkerEntity::class],
    version = 1,
    exportSchema = false
)
abstract class LabDatabase : RoomDatabase() {
    abstract fun sessionDao(): LabSessionDao
    abstract fun markerDao(): LabMarkerDao

    companion object {
        @Volatile
        private var INSTANCE: LabDatabase? = null

        fun getInstance(context: Context): LabDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LabDatabase::class.java,
                    "seiot_lab_tp.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class LabRepository(private val db: LabDatabase) {
    private val sessionDao = db.sessionDao()
    private val markerDao = db.markerDao()

    val allSessions: Flow<List<LabSessionEntity>> = sessionDao.observeAllSessions()
    val recentMarkers: Flow<List<LabMarkerEntity>> = markerDao.observeRecentMarkers()

    fun observeMarkersForSession(sessionId: Long): Flow<List<LabMarkerEntity>> =
        markerDao.observeMarkersForSession(sessionId)

    suspend fun saveSession(session: LabSessionEntity): Long = sessionDao.insertSession(session)

    suspend fun getSession(id: Long): LabSessionEntity? = sessionDao.getSessionById(id)

    suspend fun updateSessionHash(id: Long, hash: String) = sessionDao.updateSha256(id, hash)

    suspend fun deleteSession(id: Long) = sessionDao.deleteSessionById(id)

    suspend fun addMarker(marker: LabMarkerEntity): Long = markerDao.insertMarker(marker)

    suspend fun deleteMarker(id: Long) = markerDao.deleteMarker(id)
}
