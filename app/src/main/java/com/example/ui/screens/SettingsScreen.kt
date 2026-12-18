package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.preferences.ElevenLabsModel
import com.example.data.preferences.GoogleVoiceModel
import com.example.data.preferences.ProcessingMode
import com.example.data.preferences.VoiceEngineMode
import com.example.data.preferences.VoicePersona
import com.example.data.remote.GoogleHumanVoiceEngine
import com.example.ui.UltronUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: UltronUiState,
    onSetCreatorName: (String) -> Unit,
    onSetProcessingMode: (ProcessingMode) -> Unit,
    onSetRedactSecrets: (Boolean) -> Unit,
    onSetStrictPii: (Boolean) -> Unit,
    onSetThermalGuard: (Boolean) -> Unit,
    onSetThermalLimit: (Float) -> Unit,
    onSetVoiceOutputEnabled: (Boolean) -> Unit,
    onSetVoiceEngineMode: (VoiceEngineMode) -> Unit,
    onSetVoicePersona: (VoicePersona) -> Unit,
    onSaveGoogleVoiceApiKey: (String) -> Unit,
    onClearGoogleVoiceApiKey: () -> Unit,
    onSetGoogleVoiceModel: (GoogleVoiceModel) -> Unit,
    onSetGoogleCustomModelId: (String) -> Unit,
    onSetGoogleVoiceName: (String) -> Unit,
    onSaveElevenLabsApiKey: (String) -> Unit,
    onClearElevenLabsApiKey: () -> Unit,
    onSetElevenLabsModel: (ElevenLabsModel) -> Unit,
    onSetElevenLabsVoiceOrAgentId: (String) -> Unit,
    onSyncElevenLabsVoices: () -> Unit,
    onSetVoiceStability: (Float) -> Unit,
    onSetVoiceWarmth: (Float) -> Unit,
    onSetVoiceStyle: (Float) -> Unit,
    onSetVoiceSpeechRate: (Float) -> Unit,
    onTestHumanVoice: () -> Unit,
    onDismissVoiceMessages: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs = uiState.preferences
    var creatorDraft by remember(prefs.creatorName) { mutableStateOf(prefs.creatorName) }

    var googleKeyInput by remember { mutableStateOf("") }
    var showGoogleKey by remember { mutableStateOf(false) }
    var customModelDraft by remember(prefs.googleCustomModelId) { mutableStateOf(prefs.googleCustomModelId) }

    var elevenKeyInput by remember { mutableStateOf("") }
    var showElevenKey by remember { mutableStateOf(false) }
    var voiceOrAgentDraft by remember(prefs.elevenLabsVoiceOrAgentId) { mutableStateOf(prefs.elevenLabsVoiceOrAgentId) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = "Privacy & Human Voice",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Robotic device voice removed · BYOK keys encrypted on device",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }

            // Status / Error Banner
            if (!uiState.voiceErrorMessage.isNullOrBlank() || !uiState.voiceStatusMessage.isNullOrBlank()) {
                item {
                    val isErr = !uiState.voiceErrorMessage.isNullOrBlank()
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isErr) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = uiState.voiceErrorMessage ?: uiState.voiceStatusMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isErr) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onDismissVoiceMessages) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss")
                            }
                        }
                    }
                }
            }

            // Human Voice Engine Selector Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.GraphicEq,
                                    contentDescription = "Human voice",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Human Voice Output", style = MaterialTheme.typography.titleMedium)
                            }
                            Switch(
                                checked = prefs.voiceOutputEnabled,
                                onCheckedChange = onSetVoiceOutputEnabled,
                                modifier = Modifier.testTag("voice_output_switch")
                            )
                        }

                        Text(
                            text = "Choose your neural human voice provider (no robotic Android TTS).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VoiceEngineMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = prefs.voiceEngineMode == mode,
                                    onClick = { onSetVoiceEngineMode(mode) },
                                    label = { Text(mode.label) },
                                    modifier = Modifier.testTag("engine_chip_${mode.name.lowercase()}")
                                )
                            }
                        }

                        Text(
                            text = "Voice Persona",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VoicePersona.entries.forEach { persona ->
                                FilterChip(
                                    selected = prefs.voicePersona == persona,
                                    onClick = { onSetVoicePersona(persona) },
                                    label = { Text(persona.label) },
                                    modifier = Modifier.testTag("persona_chip_${persona.name.lowercase()}")
                                )
                            }
                        }
                        Text(
                            text = prefs.voicePersona.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedButton(
                            onClick = onTestHumanVoice,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("test_human_voice_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Preview voice")
                            Spacer(Modifier.width(6.dp))
                            Text("Preview Human Voice")
                        }
                    }
                }
            }

            // Provider-specific BYOK configuration card
            if (prefs.voiceEngineMode == VoiceEngineMode.GOOGLE_HUMAN_VOICE) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Key, contentDescription = "Google Voice API key", tint = MaterialTheme.colorScheme.secondary)
                                Spacer(Modifier.width(8.dp))
                                Text("Google Voice AI (BYOK)", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "Enter your own Google AI / Gemini API key for natural Google Assistant-style neural TTS audio. Stored encrypted on this device only.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (uiState.isGoogleVoiceKeyConfigured) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "Key configured",
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = "Key: ${uiState.googleVoiceApiKeyMasked}" +
                                        if (uiState.isGoogleVoiceKeyPersistedEncrypted) " (encrypted)" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (uiState.isGoogleVoiceKeyConfigured) MaterialTheme.colorScheme.tertiary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            OutlinedTextField(
                                value = googleKeyInput,
                                onValueChange = { googleKeyInput = it },
                                label = { Text("Google Voice API Key") },
                                placeholder = { Text("AIza...") },
                                singleLine = true,
                                visualTransformation = if (showGoogleKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showGoogleKey = !showGoogleKey }) {
                                        Icon(
                                            imageVector = if (showGoogleKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (showGoogleKey) "Hide API key" else "Show API key"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("google_voice_api_key_input")
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        onSaveGoogleVoiceApiKey(googleKeyInput)
                                        googleKeyInput = ""
                                    },
                                    enabled = googleKeyInput.isNotBlank(),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("save_google_voice_key_button")
                                ) {
                                    Text("Save Key")
                                }
                                if (uiState.isGoogleVoiceKeyConfigured) {
                                    OutlinedButton(
                                        onClick = onClearGoogleVoiceApiKey,
                                        modifier = Modifier.testTag("clear_google_voice_key_button")
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove key")
                                        Spacer(Modifier.width(4.dp))
                                        Text("Remove")
                                    }
                                }
                            }

                            Text("TTS Model", style = MaterialTheme.typography.titleSmall)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GoogleVoiceModel.entries.forEach { model ->
                                    FilterChip(
                                        selected = prefs.googleCustomModelId.isBlank() && prefs.googleVoiceModel == model,
                                        onClick = {
                                            customModelDraft = ""
                                            onSetGoogleVoiceModel(model)
                                        },
                                        label = { Text(model.label) },
                                        modifier = Modifier.testTag("google_model_chip_${model.name.lowercase()}")
                                    )
                                }
                            }
                            Text(
                                text = if (prefs.googleCustomModelId.isNotBlank()) {
                                    "Active custom model: ${prefs.googleCustomModelId}"
                                } else {
                                    "${prefs.googleVoiceModel.id} — ${prefs.googleVoiceModel.note}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = customModelDraft,
                                    onValueChange = { customModelDraft = it },
                                    label = { Text("Custom TTS Model ID (optional)") },
                                    placeholder = { Text("gemini-3.8-flash-tts") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("google_custom_model_input")
                                )
                                OutlinedButton(
                                    onClick = { onSetGoogleCustomModelId(customModelDraft) },
                                    modifier = Modifier.testTag("apply_google_custom_model_button")
                                ) {
                                    Text("Apply")
                                }
                            }

                            Text("Google Assistant Human Voice", style = MaterialTheme.typography.titleSmall)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                GoogleHumanVoiceEngine.GOOGLE_VOICES.forEach { voice ->
                                    FilterChip(
                                        selected = prefs.googleVoiceName.equals(voice.voiceId, ignoreCase = true),
                                        onClick = { onSetGoogleVoiceName(voice.voiceId) },
                                        label = { Text(voice.label) },
                                        modifier = Modifier.testTag("google_voice_chip_${voice.voiceId.lowercase()}")
                                    )
                                }
                            }
                            val selectedGoogleVoice = GoogleHumanVoiceEngine.GOOGLE_VOICES
                                .firstOrNull { it.voiceId.equals(prefs.googleVoiceName, ignoreCase = true) }
                            if (selectedGoogleVoice != null) {
                                Text(
                                    text = selectedGoogleVoice.style,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Key, contentDescription = "ElevenLabs API key", tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Text("ElevenLabs BYOK", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "Key: ${uiState.elevenLabsApiKeyMasked}" +
                                    if (uiState.isElevenLabsKeyPersistedEncrypted) " (encrypted)" else "",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (uiState.isElevenLabsKeyConfigured) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = elevenKeyInput,
                                onValueChange = { elevenKeyInput = it },
                                label = { Text("ElevenLabs API Key") },
                                singleLine = true,
                                visualTransformation = if (showElevenKey) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showElevenKey = !showElevenKey }) {
                                        Icon(
                                            imageVector = if (showElevenKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = if (showElevenKey) "Hide key" else "Show key"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("elevenlabs_api_key_input")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        onSaveElevenLabsApiKey(elevenKeyInput)
                                        elevenKeyInput = ""
                                    },
                                    enabled = elevenKeyInput.isNotBlank(),
                                    modifier = Modifier.weight(1f).testTag("save_elevenlabs_key_button")
                                ) { Text("Save Key") }
                                if (uiState.isElevenLabsKeyConfigured) {
                                    OutlinedButton(onClick = onClearElevenLabsApiKey) { Text("Remove") }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = voiceOrAgentDraft,
                                    onValueChange = { voiceOrAgentDraft = it },
                                    label = { Text("Voice ID or Agent ID") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(onClick = { onSetElevenLabsVoiceOrAgentId(voiceOrAgentDraft) }) {
                                    Text("Set")
                                }
                            }

                            OutlinedButton(
                                onClick = onSyncElevenLabsVoices,
                                enabled = !uiState.isSyncingVoices,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (uiState.isSyncingVoices) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.Sync, contentDescription = "Sync voices")
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Sync My Voices")
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                uiState.availableElevenVoices.forEach { voice ->
                                    FilterChip(
                                        selected = prefs.elevenLabsVoiceOrAgentId == voice.voiceId,
                                        onClick = {
                                            voiceOrAgentDraft = voice.voiceId
                                            onSetElevenLabsVoiceOrAgentId(voice.voiceId)
                                        },
                                        label = { Text(voice.name) }
                                    )
                                }
                            }

                            Text("Model", style = MaterialTheme.typography.titleSmall)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ElevenLabsModel.entries.forEach { model ->
                                    FilterChip(
                                        selected = prefs.elevenLabsModel == model,
                                        onClick = { onSetElevenLabsModel(model) },
                                        label = { Text(model.label) }
                                    )
                                }
                            }

                            SliderRow("Warmth", prefs.voiceWarmth, onSetVoiceWarmth)
                            SliderRow("Stability", prefs.voiceStability, onSetVoiceStability)
                            SliderRow("Expressiveness", prefs.voiceStyle, onSetVoiceStyle)
                            SliderRow("Speaking Rate", prefs.voiceSpeechRate, onSetVoiceSpeechRate, range = 0.7f..1.2f)
                        }
                    }
                }
            }

            // Privacy, Routing & Thermal Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, contentDescription = "Privacy", tint = MaterialTheme.colorScheme.tertiary)
                            Spacer(Modifier.width(8.dp))
                            Text("Hybrid Routing & Privacy", style = MaterialTheme.typography.titleMedium)
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ProcessingMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = prefs.processingMode == mode,
                                    onClick = { onSetProcessingMode(mode) },
                                    label = { Text(mode.label) }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = creatorDraft,
                                onValueChange = { creatorDraft = it },
                                label = { Text("Your Name (redacted before cloud)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(onClick = { onSetCreatorName(creatorDraft) }) { Text("Save") }
                        }

                        SwitchRow("Redact secrets, keys & OTPs", prefs.redactSecrets, onSetRedactSecrets)
                        SwitchRow("Strict PII redaction (email & phone)", prefs.strictPiiRedaction, onSetStrictPii)
                        SwitchRow("Thermal eco guard", prefs.thermalGuardEnabled, onSetThermalGuard)
                        if (prefs.thermalGuardEnabled) {
                            SliderRow(
                                label = "Thermal Limit (${prefs.thermalLimitCelsius.toInt()}°C)",
                                value = prefs.thermalLimitCelsius,
                                onChange = onSetThermalLimit,
                                range = 34f..48f
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    onChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float> = 0f..1f
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("%.2f".format(value), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}
