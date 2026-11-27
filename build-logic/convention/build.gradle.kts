plugins {
    `kotlin-dsl`
}

repositories {
    gradlePluginPortal()
    google()
    mavenCentral()
}

dependencies {
    // Para o plugin android-library
    implementation(gradleApi())
    implementation("com.android.tools.build:gradle:8.6.0")
    implementation("org.jetbrains.kotlin:kotlin-gradle-plugin:2.0.20")
    implementation("com.google.dagger:hilt-android-gradle-plugin:2.51.1")
    implementation("androidx.room:room-compiler:2.6.1")
}