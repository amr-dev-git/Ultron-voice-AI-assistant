package com.example.data.repository

import com.example.data.local.ActionLogEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.CodexEntryEntity
import com.example.data.local.LocalCryptoVault
import com.example.data.local.UltronDatabase
import com.example.data.local.WorkflowEntity
import com.example.domain.LocalVectorIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class DecryptedCodexEntry(
    val id: Long,
    val title: String,
    val content: String,
    val category: String,
    val tags: String,
    val isEncrypted: Boolean,
    val importance: Int,
    val updatedAt: Long,
    val vector: FloatArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DecryptedCodexEntry) return false
        return id == other.id &&
            title == other.title &&
            content == other.content &&
            category == other.category &&
            tags == other.tags &&
            isEncrypted == other.isEncrypted &&
            importance == other.importance &&
            updatedAt == other.updatedAt
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + title.hashCode()
        result = 31 * result + content.hashCode()
        result = 31 * result + category.hashCode()
        return result
    }
}

class UltronRepository(
    private val db: UltronDatabase,
    private val cryptoVault: LocalCryptoVault = LocalCryptoVault()
) {
    val isHardwareVaultActive: Boolean
        get() = cryptoVault.isHardwareBackedAvailable

    val codexEntriesFlow: Flow<List<DecryptedCodexEntry>> =
        db.codexDao().observeAllEntries().map { list ->
            list.map { it.toDecrypted() }
        }

    val messagesFlow: Flow<List<ChatMessageEntity>> = db.chatMessageDao().observeMessages()
    val workflowsFlow: Flow<List<WorkflowEntity>> = db.workflowDao().observeWorkflows()
    val actionLogsFlow: Flow<List<ActionLogEntity>> = db.actionLogDao().observeLogs()

    suspend fun seedDefaultsIfEmpty() = withContext(Dispatchers.IO) {
        if (db.codexDao().count() == 0) {
            addCodexEntry(
                title = "Core Persona Directive",
                content = "Respond with warmth, grace, and soulful Hindi/Hinglish expression when in Hindi Soulful mode. Keep every answer honest and concise.",
                category = "Preference",
                tags = "persona,hindi,voice,style",
                importance = 5
            )
            addCodexEntry(
                title = "Privacy & Key Custody",
                content = "Personal memory and optional BYOK ElevenLabs API keys remain encrypted on this device via AndroidKeyStore AES-256-GCM and are excluded from cloud backup.",
                category = "Security",
                tags = "privacy,encryption,byok,security",
                importance = 5
            )
            addCodexEntry(
                title = "Daily Focus Protocol",
                content = "Morning deep work blocks benefit from calm device telemetry checks, fewer interruptions, and concise priority briefs.",
                category = "Routine",
                tags = "focus,morning,workflow,routine",
                importance = 4
            )
        }
        if (db.workflowDao().count() == 0) {
            db.workflowDao().insertWorkflow(
                WorkflowEntity(
                    name = "System Diagnostics",
                    description = "Check battery charge, thermal state, memory headroom, and network status locally.",
                    promptTemplate = "Run system diagnostics",
                    triggerHint = "Instant · Offline",
                    isOfflineCapable = true
                )
            )
            db.workflowDao().insertWorkflow(
                WorkflowEntity(
                    name = "Morning Soulful Brief",
                    description = "Ask Ultron for a warm Hindi/Hinglish motivational check-in and focus plan.",
                    promptTemplate = "Mujhe aaj ke din ke liye ek pyara aur motivating morning brief do with 3 focus priorities.",
                    triggerHint = "Cloud / Hybrid",
                    isOfflineCapable = false
                )
            )
            db.workflowDao().insertWorkflow(
                WorkflowEntity(
                    name = "Quick Alarm 07:30",
                    description = "Prepare an Android alarm confirmation for 07:30 AM.",
                    promptTemplate = "Set an alarm for 07:30",
                    triggerHint = "Tool Confirmation",
                    isOfflineCapable = true
                )
            )
            db.workflowDao().insertWorkflow(
                WorkflowEntity(
                    name = "Summarize Codex Memory",
                    description = "Recall and review your stored encrypted preferences and routines.",
                    promptTemplate = "Summarize my saved Codex entries and routines.",
                    triggerHint = "Hybrid Recall",
                    isOfflineCapable = true
                )
            )
        }
    }

    suspend fun addCodexEntry(
        title: String,
        content: String,
        category: String,
        tags: String,
        importance: Int = 3
    ): Long = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        val (storedValue, isEncrypted) = cryptoVault.encrypt(cleanContent)
        val vector = LocalVectorIndex.embed("$cleanTitle $cleanContent $category $tags")
        val now = System.currentTimeMillis()
        db.codexDao().insertEntry(
            CodexEntryEntity(
                title = cleanTitle,
                contentCipherOrPlain = storedValue,
                category = category.trim().ifBlank { "Note" },
                tags = tags.trim(),
                vectorJson = LocalVectorIndex.serialize(vector),
                isEncrypted = isEncrypted,
                importance = importance.coerceIn(1, 5),
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun deleteCodexEntry(id: Long) = withContext(Dispatchers.IO) {
        db.codexDao().deleteEntry(id)
    }

    suspend fun searchCodex(query: String, limit: Int = 4): List<Pair<DecryptedCodexEntry, Float>> =
        withContext(Dispatchers.IO) {
            val all = db.codexDao().getAllEntriesOnce().map { it.toDecrypted() }
            if (all.isEmpty()) return@withContext emptyList()
            val qVec = LocalVectorIndex.embed(query)
            val lowerQ = query.lowercase()
            all.map { entry ->
                val vecScore = LocalVectorIndex.cosineSimilarity(qVec, entry.vector)
                val keywordBonus = if (
                    entry.title.lowercase().contains(lowerQ) ||
                    entry.content.lowercase().contains(lowerQ) ||
                    entry.tags.lowercase().contains(lowerQ)
                ) 0.25f else 0f
                entry to (vecScore + keywordBonus + entry.importance * 0.02f).coerceIn(0f, 1f)
            }
                .filter { (_, score) -> score >= 0.14f }
                .sortedByDescending { it.second }
                .take(limit)
        }

    suspend fun insertMessage(message: ChatMessageEntity): Long = withContext(Dispatchers.IO) {
        db.chatMessageDao().insertMessage(message)
    }

    suspend fun updateMessage(
        id: Long,
        content: String,
        engineLabel: String,
        latencyMs: Long,
        complexityScore: Float,
        pendingToolId: String? = null,
        pendingToolTitle: String? = null,
        pendingToolPayload: String? = null,
        toolStatus: String? = null
    ) = withContext(Dispatchers.IO) {
        db.chatMessageDao().updateMessage(
            id = id,
            content = content,
            engineLabel = engineLabel,
            latencyMs = latencyMs,
            complexityScore = complexityScore,
            pendingToolId = pendingToolId,
            pendingToolTitle = pendingToolTitle,
            pendingToolPayload = pendingToolPayload,
            toolStatus = toolStatus
        )
    }

    suspend fun updateToolStatus(messageId: Long, status: String) = withContext(Dispatchers.IO) {
        db.chatMessageDao().updateToolStatus(messageId, status)
    }

    suspend fun clearConversation() = withContext(Dispatchers.IO) {
        db.chatMessageDao().clearAll()
    }

    suspend fun addWorkflow(
        name: String,
        description: String,
        promptTemplate: String,
        isOfflineCapable: Boolean
    ): Long = withContext(Dispatchers.IO) {
        db.workflowDao().insertWorkflow(
            WorkflowEntity(
                name = name.trim(),
                description = description.trim(),
                promptTemplate = promptTemplate.trim(),
                triggerHint = if (isOfflineCapable) "Instant · Offline" else "Cloud / Hybrid",
                isOfflineCapable = isOfflineCapable
            )
        )
    }

    suspend fun markWorkflowExecuted(id: Long) = withContext(Dispatchers.IO) {
        db.workflowDao().markExecuted(id, System.currentTimeMillis())
    }

    suspend fun deleteWorkflow(id: Long) = withContext(Dispatchers.IO) {
        db.workflowDao().deleteWorkflow(id)
    }

    suspend fun logAction(
        toolName: String,
        summary: String,
        engineSource: String,
        status: String
    ) = withContext(Dispatchers.IO) {
        db.actionLogDao().insertLog(
            ActionLogEntity(
                toolName = toolName,
                summary = summary,
                engineSource = engineSource,
                status = status,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearLogs() = withContext(Dispatchers.IO) {
        db.actionLogDao().clearLogs()
    }

    private fun CodexEntryEntity.toDecrypted(): DecryptedCodexEntry {
        val plain = if (isEncrypted) cryptoVault.decrypt(contentCipherOrPlain) else contentCipherOrPlain
        return DecryptedCodexEntry(
            id = id,
            title = title,
            content = plain,
            category = category,
            tags = tags,
            isEncrypted = isEncrypted,
            importance = importance,
            updatedAt = updatedAt,
            vector = LocalVectorIndex.deserialize(vectorJson)
        )
    }
}
