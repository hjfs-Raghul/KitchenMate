# R8 rules for the optimised ("fast") build.
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod, RuntimeVisibleAnnotations
-keep class com.provincy.grocery.data.local.** { *; }

# kotlinx-serialization: keep generated serializers and companions of our @Serializable classes (backup, settings).
-keepclassmembers class com.provincy.grocery.** { *** Companion; }
-keepclasseswithmembers class com.provincy.grocery.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.provincy.grocery.**$$serializer { *; }
-dontnote kotlinx.serialization.**

# WorkManager creates workers by class name; the manifest receivers are kept automatically.
-keep class * extends androidx.work.ListenableWorker { <init>(...); }
-keep class com.provincy.grocery.core.notifications.** { *; }

# Enum names are stored in the database and in backups.
-keepclassmembers enum com.provincy.grocery.** { *; }

-dontwarn com.google.mlkit.**
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**
