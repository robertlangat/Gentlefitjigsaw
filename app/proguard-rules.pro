# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.gentlefit.jigsaw.**$$serializer { *; }
-keepclassmembers class com.gentlefit.jigsaw.** { *** Companion; }
-keepclasseswithmembers class com.gentlefit.jigsaw.** { kotlinx.serialization.KSerializer serializer(...); }

# WorkManager workers are instantiated reflectively
-keep class * extends androidx.work.ListenableWorker { <init>(...); }
