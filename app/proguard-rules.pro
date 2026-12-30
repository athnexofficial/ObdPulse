# Keep OBD models, Coroutines, and ViewModel reflection constructors for release builds
-keepclassmembers class com.obdpulse.app.model.** { *; }
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    <init>(android.app.Application);
}
-keep class com.obdpulse.app.ui.MainViewModel { *; }
