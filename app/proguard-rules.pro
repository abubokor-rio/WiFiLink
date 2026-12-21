# ViewModels are created reflectively by ViewModelProvider.
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>();
}

# Keep generic signatures used by AndroidX/Material widgets.
-keepattributes Signature
-keepattributes *Annotation*
