package com.uncap.navigator.database

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tasks")
data class TaskRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskName: String,
    val targetUrl: String,
    val destinationUrl: String,
    val status: String, // COMPLETED, FAILED, STOPPED, MANUAL_REVIEW
    val stepsCompleted: Int = 0,
    val durationSeconds: Int = 0,
    val aiCalls: Int = 0,
    val tokensUsed: Int = 0,
    val summary: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "templates")
data class TaskTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetUrl: String,
    val destinationUrl: String,
    val finalWaitSeconds: Int = 5,
    val maxSteps: Int = 10,
    val pageTimeoutSeconds: Int = 30,
    val maxRetries: Int = 2
)

@Entity(tableName = "events")
data class WorkflowEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskName: String,
    val level: String, // INFO, AI, TIMER, OK, WARN, ERR
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface UncapDao {
    @Query("SELECT * FROM tasks ORDER BY createdAt DESC LIMIT 100")
    fun observeTasks(): Flow<List<TaskRecordEntity>>

    @Insert
    suspend fun insertTask(task: TaskRecordEntity): Long

    @Query("DELETE FROM tasks")
    suspend fun clearTasks()

    @Query("SELECT * FROM templates ORDER BY id DESC")
    fun observeTemplates(): Flow<List<TaskTemplateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplate(template: TaskTemplateEntity)

    @Delete
    suspend fun deleteTemplate(template: TaskTemplateEntity)

    @Query("SELECT * FROM events ORDER BY timestamp DESC LIMIT 120")
    fun observeEvents(): Flow<List<WorkflowEventEntity>>

    @Insert
    suspend fun insertEvent(event: WorkflowEventEntity)

    @Query("DELETE FROM events")
    suspend fun clearEvents()
}

@Database(
    entities = [TaskRecordEntity::class, TaskTemplateEntity::class, WorkflowEventEntity::class],
    version = 1,
    exportSchema = false
)
abstract class UncapDatabase : RoomDatabase() {
    abstract fun dao(): UncapDao

    companion object {
        @Volatile
        private var INSTANCE: UncapDatabase? = null

        fun getInstance(context: Context): UncapDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    UncapDatabase::class.java,
                    "uncap.db"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
