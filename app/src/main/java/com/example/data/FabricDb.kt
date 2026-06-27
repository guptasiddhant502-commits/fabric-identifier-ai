package com.example.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "fabric_analysis")
data class FabricAnalysis(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val imagePath: String?, // Local Uri or file path
    val fileName: String,
    val fileType: String, // e.g. "image/jpeg", "application/pdf"
    val language: String,
    val fabricName: String,
    val fiberComposition: String,
    val weaveKnitType: String,
    val gsmEstimate: String,
    val texture: String,
    val commonUses: String,
    val careInstructions: String,
    val confidenceScore: Double,
    val similarFabrics: String // comma separated or serialized list
)

@Dao
interface FabricDao {
    @Query("SELECT * FROM fabric_analysis ORDER BY timestamp DESC")
    fun getAllAnalyses(): Flow<List<FabricAnalysis>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAnalysis(analysis: FabricAnalysis): Long

    @Query("DELETE FROM fabric_analysis WHERE id = :id")
    suspend fun deleteAnalysisById(id: Long)

    @Query("DELETE FROM fabric_analysis")
    suspend fun clearAll()
}

@Database(entities = [FabricAnalysis::class], version = 1, exportSchema = false)
abstract class FabricDatabase : RoomDatabase() {
    abstract fun fabricDao(): FabricDao
}
