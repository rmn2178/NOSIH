# Consumer ProGuard/R8 rules for :nosih-engine

# AIDL Binder interface for built-in shell helper
-keep class com.nosih.engine.shell.INosihShell { *; }
-keep class com.nosih.engine.shell.INosihShell$** { *; }

# app_process shell entry points invoked by class name from uid 2000
-keep class com.nosih.engine.shell.HelperMain { public static void main(java.lang.String[]); }
-keep class com.nosih.engine.shell.ScreenInspectMain { public static void main(java.lang.String[]); }
-keep class com.nosih.engine.cap.phone.shell.CallAudioPreflight { public static void main(java.lang.String[]); }
-keep class com.nosih.engine.cap.phone.shell.ShizukuShellUserService { *; }

# WebView @JavascriptInterface bridges (MiniApp and Terminal)
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# sherpa-onnx static AAR JNI classes
-keep class com.k2fsa.sherpa.onnx.** { *; }
