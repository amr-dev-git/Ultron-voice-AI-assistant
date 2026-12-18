package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "codex_entries")
data class CodexEntryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val contentCipherOrPlain: String,
    val category: String,
    val tags: String,
    val vectorJson: String,
    val isEncrypted: Boolean,
    val importance: Int = 3,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val role: String,
    val content: String,
    val engineLabel: String,
    val latencyMs: Long = 0L,
    val complexityScore: Float = 0f,
    val redactedCount: Int = 0,
    val imageUri: String? = null,
    val pendingToolId: String? = null,
    val pendingToolTitle: String? = null,
    val pendingToolPayload: String? = null,
    val toolStatus: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "workflows")
data class WorkflowEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val description: String,
    val promptTemplate: String,
    val triggerHint: String,
    val isOfflineCapable: Boolean,
    val runCount: Int = 0,
    val lastRunAt: Long? = null
)

@Entity(tableName = "action_logs")
data class ActionLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val toolName: String,
    val summary: String,
    val engineSource: String,
    val status: String,
    val timestamp: Long = System.currentTimeMillis()
)
