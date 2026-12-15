<p align="center">
  <img src="assets/logo-dark.png" width="128" alt="NOSIH logo" />
</p>

<h1 align="center">NOSIH</h1>

<p align="center">
  Private, on-device Android personal AI assistant with local model execution, voice interaction, and automation.
</p>

## Modules

- `:app` — Main NOSIH Android application (`com.nosih.ai`)
- `:nosih-engine` — Core Android runtime, UI, voice, and sandbox engine
- `:nosih-core` — Platform-independent agent, tool, and prompt core
- `:mft-sdk` — Native on-device fine-tuning C++ SDK (`native/mobilefinetuner/operator`)

## Building

1. Open the project in Android Studio (JDK 17, Android SDK 37, NDK `26.1.10909125`, CMake `3.22.1`).
2. Run unit tests:
   ```bash
   ./gradlew :nosih-core:test :app:testDebugUnitTest :nosih-engine:testDebugUnitTest
   ```
3. Build a signed release APK (recommended for installation with Play Protect enabled):
   - Configure `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD` in your environment or GitHub Actions secrets.
   - Run:
     ```bash
     ./gradlew :app:assembleRelease
     ```

## License

Apache-2.0. See `LICENSE`, `LICENSE-MOBILEFINETUNER`, `THIRD_PARTY_NOTICES.md`, and `licenses/` for full open-source attributions.
