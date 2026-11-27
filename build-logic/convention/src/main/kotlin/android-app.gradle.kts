package com.screentime.convention

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

class AndroidAppConventionPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        with(project) {
            pluginManager.apply("com.android.application")
            pluginManager.apply("org.jetbrains.kotlin.android")
            pluginManager.apply("org.jetbrains.kotlin.ksp")
            pluginManager.apply("com.google.dagger.hilt")
            pluginManager.apply("androidx.room")

            configure<com.android.build.api.dsl.ApplicationExtension> {
                namespace = "com.screentime.app"
                compileSdk = 35

                defaultConfig {
                    applicationId = "com.screentime.app"
                    minSdk = 26
                    targetSdk = 35
                    versionCode = 1
                    versionName = "1.0.0"

                    // Hilt test runner
                    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

                    // KSP args
                    ksp {
                        arg("room.schemaLocation", "$projectDir/schemas")
                    }
                }

                signingConfigs {
                    create("release") {
                        val storeFile = rootProject.file(localProperties["storeFile"] ?: "")
                        if (storeFile.exists()) {
                            storeFilePath = storeFile.absolutePath
                            storePassword = localProperties["storePassword"]
                            keyAlias = localProperties["keyAlias"]
                            keyPassword = localProperties["keyPassword"]
                        }
                    }
                }

                buildTypes {
                    getByName("debug") {
                        isDebuggable = true
                        applicationIdSuffix = ".debug"
                        versionNameSuffix = "-debug"
                    }
                    getByName("release") {
                        isMinifyEnabled = true
                        isShrinkResources = true
                        proguardFiles(
                            getDefaultProguardFile("proguard-android-optimize.txt"),
                            "proguard-rules.pro"
                        )
                        signingConfig = signingConfigs.getByName("release")
                    }
                }

                compileOptions {
                    sourceCompatibility = JavaVersion.VERSION_17
                    targetCompatibility = JavaVersion.VERSION_17
                }

                kotlinOptions {
                    jvmTarget = "17"
                    freeCompilerArgs += listOf(
                        "-Xopt-in=kotlin.RequiresOptIn",
                        "-Xopt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
                        "-Xopt-in=androidx.lifecycle.ExperimentalLifecycleApi",
                        "-Xopt-in=androidx.compose.material3.ExperimentalMaterial3Api",
                        "-Xopt-in=androidx.datastore.ExperimentalDataStoreApi"
                    )
                }

                buildFeatures {
                    compose = true
                    viewBinding = false
                }

                composeOptions {
                    kotlinCompilerExtensionVersion = "1.5.14"
                }

                packagingOptions {
                    resources {
                        excludes += listOf(
                            "META-INF/DEPENDENCIES",
                            "META-INF/LICENSE",
                            "META-INF/LICENSE.txt",
                            "META-INF/NOTICE",
                            "META-INF/NOTICE.txt"
                        )
                    }
                }
            }

            dependencies {
                val libs = project.extensions.getByType<org.gradle.api.plugins.VersionCatalogsExtension>().named("libs")

                // AndroidX Core & Activity
                add("implementation", libs.findLibrary("androidx-core")!!)
                add("implementation", libs.findLibrary("androidx-activity")!!)

                // Lifecycle & ViewModel
                add("implementation", libs.findLibrary("androidx-lifecycle")!!)

                // Navigation
                add("implementation", libs.findLibrary("androidx-navigation")!!)

                // Room
                add("implementation", libs.findLibrary("androidx-room")!!)
                add("ksp", libs.findLibrary("room-compiler")!!)
                add("testImplementation", libs.findLibrary("room-testing")!!)

                // DataStore
                add("implementation", libs.findLibrary("androidx-datastore")!!)

                // WorkManager
                add("implementation", libs.findLibrary("androidx-work")!!)

                // Compose & Material3
                add("implementation", libs.findLibrary("compose")!!)

                // Hilt
                add("implementation", libs.findLibrary("hilt-android")!!)
                add("ksp", libs.findLibrary("hilt-compiler")!!)
                add("implementation", libs.findLibrary("hilt-navigation-compose")!!)

                // Coil (Image Loading)
                add("implementation", libs.findLibrary("coil")!!)

                // Vico Charts
                add("implementation", libs.findLibrary("vico")!!)

                // Coroutines & Serialization
                add("implementation", libs.findLibrary("coroutines-android")!!)
                add("implementation", libs.findLibrary("serialization-json")!!)

                // Testing
                add("testImplementation", libs.findLibrary("junit")!!)
                add("testImplementation", libs.findLibrary("mockk")!!)
                add("testImplementation", libs.findLibrary("coroutines-test")!!)
                add("androidTestImplementation", libs.findLibrary("androidx-test-core")!!)
                add("androidTestImplementation", libs.findLibrary("androidx-test-runner")!!)
                add("androidTestImplementation", libs.findLibrary("androidx-test-rules")!!)
                add("androidTestImplementation", libs.findLibrary("androidx-test-ext-junit")!!)
                add("androidTestImplementation", libs.findLibrary("espresso-core")!!)
                add("androidTestImplementation", libs.findLibrary("espresso-contrib")!!)
                add("androidTestImplementation", libs.findLibrary("espresso-intents")!!)
                add("androidTestImplementation", libs.findLibrary("truth")!!)
                add("androidTestImplementation", libs.findLibrary("robolectric")!!)
                add("androidTestImplementation", libs.findLibrary("compose-test")!!)
                add("androidTestImplementation", libs.findLibrary("compose-ui-test-junit4")!!)
                add("kspAndroidTest", libs.findLibrary("hilt-compiler")!!)
                add("kspAndroidTest", libs.findLibrary("room-compiler")!!)
            }
        }
    }
}