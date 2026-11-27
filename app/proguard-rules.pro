# ProGuard/R8 rules for Screen Time Control

# Keep Hilt generated code
-keep class dagger.hilt.** { *; }
-keep class com.screentime.app.**_HiltComponents { *; }

# Keep Room entities and DAOs
-keep class com.screentime.core.domain.model.** { *; }
-keep class com.screentime.core.database.dao.** { *; }
-keep class com.screentime.core.database.AppDatabase { *; }

# Keep Kotlin serialization
-keep class kotlinx.serialization.** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.Serializable *;
}

# Keep Vico charts
-keep class com.patrykpolewicz.vico.** { *; }

# Keep Coil
-keep class io.coil.** { *; }

# Keep Hilt ViewModels
-keep class androidx.hilt.navigation.compose.** { *; }

# Keep WorkManager
-keep class androidx.work.** { *; }

# Keep DataStore
-keep class androidx.datastore.** { *; }

# Keep Compose
-keep class androidx.compose.** { *; }

# Keep Material3
-keep class androidx.compose.material3.** { *; }

# Keep Navigation
-keep class androidx.navigation.** { *; }

# Keep Lifecycle
-keep class androidx.lifecycle.** { *; }

# Keep Coroutines
-keep class kotlinx.coroutines.** { *; }

# Keep app classes
-keep class com.screentime.app.** { *; }
-keep class com.screentime.feature.** { *; }
-keep class com.screentime.core.** { *; }

# Prevent obfuscation of resource names
-keepclassmembers class **.R$* {
    public static <fields>;
}

# Keep annotation processors
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Optimize
-optimizations !code/simplification/arithmetic