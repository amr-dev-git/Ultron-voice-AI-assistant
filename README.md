# Ultron — Open-Source Personal AI Assistant for Android

Ultron is a local-first, privacy-focused Android assistant built with Kotlin, Jetpack Compose, Material 3, Room, and hybrid on-device + Firebase AI Logic reasoning.

## Key Features
- **Zero Robotic Voice**: Built-in robotic Android `TextToSpeech` is completely removed.
- **Google Voice AI (BYOK + Model Selector)**: Enter your own Google AI / Gemini API key and choose your TTS model (`gemini-3.8-flash-tts`, `gemini-3.8-flash-lite-tts`, `gemini-3.1-flash-tts-preview`, `gemini-2.5-flash-preview-tts`, or a custom model ID) and natural human voice (`Aoede`, `Kore`, `Sulafat`, `Leda`, `Zephyr`, `Charon`).
- **ElevenLabs AI (BYOK)**: Optionally switch to your own ElevenLabs API key and Voice or Agent ID with live voice sync and tuning sliders.
- **Hindi Soulful & Multilingual Personas**: Default warm, natural Hindi/Hinglish companion tone alongside English Warm and Calm Companion presets.
- **Encrypted Local Codex Vault**: Personal memories and BYOK voice API keys are encrypted on-device with AndroidKeyStore AES-256-GCM and excluded from cloud backups.
- **Hybrid On-Device Routing & Privacy Redactor**: Instant device actions (telemetry, flashlight, volume, alarm, app launcher, math, time) run locally; secrets, OTPs, and optional PII are redacted before cloud prompts.

## Open-Source Setup
1. Open the project in Android Studio and build/run.
2. In **Privacy** settings inside the app, enter your own **Google Voice API key** (and pick a model + voice) or your own **ElevenLabs API key**.
3. No secret keys are hardcoded or packaged in the APK.

## License
MIT License — see `LICENSE`.
