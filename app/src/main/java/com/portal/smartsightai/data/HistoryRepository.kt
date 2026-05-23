package com.portal.smartsightai.data

import android.content.Context
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Insert
import androidx.room.Delete
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import kotlinx.coroutines.flow.Flow
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import android.graphics.Rect
import com.portal.smartsightai.ai.AIAnalysis
import com.portal.smartsightai.ai.DetectedObject
import com.portal.smartsightai.ai.DetectionResult
import com.portal.smartsightai.ai.ImageLabel
import javax.inject.Inject
import javax.inject.Singleton

// Entity class for database
@Entity(tableName = "analysis_history")
data class AnalysisEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestamp: Long,
    val objectsJson: String,
    val labelsJson: String,
    val detectedText: String,
    val sceneType: String,
    val sentiment: String,
    val recommendationsJson: String,
    val imagePath: String? = null
)

// Converters for Room to handle complex types
class Converters {

    @TypeConverter
    fun fromDetectedObjectList(objects: List<DetectedObject>): String {
        val gson = Gson()
        return gson.toJson(objects)
    }

    @TypeConverter
    fun toDetectedObjectList(objectsJson: String): List<DetectedObject> {
        val gson = Gson()
        val type = object : TypeToken<List<DetectedObject>>() {}.type
        return gson.fromJson(objectsJson, type)
    }

    @TypeConverter
    fun fromImageLabelList(labels: List<ImageLabel>): String {
        val gson = Gson()
        return gson.toJson(labels)
    }

    @TypeConverter
    fun toImageLabelList(labelsJson: String): List<ImageLabel> {
        val gson = Gson()
        val type = object : TypeToken<List<ImageLabel>>() {}.type
        return gson.fromJson(labelsJson, type)
    }

    @TypeConverter
    fun fromRecommendationsList(recommendations: List<String>): String {
        val gson = Gson()
        return gson.toJson(recommendations)
    }

    @TypeConverter
    fun toRecommendationsList(recommendationsJson: String): List<String> {
        val gson = Gson()
        val type = object : TypeToken<List<String>>() {}.type
        return gson.fromJson(recommendationsJson, type)
    }

    @TypeConverter
    fun fromRect(rect: Rect): String {
        return "${rect.left},${rect.top},${rect.right},${rect.bottom}"
    }

    @TypeConverter
    fun toRect(rectString: String): Rect {
        val parts = rectString.split(",")
        return Rect(
            parts[0].toInt(),
            parts[1].toInt(),
            parts[2].toInt(),
            parts[3].toInt()
        )
    }
}

// Data Access Object
@Dao
interface HistoryDao {

    @Insert
    suspend fun insert(analysis: AnalysisEntity): Long

    @Query("SELECT * FROM analysis_history ORDER BY timestamp DESC")
    fun getAllAnalyses(): Flow<List<AnalysisEntity>>

    @Query("SELECT * FROM analysis_history WHERE id = :id")
    suspend fun getAnalysisById(id: Long): AnalysisEntity?

    @Query("SELECT * FROM analysis_history ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentAnalyses(limit: Int): List<AnalysisEntity>

    @Query("DELETE FROM analysis_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM analysis_history")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM analysis_history")
    suspend fun getCount(): Int

    @Query("SELECT * FROM analysis_history WHERE sceneType LIKE :sceneType ORDER BY timestamp DESC")
    suspend fun getAnalysesBySceneType(sceneType: String): List<AnalysisEntity>

    @Query("DELETE FROM analysis_history WHERE timestamp < :timestamp")
    suspend fun deleteOldEntries(timestamp: Long)
}

// Database class
@Database(
    entities = [AnalysisEntity::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class HistoryDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao

    companion object {
        @Volatile
        private var INSTANCE: HistoryDatabase? = null

        fun getDatabase(context: Context): HistoryDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    HistoryDatabase::class.java,
                    "history_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

// Repository class
@Singleton
class HistoryRepository @Inject constructor(private val context: Context) {

    private val database = HistoryDatabase.getDatabase(context)
    private val historyDao = database.historyDao()

    // Save analysis result to database
    suspend fun saveAnalysis(result: DetectionResult): Long {
        val entity = convertToEntity(result)
        return historyDao.insert(entity)
    }

    // Get all analyses as Flow (for real-time updates)
    fun getAllAnalyses(): Flow<List<AnalysisEntity>> {
        return historyDao.getAllAnalyses()
    }

    // Get recent analyses
    suspend fun getRecentAnalyses(limit: Int = 10): List<AnalysisEntity> {
        return historyDao.getRecentAnalyses(limit)
    }

    // Get analysis by ID
    suspend fun getAnalysisById(id: Long): AnalysisEntity? {
        return historyDao.getAnalysisById(id)
    }

    // Delete analysis
    suspend fun deleteAnalysis(id: Long) {
        historyDao.deleteById(id)
    }

    // Delete all history
    suspend fun deleteAllHistory() {
        historyDao.deleteAll()
    }

    // Get total count
    suspend fun getTotalCount(): Int {
        return historyDao.getCount()
    }

    // Get analyses by scene type
    suspend fun getAnalysesBySceneType(sceneType: String): List<AnalysisEntity> {
        return historyDao.getAnalysesBySceneType(sceneType)
    }

    // Clean old entries (keep last 30 days)
    suspend fun cleanOldEntries() {
        val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000)
        historyDao.deleteOldEntries(thirtyDaysAgo)
    }

    // Convert DetectionResult to Entity
    private fun convertToEntity(result: DetectionResult): AnalysisEntity {
        val gson = Gson()

        return AnalysisEntity(
            timestamp = result.timestamp,
            objectsJson = gson.toJson(result.objects),
            labelsJson = gson.toJson(result.labels),
            detectedText = result.text,
            sceneType = result.aiAnalysis.sceneType,
            sentiment = result.aiAnalysis.sentiment,
            recommendationsJson = gson.toJson(result.aiAnalysis.recommendations),
            imagePath = null // You can save image path if you want to store the actual image
        )
    }

    // Convert Entity back to DetectionResult (for display)
    fun convertToDetectionResult(entity: AnalysisEntity): DetectionResult {
        val gson = Gson()

        val objectsType = object : TypeToken<List<DetectedObject>>() {}.type
        val labelsType = object : TypeToken<List<ImageLabel>>() {}.type
        val recommendationsType = object : TypeToken<List<String>>() {}.type

        val objects: List<DetectedObject> = gson.fromJson(entity.objectsJson, objectsType)
        val labels: List<ImageLabel> = gson.fromJson(entity.labelsJson, labelsType)
        val recommendations: List<String> = gson.fromJson(entity.recommendationsJson, recommendationsType)

        val aiAnalysis = AIAnalysis(
            sceneType = entity.sceneType,
            sentiment = entity.sentiment,
            recommendations = recommendations,
            timestamp = entity.timestamp
        )

        return DetectionResult(
            objects = objects,
            labels = labels,
            text = entity.detectedText,
            aiAnalysis = aiAnalysis,
            timestamp = entity.timestamp
        )
    }
}