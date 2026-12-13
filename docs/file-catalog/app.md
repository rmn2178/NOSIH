# NOSIH Android Application (`app/`)

[Back to Catalog Index](INDEX.md) | **616 files** | **106 groups** | **125,560 LOC** | **5.80 MB**

## Language Breakdown

| Language | Files | LOC | Size |
| --- | ---: | ---: | ---: |
| Kotlin | 555 | 122,901 | 5.51 MB |
| XML | 53 | 1,462 | 69.6 KB |
| Image Asset (PNG) | 4 | 0 | 185.6 KB |
| JSON | 2 | 999 | 37.4 KB |
| Gradle Kotlin DSL | 1 | 131 | 4.6 KB |
| ProGuard | 1 | 67 | 3.1 KB |

## Package & Subsystem Index

| Group / Package | Files | LOC | Size |
| --- | ---: | ---: | ---: |
| [Android Assets](#android-assets) | 1 | 864 | 26.8 KB |
| [Android Resources: res/drawable](#android-resources-resdrawable) | 28 | 251 | 11.8 KB |
| [Android Resources: res/drawable-night-nodpi](#android-resources-resdrawable-night-nodpi) | 2 | 0 | 102.0 KB |
| [Android Resources: res/drawable-nodpi](#android-resources-resdrawable-nodpi) | 2 | 0 | 83.6 KB |
| [Android Resources: res/layout](#android-resources-reslayout) | 6 | 592 | 23.4 KB |
| [Android Resources: res/mipmap-anydpi-v26](#android-resources-resmipmap-anydpi-v26) | 2 | 12 | 688 B |
| [Android Resources: res/values](#android-resources-resvalues) | 4 | 96 | 8.2 KB |
| [Android Resources: res/values-ko](#android-resources-resvalues-ko) | 1 | 43 | 3.2 KB |
| [Android Resources: res/values-night](#android-resources-resvalues-night) | 1 | 13 | 615 B |
| [Android Resources: res/xml](#android-resources-resxml) | 10 | 130 | 6.0 KB |
| [Module Root, Build & Manifest](#module-root-build--manifest) | 2 | 392 | 18.8 KB |
| [Package: com.nosih](#package-comnosih) | 3 | 1,045 | 45.9 KB |
| [Package: com.nosih.agent](#package-comnosihagent) | 44 | 8,066 | 422.1 KB |
| [Package: com.nosih.app](#package-comnosihapp) | 22 | 3,269 | 150.0 KB |
| [Package: com.nosih.assist](#package-comnosihassist) | 8 | 1,274 | 54.7 KB |
| [Package: com.nosih.auth](#package-comnosihauth) | 7 | 981 | 49.2 KB |
| [Package: com.nosih.backup](#package-comnosihbackup) | 1 | 898 | 35.2 KB |
| [Package: com.nosih.benchmark](#package-comnosihbenchmark) | 2 | 1,227 | 64.6 KB |
| [Package: com.nosih.bridge](#package-comnosihbridge) | 2 | 1,225 | 59.4 KB |
| [Package: com.nosih.cards](#package-comnosihcards) | 5 | 742 | 34.7 KB |
| [Package: com.nosih.chat](#package-comnosihchat) | 12 | 1,107 | 49.2 KB |
| [Package: com.nosih.compute](#package-comnosihcompute) | 3 | 2,681 | 123.8 KB |
| [Package: com.nosih.connectors](#package-comnosihconnectors) | 5 | 866 | 42.0 KB |
| [Package: com.nosih.context](#package-comnosihcontext) | 1 | 453 | 18.8 KB |
| [Package: com.nosih.diagnostics](#package-comnosihdiagnostics) | 1 | 351 | 17.3 KB |
| [Package: com.nosih.evolution](#package-comnosihevolution) | 7 | 3,153 | 141.2 KB |
| [Package: com.nosih.files](#package-comnosihfiles) | 5 | 926 | 40.4 KB |
| [Package: com.nosih.i18n](#package-comnosihi18n) | 2 | 57 | 2.1 KB |
| [Package: com.nosih.kg](#package-comnosihkg) | 4 | 1,678 | 68.3 KB |
| [Package: com.nosih.learn](#package-comnosihlearn) | 4 | 3,221 | 125.8 KB |
| [Package: com.nosih.llm](#package-comnosihllm) | 4 | 3,914 | 171.2 KB |
| [Package: com.nosih.mcp](#package-comnosihmcp) | 5 | 951 | 46.7 KB |
| [Package: com.nosih.memory](#package-comnosihmemory) | 6 | 906 | 40.5 KB |
| [Package: com.nosih.model](#package-comnosihmodel) | 9 | 1,899 | 89.6 KB |
| [Package: com.nosih.notify](#package-comnosihnotify) | 4 | 705 | 34.9 KB |
| [Package: com.nosih.overlay](#package-comnosihoverlay) | 9 | 1,634 | 66.6 KB |
| [Package: com.nosih.phone](#package-comnosihphone) | 30 | 4,082 | 191.0 KB |
| [Package: com.nosih.pocket](#package-comnosihpocket) | 1 | 612 | 21.6 KB |
| [Package: com.nosih.privacy](#package-comnosihprivacy) | 2 | 773 | 32.9 KB |
| [Package: com.nosih.proactive](#package-comnosihproactive) | 7 | 1,537 | 72.6 KB |
| [Package: com.nosih.risk](#package-comnosihrisk) | 1 | 310 | 17.7 KB |
| [Package: com.nosih.routine](#package-comnosihroutine) | 17 | 2,846 | 136.8 KB |
| [Package: com.nosih.screen](#package-comnosihscreen) | 4 | 401 | 17.7 KB |
| [Package: com.nosih.security](#package-comnosihsecurity) | 1 | 94 | 3.5 KB |
| [Package: com.nosih.sensor](#package-comnosihsensor) | 2 | 1,246 | 56.1 KB |
| [Package: com.nosih.service](#package-comnosihservice) | 11 | 2,152 | 95.6 KB |
| [Package: com.nosih.skills](#package-comnosihskills) | 1 | 308 | 13.6 KB |
| [Package: com.nosih.takeover](#package-comnosihtakeover) | 2 | 1,226 | 51.4 KB |
| [Package: com.nosih.taskengine](#package-comnosihtaskengine) | 6 | 4,354 | 177.2 KB |
| [Package: com.nosih.today](#package-comnosihtoday) | 2 | 239 | 10.9 KB |
| [Package: com.nosih.ui](#package-comnosihui) | 6 | 5,374 | 263.9 KB |
| [Package: com.nosih.ui.cards](#package-comnosihuicards) | 10 | 1,858 | 85.6 KB |
| [Package: com.nosih.ui.chat](#package-comnosihuichat) | 17 | 4,099 | 181.3 KB |
| [Package: com.nosih.ui.connectors](#package-comnosihuiconnectors) | 1 | 630 | 29.1 KB |
| [Package: com.nosih.ui.digest](#package-comnosihuidigest) | 1 | 406 | 20.0 KB |
| [Package: com.nosih.ui.fold](#package-comnosihuifold) | 2 | 427 | 19.3 KB |
| [Package: com.nosih.ui.home](#package-comnosihuihome) | 1 | 124 | 5.4 KB |
| [Package: com.nosih.ui.memory](#package-comnosihuimemory) | 1 | 499 | 22.6 KB |
| [Package: com.nosih.ui.routines](#package-comnosihuiroutines) | 3 | 1,054 | 53.6 KB |
| [Package: com.nosih.ui.settings](#package-comnosihuisettings) | 6 | 1,937 | 99.6 KB |
| [Package: com.nosih.ui.theme](#package-comnosihuitheme) | 3 | 596 | 23.3 KB |
| [Package: com.nosih.ui.usage](#package-comnosihuiusage) | 1 | 297 | 12.8 KB |
| [Package: com.nosih.ui.voice](#package-comnosihuivoice) | 3 | 613 | 26.5 KB |
| [Package: com.nosih.understand](#package-comnosihunderstand) | 12 | 1,866 | 86.9 KB |
| [Package: com.nosih.usage](#package-comnosihusage) | 1 | 160 | 6.9 KB |
| [Package: com.nosih.vdisplay](#package-comnosihvdisplay) | 7 | 6,492 | 269.8 KB |
| [Package: com.nosih.vision](#package-comnosihvision) | 1 | 1,135 | 49.7 KB |
| [Package: com.nosih.voice](#package-comnosihvoice) | 7 | 1,794 | 73.1 KB |
| [Package: com.nosih.widget](#package-comnosihwidget) | 18 | 2,400 | 107.5 KB |
| [Test Resources: understanding](#test-resources-understanding) | 1 | 135 | 10.5 KB |
| [Tests: com.nosih](#tests-comnosih) | 2 | 201 | 9.2 KB |
| [Tests: com.nosih.agent](#tests-comnosihagent) | 34 | 8,329 | 426.6 KB |
| [Tests: com.nosih.app](#tests-comnosihapp) | 21 | 1,045 | 43.8 KB |
| [Tests: com.nosih.assist](#tests-comnosihassist) | 3 | 543 | 21.4 KB |
| [Tests: com.nosih.auth](#tests-comnosihauth) | 6 | 1,565 | 70.7 KB |
| [Tests: com.nosih.cards](#tests-comnosihcards) | 6 | 493 | 25.1 KB |
| [Tests: com.nosih.chat](#tests-comnosihchat) | 11 | 998 | 46.2 KB |
| [Tests: com.nosih.compute](#tests-comnosihcompute) | 1 | 416 | 18.5 KB |
| [Tests: com.nosih.connectors](#tests-comnosihconnectors) | 3 | 500 | 23.8 KB |
| [Tests: com.nosih.files](#tests-comnosihfiles) | 3 | 422 | 17.0 KB |
| [Tests: com.nosih.i18n](#tests-comnosihi18n) | 1 | 37 | 949 B |
| [Tests: com.nosih.mcp](#tests-comnosihmcp) | 3 | 509 | 25.9 KB |
| [Tests: com.nosih.memory](#tests-comnosihmemory) | 6 | 545 | 24.5 KB |
| [Tests: com.nosih.model](#tests-comnosihmodel) | 6 | 1,233 | 62.6 KB |
| [Tests: com.nosih.notify](#tests-comnosihnotify) | 2 | 183 | 7.6 KB |
| [Tests: com.nosih.overlay](#tests-comnosihoverlay) | 4 | 415 | 18.3 KB |
| [Tests: com.nosih.phone](#tests-comnosihphone) | 20 | 2,312 | 103.8 KB |
| [Tests: com.nosih.privacy](#tests-comnosihprivacy) | 1 | 190 | 8.3 KB |
| [Tests: com.nosih.proactive](#tests-comnosihproactive) | 2 | 392 | 23.0 KB |
| [Tests: com.nosih.risk](#tests-comnosihrisk) | 2 | 381 | 18.0 KB |
| [Tests: com.nosih.routine](#tests-comnosihroutine) | 9 | 1,064 | 59.7 KB |
| [Tests: com.nosih.screen](#tests-comnosihscreen) | 3 | 303 | 15.1 KB |
| [Tests: com.nosih.security](#tests-comnosihsecurity) | 1 | 25 | 733 B |
| [Tests: com.nosih.service](#tests-comnosihservice) | 4 | 559 | 23.5 KB |
| [Tests: com.nosih.today](#tests-comnosihtoday) | 1 | 145 | 7.3 KB |
| [Tests: com.nosih.ui](#tests-comnosihui) | 1 | 65 | 3.4 KB |
| [Tests: com.nosih.ui.cards](#tests-comnosihuicards) | 1 | 47 | 1.4 KB |
| [Tests: com.nosih.ui.chat](#tests-comnosihuichat) | 10 | 1,491 | 58.9 KB |
| [Tests: com.nosih.ui.digest](#tests-comnosihuidigest) | 1 | 40 | 1.8 KB |
| [Tests: com.nosih.ui.fold](#tests-comnosihuifold) | 1 | 249 | 12.3 KB |
| [Tests: com.nosih.ui.settings](#tests-comnosihuisettings) | 1 | 57 | 2.7 KB |
| [Tests: com.nosih.ui.usage](#tests-comnosihuiusage) | 2 | 49 | 1.4 KB |
| [Tests: com.nosih.understand](#tests-comnosihunderstand) | 12 | 1,223 | 61.8 KB |
| [Tests: com.nosih.usage](#tests-comnosihusage) | 1 | 54 | 2.0 KB |
| [Tests: com.nosih.voice](#tests-comnosihvoice) | 3 | 1,384 | 52.7 KB |
| [Tests: com.nosih.widget](#tests-comnosihwidget) | 5 | 398 | 16.1 KB |

## Per-File Documentation

### Android Assets

_1 file · 864 LOC · 26.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/assets/nosih_soc_profiles.json` | JSON | 864 / 26.8 KB | `schema_version`, `generated_date`, `asset_purpose`, `target_flagship_model`, `soc_aliases`, `default_fallback_profile`, `profiles` | - | JSON configuration/data object with 7 top-level keys (schema_version, generated_date, asset_purpose, target_flagship_model, soc_aliases). |

### Android Resources: res/drawable

_28 files · 251 LOC · 11.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/res/drawable/ic_launcher_monochrome.xml` | XML | 15 / 884 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_stat_nosih.xml` | XML | 22 / 1.1 KB | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_stat_reminder.xml` | XML | 11 / 588 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_widget_add.xml` | XML | 10 / 345 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_widget_bell.xml` | XML | 10 / 494 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_widget_bolt.xml` | XML | 10 / 494 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_widget_clock.xml` | XML | 10 / 506 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_widget_dot.xml` | XML | 6 / 288 B | `<shape>` | `Android Drawable` | Android '&lt;shape&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_widget_edit.xml` | XML | 10 / 476 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_widget_home.xml` | XML | 10 / 345 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_widget_mic.xml` | XML | 10 / 516 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_widget_moon.xml` | XML | 10 / 506 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_widget_open.xml` | XML | 10 / 448 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_widget_play.xml` | XML | 10 / 324 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_widget_refresh.xml` | XML | 10 / 528 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_widget_reply.xml` | XML | 10 / 372 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_widget_search.xml` | XML | 10 / 558 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/ic_widget_spark.xml` | XML | 10 / 520 B | `<vector>` | `Android Drawable` | Android '&lt;vector&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/widget_preview_bar_bg.xml` | XML | 6 / 284 B | `<shape>` | `Android Drawable` | Android '&lt;shape&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/widget_preview_bg.xml` | XML | 6 / 305 B | `<shape>` | `Android Drawable` | Android '&lt;shape&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/widget_preview_dot.xml` | XML | 5 / 242 B | `<shape>` | `Android Drawable` | Android '&lt;shape&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/widget_preview_pill.xml` | XML | 6 / 282 B | `<shape>` | `Android Drawable` | Android '&lt;shape&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/widget_preview_pill_dark.xml` | XML | 6 / 280 B | `<shape>` | `Android Drawable` | Android '&lt;shape&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/widget_preview_progress.xml` | XML | 6 / 263 B | `<shape>` | `Android Drawable` | Android '&lt;shape&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/widget_preview_round.xml` | XML | 5 / 235 B | `<shape>` | `Android Drawable` | Android '&lt;shape&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/widget_preview_round_ink.xml` | XML | 5 / 233 B | `<shape>` | `Android Drawable` | Android '&lt;shape&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/widget_preview_tile.xml` | XML | 6 / 283 B | `<shape>` | `Android Drawable` | Android '&lt;shape&gt;' drawable/icon resource. |
| `app/src/main/res/drawable/widget_preview_track.xml` | XML | 6 / 265 B | `<shape>` | `Android Drawable` | Android '&lt;shape&gt;' drawable/icon resource. |

### Android Resources: res/drawable-night-nodpi

_2 files · 0 LOC · 102.0 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/res/drawable-night-nodpi/ic_launcher_background.png` | Image Asset (PNG) | 47.3 KB | - | `Binary / Asset` | PNG raster image asset (432x432 px) for UI/docs/branding. |
| `app/src/main/res/drawable-night-nodpi/ic_launcher_foreground.png` | Image Asset (PNG) | 54.7 KB | - | `Binary / Asset` | PNG raster image asset (432x432 px) for UI/docs/branding. |

### Android Resources: res/drawable-nodpi

_2 files · 0 LOC · 83.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/res/drawable-nodpi/ic_launcher_background.png` | Image Asset (PNG) | 36.2 KB | - | `Binary / Asset` | PNG raster image asset (432x432 px) for UI/docs/branding. |
| `app/src/main/res/drawable-nodpi/ic_launcher_foreground.png` | Image Asset (PNG) | 47.3 KB | - | `Binary / Asset` | PNG raster image asset (432x432 px) for UI/docs/branding. |

### Android Resources: res/layout

_6 files · 592 LOC · 23.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/res/layout/widget_preview_actions.xml` | XML | 219 / 9.1 KB | `<LinearLayout>` | - | XML document with root '&lt;LinearLayout&gt;'. |
| `app/src/main/res/layout/widget_preview_ask.xml` | XML | 31 / 1.2 KB | `<LinearLayout>` | - | XML document with root '&lt;LinearLayout&gt;'. |
| `app/src/main/res/layout/widget_preview_brief.xml` | XML | 83 / 3.2 KB | `<LinearLayout>` | - | XML document with root '&lt;LinearLayout&gt;'. |
| `app/src/main/res/layout/widget_preview_live.xml` | XML | 73 / 2.7 KB | `<LinearLayout>` | - | XML document with root '&lt;LinearLayout&gt;'. |
| `app/src/main/res/layout/widget_preview_memory.xml` | XML | 61 / 2.3 KB | `<LinearLayout>` | - | XML document with root '&lt;LinearLayout&gt;'. |
| `app/src/main/res/layout/widget_preview_routines.xml` | XML | 125 / 4.8 KB | `<LinearLayout>` | - | XML document with root '&lt;LinearLayout&gt;'. |

### Android Resources: res/mipmap-anydpi-v26

_2 files · 12 LOC · 688 B_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | XML | 6 / 344 B | `<adaptive-icon>` | `Android Drawable` | Android '&lt;adaptive-icon&gt;' drawable/icon resource. |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml` | XML | 6 / 344 B | `<adaptive-icon>` | `Android Drawable` | Android '&lt;adaptive-icon&gt;' drawable/icon resource. |

### Android Resources: res/values

_4 files · 96 LOC · 8.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/res/values/colors.xml` | XML | 13 / 615 B | `<resources>` | `Android Resources` | Android XML resources containing 10 colors. |
| `app/src/main/res/values/font_certs.xml` | XML | 32 / 4.1 KB | `<resources>` | `Android Resources` | Android XML resources containing 2 arrays. |
| `app/src/main/res/values/strings.xml` | XML | 43 / 3.2 KB | `<resources>` | `Android Resources` | Android XML resources containing 40 strings. |
| `app/src/main/res/values/themes.xml` | XML | 8 / 388 B | `<resources>` | `Android Resources` | Android XML resources containing 1 styles. |

### Android Resources: res/values-ko

_1 file · 43 LOC · 3.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/res/values-ko/strings.xml` | XML | 43 / 3.2 KB | `<resources>` | `Android Resources` | Android XML resources containing 39 strings. |

### Android Resources: res/values-night

_1 file · 13 LOC · 615 B_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/res/values-night/colors.xml` | XML | 13 / 615 B | `<resources>` | `Android Resources` | Android XML resources containing 10 colors. |

### Android Resources: res/xml

_10 files · 130 LOC · 6.0 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/res/xml/accessibility_config.xml` | XML | 11 / 604 B | `<accessibility-service>` | `Accessibility Config` | Android AccessibilityService XML capability & event filter configuration. |
| `app/src/main/res/xml/attachment_paths.xml` | XML | 5 / 221 B | `<paths>` | - | XML document with root '&lt;paths&gt;'. |
| `app/src/main/res/xml/network_security_config.xml` | XML | 22 / 1.1 KB | `<network-security-config>` | - | XML document with root '&lt;network-security-config&gt;'. |
| `app/src/main/res/xml/voice_interaction_service.xml` | XML | 6 / 359 B | `<voice-interaction-service>` | - | XML document with root '&lt;voice-interaction-service&gt;'. |
| `app/src/main/res/xml/widget_actions_info.xml` | XML | 16 / 764 B | `<appwidget-provider>` | - | XML document with root '&lt;appwidget-provider&gt;'. |
| `app/src/main/res/xml/widget_ask_info.xml` | XML | 14 / 619 B | `<appwidget-provider>` | - | XML document with root '&lt;appwidget-provider&gt;'. |
| `app/src/main/res/xml/widget_brief_info.xml` | XML | 14 / 625 B | `<appwidget-provider>` | - | XML document with root '&lt;appwidget-provider&gt;'. |
| `app/src/main/res/xml/widget_live_info.xml` | XML | 14 / 622 B | `<appwidget-provider>` | - | XML document with root '&lt;appwidget-provider&gt;'. |
| `app/src/main/res/xml/widget_memory_info.xml` | XML | 14 / 627 B | `<appwidget-provider>` | - | XML document with root '&lt;appwidget-provider&gt;'. |
| `app/src/main/res/xml/widget_routines_info.xml` | XML | 14 / 631 B | `<appwidget-provider>` | - | XML document with root '&lt;appwidget-provider&gt;'. |

### Module Root, Build & Manifest

_2 files · 392 LOC · 18.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/proguard-rules.pro` | ProGuard | 67 / 3.1 KB | `keep:kotlin.Metadata`, `keep:com.nosih.mft.NosihFineTuner`, `keep:com.nosih.mft.NosihFineTuner$**`, `keep:com.nosih.mft.**`, `keep:**`, `keep:**` | `R8/ProGuard` | ProGuard/R8 shrinking rules (24 -keep, 9 -dontwarn): Release builds are shrunk with R8 full mode to minimize DEX footprint and protect RAM headroom. |
| `app/src/main/AndroidManifest.xml` | XML | 325 / 15.7 KB | `<manifest>`, `activity:MainActivity`, `activity:AssistVoiceActivity`, `activity:RoutineRunActivity`, `activity:QuickAskActivity`, `service:NosihAccessibilityService`, `service:NosihVoiceService`, `service:NosihSessionService`, `service:StubRecognitionService`, `receiver:ReminderReceiver` (+2 more) | `AndroidManifest` | Android manifest declaring 26 permissions, 6 activities, 6 services, 14 receivers, 1 provider. |

### Package: com.nosih

_3 files · 1,045 LOC · 45.9 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/build.gradle.kts` | Gradle Kotlin DSL | 131 / 4.6 KB | `plugin:android.application`, `plugin:kotlin.compose`, `plugin:kotlin.serialization`, `plugin:aboutlibraries`, `namespace=com.nosih`, `appId=com.nosih.ai` | `Gradle`; modules: 3 (`:mft-sdk`, `:nosih-core`, `:nosih-engine`) | Android application Gradle build ('com.nosih.ai' / 'com.nosih') with 3 internal modules and 26 catalog dependencies. |
| `app/src/main/java/com/nosih/NosihApp.kt` | Kotlin | 126 / 5.3 KB | `class NosihApp`; fn: `onCreate`, `onConfigurationChanged`, `onTrimMemory`, `onLowMemory` | nosih-deps: 4 (`app.AppGraph`, `engine.NosihEngineApp`, `evolution.NightEvolutionScheduler`) | Unified NOSIH Application container. |
| `app/src/main/java/com/nosih/NosihRuntime.kt` | Kotlin | 788 / 36.0 KB | `object NosihRuntime`; fn: `init`, `setOperatingMode`, `activePipInput`, `replayRouteOnVirtualDisplay`, `wipeAll` | nosih-deps: 69 (`agent.AgentActionPolicy`, `agent.MultiStepTaskEngine`, `agent.ProactiveBriefingEngine`) | Process-wide NOSIH Personal Intelligence & Cross-App Agentic runtime graph. |

### Package: com.nosih.agent

_44 files · 8,066 LOC · 422.1 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/agent/ActionFact.kt` | Kotlin | 130 / 6.5 KB | `sealed class ActionFact`, `object Unknown`, `object Returned`, `object Read`, `object Failed`, `object Declined`, `object Permission`, `object ScreenUnavailable`, `object TargetChanged`, `object TargetMissing` (+10 more); fn: `detail`, `actionFact` | nosih-deps: 3 (`i18n.tr`, `phone.PhoneOutcome`, `phone.PhoneReply`) | User-facing results from the tool. Device facts omit private arguments and output; plan updates show their checklist. |
| `app/src/main/java/com/nosih/agent/AgentActionPolicy.kt` | Kotlin | 276 / 11.2 KB | `enum class AutonomyMode`, `enum class ActionRiskLevel`, `enum class PolicyDecisionKind`, `data class AgentActionRequest`, `data class PolicyDecision`, `data class PolicyAuditEntry`, `class AgentActionPolicy`; fn: `setMode`, `evaluate`, `toPromptPolicyDirective`, `classifyRisk` | nosih-deps: 1 (`privacy.PrivacyGuardian`) | Operating autonomy mode for NOSIH's Ask / Autonomous safety architecture. |
| `app/src/main/java/com/nosih/agent/AgentLoop.kt` | Kotlin | 927 / 48.2 KB | `sealed interface AgentEvent`, `data object Thinking`, `data class Acting`, `data class PlanUpdated`, `data class StepDetail`, `data class StepObserved`, `data class Log`, `data class TextDelta`, `data object TextReset`, `data object DeviceUse` (+14 more); fn: `post`, `drain`, `closeIfEmpty`, `close`, `pending`, `run`, `addOutput`, `annotate` (+5 more) | `Coroutines`; nosih-deps: 15 (`BuildConfig`, `cards.CardSpec`, `chat.ForgottenMemory`) | Core turn-based agent execution loop, streaming AgentEvent model, and mid-run SteeringQueue for orchestrating model calls and tool invocations. |
| `app/src/main/java/com/nosih/agent/AgentPrompt.kt` | Kotlin | 226 / 26.0 KB | `enum class AnswerLength`, `data class Personalization`, `object AgentPrompt`; fn: `build`, `memoryNote` | nosih-deps: 3 (`i18n.Lang`, `i18n.tr`, `memory.MemoryRanker`) | How long answers should be (settings "말투와 호칭"); [verbosity] is sent as the request's text.verbosity. |
| `app/src/main/java/com/nosih/agent/ConfirmPolicyGate.kt` | Kotlin | 43 / 2.2 KB | `object ConfirmPolicy`, `class ConfirmPolicyGate`; fn: `asks`, `forClaim`, `confirm`, `ask`, `handToUser` | `Coroutines`; nosih-deps: 1 (`risk.RiskCategory`) | The confirmations Settings "메시지 보내기 전 확인" can switch off: SEND (messages, mail, posts) and CHANGE (alarm, wallpaper). MONEY, SECURITY and DELETE are the user's own always-confirm s... |
| `app/src/main/java/com/nosih/agent/ConnectorTools.kt` | Kotlin | 43 / 1.9 KB | `interface ConnectorTools`, `class ConnectorModule`; fn: `handles`, `call`, `run` | `Coroutines`; nosih-deps: 1 (`model.ToolSpec`) | Tools from connected services (MCP servers, Google) for one run. Their names never clash with the built-in tools ('mcp__…', 'gmail_…', 'drive_…'). Results are third-party content (... |
| `app/src/main/java/com/nosih/agent/ControlsModule.kt` | Kotlin | 143 / 7.3 KB | `class ControlsModule`; fn: `run`, `volumeLabel` | `Coroutines`; nosih-deps: 7 (`model.ToolSpec`, `phone.ControlsTool`, `phone.MediaAction`) | flashlight / set_volume / media_control / device_status: quick controls done in one call through public Android APIs, with no screen work. None asks for confirmation (each is harml... |
| `app/src/main/java/com/nosih/agent/DeviceController.kt` | Kotlin | 94 / 4.8 KB | `enum class GlobalAction`, `enum class SettleKind`, `data class ScreenMark`, `data class AppInfo`, `class ServiceUnavailableException`, `class ScreenInterruptedException`, `interface DeviceController`; fn: `snapshot`, `screenshot`, `canCaptureScreen`, `markedScreenshot`, `tap`, `longPress`, `click`, `swipe` (+17 more) | `Coroutines`; nosih-deps: 3 (`screen.Bounds`, `screen.ScreenSnapshot`, `screen.UiNode`) | Device automation abstraction layer defining screen capture, gesture dispatch, global Android actions, settle semantics, and installed-app discovery. |
| `app/src/main/java/com/nosih/agent/DeviceInfoModule.kt` | Kotlin | 62 / 2.4 KB | `data class BatteryStatus`, `fun interface BatteryProvider`, `class DeviceInfoModule`; fn: `read`, `of`, `run` | `Coroutines`; nosih-deps: 1 (`model.ToolSpec`) | The battery as the phone reports it. |
| `app/src/main/java/com/nosih/agent/FileModule.kt` | Kotlin | 242 / 12.1 KB | `class FileModule`; fn: `run`, `trashSummary`, `parseTrash` | `Coroutines`; nosih-deps: 5 (`files.FileToolException`, `files.FileTools`, `i18n.tr`) | The file tools, mapped onto [FileTools]; 'trash_files' goes through the DELETE confirmation first. Offered even without the all-files permission ([files] null): a call then says th... |
| `app/src/main/java/com/nosih/agent/FixedSend.kt` | Kotlin | 51 / 2.7 KB | `data class FixedSend`; fn: `matches`, `isHeader` | nosih-deps: 1 (`screen.CompressedScreen`) | A routine's saved message: with "확인 없이 보내기" on, a SEND may skip the confirm card only when the live screen is a chat with exactly this recipient [to] and its message field holds ex... |
| `app/src/main/java/com/nosih/agent/Helper.kt` | Kotlin | 223 / 11.6 KB | `class Helper`, `data class Result`; fn: `run`, `sendBackUnrun`, `scrollsIn`, `withoutClaim`, `output`, `cut` | `Coroutines`; nosih-deps: 6 (`model.InputItem`, `model.ModelClient`, `model.ModelException`) | The fast helper behind the main model's 'delegate' tool: a lighter model (Luna) does one mechanical, bounded piece of phone work — scrolling a list and collecting its items, paging... |
| `app/src/main/java/com/nosih/agent/MarkLayout.kt` | Kotlin | 47 / 2.3 KB | `object MarkLayout`, `class Box`, `class Tag`; fn: `overlaps`, `textSize`, `place` | - | Where the Set-of-Mark labels of a marked screenshot go: an outline around each element and a small numbered tag at one of its corners, the first corner whose tag covers no tag alre... |
| `app/src/main/java/com/nosih/agent/MemoryModule.kt` | Kotlin | 217 / 11.3 KB | `class MemoryAccess`, `class MemoryModule`; fn: `run` | `Coroutines`; nosih-deps: 11 (`chat.ConversationSearch`, `chat.ForgottenMemory`, `chat.MemoryRef`) | What a run may do with memory. [store] null = memory is off (no memory tools at all); [allowRemember] false (settings "대화에서 자동으로 기억" off, or a card-button run) leaves out remember,... |
| `app/src/main/java/com/nosih/agent/MessagingModule.kt` | Kotlin | 140 / 7.5 KB | `class MessagingAccess`, `class MessagingModule`; fn: `run` | `Coroutines`; nosih-deps: 6 (`cards.PermissionCard`, `model.ToolSpec`, `phone.MessagingReply`) | Notification and text-message tools a run may use; a null part leaves its tools out. |
| `app/src/main/java/com/nosih/agent/ModelRetry.kt` | Kotlin | 90 / 5.2 KB | `object ModelRetry`; fn: `usageLimit`, `contextOverflow`, `shouldRetry`, `delayMs`, `call`, `message` | `Coroutines`; nosih-deps: 3 (`i18n.tr`, `model.ModelException`, `model.ModelFailure`) | When and how long to retry a failed model call; shared by the main loop and the delegate helper. |
| `app/src/main/java/com/nosih/agent/MultiStepTaskEngine.kt` | Kotlin | 1,082 / 52.1 KB | `data class WorkflowStepTemplate`, `data class MultiStepWorkflowTemplate`, `data class WorkflowAutomationRule`, `enum class StepExecutionStatus`, `data class StepExecutionResult`, `data class WorkflowRunState`, `class MultiStepTaskEngine`; fn: `requestPauseAfterCurrentStep`, `registerAutomationRule`, `revokeAutomationRule`, `workflowForPreset`, `evaluateResearchWebAccess`, `saveLocalResearchReport`, `listSavedResearchReports`, `saveCustomWorkflow` (+8 more) | `Coroutines`; nosih-deps: 12 (`NosihRuntime`, `core.workspace.AtomicFiles`, `privacy.NosihOperatingMode`) | Reusable 2-to-8-step cross-application workflow template registry and sequential execution engine with 6-state encrypted checkpointing, fail-closed user approval / automation-rule... |
| `app/src/main/java/com/nosih/agent/PeopleModule.kt` | Kotlin | 118 / 5.6 KB | `class PeopleModule`; fn: `run` | `Coroutines`; nosih-deps: 6 (`cards.PermissionCard`, `model.ToolSpec`, `phone.CallLogTool`) | recent_calls / add_contact; a null part leaves its tool out. Saving a contact is CHANGE-confirmed through [gate], except when the user typed that very number, name and email themse... |
| `app/src/main/java/com/nosih/agent/PermissionNote.kt` | Kotlin | 9 / 397 B | `object PermissionNote`; fn: `text` | nosih-deps: 1 (`i18n.tr`) | The tool-result note telling the model a permission card is in the chat. The button name follows the app language. |
| `app/src/main/java/com/nosih/agent/PhoneModule.kt` | Kotlin | 316 / 16.7 KB | `class PhoneAccess`, `class PhoneModule`; fn: `run` | `Coroutines`; nosih-deps: 27 (`cards.LatLng`, `cards.PermissionCard`, `i18n.tr`) | Phone data tools a run may use; a null part leaves its tool out. [now] is for remind_at's "HH:mm". |
| `app/src/main/java/com/nosih/agent/PhoneToolSpecs.kt` | Kotlin | 171 / 8.8 KB | `object PhoneToolSpecs` | nosih-deps: 1 (`model.ToolSpec`) | [PhoneModule]'s tools, kept apart from its logic because the descriptions are long. |
| `app/src/main/java/com/nosih/agent/PlanModule.kt` | Kotlin | 63 / 3.0 KB | `class PlanModule`; fn: `run` | `Coroutines`; nosih-deps: 4 (`chat.PlanItem`, `chat.PlanRevision`, `chat.PlanStatus`) | update_plan: the agent's own checklist for a long task. The model writes the steps and marks them as it goes; the plan stays in its context as a tool result (screens are cut to dig... |
| `app/src/main/java/com/nosih/agent/PointRisk.kt` | Kotlin | 97 / 5.5 KB | `object PointRisk`, `class Verdict`; fn: `radiusPx`, `judge` | nosih-deps: 6 (`i18n.tr`, `risk.RiskCategory`, `risk.RiskGuard`) | The risk of touching a point when no labeled element names it — a coordinate tap, an unlabeled index tap, the start of a swipe ("밀어서 결제"). Judged on the live screen: the deepest el... |
| `app/src/main/java/com/nosih/agent/ProactiveBriefingEngine.kt` | Kotlin | 97 / 4.0 KB | `data class PersonalBriefing`, `class ProactiveBriefingEngine`; fn: `generateBriefing` | `Coroutines`; nosih-deps: 3 (`context.ContextIntelligenceEngine`, `evolution.NightEvolutionEngine`, `kg.SqliteKnowledgeGraphStore`) | Offline proactive personal briefing synthesizer combining authorized local calendar, memory, notification, and sensor signals into daily summaries. |
| `app/src/main/java/com/nosih/agent/ReplyModule.kt` | Kotlin | 189 / 9.3 KB | `class ReplyModule`; fn: `run` | `Coroutines`; nosih-deps: 7 (`cards.CardJson`, `cards.CardParse`, `cards.CardSpec`) | show_card and finish: what the user reads at the end of a run. [lastLocation] is this run's get_location fix, which measures a places card that has no center of its own. |
| `app/src/main/java/com/nosih/agent/RiskJudge.kt` | Kotlin | 122 / 6.8 KB | `object RiskJudge`, `data class Judgment`, `object RiskCombine`; fn: `judges`, `fromArgs`, `str`, `combine`, `rank` | nosih-deps: 2 (`risk.RiskCategory`, `risk.RiskMatch`) | The AI half of the risk gate (Settings "AI 안전 검사"), judged inline: the model that acts says, in the same call, what a tap, long press, typing or swipe on another app's control will... |
| `app/src/main/java/com/nosih/agent/RouteRecorder.kt` | Kotlin | 180 / 9.0 KB | `class RouteRecorder`, `data class Recorded`; fn: `loopSeen`, `step`, `route`, `fill`, `fillValue` | nosih-deps: 2 (`model.InputItem`, `screen.CompressedScreen`) | Turns a run's actions into a route: a 'batch' template the next run can replay in one step (see docs/superpowers/specs/2026-12-08-app-routes-design.md). Elements are named by their... |
| `app/src/main/java/com/nosih/agent/RouteReplay.kt` | Kotlin | 96 / 4.7 KB | `object RouteReplay`; fn: `run`, `error` | `Coroutines`; nosih-deps: 4 (`memory.AppRouteStore`, `model.InputItem`, `model.ToolSpec`) | run_route: replays a saved route as one 'batch' through the executor, so every risk check and confirmation works as in a batch the model wrote. A replay that stops counts against t... |
| `app/src/main/java/com/nosih/agent/RoutineModule.kt` | Kotlin | 130 / 7.3 KB | `class RoutineAccess`, `class RoutineModule`; fn: `run` | `Coroutines`; nosih-deps: 12 (`cards.PermissionCard`, `cards.RoutineCard`, `i18n.tr`) | What make_routine may use. [places] geocodes a place name; [memories] are searched first for a PLACE memory ("회사는 강남구 테헤란로 152"). [permissionFor] is the first permission the routin... |
| `app/src/main/java/com/nosih/agent/ScreenJournal.kt` | Kotlin | 85 / 4.8 KB | `class ScreenJournal`, `class Visit`; fn: `revisit`, `loopRefusal`, `exactPrint`, `fingerprint`, `withNote`, `digest` | nosih-deps: 1 (`screen.CompressedScreen`) | Where the run has been. Only the newest screen is sent in full, so without this a step cannot tell that it has seen a screen before. An older screen keeps a one-line [digest] inste... |
| `app/src/main/java/com/nosih/agent/ScreenToolSpecs.kt` | Kotlin | 218 / 10.5 KB | `object ScreenToolSpecs` | nosih-deps: 1 (`model.ToolSpec`) | JSON schema tool specifications for on-screen Android UI automation actions exposed to the agent model. |
| `app/src/main/java/com/nosih/agent/ScreenWatch.kt` | Kotlin | 30 / 1.4 KB | `data class QuickSettle`, `data class ScreenWatch`, `object Speculation` | - | How a quick settle ended ([how], for the step timing log) and how many more ms the full settle could have waited ([remainingMs]). Within that window a late change of the screen res... |
| `app/src/main/java/com/nosih/agent/StepNoteModule.kt` | Kotlin | 36 / 1.6 KB | `class StepNoteModule`; fn: `run` | `Coroutines`; nosih-deps: 1 (`model.ToolSpec`) | note_outcome: the one place the model can say what it saw after an action whose outcome the app could not confirm. The loop reads the sentence from the call itself ([StepObservatio... |
| `app/src/main/java/com/nosih/agent/StepObservations.kt` | Kotlin | 104 / 5.0 KB | `class StepObservations`, `data class Pending`; fn: `open`, `clear`, `refresh`, `transferTo`, `accept` | nosih-deps: 2 (`model.InputItem.FunctionCall`, `screen.CompressedScreen`) | One model's opportunity to describe the screen returned by a specific action in this run. |
| `app/src/main/java/com/nosih/agent/StepProgress.kt` | Kotlin | 51 / 2.3 KB | `class StepProgress`; fn: `start`, `recordFact`, `complete`, `accept`, `requestInput` | `Coroutines`; nosih-deps: 2 (`i18n.tr`, `model.InputItem`) | Main and helper actions share row IDs. Only the main model is sent a reference. |
| `app/src/main/java/com/nosih/agent/StepTimings.kt` | Kotlin | 82 / 3.0 KB | `data class StepTimings`, `class ToolClock`; fn: `format`, `reset`, `settled`, `shot`, `read` | - | Where one agent step's time went, logged to logcat ("Nosih") to find what makes screen control slow. Model: [firstByteMs] (response headers), [firstOutputMs] (first output item or... |
| `app/src/main/java/com/nosih/agent/ToolArgs.kt` | Kotlin | 48 / 2.2 KB | `class ArgException`; fn: `prim`, `str`, `int`, `bool`, `num`, `strings`, `requireStr`, `requireInt` (+1 more) | - | A tool argument of the wrong type or missing. An [IllegalArgumentException], as the dispatchers expect. |
| `app/src/main/java/com/nosih/agent/ToolExecutor.kt` | Kotlin | 1,513 / 82.3 KB | `data class ToolResult`, `class StepFail`, `class ProgressDeliveryFailed`, `class StaleTarget`, `class WithheldScreen`, `class ToolExecutor`, `class ScreenRead`, `class CallContext`, `class ScreenModule`, `data class TapTarget` (+5 more); fn: `withActionFacts`, `markThirdParty`, `userSaid`, `userFixedSend`, `userAskedDelete`, `userAskedCall`, `userAskedAlarm`, `userAskedTimer` (+17 more) | `Coroutines`; nosih-deps: 18 (`cards.CardSpec`, `chat.ForgottenMemory`, `chat.MemoryRef`) | Central agent tool dispatcher enforcing privacy boundaries, screen-freshness validation, user confirmation gates, and structured action facts. |
| `app/src/main/java/com/nosih/agent/ToolModule.kt` | Kotlin | 86 / 4.4 KB | `interface ToolModule`, `interface ToolContext`, `class ToolDeps`; fn: `handles`, `run`, `recordFact`, `settled` | `Coroutines`; nosih-deps: 3 (`files.FileTools`, `model.ToolSpec`, `screen.CompressedScreen`) | A family of tools the agent can call: it declares their specs and runs their calls. The executor offers the specs of every module in [ToolRegistry] order and routes each call to th... |
| `app/src/main/java/com/nosih/agent/ToolRegistry.kt` | Kotlin | 32 / 1.5 KB | `object ToolRegistry`; fn: `modules` | - | The agent's tool modules, in the order their tools appear in the model's tool list. That list is part of the prompt and its cache (pinned by ToolSpecsPinTest), so reordering it cos... |
| `app/src/main/java/com/nosih/agent/ToolSchema.kt` | Kotlin | 53 / 2.0 KB | fn: `schema`, `prop`, `enumProp`, `obj`, `arr`, `str`, `num` | - | A tool's parameters: always lists required, even when empty. |
| `app/src/main/java/com/nosih/agent/TwoFingerGesture.kt` | Kotlin | 22 / 1.1 KB | `sealed class TwoFingerGesture`, `data class Rotation`, `data class Swipe` | - | A fitted display-space gesture. The risk check and the dispatcher use the same contact positions. |
| `app/src/main/java/com/nosih/agent/UserGate.kt` | Kotlin | 14 / 473 B | `interface UserGate`; fn: `confirm`, `ask`, `handToUser` | `Coroutines`; nosih-deps: 1 (`risk.RiskCategory`) | Interactive human-in-the-loop gate interface for user approvals, clarifying questions, handoffs, and sensitive action confirmations. |
| `app/src/main/java/com/nosih/agent/UserModule.kt` | Kotlin | 68 / 3.2 KB | `class UserModule`; fn: `run` | `Coroutines`; nosih-deps: 1 (`model.ToolSpec`) | ask_user and hand_to_user: the run waits on the user through [gate]. |

### Package: com.nosih.app

_22 files · 3,269 LOC · 150.0 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/app/AgentEventReducer.kt` | Kotlin | 34 / 1.9 KB | fn: `withLine`, `reduce` | nosih-deps: 4 (`agent.AgentEvent`, `i18n.tr`, `overlay.AgentPhase`) | Appends [line], keeping only the most recent lines the dock can show. |
| `app/src/main/java/com/nosih/app/AgentRunner.kt` | Kotlin | 1,023 / 49.4 KB | `enum class Source`, `class AgentRunner`, `class RunState`, `class EndOfRun`, `class RunMessages`, `class NoServiceException`, `data class ProgressLine`; fn: `trigger`, `allowed`, `messageIsThirdParty`, `usesHistory`, `historyTainted`, `trustsUserAuthorized`, `answerFromNotification`, `send` (+8 more) | `Coroutines`; nosih-deps: 48 (`BuildConfig`, `NosihRuntime`, `agent.AgentEvent`) | Where a message came from. ASSIST (side-button sheet) looks at the screen first and shows the overlay from the start. CARD is a result-card button: its text was not written by the... |
| `app/src/main/java/com/nosih/app/AppGraph.kt` | Kotlin | 258 / 11.0 KB | `object AppGraph`; fn: `init`, `wipeAll`, `expiredConversations`, `voiceLanguageNow`, `dictationWaitNow` | `Coroutines`; nosih-deps: 11 (`chat.ChatRepository`, `chat.Retention`, `chat.SqliteChatRepository`) | Process-wide singletons, initialised once from NosihApp.onCreate. |
| `app/src/main/java/com/nosih/app/ChatUserGate.kt` | Kotlin | 88 / 3.1 KB | `sealed interface ChatCard`, `data class Confirm`, `data class Ask`, `data class HandOff`, `class ChatUserGate`, `class Pending`; fn: `belongsTo`, `answer`, `confirm`, `ask`, `handToUser` | `Coroutines`; nosih-deps: 2 (`agent.UserGate`, `risk.RiskCategory`) | A question card shown in the chat screen; the same shapes as the overlay's DockCard. |
| `app/src/main/java/com/nosih/app/CompatibleEndpoints.kt` | Kotlin | 86 / 4.7 KB | `object CompatibleEndpoints`, `data class Preset`, `sealed interface Parsed`, `data class Ok`, `data object Invalid`, `data object NeedsHttps`; fn: `parse`, `displayHost` | - | The "OpenAI-compatible" provider ([AuthMode.COMPATIBLE]): any server that speaks Chat Completions, reached at a base URL the user enters or picks from [PRESETS]. Plain http is allo... |
| `app/src/main/java/com/nosih/app/ConversationStart.kt` | Kotlin | 48 / 2.5 KB | `data class StoredUserMessage`, `object ConversationStart`; fn: `storeUserMessage`, `markInterrupted` | `Coroutines`; nosih-deps: 3 (`chat.Attachment`, `chat.ChatRepository`, `chat.MessageRole`) | Where a run's user message landed. |
| `app/src/main/java/com/nosih/app/DailySummary.kt` | Kotlin | 132 / 5.9 KB | `object DailySummary`, `object QuietChannel`, `class DailySummaryReceiver`; fn: `nextAt`, `text`, `schedule`, `post`, `log`, `pick`, `onReceive` | `Coroutines`; nosih-deps: 6 (`i18n.tr`, `notify.Notifier`, `notify.Taps`) | Settings "오늘 요약 받기": once a day at the chosen time, a notification counting the day's notifications by digest group ("답장 필요 2 · 돈 나간 것 1 · …"); tapping it opens Today. One inexact... |
| `app/src/main/java/com/nosih/app/FullWipe.kt` | Kotlin | 96 / 4.6 KB | `object FullWipe`; fn: `run`, `runParts`, `resultText` | `Coroutines`; nosih-deps: 9 (`NosihRuntime`, `chat.ChatDb`, `chat.ChatDbSchema`) | Settings "모든 데이터 지우기", all of it in one place and off the main thread: conversations, the notification history, nudges and typed asks, usage counts, routines with their reminders,... |
| `app/src/main/java/com/nosih/app/ModelBackend.kt` | Kotlin | 78 / 3.7 KB | `sealed interface ModelBackend`, `object NosihLocal`, `class OpenAi`, `class Claude`, `class Chat`; fn: `client`, `chosenBackend` | `Coroutines`; nosih-deps: 9 (`NosihRuntime`, `auth.ApiKeyAuth`, `auth.SettingsPlanStore`) | Where a run's model calls go, as the settings say (see [AgentRunner.resolveBackend]); [client] builds one. |
| `app/src/main/java/com/nosih/app/ModelProviders.kt` | Kotlin | 172 / 9.1 KB | `object ModelProviders`; fn: `endpoint`, `compatibleEndpoint`, `secretName`, `modelPref`, `defaultModel`, `lightModel`, `upgrades`, `presets` (+11 more) | `Coroutines`; nosih-deps: 3 (`i18n.tr`, `model.ChatCompletionsClient`, `model.ClaudeClient`) | What each [AuthMode] (the model provider) brings: where its key and chosen model are kept, its model ids. |
| `app/src/main/java/com/nosih/app/ModelUpgrade.kt` | Kotlin | 44 / 2.1 KB | `object ModelUpgrade`; fn: `newest` | - | Finds a newer model of the same family in a provider's own list, so a default follows new releases without an app update. A family is the id with its version numbers taken out ("gp... |
| `app/src/main/java/com/nosih/app/OverlaySession.kt` | Kotlin | 222 / 10.3 KB | `class OverlaySession`, `object LiveDeviceController`; fn: `confirm`, `ask`, `handToUser`, `engage`, `update`, `addLine`, `release`, `releaseTouches` (+25 more) | `Coroutines`; nosih-deps: 20 (`agent.AgentEvent`, `agent.AppInfo`, `agent.DeviceController`) | The overlay side of one run. Nothing is shown and no touches are blocked until [engage]; once engaged, [release] always gives touches back and hides the overlay, whatever happened. |
| `app/src/main/java/com/nosih/app/PlanPause.kt` | Kotlin | 22 / 1.0 KB | `object PlanPause`; fn: `until`, `holds` | - | After the ChatGPT plan's usage limit ([com.nosih.model.ModelException.PLAN_USAGE_LIMIT]), automatic requests on the plan (routines, briefs, the briefing's weather, side-button sugg... |
| `app/src/main/java/com/nosih/app/ReadAloud.kt` | Kotlin | 128 / 4.5 KB | `object ReadAloud`; fn: `speak`, `stop`, `shutdown`, `onStart`, `onDone`, `onError`, `onStop`, `plain` | - | "소리 내어 읽기": replies read with the system text-to-speech, one at a time (a new one replaces the last). The engine starts on first use; text asked for before it is ready is spoken on... |
| `app/src/main/java/com/nosih/app/ReturnPolicy.kt` | Kotlin | 44 / 2.3 KB | `enum class RunOutcome`, `object ReturnPolicy`; fn: `shouldReturn`, `needsFallback`, `fallbackText` | nosih-deps: 1 (`i18n.tr`) | How a run ended. |
| `app/src/main/java/com/nosih/app/RoutingUserGate.kt` | Kotlin | 19 / 729 B | `class RoutingUserGate`; fn: `confirm`, `ask`, `handToUser` | `Coroutines`; nosih-deps: 2 (`agent.UserGate`, `risk.RiskCategory`) | Sends each request to the overlay while it is up, and to the chat screen otherwise. |
| `app/src/main/java/com/nosih/app/RunMemoryPolicy.kt` | Kotlin | 53 / 1.9 KB | `data class RunMemoryPolicy`; fn: `access`, `of` | nosih-deps: 3 (`agent.MemoryAccess`, `chat.ConversationSearch`, `memory.MemoryStore`) | What one run may do with memory, from the settings and where the message came from. Kept pure so the rules are tested: memory off turns everything off (prompt block, every memory t... |
| `app/src/main/java/com/nosih/app/RunSlot.kt` | Kotlin | 41 / 1.4 KB | `class RunSlot`; fn: `claim`, `release` | - | The one-run-at-a-time slot. [claim] marks the slot running and records the run's token in one atomic step, and [release] frees it only for the token that holds it, so an old run's... |
| `app/src/main/java/com/nosih/app/RunSteps.kt` | Kotlin | 60 / 2.3 KB | `class RunSteps`, `class Action`; fn: `append`, `result`, `observed`, `finish` | nosih-deps: 2 (`chat.StepLog`, `i18n.tr`) | The run and steer() share these rows. Publish under the same lock so live snapshots stay in order. |
| `app/src/main/java/com/nosih/app/ScreenAwake.kt` | Kotlin | 43 / 1.7 KB | `class ScreenAwake`; fn: `hold`, `release` | - | Keeps the screen on while a run operates the device: with a short screen timeout the screen would otherwise turn off while the model thinks, and a dark screen reads empty and takes... |
| `app/src/main/java/com/nosih/app/SettingsStore.kt` | Kotlin | 540 / 24.3 KB | `enum class AuthMode`, `enum class ReasoningEffort`, `enum class ThemeMode`, `enum class AssistAction`, `enum class ControlSpeed`, `enum class FontSize`, `enum class UnfoldedLayout`, `enum class ScreenContent`, `enum class VoiceLanguage`, `data class QuietHours` (+1 more); fn: `contains`, `providerKey`, `setCompatibleBaseUrl`, `setProviderKey`, `markNotificationsAsked`, `claimPlanWelcome`, `setPlanPausedUntil`, `readSecret` (+33 more) | `Coroutines`; nosih-deps: 5 (`NosihRuntime`, `agent.AnswerLength`, `agent.Personalization`) | Encrypted DataStore-backed persistence layer for NOSIH model providers, authentication modes, reasoning budgets, theme, voice, and privacy preferences. |
| `app/src/main/java/com/nosih/app/TimedUserGate.kt` | Kotlin | 38 / 1.4 KB | `class TimedUserGate`; fn: `confirm`, `ask`, `handToUser` | `Coroutines`; nosih-deps: 2 (`agent.UserGate`, `risk.RiskCategory`) | A routine run's gate: the user may not be looking, so each question first calls [onWaiting] (a "확인이 필요해요" notification) and an unanswered one ends after [timeoutMs] as a refusal, s... |

### Package: com.nosih.assist

_8 files · 1,274 LOC · 54.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/assist/AssistSend.kt` | Kotlin | 86 / 4.0 KB | `sealed interface SubmitResult`, `data object Empty`, `data class Blocked`, `data object Sent`, `class AssistSender`; fn: `recentConversation`, `targetConversation`, `assistBlocker`, `shouldListenOnOpen`, `submit` | nosih-deps: 3 (`app.AssistAction`, `chat.Conversation`, `i18n.tr`) | The conversation the sheet's "이어서" chip offers: the most recently updated one, or null when there is none. |
| `app/src/main/java/com/nosih/assist/AssistSuggestions.kt` | Kotlin | 114 / 5.8 KB | `data class AssistSuggestion`, `data class AssistSuggestions`, `object AssistSuggester`; fn: `input`, `suggest`, `parse` | `Coroutines`; nosih-deps: 3 (`i18n.Lang`, `model.InputItem`, `model.ModelClient`) | One row of board AssistSheet: [label] is shown, [prompt] is what is sent when the user taps it, [hint] the grey detail. |
| `app/src/main/java/com/nosih/assist/AssistVoiceActivity.kt` | Kotlin | 156 / 6.0 KB | `class AssistVoiceActivity`; fn: `onCreate`, `onUserLeaveHint`, `onStop`, `onSaveInstanceState`, `onDestroy` | nosih-deps: 7 (`app.AppGraph`, `app.FontSize`, `app.ThemeMode`) | Voice input for windows that cannot host it themselves: the assistant sheet's 🎤 (the sheet hides and starts this) and the overlay dock's 🎤. Shows a compact in-app listening sheet (... |
| `app/src/main/java/com/nosih/assist/NosihSession.kt` | Kotlin | 747 / 32.7 KB | `object AssistSession`, `class NosihSession`, `data object WholeFieldIntoView`, `class WholeFieldIntoViewNode`; fn: `currentBlocker`, `onCreate`, `onCreateContentView`, `onShow`, `hide`, `onHide`, `onDestroy`, `onReceive` (+3 more) | `@Composable` `Coroutines`; nosih-deps: 26 (`app.AppGraph`, `app.AssistAction`, `app.FontSize`) | Android VoiceInteractionSession and Compose overlay sheet powering NOSIH's system-wide digital assistant invocation and speech capture. |
| `app/src/main/java/com/nosih/assist/NosihSessionService.kt` | Kotlin | 10 / 381 B | `class NosihSessionService`; fn: `onNewSession` | - | Creates one [NosihSession] per assistant invocation. |
| `app/src/main/java/com/nosih/assist/NosihVoiceService.kt` | Kotlin | 6 / 247 B | `class NosihVoiceService` | - | Makes NOSIH selectable as the default digital assistant (side button long-press); the UI is [NosihSession]. |
| `app/src/main/java/com/nosih/assist/StubRecognitionService.kt` | Kotlin | 24 / 772 B | `class StubRecognitionService`; fn: `onStartListening`, `onCancel`, `onStopListening` | - | Required by the voice-interaction-service declaration. NOSIH does no speech recognition of its own, so every request fails at once with ERROR_CLIENT. |
| `app/src/main/java/com/nosih/assist/VoiceBridge.kt` | Kotlin | 131 / 4.7 KB | `object VoiceBridge`, `class Request`; fn: `request`, `update`, `setExternalUi`, `heardAudio`, `deliver`, `interrupt`, `finishForRun`, `awaitIdle` | `Coroutines` | Hands a dock dictation back to its owner, even if the overlay or speech activity goes away first. |

### Package: com.nosih.auth

_7 files · 981 LOC · 49.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/auth/ApiKeyAuth.kt` | Kotlin | 14 / 550 B | `class ApiKeyAuth`; fn: `headers`, `onUnauthorized` | `Coroutines`; nosih-deps: 2 (`i18n.tr`, `model.ModelAuth`) | Bearer API-key implementation of ModelAuth for authenticating direct cloud or OpenAI-compatible inference endpoints. |
| `app/src/main/java/com/nosih/auth/AuthException.kt` | Kotlin | 8 / 445 B | `class AuthException` | - | Login or token failure. [status] is the HTTP code from the token endpoint, or null (network, parsing). [code] is the token endpoint's error code when it gave one (e.g. invalid_gran... |
| `app/src/main/java/com/nosih/auth/JwtClaims.kt` | Kotlin | 65 / 2.8 KB | `object JwtClaims`, `object JwtSignature`; fn: `claims`, `verifies` | - | Reads JWT payload claims without verifying the signature; [JwtSignature] does that. |
| `app/src/main/java/com/nosih/auth/LoopbackLogin.kt` | Kotlin | 111 / 5.4 KB | `data class OAuthTokenSet`, `object OAuthTokenEndpoint`, `object LoopbackLogin`; fn: `toString`, `expiresSoon`, `post`, `revoke`, `run` | `@Serializable` `Coroutines`; nosih-deps: 1 (`i18n.tr`) | Tokens from a standard OAuth token endpoint. [expiresAt] is epoch seconds, null when the server gave no lifetime. |
| `app/src/main/java/com/nosih/auth/LoopbackServer.kt` | Kotlin | 155 / 7.2 KB | `class LoopbackServer`; fn: `open`, `close`, `awaitCode`, `awaitCallback` | `Coroutines`; nosih-deps: 2 (`i18n.Lang`, `i18n.tr`) | One-shot HTTP server on 127.0.0.1 that waits for the OAuth redirect to [path] (default '/auth/callback'). Other paths (e.g. favicon) get a 404 and are ignored. [port] 0 picks a fre... |
| `app/src/main/java/com/nosih/auth/Pkce.kt` | Kotlin | 30 / 1.1 KB | `data class PkceCodes`, `object Pkce`; fn: `toString`, `generate`, `challengeOf`, `state` | - | RFC 7636 PKCE verifier and SHA-256 code-challenge generator for OAuth 2.0 authorization flows. |
| `app/src/main/java/com/nosih/auth/PlanAuth.kt` | Kotlin | 598 / 31.8 KB | `object PlanConfig`, `data class PlanTokens`, `data class PlanRegistration`, `interface PlanStore`, `class SettingsPlanStore`, `class PlanTokenClient`, `class PlanAuth`, `class PlanLogin`, `object PlanModels`; fn: `authorizeUrl`, `toString`, `label`, `load`, `save`, `registrations`, `saveRegistration`, `forgetRegistration` (+11 more) | `@Serializable` `Coroutines`; nosih-deps: 4 (`app.SettingsStore`, `i18n.tr`, `model.ModelAuth`) | OAuth 2.0 subscription-plan authentication configuration, token models, dynamic registration, and secure token persistence contracts. |

### Package: com.nosih.backup

_1 file · 898 LOC · 35.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/backup/NosihBackupEngine.kt` | Kotlin | 898 / 35.2 KB | `class NosihBackupException`, `enum class BackupCategory`, `data class NosihBackupEntry`, `data class NosihBackupManifest`, `data class ExportedKgNode`, `data class ExportedKgEdge`, `data class ExportedKnowledgeGraphSnapshot`, `data class ExportedPrivacyRule`, `data class ExportedPrivacyRulesSnapshot`, `data class ExportedLoraCheckpointMeta` (+5 more); fn: `createBackup`, `inspectBackup`, `restoreBackup`, `listLocalBackups`, `defaultBackupFile` | `@Serializable`; nosih-deps: 4 (`core.workspace.AtomicFiles`, `kg.KgNodeType`, `kg.SqliteKnowledgeGraphStore`) | Passphrase-encrypted portable local backup and restore engine for NOSIH '.nosihbak' archives covering knowledge graph, skills, and preferences. |

### Package: com.nosih.benchmark

_2 files · 1,227 LOC · 64.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/benchmark/BuildersCupDemoOrchestrator.kt` | Kotlin | 589 / 31.9 KB | `enum class DemoStepStatus`, `data class BuildersCupDemoStep`, `data class BuildersCupDemoReport`, `class BuildersCupDemoOrchestrator`, `data class StepResult`; fn: `toMarkdown`, `runFullDemo`, `runPureJvmDemo` | `Coroutines`; nosih-deps: 31 (`compute.AdaptiveComputeOrchestrator`, `compute.ComputeDecision`, `compute.DeviceTelemetry`) | Execution status of a single step in the 10-step iQOO Builders Cup showcase. |
| `app/src/main/java/com/nosih/benchmark/NosihBenchmarkSuite.kt` | Kotlin | 638 / 32.7 KB | `data class LfmMobileBenchmarkResult`, `data class HeterogeneousHardwareBenchmarkResult`, `data class BenchmarkReport`, `class NosihBenchmarkSuite`; fn: `toSummaryLines`, `runAll` | `Coroutines`; nosih-deps: 19 (`compute.AdaptiveComputeOrchestrator`, `compute.ComputeDecision`, `compute.DeviceTelemetry`) | Dedicated **LFM2.5-8B-A1B (Q4_K_M GGUF MoE)** mobile latency, 16k context compression gate, and memory footprint audit captured by [NosihBenchmarkSuite]. |

### Package: com.nosih.bridge

_2 files · 1,225 LOC · 59.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/bridge/NosihCoreChatModelBridge.kt` | Kotlin | 318 / 13.1 KB | `class NosihCoreChatModelBridge`; fn: `complete`, `completeStreaming`, `toAppInputItems`, `toAppToolSpec`, `toCoreModelReply` | `Coroutines`; nosih-deps: 23 (`compute.AdaptiveComputeOrchestrator`, `compute.ComputeDecision`, `compute.ComputeTier`) | Bridge adapting NOSIH's strictly on-device [LocalOnDeviceModelClient] into ':nosih-core''s [StreamingChatModel] contract so ':nosih-core''s 'AgentLoop' runs 100% locally with: - ac... |
| `app/src/main/java/com/nosih/bridge/NosihCoreToolBridge.kt` | Kotlin | 907 / 46.3 KB | `class NosihCoreToolBridge`, `class PkgQueryTool`, `class PkgRememberTool`, `class ContextSnapshotTool`, `class PrivacyCheckTool`, `class NightEvolutionStatusTool`, `class WorkflowCatalogTool`; fn: `tools`, `promptSections`, `execute` | `Coroutines`; nosih-deps: 26 (`agent.AgentActionPolicy`, `agent.AgentActionRequest`, `agent.MultiStepTaskEngine`) | Exposes NOSIH's Personal Intelligence subsystems as first-class [ExternalAgentTool] implementations registered directly into ':nosih-core''s 'ToolRegistry' via 'toolDispatcher(...,... |

### Package: com.nosih.cards

_5 files · 742 LOC · 34.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/cards/CardActions.kt` | Kotlin | 176 / 9.5 KB | `sealed interface CardAction`, `data class Dial`, `data class Navigate`, `data class OpenUrl`, `data class CopyText`, `data class Prompt`, `data class SharePhotos`, `data class RequestPermission`, `object CardActions`, `object PermissionFlow` (+2 more); fn: `forPlace`, `openRoute`, `prepareAt`, `routeReminder`, `shareArrival`, `saveEvent`, `editEvent`, `findFreeTime` (+17 more) | nosih-deps: 1 (`i18n.tr`) | What a card button does. The app runs [Dial], [Navigate], [OpenUrl], [CopyText] and [RequestPermission] itself; anything that needs the agent (saving an event, sending, making an a... |
| `app/src/main/java/com/nosih/cards/CardJson.kt` | Kotlin | 156 / 8.4 KB | `sealed interface CardParse`, `data class Ok`, `data class Error`, `object CardJson`; fn: `parse`, `encodeList`, `decodeList`, `summary`, `domain` | nosih-deps: 2 (`i18n.tr`, `understand.DigestBucket`) | JSON parser and serializer for rich structured UI cards rendered in chat messages and emitted by the 'show_card' tool. |
| `app/src/main/java/com/nosih/cards/CardSpec.kt` | Kotlin | 350 / 14.1 KB | `sealed interface CardSpec`, `data class LatLng`, `data class Place`, `data class PlacesCard`, `data class RouteLeg`, `data class RouteDest`, `data class RouteCard`, `data class EventConflict`, `data class EventCard`, `data class PhotoFilter` (+13 more); fn: `validate`, `stage`, `isPhotoUri`, `isClock`, `parseIso` | `@Serializable`; nosih-deps: 1 (`understand.ParcelStage`) | A result card the model shows with 'show_card'. Stored with the assistant message as JSON whose 'kind' field names the subtype. [validate] returns null when the card can be drawn,... |
| `app/src/main/java/com/nosih/cards/CardStaleness.kt` | Kotlin | 28 / 1.2 KB | `object CardStaleness`, `data class CardAt`; fn: `superseded`, `promptsAllowed` | nosih-deps: 1 (`chat.ChatMessage`) | A card button's prompt names its card only by kind and position ("this event", "photos 1, 3", "item 2"), and the model reads it against the newest card of that kind. So a prompt bu... |
| `app/src/main/java/com/nosih/cards/RoutineCard.kt` | Kotlin | 32 / 1.5 KB | `data class RoutineCard`; fn: `validate`, `parsed` | `@Serializable`; nosih-deps: 3 (`routine.Routine`, `routine.RoutineJson`, `routine.RoutineParse`) | Made by make_routine, never by show_card: a routine preview (trigger, conditions, steps) with [루틴 저장]. [routine] is routine JSON in the model's form (no stored-only fields, so "확인... |

### Package: com.nosih.chat

_12 files · 1,107 LOC · 49.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/chat/Attachment.kt` | Kotlin | 109 / 4.3 KB | `enum class AttachmentKind`, `data class Attachment`, `object AttachmentsColumn`, `object AttachmentFiles`; fn: `image`, `text`, `title`, `encode`, `decode`, `resolve`, `delete`, `sweep` | `@Serializable`; nosih-deps: 1 (`i18n.tr`) | Chat message attachment data models, SQLite column encoding, and app-private image/text attachment file helpers. |
| `app/src/main/java/com/nosih/chat/CardsColumn.kt` | Kotlin | 78 / 3.2 KB | `object CardsColumn`, `data class Stored`; fn: `encode`, `decode` | `@Serializable`; nosih-deps: 3 (`cards.CardJson`, `cards.CardSpec`, `cards.SourceLink`) | 'messages.cards_json': the card array, plus at most one trailing '{"kind":"reply_extras",…}' element that holds [ReplyExtras]. [CardJson.decodeList] skips the unknown kind, so card... |
| `app/src/main/java/com/nosih/chat/ChatDb.kt` | Kotlin | 80 / 3.2 KB | `class ChatDb`; fn: `onConfigure`, `onCreate`, `onUpgrade`, `onOpen`, `get` | - | The one open helper for 'chat.db', shared by conversations, memories, app tips, search, and the Personal Knowledge Graph, so a single connection pool serves the file and every tabl... |
| `app/src/main/java/com/nosih/chat/ChatDbSchema.kt` | Kotlin | 195 / 10.2 KB | `object ChatDbSchema`; fn: `migrations` | - | Schema of the NOSIH personal intelligence database as plain SQL, testable on JVM SQLite. Preserves v2-v9 compatibility and introduces v10 for NOSIH: - Personal Knowledge Graph (kg_... |
| `app/src/main/java/com/nosih/chat/ChatExport.kt` | Kotlin | 88 / 4.1 KB | `object ChatExport`; fn: `json`, `fileName`, `saveToDownloads` | `Coroutines` | Settings "대화 내보내기": every conversation with its messages (text, steps, when, attached file names) as one JSON file in Downloads. Cards and memories are not included; the file is th... |
| `app/src/main/java/com/nosih/chat/ChatModels.kt` | Kotlin | 83 / 3.2 KB | `enum class MessageRole`, `data class StepLog`, `data class MemoryRef`, `data class ForgottenMemory`, `data class ReplyExtras`, `data class ChatMessage`, `data class Conversation` | `@Serializable`; nosih-deps: 3 (`cards.CardSpec`, `cards.SourceLink`, `i18n.tr`) | Core chat domain models including conversation threads, messages, tool step logs, memory references, and reply citation metadata. |
| `app/src/main/java/com/nosih/chat/ChatRepository.kt` | Kotlin | 82 / 3.4 KB | `interface ChatRepository`, `object StepsCodec`; fn: `conversations`, `messages`, `createConversation`, `addMessage`, `rename`, `delete`, `thirdPartySeen`, `markThirdPartySeen` (+2 more) | `Coroutines`; nosih-deps: 1 (`cards.CardSpec`) | Stored conversations. Flows re-emit after every write; [conversations] is newest-updated first. |
| `app/src/main/java/com/nosih/chat/ConversationSearch.kt` | Kotlin | 71 / 3.4 KB | `data class ConversationHit`, `fun interface ConversationSearch`, `object ConversationSearchSql`, `data class Row`, `object Snippets`, `class SqliteConversationSearch`; fn: `search`, `hits`, `around` | `Coroutines`; nosih-deps: 1 (`memory.MemoryText`) | A past conversation that mentions what was searched for; [at] is the matching message's local time. |
| `app/src/main/java/com/nosih/chat/HistoryBuilder.kt` | Kotlin | 108 / 4.9 KB | `object HistoryBuilder`, `class ImageBudget`; fn: `fileMark`, `build`, `userItem`, `load` | nosih-deps: 2 (`cards.CardJson`, `model.InputItem`) | Turns stored chat messages into model input, keeping the newest messages that fit a character budget. Attachments are sent in full (images, file text) only for the [RECENT_ATTACHME... |
| `app/src/main/java/com/nosih/chat/PlanRevision.kt` | Kotlin | 27 / 1.0 KB | `enum class PlanStatus`, `data class PlanItem`, `data class PlanRevision`; fn: `asStep` | nosih-deps: 1 (`i18n.tr`) | Structured multi-step plan status and revision models rendered inside live and persisted agent chat responses. |
| `app/src/main/java/com/nosih/chat/Retention.kt` | Kotlin | 27 / 1.3 KB | `object Retention`; fn: `cutoff`, `expired`, `prune` | `Coroutines` | Settings "대화 기록 보관": a conversation whose last message is older than the chosen days is deleted, with its messages and attachment files. Run once a day (AppGraph) and when the sett... |
| `app/src/main/java/com/nosih/chat/SqliteChatRepository.kt` | Kotlin | 159 / 7.0 KB | `class SqliteChatRepository`; fn: `conversations`, `messages`, `createConversation`, `addMessage`, `attachmentFiles`, `rename`, `delete`, `thirdPartySeen` (+1 more) | `Coroutines`; nosih-deps: 1 (`cards.CardSpec`) | [ChatRepository] on SQLite ('chat.db'). Each write bumps [version], which makes every open flow re-query. Deleting a conversation also deletes its attachment images from [attachmen... |

### Package: com.nosih.compute

_3 files · 2,681 LOC · 123.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/compute/AdaptiveComputeOrchestrator.kt` | Kotlin | 925 / 43.6 KB | `enum class ComputeTier`, `data class HardwareCapabilities`, `data class DeviceTelemetry`, `data class ComputeDecision`, `data class TelemetryHudState`, `class AdaptiveComputeOrchestrator`; fn: `selectAccelerator`, `setAcceleratorPreference`, `setKvCacheQuant`, `sampleTelemetry`, `evaluate`, `recordInferenceMetrics`, `recordContextBudget`, `hasLib` (+11 more) | nosih-deps: 3 (`llm.LlmModelProfile`, `llm.NosihModelEcosystem`, `mft.NosihFineTuner`) | NOSIH Adaptive Compute Orchestrator & Live Telemetry Governance Engine. |
| `app/src/main/java/com/nosih/compute/NpuAcceleratorBackend.kt` | Kotlin | 1,512 / 69.4 KB | `enum class AcceleratorPreference`, `enum class KvCacheQuantType`, `enum class NpuVendor`, `data class CpuCoreTopology`, `data class NpuProbeResult`, `data class HeterogeneousExecutionPlan`, `object NpuAcceleratorBackend`, `data class RouteAllocation`, `data class Quad`; fn: `formattedBadge`, `toLlamaCppCliArgs`, `toRuntimeEnvMap`, `isSm8975OrIqoo16`, `isSm8850OrIqoo15`, `isSm8735OrIqoo16s`, `probeNpu`, `findLib` (+5 more) | - | NOSIH Heterogeneous NPU / GPU / Big-Core CPU Discovery and Execution Planner. |
| `app/src/main/java/com/nosih/compute/SocProfileCatalog.kt` | Kotlin | 244 / 10.9 KB | `data class SocHardwareProfile`, `data class FlagshipModelSpec`, `object SocProfileCatalog`, `data class LoadedCatalog`; fn: `kvBytesPerToken`, `estimateKvCacheRamMb`, `resolve`, `loadFromAssets`, `currentOrNull`, `installForTesting`, `parseJson`, `resolveCached` | - | Hardware-calibrated SoC inference profile parsed from 'app/src/main/assets/nosih_soc_profiles.json'. |

### Package: com.nosih.connectors

_5 files · 866 LOC · 42.0 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/connectors/ConnectorStore.kt` | Kotlin | 87 / 3.2 KB | `data class GoogleConfig`, `class ConnectorStore`; fn: `toString`, `load`, `server`, `updateServers`, `updateServer`, `updateGoogle` | `@Serializable` `Coroutines`; nosih-deps: 2 (`auth.OAuthTokenSet`, `mcp.McpServer`) | The Google connector's settings: the user's own "Desktop app" OAuth client and, once connected, the tokens and the account's address. |
| `app/src/main/java/com/nosih/connectors/Connectors.kt` | Kotlin | 212 / 10.4 KB | `class Connectors`, `class RunTools`; fn: `forRun`, `addServer`, `login`, `setToken`, `setEnabled`, `removeServer`, `testServer`, `connectGoogle` (+4 more) | `Coroutines`; nosih-deps: 13 (`agent.ActionFact`, `agent.ConnectorTools`, `agent.ToolResult`) | The connectors: MCP servers the user added and the Google connector. [forRun] gives a run its connector tools (none when nothing is connected). [log] gets problems without any toke... |
| `app/src/main/java/com/nosih/connectors/GoogleApi.kt` | Kotlin | 230 / 11.9 KB | `class GoogleApiException`, `class GoogleApi`, `data class MailSummary`, `data class Mail`, `data class DriveFile`; fn: `searchMail`, `readMail`, `createDraft`, `sendDraft`, `profileEmail`, `searchDrive`, `readDriveText`, `truncateText` (+1 more) | `Coroutines`; nosih-deps: 11 (`agent.ToolResult`, `agent.UserGate`, `cards.DraftCard`) | A Google API call that failed; the message carries the HTTP code, never a token. |
| `app/src/main/java/com/nosih/connectors/GoogleAuth.kt` | Kotlin | 161 / 8.2 KB | `object GoogleOAuth`, `class GoogleAuth`; fn: `authorizeUrl`, `looksLikeClientId`, `connect`, `disconnect`, `accessToken` | `Coroutines`; nosih-deps: 4 (`auth.AuthException`, `auth.LoopbackLogin`, `auth.OAuthTokenEndpoint`) | Google's installed-app OAuth endpoints and the connector's scopes. |
| `app/src/main/java/com/nosih/connectors/GoogleTools.kt` | Kotlin | 176 / 8.4 KB | `class GoogleTools`; fn: `call`, `spec` | `Coroutines`; nosih-deps: 12 (`agent.ActionFact`, `agent.ToolResult`, `agent.UserGate`) | The Google connector's tools: gmail_search, gmail_read, gmail_draft, gmail_send, drive_search, drive_read_text. gmail_draft only saves a draft (and shows the draft card); gmail_sen... |

### Package: com.nosih.context

_1 file · 453 LOC · 18.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/context/ContextIntelligenceEngine.kt` | Kotlin | 453 / 18.8 KB | `data class UnansweredMessageSummary`, `data class CommitmentRecord`, `data class ContextSnapshot`, `class ContextIntelligenceEngine`; fn: `toCompactLine`, `toPromptBlock`, `attachSensorEngine`, `captureSnapshot`, `queryCommitments`, `queryUnansweredMessages` | `Coroutines`; nosih-deps: 12 (`NosihRuntime`, `chat.ChatDb`, `compute.AdaptiveComputeOrchestrator`) | On-device situational context & Message/Commitment Intelligence engine fusing time phase, power/thermal state, privacy-authorized topics & contacts, unanswered 1:1 messages, promis... |

### Package: com.nosih.diagnostics

_1 file · 351 LOC · 17.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/diagnostics/DeviceSelfCheckEngine.kt` | Kotlin | 351 / 17.3 KB | `enum class CheckStatus`, `data class SelfCheckItem`, `data class SelfCheckReport`, `class DeviceSelfCheckEngine`; fn: `toPlainText`, `runAllChecks` | `Coroutines`; nosih-deps: 17 (`compute.AdaptiveComputeOrchestrator`, `engine.nosih.NosihAgentBridge`, `evolution.NightSchedulePolicyStore`) | 12-point on-device self-diagnostic suite validating local LLM, NPU/GPU compute, encrypted PKG, LoRA runtime, privacy policies, and Android services. |

### Package: com.nosih.evolution

_7 files · 3,153 LOC · 141.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/evolution/EvolutionEvaluator.kt` | Kotlin | 127 / 4.8 KB | `data class EvolutionEvalReport`, `class EvolutionEvaluator`; fn: `evaluate` | `Coroutines`; nosih-deps: 3 (`kg.HybridMemoryRetriever`, `memory.Memory`, `memory.MemorySecrets`) | Continuous on-device evaluation engine measuring hybrid memory Recall@5, PII hygiene, and holdout quality gates during Night Evolution. |
| `app/src/main/java/com/nosih/evolution/NightDatasetBuilder.kt` | Kotlin | 351 / 15.4 KB | `enum class TrainingSignalType`, `data class ApprovedTrainingSignal`, `data class CompatibleModelSelection`, `data class NightTrainingSample`, `data class TokenizedBatch`, `object NightDatasetBuilder`; fn: `equals`, `hashCode`, `isCleanForLoraTraining`, `sanitizeStrictForTraining`, `selectCompatibleBaseModel`, `buildSamples`, `addUnique`, `tokenizeBatch` (+1 more) | nosih-deps: 4 (`kg.KgNode`, `memory.Confidence`, `memory.Memory`) | Feature 4 Stage 1 approved on-device personalization signal categories. |
| `app/src/main/java/com/nosih/evolution/NightEvolutionEngine.kt` | Kotlin | 733 / 32.7 KB | `data class ConsolidationDiff`, `data class EvolutionRunRecord`, `data class LearningHistorySummary`, `class NightEvolutionEngine`; fn: `getSchedulePolicy`, `updateSchedulePolicy`, `setPauseAllLearning`, `runCycle`, `learningHistorySummary`, `computeLearningStorageMb`, `recentRuns`, `clearHistory` | `Coroutines`; nosih-deps: 10 (`chat.ChatDb`, `compute.AdaptiveComputeOrchestrator`, `compute.ComputeTier`) | Five-stage overnight on-device consolidation and LoRA personalization coordinator with holdout validation, diff tracking, and rollback auditing. |
| `app/src/main/java/com/nosih/evolution/NightEvolutionWorker.kt` | Kotlin | 198 / 7.6 KB | `class NightEvolutionWorker`, `object NightEvolutionScheduler`; fn: `doWork`, `ensureNightly`, `applyPolicy`, `computeInitialDelayMillis`, `triggerImmediateDemo` | `Coroutines`; nosih-deps: 1 (`NosihRuntime`) | WorkManager background worker that executes NOSIH's Night Evolution Engine while respecting the user's [NightSchedulePolicy] (charging, idle, learning window, thermal, storage, ene... |
| `app/src/main/java/com/nosih/evolution/NightLoraTrainer.kt` | Kotlin | 784 / 34.5 KB | `data class AdapterVersionSnapshot`, `data class AdapterRollbackResult`, `data class NightLoraResult`, `class NightLoraTrainer`; fn: `latestCheckpointFile`, `currentAdapterVersion`, `listAdapterVersions`, `rollbackToPreviousAdapter`, `baseModelConfigFile`, `hasPretrainedBaseWeights`, `runOvernightLora`, `trainIsolatedAdapter` (+4 more) | nosih-deps: 3 (`compute.AdaptiveComputeOrchestrator`, `compute.ComputeDecision`, `mft.NosihFineTuner`) | On-device Night LoRA fine-tuning trainer powered by NosihFineTuner's native C++17 autograd engine with validation-loss rollback protection. |
| `app/src/main/java/com/nosih/evolution/NightSchedulePolicy.kt` | Kotlin | 252 / 10.9 KB | `enum class NightTriggerCondition`, `data class NightPolicyGateResult`, `data class NightSchedulePolicy`, `class NightSchedulePolicyStore`; fn: `fromWire`, `normalized`, `isWithinLearningWindow`, `isNetworkRetrievalAllowed`, `evaluateGate`, `load`, `update`, `setPauseAllLearning` (+1 more) | - | Charging / idle trigger condition for NOSIH Adaptive Night Intelligence (Concept Feature 5). |
| `app/src/main/java/com/nosih/evolution/PersonalizedStyleComparisonEngine.kt` | Kotlin | 708 / 35.2 KB | `enum class DemoPersona`, `data class StyleMetrics`, `data class PersonaAdapterOutcome`, `data class StyleDivergenceMetrics`, `data class StyleComparisonReport`, `class PersonalizedStyleComparisonEngine`; fn: `toMarkdownSummary`, `runComparison`, `runPureComparison`, `buildPersonaADataset`, `buildPersonaBDataset`, `evaluateStyleMetrics` | `Coroutines`; nosih-deps: 4 (`compute.AdaptiveComputeOrchestrator`, `compute.ComputeDecision`, `kg.LocalEmbedder`) | Two flagship user-approved personas for iQOO Builders Cup Demo #10 (Section 14 of NOSIH Concept): starting from the exact same frozen base model, two devices diverge into distinctl... |

### Package: com.nosih.files

_5 files · 926 LOC · 40.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/files/AttachmentStore.kt` | Kotlin | 303 / 13.5 KB | `class AttachmentStore`, `sealed interface Result`, `data class Added`, `data class Refused`; fn: `importImage`, `importCameraShot`, `cameraTarget`, `recentScreen`, `importDocument`, `loadImage`, `sweep`, `discard` (+2 more) | `Coroutines`; nosih-deps: 6 (`chat.Attachment`, `chat.AttachmentFiles`, `i18n.tr`) | Copies what the user attaches into app-private storage: images (album, camera, screen, PDF pages) as [ImageDownscaler]-sized JPEGs in 'files/attachments/&lt;uuid&gt;.jpg', so history thu... |
| `app/src/main/java/com/nosih/files/ExifReader.kt` | Kotlin | 24 / 770 B | `data class ExifInfo`, `interface ExifReader`, `class AndroidExifReader`; fn: `read` | - | Lightweight EXIF metadata reader abstraction extracting capture timestamps and camera models from local image attachments. |
| `app/src/main/java/com/nosih/files/FileTools.kt` | Kotlin | 515 / 22.7 KB | `class FileToolException`, `class FileTools`, `data class MoveResult`; fn: `listDir`, `search`, `walk`, `searchRecentDocuments`, `info`, `mkdir`, `move`, `moveMatching` (+7 more) | - | Sandbox-confined local file inspection, search, and read/write tools enforcing canonical root boundary checks against path traversal. |
| `app/src/main/java/com/nosih/files/ImageDownscaler.kt` | Kotlin | 35 / 1.5 KB | `object ImageDownscaler`; fn: `targetSize`, `sampleSize` | - | Size math for attached images: they are sent with the long edge at most [MAX_EDGE] px, as JPEG [JPEG_QUALITY]%. Pure, so the Android decoding around it stays thin. |
| `app/src/main/java/com/nosih/files/TextDecoding.kt` | Kotlin | 49 / 2.0 KB | `object TextDecoding`; fn: `bytesFor`, `decode` | - | Decodes the start of a text file the user attached. UTF-8 first; a UTF-16 BOM is honoured; when more than [BAD_RATIO] of the UTF-8 result is U+FFFD, Korean CP949 (a superset of EUC... |

### Package: com.nosih.i18n

_2 files · 57 LOC · 2.1 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/i18n/Lang.kt` | Kotlin | 33 / 1.3 KB | `object Lang`; fn: `update`, `isKorean`, `tr` | - | The app's language: English by default, Korean when the device language is Korean. |
| `app/src/main/java/com/nosih/i18n/Region.kt` | Kotlin | 24 / 782 B | `object Region`; fn: `update` | - | The device's region (ISO country, upper case), independent of the app language: things written by local services, such as parcel notifications, follow where the phone is, not which... |

### Package: com.nosih.kg

_4 files · 1,678 LOC · 68.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/kg/HybridMemoryRetriever.kt` | Kotlin | 381 / 15.8 KB | `data class HybridRetrievalResult`, `class HybridMemoryRetriever`; fn: `explainMemoryUsage`, `retrieve`, `indexOfOrAdd`, `explainMemory`, `rrf` | `Coroutines`; nosih-deps: 4 (`memory.Confidence`, `memory.Memory`, `memory.MemorySecrets`) | Hybrid on-device memory retriever fusing FTS4/BM25 lexical search, local dense cosine embeddings, and Personal Knowledge Graph multi-hop neighborhoods with full provenance & explai... |
| `app/src/main/java/com/nosih/kg/KnowledgeGraphModels.kt` | Kotlin | 177 / 5.9 KB | `enum class KgNodeType`, `enum class MemoryTier`, `data class KgNode`, `data class KgEdge`, `data class KgNeighborhood`, `data class VectorMatch`, `data class MemoryProvenance`, `data class KgStats`, `data class ExtractedTriple`; fn: `fromWire`, `toPromptContext`, `toCompactTag`, `formatTimestamp` | - | Data models for NOSIH's Personal Knowledge Graph nodes, weighted edges, extracted triples, memory tiers, multi-hop neighborhoods, and retrieval provenance/explainability. |
| `app/src/main/java/com/nosih/kg/LocalEmbedder.kt` | Kotlin | 310 / 10.8 KB | `object LocalEmbedder`; fn: `embed`, `embedInto`, `cosineSimilarity`, `dotProduct`, `cosineSimilarityBytes`, `toBytes`, `fromBytes` | - | Deterministic, zero-network on-device embedding engine. Combines signed word unigrams, character 3-grams (for multilingual/Indic/Korean morphology), and bigram features into an L2-... |
| `app/src/main/java/com/nosih/kg/SqliteKnowledgeGraphStore.kt` | Kotlin | 810 / 35.9 KB | `data class KgEdgeView`, `class SqliteKnowledgeGraphStore`; fn: `upsertNode`, `upsertEdge`, `upsertMemoryVector`, `vectorScores`, `vectorMatches`, `queryNeighborhood`, `edgesForNode`, `edgesForMemory` (+16 more) | nosih-deps: 5 (`chat.ChatDb`, `chat.ChatDbSchema`, `memory.Memory`) | SQLite-backed encrypted Personal Knowledge Graph and dense vector store with AES-256-GCM node summaries and multi-hop traversal. |

### Package: com.nosih.learn

_4 files · 3,221 LOC · 125.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/learn/NosihProactiveTriageStore.kt` | Kotlin | 480 / 18.1 KB | `enum class TriagePriority`, `data class NotificationTriageDecision`, `data class ProactiveDigestInput`, `data class ProactiveTriageStats`, `class NosihProactiveTriageStore`; fn: `ingestAndTriageNotification`, `recordUserFeedback`, `setContactRelation`, `deleteTopic`, `deleteContact`, `listTopics`, `listContacts`, `buildDigestInput` (+4 more) | nosih-deps: 20 (`core.proactive.ContactPool`, `core.proactive.ContactPoolData`, `core.proactive.ContactRelation`) | Encrypted local proactive notification triage store integrating TopicPool and ContactPool scoring with privacy-first PII scrubbing. |
| `app/src/main/java/com/nosih/learn/NosihRouteAndScreenMapStore.kt` | Kotlin | 940 / 37.1 KB | `object LearnPrivacySanitizer`, `data class RouteReplayCandidate`, `class NosihRouteStore`, `class NosihScreenMapStore`, `data class StoredAppKnowledgeDraft`, `data class StoredAppKnowledgeCatalog`, `class NosihAppKnowledgeStore`, `class NosihRouteAndScreenMapStore`; fn: `isPackagePermitted`, `containsSecret`, `redactText`, `redactAnchorTexts`, `sanitizeRoute`, `sanitizeArgsJson`, `sanitizeScreenGraph`, `parameterizeGoalAndSteps` (+26 more) | `@Serializable`; nosih-deps: 26 (`core.assembly.knownTools`, `core.assembly.legacyNames`, `core.learn.knowledge.AppKnowledgeDraft`) | Redaction and privacy guard shared by route, screen-map, and app-knowledge stores. Ensures passwords, OTPs, UPI PINs, Luhn card numbers, Aadhaar/PAN, and API tokens never persist t... |
| `app/src/main/java/com/nosih/learn/NosihTeachRuntime.kt` | Kotlin | 819 / 32.5 KB | `data class RecordedUserAction`, `data class CompiledTeachResult`, `data class NosihTeachUiState`, `enum class NosihTeachNoticeKind`, `data class NosihTeachNotice`, `class NosihTeachFiles`, `class NosihTeachRuntime`; fn: `load`, `save`, `clear`, `recover`, `offer`, `startTeaching`, `recordUserStep`, `onAccessibilityObservation` (+8 more) | `Coroutines`; nosih-deps: 30 (`core.assembly.knownToolNames`, `core.learn.replay.Anchors`, `core.learn.replay.Route`) | Lightweight user interaction captured during an active Teach-by-Demo session. Password fields and sensitive text are redacted immediately before entering the session trace. |
| `app/src/main/java/com/nosih/learn/SkillCrystallizationBridge.kt` | Kotlin | 982 / 38.1 KB | `data class StoredSkillMeta`, `data class StoredRevisionEntry`, `class NosihPersonalSkillStore`, `data class TracedToolStep`, `data class CompletedTaskTrace`, `data class AgentLoraTrajectory`, `data class CrystallizationOutcome`, `data class MemoryVsFineTuningStatus`, `class SkillCrystallizationBridge`; fn: `list`, `get`, `put`, `remove`, `update`, `pending`, `drafts`, `putPending` (+17 more) | `@Serializable`; nosih-deps: 18 (`core.learn.knowledge.FrontMatter`, `core.learn.replay.Route`, `core.learn.skills.PersonalSkill`) | Bridge persisting crystallized personal skills and tool-execution traces into NOSIH's file-backed PersonalSkills library. |

### Package: com.nosih.llm

_4 files · 3,914 LOC · 171.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/llm/GpuKvCacheOptimizer.kt` | Kotlin | 1,022 / 43.8 KB | `enum class KvCacheQuantType`, `enum class GpuComputeBackend`, `data class HybridKvArchitectureSpec`, `data class KvCacheBudget`, `data class PrefixCacheHints`, `class PromptPrefixCacheManager`, `data class GpuOffloadRecommendation`, `data class SpeculativeDraftPlan`, `object GpuKvCacheOptimizer`; fn: `toCompactLabel`, `compute`, `computeFullMatrix`, `toLlamaServerJsonHints`, `computePrefixSha256`, `evaluateAndRecord`, `reset`, `computeKvCacheBudget` (+6 more) | nosih-deps: 1 (`model.ToolSpec`) | NOSIH GPU Compute, KV-Cache Quantization, Prompt Prefix Cache & Speculative Decoding Optimizer. |
| `app/src/main/java/com/nosih/llm/LocalMultiModelOrchestrator.kt` | Kotlin | 655 / 28.1 KB | `data class PipelineStageTrace`, `data class MemoryUsageExplanation`, `data class ScreenshotPipelineResult`, `data class CompanionTurnResult`, `class LocalMultiModelOrchestrator`; fn: `inspectAllRoles`, `planRolesForRequest`, `enforceNetworkPolicy`, `executeScreenshotToReminderPipeline`, `converse`, `handleVoiceInterruption`, `explainLastMemoryUsage`, `resetConversation` | `Coroutines`; nosih-deps: 18 (`NosihRuntime`, `kg.HybridMemoryRetriever`, `kg.HybridRetrievalResult`) | Multi-model on-device orchestrator coordinating all 8 specialized NOSIH local roles, multi-stage visual/document pipelines, conversational AI companion turns, memory explainability... |
| `app/src/main/java/com/nosih/llm/LocalOnDeviceModelClient.kt` | Kotlin | 1,344 / 61.8 KB | `data class LocalLlmConfig`, `enum class RamHeadroomStatus`, `data class ContextBudgetAssessment`, `data class PrunedPromptResult`, `class ContextBudgetAdvisor`, `data class MemoryAttributionRecord`, `class LocalOnDeviceModelClient`, `data class NativeGenOutput`, `data class ParsedLoopbackChoice`; fn: `isStrictlyLoopback`, `forProfile`, `estimateTokens`, `estimateInputTokens`, `estimateTtftMs`, `evaluateRamHeadroom`, `adviseAndCompress`, `recommendAdaptiveMaxTokens` (+6 more) | `Coroutines`; nosih-deps: 15 (`compute.AdaptiveComputeOrchestrator`, `compute.ComputeDecision`, `compute.ComputeTier`) | Zero-cloud on-device LLM client enforcing loopback-only inference, 16k context budget pruning, hybrid memory RAG enrichment, and native LoRA dispatch. |
| `app/src/main/java/com/nosih/llm/ModelRegistryManager.kt` | Kotlin | 893 / 37.5 KB | `enum class SpecializedModelRole`, `data class LlmModelProfile`, `data class SpecializedModelSlot`, `data class SpecializedModelSlotStatus`, `object NosihModelEcosystem`, `data class LocalModelEntry`, `data class LoraAdapterSnapshot`, `class ModelRegistryManager`; fn: `fitsMemory`, `formatBillions`, `slotFor`, `selectBestLlmProfile`, `profileById`, `ensureDirectories`, `flagshipProfile`, `fallbackProfiles` (+16 more) | - | The 8 specialized local model slots in the NOSIH On-Device AI Ecosystem. Each slot runs strictly on-device with zero mandatory cloud dependency. |

### Package: com.nosih.mcp

_5 files · 951 LOC · 46.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/mcp/HttpCalls.kt` | Kotlin | 96 / 3.5 KB | `class TooLargeException`; fn: `callCancellable`, `readCapped`, `readPrefix`, `readLineCapped` | `Coroutines`; nosih-deps: 1 (`i18n.tr`) | A response larger than the caller's cap. |
| `app/src/main/java/com/nosih/mcp/McpClient.kt` | Kotlin | 322 / 15.7 KB | `data class McpTool`, `data class McpCallResult`, `class McpException`, `class McpClient`; fn: `listTools`, `callTool`, `reset`, `close`, `truncate` | `Coroutines`; nosih-deps: 2 (`i18n.tr`, `model.SseParser`) | One tool an MCP server offers. [inputSchema] is the server's JSON Schema for the arguments. [readOnly] and [destructive] are the server's 'annotations.readOnlyHint' / 'destructiveH... |
| `app/src/main/java/com/nosih/mcp/McpOAuth.kt` | Kotlin | 240 / 12.0 KB | `data class McpOAuthState`, `data class McpAuthEndpoints`, `class McpOAuth`; fn: `toString`, `login`, `refresh`, `discover`, `register`, `authorizeUrl`, `resource` | `@Serializable` `Coroutines`; nosih-deps: 5 (`auth.AuthException`, `auth.LoopbackLogin`, `auth.OAuthTokenEndpoint`) | An MCP server's OAuth client and tokens (stored encrypted with the server). |
| `app/src/main/java/com/nosih/mcp/McpRegistry.kt` | Kotlin | 261 / 14.2 KB | `data class ExposedTool`, `class McpRegistry`, `class Entry`, `object McpRisk`; fn: `client`, `tools`, `refresh`, `forget`, `isMcpTool`, `part`, `toolName`, `serverName` (+4 more) | `Coroutines`; nosih-deps: 3 (`i18n.tr`, `model.ToolSpec`, `risk.RiskCategory`) | An MCP tool as the model sees it: [exposedName] ('mcp__&lt;server&gt;__&lt;tool&gt;'), its spec, and the confirmation it needs. |
| `app/src/main/java/com/nosih/mcp/McpServer.kt` | Kotlin | 32 / 1.3 KB | `data class McpServer`, `enum class McpPreset`; fn: `toString` | `@Serializable`; nosih-deps: 1 (`i18n.tr`) | A connected MCP server. [name] is the short name in tool names ('mcp__&lt;name&gt;__&lt;tool&gt;'). [token] is a pasted bearer token; [oauth] the client and tokens from an OAuth login. Both ar... |

### Package: com.nosih.memory

_6 files · 906 LOC · 40.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/memory/AppRoutes.kt` | Kotlin | 68 / 2.8 KB | `data class AppRoute`, `interface AppRouteStore`, `object AppRoutes`; fn: `addRoute`, `topRoutes`, `route`, `routeResult`, `rank`, `note` | `Coroutines` | A flow that worked, kept to be replayed in one step (see docs/superpowers/specs/2026-12-08-app-routes-design.md). [actions] is a JSON array of 'batch' steps naming elements by labe... |
| `app/src/main/java/com/nosih/memory/AppTips.kt` | Kotlin | 66 / 3.2 KB | `data class AppTip`, `interface AppTipStore`, `object AppTips`; fn: `add`, `top`, `count`, `deleteAllTips`, `task`, `rank`, `steps`, `note` | `Coroutines` | How a device task was done in one app the last time it succeeded: [task] is a short summary of it (see [AppTips.task]; never the user's message verbatim), [steps] the actions that... |
| `app/src/main/java/com/nosih/memory/Memory.kt` | Kotlin | 119 / 4.5 KB | `enum class MemoryKind`, `enum class Confidence`, `data class Memory`, `data class NewMemory`, `data class AddResult`, `interface MemoryStore`; fn: `fromWire`, `observe`, `add`, `get`, `update`, `confirm`, `delete`, `deleteAll` (+6 more) | `Coroutines`; nosih-deps: 1 (`i18n.tr`) | What a memory is about; [wire] is the name the model uses, [label] the memory screen's tab. |
| `app/src/main/java/com/nosih/memory/MemoryRanker.kt` | Kotlin | 105 / 4.6 KB | `object MemoryText`, `object MemoryRanker`, `data class Scored`; fn: `terms`, `ftsQuery`, `score`, `rank`, `top`, `line`, `block` | - | Splitting Korean/English text into match terms, shared by memory ranking and the FTS queries. |
| `app/src/main/java/com/nosih/memory/MemorySecrets.kt` | Kotlin | 124 / 6.6 KB | `class SecretInMemoryException`, `object MemorySecrets`; fn: `refusal`, `check`, `isSafeForTraining` | nosih-deps: 1 (`i18n.tr`) | A memory refused because it holds a secret; the message says why (the model relays it to the user). |
| `app/src/main/java/com/nosih/memory/SqliteMemoryStore.kt` | Kotlin | 424 / 18.8 KB | `object MemorySql`, `data class MemoryInspectionRecord`, `class SqliteMemoryStore`; fn: `substring`, `likeArg`, `observe`, `observeOnce`, `add`, `get`, `update`, `confirm` (+14 more) | `Coroutines`; nosih-deps: 3 (`NosihRuntime`, `chat.ChatDb`, `chat.ChatDbSchema`) | The SQL of [SqliteMemoryStore]; the FTS lookups are exercised on plain SQLite in the schema tests. |

### Package: com.nosih.model

_9 files · 1,899 LOC · 89.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/model/ChatCompletionsClient.kt` | Kotlin | 425 / 19.6 KB | `class ChatCompletionsClient`, `data class Endpoint`, `class Accumulator`, `class PartialCall`; fn: `next`, `body`, `chunk`, `turn`, `listModels` | `Coroutines`; nosih-deps: 1 (`i18n.tr`) | An OpenAI-compatible Chat Completions backend: xAI (Grok), Google AI Studio (Gemini) and any server the user enters ([com.nosih.app.AuthMode.COMPATIBLE]); a blank API key sends no... |
| `app/src/main/java/com/nosih/model/ClaudeClient.kt` | Kotlin | 507 / 24.4 KB | `class ClaudeClient`, `class Part`, `class Listener`; fn: `next`, `messages`, `params`, `onNext`, `onComplete`, `result`, `parse`, `sdkClient` (+2 more) | `Coroutines`; nosih-deps: 1 (`i18n.tr`) | Claude through the Anthropic Messages API (official Java SDK), streamed. Function tools, images, hosted web search ('web_search_20260209') and prompt caching (system, tools and the... |
| `app/src/main/java/com/nosih/model/Conversation.kt` | Kotlin | 71 / 3.2 KB | `object Conversation`, `sealed interface Message`, `class Assistant`, `class User`, `sealed interface Part`, `data class Text`, `data class Context`, `data class Image`; fn: `group`, `assistant`, `user`, `context` | - | The input as alternating assistant and user messages, for the chat-style APIs (Claude Messages, Chat Completions). The agent loop appends a turn's calls one at a time, each followe... |
| `app/src/main/java/com/nosih/model/LocalFirstGuard.kt` | Kotlin | 89 / 3.8 KB | `object LocalFirstGuard`; fn: `isLoopbackUrl`, `enforceExternalAiAllowed`, `enforceWebSearchAllowed` | nosih-deps: 2 (`NosihRuntime`, `privacy.OutboundActionKind`) | Strict local-first runtime enforcement guard preventing silent cloud AI or web requests while NOSIH is operating in FULLY_OFFLINE or local-only mode. |
| `app/src/main/java/com/nosih/model/ModelClient.kt` | Kotlin | 26 / 897 B | `interface ModelClient`; fn: `next` | `Coroutines` | Unified coroutine ModelClient interface abstracting local on-device and remote streaming LLM providers for the agent loop. |
| `app/src/main/java/com/nosih/model/ModelTypes.kt` | Kotlin | 112 / 5.2 KB | `sealed interface InputItem`, `data class UserText`, `data class UserImage`, `data class AssistantText`, `data class DeveloperText`, `data class FunctionCall`, `data class FunctionOutput`, `data class Reasoning`, `data class ToolSpec`, `data class Usage` (+5 more); fn: `headers`, `onUnauthorized`, `onUsageLimit` | `Coroutines` | Canonical wire-agnostic LLM input items, JSON tool schemas, token usage counters, and parsed ModelTurn response types. |
| `app/src/main/java/com/nosih/model/OpenAiResponsesClient.kt` | Kotlin | 544 / 27.5 KB | `class OpenAiResponsesClient`, `class Listener`; fn: `next`, `output`, `ms`, `search`, `payload`, `retryAfterMs`, `duration`, `planFailure` | `Coroutines`; nosih-deps: 1 (`i18n.tr`) | Streaming HTTP client for OpenAI Responses and OpenAI-compatible inference endpoints supporting tool calls, reasoning budgets, and SSE deltas. |
| `app/src/main/java/com/nosih/model/SseParser.kt` | Kotlin | 51 / 1.6 KB | `data class SseEvent`, `class SseParser`; fn: `feed`, `reset` | - | Reusable line-oriented Server-Sent Events parser assembling multi-line SSE frames for streaming LLM responses. |
| `app/src/main/java/com/nosih/model/WebSearch.kt` | Kotlin | 74 / 3.4 KB | `data class WebSearchCall`, `data class Citation`, `object WebSearch`; fn: `parseCall`, `citations`, `stripMarks` | - | One hosted web search the model ran. [queries] is empty while the call is still in progress. |

### Package: com.nosih.notify

_4 files · 705 LOC · 34.9 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/notify/Notifier.kt` | Kotlin | 341 / 18.0 KB | `object Notifier`, `enum class Channel`; fn: `canPost`, `builder`, `post`, `cancel`, `open`, `result`, `manageUsageAction`, `cancelResult` (+5 more) | nosih-deps: 8 (`R`, `app.ChatCard`, `app.QuietChannel`) | Every notification NOSIH posts goes through here: one set of channels, one look (the app's mark as the status-bar icon, the accent colour, a timestamp) and a tap target for each ([... |
| `app/src/main/java/com/nosih/notify/NotifyActionReceiver.kt` | Kotlin | 140 / 6.7 KB | `class NotifyActionReceiver`; fn: `onReceive`, `signed` | nosih-deps: 6 (`app.AppGraph`, `app.Source`, `chat.MessageRole`) | The buttons of NOSIH's notifications ([Notifier]). Not exported, and every intent must carry a valid [LaunchToken] for its action and key as well, so only our own PendingIntents ac... |
| `app/src/main/java/com/nosih/notify/NotifyRoutes.kt` | Kotlin | 113 / 5.1 KB | `enum class AppScreen`, `sealed interface Tap`, `data class Conversation`, `data class Screen`, `object Taps`, `object NeedsOk`, `sealed interface Button`, `data object Approve`, `data object Deny`, `data class Option` (+1 more); fn: `result`, `routine`, `needsOk`, `inlineApprove`, `options`, `key`, `text`, `answer` (+3 more) | nosih-deps: 3 (`app.ChatCard`, `app.ChatUserGate`, `risk.RiskCategory`) | The app screens a notification can open besides a conversation (MainActivity maps them onto its own). |
| `app/src/main/java/com/nosih/notify/NotifyText.kt` | Kotlin | 111 / 5.0 KB | `object NotifyText`; fn: `plain`, `firstLine`, `clip`, `title` | - | An answer as a notification shows it. Replies are Markdown (ui/chat/Markdown), which the shade shows as raw text: '**', '#' and table pipes would read as noise. Lists and table row... |

### Package: com.nosih.overlay

_9 files · 1,634 LOC · 66.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/overlay/AgentUiState.kt` | Kotlin | 52 / 2.0 KB | `enum class AgentPhase`, `sealed interface DockCard`, `data class Confirm`, `data class Ask`, `data class HandOff`, `data class AgentUiState`; fn: `submitDockText`, `compactDock`, `koreanName` | nosih-deps: 2 (`i18n.tr`, `risk.RiskCategory`) | Live state models for the floating agent overlay dock, interactive confirmation/handoff cards, and user text submissions. |
| `app/src/main/java/com/nosih/overlay/HandoffBar.kt` | Kotlin | 145 / 6.6 KB | fn: `HandoffBar` | `@Composable`; nosih-deps: 6 (`i18n.tr`, `ui.theme.ButtonKind`, `ui.theme.PuButton`) | Two 48dp rows (the reason, then the actions) and the bar's padding. Placement reserves this much. |
| `app/src/main/java/com/nosih/overlay/HandoffPlacement.kt` | Kotlin | 102 / 4.6 KB | `data class HandoffControls`; fn: `handoffArea`, `handoffBarMaxHeight`, `handoffControls`, `visit`, `handoffBarTop`, `inOwnHalf`, `clearTop`, `place` | nosih-deps: 3 (`screen.Bounds`, `screen.ScreenSnapshot`, `screen.UiNode`) | Geometry solver positioning the floating human-handoff overlay bar clear of the soft keyboard and interactive app controls. |
| `app/src/main/java/com/nosih/overlay/HandoffWindows.kt` | Kotlin | 42 / 1.9 KB | `data class HandoffWindow`, `data class HandoffWindows`; fn: `controlsFrom`, `from` | nosih-deps: 2 (`screen.Bounds`, `screen.ScreenSnapshot`) | Window-layer metadata models representing visible Android windows and display bounds for overlay collision avoidance. |
| `app/src/main/java/com/nosih/overlay/OverlayLifecycleOwner.kt` | Kotlin | 39 / 1.5 KB | `class OverlayLifecycleOwner`; fn: `resume`, `pause`, `destroy` | - | Lets ComposeViews live in service-owned windows, which have no Activity to provide these owners. |
| `app/src/main/java/com/nosih/overlay/OverlayManager.kt` | Kotlin | 588 / 23.7 KB | `class OverlayManager`; fn: `onDisplayAdded`, `onDisplayRemoved`, `onDisplayChanged`, `show`, `hide`, `finishInput`, `destroy`, `setBlocking` (+5 more) | `Coroutines`; nosih-deps: 10 (`app.AppGraph`, `app.ThemeMode`, `assist.AssistVoiceActivity`) | Three accessibility-overlay windows, bottom to top: touch blocker, border glow, steering dock. All window mutations happen on the main thread. |
| `app/src/main/java/com/nosih/overlay/OverlayUi.kt` | Kotlin | 516 / 20.2 KB | fn: `BorderGlow`, `DockContent`, `send` | `@Composable`; nosih-deps: 14 (`i18n.tr`, `ui.chat.CardHeader`, `ui.chat.ConfirmDetails`) | The agent-activity blue stays the same in light and dark (OverlayRunning board). |
| `app/src/main/java/com/nosih/overlay/OverlayUserGate.kt` | Kotlin | 84 / 3.2 KB | `interface CardSink`, `class OverlayUserGate`, `class Pending`; fn: `setBlocking`, `confirm`, `ask`, `handToUser` | `Coroutines`; nosih-deps: 3 (`agent.ServiceUnavailableException`, `agent.UserGate`, `risk.RiskCategory`) | What [OverlayUserGate] needs from the overlay; [OverlayManager] implements it. |
| `app/src/main/java/com/nosih/overlay/TouchMarks.kt` | Kotlin | 66 / 2.8 KB | `data class TouchMark`; fn: `TouchMarks` | `@Composable` | One touch of the agent, in screen pixels: a tap or long press at (x, y), or a swipe to (x2, y2). |

### Package: com.nosih.phone

_30 files · 4,082 LOC · 191.0 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/phone/AlarmTool.kt` | Kotlin | 174 / 9.4 KB | `interface AlarmSource`, `class AlarmTool`; fn: `next`, `set`, `timer`, `inFront`, `alarmSummary`, `timerSummary`, `daysText`, `duration` | `Coroutines`; nosih-deps: 1 (`i18n.tr`) | The clock app's alarms and timers; Android's is [AndroidAlarmSource]. |
| `app/src/main/java/com/nosih/phone/AndroidControls.kt` | Kotlin | 153 / 6.9 KB | `class AndroidControlsSource`; fn: `torch`, `volumeFixed`, `maxVolume`, `volume`, `setVolume`, `ringer`, `setRinger`, `mediaKey` (+9 more) | - | The phone's torch, volumes, media buttons and state through public APIs: no runtime permission, no accessibility service. Only the network read needs a manifest permission (ACCESS_... |
| `app/src/main/java/com/nosih/phone/AndroidLocationSource.kt` | Kotlin | 61 / 2.5 KB | `class AndroidLocationSource`, `class Providers`; fn: `hasPermission`, `isEnabled`, `current`, `enabled`, `fineGranted`, `lastKnown` | `Coroutines` | LocationManager without Play services; which fix to use is [LocationPicker]'s choice. |
| `app/src/main/java/com/nosih/phone/AndroidMessaging.kt` | Kotlin | 224 / 9.9 KB | `object AndroidMessaging`, `class AndroidNotificationSource`, `class AndroidSmsSource`; fn: `access`, `accessEnabled`, `recent`, `dismiss`, `facts`, `analysisOn`, `canRead`, `canSend` (+3 more) | `Coroutines`; nosih-deps: 1 (`agent.MessagingAccess`) | The Android side of [MessagingAccess]. |
| `app/src/main/java/com/nosih/phone/AndroidPeople.kt` | Kotlin | 97 / 4.8 KB | `class AndroidCallLogSource`, `class AndroidContactWriter`; fn: `canRead`, `recent`, `canWrite`, `insert` | - | Permission-checked Android ContactsContract and CallLog data sources and contact-writing adapters for agent phone tools. |
| `app/src/main/java/com/nosih/phone/AndroidPersonalData.kt` | Kotlin | 207 / 10.5 KB | `class AndroidContactsSource`, `class AndroidCalendarSource`, `class AndroidAlarmSource`, `class AndroidCallSource`; fn: `hasPermission`, `search`, `canRead`, `canWrite`, `events`, `at`, `insert`, `next` (+6 more) | nosih-deps: 1 (`i18n.tr`) | Permission-gated Android providers reading local contacts, calendar events, SMS threads, and alarms for on-device context and tools. |
| `app/src/main/java/com/nosih/phone/AndroidPhone.kt` | Kotlin | 50 / 2.5 KB | `object AndroidPhone`; fn: `geocoder`, `access`, `declares` | nosih-deps: 5 (`BuildConfig`, `agent.PhoneAccess`, `cards.CardSpec`) | The Android side of [PhoneAccess]. One [Geocoder] per process, so Nominatim's one-a-second rule holds across runs. |
| `app/src/main/java/com/nosih/phone/AndroidPhotoSource.kt` | Kotlin | 175 / 7.7 KB | `class AndroidPhotoSource`; fn: `canRead`, `canReadLocation`, `rows`, `location`, `thumbnail`, `copyToAlbum`, `setWallpaper` | nosih-deps: 3 (`cards.LatLng`, `cards.isPhotoUri`, `files.ImageDownscaler`) | MediaStore photos: queries, EXIF locations of originals, thumbnails, album copies and the wallpaper. |
| `app/src/main/java/com/nosih/phone/CalendarTool.kt` | Kotlin | 220 / 10.9 KB | `data class CalendarEvent`, `interface CalendarSource`, `data class EventDraft`, `data class NormalEvent`, `object EventPreview`, `object Overlaps`, `class CalendarTool`; fn: `canRead`, `canWrite`, `events`, `insert`, `normalize`, `matches`, `find`, `list` (+1 more) | `Coroutines`; nosih-deps: 5 (`cards.CardSpec`, `cards.EventCard`, `cards.EventConflict`) | An event (instance) of the phone's calendars, in device-local time. All-day events run midnight to midnight. |
| `app/src/main/java/com/nosih/phone/CallLogTool.kt` | Kotlin | 109 / 5.0 KB | `enum class CallKind`, `data class CallEntry`, `interface CallLogSource`, `class CallLogTool`; fn: `canRead`, `recent`, `shownNumber` | nosih-deps: 1 (`i18n.tr`) | How a call ended up in the log; [wire] is the word the model reads. |
| `app/src/main/java/com/nosih/phone/CallTool.kt` | Kotlin | 87 / 3.9 KB | `interface CallSource`, `class CallTool`; fn: `canCall`, `call`, `inCall`, `confirmSummary` | `Coroutines`; nosih-deps: 1 (`i18n.tr`) | The phone's outgoing calls; Android's is [AndroidCallSource]. |
| `app/src/main/java/com/nosih/phone/CameraWorkflowBridge.kt` | Kotlin | 267 / 11.1 KB | `data class DocumentCaptureRequest`, `data class DocumentCaptureWorkflowOutcome`, `class CameraWorkflowBridge`; fn: `prepareSelfieCapture`, `completeSelfieCapture`, `prepareDocumentCapture`, `completeDocumentCapture`, `analyzeSharedDocumentUri` | `Coroutines`; nosih-deps: 9 (`files.ImageDownscaler`, `sensor.AndroidIntegrationBoundary`, `sensor.IntegrationTier`) | Authorized Level 1 APK camera capture request for a document photograph, paired with a FileProvider destination URI and safe cleanup metadata. |
| `app/src/main/java/com/nosih/phone/ConfirmGate.kt` | Kotlin | 59 / 3.1 KB | `sealed interface RunTrigger`, `data object Typed`, `data class CardButton`, `data object Other`, `enum class ConfirmKind`, `object ConfirmGate`; fn: `refusal` | nosih-deps: 2 (`cards.CardActions`, `i18n.tr`) | Who started the run; a write confirmed on a card (calendar_add / photos_album with confirmed=true) needs the user. |
| `app/src/main/java/com/nosih/phone/ContactAdder.kt` | Kotlin | 84 / 4.4 KB | `interface ContactWriter`, `class ContactAdder`; fn: `canWrite`, `insert`, `add`, `confirmSummary`, `sameNumber` | `Coroutines`; nosih-deps: 1 (`i18n.tr`) | Saving to the phone's contacts; Android's is [AndroidContactWriter]. |
| `app/src/main/java/com/nosih/phone/ContactsTool.kt` | Kotlin | 57 / 2.2 KB | `data class Contact`, `interface ContactsSource`, `class ContactsTool`; fn: `hasPermission`, `search`, `find` | nosih-deps: 1 (`i18n.tr`) | Platform-independent contacts lookup models and agent tool wrapper backed by AndroidContactsSource. |
| `app/src/main/java/com/nosih/phone/ControlsTool.kt` | Kotlin | 318 / 15.2 KB | `enum class VolumeStream`, `enum class RingerMode`, `enum class MediaAction`, `enum class TorchResult`, `enum class DndResult`, `sealed interface MediaRequest`, `data class Sent`, `data class Rejected`, `data class BatteryLevel`, `interface ControlsSource` (+1 more); fn: `of`, `requested`, `torch`, `volumeFixed`, `maxVolume`, `volume`, `setVolume`, `ringer` (+18 more) | - | A volume the user can set: [id] is the tool argument, [label] its name in replies. |
| `app/src/main/java/com/nosih/phone/Declared.kt` | Kotlin | 30 / 1.3 KB | `object Declared`; fn: `has` | - | The permissions this build's manifest asks for. Galaxy phones refuse to install an APK whose permissions look like a phishing app's (texts, calls, call log and contacts next to acc... |
| `app/src/main/java/com/nosih/phone/Geocoder.kt` | Kotlin | 210 / 9.4 KB | `data class GeoPlace`, `interface PlaceSearch`, `class Geocoder`, `class Cache`; fn: `search`, `get`, `put`, `bounds`, `reverse`, `onFailure`, `onResponse`, `s` | `Coroutines`; nosih-deps: 2 (`cards.LatLng`, `i18n.Lang`) | One geocoding hit; [distanceM] is from the search centre when one was given. |
| `app/src/main/java/com/nosih/phone/LocationPicker.kt` | Kotlin | 72 / 2.6 KB | `data class ProviderFix`, `interface LocationProviders`, `class LocationPicker`; fn: `enabled`, `fineGranted`, `lastKnown`, `current`, `pick` | `Coroutines` | One provider's fix and how old it is. |
| `app/src/main/java/com/nosih/phone/LocationTool.kt` | Kotlin | 90 / 3.6 KB | `data class LocationFix`, `interface LocationSource`, `sealed interface LocationReply`, `data class Ok`, `data object PermissionNeeded`, `data class Failed`, `class LocationTool`; fn: `hasPermission`, `isEnabled`, `current`, `get` | `Coroutines` | [ageS]: how old the fix is, in seconds (null when unknown). |
| `app/src/main/java/com/nosih/phone/MapsIntents.kt` | Kotlin | 69 / 3.1 KB | `object MapsIntents`, `data class Target`; fn: `appName`, `routeTarget`, `launchUri`, `route` | nosih-deps: 1 (`i18n.tr`) | Hands public-transport directions to an installed map app: Naver Map, then Kakao Map, then the Google Maps app, else Google Maps on the web. Used by card buttons ([route]) and the... |
| `app/src/main/java/com/nosih/phone/NosihNotificationListener.kt` | Kotlin | 176 / 7.3 KB | `class NosihNotificationListener`; fn: `onListenerConnected`, `onListenerDisconnected`, `onNotificationRemoved`, `onDestroy`, `onNotificationPosted`, `enabled`, `cancel` | nosih-deps: 1 (`NosihRuntime`) | Keeps a 7-day history of posted notifications for the digest ([NotificationStore]): only key, app, title, text and time. Skips this app's own, group summaries, ongoing and foregrou... |
| `app/src/main/java/com/nosih/phone/NotificationStore.kt` | Kotlin | 197 / 8.4 KB | `data class StoredNotification`, `object NotificationSql`, `class NotificationStore`; fn: `byKeys`, `markRemoved`, `deleteKeys`, `add`, `recent`, `remove`, `prune`, `clear` (+3 more) | `Coroutines`; nosih-deps: 3 (`chat.ChatDb`, `understand.ChatDbSqlPort`, `understand.UnderstandingStore`) | One posted notification as the listener keeps it: only these fields, never extras, pictures or actions. [group] is true for a group conversation (MessagingStyle), which needs no pe... |
| `app/src/main/java/com/nosih/phone/NotificationTool.kt` | Kotlin | 160 / 7.6 KB | `sealed interface MessagingReply`, `data class Ok`, `data class PermissionNeeded`, `data class Failed`, `data object Cancelled`, `interface NotificationSource`, `class NotificationTool`; fn: `accessEnabled`, `recent`, `dismiss`, `facts`, `analysisOn`, `clockText` | `Coroutines`; nosih-deps: 6 (`cards.PermissionCard`, `i18n.tr`, `understand.DigestBucket`) | What a notification or text tool answers; [text] is the tool output. |
| `app/src/main/java/com/nosih/phone/PhoneReply.kt` | Kotlin | 100 / 5.9 KB | `class PhoneOutcome`, `sealed interface PhoneReply`, `data class Ok`, `data class PermissionNeeded`, `data class Failed`, `data object Cancelled`; fn: `flashlightRequested`, `doNotDisturbReadback`, `mediaReadback`, `photosCopied`, `volumeReadback`, `ringerBeforeVolumeFailure` | nosih-deps: 2 (`cards.CardSpec`, `i18n.tr`) | A phone tool's user-facing fact. Only these templates, counts and levels may reach the chat. |
| `app/src/main/java/com/nosih/phone/PhotosTool.kt` | Kotlin | 366 / 18.6 KB | `data class PhotoRow`, `data class Near`, `data class PhotoHit`, `data class BBox`, `fun interface PlaceBounds`, `data class PhotoSelection`, `data class PhotoQuery`, `interface PhotoSource`, `fun interface PhotoVision`, `class ModelPhotoVision` (+1 more); fn: `contains`, `bounds`, `select`, `parse`, `bad`, `instant`, `canRead`, `canReadLocation` (+12 more) | `Coroutines`; nosih-deps: 9 (`cards.CardSpec`, `cards.LatLng`, `cards.PhotosCard`) | A photo of the phone's MediaStore; [takenAt] is null when neither date taken nor date added is known. |
| `app/src/main/java/com/nosih/phone/PlacesDistance.kt` | Kotlin | 34 / 1.3 KB | `object PlacesDistance`; fn: `haversineMeters`, `walkMinutes`, `fill` | nosih-deps: 2 (`cards.LatLng`, `cards.Place`) | Straight-line distances and walking minutes for a places card; the app computes them, not the model. |
| `app/src/main/java/com/nosih/phone/Recipient.kt` | Kotlin | 68 / 3.8 KB | `sealed interface Recipient`, `data class Found`, `data class Unclear`, `data object NeedsContacts`, `class RecipientResolver`; fn: `resolve` | - | Who a call or a text goes to. |
| `app/src/main/java/com/nosih/phone/SmsParsers.kt` | Kotlin | 19 / 1.1 KB | `object SmsParsers`; fn: `isVerification`, `maskCodes` | - | One-time codes in notification and SMS text: [maskCodes] hides them on the phone before anything is stored or reaches the model. Reading what a notification means is the model's jo... |
| `app/src/main/java/com/nosih/phone/SmsTool.kt` | Kotlin | 149 / 7.2 KB | `data class SmsMessage`, `interface SmsSource`, `class SmsTool`, `object MmsMerge`; fn: `canRead`, `canSend`, `query`, `send`, `search`, `confirmSummary`, `normalizeNumber`, `message` (+2 more) | `Coroutines`; nosih-deps: 1 (`i18n.tr`) | One text message; [address] is the other party's number (sender when [incoming], else recipient). |

### Package: com.nosih.pocket

_1 file · 612 LOC · 21.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/pocket/NosihPocketGuard.kt` | Kotlin | 612 / 21.6 KB | `enum class PocketGuardState`, `data class PocketGuardSnapshot`, `object LockTriggerPolicy`, `class PocketDetector`, `class CompletionLockGate`, `class GuardLifecycle`, `class NosihPocketGuard`; fn: `shouldLockOnCompletion`, `start`, `stop`, `onSensorChanged`, `onAccuracyChanged`, `scheduleLockAfterCompletion`, `cancelPendingLock`, `isScreenInteractive` (+22 more) | nosih-deps: 1 (`service.NosihAccessibilityService`) | Lifecycle state of NOSIH's pocket protection and unattended lock guard. |

### Package: com.nosih.privacy

_2 files · 773 LOC · 32.9 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/privacy/EncryptedStorageCodec.kt` | Kotlin | 93 / 3.9 KB | `class EncryptedStorageCodec`; fn: `encryptField`, `decryptFieldOrNull`, `decryptField`, `isEncrypted`, `getOrCreateDbPassphrase` | nosih-deps: 2 (`security.KeystoreSecretBox`, `security.SecretBox`) | Hardware-backed Encryption-at-Rest codec for NOSIH personal intelligence tables ('kg_nodes.summary', 'user_profile.encrypted_value', and optional SQLCipher DB passphrase). |
| `app/src/main/java/com/nosih/privacy/PrivacyGuardian.kt` | Kotlin | 680 / 29.0 KB | `enum class NosihOperatingMode`, `enum class OutboundActionKind`, `data class OutboundActionDecision`, `data class SecurityControlStatus`, `data class AppAccessRule`, `data class PrivacyAuditSummary`, `class PrivacyGuardian`; fn: `fromWire`, `setOperatingMode`, `setAllSensorsAndAgentsPaused`, `setMemoryAccessEnabled`, `checkCameraMicAccess`, `checkOutboundAction`, `isWebRetrievalAllowed`, `isExternalAiAuthorized` (+19 more) | nosih-deps: 4 (`chat.ChatDb`, `memory.MemorySecrets`, `security.KeystoreSecretBox`) | NOSIH 3 Strict Privacy Operating Modes (Concept Feature 8). |

### Package: com.nosih.proactive

_7 files · 1,537 LOC · 72.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/proactive/AskLog.kt` | Kotlin | 94 / 4.0 KB | `data class TypedAsk`, `class AskLog`; fn: `all`, `add`, `forget`, `clear`, `usable`, `ours` | `@Serializable`; nosih-deps: 1 (`today.TodaySummary`) | A message the user typed in the composer to start a new conversation ([conversationId]), and when. |
| `app/src/main/java/com/nosih/proactive/Nudge.kt` | Kotlin | 133 / 5.9 KB | `enum class NudgeKind`, `data class NudgeAction`, `data class Nudge`, `enum class NudgeOutcome`, `data class SentNudge`, `data class NudgeSettings`; fn: `cardAction`, `prompt`, `later`, `withQuiet`, `isQuiet` | `@Serializable`; nosih-deps: 2 (`cards.CardAction`, `i18n.tr`) | The kinds of "알아서 챙기기", one per switch on the board NudgeSettings, in its order. [label] is the switch and the notification's header ("NOSIH · 아침 브리핑"); [sub] the switch's second l... |
| `app/src/main/java/com/nosih/proactive/NudgeLog.kt` | Kotlin | 121 / 4.5 KB | `class NudgeLog`; fn: `load`, `all`, `add`, `resolve`, `expire`, `get`, `clear`, `active` (+1 more) | - | The nudges sent in the last [KEEP_MS] and what became of them, in one JSON file (written to a temp file and renamed). The engine reads it for dedupe, the daily cap and the back-off... |
| `app/src/main/java/com/nosih/proactive/NudgePrefs.kt` | Kotlin | 59 / 2.4 KB | `class NudgePrefs`, `object NudgeTimes`; fn: `setEnabled`, `setBriefingAt`, `setMaxPerDay`, `format`, `parse` | - | The board NudgeSettings' own choices: one switch per [NudgeKind] (all on by default), the briefing time and the daily cap, in their own preferences file. The quiet hours are not he... |
| `app/src/main/java/com/nosih/proactive/NudgeSources.kt` | Kotlin | 175 / 8.1 KB | `data class AskRecord`, `data class TravelEstimate`, `data class NudgeSources`, `object MemoryDates`, `object AskKinds`, `object Travel`; fn: `leaveKey`, `monthDay`, `due`, `nextOn`, `usable`, `firstSentence`, `normalize`, `band` (+1 more) | nosih-deps: 8 (`memory.Confidence`, `memory.Memory`, `memory.MemorySecrets`) | The first message the user typed in a new conversation (what they asked for), and when. |
| `app/src/main/java/com/nosih/proactive/ProactiveEngine.kt` | Kotlin | 463 / 25.7 KB | `object ProactiveEngine`, `data class NextCheck`, `object BriefingText`; fn: `plan`, `fallbackCheck`, `nextCheck`, `needsTravel`, `sentOn`, `pausedKinds`, `candidates`, `hm` (+7 more) | nosih-deps: 11 (`i18n.Lang`, `i18n.tr`, `memory.MemoryKind`) | "알아서 챙기기": which nudges to show now. Pure; the Android side reads [NudgeSources], posts what [plan] returns and logs it. Rules: nothing during the quiet hours (a nudge waits for th... |
| `app/src/main/java/com/nosih/proactive/ProactiveSystem.kt` | Kotlin | 492 / 22.1 KB | `class ProactiveSystem`, `class Slow`, `class ProactiveReceiver`; fn: `poke`, `changed`, `typed`, `conversationsGone`, `clear`, `clearNow`, `check`, `opened` (+8 more) | `Coroutines`; nosih-deps: 21 (`R`, `app.AppGraph`, `cards.LatLng`) | "알아서 챙기기" on Android: every [ProactiveEngine.CHECK_EVERY_MS] (RoutineScheduler's alarm, exact for a leave time or the briefing) and a few seconds after a notification arrives, it r... |

### Package: com.nosih.risk

_1 file · 310 LOC · 17.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/risk/RiskGuard.kt` | Kotlin | 310 / 17.7 KB | `enum class RiskCategory`, `data class RiskMatch`, `object RiskGuard`, `class Keywords`; fn: `matches`, `irreversible`, `isPayPackage`, `classify`, `match` | - | [CHANGE] is a change to the phone the user asked for (an alarm, the wallpaper); never from RiskGuard.classify. |

### Package: com.nosih.routine

_17 files · 2,846 LOC · 136.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/routine/AlarmReminderScheduler.kt` | Kotlin | 44 / 1.9 KB | `class AlarmReminderScheduler`, `class ReminderReceiver`; fn: `canNotify`, `notifyPermissions`, `oneShot`, `notificationsOn`, `onReceive` | - | [ReminderScheduler] for remind_at: the reminder is kept in the routine store and delivered by the routine scheduler's one exact alarm (RoutineSystem), so it survives a reboot. Exac... |
| `app/src/main/java/com/nosih/routine/DeferredRun.kt` | Kotlin | 65 / 2.9 KB | `data class DeferredRun`; fn: `json`, `read`, `str`, `long` | - | A run waiting for the runner to become free (kept in routines.json so a process death does not lose it). [event] is what triggered it: the run keeps that event's limits (a notifica... |
| `app/src/main/java/com/nosih/routine/NextRun.kt` | Kotlin | 29 / 1.2 KB | `object NextRun`; fn: `compute` | - | When a time routine runs next. Pure: only [Trigger.Time] routines have a next run. |
| `app/src/main/java/com/nosih/routine/PlaceResolver.kt` | Kotlin | 78 / 3.6 KB | `data class ResolvedPlace`, `class PlaceResolver`; fn: `resolve`, `label`, `address` | `Coroutines`; nosih-deps: 4 (`i18n.tr`, `memory.MemoryKind`, `memory.MemoryStore`) | Where a named place is: [from] is "기억에서" or "지도 검색", [address] what was found. |
| `app/src/main/java/com/nosih/routine/ReminderScheduler.kt` | Kotlin | 72 / 2.8 KB | `interface ReminderScheduler`, `object ReminderTime`; fn: `canNotify`, `notifyPermissions`, `oneShot`, `parse`, `describe` | nosih-deps: 1 (`i18n.tr`) | One-shot app notifications (remind_at, the route card's "18:05에 알림"). Not an alarm: a notification on the "알림" channel. On Android, [AlarmReminderScheduler] hands them to the routi... |
| `app/src/main/java/com/nosih/routine/Routine.kt` | Kotlin | 136 / 5.4 KB | `enum class PlaceEdge`, `enum class DeviceKind`, `sealed interface Trigger`, `data class Time`, `data class Place`, `data class Notification`, `data class Device`, `data class BeforeEvent`, `data class Conditions`, `data class RoutineStep` (+6 more); fn: `fromWire` | - | A place trigger fires on arriving ([ENTER]) or leaving ([EXIT]). |
| `app/src/main/java/com/nosih/routine/RoutineDeviceWatcher.kt` | Kotlin | 170 / 7.4 KB | `class RoutineDeviceWatcher`; fn: `start`, `onReceive`, `stop`, `onCapabilitiesChanged`, `onLost`, `onChange` | - | Device triggers (charger, Bluetooth, headset, Wi-Fi) and calendar changes. Dynamic receivers only arrive while the process lives, so this is started by the accessibility service, w... |
| `app/src/main/java/com/nosih/routine/RoutineDraft.kt` | Kotlin | 223 / 13.8 KB | `enum class TriggerKind`, `enum class ActionKind`, `data class RoutineDraft`, `data class RoutineTemplate`, `object RoutineTemplates`; fn: `toRoutine`, `from`, `parcelKeyword` | nosih-deps: 2 (`i18n.Region`, `i18n.tr`) | The builder's "언제" chips (board RoutineBuilder). |
| `app/src/main/java/com/nosih/routine/RoutineEngine.kt` | Kotlin | 141 / 7.2 KB | `sealed interface RoutineEvent`, `data class TimeDue`, `data class PlaceCrossed`, `data class NotificationPosted`, `data class DeviceChanged`, `data class EventSoon`, `data object Manual`, `data class EngineState`, `enum class Decision`, `fun interface RoutineHost` (+1 more); fn: `onEvent`, `shouldRun`, `conditionsStillHold`, `stillDue`, `afterCrossing`, `matches`, `norm`, `onNotification` (+1 more) | - | Something that may start a routine. |
| `app/src/main/java/com/nosih/routine/RoutineJson.kt` | Kotlin | 335 / 18.0 KB | `sealed interface RoutineParse`, `data class Ok`, `data class Error`, `object RoutineJson`, `class Bad`; fn: `parse`, `encode`, `clockText` | nosih-deps: 1 (`i18n.tr`) | JSON schema parser and serializer converting model-generated and persisted automation routine definitions into typed Routine objects. |
| `app/src/main/java/com/nosih/routine/RoutinePermissions.kt` | Kotlin | 75 / 4.6 KB | `object RoutinePermissions`, `data class Need`; fn: `needs`, `warning`, `firstMissing` | nosih-deps: 2 (`cards.PermissionCard`, `i18n.tr`) | The runtime permissions a routine needs to fire, in the order to ask for them, as the generic [권한 허용] card. A place routine needs precise location and then background location: And... |
| `app/src/main/java/com/nosih/routine/RoutinePlan.kt` | Kotlin | 121 / 5.6 KB | `data class UpcomingEvent`, `data class EventFire`, `object RoutinePlan`, `data class Due`, `data class Drain`; fn: `dueTimes`, `eventFires`, `needsCalendar`, `nextCalendarRefresh`, `retryPlaces`, `placesRetryAt`, `nextWake`, `drainStep` (+1 more) | - | A calendar event as BeforeEvent planning needs it; times in epoch ms. |
| `app/src/main/java/com/nosih/routine/RoutineRun.kt` | Kotlin | 85 / 4.8 KB | `data class RoutineRun`, `object RoutinePrompt`; fn: `of`, `build` | nosih-deps: 3 (`agent.FixedSend`, `i18n.Lang`, `i18n.tr`) | How AgentRunner runs a routine's agent step. [trustSend]: the user switched on "확인 없이 보내기" for this routine and the run was not started by text someone else wrote (a notification o... |
| `app/src/main/java/com/nosih/routine/RoutineScheduler.kt` | Kotlin | 309 / 12.7 KB | `class RoutineScheduler`, `class RoutineGeofences`, `class RoutineAlarmReceiver`, `class RoutineBootReceiver`, `class GeofenceReceiver`, `class RoutineRunActivity`; fn: `exactAllowed`, `set`, `setProactive`, `available`, `clear`, `sync`, `key`, `onReceive` (+2 more) | nosih-deps: 1 (`proactive.ProactiveReceiver`) | The routine scheduler's alarm: only the next due thing (a time routine, a reminder, a before-event run or the daily calendar read) is set, with setExactAndAllowWhileIdle; when it r... |
| `app/src/main/java/com/nosih/routine/RoutineStore.kt` | Kotlin | 316 / 12.9 KB | `class RoutineStore`, `data class Data`; fn: `all`, `get`, `save`, `update`, `delete`, `reminders`, `addReminder`, `removeReminders` (+2 more) | - | Routines, pending reminders and the scheduler's state in one JSON file in the app's private storage. A file, not a chat.db table: it is a short settings-like list (at most a few do... |
| `app/src/main/java/com/nosih/routine/RoutineSystem.kt` | Kotlin | 548 / 26.1 KB | `fun interface UpcomingEvents`, `class RoutineSystem`; fn: `between`, `brokenText`, `oneShot`, `resync`, `placesLost`, `locationChanged`, `edit`, `changed` (+11 more) | `Coroutines`; nosih-deps: 14 (`R`, `app.AppGraph`, `app.QuietHours`) | The calendar as BeforeEvent planning reads it; null when it may not be read. |
| `app/src/main/java/com/nosih/routine/RoutineText.kt` | Kotlin | 99 / 5.8 KB | `object RoutineText`; fn: `dayLabel`, `days`, `clock`, `whenText`, `minutes`, `conditionChips`, `steps`, `objectParticle` | nosih-deps: 1 (`i18n.tr`) | The routine screen's and preview card's wording, kept pure so it is testable. |

### Package: com.nosih.screen

_4 files · 401 LOC · 17.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/screen/Occlusion.kt` | Kotlin | 40 / 2.0 KB | `object Occlusion`; fn: `visiblePart` | - | Which part of an element is not under a window drawn above it (the keyboard, a dialog, a system bar). A tap at an element's centre goes to whatever window is on top there, so an el... |
| `app/src/main/java/com/nosih/screen/ScreenBusy.kt` | Kotlin | 53 / 2.7 KB | `object ScreenBusy`; fn: `isBusy`, `isBlank` | - | Whether a screen is still loading: a spinner the user can see, or a short label that says so ("로딩 중…", "Loading..."), in an app window. Longer text that merely mentions loading (a... |
| `app/src/main/java/com/nosih/screen/TreeCompressor.kt` | Kotlin | 217 / 8.9 KB | `class CompressedScreen`, `object TreeCompressor`, `class Entry`; fn: `tapPoint`, `compress`, `stabilityHash`, `isSurface` | - | Accessibility hierarchy compressor pruning noise and assigning compact interactive indices for LLM screen grounding. |
| `app/src/main/java/com/nosih/screen/UiNode.kt` | Kotlin | 91 / 4.0 KB | `data class Bounds`, `data class UiNode`, `data class ScreenSnapshot`; fn: `clippedTo`, `intersects`, `contains`, `containsPoint` | - | Immutable UI accessibility tree node, display-clipped Bounds, and ScreenSnapshot models used across screen capture and automation. |

### Package: com.nosih.security

_1 file · 94 LOC · 3.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/security/SecretBox.kt` | Kotlin | 94 / 3.5 KB | `interface SecretBox`, `object CipherCodec`, `class KeystoreSecretBox`; fn: `seal`, `open`, `encode`, `decode` | - | Android Keystore AES-256-GCM encryption facade protecting API keys, OAuth tokens, and sensitive local NOSIH secrets. |

### Package: com.nosih.sensor

_2 files · 1,246 LOC · 56.1 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/sensor/AndroidIntegrationBoundary.kt` | Kotlin | 298 / 15.3 KB | `enum class IntegrationTier`, `data class IntegrationCapability`, `data class CapabilityAuditStatus`, `object AndroidIntegrationBoundary`; fn: `activeTier`, `level1Capabilities`, `level2OemCapabilities`, `allCapabilities`, `auditCapabilities`, `toTransparencyReport`, `granted` | - | Honest Android Integration Boundary tiers (NOSIH Architecture Section 12). |
| `app/src/main/java/com/nosih/sensor/SensorIntelligenceEngine.kt` | Kotlin | 948 / 40.8 KB | `enum class SensorKind`, `enum class MotionState`, `enum class DeviceHandlingState`, `enum class LightEnvironment`, `data class SensorAuthorizationConfig`, `data class LocationReading`, `data class BatteryThermalReading`, `data class SensorContextSnapshot`, `class SensorIntelligenceEngine`, `data class IndicatorEntry` (+1 more); fn: `isAllowed`, `withAllowed`, `enabledSet`, `toCompactString`, `toCompactSummary`, `toPromptBlock`, `availableHardwareSensors`, `isSensorAuthorized` (+27 more) | `Coroutines` | All 7 hardware & system sensor domains governed by NOSIH's per-sensor privacy boundary: Microphone, Camera, Accelerometer, Gyroscope, GPS/Location, Ambient Light, and Battery & The... |

### Package: com.nosih.service

_11 files · 2,152 LOC · 95.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/service/AccessibilityDeviceController.kt` | Kotlin | 763 / 35.4 KB | `class AccessibilityDeviceController`, `class Read`, `class InFlight`, `sealed interface ShotResult`, `class Ok`, `data object Allowed`, `class Error`; fn: `close`, `lastShownControls`, `snapshot`, `screenshot`, `canCaptureScreen`, `markedScreenshot`, `onSuccess`, `onFailure` (+25 more) | `Coroutines`; nosih-deps: 15 (`agent.AppInfo`, `agent.DeviceController`, `agent.GlobalAction`) | A screen read: when it started and finished (uptime ms) and what it saw ([snap] may be truncated); its hashes are computed when first needed. |
| `app/src/main/java/com/nosih/service/AccessibilityTreeReader.kt` | Kotlin | 240 / 10.3 KB | `class AccessibilityTreeReader`; fn: `snapshot`, `resolve`, `isOwnPackage` | nosih-deps: 4 (`screen.Bounds`, `screen.Occlusion`, `screen.ScreenSnapshot`) | Reads the accessibility windows into the pure [UiNode] model and re-resolves nodes for actions. |
| `app/src/main/java/com/nosih/service/DebugProbes.kt` | Kotlin | 241 / 10.2 KB | `class DebugProbes`; fn: `run`, `onCompleted`, `onCancelled` | `Coroutines` | Debug-only experiments on what an accessibility service can drive besides the app in front: a hidden virtual display, split screen and a floating window. Results go to logcat under... |
| `app/src/main/java/com/nosih/service/EdgeGuard.kt` | Kotlin | 78 / 4.2 KB | `object EdgeGuard`, `data class Stroke`, `class Edges`; fn: `rotate`, `twoFingerSwipe`, `keepOff`, `pinch` | nosih-deps: 1 (`agent.TwoFingerGesture`) | Keeps injected touches out of the system gesture strips: a start near a side edge is taken as 뒤로가기, near the bottom as 홈, near the top as the notification shade. |
| `app/src/main/java/com/nosih/service/IdleWaiter.kt` | Kotlin | 251 / 11.3 KB | `enum class Settled`, `data class SettlePolicy`, `object SettleSpeed`, `data class ScreenSample`, `class IdleWaiter`, `class Streak`; fn: `decide`, `scaled`, `ms`, `ownWindowsChanged`, `onEvent`, `settle` | `Coroutines`; nosih-deps: 1 (`screen.TreeCompressor`) | How a settle wait ended (logged with the step timings). ANIMATED: the app keeps animating (a map, a player) but nothing is loading, so the shorter [SettlePolicy.animatedCapMs] ende... |
| `app/src/main/java/com/nosih/service/MarkPainter.kt` | Kotlin | 47 / 2.0 KB | `object MarkPainter`; fn: `paint` | nosih-deps: 2 (`agent.MarkLayout`, `agent.ScreenMark`) | Draws Set-of-Mark labels (see [MarkLayout]) onto a screenshot, in place. |
| `app/src/main/java/com/nosih/service/NodeMatch.kt` | Kotlin | 38 / 1.7 KB | `object NodeMatch`; fn: `atPath`, `byPosition` | nosih-deps: 2 (`screen.Bounds`, `screen.UiNode`) | Whether a live node is the element the model was shown ([UiNode]), for [AccessibilityTreeReader.resolve]. Pure, so the rules are tested without a device. |
| `app/src/main/java/com/nosih/service/NosihAccessibilityService.kt` | Kotlin | 402 / 16.8 KB | `class NosihAccessibilityService`; fn: `onServiceConnected`, `rebuildOverlay`, `isConnectionLive`, `reportConnectionLost`, `onAccessibilityEvent`, `refreshIgnoredWindows`, `onInterrupt`, `onUnbind` (+2 more) | `Coroutines`; nosih-deps: 7 (`BuildConfig`, `overlay.AgentPhase`, `overlay.OverlayManager`) | Android AccessibilityService driving screen hierarchy capture, gesture injection, takeover monitoring, and routine device triggers. |
| `app/src/main/java/com/nosih/service/OpenUriPolicy.kt` | Kotlin | 39 / 2.0 KB | `object OpenUriPolicy`; fn: `refusal`, `launchFlags` | - | What open_uri may start. The model writes the URI, and a page or message can plant one: an 'intent:' URI could name one of our non-exported activities (started from the accessibili... |
| `app/src/main/java/com/nosih/service/OverlayHooks.kt` | Kotlin | 13 / 658 B | `interface OverlayHooks`; fn: `passThrough`, `hiddenForCapture`, `releaseInputFocus`, `showTouch` | `Coroutines` | Implemented by the overlay manager so gestures and screenshots are not blocked or polluted by it. |
| `app/src/main/java/com/nosih/service/ReadBudget.kt` | Kotlin | 40 / 1.1 KB | `class ReadBudget`; fn: `extendTo`, `stop`, `spent` | - | One tree read's budget: it stops descending at [deadline] (uptime ms) or after [maxNodes] nodes, and is then truncated. The deadline can be moved while the read runs (another calle... |

### Package: com.nosih.skills

_1 file · 308 LOC · 13.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/skills/AppSkillRegistry.kt` | Kotlin | 308 / 13.6 KB | `enum class AppSkillSafety`, `data class AppSkill`, `class AppSkillRegistry`; fn: `reload`, `listAll`, `saveLearnedSkill`, `matchSkills`, `toPromptHints`, `clearLearnedSkills`, `enforceProtectedPackageSafety` | nosih-deps: 1 (`privacy.PrivacyGuardian`) | Built-in and learned per-application navigation skill registry enforcing safety tiers for cross-app UI automation. |

### Package: com.nosih.takeover

_2 files · 1,226 LOC · 51.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/takeover/HumanTakeoverController.kt` | Kotlin | 713 / 29.8 KB | `enum class ExecutionSafetyMode`, `enum class TakeoverRiskCategory`, `sealed interface PendingInteraction`, `data class PendingApproval`, `data class PendingTakeover`, `sealed interface TakeoverEvent`, `data class Requested`, `data class ApprovalResolved`, `data class TakeoverResolved`, `sealed interface SafetyEvaluation` (+5 more); fn: `start`, `recordUserInput`, `snapshotAndStop`, `currentDurationMs`, `currentInputCount`, `setSafetyMode`, `resetForTask`, `evaluateAction` (+7 more) | `Coroutines`; nosih-deps: 22 (`agent.ActionRiskLevel`, `agent.AgentActionPolicy`, `agent.AgentActionRequest`) | Execution safety mode for NOSIH background automation. |
| `app/src/main/java/com/nosih/takeover/NosihTakeoverActivity.kt` | Kotlin | 513 / 21.6 KB | `class NosihTakeoverActivity`, `data class RiskPalette`; fn: `onCreate`, `onNewIntent`, `createIntent` | `@Composable`; nosih-deps: 6 (`core.action.ConfirmChoice`, `core.tool.HandBackOutcome`, `ui.theme.MonoStyle`) | Full Jetpack Compose activity for approving sensitive actions or taking over the screen during background automation, then handing control cleanly back to NOSIH. |

### Package: com.nosih.taskengine

_6 files · 4,354 LOC · 177.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/taskengine/AdpfThermalPerformanceBridge.kt` | Kotlin | 966 / 41.5 KB | `enum class SustainedSoakTier`, `data class SustainedSoakDecision`, `class MultiHourSustainedSoakGovernor`, `data class ThermalSample`, `data class AdpfTelemetrySnapshot`, `class AdpfThermalPerformanceBridge`, `interface HintSessionHandle`, `object Api31HintBackend`, `object ReflectiveHintBackend`; fn: `baseSoftThrottleC`, `baseHardCutoffC`, `startSoakSession`, `reset`, `recordSample`, `getThermalHeadroom`, `recordThermalSample`, `sampleBatteryAndSoakTelemetry` (+10 more) | - | NOSIH Android Dynamic Performance Framework (ADPF) & Multi-Hour Sustained Soak Governor Bridge. |
| `app/src/main/java/com/nosih/taskengine/NosihTaskCoordinator.kt` | Kotlin | 1,292 / 53.3 KB | `enum class NosihTaskPhase`, `data class NosihTaskState`, `data class NosihTaskRequest`, `enum class PersistentTaskPreset`, `data class NosihTaskResult`, `data class QueuedFollowUp`, `sealed interface TaskCoordinatorEvent`, `data class TaskStarted`, `data class TaskUpdated`, `data class TaskFinished` (+13 more); fn: `isActive`, `toPersistentTaskState`, `buildGoal`, `steer`, `hasPending`, `drain`, `cancel`, `isStopped` (+33 more) | `Coroutines`; nosih-deps: 15 (`compute.AdaptiveComputeOrchestrator`, `compute.ComputeDecision`, `compute.ComputeTier`) | High-level execution phase surfaced to NOSIH UI, notifications, and home-screen widgets. |
| `app/src/main/java/com/nosih/taskengine/NosihTaskRecoveryWorker.kt` | Kotlin | 136 / 5.9 KB | `class NosihTaskRecoveryWorker`; fn: `doWork`, `enqueueRecovery`, `schedulePeriodicHealthCheck` | `Coroutines`; nosih-deps: 2 (`NosihRuntime`, `app.AppGraph`) | WorkManager boundary for NOSIH persistent long-running AI agents (Feature 6). |
| `app/src/main/java/com/nosih/taskengine/NosihTaskService.kt` | Kotlin | 705 / 28.7 KB | `class KeepAwake`, `class AppMuter`, `class ConfirmationNotifier`, `class NosihTaskService`; fn: `acquire`, `release`, `releaseAll`, `isHeld`, `muteForBackgroundRun`, `unmuteAfterBackgroundRun`, `forceRestore`, `ensureChannel` (+11 more) | nosih-deps: 10 (`NosihRuntime`, `R`, `app.AppGraph`) | Reference-counted partial WakeLock helper for NOSIH background execution. Keeps CPU awake during background task execution with a hard safety timeout. |
| `app/src/main/java/com/nosih/taskengine/NosihTriggerRuntime.kt` | Kotlin | 716 / 26.9 KB | `data class TriggerRuntimeConstraints`, `data class TriggerStorePayload`, `data class EncryptedTriggerEnvelope`, `class EncryptedFileTriggerStore`, `class NosihTriggerRuntime`, `class NosihTriggerAlarmReceiver`; fn: `upsert`, `upsertWithConstraints`, `edit`, `get`, `all`, `windows`, `constraintsOf`, `lastKnownZoneId` (+24 more) | `@Serializable`; nosih-deps: 27 (`core.run.Attendance`, `core.run.RunOrigin`, `core.run.RunProvenance`) | Extra NOSIH-specific runtime constraints layered on top of ':nosih-core' [TriggerDefinition] (such as charging-only night automation windows or app/event trigger tags). |
| `app/src/main/java/com/nosih/taskengine/TaskCheckpointStore.kt` | Kotlin | 539 / 20.9 KB | `enum class PersistentTaskState`, `enum class CheckpointStatus`, `data class CheckpointProgressEntry`, `data class NosihTaskCheckpoint`, `data class TaskRecoveryReport`, `data class EncryptedCheckpointEnvelope`, `data class CheckpointFileState`, `class TaskCheckpointStore`; fn: `isTerminal`, `isResumable`, `canTransitionTo`, `toPersistentTaskState`, `toStoredRun`, `saveCheckpoint`, `updateStatus`, `checkpointsByPersistentState` (+10 more) | `@Serializable`; nosih-deps: 8 (`core.run.RunId`, `core.run.RunPhase`, `core.run.RunStore`) | Canonical 6-state persistent task lifecycle model for NOSIH long-running AI agents (Feature 6). Persisted inside encrypted [NosihTaskCheckpoint] records across process kills and re... |

### Package: com.nosih.today

_2 files · 239 LOC · 10.9 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/today/TodayLoader.kt` | Kotlin | 56 / 2.5 KB | `object TodayLoader`; fn: `load` | `Coroutines`; nosih-deps: 6 (`phone.AndroidAlarmSource`, `phone.AndroidCalendarSource`, `phone.NosihNotificationListener`) | Reads [TodaySources] from the phone for the home tiles. Each source needs its own access (notification access, SMS, calendar); one that is missing or fails just leaves its tiles ou... |
| `app/src/main/java/com/nosih/today/TodaySummary.kt` | Kotlin | 183 / 8.4 KB | `data class TodaySources`, `sealed interface TodayTile`, `data class Parcels`, `data class Alarm`, `data class Notifications`, `data class Events`, `data class Item`, `data class Spending`, `object TodaySummary`; fn: `build`, `signed` | nosih-deps: 13 (`i18n.Lang`, `i18n.tr`, `phone.StoredNotification`) | What the home "오늘 챙길 것" tiles are read from (the Android side fills it; pure so the summary is testable). |

### Package: com.nosih.ui

_6 files · 5,374 LOC · 263.9 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/ui/LaunchTargets.kt` | Kotlin | 103 / 4.6 KB | `object LaunchTargets`, `enum class Kind`, `class LaunchToken`; fn: `uri`, `requestCode`, `sign`, `verify`, `conversation`, `nudge`, `screen`, `notifyAction` (+4 more) | nosih-deps: 2 (`security.KeystoreSecretBox`, `security.SecretBox`) | Identity of the PendingIntents that open the app. Android treats intents that differ only in extras as one PendingIntent, and FLAG_UPDATE_CURRENT then overwrites the extras: so eac... |
| `app/src/main/java/com/nosih/ui/MainActivity.kt` | Kotlin | 887 / 43.6 KB | `enum class Screen`, `class MainActivity`, `data class OpenRequest`; fn: `onCreate`, `onPreDraw`, `onNewIntent`, `onStart`, `onResume`, `onStop`, `open`, `openIntent` (+9 more) | `@Composable` `Coroutines`; nosih-deps: 53 (`agent.Personalization`, `app.AppGraph`, `app.ModelProviders`) | Primary Jetpack Compose host activity managing NOSIH navigation, responsive pane layout, deep links, permissions, and screen routing. |
| `app/src/main/java/com/nosih/ui/NosihAgentControlTab.kt` | Kotlin | 1,106 / 41.3 KB | `enum class AgentSafetyMode`, `enum class TaskRunStatus`, `data class TaskRunSummary`, `data class TriggerSummary`, `data class TaughtRouteSummary`, `data class PendingTakeoverBanner`, `data class BackupSummary`, `data class AgentControlUiState`, `interface AgentControlActions`; fn: `onToggleVirtualDisplay`, `onToggleFloatingPip`, `onTogglePocketGuard`, `onSelectSafetyMode`, `onApproveTakeover`, `onDenyTakeover`, `onManualTakeover`, `onSteerActiveTask` (+13 more) | `@Composable`; nosih-deps: 3 (`ui.theme.MonoStyle`, `ui.theme.PuIcons`, `ui.theme.pu`) | Jetpack Compose Control tab UI for managing background VirtualDisplay tasks, human takeover approvals, Teach Mode, triggers, and backups. |
| `app/src/main/java/com/nosih/ui/NosihComputeOptimizationCard.kt` | Kotlin | 715 / 24.6 KB | `data class HeterogeneousComputeUiState`, `interface HeterogeneousComputeActions`; fn: `onSelectAcceleratorMode`, `onSelectKvQuant`, `onRunNativeSimdMicrobench`, `NosihComputeOptimizationCard` | `@Composable`; nosih-deps: 3 (`ui.theme.MonoStyle`, `ui.theme.PuIcons`, `ui.theme.pu`) | Pure, decoupled UI state for the Heterogeneous Compute Optimization Card. Designed so 'NosihDashboardScreen' can bind live orchestrator telemetry without tight compile coupling. |
| `app/src/main/java/com/nosih/ui/NosihDashboardScreen.kt` | Kotlin | 2,375 / 142.5 KB | `data class BuildersCupDemoItem`, `data class DashboardSnapshot`; fn: `NosihDashboardScreen`, `refresh`, `toggleGlobalKillSwitch`, `onSelectAcceleratorMode`, `onSelectKvQuant`, `onRunNativeSimdMicrobench`, `mapPhase`, `onToggleVirtualDisplay` (+18 more) | `@Composable` `Coroutines`; nosih-deps: 44 (`NosihRuntime`, `agent.AutonomyMode`, `agent.PersonalBriefing`) | Jetpack Compose 6-tab NOSIH Intelligence and Agentic Hub covering Telemetry, Agent, Knowledge Graph, Evolution, Privacy, and Control. |
| `app/src/main/java/com/nosih/ui/TelemetryHudBar.kt` | Kotlin | 188 / 7.4 KB | fn: `TelemetryHudBar` | `@Composable`; nosih-deps: 6 (`NosihRuntime`, `compute.ComputeTier`, `privacy.NosihOperatingMode`) | Live Hardware Telemetry HUD strip rendered at the top of the NOSIH Chat screen. Displays real-time Privacy Operating Mode lock, Global Kill-Switch status, Flagship LFM2.5-8B-A1B Mo... |

### Package: com.nosih.ui.cards

_10 files · 1,858 LOC · 85.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/ui/cards/CardUiState.kt` | Kotlin | 53 / 2.0 KB | `class CardUiState`, `class CardStateStore`; fn: `removeEldestEntry`, `get`, `rememberCardUi` | `@Composable` | What the user changed on a card (places selection, photo filter and selection). One object per card, shared by every copy of it (chat, unfolded result pane, flex mode), so the stat... |
| `app/src/main/java/com/nosih/ui/cards/EventCardView.kt` | Kotlin | 187 / 9.2 KB | fn: `EventCardView`, `y` | `@Composable`; nosih-deps: 8 (`cards.CardAction`, `cards.CardActions`, `cards.EventCard`) | Board "Calendar": the event preview, any overlap, then 고치기 / 그대로 저장. |
| `app/src/main/java/com/nosih/ui/cards/ParcelCardView.kt` | Kotlin | 95 / 4.8 KB | fn: `ParcelCardView` | `@Composable`; nosih-deps: 7 (`cards.CardAction`, `cards.CardActions`, `cards.ParcelCard`) | Board "Parcel": title, the four stages as a bar (done dark, current accent), latest steps, two requests. |
| `app/src/main/java/com/nosih/ui/cards/PermissionCardView.kt` | Kotlin | 42 / 1.9 KB | fn: `PermissionCardView` | `@Composable`; nosih-deps: 5 (`cards.CardAction`, `cards.CardActions`, `cards.PermissionCard`) | "위치 권한이 필요해요" with [권한 허용]; the tool that needed it said "권한 필요: &lt;label&gt;". |
| `app/src/main/java/com/nosih/ui/cards/PhotosCardView.kt` | Kotlin | 216 / 9.7 KB | fn: `PhotosCardView` | `@Composable`; nosih-deps: 8 (`cards.CardAction`, `cards.CardActions`, `cards.PhotosCard`) | At least this wide (the unfolded screen's result panel), the grid has 4 columns and shows every photo. |
| `app/src/main/java/com/nosih/ui/cards/PlacesCardView.kt` | Kotlin | 413 / 17.5 KB | fn: `PlacesCardView`, `OsmAttribution`, `PinMap` | `@Composable`; nosih-deps: 10 (`cards.CardAction`, `cards.CardActions`, `cards.LatLng`) | Board "Map": a 200dp map with numbered pins above the list; the selected place (first by default) is orange. |
| `app/src/main/java/com/nosih/ui/cards/ResultCard.kt` | Kotlin | 312 / 13.9 KB | `enum class CardStage`; fn: `ResultCard`, `rememberCardActionRunner`, `runCardAction`, `CardBox`, `CardButton`, `Pill`, `distanceText` | `@Composable`; nosih-deps: 23 (`cards.CardAction`, `cards.CardActions`, `cards.CardSpec`) | A result card from show_card (boards: Map, Route, Calendar, Photos, Search, ChatWriting, Digest, Parcel). [stateKey] (PaneCard.key) names the card across its places on screen: with... |
| `app/src/main/java/com/nosih/ui/cards/RouteCardView.kt` | Kotlin | 121 / 6.1 KB | fn: `RouteCardView` | `@Composable`; nosih-deps: 7 (`cards.CardAction`, `cards.CardActions`, `cards.RouteCard`) | Board "Route": the leave time large, a timeline of legs, then reminder / map / share buttons. |
| `app/src/main/java/com/nosih/ui/cards/RoutineCardView.kt` | Kotlin | 124 / 6.9 KB | fn: `RoutineCardView` | `@Composable`; nosih-deps: 16 (`cards.CardAction`, `cards.RoutineCard`, `i18n.tr`) | make_routine's preview (board RoutineBuilder in a card): when, the place on a map with its radius, the conditions and the steps, then [고치기] / [루틴 저장]. Saving is the user's tap here... |
| `app/src/main/java/com/nosih/ui/cards/TextCardViews.kt` | Kotlin | 295 / 13.6 KB | fn: `ResultsCardView`, `DraftCardView`, `DigestCardView`, `StatCardView` | `@Composable`; nosih-deps: 11 (`cards.CardAction`, `cards.CardActions`, `cards.DigestCard`) | Board "Search": result rows that open their link, then the sources. |

### Package: com.nosih.ui.chat

_17 files · 4,099 LOC · 181.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/ui/chat/AttachSheet.kt` | Kotlin | 362 / 15.4 KB | `class AttachActions`; fn: `rememberAttachActions`, `toast`, `importing`, `images`, `ifRoom`, `AttachSheet`, `PendingAttachments`, `FileChip` (+2 more) | `@Composable`; nosih-deps: 7 (`chat.Attachment`, `chat.AttachmentFiles`, `chat.AttachmentKind`) | What the four tiles of the attach sheet do; see [rememberAttachActions]. |
| `app/src/main/java/com/nosih/ui/chat/CardViews.kt` | Kotlin | 216 / 8.9 KB | `data class CategoryLook`; fn: `look`, `CardShell`, `CardHeader`, `ConfirmDetails`, `ChatCardView`, `optionsFitOneRow`, `OptionButtons`, `OptionPill` | `@Composable`; nosih-deps: 11 (`app.ChatCard`, `app.ChatUserGate`, `i18n.tr`) | Colours and icon of a risk category (Cards / ChatConfirm / OverlayConfirm boards). |
| `app/src/main/java/com/nosih/ui/chat/ChatFormat.kt` | Kotlin | 108 / 4.8 KB | fn: `modelDisplayName`, `modelChipName`, `homeDateLine`, `groupConversations`, `conversationTime`, `relativeDay` | nosih-deps: 3 (`chat.Conversation`, `i18n.Lang`, `i18n.tr`) | Display formatters for model identifiers, compact chips, relative timestamps, and conversation date headers in the chat UI. |
| `app/src/main/java/com/nosih/ui/chat/ChatPaneState.kt` | Kotlin | 53 / 1.8 KB | `class ChatPaneState`, `class ScrollFollow`; fn: `listState`, `shouldFollow` | - | Chat pane state that must outlive the pane leaving composition: flex mode (tabletop) draws no chat, and coming back must keep the scroll position and the attach sheet. Held by the... |
| `app/src/main/java/com/nosih/ui/chat/ChatScreen.kt` | Kotlin | 429 / 19.8 KB | `enum class ChatPaneLayout`; fn: `ChatScreen`, `submit` | `@Composable` `Coroutines`; nosih-deps: 17 (`app.ChatCard`, `chat.Attachment`, `chat.MessageRole`) | Where the chat pane sits in the fold layouts (FoldLayoutPolicy). |
| `app/src/main/java/com/nosih/ui/chat/ChatViewModel.kt` | Kotlin | 395 / 16.4 KB | `interface ChatRunner`, `class AttachmentDraft`, `class ChatViewModel`; fn: `send`, `steer`, `stop`, `stopAndWait`, `answer`, `asChatRunner`, `attachmentDraft`, `attachTo` (+10 more) | `Coroutines`; nosih-deps: 9 (`app.AgentRunner`, `app.ChatCard`, `app.Source`) | What the chat screen needs from [AgentRunner]; tests use a fake. |
| `app/src/main/java/com/nosih/ui/chat/Composer.kt` | Kotlin | 173 / 7.4 KB | fn: `Composer` | `@Composable`; nosih-deps: 9 (`i18n.tr`, `ui.theme.IconBtn`, `ui.theme.PlexSans`) | The pill-shaped input from the boards: the + attach button (× while the attach sheet is open), multi-line text, 🎤, and a 44dp round send button that becomes ■ stop while the agent... |
| `app/src/main/java/com/nosih/ui/chat/ConfirmCopy.kt` | Kotlin | 109 / 6.2 KB | `data class ConfirmCopy`; fn: `confirmCopy` | nosih-deps: 7 (`agent.FileModule`, `i18n.tr`, `phone.AlarmTool`) | Wording of a confirmation card, shared by the chat screen and the overlay. |
| `app/src/main/java/com/nosih/ui/chat/ConversationDrafts.kt` | Kotlin | 111 / 4.2 KB | `class ConversationDraft`, `object ConversationDrafts`, `class PanelDraft`; fn: `join`, `state`, `move`, `forget`, `clear`, `appendSpeech`, `submit`, `close` (+1 more) | `@Composable` | A composer can still deliver speech after a new chat receives its permanent ID. |
| `app/src/main/java/com/nosih/ui/chat/DrawerContent.kt` | Kotlin | 263 / 11.5 KB | fn: `DrawerContent`, `DeleteDialog` | `@Composable`; nosih-deps: 5 (`chat.Conversation`, `i18n.tr`, `ui.theme.MonoStyle`) | The Drawer board: NOSIH brand header + New chat, NOSIH Intelligence Hub shortcut, routines, conversations grouped by day, and settings with the sign-in line. |
| `app/src/main/java/com/nosih/ui/chat/HomeContent.kt` | Kotlin | 184 / 9.0 KB | `data class QuickAction`; fn: `HomeContent` | `@Composable`; nosih-deps: 10 (`chat.Conversation`, `i18n.tr`, `proactive.NudgeAction`) | A home quick action: tapping it puts [prompt] into the input. |
| `app/src/main/java/com/nosih/ui/chat/Markdown.kt` | Kotlin | 298 / 12.5 KB | `data class MdSpan`, `data class MdListItem`, `data class MdNumberedItem`, `sealed interface MdBlock`, `data class Paragraph`, `data class Heading`, `data class Bullets`, `data class Numbered`, `data class Table`, `data class Code` (+4 more); fn: `parse`, `flushParagraph`, `withoutOpenLink`, `inline`, `flush` | - | A run of text with one style. |
| `app/src/main/java/com/nosih/ui/chat/MarkdownText.kt` | Kotlin | 204 / 9.2 KB | fn: `toAnnotated`, `MarkdownText` | `@Composable`; nosih-deps: 3 (`ui.theme.PlexMono`, `ui.theme.PuColors`, `ui.theme.pu`) | Jetpack Compose Markdown renderer supporting inline spans, code blocks, lists, links, and tables inside assistant replies. |
| `app/src/main/java/com/nosih/ui/chat/MessageList.kt` | Kotlin | 600 / 26.0 KB | `data class MessageRow`; fn: `messageRows`, `MessageList`, `copyToClipboard`, `UserBubble`, `AgentDot`, `ThinkingDots` | `@Composable`; nosih-deps: 19 (`app.AppGraph`, `app.ReadAloud`, `cards.CardAction`) | Lazy chat transcript composable rendering persisted messages, live streaming replies, step logs, citations, and rich cards. |
| `app/src/main/java/com/nosih/ui/chat/ModelSheet.kt` | Kotlin | 298 / 13.7 KB | `data class ModelChoices`; fn: `ModelSheet`, `ModelSettingsContent` | `@Composable`; nosih-deps: 13 (`app.MODEL_PRESETS`, `app.ReasoningEffort`, `app.SettingsStore`) | Bottom-sheet and inline settings UI for switching local/cloud LLM providers, reasoning effort, and fast-mode options. |
| `app/src/main/java/com/nosih/ui/chat/TableColumns.kt` | Kotlin | 75 / 3.7 KB | `data class TableCell`; fn: `isAtomicValue`, `tableColumnWidths` | - | A table cell as the width calculation sees it: its plain [text] and [width], the space it takes on one line. |
| `app/src/main/java/com/nosih/ui/chat/TodayTiles.kt` | Kotlin | 221 / 10.8 KB | `class TodayTileActions`; fn: `TodayTiles`, `TodayTilesWide` | `@Composable`; nosih-deps: 7 (`i18n.tr`, `today.TodaySummary`, `today.TodayTile`) | What tapping a tile does: the parcel question, the digest screen, or an event's card conversation. |

### Package: com.nosih.ui.connectors

_1 file · 630 LOC · 29.1 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/ui/connectors/ConnectorsScreen.kt` | Kotlin | 630 / 29.1 KB | `data class PhoneSource`; fn: `ConnectorsScreen`, `describe`, `act`, `loginServer`, `add` | `@Composable` `Coroutines`; nosih-deps: 14 (`connectors.Connectors`, `connectors.GoogleOAuth`, `i18n.tr`) | One "폰 안" tile: a phone data source and whether the app may read it. |

### Package: com.nosih.ui.digest

_1 file · 406 LOC · 20.0 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/ui/digest/DigestScreen.kt` | Kotlin | 406 / 20.0 KB | `object DigestText`; fn: `lead`, `replyPrompt`, `trackPrompt`, `restLine`, `parcelLine`, `DigestScreen`, `prompt` | `@Composable`; nosih-deps: 20 (`app.AppGraph`, `i18n.tr`, `phone.NosihNotificationListener`) | Texts and prompts of the digest screen; pure so they can be tested. Prompts name an item by its group and position (and our own clock text), never by notification text, which is th... |

### Package: com.nosih.ui.fold

_2 files · 427 LOC · 19.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/ui/fold/FoldLayout.kt` | Kotlin | 173 / 8.2 KB | `enum class Posture`, `enum class FoldMode`, `data class FoldLayout`, `data class FlexButton`, `data class PaneCard`, `object FoldLayoutPolicy`; fn: `keyOf`, `decide`, `resultCard`, `latestReply`, `flexReply`, `cardIsOutdated`, `chatColumnDp`, `posture` (+3 more) | nosih-deps: 10 (`cards.CardAction`, `cards.CardActions`, `cards.CardSpec`) | How the device is bent: [TABLETOP] is half opened with a horizontal hinge, [BOOK] with a vertical one. |
| `app/src/main/java/com/nosih/ui/fold/FoldScreens.kt` | Kotlin | 254 / 11.1 KB | fn: `rememberPosture`, `rememberMultiWindow`, `ResultPane`, `FlexScreen` | `@Composable`; nosih-deps: 16 (`cards.CardAction`, `chat.StepLog`, `i18n.tr`) | The device posture from Jetpack WindowManager; FLAT where there is no hinge. |

### Package: com.nosih.ui.home

_1 file · 124 LOC · 5.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/ui/home/NudgeCards.kt` | Kotlin | 124 / 5.4 KB | fn: `runNudgeAction`, `NudgeCards` | `@Composable`; nosih-deps: 12 (`cards.CardAction`, `i18n.tr`, `proactive.NudgeAction`) | Runs a nudge button, from its home card or its notification: a prompt starts a card-originated run in a new conversation ([startPrompt], so the usual confirmations apply), a place... |

### Package: com.nosih.ui.memory

_1 file · 499 LOC · 22.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/ui/memory/MemoryScreen.kt` | Kotlin | 499 / 22.6 KB | `object MemoryLabels`; fn: `sub`, `newThisWeek`, `filter`, `MemoryScreen`, `act`, `delete` | `@Composable`; nosih-deps: 13 (`i18n.tr`, `memory.Confidence`, `memory.Memory`) | Texts of the memory screen; pure so they can be tested. |

### Package: com.nosih.ui.routines

_3 files · 1,054 LOC · 53.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/ui/routines/RoutineBuilderScreen.kt` | Kotlin | 446 / 26.3 KB | fn: `RoutineBuilderScreen`, `built`, `searchPlace`, `here` | `@Composable`; nosih-deps: 26 (`app.AppGraph`, `i18n.tr`, `phone.AndroidLocationSource`) | Jetpack Compose routine editor configuring time, place geofence, notification, device, and calendar triggers alongside actions and guardrails. |
| `app/src/main/java/com/nosih/ui/routines/RoutineParts.kt` | Kotlin | 220 / 9.5 KB | fn: `RadiusMap`, `Cap`, `Chip`, `ActTag`, `ActTags`, `Steps`, `InfoRow`, `Field` (+1 more) | `@Composable`; nosih-deps: 6 (`i18n.tr`, `routine.RoutineStep`, `ui.cards.OsmAttribution`) | Board RoutineBuilder's place map: the point and its radius as a dashed-edge orange circle. Not interactive. |
| `app/src/main/java/com/nosih/ui/routines/RoutinesScreen.kt` | Kotlin | 388 / 17.8 KB | fn: `RoutinesScreen`, `appLabel`, `launchableApps` | `@Composable`; nosih-deps: 17 (`i18n.tr`, `routine.Routine`, `routine.RoutineDraft`) | Board Routines: a sentence box (sent to the chat, where make_routine shows a preview), a suggestion, the routines with their switches, last result and "지금 실행", and the eight templa... |

### Package: com.nosih.ui.settings

_6 files · 1,937 LOC · 99.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/ui/settings/Licenses.kt` | Kotlin | 64 / 2.6 KB | `data class LicensedLibrary`, `data class LicenseText`, `data class LicenseNotices`, `object Licenses`, `class File`, `class Library`, `class Person`, `class License`; fn: `parse` | `@Serializable` | One bundled library as the AboutLibraries Gradle plugin lists it. |
| `app/src/main/java/com/nosih/ui/settings/LicensesScreen.kt` | Kotlin | 159 / 7.3 KB | fn: `LicensesPage` | `@Composable`; nosih-deps: 6 (`R`, `i18n.tr`, `ui.theme.IconBtn`) | "오픈소스 라이선스" (Settings → 정보): the libraries bundled in this build and the licences they come under. |
| `app/src/main/java/com/nosih/ui/settings/NudgeSettingsScreen.kt` | Kotlin | 312 / 13.7 KB | `enum class NudgeDialog`; fn: `NudgeSettingsScreen`, `closeHint`, `changed` | `@Composable`; nosih-deps: 13 (`app.AppGraph`, `app.QuietHours`, `i18n.tr`) | Choices of the board's value rows. |
| `app/src/main/java/com/nosih/ui/settings/Permissions.kt` | Kotlin | 117 / 6.7 KB | `enum class PermissionKey`, `data class PermissionStatus`, `object Permissions`; fn: `check`, `status`, `open` | nosih-deps: 3 (`i18n.tr`, `phone.NosihNotificationListener`, `service.NosihAccessibilityService`) | Centralized Android runtime and special-access permission inspector surfacing status and deep-link settings intents. |
| `app/src/main/java/com/nosih/ui/settings/SettingsChoices.kt` | Kotlin | 44 / 2.6 KB | `enum class Choice`; fn: `label`, `summaryLabel`, `quietLabel` | nosih-deps: 9 (`app.AssistAction`, `app.ControlSpeed`, `app.FontSize`) | The settings that open a choice dialog. |
| `app/src/main/java/com/nosih/ui/settings/SettingsScreen.kt` | Kotlin | 1,241 / 66.8 KB | `data class AccountInfo`, `data class MemorySettings`; fn: `SettingsScreen`, `styleSummary` | `@Composable`; nosih-deps: 31 (`BuildConfig`, `agent.AnswerLength`, `agent.Personalization`) | Jetpack Compose application settings screen configuring accounts, model selection, memory controls, connectors, voice, and privacy toggles. |

### Package: com.nosih.ui.theme

_3 files · 596 LOC · 23.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/ui/theme/Controls.kt` | Kotlin | 234 / 8.4 KB | `enum class ButtonKind`; fn: `IconBtn`, `SendCircle`, `StopCircle`, `PuSwitch`, `PuRadio`, `Segmented`, `FastTag`, `PuButton` (+1 more) | `@Composable`; nosih-deps: 1 (`i18n.tr`) | The boards' '.ib': a 44dp round transparent icon button. |
| `app/src/main/java/com/nosih/ui/theme/Icons.kt` | Kotlin | 104 / 5.7 KB | `object PuIcons` | - | Line icons copied from the design boards' SVGs (24×24 viewBox, round caps). Tint them with 'Icon(tint = …)'. |
| `app/src/main/java/com/nosih/ui/theme/Theme.kt` | Kotlin | 258 / 9.3 KB | `data class PuColors`; fn: `isDark`, `NosihTheme` | `@Composable`; nosih-deps: 2 (`R`, `app.ThemeMode`) | Design tokens for the light and dark themes. |

### Package: com.nosih.ui.usage

_1 file · 297 LOC · 12.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/ui/usage/UsageScreen.kt` | Kotlin | 297 / 12.8 KB | `object UsageText`; fn: `dayLabel`, `shares`, `tokens`, `UsageScreen` | `@Composable`; nosih-deps: 15 (`app.AuthMode`, `app.SettingsStore`, `auth.PlanConfig`) | Texts of the usage screens; pure so they can be tested. |

### Package: com.nosih.ui.voice

_3 files · 613 LOC · 26.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/ui/voice/VoiceInput.kt` | Kotlin | 251 / 10.4 KB | `class VoiceInput`; fn: `toggle`, `done`, `interrupt`, `cancel`, `rememberVoiceInput`, `rememberDraftVoiceInput`, `InterruptOnPause` | `@Composable`; nosih-deps: 10 (`app.AppGraph`, `app.dictationWaitNow`, `app.voiceLanguageNow`) | How long an inline voice error stays before the input comes back. |
| `app/src/main/java/com/nosih/ui/voice/VoiceSheet.kt` | Kotlin | 99 / 4.4 KB | fn: `VoiceSheet` | `@Composable`; nosih-deps: 4 (`i18n.tr`, `ui.theme.IconBtn`, `ui.theme.PuIcons`) | The assistant's voice sheet (AssistVoiceActivity): a compact card at the bottom, styled like the assistant sheet, with the [VoiceOrb], the live words and a × to cancel. Slides in,... |
| `app/src/main/java/com/nosih/ui/voice/VoiceViews.kt` | Kotlin | 263 / 11.6 KB | fn: `VoiceWave`, `VoiceBar`, `VoiceOrb`, `VoiceCaption` | `@Composable`; nosih-deps: 6 (`i18n.tr`, `ui.theme.IconBtn`, `ui.theme.PuIcons`) | Live waveform: [bars] rounded bars that breathe while quiet and rise with [level] (0..1), tallest in the middle. Shared by the composer, the fold voice button and the assistant's v... |

### Package: com.nosih.understand

_12 files · 1,866 LOC · 86.9 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/understand/DigestGroups.kt` | Kotlin | 75 / 3.7 KB | `enum class DigestBucket`, `object DigestGroups`; fn: `label`, `of`, `needsReply`, `group`, `spendTotal`, `notice` | nosih-deps: 2 (`i18n.tr`, `phone.StoredNotification`) | The groups of the board "Digest", in its order; [id] is the stable name, [tone] the digest card's group tone. |
| `app/src/main/java/com/nosih/understand/EventMerger.kt` | Kotlin | 176 / 9.2 KB | `sealed interface EventTarget`, `data class Existing`, `data class New`, `sealed interface ParcelTarget`, `data class FactRow`, `data class NewMoneyEvent`, `data class MoneyJoin`, `data class Cancellation`, `data class ParcelUpdate`, `data class MergePlan` (+1 more); fn: `plan`, `sameMoney`, `joinsEvent`, `cancelsEvent`, `cancelsItem`, `compatible`, `find` | nosih-deps: 1 (`phone.StoredNotification`) | Notification understanding merger correlating classified notifications into deduplicated financial events, parcel trackers, and fact rows. |
| `app/src/main/java/com/nosih/understand/Judgment.kt` | Kotlin | 115 / 3.8 KB | `enum class NoticeKind`, `enum class Sender`, `enum class ParcelStage`, `data class ParcelInfo`, `sealed interface Ref`, `data class Event`, `data class Batch`, `data class NoticeJudgment`, `object Money`; fn: `of`, `label`, `minorDigits`, `format` | nosih-deps: 2 (`i18n.Lang`, `i18n.tr`) | What a notification is about, as the model judged it. [wire] is the value in the model's JSON and in chat.db. |
| `app/src/main/java/com/nosih/understand/JudgmentCheck.kt` | Kotlin | 42 / 2.1 KB | `object JudgmentCheck`; fn: `amountAppears`, `clean` | nosih-deps: 1 (`phone.StoredNotification`) | Checks a model judgment against the notification it is about. This is not understanding: the model decides what a notification means, and this only refuses an amount the text never... |
| `app/src/main/java/com/nosih/understand/LocalNotificationClassifier.kt` | Kotlin | 549 / 23.9 KB | `enum class LocalIntentCategory`, `data class LocalIntentClassification`, `object LocalNotificationClassifier`, `data class ExtractedMoney`, `class LocalClassifierModelClient`, `class LocalClassifierFallbackClient`; fn: `classifyNotification`, `classifyUtterance`, `extractMoney`, `toWireJson`, `next` | `Coroutines`; nosih-deps: 6 (`model.InputItem`, `model.ModelClient`, `model.ModelTurn`) | Role 7 specialized on-device classification model for notifications, messages, transactions, parcels, tasks, and conversational intents without invoking the Main LLM or cloud APIs. |
| `app/src/main/java/com/nosih/understand/SqlPort.kt` | Kotlin | 62 / 2.1 KB | `interface SqlPort`, `interface SqlRow`, `class ChatDbSqlPort`; fn: `exec`, `insert`, `query`, `transaction`, `long`, `string` | nosih-deps: 1 (`chat.ChatDb`) | The few SQL calls [UnderstandingStore] needs, so the same store runs on the phone and on plain SQLite in tests. |
| `app/src/main/java/com/nosih/understand/UnderstandPrompt.kt` | Kotlin | 196 / 10.7 KB | `data class RecentEvent`, `object UnderstandPrompt`; fn: `input`, `at`, `parse` | nosih-deps: 2 (`model.InputItem`, `phone.StoredNotification`) | A stored payment or parcel the model may tie a new notification to. |
| `app/src/main/java/com/nosih/understand/UnderstandRun.kt` | Kotlin | 129 / 5.9 KB | `interface UnderstandDeps`, `sealed interface RunResult`, `data object Disabled`, `data object NoBackend`, `data object NothingReady`, `data class Done`, `data class OverBudget`, `data class TooSoon`, `data class Paused`, `data class Failed` (+1 more); fn: `enabled`, `client`, `notifications`, `recordUsage`, `appLanguage`, `zone`, `now`, `pokeProactive` (+2 more) | `Coroutines`; nosih-deps: 3 (`model.ModelClient`, `model.ModelException`, `phone.StoredNotification`) | What [UnderstandRun] needs from the app; a fake in tests. |
| `app/src/main/java/com/nosih/understand/UnderstandText.kt` | Kotlin | 26 / 1.3 KB | `object UnderstandText`; fn: `subtitle`, `showNotice` | nosih-deps: 3 (`app.AuthMode`, `app.ModelProviders`, `i18n.tr`) | The words of Settings "알림 내용 분석" and its one-time notice. |
| `app/src/main/java/com/nosih/understand/UnderstandWorker.kt` | Kotlin | 156 / 6.8 KB | `class UnderstandWorker`, `class AppDeps`, `object UnderstandScheduler`; fn: `doWork`, `enabled`, `client`, `notifications`, `recordUsage`, `appLanguage`, `zone`, `now` (+6 more) | `Coroutines`; nosih-deps: 9 (`NosihRuntime`, `app.AppGraph`, `i18n.Lang`) | Runs [UnderstandRun] in the background and books the next run from its result. |
| `app/src/main/java/com/nosih/understand/UnderstandingStore.kt` | Kotlin | 229 / 12.0 KB | `class UnderstandingStore`; fn: `noteArrival`, `pendingBatch`, `nextReadyAt`, `pendingCount`, `fail`, `postpone`, `dropOrphans`, `callsOn` (+6 more) | - | The understanding tables of chat.db (v8): one fact per notification with its analysis status, the payments and parcels notices add up to, and the daily call count. Plain blocking c... |
| `app/src/main/java/com/nosih/understand/UnderstoodData.kt` | Kotlin | 111 / 5.4 KB | `data class PaymentRecord`, `data class RefundRecord`, `data class NoticeFact`, `data class ParcelRecord`, `class UnderstoodData`; fn: `payments`, `refunds`, `parcels`, `facts`, `pendingCount`, `coverageStart`, `of`, `parcelsToday` (+1 more) | nosih-deps: 1 (`chat.ChatDb`) | A payment as the user spent it: all its notices counted once, less what was cancelled. |

### Package: com.nosih.usage

_1 file · 160 LOC · 6.9 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/usage/UsageStore.kt` | Kotlin | 160 / 6.9 KB | `enum class RequestKind`, `data class UsageRow`, `data class DayUsage`, `object UsageDays`, `class UsageStore`, `class Helper`; fn: `fill`, `record`, `clear`, `daily`, `onCreate`, `onUpgrade` | `Coroutines` | What a model request was for (board Usage's breakdown). |

### Package: com.nosih.vdisplay

_7 files · 6,492 LOC · 269.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/vdisplay/DisplayGeometry.kt` | Kotlin | 306 / 11.9 KB | `data class DisplayFrameGeometry`, `data class PhoneViewport`, `object FrameMath`, `object FrameFreshness`, `enum class Serve`; fn: `resized`, `previewWidth`, `previewSize`, `copyStridedFrame`, `uprightDisplayFrame`, `phoneViewport`, `normalizeTouchCoord`, `scaleTouchToDisplay` (+12 more) | `Coroutines` | Rotation-aware geometry for a VirtualDisplay backed by a fixed physical [ImageReader] buffer. 'rotation' uses Android Surface constants ('0' = 0°, '1' = 90°, '2' = 180°, '3' = 270°... |
| `app/src/main/java/com/nosih/vdisplay/NosihAgentPipOverlay.kt` | Kotlin | 1,339 / 52.7 KB | `object PipPhysics`, `enum class Corner`, `data class Bounds`, `data class Motion`, `class Spring`, `object PipSizing`, `data class Size`, `class TouchEventPacket`, `data class PointerSample`, `class ActivePointerSlot` (+4 more); fn: `position`, `restingInsets`, `at`, `project`, `snapCorner`, `step`, `settled`, `scale` (+8 more) | `@Composable` `Coroutines`; nosih-deps: 3 (`core.run.ManualControl`, `ui.theme.PuIcons`, `ui.theme.pu`) | Floating Picture-in-Picture preview overlay with damped-velocity drag physics and live touch forwarding for hidden VirtualDisplay tasks. |
| `app/src/main/java/com/nosih/vdisplay/NosihDisplayShell.kt` | Kotlin | 590 / 25.7 KB | `enum class BackendMode`, `enum class DisplayLaunchStatus`, `data class DisplayBackendCapabilities`, `interface NosihDisplayBackend`, `open class StandardVirtualDisplayBackend`, `interface PrivilegedShellBridge`, `class PrivilegedDisplayBackend`, `object NosihDisplayBackendFactory`; fn: `fromCode`, `createDisplay`, `resizeDisplay`, `releaseDisplay`, `startApp`, `startAppInUser`, `startView`, `startShareText` (+21 more) | nosih-deps: 1 (`core.screen.uistate.SystemCommandResult`) | Execution tier backing NOSIH's hidden display and multi-display automation. |
| `app/src/main/java/com/nosih/vdisplay/NosihVirtualDisplayEngine.kt` | Kotlin | 834 / 32.7 KB | `enum class VirtualDisplayState`, `data class VirtualDisplayTelemetry`, `class NosihVirtualDisplayEngine`, `class LazyVirtualDisplay`, `interface NosihPipInput`, `class VirtualDisplayPipInput`; fn: `resize`, `setHighActivityWindow`, `setPipViewing`, `setInteractiveQuality`, `setActivePackage`, `setPaused`, `latestFramePng`, `lastFrameAt` (+18 more) | `Coroutines`; nosih-deps: 2 (`core.run.ManualControl`, `core.screen.visual.FrameGrid`) | Lifecycle & operational states of NOSIH's hidden VirtualDisplay. |
| `app/src/main/java/com/nosih/vdisplay/ScreenSpillGuard.kt` | Kotlin | 774 / 32.5 KB | `object MainScreenSpill`, `data class Arrival`, `data class Tap`, `sealed interface Verdict`, `data class PullBack`, `data class InUse`, `enum class Handling`, `data class LastStart`, `data class UserPick`, `sealed interface PickResult` (+6 more); fn: `isUserTap`, `userActive`, `decide`, `handling`, `picked`, `needsUser`, `authenticatorUi`, `lastStart` (+12 more) | `Coroutines`; nosih-deps: 5 (`core.device.access.AppAccessPolicy`, `core.screen.uistate.ActionResult`, `core.screen.uistate.LaunchChoice`) | Pure decision logic for detecting when an app started by NOSIH on the hidden VirtualDisplay escapes onto the user's main screen ('Display.DEFAULT_DISPLAY'). |
| `app/src/main/java/com/nosih/vdisplay/VirtualScreenPort.kt` | Kotlin | 1,465 / 66.4 KB | `object VirtualDisplayEventBus`, `data class DisplayEventSnapshot`, `class VirtualScreenRead`, `object VirtualScreenReader`, `class VirtualScreenPort`; fn: `mainInteractionCount`, `windowGeneration`, `eventsFor`, `notifications`, `windowChanges`, `onAccessibilityEvent`, `windowsOn`, `contentWindows` (+57 more) | `Coroutines`; nosih-deps: 39 (`agent.AgentActionPolicy`, `agent.AgentActionRequest`, `agent.PolicyDecisionKind`) | Lightweight display-scoped accessibility event bus. |
| `app/src/main/java/com/nosih/vdisplay/VirtualTouchAndInput.kt` | Kotlin | 1,184 / 47.9 KB | `class NodeEntry`, `class NodeSnapshot`, `class NodeIds`, `sealed interface Lookup`, `class Current`, `class Old`, `data object Unknown`, `object ClickFallback`, `data class Candidate`, `object ChangeWait` (+7 more); fn: `ancestors`, `selfAndAncestors`, `breadthFirst`, `ancestorOrSelf`, `isClickableTarget`, `isLongClickableTarget`, `awaitSystemCallback`, `gestureResultWaitMs` (+37 more) | `Coroutines`; nosih-deps: 20 (`core.cap.phone.GesturePacing`, `core.cap.phone.PHONE_SNAPSHOT_PREFIX`, `core.cap.phone.TypingPacing`) | Accessibility node traversal utilities and snapshot history buffer supporting touch dispatch and stale element relocation on virtual displays. |

### Package: com.nosih.vision

_1 file · 1,135 LOC · 49.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/vision/CameraDocumentIntelligenceEngine.kt` | Kotlin | 1,135 / 49.7 KB | `enum class DocumentCategory`, `enum class DeadlineUrgency`, `data class SelfieCaptureRequest`, `data class CapturedPhotoTaskRecord`, `data class OcrExtractionResult`, `data class ExtractedAmount`, `data class ExtractedDeadline`, `data class ReminderProposal`, `data class DocumentPersistenceReceipt`, `data class DocumentIntelligenceResult` (+4 more); fn: `toSummaryText`, `recognizeText`, `describeImage`, `buildSelfieCaptureIntent`, `recordCapturedPhotoTask`, `extractTextFromBitmap`, `analyzeDocumentBitmap`, `analyzeScreenshotWithVision` (+7 more) | `Coroutines`; nosih-deps: 6 (`kg.KgNodeType`, `kg.SqliteKnowledgeGraphStore`, `memory.MemorySecrets`) | Document category inferred locally from OCR or extracted screenshot text. |

### Package: com.nosih.voice

_7 files · 1,794 LOC · 73.1 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/voice/DictationFlow.kt` | Kotlin | 302 / 11.1 KB | `class DictationFlow`, `interface Host`; fn: `now`, `start`, `stop`, `cancel`, `after`, `clearTimer`, `ready`, `beginningOfSpeech` (+9 more) | - | One tap of the in-app mic, kept open until the user has been quiet for the chosen wait. A recognition service ends an utterance after a pause of its own choosing, often a second or... |
| `app/src/main/java/com/nosih/voice/DictationIntent.kt` | Kotlin | 21 / 1.2 KB | fn: `withSegmentedSession` | - | Asks the recognition service for a segmented session (Android 13): one utterance kept open through pauses, with each phrase returned through RecognitionListener.onSegmentResults as... |
| `app/src/main/java/com/nosih/voice/DictationSession.kt` | Kotlin | 110 / 4.2 KB | `class DictationSession`, `class Host`, `class Utterance`; fn: `listen`, `stop`, `close`, `now`, `start`, `cancel`, `after`, `clearTimer` (+17 more) | - | Runs one [DictationFlow] on Android's [recognizer]: the mic stays open across the service's own endings for the wait and pause chosen at [start], up to the original tap's deadline.... |
| `app/src/main/java/com/nosih/voice/DictationWindow.kt` | Kotlin | 151 / 6.1 KB | `class DictationWindow`; fn: `ready`, `remaining`, `partial`, `endOfSpeech`, `resumed`, `phrase`, `complete`, `dropUnconfirmed` (+1 more) | - | One mic tap can span several short utterances returned by an Android recognition service. A service that is asked to listen on through pauses can also return several phrases inside... |
| `app/src/main/java/com/nosih/voice/VoiceAccessibilityBridge.kt` | Kotlin | 697 / 28.9 KB | `data class SupportedLanguage`, `data class CompanionVoiceTurn`, `class VoiceAccessibilityBridge`, `data class PendingSpeech`; fn: `setLanguage`, `setSeniorAccessibleMode`, `setVoiceRepliesEnabled`, `initTts`, `speak`, `recordVoiceTurn`, `clearVoiceContext`, `interruptForFollowUp` (+16 more) | - | Multilingual voice-first accessibility bridge managing localized speech recognition and TTS across Indian and global languages. |
| `app/src/main/java/com/nosih/voice/VoiceRecognizer.kt` | Kotlin | 282 / 11.3 KB | `class VoiceRecognizer`, `class Listener`; fn: `start`, `stop`, `cancel`, `interrupt`, `fail`, `clearError`, `destroy`, `onReadyForSpeech` (+9 more) | nosih-deps: 2 (`NosihRuntime`, `app.SettingsStore`) | Runs Android's SpeechRecognizer without the system dialog and exposes what the mic UI draws as [state]. The recognised text goes to [onText] once per session. Main thread only; cal... |
| `app/src/main/java/com/nosih/voice/VoiceState.kt` | Kotlin | 231 / 10.3 KB | `enum class VoicePhase`, `enum class VoiceError`, `data class VoiceState`, `sealed interface VoiceEvent`, `data object Start`, `data object Ready`, `data class Rms`, `data class Partial`, `data object EndOfSpeech`, `data class Final` (+7 more); fn: `reduce`, `finalText`, `rmsLevel`, `voiceErrorOf`, `shouldReconnect`, `reconnectAfter`, `speechLanguageTag`, `voiceLanguageNow` (+3 more) | `Coroutines`; nosih-deps: 3 (`app.SettingsStore`, `app.VoiceLanguage`, `i18n.tr`) | In-app speech input, the pure part: what the mic UI shows ([VoiceState]), how recognizer callbacks change it ([reduce]), which recognizer to use ([pickVoiceEngine]) and in which la... |

### Package: com.nosih.widget

_18 files · 2,400 LOC · 107.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/main/java/com/nosih/widget/AskBarWidget.kt` | Kotlin | 154 / 6.0 KB | `class AskBarWidget`, `class AskBarWidgetReceiver`; fn: `provideGlance`, `loadChips` | `@Composable` `Coroutines`; nosih-deps: 5 (`R`, `app.AppGraph`, `i18n.tr`) | A search-bar widget: the bar opens the quick-ask window with the keyboard up, the mic starts voice input, and up to three chips guess what the user would ask now ([AskChips]: their... |
| `app/src/main/java/com/nosih/widget/AskChips.kt` | Kotlin | 111 / 5.9 KB | `data class AskChip`, `object AskChips`; fn: `pick`, `add`, `habitual`, `dueRoutine`, `timeOfDay`, `label`, `hourDistance` | nosih-deps: 7 (`i18n.tr`, `proactive.AskKinds`, `proactive.AskRecord`) | One chip of the ask-bar widget: [label] is shown, [prompt] is what a tap sends. |
| `app/src/main/java/com/nosih/widget/BriefPrompt.kt` | Kotlin | 122 / 6.8 KB | `data class BriefFacts`, `object BriefPrompt`; fn: `input`, `lines`, `upcoming`, `local`, `clean` | nosih-deps: 6 (`i18n.Lang`, `i18n.tr`, `model.InputItem`) | What the Today brief is written from: the phone's own data for the rest of the day. |
| `app/src/main/java/com/nosih/widget/BriefWork.kt` | Kotlin | 168 / 7.2 KB | `data class BriefState`, `class BriefStore`, `class BriefWorker`; fn: `save`, `refreshing`, `stale`, `get`, `doWork`, `refresh`, `schedule`, `cancel` | `Coroutines`; nosih-deps: 9 (`app.AppGraph`, `app.SettingsStore`, `model.ModelOptions`) | The Today brief as the widget shows it: [text] written at [at] (0: never), by the model when [ai]. |
| `app/src/main/java/com/nosih/widget/LiveTask.kt` | Kotlin | 70 / 3.0 KB | `sealed interface LiveView`, `data class Running`, `data class Idle`, `data object Empty`, `object LiveTask`; fn: `map`, `currentStep`, `progress`, `firstLine`, `clip` | - | What the live-task widget shows; mapped from the runner's state by [LiveTask.map]. |
| `app/src/main/java/com/nosih/widget/LiveTaskWidget.kt` | Kotlin | 169 / 8.5 KB | `class LiveTaskWidget`, `data class LastResult`, `class LiveTaskWidgetReceiver`; fn: `provideGlance`, `lastResult` | `@Composable` `Coroutines`; nosih-deps: 5 (`R`, `app.AppGraph`, `assist.recentConversation`) | The current task, live: its title, the step the agent is on and a progress bar, with Stop; when idle, the last result's first line with Open and Follow up. [WidgetSync] pushes runn... |
| `app/src/main/java/com/nosih/widget/MemoryWidget.kt` | Kotlin | 97 / 4.3 KB | `class MemoryWidget`, `class MemoryWidgetReceiver`; fn: `provideGlance`, `newest` | `@Composable` `Coroutines`; nosih-deps: 5 (`R`, `app.AppGraph`, `i18n.tr`) | "Remember this": a one-tap capture into the app's memory (the quick-ask window in remember mode, the user's own words, stored as sure), with how many things are remembered and, whe... |
| `app/src/main/java/com/nosih/widget/QuickActionsConfigActivity.kt` | Kotlin | 195 / 8.8 KB | `class QuickActionsConfigActivity`; fn: `onCreate` | `@Composable`; nosih-deps: 10 (`app.AppGraph`, `app.ThemeMode`, `i18n.tr`) | Edits the quick-actions tiles: a label, the prompt sent on a tap, and a glyph, up to [QuickTiles.MAX_TILES]. Opened by the launcher when a grid is placed or reconfigured, and from... |
| `app/src/main/java/com/nosih/widget/QuickActionsWidget.kt` | Kotlin | 128 / 5.4 KB | `class QuickActionsWidget`, `class QuickActionsWidgetReceiver`; fn: `provideGlance`, `grid`, `configIntent` | `@Composable` `Coroutines`; nosih-deps: 2 (`R`, `i18n.tr`) | A grid of the user's saved prompts ([QuickTileStore]); a tap starts the prompt in the chat like a card button, so sends, payments and deletions still ask first. The pencil opens [Q... |
| `app/src/main/java/com/nosih/widget/QuickAskActivity.kt` | Kotlin | 270 / 11.8 KB | `class QuickAskActivity`; fn: `onCreate` | `@Composable`; nosih-deps: 14 (`app.AppGraph`, `app.ThemeMode`, `app.VoiceLanguage`) | The widgets' compact quick-ask: a sheet over the home screen with the keyboard up. What the user types (or says) goes to the chat as their own message ([WidgetPrompt.typed]), throu... |
| `app/src/main/java/com/nosih/widget/QuickTiles.kt` | Kotlin | 109 / 4.8 KB | `enum class TileIcon`, `data class QuickTile`, `object QuickTiles`, `data class Wire`, `class QuickTileStore`; fn: `fromWire`, `defaults`, `clean`, `encode`, `decode`, `tiles`, `save`, `reset` (+1 more) | `@Serializable`; nosih-deps: 1 (`i18n.tr`) | The glyph of a quick-action tile; [wire] is its name in the saved JSON. |
| `app/src/main/java/com/nosih/widget/RoutineRows.kt` | Kotlin | 33 / 1.5 KB | `data class RoutineRow`, `object RoutineRows`; fn: `rows`, `label` | nosih-deps: 4 (`i18n.tr`, `routine.NextRun`, `routine.Routine`) | One routine on the widget: [whenText] is its trigger, [next] the next scheduled run ("Today 07:00") or null. |
| `app/src/main/java/com/nosih/widget/RoutinesWidget.kt` | Kotlin | 120 / 4.9 KB | `class RoutinesWidget`, `class RoutinesWidgetReceiver`; fn: `provideGlance` | `@Composable` `Coroutines`; nosih-deps: 3 (`R`, `i18n.tr`, `routine.RoutineSystem`) | The user's routines with their trigger and next scheduled run, each with a run button that does what the routines screen's "지금 실행" does (its own conditions and confirmations apply)... |
| `app/src/main/java/com/nosih/widget/TodayBriefWidget.kt` | Kotlin | 144 / 5.6 KB | `class TodayBriefWidget`, `class TodayBriefWidgetReceiver`; fn: `provideGlance`, `onEnabled`, `onDisabled` | `@Composable` `Coroutines`; nosih-deps: 3 (`R`, `i18n.tr`, `proactive.BriefingText`) | An AI paragraph about the rest of the day (next event, reminders, alarm, parcels, replies), cached and rewritten in the background by [BriefWorker]: every three hours while placed,... |
| `app/src/main/java/com/nosih/widget/WidgetActions.kt` | Kotlin | 76 / 3.4 KB | `object WidgetActions`, `class StopTask`, `class RefreshBrief`, `class RunRoutine`; fn: `verified`, `stop`, `refreshBrief`, `runRoutine`, `routineId`, `onAction` | `Coroutines`; nosih-deps: 4 (`app.AppGraph`, `i18n.tr`, `routine.RoutineSystem`) | Widget buttons that act without opening the app. Each carries a [LaunchToken] over what it does, checked before acting, like every other intent into the app (Glance delivers them t... |
| `app/src/main/java/com/nosih/widget/WidgetLinks.kt` | Kotlin | 87 / 4.4 KB | `data class WidgetPrompt`, `object WidgetLinks`, `enum class QuickAskMode`; fn: `prompt`, `promptOf`, `accept`, `open`, `quickAsk`, `quickAskAction`, `fromWire` | nosih-deps: 3 (`ui.LaunchTargets`, `ui.LaunchToken`, `ui.MainActivity`) | A prompt a widget hands to the chat: [typed] is the user's own words (the quick-ask field), otherwise a chip or tile (started like a result-card button, so it never authorizes a se... |
| `app/src/main/java/com/nosih/widget/WidgetSync.kt` | Kotlin | 115 / 4.7 KB | `data class LiveSnapshot`, `object WidgetSync`; fn: `snapshot`, `live`, `start`, `update`, `throttleLatest` | `Coroutines`; nosih-deps: 2 (`app.AppGraph`, `routine.RoutineSystem`) | The runner's state as the live-task widget needs it; the streaming text is cut to its first line. |
| `app/src/main/java/com/nosih/widget/WidgetUi.kt` | Kotlin | 232 / 10.5 KB | `object WidgetTheme`, `object WidgetText`; fn: `colors`, `WidgetRoot`, `WidgetIcon`, `WidgetLabel`, `WidgetPill`, `WidgetRoundButton`, `WidgetDot`, `WidgetSub` (+7 more) | `@Composable`; nosih-deps: 3 (`R`, `i18n.Lang`, `i18n.tr`) | The widgets' look: one fixed palette on every Android version (a white card, ink text and buttons, light grey fills and a single orange accent) rather than the wallpaper's dynamic... |

### Test Resources: understanding

_1 file · 135 LOC · 10.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/resources/understanding/cases.json` | JSON | 135 / 10.5 KB | `array[19]` | - | JSON array containing 19 top-level items. |

### Tests: com.nosih

_2 files · 201 LOC · 9.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/NosihCoreUnitTest.kt` | Kotlin | 190 / 9.1 KB | `class NosihCoreUnitTest`; fn: `localEmbedderCapturesSemanticOverlapAndRoundTripsBlob`, `memorySecretsBlocksIndianPiiAndCredentials`, `encryptedStorageCodecSealsAndOpensWithPrefix`, `seal`, `open`, `adaptiveComputeOrchestratorRespectsThermalAndHardwareCapabilities`, `kgExtractorProducesPeopleProjectsAndPreferences`, `nightDatasetBuilderMasksPromptsWithMinus100` (+2 more) | `@Test` `Unit Test`; nosih-deps: 21 (`agent.ActionRiskLevel`, `agent.AgentActionPolicy`, `agent.AgentActionRequest`) | Kotlin source defining class NosihCoreUnitTest. |
| `app/src/test/java/com/nosih/SmokeTest.kt` | Kotlin | 11 / 174 B | `class SmokeTest`; fn: `arithmeticWorks` | `@Test` `Unit Test` | Kotlin source defining class SmokeTest. |

### Tests: com.nosih.agent

_34 files · 8,329 LOC · 426.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/agent/AgentLoopTest.kt` | Kotlin | 1,209 / 67.4 KB | `class FakeModelClient`, `class AgentLoopTest`, `class Rig`; fn: `next`, `modelCallRestartsWhenScreenChangesWhileItThinks`, `planUpdateRunsAlongWithOneActionAndExtraActionsAreSentBack`, `eachSuccessfulPlanUpdateStaysAtItsOwnPositionInLiveAndSavedSteps`, `plan`, `independentDataToolsInOneTurnAllRunButOnlyOnePhoneAction`, `aChangeOnlyInDigitsDoesNotRestartTheModelCall`, `modelCallGoesOnWhenScreenStaysTheSame` (+80 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 16 (`app.RunSteps`, `chat.StepLog`, `chat.StepsCodec`) | Kotlin source defining class FakeModelClient, class AgentLoopTest, class Rig. |
| `app/src/test/java/com/nosih/agent/AgentPromptTest.kt` | Kotlin | 135 / 7.3 KB | `class AgentPromptTest`; fn: `includesPersonalizationAndMemoryBlock`, `harnessFavorsFinishedAndCheckedWorkOverSpeed`, `tidyingAFolderIsDoneNotHandedBack`, `assistantPersonaAndAnswerQuality`, `answerLengthMapsToVerbosityAndPromptLine`, `aboutIsCappedAt500Chars` | `@Test` `Unit Test`; nosih-deps: 4 (`memory.Confidence`, `memory.Memory`, `memory.MemoryKind`) | Kotlin source defining class AgentPromptTest. |
| `app/src/test/java/com/nosih/agent/AskAndFinishToolTest.kt` | Kotlin | 41 / 1.9 KB | `class AskAndFinishToolTest`; fn: `finishCarriesStayInApp`, `askWithFewerThanTwoOptionsStillShowsTheCard`, `askSchemaWantsTwoToFourOptions` | `@Test` `Unit Test`; nosih-deps: 2 (`model.InputItem`, `screen.ScreenSnapshot`) | Kotlin source defining class AskAndFinishToolTest. |
| `app/src/test/java/com/nosih/agent/ButtonNamesEnglishTest.kt` | Kotlin | 54 / 2.4 KB | `class ButtonNamesEnglishTest`; fn: `english`, `restore`, `descriptionsNameNoKoreanButton`, `confirmRefusalNamesTheEnglishButton`, `historySummariesNameTheEnglishButtons`, `googleToolsUseTheEnglishConnectorTag` | `@Test` `Unit Test`; nosih-deps: 8 (`cards.CardJson`, `cards.PermissionCard`, `cards.RoutineCard`) | Kotlin source defining class ButtonNamesEnglishTest. |
| `app/src/test/java/com/nosih/agent/ConnectorDispatchTest.kt` | Kotlin | 97 / 5.0 KB | `class ConnectorDispatchTest`, `class FakeConnectors`; fn: `handles`, `call`, `connectorToolsAreOfferedAndDispatchedAndMarkTheRunThirdParty`, `sendConfirmOffNeverWidensARoutineRun`, `withTheSwitchOffAConnectorSendSkipsTheCardOnlyWhenClaimedOnACleanRun`, `executor`, `withoutConnectorsTheNamesAreUnknown` | `@Test` `Coroutines` `Unit Test`; nosih-deps: 6 (`memory.Confidence`, `memory.InMemoryMemoryStore`, `model.InputItem`) | Kotlin source defining class ConnectorDispatchTest, class FakeConnectors. |
| `app/src/test/java/com/nosih/agent/ControlsModuleTest.kt` | Kotlin | 163 / 9.2 KB | `class ControlsModuleTest`; fn: `settled`, `volumeLabelsNameOnlyTheControlsBeingSetInEachLanguage`, `label`, `offersNothingWithoutControls`, `offersAllFiveAsTheUsersOwnData`, `specsDeclareTheirParameters`, `required`, `enumOf` (+5 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 6 (`phone.ControlsTool`, `phone.FakeControls`, `phone.PhoneOutcome`) | flashlight / set_volume / media_control / device_status / set_do_not_disturb through their module: what is offered, and argument errors. |
| `app/src/test/java/com/nosih/agent/CoordinateRiskTest.kt` | Kotlin | 165 / 7.9 KB | `class CoordinateRiskTest`; fn: `unlabeledPointInAPayAppConfirmsAsMoney`, `unlabeledButtonNextToPayTextConfirms`, `unlabeledIndexTapNextToDeleteTextConfirms`, `inAWebViewOnlyATextlessNodeLooksAround`, `anOrdinarySwipeIgnoresPayTextElsewhere`, `theRadiusIsAPhysicalSize`, `onTheUnfoldedFoldDistantTextDoesNotCount`, `containerTextDecidesForAPointOnItsUnlabeledPart` (+2 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 6 (`model.InputItem`, `risk.RiskCategory`, `screen.Bounds`) | Coordinate taps and swipes are judged on the live node, its clickable container and nearby text. |
| `app/src/test/java/com/nosih/agent/FakeDeviceController.kt` | Kotlin | 154 / 5.0 KB | `class FakeDeviceController`; fn: `playingOrInCall`, `snapshot`, `markedScreenshot`, `screenshot`, `click`, `tap`, `longPress`, `swipe` (+14 more) | `Coroutines` `Unit Test`; nosih-deps: 3 (`screen.ScreenSnapshot`, `screen.UiNode`, `service.EdgeGuard`) | Records every call in [calls]; snapshots come from [snapshots] in order, the last one repeating. |
| `app/src/test/java/com/nosih/agent/FakeUserGate.kt` | Kotlin | 25 / 709 B | `class FakeUserGate`; fn: `confirm`, `ask`, `handToUser` | `Coroutines` `Unit Test`; nosih-deps: 1 (`risk.RiskCategory`) | Kotlin source defining class FakeUserGate. |
| `app/src/test/java/com/nosih/agent/HelperStepObservationsTest.kt` | Kotlin | 166 / 9.2 KB | `class HelperStepObservationsTest`, `enum class End`, `data class Request`, `class Script`, `data class Run`; fn: `next`, `aGenericDelegationIdentifiesItsLastControlOnlyInTheReturnedToolOutput`, `handoff`, `theHelperIsAskedNothingAndOnlyTheMainModelCanDescribeItsLastAction` | `@Test` `Coroutines` `Unit Test`; nosih-deps: 7 (`model.InputItem`, `model.ModelClient`, `model.ModelTurn`) | One request as a model received it. |
| `app/src/test/java/com/nosih/agent/MarkLayoutTest.kt` | Kotlin | 35 / 1.4 KB | `class MarkLayoutTest`; fn: `tagsSitAtTheTopLeftOfTheirElementScaledToTheImage`, `aTagThatWouldCoverAnotherMovesToAFreeCorner`, `tagsStayInsideTheImageAndEmptyElementsGetNone` | `@Test` `Unit Test`; nosih-deps: 1 (`screen.Bounds`) | Kotlin source defining class MarkLayoutTest. |
| `app/src/test/java/com/nosih/agent/MessagingToolsTest.kt` | Kotlin | 516 / 28.0 KB | `class MessagingToolsTest`, `class Notifications`, `class Sms`; fn: `facts`, `accessEnabled`, `recent`, `dismiss`, `canRead`, `canSend`, `query`, `send` (+26 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 21 (`cards.PermissionCard`, `i18n.Lang`, `memory.Confidence`) | Kotlin source defining class MessagingToolsTest, class Notifications, class Sms. |
| `app/src/test/java/com/nosih/agent/ModelRetryMessageTest.kt` | Kotlin | 52 / 2.6 KB | `class ModelRetryMessageTest`; fn: `networkFailureIsSaidInKorean`, `streamEndIsSaidInKorean`, `stoppedEarlyKeepsTheReason`, `stoppedEarlyWithoutACodeOmitsTheParentheses`, `unreadableAnswerIsSaidInKorean`, `serverTextIsStillShownAsIs`, `englishFailuresAreEnglish` | `@Test` `Unit Test`; nosih-deps: 3 (`i18n.Lang`, `model.ModelException`, `model.ModelFailure`) | Kotlin source defining class ModelRetryMessageTest. |
| `app/src/test/java/com/nosih/agent/PeopleModuleTest.kt` | Kotlin | 169 / 8.4 KB | `class PeopleModuleTest`; fn: `canRead`, `recent`, `canWrite`, `insert`, `settled`, `toolsOnlyWithTheirParts`, `bothToolsAreTheUsersOwnData`, `specsNameTheirParameters` (+6 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 9 (`cards.PermissionCard`, `phone.CallEntry`, `phone.CallKind`) | recent_calls and add_contact through their module: what is offered, the confirmation card and permission cards. |
| `app/src/test/java/com/nosih/agent/PermissionNoteTest.kt` | Kotlin | 31 / 968 B | `class PermissionNoteTest`; fn: `remember`, `restore`, `koreanNamesTheKoreanButton`, `englishNamesTheEnglishButtonAndHasNoHangul` | `@Test` `Unit Test`; nosih-deps: 1 (`i18n.Lang`) | Kotlin source defining class PermissionNoteTest. |
| `app/src/test/java/com/nosih/agent/PersonalToolsTest.kt` | Kotlin | 388 / 18.5 KB | `class PersonalToolsTest`; fn: `hasPermission`, `search`, `canRead`, `canWrite`, `events`, `insert`, `next`, `set` (+27 more) | `@Test` `Unit Test`; nosih-deps: 27 (`cards.CardActions`, `cards.CardSpec`, `cards.EventCard`) | Contacts, calendar, alarm and photo tools through the executor: permission cards, confirmations and taint. |
| `app/src/test/java/com/nosih/agent/PhoneToolsTest.kt` | Kotlin | 189 / 9.1 KB | `class PhoneToolsTest`, `class Source`, `class Reminders`; fn: `hasPermission`, `isEnabled`, `current`, `canNotify`, `notifyPermissions`, `oneShot`, `search`, `toolsOnlyWithPhoneAccess` (+9 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 13 (`cards.LatLng`, `cards.PermissionCard`, `cards.PlacesCard`) | Kotlin source defining class PhoneToolsTest, class Source, class Reminders. |
| `app/src/test/java/com/nosih/agent/PlanModuleTest.kt` | Kotlin | 62 / 3.1 KB | `class PlanModuleTest`; fn: `offeredAndEchoesThePlanAsAChecklist`, `emptyPlanIsAnError`, `headingNamesTheCurrentItemOrLabelsTheUpdate`, `nonStringItemTextUsesTheUntitledFallback`, `successiveUpdatesKeepTheirOwnOrderedChecklist` | `@Test` `Unit Test`; nosih-deps: 3 (`i18n.Lang`, `model.InputItem`, `screen.ScreenSnapshot`) | Kotlin source defining class PlanModuleTest. |
| `app/src/test/java/com/nosih/agent/PointRiskReviewTest.kt` | Kotlin | 80 / 3.7 KB | `class PointRiskReviewTest`; fn: `unlabeledIconNextToFilledFieldIsSend`, `unlabeledIconNextToEmptyFieldIsNotSend`, `unlabeledIconInAnotherRowIsNotSend`, `unlabeledSliderSwipeInBankAppConfirms`, `swipeInNonPayAppOrScrollableListIsFree` | `@Test` `Coroutines` `Unit Test`; nosih-deps: 6 (`model.InputItem`, `risk.RiskCategory`, `screen.Bounds`) | Security review #14: unlabeled send icons and slide-to-pay swipes. |
| `app/src/test/java/com/nosih/agent/RiskJudgeTest.kt` | Kotlin | 363 / 19.8 KB | `class RiskJudgeTest`, `class Rig`; fn: `strongKeywordStandsWhenTheJudgeSaysNone`, `strongKeywordIsRaisedButNeverLowered`, `weakKeywordIsClearedByTheJudge`, `judgeAddsRiskWhereTheKeywordsSawNone`, `noJudgmentIsTheKeywordsAlone`, `strongAndWeakKeywords`, `m`, `sendInAPayAppOrOfAnAmountMovesMoney` (+22 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 9 (`model.InputItem`, `risk.RiskCategory`, `risk.RiskGuard`) | Kotlin source defining class RiskJudgeTest, class Rig. |
| `app/src/test/java/com/nosih/agent/RouteRecorderTest.kt` | Kotlin | 239 / 10.6 KB | `class RouteRecorderTest`; fn: `aSearchBecomesStepsByLabelWithTheTypedTextAsASlot`, `stepsThatFailedOrChangedNothingAreLeftOut`, `aRiskyStepMeansNoRoute`, `anAuthorizedSendMeansNoRoute`, `aTapByPointOrOnARepeatedLabelMeansNoRoute`, `helperWorkALoopOrAUsedRouteMeansNoRoute`, `tooShortOrOnlyOpeningAnAppIsNoRoute`, `aLinkMeansNoRoute` (+11 more) | `@Test` `Unit Test`; nosih-deps: 5 (`model.InputItem`, `screen.Bounds`, `screen.ScreenSnapshot`) | Kotlin source defining class RouteRecorderTest. |
| `app/src/test/java/com/nosih/agent/RoutineSendTest.kt` | Kotlin | 190 / 8.9 KB | `class RoutineSendTest`; fn: `savedRecipientAndTextSkipTheCard`, `submitWithTheSavedTextSkipsTheCard`, `anotherRecipientConfirms`, `bodyNamingTheRecipientInAnotherChatConfirms`, `longerNameConfirms`, `groupChatConfirms`, `prefilledDifferentDraftConfirms`, `sendFromAnotherScreenAfterTypingConfirms` (+5 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 7 (`app.Source`, `model.InputItem`, `risk.RiskCategory`) | A routine's "확인 없이 보내기" skips the SEND card only when the live screen is the saved recipient's chat (header title equal to the name) and its one filled message field holds exactly... |
| `app/src/test/java/com/nosih/agent/RoutineToolTest.kt` | Kotlin | 130 / 6.3 KB | `class RoutineToolTest`, `class Search`; fn: `search`, `previewCardOnlyNothingSaved`, `placeNameComesFromPlaceMemory`, `placeCoordinatesInAMemoryNeedNoSearch`, `placeGeocodedWhenNotRemembered`, `invalidRoutineGoesBackToTheModel`, `placeRoutinesNeedPlayServices`, `missingPermissionRidesOnTheCard` (+2 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 11 (`cards.PermissionCard`, `cards.RoutineCard`, `memory.InMemoryMemoryStore`) | Kotlin source defining class RoutineToolTest, class Search. |
| `app/src/test/java/com/nosih/agent/ScreenCaptureReuseTest.kt` | Kotlin | 177 / 8.2 KB | `class ScreenCaptureReuseTest`; fn: `unchangedTreeReusesItsCheckButAnotherWindowWithTheSameLabelGetsChecked`, `partialEmptyAndUnidentifiedTreesNeedAnotherCheckBeforeAnAction`, `waitingForALabelCapturesTheMatchAndTheResult`, `aMissingLabelOnlyCapturesTheScreenReturnedAtTimeout`, `aLabelFirstShownDuringTheFinalCaptureRetryKeepsTheTimeoutAndDoesNotTap`, `aFailedCaptureAtTimeoutWithholdsTheLabelDiagnosisAndKeepsCompletedSteps`, `aLabelFoundBeforeACaptureRetryIsLocatedAgainOnTheVerifiedScreen`, `voiceDuringALabelWaitCancelsThePendingTap` (+1 more) | `@Test` `Unit Test`; nosih-deps: 4 (`model.InputItem`, `screen.Bounds`, `screen.ScreenSnapshot`) | Kotlin source defining class ScreenCaptureReuseTest. |
| `app/src/test/java/com/nosih/agent/ScreenJournalTest.kt` | Kotlin | 106 / 4.8 KB | `class ScreenJournalTest`; fn: `tabsVisitedBackAndForthAreNamed`, `livePricesDoNotMakeAScreenNew`, `manyVisitsNameTheLatestFour`, `theSameStepFromTheSameScreenToTheSameScreenIsCalledALoop`, `openingDifferentItemsFromOneListIsNotALoop`, `aScrollThatNoLongerMovesIsStoppedOnTheThirdTry`, `aCounterGoingUpIsNotALoop`, `digestKeepsTheAppAndFirstLabels` | `@Test` `Unit Test`; nosih-deps: 4 (`screen.Bounds`, `screen.ScreenSnapshot`, `screen.TreeCompressor`) | Kotlin source defining class ScreenJournalTest. |
| `app/src/test/java/com/nosih/agent/ScreenSafetyTest.kt` | Kotlin | 189 / 9.3 KB | `class ScreenSafetyTest`, `class VoiceDevice`; fn: `interruptions`, `tap`, `searchWordInDialogTextDoesNotExemptADelete`, `clearingTheSearchFieldItselfStillPasses`, `confirmedTapUsesTheIndexOnTheScreenThatWasApproved`, `relabelledControlIsNotTappedAfterApproval`, `englishAllowUsesTheConsentText`, `voiceSinceTheLastReadStopsTheTapAndRereads` (+8 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 6 (`model.InputItem`, `risk.RiskCategory`, `screen.Bounds`) | Risk context path (ux fix review #1, #2) and stale indices after dock voice input (#11). |
| `app/src/test/java/com/nosih/agent/StepDescriptionLoopTest.kt` | Kotlin | 668 / 37.3 KB | `class StepDescriptionLoopTest`, `class Script`, `data class SteeredRun`; fn: `next`, `aLabeledLinkKeepsItsIntentSeparateFromItsObservedOutcomeInLiveAndSavedChat`, `absentOrUnusableLinkLabelsUseTheLocalizedFallbackAndStillOpenTheOriginalUri`, `appLinksShowOnlyDestinationHostsAndLeavePrivateRoutesUnexpanded`, `aLinkLabelCannotTurnAFailedOpenIntoASuccessfulOutcome`, `searchObservationRidesTheNextTapWithoutAddingARequestOrDeviceRead`, `run`, `onlyTheAcceptedScreenCanDescribeTheTapAfterASpeculativeRestart` (+20 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 11 (`app.RunSteps`, `chat.StepLog`, `chat.StepsCodec`) | The model's sentence about the previous action: a call of its own, sent with the turn's action. |
| `app/src/test/java/com/nosih/agent/StepNoteModuleTest.kt` | Kotlin | 41 / 1.8 KB | `class StepNoteModuleTest`; fn: `theNoteIsOneSmallTool`, `runningItDoesNothingOnThePhoneAndLeavesTheRunUntainted` | `@Test` `Unit Test`; nosih-deps: 2 (`model.InputItem`, `screen.ScreenSnapshot`) | Kotlin source defining class StepNoteModuleTest. |
| `app/src/test/java/com/nosih/agent/StepObservationsTest.kt` | Kotlin | 158 / 7.8 KB | `class StepObservationsTest`; fn: `acceptedObservationIsBoundToOneActionsNextOrdinaryTurn`, `conflictingOrMalformedObservationsLeaveTheDirectDetailAlone`, `onlyACallToTheNoteToolIsRead`, `onlyAReadableScreenGetsAReference`, `helperTransfersOnlyItsUnconsumedMatchingScreenAndRevokesItsReference`, `aNoteSentInAResponseOfItsOwnIsReadOnceAndNoMoreAreAskedFor`, `aNoteBesideTextIsReadAndTheNextActionIsStillAskedAbout` | `@Test` `Unit Test`; nosih-deps: 4 (`model.InputItem.FunctionCall`, `screen.Bounds`, `screen.CompressedScreen`) | The note as the model sends it: a call of its own, next to the turn's action. |
| `app/src/test/java/com/nosih/agent/StepTimingsTest.kt` | Kotlin | 43 / 1.6 KB | `class StepTimingsTest`; fn: `formatsModelAndToolTimes`, `formatsAnswerOnlyStepWithoutToolPart`, `formatsSeveralToolsAndUnknownSettle`, `toolClockAccumulatesAndResets` | `@Test` `Unit Test` | Kotlin source defining class StepTimingsTest. |
| `app/src/test/java/com/nosih/agent/ToolExecutorTest.kt` | Kotlin | 1,969 / 103.0 KB | `class ToolExecutorTest`; fn: `tickingClockDoesNotProveThatTappingSearchWorked`, `aDispatchedTapIsReportedEvenWhenTheFollowingScreenReadLosesTheService`, `aDeniedActionNeverPublishesADispatch`, `failureReadingTheScreenKeepsTheAcceptedActionAndTheOriginalToolError`, `failureReadingTheFinalBatchScreenKeepsItsPartialCount`, `decliningTheFirstBatchActionSurvivesLosingTheFinalScreen`, `confirm`, `losingTheReplacementScreenPreservesTheStaleTargetReason` (+142 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 12 (`files.ExifInfo`, `files.ExifReader`, `files.FileTools`) | Kotlin source defining class ToolExecutorTest. |
| `app/src/test/java/com/nosih/agent/ToolModuleTest.kt` | Kotlin | 57 / 2.6 KB | `class ToolModuleTest`; fn: `notOfferedUnlessRegistered`, `registeredModuleIsOfferedAfterTheBuiltInTools`, `registeredModuleIsDispatched`, `userTextKeepsTheRunUntainted` | `@Test` `Unit Test`; nosih-deps: 4 (`memory.Confidence`, `memory.InMemoryMemoryStore`, `model.InputItem`) | A module registered next to the built-in ones is offered and dispatched like them (DeviceInfoModule as the example). |
| `app/src/test/java/com/nosih/agent/ToolSpecsPinTest.kt` | Kotlin | 123 / 6.0 KB | `class ToolSpecsPinTest`; fn: `handles`, `call`, `fullToolListIsPinned`, `noToolTellsTheModelToWriteKorean`, `bareToolListIsPinned` | `@Test` `Coroutines` `Unit Test`; nosih-deps: 29 (`chat.ConversationSearch`, `memory.InMemoryMemoryStore`, `model.ToolSpec`) | Pins the tool list the model sees: names, order, descriptions and schemas. They are part of the prompt and its cache, so a refactor of how tools are declared must not change a byte... |
| `app/src/test/java/com/nosih/agent/UserAskedTest.kt` | Kotlin | 145 / 7.0 KB | `class UserAskedTest`; fn: `aCallNeedsACallWordAndTheRecipient`, `aCallByNumber`, `aNameIsAWordOfItsOwn`, `askingAboutCallsIsNotAskingToCall`, `englishCallWordsAreWholeWords`, `alarmsAndTimersAreToldApart`, `stoppingOrLookingIsNotSetting`, `afterThirdPartyTextTheTimeIsNoLongerSurelyTheUsers` (+2 more) | `@Test` `Unit Test`; nosih-deps: 1 (`screen.ScreenSnapshot`) | The word checks that let a call, an alarm, a timer or a new contact go without its card. |

### Tests: com.nosih.app

_21 files · 1,045 LOC · 43.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/app/AgentEventReducerTest.kt` | Kotlin | 62 / 2.2 KB | `class AgentEventReducerTest`; fn: `thinkingSetsPhase`, `actingAddsLine`, `logAddsLineKeepingPhase`, `usageLeavesStateUnchanged`, `chatDetailsDoNotAddOverlayLines`, `finishedAndFailedGoIdleWithLine`, `keepsOnlyLastThreeLines`, `terminalEventClearsCard` (+1 more) | `@Test` `Unit Test`; nosih-deps: 3 (`agent.AgentEvent`, `overlay.AgentPhase`, `overlay.AgentUiState`) | Kotlin source defining class AgentEventReducerTest. |
| `app/src/test/java/com/nosih/app/ChatUserGateTest.kt` | Kotlin | 87 / 3.2 KB | `class ChatUserGateTest`; fn: `cardsCarryTheAskingRunsConversation`, `confirmTrueOnAllow`, `staleAnswerIgnored`, `cancelClearsCard` | `@Test` `Unit Test`; nosih-deps: 1 (`risk.RiskCategory`) | Kotlin source defining class ChatUserGateTest. |
| `app/src/test/java/com/nosih/app/CompatibleEndpointsTest.kt` | Kotlin | 98 / 5.0 KB | `class CompatibleEndpointsTest`; fn: `aBaseUrlGetsItsTrailingSlash`, `aPastedEndpointIsCutBackToTheBase`, `aHostWithoutAPathIsTheRoot`, `plainHttpIsOnlyForThisPhone`, `nonsenseIsInvalid`, `everyPresetParsesToItself`, `presetsAreDistinctAndOnlyLocalServersSkipTheKey`, `theHostedAndLocalServersResearchedIn2026AreOffered` (+3 more) | `@Test` `Unit Test`; nosih-deps: 1 (`app.CompatibleEndpoints.Parsed`) | Kotlin source defining class CompatibleEndpointsTest. |
| `app/src/test/java/com/nosih/app/ConversationStartTest.kt` | Kotlin | 59 / 2.8 KB | `class ConversationStartTest`; fn: `storesInAnExistingConversation`, `aDeletedConversationMovesTheRunToANewOne`, `anUnansweredQuestionFromAnEarlierProcessIsMarkedInterrupted` | `@Test` `Unit Test`; nosih-deps: 2 (`chat.InMemoryChatRepository`, `chat.MessageRole`) | The conversation was deleted (retention, another screen): the message goes to a new one, not nowhere. |
| `app/src/test/java/com/nosih/app/DailySummaryTest.kt` | Kotlin | 40 / 1.6 KB | `class DailySummaryTest`; fn: `nextTimeIsTodayOrTomorrow`, `textCountsGroupsInBoardOrder`, `quietHoursCrossMidnight` | `@Test` `Unit Test`; nosih-deps: 1 (`understand.DigestBucket`) | Kotlin source defining class DailySummaryTest. |
| `app/src/test/java/com/nosih/app/DictationWaitSettingsTest.kt` | Kotlin | 55 / 2.2 KB | `class DictationWaitSettingsTest`, `class MemoryPrefs`; fn: `updateData`, `seal`, `open`, `withoutASavedChoiceTheWaitIsSixSeconds`, `eachChoiceIsKept`, `aSavedValueThatIsNotAChoiceFallsBackToSixSeconds`, `onlyTheListedChoicesCanBeSaved` | `@Test` `Coroutines` `Unit Test`; nosih-deps: 1 (`security.SecretBox`) | The mic waits six seconds unless the user picks three or ten. |
| `app/src/test/java/com/nosih/app/EnglishTextTest.kt` | Kotlin | 28 / 599 B | `class EnglishTextTest`; fn: `english`, `restore`, `fallbackTextReadsInEnglish` | `@Test` `Unit Test`; nosih-deps: 1 (`i18n.Lang`) | Kotlin source defining class EnglishTextTest. |
| `app/src/test/java/com/nosih/app/FullWipeTest.kt` | Kotlin | 23 / 925 B | `class FullWipeTest`; fn: `everyPartRunsAndFailuresAreReported` | `@Test` `Unit Test` | Kotlin source defining class FullWipeTest. |
| `app/src/test/java/com/nosih/app/ModelProvidersTest.kt` | Kotlin | 63 / 3.4 KB | `class ModelProvidersTest`; fn: `fastModeIsForTheChatGptPlanAndAnOpenAiApiKey`, `astraIsOfferedWithTheChatGptPlanAndWithAnApiKey`, `aNewerListedModelBecomesTheDefaultUnlessOneWasPicked`, `aSavedUpgradeFromAnotherFamilyIsIgnored`, `aModelPickedByHandStaysEvenIfItIsTerra`, `grokAndGeminiHaveNoLightModel`, `anOpenAiKeyListsTheGptChatgptAndOFamiliesOnly` | `@Test` `Unit Test` | Kotlin source defining class ModelProvidersTest. |
| `app/src/test/java/com/nosih/app/ModelUpgradeTest.kt` | Kotlin | 44 / 2.1 KB | `class ModelUpgradeTest`; fn: `picksTheHighestVersionOfTheSameFamily`, `aWholeNumberAboveBeatsAPointRelease`, `claudeKeepsItsTier`, `datesAreNotVersions`, `previewsAndOtherVariantsAreAnotherFamily`, `nothingNewerMeansNull`, `geminiIdsMayCarryTheModelsPrefix` | `@Test` `Unit Test` | Kotlin source defining class ModelUpgradeTest. |
| `app/src/test/java/com/nosih/app/PlanPauseTest.kt` | Kotlin | 33 / 1.1 KB | `class PlanPauseTest`; fn: `holdsForAnHourFromTheLimit`, `neverSetOrClearedMeansNoPause`, `anotherProviderIsNotHeldBack`, `aClockMovedBackCannotStretchThePause` | `@Test` `Unit Test` | Kotlin source defining class PlanPauseTest. |
| `app/src/test/java/com/nosih/app/ReadAloudTest.kt` | Kotlin | 16 / 472 B | `class ReadAloudTest`; fn: `linksAreReadByTheirText`, `parenthesesInALinkLeaveNothingBehind` | `@Test` `Unit Test` | Kotlin source defining class ReadAloudTest. |
| `app/src/test/java/com/nosih/app/ReturnPolicyTest.kt` | Kotlin | 78 / 3.7 KB | `class ReturnPolicyTest`; fn: `appRunThatUsedTheDeviceReturnsOnEveryEnding`, `runWithoutDeviceUseStays`, `stayInAppKeepsAFinishedRunInTheOtherApp`, `stayInAppDoesNotApplyToFailures`, `assistRunsNeverReturn`, `routineRunsNeverReturn`, `onlyChatRunsTrustUserAuthorized`, `fallbackOnlyWhenChatNeverResumedSinceLaunch` (+1 more) | `@Test` `Unit Test`; nosih-deps: 1 (`routine.RoutineRun`) | Kotlin source defining class ReturnPolicyTest. |
| `app/src/test/java/com/nosih/app/RoutingUserGateTest.kt` | Kotlin | 35 / 1.3 KB | `class RoutingUserGateTest`; fn: `routesToChatUntilOverlayActive` | `@Test` `Unit Test`; nosih-deps: 2 (`agent.FakeUserGate`, `risk.RiskCategory`) | Kotlin source defining class RoutingUserGateTest. |
| `app/src/test/java/com/nosih/app/RunMemoryPolicyTest.kt` | Kotlin | 63 / 2.6 KB | `class RunMemoryPolicyTest`; fn: `memoryOffTurnsEverythingOff`, `routineRunsNeitherRememberNorForget`, `cardRunsNeitherRememberNorForget`, `userRunsFollowAutoRemember` | `@Test` `Unit Test`; nosih-deps: 2 (`chat.ConversationSearch`, `memory.InMemoryMemoryStore`) | Kotlin source defining class RunMemoryPolicyTest. |
| `app/src/test/java/com/nosih/app/RunSlotTest.kt` | Kotlin | 53 / 1.9 KB | `class RunSlotTest`; fn: `oneRunAtATime`, `anOldCompletionNeverFreesANewerRun`, `releaseFreesEvenWhenCleanupThrows`, `concurrentClaimsLetExactlyOneIn` | `@Test` `Unit Test` | The finding: an old run's completion arriving after a new run took the slot must not free it. |
| `app/src/test/java/com/nosih/app/RunStepsTest.kt` | Kotlin | 54 / 2.2 KB | `class RunStepsTest`; fn: `observationsAreKeptBesideTheAppsOwnLinesOnTheMatchingAction`, `completingARunFinalizesOnlyPendingActionsAndRejectsLateEvents` | `@Test` `Unit Test`; nosih-deps: 1 (`chat.StepLog`) | Kotlin source defining class RunStepsTest. |
| `app/src/test/java/com/nosih/app/SettingsDefaultsTest.kt` | Kotlin | 20 / 798 B | `class SettingsDefaultsTest`; fn: `defaultModelIsSol`, `dailySummaryDoesNotLandOnTheSpendingNudge` | `@Test` `Unit Test` | Kotlin source defining class SettingsDefaultsTest. |
| `app/src/test/java/com/nosih/app/SuggestedRunTest.kt` | Kotlin | 34 / 2.0 KB | `class SuggestedRunTest`; fn: `suggestedTextNeverDrivesTheTrigger`, `userMessageCarryingOutsideTextFlagsTheConversation` | `@Test` `Unit Test`; nosih-deps: 3 (`chat.Attachment`, `phone.RunTrigger`, `routine.RoutineRun`) | Kotlin source defining class SuggestedRunTest. |
| `app/src/test/java/com/nosih/app/TimedUserGateTest.kt` | Kotlin | 45 / 1.7 KB | `class TimedUserGateTest`, `object Never`; fn: `noAnswerMarkIsFixedEnglish`, `confirm`, `ask`, `handToUser`, `unansweredQuestionsEndAsRefusals`, `answersPassThrough` | `@Test` `Coroutines` `Unit Test`; nosih-deps: 3 (`agent.FakeUserGate`, `agent.UserGate`, `risk.RiskCategory`) | Kotlin source defining class TimedUserGateTest, object Never. |
| `app/src/test/java/com/nosih/app/VoiceDefaultTest.kt` | Kotlin | 55 / 2.2 KB | `class VoiceDefaultTest`, `class MemoryPrefs`; fn: `updateData`, `seal`, `open`, `freshInstallFollowsTheDevice`, `savedChoiceStays`, `sideButtonDefaultsToIdeasForThisScreen`, `sideButtonHonorsExistingPreferences` | `@Test` `Coroutines` `Unit Test`; nosih-deps: 1 (`security.SecretBox`) | Voice defaults and stored choices for dictation and the side-button shortcut. |

### Tests: com.nosih.assist

_3 files · 543 LOC · 21.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/assist/AssistSendTest.kt` | Kotlin | 161 / 6.0 KB | `class AssistSendTest`; fn: `recentConversationIsTheNewestUpdated`, `targetIsChipConversationOnlyWhenSelected`, `hidesFirstThenSendsAfterSettleDelay`, `tappedSuggestionGoesAsSuggested`, `blankTextDoesNothing`, `blockedSendKeepsTheSheetOpenAndSendsNothing`, `sendReturningFalseAfterTheWaitIsTolerated`, `blockerReasons` (+3 more) | `@Test` `Unit Test`; nosih-deps: 2 (`app.AssistAction`, `chat.Conversation`) | Kotlin source defining class AssistSendTest. |
| `app/src/test/java/com/nosih/assist/AssistSuggestionsTest.kt` | Kotlin | 133 / 5.9 KB | `class AssistSuggestionsTest`, `class FakeModel`; fn: `next`, `parsesAtMostThreeSuggestionsWithTitle`, `parsesBareArrayAndCodeFence`, `junkOrBlankGivesNothing`, `cutsLongFields`, `timeoutGivesEmptyList`, `slowScreenReadCountsTowardTheTimeout`, `modelFailureGivesEmptyList` (+2 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 6 (`i18n.Lang`, `model.InputItem`, `model.ModelClient`) | Kotlin source defining class AssistSuggestionsTest, class FakeModel. |
| `app/src/test/java/com/nosih/assist/VoiceBridgeTest.kt` | Kotlin | 249 / 9.6 KB | `class VoiceBridgeTest`; fn: `setMainDispatcher`, `clear`, `deliversOnceToTheWaitingRequest`, `replacingARequestKeepsItsLatestWordsAndIgnoresItsLateCallbacks`, `explicitCancelDiscardsThePartialAndLateResults`, `awaitIdleReturnsAtOnceWhenNotListening`, `stoppingTheRunWhileWaitingForAnExternalRecognizerKeepsItsPartial`, `deviceActionsWaitUntilVoiceReturns` (+10 more) | `@Test` `Unit Test` | Kotlin source defining class VoiceBridgeTest. |

### Tests: com.nosih.auth

_6 files · 1,565 LOC · 70.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/auth/JwtClaimsTest.kt` | Kotlin | 30 / 917 B | `class JwtClaimsTest`; fn: `readsThePayloadClaims`, `twoSegmentsIsNull`, `brokenBase64IsNull`, `nonJsonPayloadIsNull` | `@Test` `Unit Test` | Kotlin source defining class JwtClaimsTest. |
| `app/src/test/java/com/nosih/auth/JwtTestUtil.kt` | Kotlin | 38 / 1.8 KB | fn: `fakeJwt`, `rsaKeys`, `signedJwt`, `jwksOf` | `Unit Test` | Builds an unsigned JWT with the given JSON payload (base64url, no padding). |
| `app/src/test/java/com/nosih/auth/LoopbackServerTest.kt` | Kotlin | 138 / 5.4 KB | `class LoopbackServerTest`; fn: `returnsCodeOnCallback`, `ignoresOtherPathsUntilCallback`, `stateMismatchIsIgnored`, `errorParamFails`, `errorParamIsSanitizedInMessage`, `loopbackTimesOut`, `loopbackPortBusyFails`, `cancellationClosesSocket` (+1 more) | `@Test` `Coroutines` `Unit Test` | Retries until the server is listening. |
| `app/src/test/java/com/nosih/auth/PkceTest.kt` | Kotlin | 23 / 738 B | `class PkceTest`; fn: `rfc7636AppendixBVector`, `generatedVerifierIsValid` | `@Test` `Unit Test` | Kotlin source defining class PkceTest. |
| `app/src/test/java/com/nosih/auth/PlanAuthTest.kt` | Kotlin | 1,067 / 50.8 KB | `class MemoryPlanStore`, `class PlanAuthTest`; fn: `load`, `save`, `registrations`, `saveRegistration`, `forgetRegistration`, `hostId`, `setUp`, `dispatch` (+68 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 3 (`model.ModelException`, `model.ModelOptions`, `model.OpenAiResponsesClient`) | The issuer's published documents and revocation endpoint. |
| `app/src/test/java/com/nosih/auth/RetiredSignInTest.kt` | Kotlin | 269 / 11.2 KB | `class RetiredSignInTest`, `class MemoryPrefs`, `class RecordingBox`; fn: `updateData`, `seal`, `open`, `signingOutOrAnotherAccountEndsThePlanPauseButARefreshDoesNot`, `anOldSignInAloneEndsSignedOutWithItsTokensDeleted`, `anOldSignInIsIgnoredEvenBeforeItIsDeleted`, `aValueThisInstallCannotDecryptIsDeletedToo`, `theCleanupIsSafeToRepeatAndOnAnEmptyStore` (+13 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 7 (`app.AuthMode`, `app.ModelBackend`, `app.SettingsStore`) | An install that upgrades from a build with the older ChatGPT sign-in: the real settings code on a preferences map. |

### Tests: com.nosih.cards

_6 files · 493 LOC · 25.1 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/cards/CardActionsEnglishTest.kt` | Kotlin | 37 / 1.1 KB | `class CardActionsEnglishTest`; fn: `english`, `restore`, `promptsAreEnglish`, `englishButtonsStillConfirm` | `@Test` `Unit Test`; nosih-deps: 5 (`i18n.Lang`, `memory.MemoryKind`, `phone.ConfirmGate`) | Kotlin source defining class CardActionsEnglishTest. |
| `app/src/test/java/com/nosih/cards/CardActionsTest.kt` | Kotlin | 79 / 3.8 KB | `class CardActionsTest`; fn: `placeActionsDialAndNavigate`, `routeReminderIsSevenMinutesBeforeDeparture`, `photoPromptsNameSelectedPhotosByNumber`, `sendOpensShareSheetWithSelectedPhotosInCardOrder`, `promptsReferToItemsByPositionNotByTheirText`, `historySummaryListsDigestItemsByNumberWithoutTheirText`, `historySummaryNamesTheCard` | `@Test` `Unit Test` | Kotlin source defining class CardActionsTest. |
| `app/src/test/java/com/nosih/cards/CardJsonTest.kt` | Kotlin | 235 / 13.0 KB | `class CardJsonTest`; fn: `parsesEveryKind`, `numericStatValueIsAccepted`, `unknownKindIsAnError`, `decodeListSkipsBrokenEntriesAndEmptyStoresNull`, `invalidCardReturnsErrorAndKeepsText`, `next`, `validCardIsEmittedAsCardEvent`, `placesRejectsOutOfRangeCoordinates` (+6 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 11 (`agent.AgentEvent`, `agent.AgentLoop`, `agent.FakeDeviceController`) | Kotlin source defining class CardJsonTest. |
| `app/src/test/java/com/nosih/cards/CardStalenessTest.kt` | Kotlin | 31 / 1.4 KB | `class CardStalenessTest`; fn: `onlyTheNewestCardOfAKindTakesPromptButtons`, `twoCardsOfAKindInOneMessageKeepOnlyTheLast` | `@Test` `Unit Test`; nosih-deps: 2 (`chat.ChatMessage`, `chat.MessageRole`) | Kotlin source defining class CardStalenessTest. |
| `app/src/test/java/com/nosih/cards/ParcelCardTest.kt` | Kotlin | 59 / 3.2 KB | `class ParcelCardTest`; fn: `parcelCardParsesAndSummarises`, `parcelCardRejectsUnknownStage`, `parcelCardStoredBeforeStageIdsStillReadsItsStage`, `parcelCardCarrierStaysOutOfTheHistory`, `notificationAccessCardOpensItsSettingsPage` | `@Test` `Unit Test` | Kotlin source defining class ParcelCardTest. |
| `app/src/test/java/com/nosih/cards/PermissionFlowTest.kt` | Kotlin | 52 / 2.6 KB | `class PermissionFlowTest`; fn: `anyGrantIsEnough`, `permanentDenialOpensSettings`, `notificationsGoToTheirSettingsPage`, `requestSurvivesSaveAndRestore` | `@Test` `Unit Test` | Kotlin source defining class PermissionFlowTest. |

### Tests: com.nosih.chat

_11 files · 998 LOC · 46.2 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/chat/AttachmentsColumnTest.kt` | Kotlin | 111 / 5.0 KB | `class AttachmentsColumnTest`, `class AttachmentFilesTest`; fn: `roundTripsIncludingIds`, `sameFileTwiceGetsDistinctKeys`, `noneStoresNullAndBadValuesReadAsNone`, `textIsCappedAt20000Chars`, `titleOfAMessageWithoutText`, `cardMessagesNeverCarryAttachments`, `imageBudgetLetsTheFirstImagesThrough`, `resolvesOnlyInsideTheAttachmentsFolder` (+3 more) | `@Test` `Unit Test`; nosih-deps: 2 (`app.Source`, `model.InputItem`) | Kotlin source defining class AttachmentsColumnTest, class AttachmentFilesTest. |
| `app/src/test/java/com/nosih/chat/CardsColumnTest.kt` | Kotlin | 61 / 2.8 KB | `class CardsColumnTest`; fn: `roundTripsCardsAndExtras`, `extrasWithoutCards`, `nothingStoresNullAndOldValuesReadWithoutExtras`, `roundTripsUsedAndRememberedMemories`, `roundTripsThePlanUsageLimitOnAReplyWithNothingElse`, `roundTripsForgottenMemories` | `@Test` `Unit Test`; nosih-deps: 4 (`cards.CardJson`, `cards.ResultItem`, `cards.ResultsCard`) | Kotlin source defining class CardsColumnTest. |
| `app/src/test/java/com/nosih/chat/ChatDbSchemaTest.kt` | Kotlin | 269 / 14.5 KB | `class ChatDbSchemaTest`; fn: `migratesV1ToV2KeepsMessages`, `migratesV2ToV3`, `migratesV3ToV4KeepsMessages`, `migratesV4ToV5KeepsMessagesAndAddsNotifications`, `migratesV5ToV6AddsTheThirdPartyFlagAndRemovedAt`, `migratesV6ToV7MarksEveryExistingConversationThirdParty`, `migratesV7ToV8QueuesOnlyTheLast48HoursForAnalysis`, `compactingAfterAWipeLeavesNoIndexedText` (+3 more) | `@Test` `Unit Test`; nosih-deps: 1 (`memory.MemoryText`) | The v2 schema exactly as it shipped. |
| `app/src/test/java/com/nosih/chat/ChatExportTest.kt` | Kotlin | 32 / 1.5 KB | `class ChatExportTest`; fn: `writesConversationsWithMessages`, `fileNameHasTheTime` | `@Test` `Unit Test` | Kotlin source defining class ChatExportTest. |
| `app/src/test/java/com/nosih/chat/ConversationSearchTest.kt` | Kotlin | 53 / 2.7 KB | `class ConversationSearchTest`; fn: `queryFindsNewestMatchPerConversationAndSkipsCurrent`, `snippetCentersOnTheFirstMatch` | `@Test` `Unit Test`; nosih-deps: 1 (`memory.MemoryText`) | Kotlin source defining class ConversationSearchTest. |
| `app/src/test/java/com/nosih/chat/HistoryBuilderTest.kt` | Kotlin | 129 / 5.9 KB | `class HistoryBuilderTest`; fn: `keepsNewestWithinBudget`, `truncatesNewestMessageThatAloneExceedsBudget`, `mapsRolesInOrder`, `appendsStepSummary`, `capsStepsAtTen`, `assistantCardsAreSummarizedAfterSteps`, `onlyRecentImagesResent`, `missingImageFileReadsAsPhotoMark` (+2 more) | `@Test` `Unit Test`; nosih-deps: 1 (`model.InputItem`) | Kotlin source defining class HistoryBuilderTest. |
| `app/src/test/java/com/nosih/chat/InMemoryChatRepository.kt` | Kotlin | 86 / 3.5 KB | `class InMemoryChatRepository`, `data class Data`; fn: `conversations`, `messages`, `createConversation`, `addMessage`, `rename`, `thirdPartySeen`, `markThirdPartySeen`, `delete` | `Coroutines` `Unit Test`; nosih-deps: 1 (`cards.CardSpec`) | Keeps everything in memory; for tests. |
| `app/src/test/java/com/nosih/chat/InMemoryChatRepositoryTest.kt` | Kotlin | 133 / 5.6 KB | `class InMemoryChatRepositoryTest`; fn: `createAddsAnEmptyConversation`, `addKeepsMessagesInOrderWithSteps`, `roundTripsCards`, `renameChangesTitle`, `deleteRemovesConversationAndItsMessages`, `conversationsAreNewestUpdatedFirst`, `messageForDeletedConversationIsDropped`, `openFlowsReEmitAfterWrites` (+2 more) | `@Test` `Unit Test`; nosih-deps: 4 (`cards.DraftCard`, `cards.LatLng`, `cards.Place`) | Kotlin source defining class InMemoryChatRepositoryTest. |
| `app/src/test/java/com/nosih/chat/RetentionTest.kt` | Kotlin | 53 / 2.1 KB | `class RetentionTest`; fn: `prunesOlderConversations`, `foreverKeepsEverything`, `keepsTheConversationInUse`, `cutoffIsDaysBeforeNowAndNoneForForever` | `@Test` `Unit Test` | Kotlin source defining class RetentionTest. |
| `app/src/test/java/com/nosih/chat/StepLogTest.kt` | Kotlin | 37 / 1.2 KB | `class StepLogTest`; fn: `remember`, `restore`, `theModelsSentenceFollowsTheAppsOwnLinesAndIsMarkedAsTheModels`, `aRowWithoutAModelSentenceShowsOnlyTheAppsOwnLines` | `@Test` `Unit Test`; nosih-deps: 1 (`i18n.Lang`) | Kotlin source defining class StepLogTest. |
| `app/src/test/java/com/nosih/chat/StepsCodecTest.kt` | Kotlin | 34 / 1.5 KB | `class StepsCodecTest`; fn: `roundTrips`, `readsLegacyRowsAndKeepsValidSummariesWhenDetailsAreUnknown`, `corruptValueReadsAsNoSteps`, `savedRowsKeepRepeatedPlanUpdatesInOrder` | `@Test` `Unit Test` | Kotlin source defining class StepsCodecTest. |

### Tests: com.nosih.compute

_1 file · 416 LOC · 18.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/compute/HeterogeneousComputeTest.kt` | Kotlin | 416 / 18.5 KB | `class HeterogeneousComputeTest`, `enum class KvQuantFormat`, `data class SplitAllocation`, `enum class ThermalExecutionRoute`, `class ThermalHysteresisController`; fn: `update`, `kvCacheQuantizationSavesExpectedRamAcrossContexts`, `heterogeneousSplitPercentagesSumTo100AcrossAllModesAndTopologies`, `bigCoreAffinityBitmaskSelectsPerformanceAndPrimeCores`, `thermalHysteresisDowngradesSmoothlyWithoutOscillation`, `adaptiveComputeOrchestratorThermalProgressionMatchesEnvelope`, `iqoo16Sm8975AndBypassChargingUnlockSustainedFlagshipEnvelope`, `kvCacheBudgetComputeHandlesNonFiniteDecodeRateSafely` | `@Test` `Unit Test`; nosih-deps: 3 (`llm.KvCacheBudget`, `llm.KvCacheQuantType`, `ui.HeterogeneousComputeUiState`) | Pure JVM JUnit4 verification suite for NOSIH heterogeneous NPU/GPU/CPU compute math: 1. KV-cache RAM footprint & quantization savings ('FP16' vs 'Q8_0' ~50% vs 'Q4_0' ~72%). 2. Het... |

### Tests: com.nosih.connectors

_3 files · 500 LOC · 23.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/connectors/ConnectorsTest.kt` | Kotlin | 199 / 9.4 KB | `class ConnectorsTest`; fn: `setUp`, `dispatch`, `tearDown`, `riskyMcpToolsAskAndADeclineSendsNoCall`, `urlsMustBeHttps`, `lookupStatusComesFromTheServerFlagEvenWhenReturnedTextLooksLikeAnError`, `aServerThatFailsToAddIsRolledBack`, `removingAServerEndsItsSession` (+3 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 7 (`agent.ActionFact`, `agent.FakeUserGate`, `auth.OAuthTokenSet`) | Kotlin source defining class ConnectorsTest. |
| `app/src/test/java/com/nosih/connectors/GoogleAuthTest.kt` | Kotlin | 98 / 3.9 KB | `class GoogleAuthTest`; fn: `setUp`, `tearDown`, `freshTokensAreUsedAsTheyAre`, `expiringTokensAreRefreshedAndSaved`, `aRejectedRefreshDisconnectsWithoutRevoking`, `aNetworkErrorKeepsTheConnection`, `disconnectRevokesBestEffort` | `@Test` `Coroutines` `Unit Test`; nosih-deps: 2 (`auth.AuthException`, `auth.OAuthTokenSet`) | Kotlin source defining class GoogleAuthTest. |
| `app/src/test/java/com/nosih/connectors/GoogleToolsTest.kt` | Kotlin | 203 / 10.5 KB | `class GoogleToolsTest`; fn: `setUp`, `tearDown`, `specsAreTheSixGoogleTools`, `gmailSearchListsThenReadsMetadata`, `gmailReadDecodesThePlainTextPart`, `gmailDraftCreatesADraftAndShowsACard`, `gmailSendConfirmsThenSendsTheDraft`, `gmailSendReusesTheDraftItMadeAndStopsWhenDeclined` (+4 more) | `@Test` `Unit Test`; nosih-deps: 3 (`agent.FakeUserGate`, `cards.DraftCard`, `risk.RiskCategory`) | Kotlin source defining class GoogleToolsTest. |

### Tests: com.nosih.files

_3 files · 422 LOC · 17.0 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/files/FileToolsTest.kt` | Kotlin | 342 / 13.6 KB | `class FileToolsTest`; fn: `read`, `setUp`, `listsFoldersFirstSorted`, `listTruncatesWithMoreCount`, `listPagesThroughEveryEntryWithOffset`, `listOffsetPastTheEndSaysSo`, `listSummaryCountsTypesMostCommonFirst`, `moveMatchingMovesLooseMatchesAndLeavesTheRest` (+27 more) | `@Test` `Unit Test` | Kotlin source defining class FileToolsTest. |
| `app/src/test/java/com/nosih/files/ImageDownscalerTest.kt` | Kotlin | 32 / 1.3 KB | `class ImageDownscalerTest`; fn: `longEdgeBecomes1280KeepingAspect`, `smallImagesAreNotUpscaledUnlessAsked`, `extremeAspectKeepsAtLeastOnePixel`, `sampleSizeIsLargestPowerOfTwoStillCoveringTheTarget` | `@Test` `Unit Test` | Kotlin source defining class ImageDownscalerTest. |
| `app/src/test/java/com/nosih/files/TextDecodingTest.kt` | Kotlin | 48 / 2.0 KB | `class TextDecodingTest`; fn: `utf8AndItsBom`, `cp949FallsBackFromGarbledUtf8`, `utf16WithBom`, `binaryIsRefused`, `characterCutByTheReadLimitIsFine`, `isTextByTypeOrExtension` | `@Test` `Unit Test` | Kotlin source defining class TextDecodingTest. |

### Tests: com.nosih.i18n

_1 file · 37 LOC · 949 B_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/i18n/LangTest.kt` | Kotlin | 37 / 949 B | `class LangTest`; fn: `restore`, `testsRunInKorean`, `anyOtherLanguageIsEnglish`, `nameFollowsLanguage` | `@Test` `Unit Test` | Kotlin source defining class LangTest. |

### Tests: com.nosih.mcp

_3 files · 509 LOC · 25.9 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/mcp/McpClientTest.kt` | Kotlin | 249 / 11.2 KB | `class McpClientTest`; fn: `setUp`, `tearDown`, `initializesAndListsTools`, `keepsSessionHeader`, `parsesSseResponse`, `truncatesLongResults`, `reportsRpcErrorsAndAuthFailures`, `reinitializesWhenTheSessionExpires` (+6 more) | `@Test` `Unit Test` | Kotlin source defining class McpClientTest. |
| `app/src/test/java/com/nosih/mcp/McpOAuthTest.kt` | Kotlin | 106 / 5.4 KB | `class McpOAuthTest`; fn: `setUp`, `dispatch`, `tearDown`, `discoversEndpointsFromResourceMetadata`, `requiresHttpsForServerNamedUrls`, `rejectsMismatchedIssuerAndResource`, `registersAPublicClient`, `refreshKeepsTheRefreshTokenAndSendsTheResource` | `@Test` `Unit Test`; nosih-deps: 2 (`auth.AuthException`, `auth.OAuthTokenSet`) | Kotlin source defining class McpOAuthTest. |
| `app/src/test/java/com/nosih/mcp/McpRegistryTest.kt` | Kotlin | 154 / 9.3 KB | `class McpRegistryTest`; fn: `sanitizesToolNames`, `serverNameFromUrl`, `exposesAtMostFortyToolsPerServerWithUniqueNames`, `specSchemaIsAnObject`, `riskyToolsNeedConfirmation`, `schemasAreTrimmedAndCapped`, `descriptionMarkersAreFixedEnglish`, `annotationsDecideToo` (+4 more) | `@Test` `Unit Test`; nosih-deps: 1 (`risk.RiskCategory`) | Kotlin source defining class McpRegistryTest. |

### Tests: com.nosih.memory

_6 files · 545 LOC · 24.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/memory/AppRoutesTest.kt` | Kotlin | 44 / 2.0 KB | `class AppRoutesTest`; fn: `theSameTaskReplacesTheOlderRoute`, `onlyRoutesThatShareATermAreOfferedBestFirst`, `twoFailedReplaysInARowDeleteARouteAndASuccessResetsTheCount`, `theNoteNamesIdTaskSlotsAndOutline` | `@Test` `Unit Test` | Kotlin source defining class AppRoutesTest. |
| `app/src/test/java/com/nosih/memory/InMemoryMemoryStore.kt` | Kotlin | 155 / 6.5 KB | `class InMemoryMemoryStore`, `class InMemoryAppTipStore`, `class InMemoryAppRouteStore`; fn: `observe`, `observeOnce`, `add`, `get`, `update`, `confirm`, `delete`, `deleteAll` (+8 more) | `Coroutines` `Unit Test` | Keeps memories in memory; for tests. Writes are serialised by [lock]. |
| `app/src/test/java/com/nosih/memory/MemoryRankerTest.kt` | Kotlin | 70 / 3.7 KB | `class MemoryRankerTest`; fn: `ranksByMatchThenRecency`, `injectionRespectsBudget`, `ftsQueryUsesPrefixTermsWithoutParticlesOrOperators` | `@Test` `Unit Test` | Kotlin source defining class MemoryRankerTest. |
| `app/src/test/java/com/nosih/memory/MemorySecretsTest.kt` | Kotlin | 88 / 3.3 KB | `class MemorySecretsTest`; fn: `refusesSecrets`, `refusesIndianFinancialAndCredentialPatterns`, `keepsOrdinaryFacts`, `storeRefusesAndSaysWhy` | `@Test` `Unit Test` | Kotlin source defining class MemorySecretsTest. |
| `app/src/test/java/com/nosih/memory/MemorySqlTest.kt` | Kotlin | 38 / 1.9 KB | `class MemorySqlTest`; fn: `ftsMissesCompoundsAndSubstringFindsThem` | `@Test` `Unit Test`; nosih-deps: 1 (`chat.ChatDbSchema`) | [MemorySql] on real SQLite, every argument bound as text the way SQLiteDatabase.rawQuery binds it. |
| `app/src/test/java/com/nosih/memory/MemoryStoreContractTest.kt` | Kotlin | 150 / 7.1 KB | `abstract class MemoryStoreContractTest`, `class InMemoryMemoryStoreTest`; fn: `addsGetsAndListsNewestFirst`, `sameTextUpdatesInsteadOfDuplicating`, `updateConfirmAndDelete`, `editToAnExistingTextMerges`, `restorePutsADeletedMemoryBack`, `todoKeepsDueDate`, `searchRanksMatchesAndCandidatesIncludeThem`, `deleteAllAndDeleteAllTipsAreSeparate` (+3 more) | `@Test` `Unit Test` | The behaviour every [MemoryStore] / [AppTipStore] must have; run against the in-memory implementation. |

### Tests: com.nosih.model

_6 files · 1,233 LOC · 62.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/model/ChatCompletionsClientTest.kt` | Kotlin | 270 / 15.1 KB | `class ChatCompletionsClientTest`; fn: `setUp`, `tearDown`, `sendsChatCompletionsShapeWithKeyInHeaderOnly`, `streamsTextAndAccumulatesToolCallsByIndexWithUsage`, `aTurnGoesBackAsOneAssistantMessageThenToolMessagesThenTheScreenshot`, `geminiThoughtSignaturesComeBackWithTheirCall`, `reasoningContentGoesBackWithItsToolCalls`, `aProviderWithoutReasoningContentGetsNone` (+11 more) | `@Test` `Unit Test` | Kotlin source defining class ChatCompletionsClientTest. |
| `app/src/test/java/com/nosih/model/ClaudeClientTest.kt` | Kotlin | 108 / 6.0 KB | `class ClaudeClientTest`; fn: `anUnreachableServerIsMarkedAsANetworkFailure`, `aTurnGoesBackWholeWithItsThinkingAndAllResultsInOneUserMessage`, `appContextBecomesATaggedUserTextAndOpenAiReasoningIsDropped`, `paramsCacheTheSystemAndLastToolAndUseAdaptiveThinkingWithEffort`, `parsesTextCallsCitationsAndUsageCountingCachedInput`, `aRefusalRunsNoCalls` | `@Test` `Unit Test` | Request building and response parsing; the SDK's HTTP layer is not exercised (no network in tests). |
| `app/src/test/java/com/nosih/model/OpenAiResponsesClientTest.kt` | Kotlin | 618 / 30.5 KB | `class OpenAiResponsesClientTest`, `class FakeAuth`; fn: `setUp`, `tearDown`, `headers`, `onUnauthorized`, `sendsRequestShape`, `serializesInputImage`, `streamsTextDeltasAndParsesCompleted`, `itemsFromOutputItemDoneWhenCompletedOutputIsEmpty` (+40 more) | `@Test` `Coroutines` `Unit Test` | Kotlin source defining class OpenAiResponsesClientTest, class FakeAuth. |
| `app/src/test/java/com/nosih/model/PlanRouteTest.kt` | Kotlin | 145 / 6.9 KB | `class PlanRouteTest`, `class PlanFake`; fn: `setUp`, `tearDown`, `headers`, `onUnauthorized`, `onUsageLimit`, `aRejectedFieldIsLeftOutFromThenOn`, `fastModeAsksForThePriorityTierOnThePlanRoute`, `aRefusedTierIsRetriedOnceWithoutItAndNotSentAgainThisSession` (+4 more) | `@Test` `Coroutines` `Unit Test` | The ChatGPT plan route (Sign in with ChatGPT plan usage): what it rejects is left out, tools fall back to a namespace. |
| `app/src/test/java/com/nosih/model/SseParserTest.kt` | Kotlin | 42 / 1.4 KB | `class SseParserTest`; fn: `eventAndDataEmitOnBlankLine`, `multipleDataLinesJoinedWithNewline`, `commentsAreIgnored`, `nextEventLineFlushesPreviousEvent`, `blankLineWithoutDataEmitsNothingAndResetClears` | `@Test` `Unit Test` | Kotlin source defining class SseParserTest. |
| `app/src/test/java/com/nosih/model/WebSearchTest.kt` | Kotlin | 50 / 2.8 KB | `class WebSearchTest`; fn: `extractsQueriesFromWebSearchCall`, `collectsUrlCitations`, `stripsInlineCitationMarks` | `@Test` `Unit Test` | Kotlin source defining class WebSearchTest. |

### Tests: com.nosih.notify

_2 files · 183 LOC · 7.6 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/notify/NotifyRoutesTest.kt` | Kotlin | 94 / 4.3 KB | `class NotifyRoutesTest`; fn: `everyNotificationHasATarget`, `approveFromTheShadeOnlyForSendAndChange`, `buttonsAnswerTheirCardThroughTheChatAnswers`, `paymentsAreNeverApprovedFromANotification`, `aStaleNotificationNeverAnswersAnotherCard`, `questionsGetOptionButtonsOnlyWhenTheyFit`, `throttleWaitsFirstThenSpacesUpdates` | `@Test` `Unit Test`; nosih-deps: 3 (`app.ChatCard`, `app.ChatUserGate`, `risk.RiskCategory`) | Kotlin source defining class NotifyRoutesTest. |
| `app/src/test/java/com/nosih/notify/NotifyTextTest.kt` | Kotlin | 89 / 3.3 KB | `class NotifyTextTest`; fn: `stripsEmphasisHeadingsAndQuotes`, `tablesBecomeRowsWithoutPipes`, `listsKeepBulletsAndNumbers`, `linksCodeAndRules`, `underscoresInsideWordsStay`, `fencedCodeKeepsItsLines`, `firstLineSkipsBlankLines`, `clipCutsAtAWordAndMarksIt` (+3 more) | `@Test` `Unit Test` | Kotlin source defining class NotifyTextTest. |

### Tests: com.nosih.overlay

_4 files · 415 LOC · 18.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/overlay/AgentUiStateTest.kt` | Kotlin | 63 / 3.0 KB | `class AgentUiStateTest`; fn: `koreanNamesCoverEveryCategory`, `aCollapsedDockStaysSmallOnlyWhileNothingNeedsTheUser`, `dockKeepsTextWhenAQuestionExpiresOrTheRunFinishes`, `dockInputAnswersAskCardWithItsIdEvenWithoutOptions`, `dockInputSteersOtherwiseAndIgnoresBlank` | `@Test` `Unit Test`; nosih-deps: 1 (`risk.RiskCategory`) | Kotlin source defining class AgentUiStateTest. |
| `app/src/test/java/com/nosih/overlay/HandoffPlacementTest.kt` | Kotlin | 173 / 8.0 KB | `class HandoffPlacementTest`; fn: `dockedKeyboardLeavesTheSpaceAboveItIncludingAnExactFit`, `shortSpaceStillAllowsBothRowsOfTheCollapsedBar`, `moveCanLeaveAndReturnToASingleRowAboveTheKeyboard`, `fullHeightKeyboardOrTooShortAnExposedStripKeepsBothEdgesAvailable`, `floatingKeyboardLeavesTheFullAreaAvailable`, `clickableBackgroundDoesNotForceTheBarOverItsPinKeys`, `avoidsTheWholeClickableContainerWhenSpacePermits`, `containerDetourThatWouldCrossTheScreenIsNotTaken` (+11 more) | `@Test` `Unit Test`; nosih-deps: 3 (`screen.Bounds`, `screen.ScreenSnapshot`, `screen.UiNode`) | Kotlin source defining class HandoffPlacementTest. |
| `app/src/test/java/com/nosih/overlay/HandoffWindowsTest.kt` | Kotlin | 71 / 3.6 KB | `class HandoffWindowsTest`; fn: `usesLayersToPickTheFrontDialogAndKeyboardAndIgnoresOurOverlay`, `sideBySideAppsArePeersEvenWhenTheKeyboardOverlapsBoth`, `newlyOpenedKeyboardKeepsOnlyControlsWhollyAboveItInCurrentAppWindows`, `discardsStaleGeometryAfterRotationOrClosingTheKeyboard` | `@Test` `Unit Test`; nosih-deps: 3 (`screen.Bounds`, `screen.ScreenSnapshot`, `screen.UiNode`) | Kotlin source defining class HandoffWindowsTest. |
| `app/src/test/java/com/nosih/overlay/OverlayUserGateTest.kt` | Kotlin | 108 / 3.7 KB | `class OverlayUserGateTest`, `class FakeSink`; fn: `close`, `setBlocking`, `confirmOnlyAcceptsTheCurrentCardId`, `staleTapFromAnsweredCardDoesNotCompleteNextRequest`, `closingTheOverlayFailsAPendingCard`, `requestsAfterCloseFailImmediately`, `handOffDisablesBlockingUntilDone` | `@Test` `Unit Test`; nosih-deps: 2 (`agent.ServiceUnavailableException`, `risk.RiskCategory`) | Kotlin source defining class OverlayUserGateTest, class FakeSink. |

### Tests: com.nosih.phone

_20 files · 2,312 LOC · 103.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/phone/AlarmToolTest.kt` | Kotlin | 169 / 7.6 KB | `class AlarmToolTest`, `class Source`; fn: `next`, `inFront`, `set`, `timer`, `nextAlarmIsHourMinute`, `setAlarmAsksFirst`, `anAlarmThatNeverAppearsIsNotReportedAsSet`, `badTimesAreRejectedBeforeAsking` (+8 more) | `@Test` `Unit Test` | Kotlin source defining class AlarmToolTest, class Source. |
| `app/src/test/java/com/nosih/phone/CalendarToolTest.kt` | Kotlin | 143 / 7.2 KB | `class CalendarToolTest`, `class Source`; fn: `canRead`, `canWrite`, `events`, `insert`, `previewCardListsConflictsAndSavesNothing`, `addRequiresMatchingPreviewCard`, `returnsPermissionNeededWhenDenied`, `listReturnsEventsOfTheRange` (+3 more) | `@Test` `Unit Test`; nosih-deps: 4 (`cards.CardSpec`, `cards.EventCard`, `cards.EventConflict`) | Kotlin source defining class CalendarToolTest, class Source. |
| `app/src/test/java/com/nosih/phone/CallLogToolTest.kt` | Kotlin | 128 / 6.0 KB | `class CallLogToolTest`, `class Source`; fn: `canRead`, `recent`, `returnsPermissionNeededWhenDenied`, `listsCallsNewestFirstAsJson`, `filtersByType`, `limitAndDaysStayInBounds`, `hiddenNumberIsMarked`, `emptyResultIsASentence` (+1 more) | `@Test` `Unit Test` | Kotlin source defining class CallLogToolTest, class Source. |
| `app/src/test/java/com/nosih/phone/CallToolTest.kt` | Kotlin | 104 / 3.9 KB | `class CallToolTest`; fn: `canCall`, `call`, `inCall`, `hasPermission`, `search`, `callsAfterTheCardSaysYes`, `aDeclinedCallIsNotDialled`, `permissionsComeBeforeTheCard` (+4 more) | `@Test` `Unit Test` | Kotlin source defining class CallToolTest. |
| `app/src/test/java/com/nosih/phone/ConfirmGateTest.kt` | Kotlin | 39 / 2.5 KB | `class ConfirmGateTest`; fn: `onlyTheUserStartsAConfirmedWrite`, `aTaintedRunNeverConfirms`, `historyTaintedRefusesTypedButNotTheOwnButton` | `@Test` `Unit Test`; nosih-deps: 2 (`cards.CardActions`, `cards.PhotosCard`) | Kotlin source defining class ConfirmGateTest. |
| `app/src/test/java/com/nosih/phone/ContactAdderTest.kt` | Kotlin | 137 / 5.9 KB | `class ContactAdderTest`, `class Writer`, `class Book`; fn: `canWrite`, `insert`, `hasPermission`, `search`, `badValuesAskNothing`, `returnsPermissionNeededWhenDenied`, `sameNameAndNumberIsAlreadySaved`, `sameNumberAllowsACountryCode` (+4 more) | `@Test` `Unit Test` | Kotlin source defining class ContactAdderTest, class Writer, class Book. |
| `app/src/test/java/com/nosih/phone/ContactsToolTest.kt` | Kotlin | 37 / 1.4 KB | `class ContactsToolTest`, `class Source`; fn: `hasPermission`, `search`, `findsContactsAsJson`, `returnsPermissionNeededWhenDenied` | `@Test` `Unit Test` | Kotlin source defining class ContactsToolTest, class Source. |
| `app/src/test/java/com/nosih/phone/ControlsToolTest.kt` | Kotlin | 428 / 18.4 KB | `class FakeControls`, `class ControlsToolTest`; fn: `torch`, `volumeFixed`, `maxVolume`, `volume`, `setVolume`, `ringer`, `setRinger`, `mediaKey` (+32 more) | `@Test` `Unit Test` | A phone in memory. Like Android, it refuses a change into or out of silent with a SecurityException (no notification-policy access), moves the ringer with the ring level, and keeps... |
| `app/src/test/java/com/nosih/phone/GeocoderTest.kt` | Kotlin | 221 / 9.5 KB | `class GeocoderTest`; fn: `start`, `stop`, `sendsUserAgentAndParses`, `throttlesToOnePerSecond`, `parallelSearchesStillOnePerSecond`, `reverseSendsUserAgentAndCaches`, `nonJsonOrHttpErrorIsAnIoError`, `cancellingTheCallerCancelsTheRequestAndFreesTheLock` (+5 more) | `@Test` `Unit Test` | Kotlin source defining class GeocoderTest. |
| `app/src/test/java/com/nosih/phone/LocationPickerTest.kt` | Kotlin | 106 / 4.1 KB | `class LocationPickerTest`, `class FakeProviders`; fn: `enabled`, `fineGranted`, `lastKnown`, `current`, `approximateOnlySkipsGpsAndStillAnswers`, `refusingProviderIsSkippedNotAPermissionError`, `freshestLastKnownAcrossProviders`, `fusedEmptyFallsToNetworkThenStaleLastKnown` (+4 more) | `@Test` `Coroutines` `Unit Test` | [fine] false: like Android with "approximate" only, any GPS read throws SecurityException. |
| `app/src/test/java/com/nosih/phone/LocationToolTest.kt` | Kotlin | 53 / 2.0 KB | `class LocationToolTest`, `class FakeSource`; fn: `hasPermission`, `isEnabled`, `current`, `returnsPermissionNeededWhenDenied`, `reportsFixWithAddress`, `locationOffOrNoFixIsAnError` | `@Test` `Coroutines` `Unit Test` | Kotlin source defining class LocationToolTest, class FakeSource. |
| `app/src/test/java/com/nosih/phone/MapsIntentsTest.kt` | Kotlin | 48 / 2.3 KB | `class MapsIntentsTest`; fn: `prefersNaverThenKakaoThenGoogle`, `googleMapsAppGetsTransitDirections`, `launchUriPinsHttpsLinksToTheApp` | `@Test` `Unit Test` | Kotlin source defining class MapsIntentsTest. |
| `app/src/test/java/com/nosih/phone/MmsMergeTest.kt` | Kotlin | 27 / 1.6 KB | `class MmsMergeTest`; fn: `mmsRowJoinsTextPartsAndUsesSeconds`, `mmsWithoutTextOrOutsideInboxAndSentIsSkipped`, `mergeSortsByDateFiltersAndCaps` | `@Test` `Unit Test` | Kotlin source defining class MmsMergeTest. |
| `app/src/test/java/com/nosih/phone/NotificationStoreTest.kt` | Kotlin | 78 / 3.6 KB | `class NotificationStoreTest`; fn: `prunesOlderThan7Days`, `recentIsNewestFirstWithinTheWindowAndKeysUpsert`, `windowIsClampedToTheRetention`, `removedNotificationsAreMarkedNotDeleted` | `@Test` `Unit Test`; nosih-deps: 1 (`chat.ChatDbSchema`) | [NotificationSql] on real SQLite with the chat.db schema. |
| `app/src/test/java/com/nosih/phone/OverlapsTest.kt` | Kotlin | 50 / 2.0 KB | `class OverlapsTest`; fn: `findsOnlyEventsThatShareTime`, `sortedByStartAndCapped`, `allDayEventsDoNotClashWithTimedOnes`, `zeroLengthEventsCountAsAMinute` | `@Test` `Unit Test` | Kotlin source defining class OverlapsTest. |
| `app/src/test/java/com/nosih/phone/PhotoQueryTest.kt` | Kotlin | 129 / 6.0 KB | `class PhotoQueryTest`; fn: `dateRangeIsLocalAndToDateIsInclusive`, `radiusFilterUsesPhotoLocation`, `albumAndLimit`, `badArgumentsAreRejected`, `boxFilterUsesPhotoLocation`, `boxAcrossTheAntimeridian`, `selectionCountsEveryMatchAndItsDateSpan`, `hitsCarryLocationWhenAskedEvenWithoutAPlaceFilter` | `@Test` `Unit Test`; nosih-deps: 1 (`cards.LatLng`) | Kotlin source defining class PhotoQueryTest. |
| `app/src/test/java/com/nosih/phone/PhotosToolTest.kt` | Kotlin | 257 / 12.4 KB | `class PhotosToolTest`, `class Source`, `class Vision`; fn: `canRead`, `canReadLocation`, `rows`, `location`, `thumbnail`, `copyToAlbum`, `setWallpaper`, `look` (+16 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 8 (`cards.CardSpec`, `cards.LatLng`, `cards.PhotosCard`) | Kotlin source defining class PhotosToolTest, class Source, class Vision. |
| `app/src/test/java/com/nosih/phone/PlacesDistanceTest.kt` | Kotlin | 40 / 1.8 KB | `class PlacesDistanceTest`; fn: `haversineAndWalkMinutes` | `@Test` `Unit Test`; nosih-deps: 2 (`cards.LatLng`, `cards.Place`) | Kotlin source defining class PlacesDistanceTest. |
| `app/src/test/java/com/nosih/phone/RecipientTest.kt` | Kotlin | 100 / 4.5 KB | `class RecipientTest`; fn: `hasPermission`, `search`, `aNumberIsUsedAsIs`, `whatIsNeitherANumberNorANameIsRefused`, `aNameNeedsTheContactsPermission`, `oneContactWithOneNumberIsFound`, `aContactFoundByAnythingButItsNameIsNotWhatTheUserNamed`, `anExactNameWinsOverPartialMatches` (+2 more) | `@Test` `Unit Test` | Kotlin source defining class RecipientTest. |
| `app/src/test/java/com/nosih/phone/SmsParsersTest.kt` | Kotlin | 18 / 1.0 KB | `class SmsParsersTest`; fn: `maskCodesOnlyInCodeTexts` | `@Test` `Unit Test` | Representative Korean card-approval and courier texts, fixed so a parser change cannot silently lose them. |

### Tests: com.nosih.privacy

_1 file · 190 LOC · 8.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/privacy/NosihPrivacySecurityTest.kt` | Kotlin | 190 / 8.3 KB | `class NosihPrivacySecurityTest`; fn: `operatingModeDefaultsToFullyOfflineAndSupportsExternalApiModeAlias`, `evaluateOutboundActionNeverSilentlyFallsBackToExternalCloudAi`, `evaluateCameraMicAccessBlocksSilentCaptureAndGlobalKillSwitch`, `encryptedStorageCodecFailsClosedWhenSecretBoxFails`, `seal`, `open`, `decryptFieldOrNullDistinguishesKeystoreFailureFromLegitimateEmptyString`, `riskGuardCatchesIndianRupeeAndUpiBankingActions` (+1 more) | `@Test` `Unit Test`; nosih-deps: 4 (`risk.RiskCategory`, `risk.RiskGuard`, `security.CipherCodec`) | JVM unit tests verifying NOSIH Feature 8 (Strict Local-First Privacy Architecture), fail-closed encryption at rest, no-silent camera/mic enforcement, and Indian UPI/INR financial c... |

### Tests: com.nosih.proactive

_2 files · 392 LOC · 23.0 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/proactive/NudgeSupportTest.kt` | Kotlin | 118 / 6.1 KB | `class NudgeSupportTest`; fn: `logSettlesOnceAndExpiresAsIgnored`, `briefingTextFromOurOwnFields`, `memoryDates`, `m`, `quietHoursComeFromTheAppSetting`, `travelMinutes`, `askLogForgetsDeletedConversations`, `askLogKeepsOnlyTheUsersOwnAsks` | `@Test` `Unit Test`; nosih-deps: 5 (`memory.Confidence`, `memory.Memory`, `memory.MemoryKind`) | Deleting a conversation also drops the first message it left in asks.json. |
| `app/src/test/java/com/nosih/proactive/ProactiveEngineTest.kt` | Kotlin | 274 / 16.8 KB | `class ProactiveEngineTest`; fn: `respectsQuietHours`, `capsSixPerDay`, `dedupes`, `parcelNudgeOncePerStage`, `briefingCountsOneParcelOnce`, `backsOffAfterThreeIgnores`, `reply`, `unusualPaymentIsImmediate` (+7 more) | `@Test` `Unit Test`; nosih-deps: 12 (`memory.Confidence`, `memory.Memory`, `memory.MemoryKind`) | [n] as the analysis judged them: a person (or a group) waiting for an answer. |

### Tests: com.nosih.risk

_2 files · 381 LOC · 18.0 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/risk/RiskGuardReviewTest.kt` | Kotlin | 126 / 6.0 KB | `class RiskGuardReviewTest`; fn: `sendInPayAndBankAppsIsMoney`, `amountWithAffirmativeIsMoney`, `priceOnlyButtonIsMoney`, `trialAndMembershipAreMoney`, `japaneseKeywords`, `chineseKeywords`, `moreDeleteWords`, `publicPostWords` (+2 more) | `@Test` `Unit Test` | Security review findings #1, #3, #4, #6, #11, #12, #13. |
| `app/src/test/java/com/nosih/risk/RiskGuardTest.kt` | Kotlin | 255 / 12.0 KB | `class RiskGuardTest`; fn: `money`, `delete`, `send`, `exportIsNotSend`, `exportThenSendIsSend`, `security`, `multiWordEnglishPhrase`, `unrelatedAndNull` (+29 more) | `@Test` `Unit Test` | Kotlin source defining class RiskGuardTest. |

### Tests: com.nosih.routine

_9 files · 1,064 LOC · 59.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/routine/NextRunTest.kt` | Kotlin | 62 / 2.8 KB | `class NextRunTest`; fn: `laterTodayOrTomorrow`, `weekdaysOnlySkipTheWeekend`, `noRunWhenDaysNeverMeet`, `onlyEnabledTimeRoutines`, `daylightSavingGapMovesForward` | `@Test` `Unit Test` | Kotlin source defining class NextRunTest. |
| `app/src/test/java/com/nosih/routine/ReminderTimeTest.kt` | Kotlin | 40 / 1.8 KB | `class ReminderTimeTest`; fn: `clockTimeIsTheNextOccurrence`, `isoDateTimes`, `rejectsGarbage`, `describesWhen` | `@Test` `Unit Test` | Kotlin source defining class ReminderTimeTest. |
| `app/src/test/java/com/nosih/routine/RoutineBuilderTest.kt` | Kotlin | 211 / 13.8 KB | `class RoutineBuilderTest`; fn: `eightTemplatesAndPlaceOnesNeedAPlace`, `draftRoundTripsARoutine`, `draftUsesJsonRules`, `wording`, `permissionsInOrder`, `routinesThatCannotFireSayWhy`, `notificationRunsNeverSkipSendConfirmation`, `deviceNamesAndSsidsNeverReachThePrompt` (+2 more) | `@Test` `Unit Test`; nosih-deps: 2 (`agent.FixedSend`, `cards.PermissionCard`) | The builder's draft, templates, wording, permissions and routine-run prompt. |
| `app/src/test/java/com/nosih/routine/RoutineEngineTest.kt` | Kotlin | 173 / 11.6 KB | `class RoutineEngineTest`; fn: `runsWhenEverythingAllows`, `deferredWhenRunnerBusy`, `lockedRoutineNotifies`, `cooldownSkipsRepeat`, `conditionsNarrowDaysAndHours`, `notificationTriggerMatchesPackageAndKeyword`, `posted`, `placeExitFiresOnlyAfterEnter` (+3 more) | `@Test` `Unit Test` | Kotlin source defining class RoutineEngineTest. |
| `app/src/test/java/com/nosih/routine/RoutineEnglishTest.kt` | Kotlin | 70 / 2.6 KB | `class RoutineEnglishTest`; fn: `english`, `restore`, `whenTextInEnglish`, `templatesAreEnglish`, `englishRoutineAskIsOurs`, `placeSourceLabelsTranslateStoredValues`, `placeSourceLabelsInKorean`, `parcelTemplateFollowsRegionNotLanguage` (+1 more) | `@Test` `Unit Test`; nosih-deps: 4 (`i18n.Lang`, `i18n.Region`, `proactive.AskLog`) | Kotlin source defining class RoutineEnglishTest. |
| `app/src/test/java/com/nosih/routine/RoutineJsonEnglishTest.kt` | Kotlin | 127 / 8.0 KB | `class RoutineJsonEnglishTest`; fn: `english`, `restore`, `errorsAreEnglishAndKeepJsonKeys`, `noErrorHasKorean`, `koreanMessagesAreUnchanged` | `@Test` `Unit Test`; nosih-deps: 1 (`i18n.Lang`) | Kotlin source defining class RoutineJsonEnglishTest. |
| `app/src/test/java/com/nosih/routine/RoutineJsonTest.kt` | Kotlin | 154 / 8.0 KB | `class RoutineJsonTest`; fn: `parsesEveryTriggerKind`, `parsesConditionsAndActions`, `rejectsRadiusUnder150`, `rejectsBadInput`, `modelCannotSkipSendConfirmation`, `storageRoundTripKeepsEverything`, `askWithoutNeedsDeviceIsHeldWhileLocked`, `ask` | `@Test` `Unit Test` | Kotlin source defining class RoutineJsonTest. |
| `app/src/test/java/com/nosih/routine/RoutinePlanTest.kt` | Kotlin | 99 / 5.5 KB | `class RoutinePlanTest`; fn: `dueTimesSinceTheLastCheck`, `eventFiresOnlyForLocatedTimedEventsAhead`, `nextWakeIsTheEarliestPendingThing`, `pausedPlacesRetryOnlyOnceLocationIsBack`, `calendarIsReadAfterMidnight`, `drainingSkipsDisabledDeletedAndExpiredRuns` | `@Test` `Unit Test` | Kotlin source defining class RoutinePlanTest. |
| `app/src/test/java/com/nosih/routine/RoutineStoreTest.kt` | Kotlin | 128 / 5.6 KB | `class RoutineStoreTest`; fn: `aFailedWriteFromTheScreenReportsFalseAndChangesNothing`, `survivesReopening`, `deferredRunsAndGeofenceStateSurviveReopening`, `deleteDropsItsState`, `remindersAreRemovedOnceDelivered`, `brokenFileIsMovedAsideNotOverwritten`, `unreadableRoutineIsSkipped` | `@Test` `Unit Test` | Kotlin source defining class RoutineStoreTest. |

### Tests: com.nosih.screen

_3 files · 303 LOC · 15.1 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/screen/ScreenBusyTest.kt` | Kotlin | 36 / 1.7 KB | `class ScreenBusyTest`; fn: `progressBarIsBusy`, `aScreenBetweenTwoAppsIsBusy`, `loadingTextIsBusy`, `longTextThatMentionsLoadingIsNotBusy`, `seekBarAndOffscreenSpinnerAreNotBusy` | `@Test` `Unit Test` | Kotlin source defining class ScreenBusyTest. |
| `app/src/test/java/com/nosih/screen/SettleScreenTest.kt` | Kotlin | 134 / 7.3 KB | `class SettleScreenTest`; fn: `determinateProgressBarIsNotLoading`, `hiddenOrCoveredSpinnerIsNotLoading`, `progressInASystemWindowIsNotTheAppLoading`, `ownAppInFrontIsNotATransition`, `aWindowWithNothingInItYetIsBlank`, `stabilityHashIgnoresPositions`, `stabilityHashIgnoresTickingDigitsInShortLabels`, `stabilityHashSeesRealChanges` (+4 more) | `@Test` `Unit Test` | What the settle looks at on a screen: loading, the structural hash, covered elements. |
| `app/src/test/java/com/nosih/screen/TreeCompressorTest.kt` | Kotlin | 133 / 6.1 KB | `class TreeCompressorTest`; fn: `switchLine`, `clickableParentAbsorbsChildText`, `skipsEmptyAndOffscreenBounds`, `truncatesLongLabel`, `truncatesAtMaxElements`, `passwordAndEditableFlags`, `keyboardHeaderAndMissingClassFallback`, `fullLabelsKeepUntruncatedText` (+5 more) | `@Test` `Unit Test` | Kotlin source defining class TreeCompressorTest. |

### Tests: com.nosih.security

_1 file · 25 LOC · 733 B_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/security/CipherCodecTest.kt` | Kotlin | 25 / 733 B | `class CipherCodecTest`; fn: `roundTrips`, `malformedIsNull` | `@Test` `Unit Test` | Kotlin source defining class CipherCodecTest. |

### Tests: com.nosih.service

_4 files · 559 LOC · 23.5 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/service/EdgeGuardTest.kt` | Kotlin | 121 / 5.5 KB | `class EdgeGuardTest`; fn: `aSwipeInTheMiddleIsUntouched`, `aStartAtTheRightEdgeMovesInwardKeepingDirection`, `aStartAtTheLeftEdgeMovesInwardAndTheEndStaysOnScreen`, `aShortEdgeSwipeKeepsItsDirection`, `bottomAndTopStartsMoveOutOfTheHomeAndShadeStrips`, `aZoomInSpreadsTwoFingersFromTheCenter`, `aZoomOutClosesThem`, `aPinchNearAnEdgeMovesInwardAndKeepsItsReach` (+6 more) | `@Test` `Unit Test`; nosih-deps: 1 (`service.EdgeGuard.Stroke`) | Kotlin source defining class EdgeGuardTest. |
| `app/src/test/java/com/nosih/service/IdleWaiterTest.kt` | Kotlin | 366 / 14.2 KB | `class IdleWaiterTest`; fn: `decideAfterActionWithoutEventsWaitsForFirstEventWindow`, `decidePlainReadWithoutEventsIsQuietAfterQuietMs`, `decideNeedsQuietMsAfterLatestEvent`, `decideHardCap`, `actionWithoutVisibleEffectReturnsAtFirstEventWindow`, `plainReadWithoutEventsReturnsAfterQuietMs`, `eventThenSilenceReturnsQuietSoonAfter`, `clickEventAloneIsNotAChange` (+23 more) | `@Test` `Unit Test` | Content changes from a different view each time: the page really keeps changing. |
| `app/src/test/java/com/nosih/service/NodeMatchTest.kt` | Kotlin | 33 / 1.6 KB | `class NodeMatchTest`; fn: `pathNodeThatMovedIsStillTheSameElement`, `pathNodeWithOtherTextOrClassIsNot`, `positionMatchNeedsTheSameClassAndSize` | `@Test` `Unit Test`; nosih-deps: 2 (`screen.Bounds`, `screen.UiNode`) | Kotlin source defining class NodeMatchTest. |
| `app/src/test/java/com/nosih/service/OpenUriPolicyTest.kt` | Kotlin | 39 / 2.1 KB | `class OpenUriPolicyTest`; fn: `ordinaryLinksAndIntentsPass`, `ourOwnFilesAndComponentsAreRefused`, `settingsPagesClearTheSettingsTaskOtherLinksDoNot` | `@Test` `Unit Test` | Kotlin source defining class OpenUriPolicyTest. |

### Tests: com.nosih.today

_1 file · 145 LOC · 7.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/today/TodaySummaryTest.kt` | Kotlin | 145 / 7.3 KB | `class TodaySummaryTest`; fn: `omitsEmptyTiles`, `todaysParcelsNotificationsAndEvents`, `spendingComparesWithLastMonth`, `spendingShowsCoverageWhenHistoryStartsThisMonth`, `noDiffWhenLastMonthIsOnlyPartlyKnown`, `spendingWithoutLastMonthHasNoDiff`, `refundsAndPendingAreShownApart`, `spendingUsesTheMostCommonCurrency` (+1 more) | `@Test` `Unit Test`; nosih-deps: 10 (`phone.StoredNotification`, `routine.UpcomingEvent`, `understand.NoticeFact`) | Kotlin source defining class TodaySummaryTest. |

### Tests: com.nosih.ui

_1 file · 65 LOC · 3.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/ui/LaunchTargetsTest.kt` | Kotlin | 65 / 3.4 KB | `class LaunchTargetsTest`, `class FakeBox`; fn: `everyTargetHasItsOwnDataUri`, `requestCodesDifferPerKindForTheSameId`, `seal`, `open`, `theKeyIsStoredSealedAndReused`, `tokensProveTheIntentCameFromUs` | `@Test` `Unit Test` | Seals by reversing and tagging; opens only its own output (stands in for the Keystore box). |

### Tests: com.nosih.ui.cards

_1 file · 47 LOC · 1.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/ui/cards/CardStateStoreTest.kt` | Kotlin | 47 / 1.4 KB | `class CardStateStoreTest`, `class State`; fn: `theSameKeyGivesTheSameStateToEveryCopy`, `keepsOnlyTheMostRecentlyUsedCards`, `capIsTwentyCards` | `@Test` `Unit Test`; nosih-deps: 1 (`ui.fold.PaneCard`) | Kotlin source defining class CardStateStoreTest, class State. |

### Tests: com.nosih.ui.chat

_10 files · 1,491 LOC · 58.9 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/ui/chat/ChatFormatTest.kt` | Kotlin | 83 / 3.6 KB | `class ChatFormatTest`; fn: `modelNames`, `homeDateLine`, `groupsByDay`, `rowTimes`, `englishFormats` | `@Test` `Unit Test`; nosih-deps: 2 (`chat.Conversation`, `i18n.Lang`) | Kotlin source defining class ChatFormatTest. |
| `app/src/test/java/com/nosih/ui/chat/ChatViewModelTest.kt` | Kotlin | 608 / 23.0 KB | `class FakeRunner`, `class ChatViewModelTest`; fn: `endWithoutReply`, `send`, `finish`, `steer`, `stop`, `answer`, `sendWithoutConversationCreatesOne`, `routinesSentenceStartsItsOwnRunAndNeverAnswersOrSteers` (+28 more) | `@Test` `Unit Test`; nosih-deps: 6 (`app.ChatCard`, `chat.Attachment`, `chat.ChatRepository`) | Mimics AgentRunner: creates the conversation when given none, stores the user message, then (on [finish]) the reply. |
| `app/src/test/java/com/nosih/ui/chat/ConfirmCopyTest.kt` | Kotlin | 146 / 6.6 KB | `class ConfirmCopyTest`; fn: `trashSummaryBecomesPathList`, `trashSummaryCountsHiddenPaths`, `trashSummaryParsesInBothLanguages`, `trashSummaryParsesInBothLanguagesUnderEnglish`, `oversizedTrashCountStillGivesADeleteCard`, `otherSummariesShownVerbatim`, `smsSendShowsTheNumberAndTheWholeText`, `onlyTheSmsToolsMarkedSummaryIsAnSmsCard` (+4 more) | `@Test` `Unit Test`; nosih-deps: 7 (`i18n.Lang`, `phone.AlarmTool`, `phone.CallTool`) | Kotlin source defining class ConfirmCopyTest. |
| `app/src/test/java/com/nosih/ui/chat/ConversationDraftsTest.kt` | Kotlin | 95 / 4.0 KB | `class ConversationDraftsTest`; fn: `clear`, `returnedChatKeepsTypedTextAndTheLatestDictationFromItsDock`, `successivePhrasesAppendOnceAndCancellingTheNextOneKeepsTheDraft`, `listen`, `aPanelStartsEmptyAndSendsOnlyItsOwnWordsEvenWhenAChatHasADraft`, `refusedPanelSendTransfersOnceToItsChatAlongsideTheCurrentDraft`, `resultAlreadyPostedWhenThePanelClosedGoesToTheOriginalChat`, `newChatAssignmentKeepsLateSpeechInTheConversationWhenItsDockAlreadyExists` | `@Test` `Unit Test`; nosih-deps: 1 (`assist.VoiceBridge`) | Kotlin source defining class ConversationDraftsTest. |
| `app/src/test/java/com/nosih/ui/chat/HomeAndModelCopyTest.kt` | Kotlin | 44 / 1.3 KB | `class HomeAndModelCopyTest`; fn: `restore`, `homeTileLabelsFitOneLineOnAPhone`, `homeTileLabelsFollowTheLanguage`, `modelSettingsUseTheREADMETerms` | `@Test` `Unit Test`; nosih-deps: 1 (`i18n.Lang`) | Kotlin source defining class HomeAndModelCopyTest. |
| `app/src/test/java/com/nosih/ui/chat/MarkdownTest.kt` | Kotlin | 288 / 10.7 KB | `class MarkdownTest`; fn: `paragraphKeepsLineBreaksAndSplitsOnBlankLines`, `inlineBoldItalicAndCode`, `codeInsideBoldAndUnderscoreBold`, `unclosedMarkersStayLiteral`, `headings`, `bulletListWithNesting`, `numberedListKeepsNumbers`, `listItemContinuationLineJoinsItem` (+20 more) | `@Test` `Unit Test` | Kotlin source defining class MarkdownTest. |
| `app/src/test/java/com/nosih/ui/chat/MessageRowsTest.kt` | Kotlin | 35 / 1.6 KB | `class MessageRowsTest`; fn: `savedAnswersKeepTheLiveKeyAndANewRequestHasItsOwnKey`, `historicalAnswersWithoutAPairedRequestGetIndependentKeys` | `@Test` `Unit Test`; nosih-deps: 2 (`chat.ChatMessage`, `chat.MessageRole`) | Kotlin source defining class MessageRowsTest. |
| `app/src/test/java/com/nosih/ui/chat/OptionLayoutTest.kt` | Kotlin | 18 / 620 B | `class OptionLayoutTest`; fn: `shortFewOptionsShareARow`, `longOrManyOptionsStackFullWidth` | `@Test` `Unit Test` | Kotlin source defining class OptionLayoutTest. |
| `app/src/test/java/com/nosih/ui/chat/ScrollFollowTest.kt` | Kotlin | 31 / 1.1 KB | `class ScrollFollowTest`; fn: `followsOncePerNewKey`, `comingBackFromFlexModeKeepsTheScrollPosition`, `aReplyThatArrivedDuringFlexModeIsFollowed`, `theFirstKeyIsFollowedEvenWhenNull` | `@Test` `Unit Test` | Kotlin source defining class ScrollFollowTest. |
| `app/src/test/java/com/nosih/ui/chat/TableColumnsTest.kt` | Kotlin | 143 / 6.4 KB | `class TableColumnsTest`; fn: `englishTableKeepsValuesWholeAndWrapsTheProductName`, `largerTextStillKeepsValuesWhole`, `koreanTableKeepsValuesWholeAndWrapsTheProductName`, `theOldWeightsWouldHaveBrokenThePrice`, `aTableThatFitsFillsThePanelWithEveryCellOnOneLine`, `aValueWiderThanAnEvenShareStillStaysWhole`, `narrowerTextIsSatisfiedBeforeLongTextTakesTheWrap`, `aVeryWideTableOnANarrowPhoneScrollsInsteadOfBreakingValues` (+4 more) | `@Test` `Unit Test` | A stand-in for the real measurement: about 14sp text in dp, Hangul about twice as wide as Latin. |

### Tests: com.nosih.ui.digest

_1 file · 40 LOC · 1.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/ui/digest/DigestTextTest.kt` | Kotlin | 40 / 1.8 KB | `class DigestTextTest`; fn: `promptsNameItemsByPositionNeverByTheirText`, `restLineAndLead`, `englishLeadUsesSingularForOne` | `@Test` `Unit Test`; nosih-deps: 2 (`i18n.Lang`, `phone.StoredNotification`) | Kotlin source defining class DigestTextTest. |

### Tests: com.nosih.ui.fold

_1 file · 249 LOC · 12.3 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/ui/fold/FoldLayoutPolicyTest.kt` | Kotlin | 249 / 12.3 KB | `class FoldLayoutPolicyTest`; fn: `foldedPhoneKeepsThePhoneLayout`, `unfoldedWithoutACardIsTheM2TwoPane`, `unfoldedWithACardShowsTheResultPaneWithTheListInTheDrawer`, `veryWideScreensKeepTheListAsARailBesideTheResultPane`, `tabletopWithACardIsFlexMode`, `tabletopStaysInFlexWhileTheAgentWorks`, `tabletopWithoutACardFallsBackToTheWidthLayout`, `aQuestionOrConfirmationLeavesFlexForTheChat` (+23 more) | `@Test` `Unit Test`; nosih-deps: 13 (`cards.CardAction`, `cards.CardActions`, `cards.DraftCard`) | Kotlin source defining class FoldLayoutPolicyTest. |

### Tests: com.nosih.ui.settings

_1 file · 57 LOC · 2.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/ui/settings/LicensesTest.kt` | Kotlin | 57 / 2.7 KB | `class LicensesTest` | `@Test` `Unit Test` | Kotlin source defining class LicensesTest. |

### Tests: com.nosih.ui.usage

_2 files · 49 LOC · 1.4 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/ui/usage/UsageTextEnglishTest.kt` | Kotlin | 28 / 694 B | `class UsageTextEnglishTest`; fn: `english`, `restore`, `dayLabelsInEnglish` | `@Test` `Unit Test`; nosih-deps: 2 (`i18n.Lang`, `usage.DayUsage`) | Kotlin source defining class UsageTextEnglishTest. |
| `app/src/test/java/com/nosih/ui/usage/UsageTextTest.kt` | Kotlin | 21 / 735 B | `class UsageTextTest`; fn: `dayLabels`, `shares` | `@Test` `Unit Test`; nosih-deps: 2 (`usage.DayUsage`, `usage.RequestKind`) | Kotlin source defining class UsageTextTest. |

### Tests: com.nosih.understand

_12 files · 1,223 LOC · 61.8 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/understand/DigestGroupsTest.kt` | Kotlin | 102 / 5.3 KB | `class DigestGroupsTest`; fn: `restoreLanguage`, `alimtalkIsNotReply`, `personAskingNeedsReplyUntilRead`, `personOkIsNotReply`, `tossStepRewardIsMoneyGroupButNotSpending`, `parcelIsArrival`, `unanalysedGoesToPending`, `analysisOffReturnsFlatOther` (+3 more) | `@Test` `Unit Test`; nosih-deps: 2 (`i18n.Lang`, `phone.StoredNotification`) | Kotlin source defining class DigestGroupsTest. |
| `app/src/test/java/com/nosih/understand/EventMergerTest.kt` | Kotlin | 186 / 11.2 KB | `class EventMergerTest`; fn: `oneStarbucksPurchaseFourNoticesIsOneEvent`, `laterNoticeJoinsAStoredEvent`, `sameAsWithDifferentAmountStartsNewEvent`, `sameAsOlderThan30MinutesStartsNewEvent`, `cancellationWithin30DaysReducesOriginal`, `refundInTheSameBatchCancelsItsPayment`, `unmatchedRefundStandsAlone`, `refundLargerThanTheOriginalDoesNotCancelIt` (+8 more) | `@Test` `Unit Test`; nosih-deps: 2 (`phone.NotificationSql`, `phone.StoredNotification`) | [EventMerger.plan] applied with [UnderstandingStore.apply] on real SQLite. |
| `app/src/test/java/com/nosih/understand/JdbcSqlPort.kt` | Kotlin | 57 / 2.0 KB | `class JdbcSqlPort`, `class Row`; fn: `exec`, `insert`, `query`, `transaction`, `long`, `string`, `fresh` | `Unit Test`; nosih-deps: 1 (`chat.ChatDbSchema`) | [SqlPort] on plain SQLite through JDBC, so the store's SQL runs in unit tests as it does on the phone. |
| `app/src/test/java/com/nosih/understand/JudgmentCheckTest.kt` | Kotlin | 59 / 2.9 KB | `class JudgmentCheckTest`; fn: `koreanForms`, `numbersInsideOtherNumbersDoNotCount`, `usdForms`, `inventedAmountBecomesOther`, `moneyKindWithoutAmountBecomesOther`, `amountInTheTitleCounts`, `nonMoneyKindsPassUntouched` | `@Test` `Unit Test`; nosih-deps: 1 (`phone.StoredNotification`) | Kotlin source defining class JudgmentCheckTest. |
| `app/src/test/java/com/nosih/understand/JudgmentTest.kt` | Kotlin | 56 / 2.0 KB | `class JudgmentTest`; fn: `restoreLanguage`, `wireRoundTrip`, `stageRankNeverGoesBackFromDelivered`, `moneyMinorUnits`, `moneyFormatsInTheAppLanguage`, `moneyKinds`, `stageLabelsFollowTheLanguage` | `@Test` `Unit Test`; nosih-deps: 1 (`i18n.Lang`) | Kotlin source defining class JudgmentTest. |
| `app/src/test/java/com/nosih/understand/LiveEvalTest.kt` | Kotlin | 53 / 2.8 KB | `class LiveEvalTest`; fn: `judgeTheRegressionCasesWithARealModel` | `@Test` `Unit Test`; nosih-deps: 4 (`auth.ApiKeyAuth`, `model.ModelOptions`, `model.OpenAiResponsesClient`) | The regression cases judged by a real model: prints, per case, which notices it got right. Costs money, so it runs only with NOSIH_EVAL_KEY (an OpenAI API key) set, and only when s... |
| `app/src/test/java/com/nosih/understand/RegressionTest.kt` | Kotlin | 96 / 4.6 KB | `class RegressionTest`, `data class Case`, `class Outcome`; fn: `cases`, `next`, `enabled`, `client`, `notifications`, `recordUsage`, `appLanguage`, `zone` (+3 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 6 (`model.InputItem`, `model.ModelClient`, `model.ModelTurn`) | The real notices the old regex rules misread (docs/misread-investigation.md), each with the judgment a correct model gives. The fake model answers exactly that, so this checks ever... |
| `app/src/test/java/com/nosih/understand/UnderstandPromptTest.kt` | Kotlin | 106 / 5.5 KB | `class UnderstandPromptTest`; fn: `parsesFencedJsonAndConvertsAmount`, `usdAmountInCents`, `dropsUnknownKindUnknownSenderAndOutOfRangeIndex`, `unknownParcelStageDropsTheItem`, `parcelFields`, `sameAsEventAndItemAndCancels`, `cancelsAnItemOfTheSameBatch`, `badAmountLeavesItNull` (+3 more) | `@Test` `Unit Test`; nosih-deps: 2 (`model.InputItem`, `phone.StoredNotification`) | Kotlin source defining class UnderstandPromptTest. |
| `app/src/test/java/com/nosih/understand/UnderstandRunTest.kt` | Kotlin | 240 / 11.9 KB | `class UnderstandRunTest`, `class FakeModel`, `class Deps`; fn: `next`, `enabled`, `client`, `notifications`, `recordUsage`, `appLanguage`, `zone`, `now` (+19 more) | `@Test` `Coroutines` `Unit Test`; nosih-deps: 8 (`model.InputItem`, `model.ModelClient`, `model.ModelException`) | Kotlin source defining class UnderstandRunTest, class FakeModel, class Deps. |
| `app/src/test/java/com/nosih/understand/UnderstandTextTest.kt` | Kotlin | 33 / 1.5 KB | `class UnderstandTextTest`; fn: `restoreLanguage`, `switchExplainsWhatIsSent`, `providersWithoutALightModelSayTheMainModelIsUsed`, `noticeIsShownOnceWhileNotificationAccessIsOn` | `@Test` `Unit Test`; nosih-deps: 2 (`app.AuthMode`, `i18n.Lang`) | Kotlin source defining class UnderstandTextTest. |
| `app/src/test/java/com/nosih/understand/UnderstandingStoreTest.kt` | Kotlin | 143 / 8.1 KB | `class UnderstandingStoreTest`; fn: `newNotificationWaits20s`, `updatedKeyWaits2MinutesFromLastChange`, `aBurstIsTakenTogetherOnceItsFirstNoticeIsReady`, `aChatStillChangingIsNotPulledIntoABurst`, `repostWithSameContentKeepsAnalysedFact`, `batchIsOldestFirstAndLimited`, `failThreeTimesMarksFailed`, `postponeKeepsAttempts` (+5 more) | `@Test` `Unit Test`; nosih-deps: 1 (`phone.NotificationSql`) | Kotlin source defining class UnderstandingStoreTest. |
| `app/src/test/java/com/nosih/understand/UnderstoodDataTest.kt` | Kotlin | 92 / 4.1 KB | `class UnderstoodDataTest`; fn: `cancelledPaymentNetsOut`, `refundWithoutOriginalIsSeparate`, `ownTransferRewardIncomeAndBillsAreNotPayments`, `paymentsSinceAreOldestFirst`, `parcelsCarryTheirStage`, `factsByKeyAndPendingCount`, `noHistoryHasNoCoverageStart`, `parcelsTodayAreOutForDeliveryOrDeliveredToday` (+1 more) | `@Test` `Unit Test`; nosih-deps: 1 (`phone.NotificationSql`) | Kotlin source defining class UnderstoodDataTest. |

### Tests: com.nosih.usage

_1 file · 54 LOC · 2.0 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/usage/UsageDaysTest.kt` | Kotlin | 54 / 2.0 KB | `class UsageDaysTest`; fn: `restoreLanguage`, `fillsSevenDaysOldestFirstWithZeros`, `addsTokensPerDay`, `everyKindHasAName` | `@Test` `Unit Test`; nosih-deps: 2 (`i18n.Lang`, `ui.usage.UsageText`) | Kotlin source defining class UsageDaysTest. |

### Tests: com.nosih.voice

_3 files · 1,384 LOC · 52.7 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/voice/DictationFlowTest.kt` | Kotlin | 981 / 34.1 KB | `class DictationFlowTest`, `class FakeHost`; fn: `now`, `start`, `stop`, `cancel`, `after`, `clearTimer`, `ready`, `beginningOfSpeech` (+50 more) | `@Test` `Unit Test` | The mic stays open through pauses for the chosen wait, and Done and Cancel never wait it out. |
| `app/src/test/java/com/nosih/voice/DictationWindowTest.kt` | Kotlin | 204 / 8.4 KB | `class DictationWindowTest`; fn: `openingTheMicGetsTheFullWaitButEarlyEmptyRestartsDoNotExtendIt`, `partialsAreReplacedWithinAnUtteranceAndPhrasesAreJoinedOnce`, `aServiceThatAlreadyWaitedForSilenceDoesNotAddTheSamePauseAgain`, `servicesWithoutPartialsUseTheEndOfSpeechOrFinalTime`, `aShorterPauseAppliesOnlyAfterWords`, `wordsOfAFailedUtteranceAreDropped`, `phrasesAreJoinedWithASpaceExceptInChineseAndJapanese`, `anEarlyPartialMustNotUseUpThePauseWhileTheUserIsStillSpeaking` (+8 more) | `@Test` `Unit Test` | Kotlin source defining class DictationWindowTest. |
| `app/src/test/java/com/nosih/voice/VoiceStateTest.kt` | Kotlin | 199 / 10.3 KB | `class VoiceStateTest`; fn: `aSegmentedSessionIsAskedForOnlyByADraftInputOnAndroid13FromAGoogleService`, `aStartThatFindsTheServiceGoneIsMadeOnceMoreOnANewRecognizer`, `reconnectKeepsTheLanguageAndTimingChosenForThisTap`, `partialResultsShowLiveAndFinalEndsTheSession`, `anEmptyPartialKeepsTheWordsAlreadyShown`, `startingIsListeningButNotYetReady`, `loudnessIsTrackedOnlyWhileListening`, `rmsMapsToZeroToOne` (+13 more) | `@Test` `Unit Test`; nosih-deps: 1 (`app.VoiceLanguage`) | Kotlin source defining class VoiceStateTest. |

### Tests: com.nosih.widget

_5 files · 398 LOC · 16.1 KB_

| File | Lang | LOC / Size | Declared Types & Key Symbols | Tags & Internal Deps | Summary & Role |
| --- | --- | ---: | --- | --- | --- |
| `app/src/test/java/com/nosih/widget/AskChipsTest.kt` | Kotlin | 99 / 3.9 KB | `class AskChipsTest`; fn: `anAskTypedAroundThisHourComesFirst`, `anAskFromAnotherHourCountsOnlyWhenRepeated`, `moreFrequentAsksRankHigher`, `hourDistanceWrapsAroundMidnight`, `aRoutineDueSoonBecomesAChip`, `aRoutineOnAnotherDayOrAlreadyPastIsNotDue`, `duplicatesAreDroppedAndDefaultsFillTheRest`, `everyHourHasThreeDefaults` (+1 more) | `@Test` `Unit Test`; nosih-deps: 4 (`proactive.AskRecord`, `routine.Routine`, `routine.RoutineAction`) | Kotlin source defining class AskChipsTest. |
| `app/src/test/java/com/nosih/widget/BriefPromptTest.kt` | Kotlin | 91 / 4.0 KB | `class BriefPromptTest`; fn: `linesListWhatIsLeftSoonestFirst`, `farFactsAreLeftOut`, `countsAndRoutinesAreFacts`, `theInputQuotesTheFactsAsData`, `localTextLeadsWithTheNextEvent`, `aClearDaySaysSo`, `cleanMakesOnePlainParagraph` | `@Test` `Unit Test`; nosih-deps: 4 (`model.InputItem`, `routine.Reminder`, `routine.UpcomingEvent`) | Kotlin source defining class BriefPromptTest. |
| `app/src/test/java/com/nosih/widget/LiveTaskTest.kt` | Kotlin | 68 / 2.5 KB | `class LiveTaskTest`; fn: `aRunningTaskShowsTitleNewestStepAndProgress`, `withoutStepsTheStreamingReplyIsTheStep`, `aConfirmCardMeansItNeedsTheUser`, `idleShowsTheLastReplysFirstRealLine`, `nothingToShowIsEmpty`, `progressGrowsWithStepsAndNeverFinishes`, `firstLineDropsMarkdown`, `clipAddsAnEllipsis` | `@Test` `Unit Test` | Kotlin source defining class LiveTaskTest. |
| `app/src/test/java/com/nosih/widget/QuickTilesTest.kt` | Kotlin | 56 / 2.0 KB | `class QuickTilesTest`; fn: `tilesSurviveARoundTrip`, `brokenOrEmptyDataGivesNull`, `readingIsForgiving`, `cleanCutsAndCaps`, `defaultsAreUsableTiles`, `unknownIconsFallBackToBolt` | `@Test` `Unit Test` | Kotlin source defining class QuickTilesTest. |
| `app/src/test/java/com/nosih/widget/WidgetLogicTest.kt` | Kotlin | 84 / 3.7 KB | `class WidgetLogicTest`; fn: `routinesSortEnabledThenSoonestThenTitle`, `laterInTheWeekShowsTheDay`, `aSignedPromptIsAccepted`, `anythingNotSignedAsSentIsRefused`, `stampsReadNaturally`, `gridFitsTheSize` | `@Test` `Unit Test`; nosih-deps: 5 (`routine.DeviceKind`, `routine.Routine`, `routine.RoutineAction`) | Routine rows, widget prompt signatures and the "updated" stamps. |

