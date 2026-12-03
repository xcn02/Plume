-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*

-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keep,includedescriptorclasses class com.example.data.model.** { *; }
-keep,includedescriptorclasses class com.example.data.sync.** { *; }
-keep,includedescriptorclasses class com.example.ui.components.RichSpan { *; }
