# Live ASR Deployment Guide (Fun-ASR-Nano / Qwen3-ASR)

NOSIH supports low-latency streaming Automatic Speech Recognition (ASR) over WebSocket using the `FunAsrProtocol` JSON event protocol (`ws://<host>:10095` or `wss://...`).

## Supported Server Backends

1. **Fun-ASR-Nano Real-Time Service** (default port `10095`)
   - Accepts 16 kHz, 16-bit PCM mono audio frames over WebSocket.
   - Emits incremental `partial` and finalized `sentences` updates parsed by `FunAsrProtocol`.
   - Supports hotword injection (`{"event": "hotwords_set", ...}`) and language hints (`{"event": "language_set", ...}`).

2. **Qwen3-ASR + vLLM**
   - Expose an OpenAI-compatible or FunASR-compatible WebSocket bridge on port `10095`.

## Local / LAN Privacy

- In **Fully Offline** mode (`NosihOperatingMode.FULLY_OFFLINE`), NOSIH blocks external cloud ASR endpoints while still permitting loopback (`127.0.0.1`, `localhost`, `::1`) local inference servers.
- For zero-network on-device transcription, NOSIH uses its bundled **Sherpa-ONNX** local streaming recognizer.
