# Third-Party Open-Source Notices — NOSIH

NOSIH (*"The Personal Intelligence That Grows With You"*) integrates and adapts open-source components under their respective permissive licenses:

1. **Mika** (`https://github.com/wangzan101/Mika`)
   - **License**: Apache License, Version 2.0 (`Apache-2.0`)
   - **Scope in NOSIH**:
     - Pure-Kotlin agent core (`:nosih-core`, `com.nosih.core.*`)
     - Complete Android agent engine module refactored into `:nosih-engine` (`com.nosih.engine.*`), including hidden `VirtualDisplay` + background accessibility + shell helper (`INosihShell.aidl`), headless WebView CDP browser, Linux PRoot sandbox (`rootfs.tar.xz`, `libmikarun.so`, `libproot.so`, `libproot_loader.so`), offline Sherpa-ONNX voice recognition (`sherpa-onnx-2.0.3-static.aar`), AI phone calls (`NosihInCallService`), floating capsule & Quick Settings tile, MiniApps runtime, MCP server/client, WeChat/Telegram/Slack/Discord connectors, proactive triage, Teach-by-Demo, workflows, and encrypted backups
     - Companion & tooling ecosystem (`companions/` Go MCP relay & Python CLI, `tools/` sandbox runtime builder, `plugins/` plugin SDK & examples, `eval/` benchmark task suite, and `licenses/THIRD_PARTY_NOTICES.md` containing all upstream component notices)
     - NOSIH `:app` native bridges (`com.nosih.{bridge,vdisplay,taskengine,takeover,pocket,learn,backup}`) and deep brain integration (`com.nosih.engine.nosih.NosihAgentBridge`)

2. **OpenPhoneUse**
   - **License**: MIT / Apache-2.0 permissive upstream foundation
   - **Scope in NOSIH**: Base Android Jetpack Compose chat interface, accessibility service scaffolding, home-screen Glance widgets, notification listener, and routine scheduler foundation refactored into `com.nosih.*` (`:app`).

3. **MobileFineTuner** (`https://github.com/mobilefinetuner/MobileFineTuner`)
   - **License**: Apache License, Version 2.0 (`Apache-2.0`)
   - **Scope in NOSIH**: Native C++17 on-device LoRA training, operator graph, tokenizer, and power/thermal monitor integrated into `:mft-sdk` (`com.nosih.mft.NosihFineTuner` / `libnosih_finetuner_jni.so`, 17 JNI exports) and `native/mobilefinetuner/`.

See `licenses/THIRD_PARTY_NOTICES.md` and `LICENSE-MOBILEFINETUNER` for complete upstream license texts and component notices. All original copyright and license requirements remain intact.
