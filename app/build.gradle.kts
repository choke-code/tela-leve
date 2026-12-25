plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

android {
    namespace = "com.screentime.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.screentime.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 17
        versionName = "1.0.17"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    /*
     * Assinatura estavel do CI: o caminho do keystore vem por variavel de
     * ambiente (preenchida a partir de um secret). Sem isso, cada execucao do
     * GitHub Actions criava um debug.keystore aleatorio e o "instalar por cima"
     * falhava com INSTALL_FAILED_UPDATE_INCOMPATIBLE -- o usuario tinha que
     * desinstalar e perdia os dados.
     */
    val stableKeystore = System.getenv("SCREENTIME_KEYSTORE")
    if (stableKeystore != null && file(stableKeystore).exists()) {
        signingConfigs {
            create("stable") {
                storeFile = file(stableKeystore)
                storePassword = System.getenv("SCREENTIME_KEYSTORE_PASSWORD") ?: "android"
                keyAlias = System.getenv("SCREENTIME_KEY_ALIAS") ?: "androiddebugkey"
                keyPassword = System.getenv("SCREENTIME_KEY_PASSWORD") ?: "android"
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            // No CI a chave de assinatura vem de SCREENTIME_KEYSTORE (secret do
            // GitHub). Sem ela cai no debug.keystore local, como sempre.
            signingConfigs.findByName("stable")?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:domain"))
    implementation(project(":core:database"))
    implementation(project(":core:data"))
    implementation(project(":core:ui"))
    implementation(project(":feature:apps"))
    implementation(project(":feature:sites"))
    implementation(project(":feature:blocking"))
    implementation(project(":feature:statistics"))
    implementation(project(":feature:settings"))

    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-text")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.foundation:foundation-layout")
    implementation("androidx.compose.material3:material3:1.4.0-alpha17")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.appcompat:appcompat:1.7.0")
    
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.4")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("com.google.dagger:hilt-android:2.52")
    ksp("com.google.dagger:hilt-compiler:2.52")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
}
