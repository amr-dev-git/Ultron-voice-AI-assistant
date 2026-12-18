package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CodexDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: CodexEntryEntity): Long

    @Query("SELECT * FROM codex_entries ORDER BY importance DESC, updatedAt DESC")
    fun observeAllEntries(): Flow<List<CodexEntryEntity>>

    @Query("SELECT * FROM codex_entries")
    suspend fun getAllEntriesOnce(): List<CodexEntryEntity>

    @Query("SELECT COUNT(*) FROM codex_entries")
    suspend fun count(): Int

    @Query("DELETE FROM codex_entries WHERE id = :id")
    suspend fun deleteEntry(id: Long)
}

@Dao
interface ChatMessageDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC, id ASC")
    fun observeMessages(): Flow<List<ChatMessageEntity>>

    @Query(
        "UPDATE chat_messages SET content = :content, engineLabel = :engineLabel, " +
            "latencyMs = :latencyMs, complexityScore = :complexityScore, " +
            "pendingToolId = :pendingToolId, pendingToolTitle = :pendingToolTitle, " +
            "pendingToolPayload = :pendingToolPayload, toolStatus = :toolStatus WHERE id = :id"
    )
    suspend fun updateMessage(
        id: Long,
        content: String,
        engineLabel: String,
        latencyMs: Long,
        complexityScore: Float,
        pendingToolId: String?,
        pendingToolTitle: String?,
        pendingToolPayload: String?,
        toolStatus: String?
    )

    @Query("UPDATE chat_messages SET toolStatus = :status WHERE id = :id")
    suspend fun updateToolStatus(id: Long, status: String)

    @Query("DELETE FROM chat_messages")
    suspend fun clearAll()
}

@Dao
interface WorkflowDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkflow(workflow: WorkflowEntity): Long

    @Query("SELECT * FROM workflows ORDER BY runCount DESC, id ASC")
    fun observeWorkflows(): Flow<List<WorkflowEntity>>

    @Query("SELECT COUNT(*) FROM workflows")
    suspend fun count(): Int

    @Query("UPDATE workflows SET runCount = runCount + 1, lastRunAt = :timestamp WHERE id = :id")
    suspend fun markExecuted(id: Long, timestamp: Long)

    @Query("DELETE FROM workflows WHERE id = :id")
    suspend fun deleteWorkflow(id: Long)
}

@Dao
interface ActionLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: ActionLogEntity): Long

    @Query("SELECT * FROM action_logs ORDER BY timestamp DESC LIMIT 100")
    fun observeLogs(): Flow<List<ActionLogEntity>>

    @Query("DELETE FROM action_logs")
    suspend fun clearLogs()
}
