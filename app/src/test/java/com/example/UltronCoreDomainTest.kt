package com.example

import com.example.data.preferences.ProcessingMode
import com.example.data.preferences.VoiceEngineMode
import com.example.data.preferences.VoicePersona
import com.example.data.remote.ElevenLabsVoiceEngine
import com.example.data.remote.GoogleHumanVoiceEngine
import com.example.domain.LocalVectorIndex
import com.example.domain.OnDeviceAssistantEngine
import com.example.domain.PrivacyRedactor
import com.example.domain.QueryComplexityAnalyzer
import com.example.domain.RouteTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class UltronCoreDomainTest {

    @Test
    fun privacyRedactorStripsSecretsAndCreatorIdentity() {
        val result = PrivacyRedactor.redactForCloud(
            input = "Hello Rahul, my key is sk-1234567890abcdef and otp is 482910",
            redactSecrets = true,
            strictPii = false,
            creatorName = "Rahul"
        )
        assertFalse(result.sanitizedText.contains("Rahul"))
        assertFalse(result.sanitizedText.contains("sk-1234567890abcdef"))
        assertFalse(result.sanitizedText.contains("482910"))
        assertTrue(result.redactedCount >= 3)
        assertEquals("Hello Rahul", PrivacyRedactor.restoreCreatorIdentity("Hello [CREATOR]", "Rahul"))
    }

    @Test
    fun vectorIndexMatchesSemanticOverlap() {
        val a = LocalVectorIndex.embed("morning focus routine and productivity")
        val b = LocalVectorIndex.embed("daily morning focus plan")
        val c = LocalVectorIndex.embed("banana mango smoothie recipe")
        assertTrue(LocalVectorIndex.cosineSimilarity(a, b) > LocalVectorIndex.cosineSimilarity(a, c))
    }

    @Test
    fun queryComplexityRoutesToolAndCloudCorrectly() {
        val tool = QueryComplexityAnalyzer.analyze(
            prompt = "Set an alarm for 07:30",
            hasImageAttachment = false,
            isOnline = true,
            batteryTempCelsius = 32f,
            batteryPercent = 80,
            thermalGuardEnabled = true,
            thermalLimitCelsius = 40f,
            mode = ProcessingMode.HYBRID
        )
        assertEquals(RouteTarget.ON_DEVICE_TOOL, tool.target)

        val cloud = QueryComplexityAnalyzer.analyze(
            prompt = "Compare Kotlin coroutines and RxJava architecture trade-offs",
            hasImageAttachment = false,
            isOnline = true,
            batteryTempCelsius = 32f,
            batteryPercent = 80,
            thermalGuardEnabled = true,
            thermalLimitCelsius = 40f,
            mode = ProcessingMode.HYBRID
        )
        assertEquals(RouteTarget.CLOUD_GEMINI, cloud.target)
    }

    @Test
    fun onDeviceEngineHandlesHindiSoulfulMathAndAlarm() {
        val engine = OnDeviceAssistantEngine(null)
        val mathReply = engine.respond("12 * 4 + 2", emptyList(), null, "Aarav", VoicePersona.HINDI_FEMALE_ROMANTIC)
        assertTrue(mathReply.text.contains("50"))

        val alarmReply = engine.respond("set alarm for 6:45 am", emptyList(), null, "Aarav", VoicePersona.HINDI_FEMALE_ROMANTIC)
        assertEquals("alarm", alarmReply.pendingTool?.toolId)
        assertEquals("06:45", alarmReply.pendingTool?.payload)
    }

    @Test
    fun googleHumanVoicePcmToWavHeaderIsValid() {
        val pcm = ByteArray(4800) // 0.1s of 24kHz 16-bit mono silence
        val wav = GoogleHumanVoiceEngine.pcmToWav(pcm, sampleRate = 24000, channels = 1, bitsPerSample = 16)
        assertEquals(44 + pcm.size, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        val buf = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(24000, buf.getInt(24))
        assertEquals(pcm.size, buf.getInt(40))
        assertEquals(24000, GoogleHumanVoiceEngine.parseSampleRate("audio/L16;codec=pcm;rate=24000"))
        assertEquals(16000, GoogleHumanVoiceEngine.parseSampleRate("audio/pcm;rate=16000"))
        assertTrue(GoogleHumanVoiceEngine.isValidModelId("gemini-3.8-flash-tts"))
        assertFalse(GoogleHumanVoiceEngine.isValidModelId("bad model/id"))
        assertEquals("AIza••••1234", GoogleHumanVoiceEngine.maskApiKey("AIzaSySecretKey1234"))
    }

    @Test
    fun roboticDeviceTtsModeIsRemovedAndByokEnginesValidate() {
        val modes = VoiceEngineMode.entries.map { it.name }
        assertTrue(modes.contains("GOOGLE_HUMAN_VOICE"))
        assertTrue(modes.contains("ELEVENLABS_BYOK"))
        assertFalse(modes.contains("DEVICE_TTS"))
        assertTrue(ElevenLabsVoiceEngine.isValidVoiceOrAgentId("cgSgspJ2msm6clMCkdW9"))
        assertFalse(ElevenLabsVoiceEngine.isValidVoiceOrAgentId("invalid id!"))
    }
}
