-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class com.orion.store.** { *** Companion; kotlinx.serialization.KSerializer serializer(...); }
-keep class rikka.shizuku.** { *; }
# Dhizuku loads DhizukuService into its own process by class name
-keep class com.rosan.dhizuku.** { *; }
-dontwarn android.app.ActivityThread
-keep class com.orion.store.platform.DhizukuService { <init>(android.content.Context); *; }
# Wireless ADB: libadb looks up Conscrypt by reflection, spake2 is JNI
-keep class org.conscrypt.** { *; }
-keep class io.github.muntashirakon.** { *; }
-dontwarn org.conscrypt.**
-dontwarn com.android.org.conscrypt.**
-dontwarn org.bouncycastle.**
# On-device AI: LiteRT-LM is driven from JNI and reads its config through reflection
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**
# Prism core bridge: UniFFI bindings (app.prism.mobile.core.ffi) and the JNI
# shim are reached by reflection / fixed JNI name, so R8 must not rename them.
-keep class app.prism.mobile.** { *; }
-keep class mj.store.prism.** { *; }
-dontwarn app.prism.mobile.**
# JNA and the UniFFI bindings call each other by name from native code (Prism's rules).
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-dontwarn java.awt.**
-keep class * extends com.sun.jna.Structure { *; }
-keep interface * extends com.sun.jna.Library { *; }
-keep interface * extends com.sun.jna.Callback { *; }
# The system's certificate check is found by name from Rust (rustls-platform-verifier).
-keep, includedescriptorclasses class org.rustls.platformverifier.** { *; }
