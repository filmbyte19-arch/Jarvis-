package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversation_messages ORDER BY timestamp ASC, id ASC")
    fun observeAll(): Flow<List<ConversationMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: ConversationMessageEntity): Long

    @Query("DELETE FROM conversation_messages")
    suspend fun clearAll()
}

@Dao
interface ConnectedAppDao {
    @Query("SELECT * FROM connected_apps ORDER BY displayName ASC")
    fun observeAll(): Flow<List<ConnectedAppEntity>>

    @Query("SELECT * FROM connected_apps WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ConnectedAppEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(apps: List<ConnectedAppEntity>)

    @Update
    suspend fun update(app: ConnectedAppEntity)

    @Query("UPDATE connected_apps SET isConnected = :connected WHERE id = :id")
    suspend fun setConnected(id: String, connected: Boolean)

    @Query("UPDATE connected_apps SET lastUsedAt = :timestamp WHERE id = :id")
    suspend fun touchLastUsed(id: String, timestamp: Long)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM jarvis_tasks ORDER BY createdAt DESC, id DESC")
    fun observeTasks(): Flow<List<JarvisTaskEntity>>

    @Query("SELECT * FROM task_steps ORDER BY taskId DESC, stepIndex ASC")
    fun observeAllSteps(): Flow<List<TaskStepEntity>>

    @Query("SELECT * FROM task_steps WHERE taskId = :taskId ORDER BY stepIndex ASC")
    suspend fun getStepsForTask(taskId: Long): List<TaskStepEntity>

    @Query("SELECT * FROM jarvis_tasks WHERE id = :taskId LIMIT 1")
    suspend fun getTaskById(taskId: Long): JarvisTaskEntity?

    @Insert
    suspend fun insertTask(task: JarvisTaskEntity): Long

    @Insert
    suspend fun insertSteps(steps: List<TaskStepEntity>)

    @Query("UPDATE jarvis_tasks SET status = :status, summary = :summary, updatedAt = :updatedAt WHERE id = :taskId")
    suspend fun updateTaskStatus(taskId: Long, status: String, summary: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE task_steps SET status = :status, resultNote = :resultNote WHERE id = :stepId")
    suspend fun updateStepStatus(stepId: Long, status: String, resultNote: String)

    @Query("UPDATE jarvis_tasks SET status = :cancelledStatus, summary = :summary, updatedAt = :updatedAt WHERE status IN ('PENDING', 'RUNNING', 'AWAITING_APPROVAL')")
    suspend fun cancelAllActiveTasks(
        cancelledStatus: String = TaskStatus.CANCELLED.name,
        summary: String = "Cancelled immediately by Strict Silence Override (\"Stop\").",
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE task_steps SET status = :cancelledStatus, resultNote = :note WHERE status IN ('PENDING', 'RUNNING', 'AWAITING_APPROVAL')")
    suspend fun cancelAllActiveSteps(
        cancelledStatus: String = StepStatus.CANCELLED.name,
        note: String = "Aborted by Strict Silence Override"
    )

    @Query("DELETE FROM task_steps")
    suspend fun clearAllSteps()

    @Query("DELETE FROM jarvis_tasks")
    suspend fun clearAllTasks()
}

@Dao
interface PrivacyEventDao {
    @Query("SELECT * FROM privacy_events ORDER BY timestamp DESC, id DESC LIMIT 100")
    fun observeRecent(): Flow<List<PrivacyEventEntity>>

    @Insert
    suspend fun insert(event: PrivacyEventEntity)

    @Query("DELETE FROM privacy_events")
    suspend fun clearAll()
}

@Dao
interface UltronArtifactDao {
    @Query("SELECT * FROM ultron_artifacts ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<UltronArtifactEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(artifact: UltronArtifactEntity): Long

    @Query("DELETE FROM ultron_artifacts WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM ultron_artifacts")
    suspend fun clearAll()
}
