package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.ChatMessageEntity
import com.example.data.preferences.VoiceEngineMode
import com.example.ui.UltronUiState
import com.example.ui.components.NeuralOrbCanvas
import com.example.ui.components.OrbVisualState

@Composable
fun AssistantScreen(
    uiState: UltronUiState,
    onSendPrompt: (String) -> Unit,
    onOrbClick: () -> Unit,
    onStopSpeaking: () -> Unit,
    onSpeakMessage: (String) -> Unit,
    onApproveTool: (ChatMessageEntity) -> Unit,
    onDeclineTool: (ChatMessageEntity) -> Unit,
    onPickImage: () -> Unit,
    onClearImage: () -> Unit,
    onClearConversation: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val quickPrompts = remember {
        listOf(
            "System status check",
            "Aaj ka pyara morning brief do",
            "Set alarm for 07:30",
            "What time is it?"
        )
    }

    LaunchedEffect(uiState.messages.size) {
        if (uiState.messages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.messages.size - 1)
        }
    }

    val activeVoiceConfigured = when (uiState.preferences.voiceEngineMode) {
        VoiceEngineMode.GOOGLE_HUMAN_VOICE -> uiState.isGoogleVoiceKeyConfigured
        VoiceEngineMode.ELEVENLABS_BYOK -> uiState.isElevenLabsKeyConfigured
    }

    val activeVoiceBadge = when (uiState.preferences.voiceEngineMode) {
        VoiceEngineMode.GOOGLE_HUMAN_VOICE -> {
            val modelId = uiState.preferences.googleCustomModelId.ifBlank { uiState.preferences.googleVoiceModel.id }
            "${uiState.preferences.googleVoiceName} · $modelId"
        }
        VoiceEngineMode.ELEVENLABS_BYOK -> "ElevenLabs · ${uiState.preferences.elevenLabsModel.label}"
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp)
        ) {
            // Top compact HUD header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name).uppercase(),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (uiState.telemetry.isOnline) MaterialTheme.colorScheme.tertiary
                                    else MaterialTheme.colorScheme.primary
                                )
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${uiState.preferences.processingMode.label} · ${uiState.telemetry.batteryPercent}% · ${"%.1f".format(uiState.telemetry.batteryTempCelsius)}°C",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (uiState.isSpeaking) {
                    IconButton(
                        onClick = onStopSpeaking,
                        modifier = Modifier.testTag("stop_speaking_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop speaking",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(
                    onClick = onClearConversation,
                    modifier = Modifier.testTag("clear_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = "Clear conversation",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Human Voice Key nudge if not yet configured
            if (!activeVoiceConfigured && uiState.preferences.voiceOutputEnabled) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = "Human voice setup",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Robotic voice removed. Add your ${uiState.preferences.voiceEngineMode.label} key to speak naturally.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onOpenVoiceSettings,
                            modifier = Modifier.testTag("setup_voice_cta")
                        ) {
                            Text("Setup")
                        }
                    }
                }
            }

            // Voice status / error feedback strip
            val bannerText = uiState.voiceErrorMessage ?: uiState.errorMessage ?: uiState.voiceStatusMessage
            if (!bannerText.isNullOrBlank()) {
                val isErr = uiState.voiceErrorMessage != null || uiState.errorMessage != null
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isErr) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = bannerText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isErr) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(onClick = onDismissBanner) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss message",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Chat stream or hero Orb empty state
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "orb_hero") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = if (uiState.messages.isEmpty()) 20.dp else 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        NeuralOrbCanvas(
                            state = uiState.orbState,
                            size = if (uiState.messages.isEmpty()) 164.dp else 96.dp,
                            onClick = onOrbClick
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = when (uiState.orbState) {
                                OrbVisualState.LISTENING -> stringResource(R.string.orb_listening)
                                OrbVisualState.SPEAKING -> stringResource(R.string.orb_speaking)
                                OrbVisualState.THINKING_CLOUD -> stringResource(R.string.orb_thinking_cloud)
                                OrbVisualState.THINKING_LOCAL -> stringResource(R.string.orb_thinking_local)
                                OrbVisualState.EXECUTING_TOOL -> stringResource(R.string.orb_executing_tool)
                                OrbVisualState.ERROR -> stringResource(R.string.orb_error)
                                OrbVisualState.IDLE -> stringResource(R.string.orb_tap_to_speak)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = activeVoiceBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }

                if (uiState.messages.isEmpty()) {
                    item(key = "quick_prompts") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                        ) {
                            items(quickPrompts) { prompt ->
                                AssistChip(
                                    onClick = { onSendPrompt(prompt) },
                                    label = { Text(prompt, style = MaterialTheme.typography.bodySmall) },
                                    modifier = Modifier.testTag("quick_prompt_chip")
                                )
                            }
                        }
                    }
                }

                items(uiState.messages, key = { it.id }) { msg ->
                    ChatMessageBubble(
                        message = msg,
                        onSpeak = { onSpeakMessage(msg.content) },
                        onApprove = { onApproveTool(msg) },
                        onDecline = { onDeclineTool(msg) }
                    )
                }
            }

            // Pending image attachment preview
            if (uiState.pendingImageUri != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = uiState.pendingImageUri,
                        contentDescription = "Attached image preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.privacy_notice_cloud_image),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onClearImage) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Remove attached image"
                        )
                    }
                }
            }

            // Composer bar
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onPickImage,
                        modifier = Modifier.testTag("attach_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AttachFile,
                            contentDescription = "Attach image",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.composer_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        singleLine = false,
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                            unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                            focusedContainerColor = androidx.compose.ui.graphics.Color.Transparent,
                            unfocusedContainerColor = androidx.compose.ui.graphics.Color.Transparent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("composer_input")
                    )
                    if (draft.isBlank() && uiState.pendingImageUri == null) {
                        IconButton(
                            onClick = onOrbClick,
                            modifier = Modifier.testTag("composer_mic_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Speak command",
                                tint = if (uiState.isListening) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                val toSend = draft
                                draft = ""
                                onSendPrompt(toSend)
                            },
                            enabled = !uiState.isGenerating,
                            modifier = Modifier.testTag("composer_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send prompt",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessageEntity,
    onSpeak: () -> Unit,
    onApprove: () -> Unit,
    onDecline: () -> Unit
) {
    val isUser = message.role == "user"
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Card(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 18.dp
            ),
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surface
            ),
            border = BorderStroke(
                1.dp,
                if (isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = message.engineLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.secondary
                    )
                    if (!isUser && message.latencyMs > 0L) {
                        Text(
                            text = "${message.latencyMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (message.redactedCount > 0) {
                        Text(
                            text = "${message.redactedCount} redacted",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
                if (!message.imageUri.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    AsyncImage(
                        model = Uri.parse(message.imageUri),
                        contentDescription = "Prompt image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (!isUser && message.content != "…") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(
                            onClick = onSpeak,
                            modifier = Modifier.testTag("speak_message_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.VolumeUp,
                                contentDescription = "Read aloud with human voice",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (message.pendingToolId != null && message.toolStatus == "PENDING") {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onApprove,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag("approve_tool_button")
                        ) {
                            Text("Confirm")
                        }
                        OutlinedButton(
                            onClick = onDecline,
                            modifier = Modifier.testTag("decline_tool_button")
                        ) {
                            Text("Cancel")
                        }
                    }
                } else if (message.toolStatus != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Action: ${message.toolStatus}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }
    }
}
