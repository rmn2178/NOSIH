# Release builds are shrunk with R8 full mode to minimize DEX footprint and protect RAM headroom
# for on-device 4.7 GB MoE LLM inference while keeping JNI, AIDL, Serialization, and reflection bridges safe.

# Preserve generic signatures, annotations, and Kotlin metadata needed under R8 full mode.
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keep class kotlin.Metadata { *; }

# MobileFineTuner C++17 LoRA fine-tuning & in-process native inference JNI bridge (:mft-sdk).
-keep class com.nosih.mft.NosihFineTuner { *; }
-keep class com.nosih.mft.NosihFineTuner$** { *; }
-keepclasseswithmembernames,includedescriptorclasses class com.nosih.mft.** {
    native <methods>;
}

# Kotlinx Serialization (@Serializable models, Companion.serializer(), and generated $$serializer).
-keep @kotlinx.serialization.Serializable class ** { *; }
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    <fields>;
    <init>(...);
    *** Companion;
}
-if @kotlinx.serialization.Serializable class **
-keep class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class **
-keep class <1>$$serializer { *; }
-keep,includedescriptorclasses class com.nosih.**$$serializer { *; }
-keepclasseswithmembers class com.nosih.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# AIDL Binder interface & app_process entry points for built-in shell helper (:nosih-engine).
-keep class com.nosih.engine.shell.INosihShell { *; }
-keep class com.nosih.engine.shell.INosihShell$** { *; }
-keep class com.nosih.engine.shell.HelperMain { public static void main(java.lang.String[]); }
-keep class com.nosih.engine.shell.ScreenInspectMain { public static void main(java.lang.String[]); }
-keep class com.nosih.engine.cap.phone.shell.CallAudioPreflight { public static void main(java.lang.String[]); }
-keep class com.nosih.engine.cap.phone.shell.ShizukuShellUserService { *; }

# Runtime reflection targets (DeviceSelfCheckEngine, CameraDocumentIntelligenceEngine, WorkManager, WebView JS).
-keep class com.nosih.engine.nosih.NosihAgentBridge { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class com.google.mlkit.vision.common.InputImage { *; }
-keep class com.google.mlkit.vision.text.** { *; }
-keep class com.google.android.gms.tasks.Task { *; }
-keep interface com.google.android.gms.tasks.OnSuccessListener { *; }
-keep interface com.google.android.gms.tasks.OnFailureListener { *; }
-keep interface com.google.android.gms.tasks.OnCanceledListener { *; }

# Map tiles (osmdroid).
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**

# Claude: the Anthropic SDK ships its own rules for Jackson and Kotlin reflection (META-INF/proguard in the jar).
-dontwarn com.fasterxml.jackson.**
-dontwarn com.anthropic.**
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**
-dontwarn org.jetbrains.annotations.**

# Compile-time only references in SDK dependencies (OpenTelemetry, JSON schema generator).
-dontwarn com.google.auto.value.**
-dontwarn java.lang.reflect.AnnotatedParameterizedType
-dontwarn java.lang.reflect.AnnotatedType
