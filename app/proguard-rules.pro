# --- Release hardening ---------------------------------------------------------
# Strip android.util.Log verbose/debug/info calls in release (warn/error retained, and the
# app never logs tokens or account identifiers at any level).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# --- JNI bridge: names must match Rust symbols ---------------------------------
-keep class com.patronhubdevs.tube.nativecore.NativeBridge { *; }
-keepclasseswithmembernames class * { native <methods>; }

# --- kotlinx.serialization ----------------------------------------------------
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.patronhubdevs.tube.data.youtube.dto.**$$serializer { *; }
-keepclassmembers class com.patronhubdevs.tube.data.youtube.dto.** { *** Companion; }
-keepclasseswithmembers class com.patronhubdevs.tube.data.youtube.dto.** { kotlinx.serialization.KSerializer serializer(...); }

# --- Retrofit -------------------------------------------------------------------
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations

# --- WebView ---------------------------------------------------------------------
# No @JavascriptInterface objects are used; the player reports events via
# WebViewCompat.addWebMessageListener restricted to https://com.patronhubdevs.tube.
