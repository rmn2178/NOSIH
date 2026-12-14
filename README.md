&lt;p align=&quot;center&quot;&gt;
  &lt;picture&gt;
    &lt;source media=&quot;(prefers-color-scheme: dark)&quot; srcset=&quot;assets/logo-dark.png&quot;&gt;
    &lt;img src=&quot;assets/logo-light.png&quot; width=&quot;210&quot; alt=&quot;NOSIH neural-silicon emblem&quot;&gt;
  &lt;/picture&gt;
&lt;/p&gt;

&lt;h1 align=&quot;center&quot;&gt;NOSIH&lt;/h1&gt;

&lt;p align=&quot;center&quot;&gt;
  &lt;em&gt;One phone. One AI. Runs offline. Learns while you sleep.&lt;/em&gt;
&lt;/p&gt;

&lt;p align=&quot;center&quot;&gt;
  &lt;a href=&quot;https://github.com/rmn2178/nosih/stargazers&quot;&gt;&lt;img src=&quot;https://img.shields.io/github/stars/rmn2178/nosih?style=flat-square&amp;amp;color=111111&amp;amp;label=stars&quot; alt=&quot;GitHub stars&quot;&gt;&lt;/a&gt;
  &lt;a href=&quot;https://github.com/rmn2178/nosih/releases&quot;&gt;&lt;img src=&quot;https://img.shields.io/badge/release-v2.0.0--nosih-111111?style=flat-square&quot; alt=&quot;Release v2.0.0-nosih&quot;&gt;&lt;/a&gt;
  &lt;img src=&quot;https://img.shields.io/badge/android-API%2030%E2%80%9336%20(mft%2029%2B)-111111?style=flat-square&quot; alt=&quot;Android API 30 to 36&quot;&gt;
  &lt;img src=&quot;https://img.shields.io/badge/model-LFM2.5--8B--A1B%20MoE-111111?style=flat-square&quot; alt=&quot;LFM2.5-8B-A1B MoE&quot;&gt;
  &lt;img src=&quot;https://img.shields.io/badge/native-C%2B%2B17%20%C2%B7%2020%2F20%20JNI-111111?style=flat-square&quot; alt=&quot;C++17 20 of 20 JNI&quot;&gt;
  &lt;img src=&quot;https://img.shields.io/badge/rust%20audit-18%2F18%20gates-111111?style=flat-square&quot; alt=&quot;Rust audit 18 of 18 gates&quot;&gt;
  &lt;img src=&quot;https://img.shields.io/badge/default-FULLY__OFFLINE-111111?style=flat-square&quot; alt=&quot;Default FULLY_OFFLINE&quot;&gt;
  &lt;a href=&quot;LICENSE&quot;&gt;&lt;img src=&quot;https://img.shields.io/badge/license-MIT%20%2F%20Apache--2.0-111111?style=flat-square&quot; alt=&quot;MIT and Apache-2.0 license&quot;&gt;&lt;/a&gt;
&lt;/p&gt;

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/img_01_hero_silicon_cortex.jpg&quot; width=&quot;880&quot; alt=&quot;Dark obsidian silicon processor merging into glowing cyan and amber neural cortex pathways — NOSIH Personal Intelligence&quot;&gt;
&lt;/p&gt;

&lt;p align=&quot;center&quot;&gt;
  &lt;strong&gt;NOSIH v2.0.0: your phone stops renting its brain.&lt;/strong&gt;&lt;br&gt;
  &lt;strong&gt;8.3B MoE (1.5B active) &amp;middot; &amp;minus;46.9% to &amp;minus;71.9% KV cache &amp;middot; 0 cloud bytes by default&lt;/strong&gt;&lt;br&gt;
  &lt;strong&gt;And overnight: native C++17 LoRA fine-tunes on your own silicon.&lt;/strong&gt; Frozen base. One-tap rollback.&lt;br&gt;
  &lt;sub&gt;Calibrated for iQOO 16 (&lt;code&gt;SM8975&lt;/code&gt;, LPDDR5X Ultra Pro 102.4 GB/s) plus 9 other ARM64 Android profiles. Throughput &amp;amp; 12h soak figures are analytical rooflines and deterministic 4-node RC &lt;code&gt;--dry-run&lt;/code&gt; envelopes, not physical &lt;code&gt;SM8975&lt;/code&gt; hardware captures. &lt;a href=&quot;#numbers&quot;&gt;Numbers&lt;/a&gt; &amp;middot; &lt;a href=&quot;#the-audit&quot;&gt;Measured vs. modeled&lt;/a&gt;.&lt;/sub&gt;
&lt;/p&gt;

&lt;p align=&quot;center&quot;&gt;
  &lt;sub&gt;
    &lt;a href=&quot;#a-day-on-one-charge&quot;&gt;A Day With NOSIH&lt;/a&gt; &amp;middot;
    &lt;a href=&quot;#eight-everyday-jobs&quot;&gt;Features&lt;/a&gt; &amp;middot;
    &lt;a href=&quot;#numbers&quot;&gt;Numbers&lt;/a&gt; &amp;middot;
    &lt;a href=&quot;#stop-at-the-first-rung&quot;&gt;Execution Ladder&lt;/a&gt; &amp;middot;
    &lt;a href=&quot;#while-you-sleep&quot;&gt;Night LoRA&lt;/a&gt; &amp;middot;
    &lt;a href=&quot;#offline-by-default-locked-where-it-hurts&quot;&gt;Privacy&lt;/a&gt; &amp;middot;
    &lt;a href=&quot;#architecture&quot;&gt;Architecture&lt;/a&gt; &amp;middot;
    &lt;a href=&quot;#build--install&quot;&gt;Build&lt;/a&gt;
  &lt;/sub&gt;
&lt;/p&gt;

Most "AI phones" are thin walkie-talkies. Tap a mic, wait for a server three states away to parse your life, watch a bot hijack your screen tapping one button at a time, and wake up tomorrow to an assistant that still does not know how you write.

NOSIH lives on the phone. It thinks locally, runs multi-step work on a hidden off-screen display while you keep using your screen, stops before touching your money, and plugs in at night to consolidate memory and train a tiny LoRA adapter without uploading a single message.

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/gif_01_hero_neural_silicon.gif&quot; width=&quot;880&quot; alt=&quot;Animated telemetry strip sweeping neural pulses through an obsidian mobile SoC running LFM2.5-8B-A1B under the SM8975 calibrated envelope in FULLY_OFFLINE mode&quot;&gt;
&lt;/p&gt;

---

## A day on one charge

Built for both everyday Android users and the **iQOO Builders Cup**. No jargon needed to follow a Tuesday:

| Time | What happens | Under the hood |
| :--- | :--- | :--- |
| **6:45 AM** | You glance at your home screen for one quiet briefing — weather context, pending replies, calendar conflicts, and open commitments — before opening a single app. | `TodayBriefWidget` (`BriefWorker`) + offline `PersonalBriefing` over `chat.db` v10. |
| **8:30 AM** | On your commute, you speak in Tamil, English, Hindi, or mixed script. NOSIH captures a task and replies in your language — or slower, jargon-free numbered steps if enabled for parents. | On-device Sherpa-ONNX INT8 STT (downloadable packs) + 9-locale `VoiceAccessibilityBridge` (`0.86×` senior rate). |
| **11:15 AM** | A bill or parcel slip lands on your desk. Snap a photo or mosaic-redact sensitive lines straight off your screen — only the cropped, sanitized fields turn into a reminder. | `CameraDocumentIntelligenceEngine` (ML Kit OCR) + dual-layer pixel-and-text `RegionRedaction`. |
| **2:40 PM** | You ask NOSIH to check an order status and compare three pages while you finish reading an email. Your foreground screen never flickers; background audio stays muted. | `NosihVirtualDisplayEngine` / `AgentDisplay` + headless WebView CDP + `AppMuter`. |
| **6:10 PM** | A workflow reaches a payment button on a UPI or banking app. Everything freezes, hands the screen back to you with a clear prompt, and refuses to read your PIN or OTP. | `RiskGuard` + `HumanTakeoverController` + `NosihPrivacyGuardedScreenPort` (11 apps + 11 URI schemes). |
| **11:45 PM** | You plug the charger in (Bypass Charging keeps heat off the battery) and lock the phone. NOSIH deduplicates memories, decays stale trivia, updates your encrypted graph, runs native C++17 LoRA training on PII-scrubbed samples, and promotes the new `.nsl1` adapter only if held-out loss holds. | `NightEvolutionEngine` + `NightSchedulePolicy` (`22:00–06:00`, `< 39.0°C` policy default) + `libnosih_finetuner_jni.so`. |

## Eight everyday jobs

| # | In plain words | Where to inspect it |
| --: | :--- | :--- |
| **1** | **Hands-free work behind the glass** — launches apps, reads pages, fills forms, and returns answers on a hidden virtual display without locking you out of your phone. | [Runs in the back](#runs-in-the-back) |
| **2** | **Memory you can inspect and question** — remembers people, places, habits, tasks, and app tips locally; ask *"Why did you suggest this?"* (even in Tanglish or Hinglish) and erase any node in one tap. | [Memory you can interrogate](#memory-you-can-interrogate) |
| **3** | **Show it once, replay it offline** — tap through a routine on screen while NOSIH watches (skipping passwords and raw typed text), folds it into a parameterized route, and saves a `SKILL.md`. | [Teach once, replay offline](#teach-once-replay-offline) |
| **4** | **Gets sharper overnight** — while charging and idle, scrubs PII/OTPs, refreshes your Personal Knowledge Graph, and adapts tiny low-rank LoRA matrices in C++17 with atomic rollback. | [While you sleep](#while-you-sleep) |
| **5** | **Stays offline until you say otherwise** — boots fail-closed in `FULLY_OFFLINE`; optional `LOCAL_PLUS_INTERNET` and `EXTERNAL_API_AUTHORIZED` require explicit opt-in and block non-loopback leaks. | [Offline by default](#offline-by-default-locked-where-it-hurts) |
| **6** | **Speaks your language and handles calls** — offline CTC/Whisper voice packs, companion carrier-call assistance via Telecom `NosihInCallService`, and a calmer senior-friendly speech mode. | [Voice, calls & presence](#voice-calls-presence--mini-apps) |
| **7** | **Spins up tiny private tools on demand** — generates manifest-validated HTML/JS/SQLite MiniApps isolated behind a strict CSP, plus a bundled Alpine Linux `3.22.7` PRoot sandbox for scripts and files. | [Voice, calls & presence](#voice-calls-presence--mini-apps) |
| **8** | **Never cooks your battery or taps "Pay"** — ADPF predictive thermal throttling, Bypass Charging detection, pocket-touch blocking with auto-lock, and mandatory human handoff at passwords, OTPs, CAPTCHAs, and payments. | [Cool enough for all night](#cool-enough-for-all-night) |

---

## Numbers

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/gif_04_soc_bandwidth_bench.gif&quot; width=&quot;880&quot; alt=&quot;Animated horizontal bar benchmark comparing calibrated decode and prefill throughput and LPDDR5X bandwidth across all 10 Android SoC profiles led by iQOO 16 SM8975 at 62.0 tok/s decode and 102.4 GB/s&quot;&gt;
&lt;/p&gt;

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/gif_03_kv_cache_compression.gif&quot; width=&quot;880&quot; alt=&quot;Animated LFM2.5-8B-A1B KV-cache compression chart from 4K to 32K context comparing FP16, Q8_0 (-46.9%), and Q4_0 (-71.9%), highlighting 102.0 MiB Q8_0 at 16K fitting inside Adreno 850 18 MB GMEM per GQA layer&quot;&gt;
&lt;/p&gt;

**The constraint on a phone is never raw FLOPS during decode — it is memory bytes pulled across LPDDR5X per token.** `LiquidAI/LFM2.5-8B-A1B` keeps only 6 of its 24 layers as grouped-query attention (the other 18 are gated LIV convolution layers with constant recurrent state), cutting `FP16` attention KV cache to **12,288 bytes/token** — **10.67&times; smaller** than a 32-layer dense 8B model (128 KiB/tok). Quantizing those 6 KV layers to block-32 `Q8_0` (`34/32` B/elem) saves **46.875%** (`102.0 MiB` at `16,384` tokens — `17.00 MiB` / `17.83 MB` per GQA layer, right inside Adreno 850's `18 MB` on-chip GMEM); `Q4_0` (`18/32` B/elem) saves **71.875%** (`54.0 MiB` at `16,384` tokens).

**Honest math disclosure:** The bars and curves above are calibrated analytical envelopes encoded in [app/src/main/assets/nosih\_soc\_profiles.json](https://www.google.com/search?q=app%2Fsrc%2Fmain%2Fassets%2Fnosih_soc_profiles.json) and checked by `nosih-iqoo16-bench verify`, **not** physical `SM8975` silicon captures. In `verify.rs:637–678`, decimal JEDEC `GB/s` ($10^9$ B/s) is divided by binary `GiB` ($2^{30}$ B), which inflates reported roofline `tok/s` by **+7.37%** ($1024^3 / 10^9$). Both the verbatim `verify.rs` values and strict SI decimal figures at `16,384` tokens are listed below.

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;All 10 calibrated SoC profiles (&lt;code&gt;nosih_soc_profiles.json&lt;/code&gt;, schema v1.0.0)&lt;/strong&gt;&lt;/summary&gt;

| `Build.SOC_MODEL` | Silicon | Reference Devices | Peak BW | Cal. Prefill / Decode | Soft / Hard Cutoff | ADPF Target | NPU / KV Quant |
| :--- | :--- | :--- | ---: | ---: | :---: | ---: | :---: |
| **`SM8975`** | Snapdragon 8 Elite Extreme Gen 6 | iQOO 16 | `102.4 GB/s` | `1,180.0 / 62.0 tok/s` | `40.5°C / 43.5°C` | `16.0 ms` | `Q4_0 / q8_0` |
| **`SM8850`** | Snapdragon 8 Elite Gen 5 | iQOO 15 | `85.6 GB/s` | `890.0 / 54.0 tok/s` | `40.0°C / 43.0°C` | `18.5 ms` | `Q4_0 / q8_0` |
| **`SM8750`** | Snapdragon 8 Elite | iQOO 13, Xiaomi 15 / 15 Pro | `84.8 GB/s` | `650.0 / 42.0 tok/s` | `40.0°C / 43.0°C` | `22.0 ms` | `Q4_0 / q8_0` |
| **`MT6991`** | MediaTek Dimensity 9400 | vivo X200 / X200 Pro, iQOO Neo 10 Pro | `85.3 GB/s` | `580.0 / 40.0 tok/s` | `39.5°C / 43.0°C` | `24.0 ms` | `Q4_K_M / q8_0` |
| **`SM8735`** | Snapdragon 8s Gen 4 | iQOO 16s | `76.8 GB/s` | `480.0 / 35.0 tok/s` | `39.0°C / 42.5°C` | `27.0 ms` | `Q4_0 / q8_0` |
| **`SM8650`** | Snapdragon 8 Gen 3 | iQOO 12 / 12 Pro, OnePlus 12 | `76.8 GB/s` | `460.0 / 34.0 tok/s` | `39.0°C / 43.0°C` | `28.0 ms` | `Q4_0 / q8_0` |
| **`MT6989`** | MediaTek Dimensity 9300 / 9300+ | iQOO Neo 9S Pro / Pro+ | `76.8 GB/s` | `410.0 / 31.0 tok/s` | `39.0°C / 42.5°C` | `31.0 ms` | `Q4_K_M / q8_0` |
| **`SM8635`** | Snapdragon 8s Gen 3 | iQOO Z9 Turbo, iQOO Neo 9S | `67.2 GB/s` | `310.0 / 26.0 tok/s` | `38.5°C / 42.5°C` | `36.0 ms` | `Q4_0 / q8_0` |
| **`SM7675`** | Snapdragon 7+ Gen 3 | OnePlus Nord 4, Realme GT 6T | `67.2 GB/s` | `260.0 / 22.0 tok/s` | `38.0°C / 42.0°C` | `42.0 ms` | `Q4_0 / q8_0` |
| **`GENERIC_8GB_ARM64`** | Generic 8 GB ARM64 fallback | Any 8 GB `arm64-v8a` Android 12+ | `44.0 GB/s` | `145.0 / 16.5 tok/s` | `37.5°C / 41.5°C` | `55.0 ms` | `Q4_0 / q4_0` |

&lt;sub&gt;Note: Thermal cutoffs above come directly from &lt;code&gt;nosih_soc_profiles.json&lt;/code&gt;. &lt;code&gt;TEST_REPORT.md&lt;/code&gt; prints 0.5°C lower hard cutoffs for &lt;code&gt;MT6991&lt;/code&gt; (42.5°C), &lt;code&gt;SM8650&lt;/code&gt; (42.5°C), and &lt;code&gt;SM8635&lt;/code&gt; (42.0°C), and &lt;code&gt;AdaptiveComputeOrchestrator.kt&lt;/code&gt; currently branches on &lt;code&gt;SM8975&lt;/code&gt; (40.5/43.5°C), &lt;code&gt;SM8850&lt;/code&gt; (40.0/43.0°C), and a generic default (39.0/43.0°C).&lt;/sub&gt;

&lt;/details&gt;

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;Exact KV-cache &amp;amp; MoE decode roofline table (&lt;code&gt;verify.rs:637–678&lt;/code&gt;, 4K–32K)&lt;/strong&gt;&lt;/summary&gt;

With 6 GQA layers, 8 KV heads, and `head_dim = 64`, `elements_per_tok = 2 × 6 × 8 × 64 = 6,144` (plus a constant `147,456 B` / `0.1406 MiB` FP16 conv state in `GpuKvCacheOptimizer.kt` for the 18 LIV layers at `convKernelSize = 3`). Active weight traffic modeled in `verify.rs` is `1,085.0 MiB/tok` (`Q4_K_M`, `5.16 GB` total; `Q4_0` is `1,021 MB/tok`, `4.84 GB` total).

| Context | `FP16` KV | `Q8_0` KV (&minus;46.875%) | `Q4_0` KV (&minus;71.875%) | `SM8750` `FP16 / Q8_0 / Q4_0` (`52.60 GB/s` eff.) | `SM8975` `FP16 / Q8_0 / Q4_0` (`66.56 GB/s` eff.) |
| ---: | ---: | ---: | ---: | :---: | :---: |
| `4,096` | `48.0 MiB` | `25.5 MiB` | `13.5 MiB` | `47.5 / 48.5 / 49.0 tok/s` | `60.2 / 61.4 / 62.0 tok/s` |
| `8,192` | `96.0 MiB` | `51.0 MiB` | `27.0 MiB` | `45.6 / 47.4 / 48.4 tok/s` | `57.7 / 60.0 / 61.3 tok/s` |
| `16,384` | `192.0 MiB` | `102.0 MiB` | `54.0 MiB` | `42.2 / 45.4 / 47.3 tok/s` *(strict SI `Q8_0`: **42.3**)* | `53.4 / 57.4 / 59.8 tok/s` *(strict SI `Q8_0`: **53.5**)* |
| `32,768` | `384.0 MiB` | `204.0 MiB` | `108.0 MiB` | `36.7 / 41.8 / 45.1 tok/s` | `46.4 / 52.9 / 57.1 tok/s` |

&lt;sub&gt;At &lt;code&gt;128,000&lt;/code&gt; tokens (&lt;code&gt;LFM2.5-8B-A1B&lt;/code&gt; architectural max), exact block-32 attention KV sizes are &lt;code&gt;1,500.0 MiB&lt;/code&gt; (&lt;code&gt;FP16&lt;/code&gt;), &lt;code&gt;796.875 MiB&lt;/code&gt; (&lt;code&gt;Q8_0&lt;/code&gt;), and &lt;code&gt;421.875 MiB&lt;/code&gt; (&lt;code&gt;Q4_0&lt;/code&gt;).&lt;/sub&gt;

&lt;/details&gt;

---

## Before / after

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/gif_07_virtual_display_vs_bot.gif&quot; width=&quot;880&quot; alt=&quot;Side-by-side animated comparison: on the left a screen-hijacking phone bot freezes the user screen with tap overlays; on the right NOSIH executes on an offset off-screen VirtualDisplay via 13-method VirtualScreenPort while the user scrolls freely&quot;&gt;
&lt;/p&gt;

Ask a conventional Android agent to inspect three apps and your phone becomes unusable for a minute — flashing screens, interrupting audio, and dropping you straight into the wrong activity. NOSIH pushes the job onto an off-screen virtual display backed by its 13-method `VirtualScreenPort`, mutes background playback, and pings you through a quiet Accessibility overlay capsule only when it finishes or hits a real decision.

| Capability | Typical Cloud Assistant | Screen-Hijacking Agent | **NOSIH (`v2.0.0-nosih`)** |
| :--- | :--- | :--- | :--- |
| **Default data path** | Every prompt uploaded | Screenshots uploaded per step | **`FULLY_OFFLINE`** (loopback `127.0.0.1` only) |
| **While a task runs** | Single-shot intent or refusal | Takes over your main display | **Off-screen `VirtualDisplay`** + background audio mute |
| **Cross-app automation** | Restricted partner plugins | Fragile vision clicks everywhere | **5-rung ladder** + 49 `APP.md` &amp; 29 `SITE.md` playbooks |
| **Long-term memory** | Opaque server profile | Chat scrollback | **SQLite v10 + AES-256-GCM KG** + explain &amp; forget |
| **Learning a new routine** | Wait for vendor update | Re-prompt from scratch | **Teach-by-Demo** &rarr; `RouteReplay` &rarr; `SKILL.md` |
| **Model personalization** | Shared cloud weights | Prompt stuffing | **On-device C++17 LoRA (`.nsl1`)** + atomic rollback |
| **Payments, PINs &amp; OTPs** | Cloud policy | Risk of unintended tap | **Fail-closed guard** + mandatory human takeover |
| **Local scripting &amp; tools** | None | None | **CSP-isolated MiniApps** + Alpine `3.22.7` PRoot sandbox |

---

## Stop at the first rung

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/gif_08_execution_ladder.gif&quot; width=&quot;880&quot; alt=&quot;Animated 5-rung deterministic execution ladder: Rung 1 Native Android APIs (~15 ms), Rung 2 Off-Screen VirtualDisplay + TreeCompressor, Rung 3 Headless WebView CDP Browser, Rung 4 Linux PRoot Sandbox, Rung 5 ML Kit OCR / Vision Fallback&quot;&gt;
&lt;/p&gt;

The cheapest pixel is the one you never render. Before step 1 even fires, NOSIH checks hybrid memory recall and — when `flags.replay` is enabled — matches a previously verified `RouteReplay` sequence. When a goal truly needs fresh execution, it walks a strict **5-rung ladder** and stops at the first rung that holds:

1. **Native Android APIs &amp; intents** — 18 read kinds and 14 write kinds via `AndroidPhoneData` (calendar, alarms, contacts, SMS, device state, Android 14+ Health Connect). Zero pixels, millisecond latency.
2. **Off-screen `VirtualDisplay` + `TreeCompressor`** — launches the app behind the glass at adaptive FPS (`2 → 10 → ~30 fps` in `:app`; `10 → ~30 fps` in `:nosih-engine`) and reads a pruned Accessibility layout tree instead of raw frames.
3. **Headless WebView CDP browser** — drives web tasks over Chrome DevTools Protocol (`cap.web` / `cap.web.cdp`) with isolated-world read scripts (`ReadScript`) that freeze built-ins, block 12 network APIs (`fetch`, `WebSocket`, `XMLHttpRequest`, etc.), and mask password/card inputs to `***`.
4. **Linux PRoot sandbox** — drops data-wrangling, PDF extraction, CSV summaries, and scripts into the bundled Alpine Linux `3.22.7` rootfs (`libproot.so` + `libmikarun.so` with an 18-instruction `aarch64` seccomp-BPF filter and `--net off` default).
5. **ML Kit OCR / vision fallback** — strict last resort for custom canvases, camera bills, or image-only UI, invoking parallel Latin + Chinese OCR in `PhoneOcr` (Latin-only in `:app`'s camera OCR wrapper) or an optional local VLM sidecar.

---

## Silicon, split properly

&lt;table&gt;
  &lt;tr&gt;
    &lt;td width=&quot;50%&quot; valign=&quot;top&quot;&gt;
      &lt;img src=&quot;assets/img_02_silicon_die_floorplan.jpg&quot; width=&quot;430&quot; alt=&quot;Architectural obsidian macro visualization of a mobile SoC die divided into NPU prefill, GPU decode with on-chip GMEM, and Big-Core control regions&quot;&gt;&lt;br&gt;
      &lt;sub&gt;&lt;strong&gt;Disaggregated silicon roles&lt;/strong&gt; — Prefill targets Hexagon HTP / NeuroPilot NPU; autoregressive decode rides Adreno GPU + LPDDR5X with &lt;code&gt;Q8_0&lt;/code&gt; KV residency; control, scheduling, and LoRA fallback run on pinned Big-Core CPU threads (&lt;code&gt;--cpu-mask 0xFC&lt;/code&gt; on &lt;code&gt;SM8975&lt;/code&gt;).&lt;/sub&gt;
    &lt;/td&gt;
    &lt;td width=&quot;50%&quot; valign=&quot;top&quot;&gt;
      &lt;img src=&quot;assets/img_03_moe_neural_pathways.jpg&quot; width=&quot;430&quot; alt=&quot;Dark obsidian and glowing cyan visualization of sparse Mixture-of-Experts neural pathways activating a selective subset of routed channels&quot;&gt;&lt;br&gt;
      &lt;sub&gt;&lt;strong&gt;81.9% sparse per token&lt;/strong&gt; — &lt;code&gt;LFM2.5-8B-A1B&lt;/code&gt; holds &lt;code&gt;8.3B&lt;/code&gt; parameters across 32 experts per MoE block, activating only the top 4 experts (&lt;code&gt;1.5B&lt;/code&gt; active, &lt;code&gt;18.1%&lt;/code&gt; density) alongside 18 gated-convolution LIV layers and 6 GQA layers.&lt;/sub&gt;
    &lt;/td&gt;
  &lt;/tr&gt;
&lt;/table&gt;

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/gif_02_moe_sparse_routing.gif&quot; width=&quot;880&quot; alt=&quot;Animated sparse Mixture-of-Experts gating diagram illustrating selective top-k expert activation for LFM2.5-8B-A1B (full model routes top-4 of 32 experts, 1.5B active of 8.3B total)&quot;&gt;
&lt;/p&gt;

On Android, `GpuKvCacheOptimizer` coordinates KV quantization, Adreno 850 GMEM residency discounts (up to 28% modeled DRAM KV-read reduction when a layer fits inside `18 MB`), speculative draft planning, and nested `PromptPrefixCacheManager` — hashing `"NOSIH_PREFIX_V1"` across system prompt + tool definitions via SHA-256 and emitting `cache_prompt: true`, `id_slot`, `slot_id`, and `n_keep` straight to the loopback `llama.cpp` server.

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;8 specialized local model roles (&lt;code&gt;SpecializedModelRole&lt;/code&gt;) &amp;amp; speculative drafters&lt;/strong&gt;&lt;/summary&gt;

Zero model weights (`.gguf`, `.onnx`, `.safetensors`) are committed to Git. Built-in roles work out of the box; external weights are pushed or downloaded explicitly.

| # | `SpecializedModelRole` | Default Registry Artifact | Registry Size | Built-in | Runtime / Fallbacks |
| --: | :--- | :--- | ---: | :---: | :--- |
| `1` | `MAIN_LLM` | `lfm2.5-8b-a1b-q4_k_m.gguf` | `4,812 MB`* | No | Loopback `llama.cpp` · fallbacks: `qwen2.5-1.5b-instruct`, `gemma-3-1b-it`, `tiny_gemma3_bootstrap` |
| `2` | `VISION_VLM` | `lfm2.5-vl-1.6b-q4_k_m.gguf` | `1,150 MB` | No | Local VLM sidecar · fallbacks: `qwen2.5-vl-3b`, `moondream2` |
| `3` | `OCR_ENGINE` | `mlkit-ocr-latin-chinese` | `45 MB` | **Yes** | ML Kit reflective OCR (`Latin` in camera engine; `Latin+Chinese` in `PhoneOcr`) |
| `4` | `SPEECH_TO_TEXT` | `sherpa-onnx-sensevoice-int8` | `230 MB` | No | `libsherpa-onnx-jni.so` (`arm64-v8a`) · fallbacks: `whisper-tiny`, `dolphin-small` |
| `5` | `TEXT_TO_SPEECH` | `android-local-neural-tts` | `35 MB` | **Yes** | Android local TTS · fallback: `sherpa-onnx-vits-tts` |
| `6` | `EMBEDDING` | `nosih-local-embedder-128d` | `2 MB` | **Yes** | Deterministic 128-dim FNV-1a signed feature hashing (`LocalEmbedder`) |
| `7` | `CLASSIFIER` | `nosih-triage-intent-classifier` | `4 MB` | **Yes** | On-device message urgency &amp; intent triage |
| `8` | `LORA_ADAPTER` | `nosih_lora_latest.nsl1` | `16 MB` | No | Native C++17 `.nsl1` (`history/` keeps last 10 snapshots) · fallback: `base-no-adapter` |

&lt;sub&gt;*&lt;code&gt;ModelRegistryManager.FLAGSHIP_LLM&lt;/code&gt; still displays legacy &lt;code&gt;4.7 GB&lt;/code&gt; (&lt;code&gt;4,812 MB&lt;/code&gt;) and &lt;code&gt;GpuKvCacheOptimizer.kt:95&lt;/code&gt; uses &lt;code&gt;920.0 MB/tok&lt;/code&gt;, whereas &lt;code&gt;nosih_soc_profiles.json&lt;/code&gt; specifies &lt;code&gt;5.16 GB&lt;/code&gt; / &lt;code&gt;1,085 MB/tok&lt;/code&gt; for &lt;code&gt;Q4_K_M&lt;/code&gt; and &lt;code&gt;4.84 GB&lt;/code&gt; / &lt;code&gt;1,021 MB/tok&lt;/code&gt; for &lt;code&gt;Q4_0&lt;/code&gt;. Registered speculative drafters: &lt;code&gt;DRAFT_SPECULATIVE_DSPARK&lt;/code&gt; (&lt;code&gt;191 MB&lt;/code&gt; &lt;code&gt;Q4_K_M&lt;/code&gt;; &lt;code&gt;327.7M&lt;/code&gt; in docs, coded as &lt;code&gt;0.25B&lt;/code&gt; in Kotlin), &lt;code&gt;DRAFT_SPECULATIVE&lt;/code&gt; (&lt;code&gt;LFM2-350M&lt;/code&gt;, currently returned by &lt;code&gt;draftSpeculativeProfile()&lt;/code&gt; for non-Gemma models), and &lt;code&gt;DRAFT_SPECULATIVE_GEMMA&lt;/code&gt; (&lt;code&gt;Gemma-3-270M&lt;/code&gt;).&lt;/sub&gt;

&lt;/details&gt;

---

## Runs in the back

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/img_06_virtual_display_glass.jpg&quot; width=&quot;880&quot; alt=&quot;Minimalist obsidian translucent layered glass plane floating behind a matte-black smartphone representing an isolated off-screen Android VirtualDisplay&quot;&gt;
&lt;/p&gt;

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/gif_09_agent_state_machine.gif&quot; width=&quot;880&quot; alt=&quot;Animated persistent task coordinator state machine showing transitions between queued, running, waiting for confirmation or human takeover, paused, completed, and crash recovery checkpoints&quot;&gt;
&lt;/p&gt;

A lightweight conversational `FrontDesk` (6 `DeskTaskPhase` states, 6 meta-tools, 30-second dispatch deduplication, and hollow-promise guard `NOT_STARTED_NOTE`) keeps chat responsive while background `AgentLoop` workers execute multi-step plans. Tasks checkpoint cleanly across process death (`NosihTaskRecoveryWorker`), guard against accidental foreground launches (`ScreenSpillGuard` / `ScreenSpill`), silence noisy background apps (`:app`'s reference-counted `STREAM_MUSIC` `AppMuter` and `:nosih-engine`'s crash-recovered per-`package@user` AppOps `PLAY_AUDIO` `AppMuter`), and activate `NosihPocketGuard` — fusing proximity (`< 3.5 cm`), accelerometer orientation, and ambient light (`≤ 25 lux`) with hysteresis debounce (`450 ms` enter / `250 ms` exit) to absorb stray pocket touches and lock the screen via `GLOBAL_ACTION_LOCK_SCREEN` `1.2 s` after an unattended task finishes.

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;6 built-in workflows, 12 app skills &amp;amp; all 49 bundled &lt;code&gt;APP.md&lt;/code&gt; playbooks&lt;/strong&gt;&lt;/summary&gt;

**6 built-in `MultiStepTaskEngine` workflows (`com.nosih.agent`):**
1. `Message Intelligence Workflow`
2. `Autonomous Research Report Workflow`
3. `Personal Project & Commitment Tracker`
4. `Morning Intelligence Briefing`
5. `Privacy & Memory Hygiene Audit`
6. `Commute & Schedule Check`

**12 built-in `:app` `AppSkillRegistry` entries (3 safety tiers):**
- **`SAFE_AUTOMATE`:** `skill_maps`, `skill_chrome`, `skill_clock`, `skill_youtube`, `skill_keep`
- **`CONFIRM_BEFORE_SEND`:** `skill_whatsapp`, `skill_gmail`, `skill_calendar`, `skill_settings`
- **`USER_TAKEOVER_ONLY`:** `skill_food_delivery` (`in.swiggy.android`), `skill_ride_hailing` (`com.ubercab`), `skill_upi_guard` (`com.google.android.apps.nbu.paisa.user`)

**49 bundled `APP.md` playbooks (`nosih-core/src/main/resources/knowledge/apps/`, 51 files incl. 2 extra refs):**
- **Messaging &amp; Email (8):** `discord`, `gmail`, `qq`, `qqmail`, `slack`, `telegram`, `wechat` (+`send-moments.md`), `whatsapp`
- **Social, Community &amp; Q&amp;A (9):** `baijiahao`, `instagram`, `jike`, `reddit`, `weibo`, `x`, `xiaoheihe`, `xiaohongshu`, `zhihu`
- **E-Commerce &amp; Marketplaces (6):** `alibaba-1688`, `amazon`, `jd`, `pinduoduo`, `taobao`, `xianyu`
- **Food Delivery &amp; Local Services (4):** `dianping`, `meituan`, `meituan-waimai`, `uber-eats`
- **Transport &amp; Navigation (2):** `google-maps`, `uber`
- **Payments &amp; Finance (1):** `alipay`
- **Video &amp; Streaming (6):** `bilibili`, `douyin`, `kuaishou`, `netflix`, `tiktok`, `youtube`
- **Music, Audio, News &amp; Knowledge (4):** `dedao`, `qqmusic`, `spotify`, `toutiao`
- **Productivity, Dev, AI &amp; Career (6):** `boss-zhipin` (+`job-application.md`), `chatgpt`, `feishu`, `github`, `google-calendar`, `linkedin`
- **Search, Browsers &amp; System (3):** `android-settings`, `baidu`, `chrome`

Plus **29 `SITE.md` domain playbooks** (34 files, covering `amazon.com`, `calendar.google.com`, `github.com`, `instagram.com`, `mail.google.com`, `maps.google.com`, `telegram.org`, `whatsapp.com`, `youtube.com`, `12306.cn`, `ctrip.com`, `jd.com`, `taobao.com`, `zhihu.com`, and 15 others) and **8 bundled skills** (`app-functions`, `configure-mika`, `content-transcribe`, `documents`, `info-research`, `messaging`, `miniapp-authoring`, `skill-authoring`).

&lt;/details&gt;

---

## Memory you can interrogate

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/img_04_synaptic_memory_web.jpg&quot; width=&quot;880&quot; alt=&quot;Glowing obsidian synaptic knowledge graph network with interconnected cyan and amber neural nodes representing an encrypted personal memory web&quot;&gt;
&lt;/p&gt;

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/gif_10_knowledge_graph_6d.gif&quot; width=&quot;880&quot; alt=&quot;Animated 6-kind Personal Knowledge Graph traversing ME, TODO, PERSON, APP_TIP, PLACE, and HABIT nodes via 2-hop BFS with hybrid Reciprocal Rank Fusion and Ebbinghaus memory decay&quot;&gt;
&lt;/p&gt;

Every durable fact lives in SQLite **`chat.db` v10** (18 regular tables + 2 FTS4 virtual tables `memories_fts` and `messages_fts`, 9 explicit indexes, 6 sync triggers), with sensitive `kg_nodes.summary` and `user_profile.encrypted_value` fields sealed by `AndroidKeyStore` AES-256-GCM. Conceptually the graph tracks six dimensions — *Episodic, Semantic, Temporal, Preference, Task, Relationship* — implemented in code via **6 `MemoryKind` types** (`ME`, `PERSON`, `PLACE`, `HABIT`, `TODO`, `APP_TIP`), **8 `KgNodeType` entities** (`PERSON`, `PLACE`, `PROJECT`, `COMMITMENT`, `PREFERENCE`, `EVENT`, `APP`, `TOPIC`), and **4 `MemoryTier` buckets** (`EPISODIC`, `SEMANTIC`, `TEMPORAL`, `PREFERENCE`).

Ask why NOSIH knew something — including direct explainability triggers in Tanglish (`"enda memory use"`) and Hinglish (`"kaunsi memory use"`) — and `LocalMultiModelOrchestrator` returns the contributing records, scores, and a per-node Forget control in the `KG` tab.

**Implementation detail worth knowing upfront:** In `:app`, `LocalEmbedder` (`128`-dim, `512` B/vector little-endian `float32` BLOB) is zero-network, deterministic **32-bit FNV-1a signed feature hashing** over word unigrams, padded character 3-grams, and word bigrams — not a neural transformer encoder. Lexical recall in `MemoryRanker` scores OR-ed FTS4 prefix hits by term-hit count (whereas `:nosih-core`'s separate `MemoryIndex` implements true BM25 with $k_1 = 1.2, b = 0.75$).

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;Exact Hybrid RRF fusion, Ebbinghaus decay math &amp;amp; PII scrubbing rules&lt;/strong&gt;&lt;/summary&gt;

**Hybrid Reciprocal Rank Fusion (`HybridMemoryRetriever.kt`, `RRF_K = 60.0`):**
Candidates are strictly filtered to `Confidence.SURE && MemorySecrets.isSafeForTraining(mem.text)`. For 0-based lexical rank $i_{\text{fts}}$, vector rank $i_{\text{vec}}$, weighted cosine $s_{\text{vec}}$, and 2-hop graph edge evidence $E(m)$ (`maxSeeds = 5`, up to `64` edges/hop, `MAX_BFS_FRONTIER_PER_HOP = 128`):

$$\text{score}(m) = \frac{1.0}{60.0 + i_{\text{fts}} + 1.0} + \frac{0.85}{60.0 + i_{\text{vec}} + 1.0} + 0.01 \cdot \operatorname{clamp}(s_{\text{vec}}, -1, 1) + \min\!\left(0.08,\ \sum_{e \in E(m)} 0.015 \cdot w_e \cdot h_e\right)$$

where $h_e = 1.0$ for hop $\le 1$ and $1.0 / \text{hop}$ otherwise.

**Ebbinghaus-inspired strength decay (`SqliteKnowledgeGraphStore.applyDecay`, default $t_{1/2} = 30.0\text{ days}$):**
Exempts `KgNodeType.PREFERENCE` nodes and memories recalled within the past `7.0` days; writes back only when strength drops by more than `0.02`:

$$\text{factor} = \operatorname{clamp}\!\left(e^{-0.693147 \cdot (\text{ageDays} / t_{1/2})},\ 0.2,\ 1.0\right), \qquad s_{\text{next}} = \max(s \cdot \text{factor},\ 0.15)$$

**Three-layer secret &amp; PII scrubber (`SensitiveFilter` + `MemorySecrets` + `LearnPrivacySanitizer`):**
Blocks Indian Aadhaar (12 digits starting `2–9`), Indian PAN (`[A-Z]{5}\d{4}[A-Z]`), Indian UPI VPAs (`@okaxis`, `@ybl`, `@upi`, `@ibl`, `@axl`, `@okhdfcbank`, `@okicici`, `@oksbi`, `@paytm`), Indian IFSC codes, Korean RRNs (date-validated), Chinese 18-digit resident IDs (ISO 7064 MOD 11-2 check digit), Luhn-valid payment cards (13–19 digits), PEM private keys, JWTs (`eyJ...`), Bearer tokens, raw API keys (`sk-`, `sk_live_`, `ghp_`/`gho_`, `xox[baprs]-`, `AIza`, `AKIA`), and multilingual secret-keyword pairs (`otp`, `pin`, `upi pin`, `mpin`, `cvc`, `cvv`, passwords).

&lt;/details&gt;

---

## Teach once, replay offline

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/img_10_teach_replay_circuit.jpg&quot; width=&quot;880&quot; alt=&quot;Glowing fingertip-like neural pulse tracing onto dark silicon copper circuit rails representing Teach-by-Demonstration compiled into deterministic replay&quot;&gt;
&lt;/p&gt;

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/gif_11_four_layer_learning.gif&quot; width=&quot;880&quot; alt=&quot;Animated four-layer learning architecture flowing from conversational memory to deterministic RouteReplay, crystallized SKILL.md procedures, and optional overnight LoRA weight adaptation&quot;&gt;
&lt;/p&gt;

Personalization is layered so inspectable behavior stays cleanly separate from model weights (you can disable `loraExportEnabled` or wipe `agent_trajectories.jsonl` without losing a single memory or skill):

- **Teach-by-Demonstration (`NosihTeachRuntime` + `Teach.kt`)** — runs an 8-phase state machine (`Idle → Ready → Recording → Paused → Reviewing → Drafting → Interrupted → Saved`) strictly on the main display (`MAX_STEPS = 24`), drops events from blocked packages, wipes every field on `password == true` (`sensitiveOmitted = true`), and never writes raw typed text into `:nosih-core`'s `TeachStep` (non-secret inputs are held transiently in RAM up to 80 chars solely to extract `{0}`, `{1}` route slots).
- **Deterministic `RouteReplay`** — replays saved routes (up to 60 steps / 64 KiB, `MIN_SIMILARITY = 0.3`, `NEAR = 150.0` px anchor matching) before invoking step 1 of the model loop. Automatically disables brittle routes after **2** consecutive non-blocked misses or **5** consecutive environment-blocked divergences on the same step, handing back a fresh screen read (`replay_handback`) so the agent finishes gracefully.
- **Skill crystallization &amp; quarantine** — `SkillCrystallizationBridge` promotes successful trajectories into inspectable `SKILL.md` files (with revision rollback) under `filesDir/nosih/learn/skills/{active,pending,revisions}/`. `:nosih-core`'s `SkillFollow` credits or blames a skill only when `followed.size == 1` and a matching action ran *after* `skill_read`. `SkillOutcomes` retains the last 5 reviewed runs (ignoring transient network/guard failures): `trial → active` on the first `verified`, and `suspended` on `verifier_rejected` or **2 bad outcomes in the last 3 reviewed runs**. Once quarantined, the agent solves the next request natively and drafts a fresh replacement `pending` revision rather than blindly re-running stale steps.

&lt;sub&gt;Note: &lt;code&gt;TeachPublish.toPending()&lt;/code&gt; in &lt;code&gt;:nosih-core&lt;/code&gt; parks new drafts as &lt;code&gt;pending&lt;/code&gt;; &lt;code&gt;NosihTeachRuntime.stopAndCompileRoute()&lt;/code&gt; in &lt;code&gt;:app&lt;/code&gt; defaults &lt;code&gt;autoApproveSkill = true&lt;/code&gt;, promoting demonstrated drafts directly into &lt;code&gt;NosihPersonalSkillStore&lt;/code&gt; as &lt;code&gt;active&lt;/code&gt;.&lt;/sub&gt;

---

## While you sleep

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/img_05_sleep_consolidation_cortex.jpg&quot; width=&quot;880&quot; alt=&quot;Nocturnal obsidian neuroscience illustration of sleep-stage synaptic consolidation waves passing quietly through a crystalline neural cortex&quot;&gt;
&lt;/p&gt;

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/gif_05_night_evolution_lora.gif&quot; width=&quot;880&quot; alt=&quot;Animated Night Evolution on-device C++17 LoRA training loop gated by CHARGING, IDLE, thermal cap, and PII/OTP scrubbing, updating low-rank matrices A and B via Adam over frozen base W0, passing holdout eval, atomically promoting persona NSL1 adapters with 1-tap rollback to v0 base&quot;&gt;
&lt;/p&gt;

During overnight charging windows (`22:00–06:00` default), `NightEvolutionWorker` wakes `NightEvolutionEngine`, passes every policy and thermal gate, packs up to `24` scrubbed memory samples (plus up to `40` daytime trajectory samples), freezes the base transformer weights, and adapts injected low-rank LoRA pairs directly inside `libnosih_finetuner_jni.so` (39 C++17 translation units, zero external runtime dependencies, `ops::Adam` optimizer with coupled L2 decay — numerically equivalent to `AdamW` at the default `weightDecay = 0.0f`):

$$y = xW + b + \sum_i \frac{\alpha_i}{r_i}\bigl((x_{\text{drop}} A_i) B_i\bigr)$$

Native weights load from **SafeTensors** or **`MFTQ8`** inside `:mft-sdk` (single-threaded C++17 with pure-C++ Qwen/Gemma/GPT-2 BPE tokenization; `GGUF` inference lives in Kotlin's loopback `127.0.0.1` `llama.cpp` client). Trained adapters export into the binary **`NSL1`** format using magic header `"NSL1"`, tensor count/rank/shape/`numel` matching, `kFloat32` checks, per-element `std::isfinite()`, trailing-byte EOF verification, and atomic `.tmp` rename — keeping the last `10` snapshots in `history/` for one-tap rollback (`max_abs_diff = 0.0` verified reload; Kotlin `NightLoraTrainer.sha256File()` logs SHA-256 alongside snapshot metadata).

**Two-persona divergence demo (`PersonalizedStyleComparisonEngine`):** Trains two isolated adapters — `persona_a_concise.nsl1` (`en-IN` concise executive bullets, seed `101`) and `persona_b_tanglish.nsl1` (`ta-EN` warm Tanglish conversational, seed `202`) — on 8 Q&amp;A pairs each, reporting real computed training loss, perplexity, cross-persona holdout loss, byte size, and SHA-256 digests (via native C++17 or a deterministic 256-vocab SGD fallback). *Transparency note:* `generatedReply` in Demo #10 is currently rendered by the deterministic keyword template `synthesizePersonaReply()`, not autoregressively decoded from the trained LoRA weights.

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;8 Night Intelligence tasks, 8 adaptive scheduling controls &amp;amp; &lt;code&gt;LearningHistorySummary&lt;/code&gt;&lt;/strong&gt;&lt;/summary&gt;

**Pipeline stages mapped to the 8 Night Intelligence tasks (`NightEvolutionEngine.kt`, 733 LOC):**
- *Stage 0 (Gate)* — `NightSchedulePolicy.evaluateGate(...)` + `ComputeTier.THERMAL_GUARD` check (`ALLOWED`, `PAUSED_BY_USER_POLICY`, `PAUSED_THERMAL_POLICY`, `PAUSED_STORAGE_BUDGET`, `DEFERRED_NOT_CHARGING`, `DEFERRED_DEVICE_ACTIVE`, `DEFERRED_OUTSIDE_WINDOW`). Accepts `isCharging || isBypassCharging`.
- **1.** Memory consolidation &amp; deduplication (`Stage 1`: `deduplicateAndScrubMemories`, keeps `SURE` + newest).
- **2.** Encrypted PKG update (`Stage 2`: `kgStore.ingestMemory` — regex triple extraction + AES-256-GCM summary + 128-dim vector sync).
- **3.** Ebbinghaus decay &amp; FTS4 optimization (`Stage 3`: `kgStore.applyDecay` + `memories_fts` `'optimize'`).
- **4.** PII/OTP-scrubbed dataset construction (`Stage 4a`: `NightDatasetBuilder.buildSamples(maxSamples = 24)` + capped daytime trajectories).
- **5.** Native C++17 LoRA fine-tuning (`Stage 4b`: `NightLoraTrainer.runOvernightLora` w/ PII re-check, base selection, frozen-base LoRA load, thermal/energy-capped stepping).
- **6.** Holdout loss &amp; `Recall@5` evaluation (`Stage 4c / Stage 5`: regression gate + `EvolutionEvaluator.evaluate` + `ConsolidationDiff` + `evolution_runs` row).
- **7.** Safe atomic `.nsl1` promotion with rollback (`Stage 4d`: `onAdapterPromoted` or rollback to prior snapshot).
- **8.** Eligible long-running task continuation (`Stage 5b`: `onContinueEligibleTasks(wifiAllowed)` bounded by live temp and remaining energy budget).

**8 adaptive scheduling controls (`NightSchedulePolicy.kt`, `nosih_night_schedule_policy`):**
1. `NightTriggerCondition.CHARGE_ONLY`
2. `NightTriggerCondition.CHARGE_AND_IDLE` *(default)*
3. `windowStartHour..windowEndHour` (`22..6` default, midnight wrap-around aware, `start == end` = 24h)
4. `wifiOnlyWebRetrieval` (`true` default)
5. `maxEnergyBudgetMah` (`120 mAh` default, range `10..2000`)
6. `maxTempCelsius` (`39.0°C` default, range `30.0..45.0°C`)
7. `maxStorageAllocationMb` (`256 MB` default, range `16..4096`, excludes `models/`)
8. `pauseAllLearning` (`false` default)

&lt;sub&gt;Battery floor checks live in &lt;code&gt;AdaptiveComputeOrchestrator&lt;/code&gt; (&lt;code&gt;30%&lt;/code&gt; charging, &lt;code&gt;20%&lt;/code&gt; manual demo, &lt;code&gt;10%&lt;/code&gt; critical inference) and &lt;code&gt;NightEvolutionWorker&lt;/code&gt; (24h periodic / 2h flex, &lt;code&gt;MAX_RETRY_ATTEMPTS = 3&lt;/code&gt;, WorkManager charging + idle + battery/storage-not-low constraints). &lt;code&gt;LearningHistorySummary&lt;/code&gt; records 27 fields per user history (&lt;code&gt;totalRuns&lt;/code&gt;, &lt;code&gt;completedRuns&lt;/code&gt;, &lt;code&gt;pausedSessionsCount&lt;/code&gt;, &lt;code&gt;totalMemoriesConsolidated&lt;/code&gt;, &lt;code&gt;totalKgNodesUpserted&lt;/code&gt;, &lt;code&gt;totalKgEdgesUpserted&lt;/code&gt;, &lt;code&gt;totalNodesDecayed&lt;/code&gt;, &lt;code&gt;modelsPersonalizedCount&lt;/code&gt;, &lt;code&gt;totalLoraSteps&lt;/code&gt;, &lt;code&gt;installedAdapterVersion&lt;/code&gt;, &lt;code&gt;activeCheckpointPath&lt;/code&gt;, &lt;code&gt;lastRunStatus&lt;/code&gt;, &lt;code&gt;lastRunTimestampMs&lt;/code&gt;, &lt;code&gt;lastHoldoutOutcome&lt;/code&gt;, &lt;code&gt;holdoutImprovedCount&lt;/code&gt;, &lt;code&gt;rollbackCount&lt;/code&gt;, &lt;code&gt;averageRecallAt5&lt;/code&gt;, &lt;code&gt;peakTempCelsius&lt;/code&gt;, &lt;code&gt;totalEstimatedEnergyMah&lt;/code&gt;, &lt;code&gt;lastComputeTier&lt;/code&gt;, &lt;code&gt;activePolicy&lt;/code&gt;, &lt;code&gt;recentRuns&lt;/code&gt;, &lt;code&gt;pausedReasons&lt;/code&gt;, &lt;code&gt;latestValLossDelta&lt;/code&gt;, &lt;code&gt;averageValLossDelta&lt;/code&gt;, &lt;code&gt;totalComputeMs&lt;/code&gt;, &lt;code&gt;totalTasksContinued&lt;/code&gt;).&lt;/sub&gt;

&lt;/details&gt;

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;All 20/20 verified JNI exports (&lt;code&gt;NosihFineTuner.java:538–605&lt;/code&gt; &amp;harr; &lt;code&gt;nosih_finetuner_jni.cpp&lt;/code&gt;)&lt;/strong&gt;&lt;/summary&gt;

Enforced for exact set equality by both `nosih-audit` Gate 10 and `nosih-iqoo16-bench verify` Check 4 (and exercised by 5 instrumented smoke tests in `NosihFineTunerDeviceSmokeTest.java`):

| # | Native Method (`com.nosih.mft.NosihFineTuner`) | Return | Role |
| --: | :--- | :--- | :--- |
| `1` | `nativeBuildInfo()` | `String` | Version, compiler, ISA &amp; capability descriptor JSON |
| `2` | `nativeSelfTest(workingDir)` | `double[]` | In-process native sanity &amp; round-trip self-test |
| `3` | `nativeCreate(modelDir, loadWeights)` | `long` | Construct native model/session handle from SafeTensors / `MFTQ8` |
| `4` | `nativeInitLora(handle, rank, alpha, dropout, seed, targetModules)` | `void` | Freeze base weights and inject low-rank `A`/`B` adapter pairs |
| `5` | `nativeCreateTrainer(handle, learningRate, weightDecay, maxGradNorm, ignoreIndex)` | `void` | Initialize `ops::Adam` trainer with gradient-norm clipping |
| `6` | `nativeConfigurePowerMonitor(handle, checkIntervalSteps, batteryThreshold, tempThreshold, freqHigh, freqLow)` | `void` | Set native battery &amp; thermal pacing thresholds |
| `7` | `nativeSuggestThrottleSleepMs(handle, globalStep, computeTimeMs, batteryPercent, cpuTempC)` | `int` | Compute cooldown sleep interval (ms) between LoRA steps |
| `8` | `nativeExportTrainableCheckpoint(handle, outputPath)` | `int` | Export trainable LoRA tensors atomically (`.tmp` &rarr; rename `.nsl1`) |
| `9` | `nativeLoadTrainableCheckpoint(handle, inputPath)` | `int` | Validate magic/shape/dtype/`isfinite`/EOF and restore `.nsl1` |
| `10` | `nativeEvaluateLoss(handle, inputIds, attentionMask, labels, batchSize, sequenceLength, ignoreIndex)` | `float` | Run forward-only held-out cross-entropy validation loss |
| `11` | `nativeGenerateTokens(handle, promptIds, maxNewTokens, eosTokenId, temperature, repetitionPenalty)` | `double[]` | Native greedy / sampled token generation from active model |
| `12` | `nativeLoadTokenizer(handle, modelDir)` | `boolean` | Load pure-C++ Qwen / Gemma / GPT-2 BPE tokenizer vocabulary |
| `13` | `nativeTokenize(handle, text)` | `int[]` | Encode UTF-8 string into model token IDs |
| `14` | `nativeDetokenize(handle, tokenIds)` | `String` | Decode token ID sequence back to UTF-8 text |
| `15` | `nativeTrainStep(handle, inputIds, attentionMask, labels, batchSize, sequenceLength)` | `double[]` | Execute forward, backward, grad clip, and `ops::Adam` update |
| `16` | `nativeTrainableTensorCount(handle)` | `int` | Return count of active trainable LoRA tensors |
| `17` | `nativeClose(handle)` | `void` | Destroy native session and release heap buffers |
| `18` | `nativeProbeNativeCpuFeatures()` | `String` | Inspect host/SoC SIMD ISA extensions (NEON/dot/i8mm/FP16/AVX2) |
| `19` | `nativePinCurrentThreadToBigCores(coreIds)` | `boolean` | Apply CPU affinity mask (`sched_setaffinity`) for prime/big cores |
| `20` | `nativeRunSimdGemmMicrobench(dim, iterations, useQ8Quantized)` | `String` | Run `FP32` or `Q8_0` SIMD GEMV/GEMM kernel timing microbenchmark |

&lt;/details&gt;

---

## Cool enough for all night

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/img_09_thermal_vapor_chamber.jpg&quot; width=&quot;880&quot; alt=&quot;Dark obsidian cross-section visualization of a smartphone vapor chamber cooling plate glowing with subtle ice-cyan dissipation channels and amber core heat gradient&quot;&gt;
&lt;/p&gt;

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/gif_06_adpf_thermal_soak.gif&quot; width=&quot;880&quot; alt=&quot;Animated 12-hour calibrated thermal soak envelope comparing NOSIH with Bypass Charging, ADPF 16 ms governor, and 8.5K VC Ice Dome staying smoothly below the 40.5°C soft throttle line against an unthrottled charging curve hitting thermal cutoff&quot;&gt;
&lt;/p&gt;

Fast bursts win benchmarks; thermal stability wins an actual night on your nightstand. `AdpfThermalPerformanceBridge` (`com.nosih.taskengine`, 966 LOC) reads Android dynamic performance headroom, scales context down smoothly (`16,384 → 12,288 → 4,096` tokens on soft throttle or `< 4,096 MB` free RAM), detects **Bypass Charging** across three OEM sysfs nodes (`battery/bypass_charging`, `battery/direct_charging_bypass`, `cms/bypass_charging`) or `NOT_CHARGING` / low-current `FULL` states (`|I| ≤ 150 mA`) for a `+1.5°C` soft thermal bonus, and steps `AdaptiveComputeOrchestrator` cleanly down four tiers instead of riding a thermal cliff.

For continuous multi-hour endurance testing, `nosih-iqoo16-bench soak` streams JSONL telemetry in **17,224 bytes of fixed accumulator memory** (Welford online mean/stddev + 64-bin stack histograms) across both live ADB polling and a seeded counterfactual twin simulation (`xorshift64*`, 4-node lumped RC ODE covering `die`, `vc`, `skin`, and `batt`).

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;4 &lt;code&gt;ComputeTier&lt;/code&gt; policies &amp;amp; reproduced 4h / 12h &lt;code&gt;soak.rs --dry-run&lt;/code&gt; results&lt;/strong&gt;&lt;/summary&gt;

**4 adaptive `ComputeTier` levels (`AdaptiveComputeOrchestrator.kt`, 927 LOC):**

| `ComputeTier` | LoRA Rank | Steps | Seq Len | Execution Target | Threads (`SM8975` / other) |
| :--- | --: | --: | --: | :--- | :--- |
| **`TURBO_NIGHT`** | `8` | `24` | `128` | `QNN-NPU / Vulkan` | `6` / `clamp(cores / 2, 2, 4)` |
| **`BALANCED_NIGHT`** | `4` | `12` | `96` | `CPU-NEON-Throttled` | `4` *(with bypass)* / `2` |
| **`ECO_CONSOLIDATION`** | `0` | `0` | `64` | KG consolidation only | `2` |
| **`THERMAL_GUARD`** | `0` | `0` | `0` | Suspended (cooldown) | `1` |

**Reproduced deterministic 4-node RC ODE `--dry-run` (`soak.rs`, `mode=matrix` rotating `NPU → GPU → CPU → Auto` every 30 min, `interval_ms=5000`, `ctx=16384`, `Q8_0`, `soft=41.0°C`, `hard=45.0°C`, `8,400 mAh / 32.42 Wh`, `25°C` ambient):**

| Duration (Samples) | Bypass Charging | Mean Decode | Peak Skin | Peak Die | Mean Throttle | Avg SoC Power | Drain Rate | Cutoffs |
| :--- | :---: | ---: | ---: | ---: | ---: | ---: | ---: | --: |
| `4 h` (`2,880`) | **ON** | `51.90 tok/s` | `41.34°C` | `85.30°C` | `1.11%` | `6.59 W` | `0.08 %/hr` | `0` |
| `4 h` (`2,880`) | OFF | `50.17 tok/s` | `42.40°C` | `80.18°C` | `8.68%` | `6.01 W` | `24.61 %/hr` | `0` |
| `12 h` (`8,640`) | **ON** | `51.90 tok/s` | `41.34°C` | `85.30°C` | `1.11%` | `6.59 W` | `0.08 %/hr` | `0` |
| `12 h` (`8,640`) | OFF | `50.16 tok/s` | `42.41°C` | `80.20°C` | `8.69%` | `6.01 W` | `24.60 %/hr` | `0` |

&lt;sub&gt;Peak die temperature is ~5.1°C higher with Bypass ON because removing &lt;code&gt;1.95 W + 0.08·P&lt;sub&gt;soc&lt;/sub&gt;&lt;/code&gt; of battery self-heating delays skin-temperature throttling, letting the SoC sustain &lt;code&gt;6.59 W&lt;/code&gt; instead of &lt;code&gt;6.01 W&lt;/code&gt;. Note: &lt;code&gt;gif_06&lt;/code&gt; above visualizes the softer JSON profile bounds (&lt;code&gt;40.5°C / 43.5°C&lt;/code&gt;) against an unthrottled charging baseline; the table reflects the exact default CLI &lt;code&gt;soak.rs&lt;/code&gt; flags (&lt;code&gt;41.0°C / 45.0°C&lt;/code&gt;).&lt;/sub&gt;

&lt;/details&gt;

---

## Voice, calls, presence & mini-apps

&lt;table&gt;
  &lt;tr&gt;
    &lt;td width=&quot;50%&quot; valign=&quot;top&quot;&gt;
      &lt;img src=&quot;assets/img_08_voice_acoustic_cortex.jpg&quot; width=&quot;430&quot; alt=&quot;Dark obsidian acoustic waveforms curving into a glowing crystalline microphone transducer and neural cortex array&quot;&gt;&lt;br&gt;
      &lt;strong&gt;Offline voice, calls &amp;amp; senior mode&lt;/strong&gt;&lt;br&gt;
      &lt;sub&gt;Bundles &lt;code&gt;sherpa-onnx-2.0.3-static.aar&lt;/code&gt; (&lt;code&gt;arm64-v8a&lt;/code&gt;) with NNAPI acceleration for CTC models (&lt;code&gt;sense_voice&lt;/code&gt;, &lt;code&gt;dolphin&lt;/code&gt;), CPU fallback for &lt;code&gt;whisper&lt;/code&gt;, and automatic LLM-aware thread throttling (capped to &amp;le;2 threads while a local LLM is resident). &lt;code&gt;NosihInCallService&lt;/code&gt; attaches as a non-UI Telecom companion while your native dialer keeps UI &amp;amp; ringtone. &lt;code&gt;VoiceAccessibilityBridge&lt;/code&gt; auto-detects 9 locales (&lt;code&gt;en-IN&lt;/code&gt;, &lt;code&gt;ta-IN&lt;/code&gt;, &lt;code&gt;hi-IN&lt;/code&gt;, &lt;code&gt;te-IN&lt;/code&gt;, &lt;code&gt;kn-IN&lt;/code&gt;, &lt;code&gt;ko-KR&lt;/code&gt;, &lt;code&gt;zh-CN&lt;/code&gt;, &lt;code&gt;ja-JP&lt;/code&gt;, &lt;code&gt;es-ES&lt;/code&gt;); toggling &lt;code&gt;setSeniorAccessibleMode(true)&lt;/code&gt; slows TTS to &lt;code&gt;0.86&amp;times;&lt;/code&gt;, requests short numbered jargon-free steps, and trims verbose completion suffixes.&lt;/sub&gt;
    &lt;/td&gt;
    &lt;td width=&quot;50%&quot; valign=&quot;top&quot;&gt;
      &lt;img src=&quot;assets/img_11_health_rhythm_biochip.jpg&quot; width=&quot;430&quot; alt=&quot;Obsidian biometric sensor wafer etched with delicate amber heartbeat pulse traces and cyan circadian rings&quot;&gt;&lt;br&gt;
      &lt;strong&gt;7 sensor domains &amp;amp; Health Connect&lt;/strong&gt;&lt;br&gt;
      &lt;sub&gt;&lt;code&gt;SensorIntelligenceEngine&lt;/code&gt; enforces explicit per-sensor consent: &lt;code&gt;MICROPHONE&lt;/code&gt;, &lt;code&gt;CAMERA&lt;/code&gt;, and &lt;code&gt;LOCATION&lt;/code&gt; default &lt;strong&gt;off&lt;/strong&gt;; &lt;code&gt;ACCELEROMETER&lt;/code&gt;, &lt;code&gt;GYROSCOPE&lt;/code&gt;, &lt;code&gt;AMBIENT_LIGHT&lt;/code&gt;, and &lt;code&gt;BATTERY_THERMAL&lt;/code&gt; default on behind a single global pause kill switch. On Android 14+ (API 34+), &lt;code&gt;HealthData.kt&lt;/code&gt; talks directly to the platform &lt;code&gt;HealthConnectManager&lt;/code&gt; (zero Jetpack SDK bloat) with 8 readable and 4 writable health record types (gracefully returns &lt;code&gt;health_unavailable&lt;/code&gt; on Android 11–13).&lt;/sub&gt;
    &lt;/td&gt;
  &lt;/tr&gt;
  &lt;tr&gt;
    &lt;td width=&quot;50%&quot; valign=&quot;top&quot;&gt;
      &lt;img src=&quot;assets/img_14_edge_capsule_presence.jpg&quot; width=&quot;430&quot; alt=&quot;Minimalist dark edge ambient floating capsule pill with subtle cyan halo hovering beside a matte-black phone bezel&quot;&gt;&lt;br&gt;
      &lt;strong&gt;Floating capsule, mosaic redaction &amp;amp; 6 widgets&lt;/strong&gt;&lt;br&gt;
      &lt;sub&gt;Renders the orb, radial arc menu, expandable &lt;code&gt;322 dp&lt;/code&gt; task card, and push-to-talk sheet strictly inside Accessibility overlay windows — &lt;strong&gt;neither manifest requests &lt;code&gt;SYSTEM_ALERT_WINDOW&lt;/code&gt;&lt;/strong&gt;. Long-press capture freezes the frame without saving to Gallery and applies &lt;strong&gt;dual-layer Mosaic Redaction&lt;/strong&gt;: destructively averaging pixels on an &lt;code&gt;ARGB_8888&lt;/code&gt; copy &lt;em&gt;and&lt;/em&gt; stripping intersecting Accessibility + OCR text spans so hidden text never leaks in context. Ships 6 responsive Jetpack Glance home-screen widgets.&lt;/sub&gt;
    &lt;/td&gt;
    &lt;td width=&quot;50%&quot; valign=&quot;top&quot;&gt;
      &lt;img src=&quot;assets/img_15_miniapp_sandbox_prism.jpg&quot; width=&quot;430&quot; alt=&quot;Translucent obsidian glass containment prism isolating suspended geometric data cards and a muted terminal grid&quot;&gt;&lt;br&gt;
      &lt;strong&gt;Sandboxed MiniApps &amp;amp; Alpine Linux PRoot&lt;/strong&gt;&lt;br&gt;
      &lt;sub&gt;Generates local HTML/JS/SQLite micro-apps (&lt;code&gt;miniapp/&lt;/code&gt;, 52 files) served at &lt;code&gt;https://app.mika.local/&lt;/code&gt; with &lt;code&gt;file://&lt;/code&gt; disabled, host-pinned CSP, stripped WebRTC/dynamic &lt;code&gt;&amp;lt;iframe&amp;gt;&lt;/code&gt;, single &lt;code&gt;MikaBridge.call()&lt;/code&gt; gateway, field-level batch &lt;code&gt;undo()&lt;/code&gt; (30-day log), 20 version revisions, and 3 SQLite snapshots. For general compute, embeds an &lt;strong&gt;Alpine Linux &lt;code&gt;3.22.7&lt;/code&gt;&lt;/strong&gt; rootfs (&lt;code&gt;57.85 MiB&lt;/code&gt; XZ, 102 packages, &lt;code&gt;233.80 MiB&lt;/code&gt; unpacked) executed via &lt;code&gt;libproot.so&lt;/code&gt; and &lt;code&gt;libmikarun.so&lt;/code&gt; (18-insn &lt;code&gt;aarch64&lt;/code&gt; seccomp-BPF, &lt;code&gt;--net off&lt;/code&gt; default) plus an embedded &lt;code&gt;xterm.js&lt;/code&gt; terminal.&lt;/sub&gt;
    &lt;/td&gt;
  &lt;/tr&gt;
&lt;/table&gt;

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;4 downloadable Sherpa-ONNX INT8 voice packs, 12 Health Connect permissions &amp;amp; 6 Glance widgets&lt;/strong&gt;&lt;/summary&gt;

**Downloadable voice packs (`nosih-engine/src/main/assets/voice-models/catalog.json`, verified via SHA-256 + atomic swap):**

| Pack ID | Family | Languages | Size | License |
| :--- | :--- | --: | ---: | :--- |
| `sensevoice-small-int8` | `sense_voice` (CTC &middot; NNAPI) | `5` (`zh, en, ja, ko, yue`) | `239.56 MB` (`228.46 MiB`) | FunASR Model License 1.1 |
| `dolphin-base-ctc-int8` | `dolphin` (CTC &middot; NNAPI) | `40` *(incl. `hi, ta, te, bn, mr, gu, ur, vi, ar`)* | `104.25 MB` (`99.42 MiB`) | Apache-2.0 |
| `whisper-base-int8` | `whisper` (CPU) | `99` *(incl. `en, hi, ta, te, kn, ml, es, fr`)* | `160.61 MB` (`153.17 MiB`) | MIT |
| `whisper-small-int8` | `whisper` (CPU) | `99` | `375.49 MB` (`358.09 MiB`) | MIT |

**Android 14+ Health Connect record types (`HealthData.kt`, 157 LOC):**
- **Read (8):** `steps`, `heart_rate`, `sleep`, `distance`, `active_calories`, `total_calories`, `weight`, `exercise`
- **Write (4):** `steps`, `distance` (meters), `active_calories` (kcal), `weight` (kg)

**6 Jetpack Glance home-screen widgets (`com.nosih.widget`, 18 files, bilingual EN/KO):**
1. **`AskBarWidget`** (`BAR` / `MEDIUM` / `LARGE`) — search pill, voice mic launch, greeting, and 2–3 predictive local prompt chips.
2. **`LiveTaskWidget`** (`SMALL` / `MEDIUM`) — live step counter, `"Needs your OK"` indicator, progress bar, and one-tap **Stop** pill.
3. **`MemoryWidget`** (`SMALL` / `MEDIUM`) — one-tap `+` quick-remember capture, 2 newest `SURE` memories, and saved total.
4. **`QuickActionsWidget`** (`SMALL` / `WIDE` / `TALL` / `LARGE`) — 2&times;1 to 4&times;2 grid of reusable prompt tiles (confirmations still enforced).
5. **`RoutinesWidget`** (`SMALL` / `MEDIUM`) — scrollable routine list with active count, next schedule line, and per-row play button.
6. **`TodayBriefWidget`** (`SMALL` / `MEDIUM` / `LARGE`) — cached background daily brief (`BriefWorker`) with manual refresh spinner.

&lt;/details&gt;

---

## Offline by default. Locked where it hurts.

&lt;table&gt;
  &lt;tr&gt;
    &lt;td width=&quot;50%&quot; valign=&quot;top&quot;&gt;
      &lt;img src=&quot;assets/img_07_keystore_privacy_vault.jpg&quot; width=&quot;430&quot; alt=&quot;Matte-black precision machined hardware security enclave vault etched with fine silver cryptographic ridges&quot;&gt;&lt;br&gt;
      &lt;sub&gt;&lt;strong&gt;Hardware-backed field encryption&lt;/strong&gt; — &lt;code&gt;KeystoreSecretBox&lt;/code&gt; (&lt;code&gt;SecretBox.kt:44&lt;/code&gt;) &amp;amp; &lt;code&gt;EncryptedStorageCodec&lt;/code&gt; seal sensitive fields with 256-bit &lt;code&gt;AndroidKeyStore&lt;/code&gt; &lt;code&gt;AES/GCM/NoPadding&lt;/code&gt; (12-byte randomized IV, 128-bit auth tag, fail-closed &lt;code&gt;allowPlaintextFallback = false&lt;/code&gt;). Note: &lt;code&gt;chat.db&lt;/code&gt; uses standard Android SQLite with field-level AES-256-GCM (&lt;code&gt;user_profile.encrypted_value&lt;/code&gt;, &lt;code&gt;kg_nodes.summary&lt;/code&gt;) plus a wrapped 256-bit passphrase hook for optional SQLCipher — not full-database SQLCipher.&lt;/sub&gt;
    &lt;/td&gt;
    &lt;td width=&quot;50%&quot; valign=&quot;top&quot;&gt;
      &lt;img src=&quot;assets/img_12_safety_synapse_gate.jpg&quot; width=&quot;430&quot; alt=&quot;Glowing amber circuit-breaker synapse gate interrupting a cyan neural signal pathway for human approval&quot;&gt;&lt;br&gt;
      &lt;sub&gt;&lt;strong&gt;Hard stops before irreversible actions&lt;/strong&gt; — &lt;code&gt;NosihPrivacyGuardedScreenPort&lt;/code&gt; wraps screen reads, screenshots, UI actions, and &lt;code&gt;openLink()&lt;/code&gt; fail-closed (throwing &lt;code&gt;AppAccessDenied&lt;/code&gt; even on unexpected exceptions). &lt;code&gt;ScreenDiagnosis&lt;/code&gt; stops at &lt;code&gt;CAPTCHA&lt;/code&gt;, &lt;code&gt;PAYMENT&lt;/code&gt;, &lt;code&gt;SMS_CODE&lt;/code&gt;, and password fields and passes control to &lt;code&gt;HumanTakeoverController&lt;/code&gt;. Untrusted text is fenced inside escaped &lt;code&gt;&amp;lt;untrusted source=&quot;...&quot;&amp;gt;&lt;/code&gt; blocks.&lt;/sub&gt;
    &lt;/td&gt;
  &lt;/tr&gt;
&lt;/table&gt;

**Clear boundary between what ships in the APK today and what requires an OEM partnership** (`AndroidIntegrationBoundary.kt`, detected at runtime via `FLAG_SYSTEM | FLAG_UPDATED_SYSTEM_APP`):

| Tier | # | Mechanism | In APK Today | Explicit User Auth |
| :--- | --: | :--- | :---: | :---: |
| **Level 1 &mdash; Standalone APK** | `1` | Explicit &amp; implicit Android Intents (`android_intents`) | **Yes** | No |
| **Level 1 &mdash; Standalone APK** | `2` | Share intents (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`) &amp; SAF | **Yes** | Yes |
| **Level 1 &mdash; Standalone APK** | `3` | `NotificationListenerService` (body discarded after contact/topic tokens) | **Yes** | Yes |
| **Level 1 &mdash; Standalone APK** | `4` | `AccessibilityService` (screen reading + capsule overlay) | **Yes** | Yes |
| **Level 1 &mdash; Standalone APK** | `5` | Camera APIs (`ACTION_IMAGE_CAPTURE` + `FileProvider` + ML Kit OCR) | **Yes** | Yes |
| **Level 1 &mdash; Standalone APK** | `6` | Public system APIs (`Sensor`, `Audio`, DND, `MediaStore`, `Location`, `Battery`, `Power`) | **Yes** | Yes |
| **Level 2 &mdash; iQOO OEM** | `1` | Privileged system services &amp; deep OS controls | No *(OEM)* | Yes |
| **Level 2 &mdash; iQOO OEM** | `2` | Vendor NPU / on-device AI runtime scheduling | No *(OEM)* | No |
| **Level 2 &mdash; iQOO OEM** | `3` | System-level sensor &amp; always-on wake arbitration | No *(OEM)* | Yes |

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;3 operating modes, 8 security controls, 11 blocked UPI/banking/auth packages &amp;amp; 11 payment URI schemes&lt;/strong&gt;&lt;/summary&gt;

**3 `NosihOperatingMode` network postures (`PrivacyGuardian` + `NosihAgentBridge`):**
1. **`FULLY_OFFLINE`** *(fail-closed default in `fromWire()` and on callback exception)* — blocks all non-loopback network requests; permits only `127.0.0.1`, `localhost`, and `::1`.
2. **`LOCAL_PLUS_INTERNET`** — allows web retrieval for tools while still blocking non-loopback external AI model endpoints.
3. **`EXTERNAL_API_AUTHORIZED`** *(legacy wire alias `EXTERNAL_API_MODE`)* — explicitly opted-in external provider endpoints behind a consent dialog (`pendingExternalApiConsent`).

**8 audited security controls (`securityControlsAudit()`):**
1. Per-app `AppAccessRule` permissions · 2. `AndroidKeyStore` AES-256-GCM local encryption · 3. User-controlled `memoryAccessEnabled` toggle · 4. Immutable `noSilentCameraMicEnforced = true` gate · 5. Financial &amp; sensitive action confirmation (`RiskGuard` + `HumanTakeoverController`) · 6. Global **Pause All Sensors &amp; Agents** kill switch · 7. LoRA `.nsl1` snapshot rollback · 8. Two-tap **Hard Wipe** (`FullWipe.run()` — 11-part purge + LoRA deletion + FTS4 optimize + SQLite `VACUUM`).

**11 default-blocked UPI, banking &amp; authenticator packages (`DEFAULT_BLOCKED_LEARNING_PACKAGES`):**
- **UPI (4):** `com.google.android.apps.nbu.paisa.user` (Google Pay), `com.phonepe.app` (PhonePe), `net.one97.paytm` (Paytm), `in.org.npci.upiapp` (BHIM)
- **Banking (4):** `com.sbi.lotusintouch` (YONO SBI), `com.csam.icici.bank.imobile` (iMobile Pay), `com.snapwork.hdfc` (HDFC Bank), `com.axis.mobile` (Axis Mobile)
- **Auth &amp; Password Managers (3):** `com.google.android.apps.authenticator2` (Google Authenticator), `com.x8bit.bitwarden` (Bitwarden), `com.onepassword.android` (1Password)

&lt;sub&gt;Inside &lt;code&gt;PrivacyGuardian.kt:263–292&lt;/code&gt;, these rules are default-deny and DB-overridable via &lt;code&gt;app_access_rules&lt;/code&gt;; six downstream guards (&lt;code&gt;AgentActionPolicy&lt;/code&gt;, &lt;code&gt;NosihRouteAndScreenMapStore&lt;/code&gt;, &lt;code&gt;RiskGuard&lt;/code&gt;, &lt;code&gt;AppSkillRegistry&lt;/code&gt;, &lt;code&gt;HumanTakeoverController&lt;/code&gt;, &lt;code&gt;VirtualScreenPort&lt;/code&gt;) also check &lt;code&gt;DEFAULT_BLOCKED_LEARNING_PACKAGES&lt;/code&gt; directly.&lt;/sub&gt;

**11 blocked bare payment URI schemes (`NosihAgentBridge.PAYMENT_URI_SCHEMES`):**
`upi`, `tez`, `phonepe`, `paytmmp`, `gpay`, `bhim`, `cred`, `mobikwik`, `amazonpay`, `freecharge`, `payzapp`.

**Remote / MCP endpoint defense (`RemoteAccess`):** Fixed evaluation order — (1) reject any HTTP `Origin` header with `403` (anti-DNS-rebinding); (2) lock out after `5` failed auth attempts in `60 s` for `60 s` with `429 Retry-After` (even on a valid token); (3) unconditional constant-time bearer comparison against both `token` and loopback-only `loopbackToken`.

&lt;/details&gt;

---

## Architecture

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/img_13_system_architecture.png&quot; width=&quot;880&quot; alt=&quot;NOSIH four-tier system architecture blueprint showing :app, :nosih-core, :nosih-engine connected through NosihAgentBridge SPI, :mft-sdk wrapping native/mobilefinetuner C++17 over 20/20 JNI, the 6-crate Rust workspace, and the SM8975 hardware envelope&quot;&gt;
&lt;/p&gt;

To keep zero circular Gradle edges, `:app` depends on `:nosih-engine`, `:nosih-core`, and `:mft-sdk`, while `:nosih-engine` talks upward exclusively through the zero-dependency `AtomicReference`-backed SPI singleton **`NosihAgentBridge`** (624 LOC, 8 attachment hooks, wired once by `NosihRuntime.attach(...)`). `:nosih-core` is pure Kotlin JVM 17 with zero Android imports.

| Module / Directory | Role &amp; Stack | Main Source Files | Main LOC | Total Files | Static Tests |
| :--- | :--- | ---: | ---: | ---: | :--- |
| **`:app`** (`com.nosih.ai`) | Compose UI, compute orchestrator, KG v10, Night LoRA, privacy, 6 Glance widgets (`minSdk 30`, `targetSdk 36`, `compileSdk 37`) | `362` `.kt` *(58 pkgs)* | `95,082` | `617` | `1,809` `@Test` |
| **`:nosih-core`** | Pure Kotlin JVM 17 agent loop, 5-rung caps, MiniApps, inbound/outbound MCP, OTel traces, 49 `APP.md` + 29 `SITE.md` | `666` `.kt` *(67 pkgs)* | `89,828` | `1,625` | `5,388` `@Test` |
| **`:nosih-engine`** | Off-screen `AgentDisplay`, `INosihShell.aidl` (69 RPCs + `destroy`), Sherpa-ONNX, Telecom calls, capsule, PRoot, channels (`minSdk 30`) | `1,080` *(1,077 `.kt` + 3 `.java`, 105 pkgs)* | `201,104` | `3,275` | `5,102` unit + `999` `androidTest` |
| **`:mft-sdk`** | Android LoRA AAR (`com.nosih:nosih-finetuner-android:0.1.0-nosih`, `minSdk 29`, NDK `26.1.10909125`, CMake `3.22.1`, `arm64-v8a`) | `2` *(`NosihFineTuner.java` + `nosih_finetuner_jni.cpp`)* | `3,210` | `7` | `5` `androidTest` |
| **`native/mobilefinetuner/`** | Vendored C++17 LoRA engine &amp; tensor ops (`38` compiled `FINETUNE_SOURCES` + JNI = `39` TUs; `82` prod C/C++/H excl. tests &amp; `third_party/`) | `119` C/C++/H *(excl. `third_party/`)* | `31,438` | `491` | `36` `test_*.cpp` |
| **`rust/`** | 6 pure-`std` Rust 2021 crates (`0` external crates.io deps; `libsqlite3` FFI in `nosih-e2e` only) | `40` `.rs` *(6 crates)* | `23,035` | `49` | `75` `#[test]` |
| **Ecosystem &amp; Docs** | `companions/` (70), `plugins/` (31), `eval/` (144), `bench/` (7), `tools/` (36), `tests/` (4), `scripts/` (1), `docs/` (70) + root/CI/licenses | — | — | `407` | `313` Py* + `25` browser + `22` Go |
| **Full Repository (excl. `.git`)** | Gradle `9.9.3` &middot; AGP `9.5.3` &middot; Kotlin `2.5.0` &middot; Compose BOM `2026.09.00` &middot; R8 full mode &middot; `176.08 MiB` (`184.64 MB`) | **`4,377` source** | **`826,775`** | **`6,471`** | `12,299` JVM `@Test` + `1,004` `androidTest` |

&lt;sub&gt;*Static &lt;code&gt;def test_*&lt;/code&gt; across &lt;code&gt;plugins/&lt;/code&gt; (14), &lt;code&gt;companions/mika/&lt;/code&gt; (112), &lt;code&gt;companions/mika-feishu/&lt;/code&gt; (56), &lt;code&gt;bench/&lt;/code&gt; (5), &lt;code&gt;tools/&lt;/code&gt; (122), and &lt;code&gt;tests/python/test_nosih_e2e.py&lt;/code&gt; (4). The diagram header badge (&lt;code&gt;2,353 files · 522,591 LOC&lt;/code&gt;) sums the 6 primary code modules counting &lt;code&gt;native/mobilefinetuner/&lt;/code&gt;'s broader 203-file / 110,332-LOC slice (which includes two vendored &lt;code&gt;nlohmann/json.hpp&lt;/code&gt; headers totaling 51,052 LOC; all 491 files inside &lt;code&gt;native/mobilefinetuner/&lt;/code&gt; total 142,920 &lt;code&gt;wc -l&lt;/code&gt;).&lt;/sub&gt;

**5 bundled repository binaries (`96.20 MiB` / `100.88 MB` total — no other `.so`, `.aar`, `.xz`, `.onnx`, or `.tflite` files in Git):**
- `nosih-engine/src/main/assets/runtime/rootfs.tar.xz` — `57.85 MiB` (`60,659,132 B`), Alpine Linux `3.22.7`, `102` packages (`233.80 MiB` unpacked)
- `nosih-engine/libs/sherpa-onnx-2.0.3-static.aar` — `38.15 MiB` (`39,999,115 B`), retains `arm64-v8a/libsherpa-onnx-jni.so` (`23.76 MiB`)
- `nosih-engine/src/main/jniLibs/arm64-v8a/libproot.so` (`181,824 B`), `libmikarun.so` (`20,312 B`, built from `mikarun.c`, 1,037 LOC), `libproot_loader.so` (`17,672 B`)

**Deep-dive repo docs:** [Architecture](https://www.google.com/search?q=docs%2FARCHITECTURE.md) &middot; [Heterogeneous NPU/GPU/CPU Guide](https://www.google.com/search?q=docs%2FHETEROGENEOUS_NPU_GPU_CPU_OPTIMIZATION.md) &middot; [Project Concept](https://www.google.com/search?q=docs%2FNOSIH_PROJECT_CONCEPT.md) &middot; [Technical Abstract](https://www.google.com/search?q=docs%2FNOSIH_TECHNICAL_ABSTRACT.md) &middot; [100%-Coverage File Catalog](https://www.google.com/search?q=docs%2Ffile-catalog%2FINDEX.md) &middot; [Master Plan](https://www.google.com/search?q=NOSIH_MASTER_PLAN.md) &middot; [Test Report](https://www.google.com/search?q=TEST_REPORT.md) &middot; [What's New \& Audit](https://www.google.com/search?q=WHATS_NEW_AND_AUDIT.md) &middot; [Changelog](https://www.google.com/search?q=CHANGELOG.md)

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;6 Intelligence Hub tabs (&lt;code&gt;NosihDashboardScreen&lt;/code&gt;) &amp;amp; 10-stage lifecycle&lt;/strong&gt;&lt;/summary&gt;

1. **`Telemetry`** — live `ComputeTier`, accelerator/SoC/power/thermal/RAM/speed HUD, `AdpfThermalPerformanceBridge` state, KV quant selector, `ContextSnapshot`, Builders Cup launcher.
2. **`Agent`** — `AutonomyMode` toggle, multi-step workflows, built-in/learned `AppSkill`s, 8 model ecosystem slots, `.nsl1` rollback, OCR document memory, offline briefing, `VoiceAccessibilityBridge` + senior switch, 12-point `SelfCheckReport`.
3. **`KG`** — Personal Knowledge Graph search, AES-256-GCM decrypted summaries, expandable edge inspector, per-node Forget.
4. **`Evolution`** — `NightEvolutionEngine` history (latest 12 runs), `NightSchedulePolicy` controls, `ConsolidationDiff`, holdout/rollback badges, 27-field `LearningHistorySummary`, Demo #10 `StyleComparisonReport`.
5. **`Privacy`** — 3-mode `NosihOperatingMode` guard, 8 `SecurityControlStatus` entries, per-app `AppAccessRule` matrix, encrypted `user_profile` editor, `BenchmarkReport`, 2-tap Hard Wipe + `VACUUM`.
6. **`Control`** — `LazyVirtualDisplay` multi-task coordinator &amp; floating PiP, `HumanTakeoverController` queue, `PocketGuard`, `TeachRuntime` recorded routes &amp; crystallized skills, scheduled triggers, proactive triage, encrypted `.nosihbak` backups.

**10-stage end-to-end intelligence pipeline:**
`1. Input (Voice / Text / Camera / Notification / Share)` &rarr; `2. Privacy Mode & Sensor Consent Gate` &rarr; `3. Context & Hybrid Memory Retrieval (FTS4 + 128-dim Hash + 2-hop KG)` &rarr; `4. Adaptive Compute & Prefix-Cache Planning` &rarr; `5. FrontDesk Dispatch & 5-Rung Execution Ladder` &rarr; `6. RiskGuard & Human Takeover Checkpoints` &rarr; `7. Verifier, Screen Recovery & Memory Writeback` &rarr; `8. PII/OTP-Scrubbed Training Signal Collection` &rarr; `9. Night Evolution Engine & Native C++17 LoRA Fine-Tuning` &rarr; `10. Held-Out Validation, Atomic NSL1 Versioning & One-Tap Rollback`.

&lt;/details&gt;

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;Merged AndroidManifest.xml breakdown (70 primary components + 1 alias, 62 unique permissions, 0 collisions)&lt;/strong&gt;&lt;/summary&gt;

Only 3 main manifests merge into the APK (`:nosih-core` is pure JVM; `:mft-sdk` has an empty `<manifest />`). Zero FQCN collisions, zero `tools:node="remove"` overrides, `android:allowBackup="false"`, and strictly **1 launcher activity** (`com.nosih.ui.MainActivity`).

| Element | `:app` | `:nosih-engine` | Overlap | **Merged Unique** |
| :--- | --: | --: | --: | --: |
| `<uses-permission>` | `26` | `55` | `19` | **`62`** |
| `<uses-feature>` *(all `required="false"`)* | `0` | `5` | `0` | **`5`** |
| `<queries>` entries (`intent` + `package`) | `5` | `14` | `2` | **`17`** |
| `<activity>` | `6` | `10` | `0` | **`16`** |
| `<activity-alias>` (`HealthPermissionsRationale`) | `0` | `1` | `0` | **`1`** |
| `<service>` | `6` | `18` | `0` | **`24`** |
| `<receiver>` | `14` | `7` | `0` | **`21`** |
| `<provider>` *(unique `${applicationId}.*` authorities)* | `1` | `8` | `0` | **`9`** |
| **Total declared components (primary / incl. alias)** | **27** | **43 / 44** | **0** | **70 / 71** *(69 internal in Gate 7)* |

- **Key services (24):** 2 Accessibility services, 4 Voice Interaction services, 2 Recognition services, 2 Notification Listeners (`NoticeListenerService` disabled until a MiniApp notification feed is enabled), `NosihTaskService`, `TaskService`, `SandboxService` (`dataSync`), `CapsuleTileService`, `ChatGptSignInService`, `NosihInCallService` (`BIND_INCALL_SERVICE`), `CallStandbyService`, `CallStandbyRecoveryJob`, `VoiceCallService` (`microphone`), `DiscordService`, `SlackService`, `TelegramService`, `WechatService`, and `McpService` (`INTERACT_ACROSS_USERS_FULL`).
- **Key receivers (21):** 6 Glance widget receivers + 8 `:app` alarm/routine/geofence/boot/trigger receivers + 7 `:nosih-engine` boot/schedule/call/pairing/teach receivers.
- **Permission highlights:** No `SYSTEM_ALERT_WINDOW`. Includes 12 `android.permission.health.*` (8 read, 4 write), 11 telephony/SMS/call/contacts permissions, optional camera/mic/location, `POST_PROMOTED_NOTIFICATIONS`, and 19 shared core permissions.

&lt;/details&gt;

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;MCP server/client, channel connectors, plugins, companions &amp;amp; OpenTelemetry traces&lt;/strong&gt;&lt;/summary&gt;

- **Bidirectional MCP:** Inbound JSON-RPC server (`com.nosih.core.mcp`, `McpRpc.PATH = "/mcp"`, protocol `2026-07-28`) exposes **25 named tools** (`10` task, `7` MiniApp, `5` call, `3` device) over USB ADB (`mcp-usb.json`), LAN, or relay. Outbound client (`cap.mcp`) speaks Streamable HTTP, Legacy SSE, and Stdio with OAuth loopback callback and **74 catalog presets** (`assets/mcp/catalog.json`).
- **4 built-in messaging bots (`:nosih-engine`):** Discord Gateway, Slack Socket Mode, Telegram Bot API long-polling, and owner-only WeChat long-polling (`ChannelGroupPolicy` defaults `allowGroupMentions`, `allowAnyone`, and `allowNonOwnerPhoneTasks` to `false`).
- **3 desktop/server companions (`companions/`, 70 files):**
  - `companions/relay/` — Go 1.23 self-hosted outbound WebSocket relay (`mika-relay.v2`, Docker/Caddy/Nginx + 4-locale web console, 1 external dep `coder/websocket`).
  - `companions/mika/` — zero-PyPI Python 3.10+ CLI (`mika-phone-cli`) + `mika_desk` local web console over USB ADB or HTTPS.
  - `companions/mika-feishu/` — Python 3.10+ Feishu/Lark private-message bridge (`10-min` one-time pairing code).
- **Declarative plugins (`plugins/`, 31 files):** Manifest `schema = 1` (`.sh` tools, `skills/*/SKILL.md`, `promptTransform`, whitelisted `run-scripts` / `rewrite-prompt`), installed safely with zip-slip checks (`20 MiB` max, `2,000` entries). Ships 2 bundled capability plugins (`com.mika.purge-lite`, `mika.translate`) + 2 Feishu examples. *Security note:* `PluginScriptRunner` executes `.sh` plugins directly under the Android app UID (outside PRoot), disclosed at install via `PluginDisclosure`, and `plugins/build.py` emits **unsigned** ZIP archives.
- **Local-first OpenTelemetry (`com.nosih.core.run.trace`):** Build-time extracted OTLP protobuf-javalite schemas (`4` `.proto` files from `opentelemetry-proto:1.11.1-alpha`, zero `.proto` files committed). Content-addressed SHA-256 block store (`8 MiB`/run, `100 MiB` global LRU cap, max `1,024` child spans/run), pre-redaction KV-prefix diff markers (`mika.context.first_changed_block`), reasoning/image/secret stripping, and body-free `OtlpSender` export blocked in `FULLY_OFFLINE`.

&lt;/details&gt;

---

## The audit

&lt;p align=&quot;center&quot;&gt;
  &lt;img src=&quot;assets/gif_12_rust_audit_terminal.gif&quot; width=&quot;880&quot; alt=&quot;Animated dark terminal recording displaying zero-dependency Rust nosih-audit passing 18/18 gates, nosih-iqoo16-bench verify passing 6/6 checks, and cargo test passing 75/75 tests&quot;&gt;
&lt;/p&gt;

Every number in this README is tagged by how it was obtained. No hardware claim borrows from a simulator, and no upstream score is dressed up as a local MoE run.

| Claim / Suite | Result | Provenance |
| :--- | :--- | :--- |
| **`nosih-audit`** (18 static &amp; wiring gates) | **`18/18 PASS`** | **Measured** on commit `f946184` (pure-`std` Rust binary) |
| **`nosih-iqoo16-bench verify`** (6 schema/math/JNI/hook checks) | **`6/6 PASS`** | **Measured** on commit `f946184` (analytical roofline math checked) |
| **`cargo test --workspace`** (6 Rust crates) | **`75/75 PASS`** | **Measured** static `#[test]` suite in `rust/` |
| **JNI export parity** (`NosihFineTuner.java` &harr; `nosih_finetuner_jni.cpp`) | **`20/20 exact match`** | **Measured** directly from Java + C++17 source |
| **C++17 build &amp; native tests** (`-O3 -Wall -Wextra -Werror`) | `39/39` TUs, `9/9` tests (`max_abs_diff = 2.265e-06`), `NSL1` reload `0.0` | **Reported host Linux x86_64 run** ([TEST\_REPORT.md](https://www.google.com/search?q=TEST_REPORT.md)) |
| **C++17 SIMD microbench &amp; kernel speedups** | `40.45 GFLOPS` `Q8_0` (`2.59 ms`), `31.07 GFLOPS` `FP32` (`3.37 ms`); `12.12×–18.52×` LoRA, `15.27×–27.68×` matmul, `16.02×` RoPE | **Reported host x86_64 run** ([TEST\_REPORT.md](https://www.google.com/search?q=TEST_REPORT.md); ratio harness not committed) |
| **`nosih-e2e` synthetic SQLite v10 + KG RRF** | `Recall@1 = 100%`, `Recall@5 = 100%`, `MRR = 1.000` (`0.07 ms/query`), `75/75` wiring checks | **Measured synthetic fixture** (13 seed memories, 8 queries) |
| **Android JVM unit tests &amp; APK sizes** | `12,304` reported passing (`12,299` static `@Test` in snapshot); `162 MB` debug / `112 MB` R8 release | **Reported CI/host build** (requires Android SDK 37 + NDK `26.1.10909125`) |
| **10-SoC prefill / decode `tok/s` &amp; KV roofline** | `SM8975`: `1,180 / 62.0 tok/s` catalog; `57.4` `verify.rs` (`53.5` strict SI) @ 16K `Q8_0` | **Modeled analytical envelope** (`nosih_soc_profiles.json` / `verify.rs`) |
| **4h &amp; 12h iQOO 16 thermal soak curves** | Bypass ON `51.90 tok/s`, `41.34°C` skin, `0.08%/hr` drain, `0` cutoffs | **Modeled deterministic 4-node RC `--dry-run`** (`soak.rs`, seed `0x1600_8975_2026_1213`) |
| **Python &amp; Go companion / tool / plugin suites** | `175/175` reported active in `TEST_REPORT.md` (`313` static Py + `25` browser + `22` Go tests in repo) | **Measured** host unit checks (no live Android emulator required for unit tests) |
| **`bench/reports/2026-11-03-v2-final.md`** | `94.5 / 100` (31 tasks, median `42 s`) | **Upstream OpenPhoneUse GPT-6.1 Terra emulator run** — *not* NOSIH on-device `LFM2.5-8B-A1B` |

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;All 18 &lt;code&gt;nosih-audit&lt;/code&gt; gates &amp;amp; 6 &lt;code&gt;nosih-iqoo16-bench verify&lt;/code&gt; checks&lt;/strong&gt;&lt;/summary&gt;

**18 `nosih-audit` gates (`rust/crates/nosih-audit/src/gates.rs`, printed as 16 rows where `5–6` and `8–9` count `+2` each):**
1. **Brand &amp; package leak scan** across 8 dirs (rejects legacy `com.wangzan101.mika`, plus `com.phoneuse` / `PhoneUse` / `com.mobilefinetuner` / `MOSAIC` in `app/src` &amp; `mft-sdk/src`).
2. **Package-to-directory parity** across all 11 Kotlin/Java/AIDL source sets.
3. **Duplicate top-level type check** per source set.
4. **Internal `com.nosih.*` import resolution** respecting the 4-module acyclic Gradle graph &amp; visibility.
5. **Balanced lexer delimiters** (`()`, `[]`, `{}`) across all `.kt` and `.java` files.
6. **Properly terminated string, char, and raw-string literals** across all `.kt` and `.java` files.
7. **Dual-manifest merge &amp; resource hygiene** (empty `<application>` attrs in `:nosih-engine`, `69` internal symbols resolved, `9` unique provider authorities, `1` `MAIN/LAUNCHER`, `@xml/*` checks, zero non-`values*` collisions).
8. **Nested-type qualifier guard** across 22 `com.nosih.*` subpackages (7 banned qualifiers).
9. **Java-destructuring guard** preventing invalid Kotlin destructuring on `NosihFineTuner.SelfTestResult`.
10. **JNI export parity** (`20/20` exact set match between `NosihFineTuner.java` and `nosih_finetuner_jni.cpp`).
11. **Gradle 4-module graph &amp; version catalog** (`38` versions, `50` libs, `7` plugins, zero dangling `libs.*`).
12. **`VirtualScreenPort` contract** verifying all `13` overridden abstract `ScreenPort` methods.
13. **Deep NOSIH brain hooks** (12 exact cross-module `NosihAgentBridge` / `HelperHandoff` / `NosihEngineApp` wirings).
14. **`:nosih-engine` runtime binaries &amp; AIDL** minimum-byte checks on all 5 bundled binaries + `INosihShell.aidl`.
15. **Ecosystem file-count floors** (`companions ≥ 65`, `tools ≥ 30`, `plugins ≥ 25`, `eval ≥ 140`, `licenses ≥ 4`).
16. **Flagship `LFM2.5-8B-A1B` MoE &amp; 16K context budget hooks** (9 exact symbols).
17. **NPI v2.1 concept pillar tokens** (61 contract tokens across privacy modes, 8 model roles, 7 sensors, 6 task states, night policy, dual-adapter demo, Level 1/2 boundary, tagline).
18. **NOSIH native rebrand hygiene** (rejects `com.nosih.mika`, `MikaApp`, `IMikaShell`, `nosih-mika`).

**6 `nosih-iqoo16-bench verify` checks (`rust/crates/nosih-iqoo16-bench/src/verify.rs`):**
1. **Required files** (6 core heterogeneous compute Kotlin, JSON, and Markdown files non-empty).
2. **SoC profiles schema** (10 profiles, flattened numeric bounds, `throttle < hard_cutoff`, KV savings bounds).
3. **KV-cache &amp; MoE bandwidth roofline** (`4K`, `8K`, `16K`, `32K` monotonicity &amp; `SM8975 > SM8750` assertion).
4. **20/20 JNI symbol parity** (redundant independent check matching Java &harr; C++17 exports).
5. **SQLite WAL/MMap, `onTrimMemory`, and `cache_prompt` hooks** verified in `ChatDb.kt`, `NosihApp.kt`, and `LocalOnDeviceModelClient.kt`.
6. **NOSIH project concept pillars** (9 pillar tuples, 58 contract tokens; internal doc comment still reads "8").

&lt;/details&gt;

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;Doc-vs-code reconciliation log (caught directly against commit &lt;code&gt;f946184&lt;/code&gt;)&lt;/strong&gt;&lt;/summary&gt;

When companion Markdown summaries disagreed with source code, this README chose the code:
- **JNI export count:** Actual count is **`20/20`** (`NosihFineTuner.java:538–605`). Generated docs reporting `28` caught 8 comment lines; `THIRD_PARTY_NOTICES.md` carries a stale `17`.
- **Native optimizer:** `:mft-sdk` uses coupled-L2 `ops::Adam`, not decoupled `AdamW` (equivalent when default `weightDecay = 0.0f`).
- **Native weight &amp; tokenizer format:** C++17 LoRA loads SafeTensors and `MFTQ8` (no C++ GGUF loader; GGUF runs on Kotlin's loopback `llama.cpp` client). `HFTokenizer` is compiled out unless `USE_HF_TOKENIZERS` is set; pure-C++ Qwen/Gemma/GPT-2 BPE is active.
- **`.nsl1` checksum location:** Native export checks magic/shape/`numel`/`kFloat32`/`isfinite`/EOF and renames `.tmp` atomically (no embedded SHA-256/CRC32 or `fsync`); Kotlin `NightLoraTrainer.sha256File()` records SHA-256 externally as metadata.
- **Thermal RC node count:** `soak.rs:535`'s comment reads `"3-node"`, while lines 535–568 integrate **4 nodes** (`die`, `vc`, `skin`, `batt`).
- **Roofline unit mixing:** `verify.rs` divides decimal `GB/s` by binary `GiB` (+7.37% inflation over strict SI decimal `GB`).
- **Manifest count (`69` vs `70` / `71`):** Direct XML parsing finds `70` primary components (`27` `:app` + `43` `:nosih-engine`) and `71` including `<activity-alias>` `HealthPermissionsRationale`; Gate 7 reports `69` by excluding two third-party provider FQNs (`androidx.core.content.FileProvider` and `rikka.shizuku.ShizukuProvider`).
- **Symbol placement precision:** `NosihInCallService` is the real `InCallService` (`CallService.kt` holds notifications + receiver); `setSeniorAccessibleMode(enabled)` is a method on `VoiceAccessibilityBridge.kt` (does not alter Compose `fontScale`); `VirtualScreenPort` lives in `:app` (`com.nosih.vdisplay`); `PromptPrefixCacheManager` is nested inside `GpuKvCacheOptimizer.kt`; `KeystoreSecretBox` lives in `SecretBox.kt`; `AdpfThermalPerformanceBridge` lives in `com.nosih.taskengine`; there is no `com.nosih.finetune` package (use `com.nosih.evolution` + `com.nosih.mft`).
- **Plugin ZIP signing:** `plugins/build.py` emits **unsigned** `ZIP_DEFLATED` archives (not signed ZIPs).
- **Demo #10 replies:** `PersonalizedStyleComparisonEngine` computes real training loss/PPL/cross-loss/SHA-256, while `generatedReply` is currently emitted by `synthesizePersonaReply()`.
- **Dual `AppMuter` / `VirtualDisplay` stacks &amp; `KvCacheQuantType`:** Both `:app` and `:nosih-engine` carry off-screen display, spill guard, pocket guard, and muting implementations; `KvCacheQuantType` is declared in both `com.nosih.compute` and `com.nosih.llm`.
- **Two `10`-step Builders Cup lists:** `BuildersCupDemoOrchestrator.kt` and `NosihDashboardScreen.kt` (`BUILDERS_CUP_DEMOS`) differ in step ordering and titles.
- **Rust crate count:** `rust/crates/` contains **6** Cargo crates (`7` directories holding `.rs` files because `nosih-iqoo16-bench` splits `src/` and `tests/`).
- **Legacy upstream files:** `README.zh-CN.md`, `README.ja.md`, `README.ko.md` (`0` NOSIH occurrences), `CITATION.cff`, `SECURITY.md`, `.github/CODEOWNERS`, `docs/index.html`, and `companions/relay/go.mod` retain upstream OpenPhoneUse / Mika text or module paths.

&lt;/details&gt;

---

## Build & install

**Prerequisites:** JDK `17` &middot; Android SDK `37` (`minSdk 30`, `:mft-sdk` `minSdk 29`) &middot; Android NDK `26.1.10909125` &middot; CMake `3.22.1` &middot; optional Rust edition `2021` toolchain &middot; Python `3.10+` &middot; Go `1.23` (for `companions/relay`).

**1. Clone, test, and build the Android APK:**

```bash
git clone https://github.com/rmn2178/nosih.git
cd nosih
./gradlew :app:testDebugUnitTest :nosih-core:test :nosih-engine:testDebugUnitTest :mft-sdk:assembleDebug :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

For an R8 full-mode release APK, swap `:app:assembleDebug` for `:app:assembleRelease`.

**2. Side-load local model weights (optional — zero weights ship in Git):**

```bash
adb shell mkdir -p /sdcard/Android/data/com.nosih.ai/files/nosih/models
adb push LFM2.5-8B-A1B-Q4_K_M.gguf /sdcard/Android/data/com.nosih.ai/files/nosih/models/lfm2.5-8b-a1b-q4_k_m.gguf
# Optional lighter fallbacks: qwen2.5-1.5b-instruct-q4_k_m.gguf · gemma-3-1b-it-q4_k_m.gguf
# Optional VLM sidecar:      lfm2.5-vl-1.6b-q4_k_m.gguf
```

Offline Sherpa-ONNX voice packs download on demand (or import manually as verified ZIPs) inside the app.

**3. Verify everything locally with the zero-dependency Rust workspace:**

```bash
cargo test --manifest-path rust/Cargo.toml --workspace
cargo build --manifest-path rust/Cargo.toml --workspace --release
./rust/target/release/nosih-audit --repo .
./rust/target/release/nosih-iqoo16-bench verify --repo .
./scripts/run_iqoo16_soak.sh 4 matrix /tmp/iqoo16_soak_4h.jsonl --dry-run
```

That was it. Zero API keys. Zero telemetry SDKs. Your phone wakes up quieter than it went to sleep.

## Commands

| Command | What it does |
| :--- | :--- |
| `./gradlew :app:assembleDebug` | Compile `:nosih-core`, `:nosih-engine`, `:mft-sdk` (`arm64-v8a` C++17 JNI), and `:app` debug APK. |
| `./gradlew :app:testDebugUnitTest :nosih-core:test :nosih-engine:testDebugUnitTest` | Run the Android/JVM unit test suites across all three Kotlin modules. |
| `nosih-audit --repo . [--json]` | Run all **18** static parity, import, lexer, dual-manifest, binary, JNI, and rebrand gates. |
| `nosih-iqoo16-bench verify --repo .` | Run all **6** iQOO 16 / 10-SoC schema, KV-cache roofline, JNI parity, and hook checks. |
| `nosih-iqoo16-bench soak --hours 12 --mode matrix --out soak.jsonl [--dry-run]` | Stream `O(1)`-memory (`17,224 B`) thermal soak telemetry via live ADB or 4-node RC twin sim. |
| `nosih-iqoo16-bench score ...` | Native Rust scorer for benchmark runs and blind-judge overrides (ports `bench/score.py`). |
| `scripts/run_iqoo16_soak.sh [HOURS] [MODE] [OUT] [EXTRA_ARGS...]` | Shell wrapper that builds offline if needed and launches `nosih-iqoo16-bench soak`. |
| `nosih-e2e --repo . [--iterations N] [--json]` | Migrate `ChatDbSchema` v2&rarr;v10 via `libsqlite3`, benchmark synthetic KG RRF, and check 75 wiring hooks. |
| `nosih-docgen --repo . --out docs/file-catalog [--threads N]` | Regenerate the 100%-coverage per-file repository catalog (`INDEX.md` + 6 module files + `manifest.json`). |
| `nosih-tools <i18n-check \| mcp-check \| plugins-verify \| plugins-build \| pull-logs \| release-check \| companion>` | 7 native maintenance subcommands (`companion` exposes `status`, `notify`, and `health`). |
| `tools/check.sh <core \| cli \| app \| relay>` | Shared CI helper driver across core Kotlin, Python CLI, Android APK, and Go relay. |
| `python3 plugins/build.py` | Package capability plugins into unsigned `plugins/dist/<id>-<version>.zip` archives. |
| `pytest` / `go test ./...` | Run Python unit tests (`plugins/`, `companions/mika/`, `companions/mika-feishu/`, `bench/`, `tools/`) and `companions/relay` Go tests (`22` tests). |

&lt;details&gt;
&lt;summary&gt;&lt;strong&gt;10-step Builders Cup demo runner (&lt;code&gt;BuildersCupDemoOrchestrator&lt;/code&gt;)&lt;/strong&gt;&lt;/summary&gt;

Writes `filesDir/nosih/benchmarks/builders_cup_demo_report.md` (and also exposes `runPureJvmDemo()`):

1. **Voice** — Voice Command &amp; Multilingual Speech
2. **Vision** — Camera Selfie &amp; Document OCR Memory
3. **Messaging** — Message Intelligence &amp; Urgency Triage
4. **Automation** — Cross-App Multi-Step Task Orchestration
5. **Privacy** — Offline Intelligence (Zero-Cloud Proof)
6. **Memory** — Personal Memory &amp; Encrypted PKG
7. **Fine-Tuning** — Local On-Device Fine-Tuning (7-Stage LoRA)
8. **Night Intelligence** — Night Evolution &amp; Adaptive Controls
9. **Compute** — Hardware Utilization Telemetry
10. **Personalization Proof** — Two-Device Personalized Adapter Comparison (`persona_a_concise.nsl1` vs. `persona_b_tanglish.nsl1`; passes when checksums differ, token length ratio `B/A ≥ 1.5`, and style divergence `≥ 0.35`).

&lt;sub&gt;Inside &lt;code&gt;NosihDashboardScreen.kt&lt;/code&gt;, the interactive &lt;code&gt;BUILDERS_CUP_DEMOS&lt;/code&gt; shortcut menu reorders these demos across the 6 UI tabs (starting with Zero-Cloud Offline Chat [Tab 0], Encrypted PKG [Tab 2], and Heterogeneous Bench [Tab 0]).&lt;/sub&gt;

&lt;/details&gt;

---

## FAQ

**Does NOSIH work completely without internet or an API key?**
Yes. It boots fail-closed in `FULLY_OFFLINE`, refusing every non-loopback network call. Once you side-load a local `GGUF` model (and an optional Sherpa-ONNX voice pack), chat, memory, OCR, app automation, MiniApps, and Linux PRoot all work in airplane mode.

**Does it work on phones other than the iQOO 16?**
Yes. `nosih_soc_profiles.json` ships calibrated profiles for 10 hardware tiers spanning Snapdragon 8 Elite Extreme Gen 6 (`SM8975`), 8 Elite Gen 5/4, 8s Gen 4/3, 8 Gen 3, 7+ Gen 3, Dimensity 9400 / 9300+, and a `GENERIC_8GB_ARM64` fallback. Minimum Android version is API 30 (Android 11); Health Connect requires Android 14+ (API 34).

**Will it ever tap "Pay" on Google Pay, PhonePe, or Paytm, or read my OTP?**
No unattended financial tap is permitted. Eleven Indian UPI, banking, and password-manager apps plus 11 bare payment URI schemes (`upi:`, `tez:`, `phonepe:`, etc.) are blocked by default across six downstream guards, `ScreenDiagnosis` halts on payment/password/OTP/CAPTCHA screens for `HumanTakeoverController`, and `MemorySecrets` strips Aadhaar, PAN, UPI VPAs, IFSC codes, cards, tokens, and OTPs before persistence or training.

**Does it need root or Shizuku?**
Not for core usage. Level 1 APK features rely on standard Android Intents, Share/SAF, `AccessibilityService`, `NotificationListenerService`, Camera + OCR, and public system APIs. Optional `INosihShell.aidl` (uid-2000 Shizuku helper) and root `RootCapability` unlock deeper shell/permission auto-grants when explicitly enabled.

**How do I undo something it learned — or wipe everything?**
Roll back any overnight LoRA update to one of the last 10 archived `.nsl1` snapshots (or `base-no-adapter`) in the `Evolution` tab, delete any single node in the `KG` tab, toggle off `loraExportEnabled` to keep learning strictly symbolic (`SKILL.md` only), or trigger the two-tap **Hard Wipe** (`FullWipe.run()`) in `Privacy`, which clears all 11 state domains and runs FTS4 optimize + SQLite `VACUUM`.

**Why `LFM2.5-8B-A1B` instead of a dense 8B model?**
A dense 32-layer 8B model reads all ~4.5–5 GB of weights and `128 KiB` of `FP16` KV cache for every single generated token. `LFM2.5-8B-A1B` reads `1.5B` active weights (~`1.02–1.09 GB/tok`) and only 6 GQA KV layers (`12 KiB/tok` `FP16`, `6.375 KiB/tok` `Q8_0`), slashing both decode bandwidth and 16K-context KV memory by an order of magnitude.

**Does `:mft-sdk` fine-tune `GGUF` files directly?**
No. The native C++17 `MobileFineTuner` engine inside `:mft-sdk` trains LoRA adapters on **SafeTensors** and **`MFTQ8`** base checkpoints using `ops::Adam` and saves standalone `.nsl1` delta files. `GGUF` models are served for inference over Kotlin's loopback `127.0.0.1` `llama.cpp` client.

**Are the 62 tok/s and 12-hour soak numbers from a real iQOO 16 device?**
No — they are calibrated analytical rooflines (`nosih_soc_profiles.json` / `verify.rs`, with a +7.37% SI/IEC mixing delta documented under [Numbers](#numbers)) and deterministic 4-node RC ODE `--dry-run` simulations (`soak.rs`). Live on-device testing uses the exact same `scripts/run_iqoo16_soak.sh` wrapper without `--dry-run`.

**Does the APK request "Display over other apps" (`SYSTEM_ALERT_WINDOW`)?**
No. Both the floating capsule overlay and the dual-layer Mosaic Redaction region capture tool draw inside Accessibility overlay windows.

**Can plugins escape the Linux PRoot sandbox?**
Script-enabled plugins (`.sh` tools declaring `run-scripts` or `rewrite-prompt`) execute directly under the Android app UID via `/system/bin/sh` — **outside** PRoot — which is flagged explicitly on install by `PluginDisclosure`. By contrast, general agent shell tasks run inside Alpine `3.22.7` PRoot with `libmikarun.so`'s seccomp-BPF filter and `--net off` by default.

---

## License

Root repository licensed under [MIT](https://www.google.com/search?q=LICENSE) (`Copyright (c) 2026 joungminsung`). Native fine-tuning modules (`:mft-sdk`, `native/mobilefinetuner/`) and `nosih-docgen` are licensed under [Apache-2.0](https://www.google.com/search?q=LICENSE-MOBILEFINETUNER); `nosih-tools` is dual-licensed `MIT OR Apache-2.0`.

NOSIH builds on three open-source projects credited in [THIRD\_PARTY\_NOTICES.md](https://www.google.com/search?q=THIRD_PARTY_NOTICES.md) and [licenses/THIRD\_PARTY\_NOTICES.md](https://www.google.com/search?q=licenses%2FTHIRD_PARTY_NOTICES.md) (with bundled GPL/LGPL runtime license texts under `licenses/`): [Mika](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Fwangzan101%2FMika) (Apache-2.0), [OpenPhoneUse](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Fjoungminsung%2Fopenphoneuse) (MIT), and [MobileFineTuner](https://www.google.com/search?q=https%3A%2F%2Fgithub.com%2Fmobilefinetuner%2FMobileFineTuner) (Apache-2.0).

&lt;sub&gt;Documentation note: &lt;code&gt;README.zh-CN.md&lt;/code&gt;, &lt;code&gt;README.ja.md&lt;/code&gt;, &lt;code&gt;README.ko.md&lt;/code&gt;, and &lt;code&gt;CITATION.cff&lt;/code&gt; currently remain legacy upstream OpenPhoneUse files and have not yet been translated for NOSIH &lt;code&gt;v2.0.0-nosih&lt;/code&gt;.&lt;/sub&gt;

## Star History

&lt;a href=&quot;https://www.star-history.com/#rmn2178/nosih&amp;amp;Date&quot;&gt;
  &lt;picture&gt;
    &lt;source media=&quot;(prefers-color-scheme: dark)&quot; srcset=&quot;https://api.star-history.com/svg?repos=rmn2178/nosih&amp;amp;type=Date&amp;amp;theme=dark&quot;&gt;
    &lt;source media=&quot;(prefers-color-scheme: light)&quot; srcset=&quot;https://api.star-history.com/svg?repos=rmn2178/nosih&amp;amp;type=Date&quot;&gt;
    &lt;img alt=&quot;Star History Chart&quot; src=&quot;https://api.star-history.com/svg?repos=rmn2178/nosih&amp;amp;type=Date&quot;&gt;
  &lt;/picture&gt;
&lt;/a&gt;
