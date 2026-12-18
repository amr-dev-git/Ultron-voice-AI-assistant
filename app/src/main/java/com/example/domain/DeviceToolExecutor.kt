package com.example.domain

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.provider.AlarmClock

data class DeviceTelemetry(
    val batteryPercent: Int,
    val batteryTempCelsius: Float,
    val isCharging: Boolean,
    val isOnline: Boolean,
    val ramUsedMb: Long,
    val ramTotalMb: Long
) {
    val thermalStatusLabel: String
        get() = when {
            batteryTempCelsius >= 42f -> "WARM"
            batteryTempCelsius >= 38f -> "ELEVATED"
            else -> "NOMINAL"
        }
}

data class InstalledAppSummary(
    val label: String,
    val packageName: String
)

data class PendingToolAction(
    val toolId: String,
    val title: String,
    val payload: String
)

data class ToolExecutionResult(
    val success: Boolean,
    val message: String,
    val toolName: String
)

class DeviceToolExecutor(private val context: Context) {
    private var flashlightEnabled: Boolean = false

    fun readTelemetry(): DeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else 100
        val rawTemp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        val tempC = rawTemp / 10f
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val active = cm?.activeNetwork
        val caps = if (active != null) cm.getNetworkCapabilities(active) else null
        val isOnline = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalMb = memInfo.totalMem / (1024L * 1024L)
        val usedMb = (memInfo.totalMem - memInfo.availMem).coerceAtLeast(0L) / (1024L * 1024L)

        return DeviceTelemetry(
            batteryPercent = percent,
            batteryTempCelsius = tempC,
            isCharging = charging,
            isOnline = isOnline,
            ramUsedMb = usedMb,
            ramTotalMb = totalMb
        )
    }

    fun listLaunchableApps(limit: Int = 24): List<InstalledAppSummary> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return runCatching {
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .map { info ->
                    InstalledAppSummary(
                        label = info.loadLabel(pm).toString(),
                        packageName = info.activityInfo.packageName
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.label.lowercase() }
                .take(limit)
        }.getOrDefault(emptyList())
    }

    fun toggleFlashlight(targetState: Boolean? = null): ToolExecutionResult {
        return try {
            val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cameraManager.cameraIdList.firstOrNull()
                ?: return ToolExecutionResult(false, "No camera flash hardware detected.", "Flashlight")
            val next = targetState ?: !flashlightEnabled
            cameraManager.setTorchMode(cameraId, next)
            flashlightEnabled = next
            ToolExecutionResult(
                success = true,
                message = if (next) "Flashlight turned on." else "Flashlight turned off.",
                toolName = "Flashlight"
            )
        } catch (e: Exception) {
            ToolExecutionResult(false, "Unable to control flashlight: ${e.localizedMessage ?: "unavailable"}", "Flashlight")
        }
    }

    fun adjustVolume(action: String): ToolExecutionResult {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ToolExecutionResult(false, "Audio manager unavailable.", "Volume")
        return when (action.lowercase()) {
            "mute" -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
                ToolExecutionResult(true, "Media audio muted.", "Volume")
            }
            "unmute" -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
                ToolExecutionResult(true, "Media audio unmuted.", "Volume")
            }
            "up" -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                ToolExecutionResult(true, "Media volume raised.", "Volume")
            }
            else -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                ToolExecutionResult(true, "Media volume lowered.", "Volume")
            }
        }
    }

    fun launchAppByName(nameQuery: String): ToolExecutionResult {
        val clean = nameQuery.trim().lowercase()
        val match = listLaunchableApps(100).firstOrNull {
            it.label.lowercase().contains(clean) || it.packageName.lowercase().contains(clean)
        } ?: return ToolExecutionResult(false, "Could not find an installed app matching \"$nameQuery\".", "Launch App")

        return try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(match.packageName)
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (launchIntent != null) {
                context.startActivity(launchIntent)
                ToolExecutionResult(true, "Opened ${match.label}.", "Launch App")
            } else {
                ToolExecutionResult(false, "${match.label} cannot be launched directly.", "Launch App")
            }
        } catch (e: Exception) {
            ToolExecutionResult(false, "Failed to open ${match.label}.", "Launch App")
        }
    }

    fun setAlarm(hour: Int, minute: Int, message: String = "Ultron Reminder"): ToolExecutionResult {
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
                putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
                putExtra(AlarmClock.EXTRA_MESSAGE, message)
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolExecutionResult(
                true,
                "Alarm prepared for %02d:%02d.".format(hour.coerceIn(0, 23), minute.coerceIn(0, 59)),
                "Alarm"
            )
        } catch (e: Exception) {
            ToolExecutionResult(false, "No clock app handled the alarm request.", "Alarm")
        }
    }

    fun executePending(toolId: String, payload: String): ToolExecutionResult {
        return when (toolId) {
            "alarm" -> {
                val parts = payload.split(":")
                val h = parts.getOrNull(0)?.toIntOrNull() ?: 7
                val m = parts.getOrNull(1)?.toIntOrNull() ?: 30
                setAlarm(h, m)
            }
            "launch_app" -> launchAppByName(payload)
            "flashlight" -> toggleFlashlight(payload.equals("on", ignoreCase = true))
            "volume" -> adjustVolume(payload)
            else -> ToolExecutionResult(false, "Unknown action: $toolId", "Tool")
        }
    }
}
