package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.security.configureAppCheck
import com.example.ui.UltronViewModel
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.CodexScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.UltronTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.dp

private enum class UltronTab(val route: String, val labelRes: Int, val icon: ImageVector) {
    HUD("hud", R.string.nav_hud, Icons.Default.GraphicEq),
    CODEX("codex", R.string.nav_codex, Icons.Default.Lock),
    TOOLS("tools", R.string.nav_tools, Icons.Default.Build),
    SETTINGS("settings", R.string.nav_settings, Icons.Default.Shield)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Must execute before setContent / ViewModels / any Firebase.ai inference call.
        configureAppCheck(this, intent)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            UltronTheme {
                UltronAppRoot()
            }
        }
    }
}

@Composable
private fun UltronAppRoot(vm: UltronViewModel = viewModel()) {
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var currentTab by rememberSaveable { mutableStateOf(UltronTab.HUD) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            vm.toggleListening()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        vm.attachImage(uri)
    }

    val handleOrbClick = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            vm.toggleListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        UltronTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        UltronTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        UltronTab.HUD -> AssistantScreen(
                            uiState = uiState,
                            onSendPrompt = vm::sendPrompt,
                            onOrbClick = handleOrbClick,
                            onStopSpeaking = vm::stopSpeaking,
                            onSpeakMessage = vm::speakMessage,
                            onApproveTool = vm::approveTool,
                            onDeclineTool = vm::declineTool,
                            onPickImage = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onClearImage = { vm.attachImage(null) },
                            onClearConversation = vm::clearConversation,
                            onOpenVoiceSettings = { currentTab = UltronTab.SETTINGS },
                            onDismissBanner = {
                                vm.dismissError()
                                vm.dismissVoiceMessages()
                            }
                        )

                        UltronTab.CODEX -> CodexScreen(
                            uiState = uiState,
                            onAddEntry = vm::addCodexEntry,
                            onDeleteEntry = vm::deleteCodexEntry
                        )

                        UltronTab.TOOLS -> ToolsScreen(
                            uiState = uiState,
                            onRunDirectTool = vm::runDirectTool,
                            onRefreshTelemetry = vm::refreshTelemetry,
                            onRunWorkflow = { wf ->
                                vm.runWorkflow(wf)
                                currentTab = UltronTab.HUD
                            },
                            onAddWorkflow = vm::addWorkflow,
                            onDeleteWorkflow = vm::deleteWorkflow,
                            onClearLogs = vm::clearLogs
                        )

                        UltronTab.SETTINGS -> SettingsScreen(
                            uiState = uiState,
                            onSetCreatorName = vm::setCreatorName,
                            onSetProcessingMode = vm::setProcessingMode,
                            onSetRedactSecrets = vm::setRedactSecrets,
                            onSetStrictPii = vm::setStrictPii,
                            onSetThermalGuard = vm::setThermalGuard,
                            onSetThermalLimit = vm::setThermalLimit,
                            onSetVoiceOutputEnabled = vm::setVoiceOutputEnabled,
                            onSetVoiceEngineMode = vm::setVoiceEngineMode,
                            onSetVoicePersona = vm::setVoicePersona,
                            onSaveGoogleVoiceApiKey = vm::saveGoogleVoiceApiKey,
                            onClearGoogleVoiceApiKey = vm::clearGoogleVoiceApiKey,
                            onSetGoogleVoiceModel = vm::setGoogleVoiceModel,
                            onSetGoogleCustomModelId = vm::setGoogleCustomModelId,
                            onSetGoogleVoiceName = vm::setGoogleVoiceName,
                            onSaveElevenLabsApiKey = vm::saveElevenLabsApiKey,
                            onClearElevenLabsApiKey = vm::clearElevenLabsApiKey,
                            onSetElevenLabsModel = vm::setElevenLabsModel,
                            onSetElevenLabsVoiceOrAgentId = vm::setElevenLabsVoiceOrAgentId,
                            onSyncElevenLabsVoices = vm::syncElevenLabsVoices,
                            onSetVoiceStability = vm::setVoiceStability,
                            onSetVoiceWarmth = vm::setVoiceWarmth,
                            onSetVoiceStyle = vm::setVoiceStyle,
                            onSetVoiceSpeechRate = vm::setVoiceSpeechRate,
                            onTestHumanVoice = vm::testHumanVoice,
                            onDismissVoiceMessages = vm::dismissVoiceMessages
                        )
                    }
                }
            }
        }
    }
}
