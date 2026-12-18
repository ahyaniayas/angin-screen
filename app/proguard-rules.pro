# Keep JNI callback interface (called from native code)
-keep class io.github.ahyaniayas.anginscreen.bridge.RaopCallbackHandler { *; }
-keep class * implements io.github.ahyaniayas.anginscreen.bridge.RaopCallbackHandler { *; }
-keep class io.github.ahyaniayas.anginscreen.bridge.LogListener { *; }
-keep class * implements io.github.ahyaniayas.anginscreen.bridge.LogListener { *; }

# Keep NativeBridge native methods
-keep class io.github.ahyaniayas.anginscreen.bridge.NativeBridge { *; }
