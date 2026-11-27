package com.screentime.convention

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        with(project) {
            pluginManager.apply("com.android.library")
            pluginManager.apply("org.jetbrains.kotlin.android")
            pluginManager.apply("org.jetbrains.kotlin.ksp")
            pluginManager.apply("com.google.dagger.hilt")
            pluginManager.apply("androidx.room")

            configure<com.android.build.api.dsl.LibraryExtension> {
                namespace = "com.screentime.${project.name.replace(":", ".")}"
                compileSdk = 35

                defaultConfig {
                    minSdk = 26
                    targetSdk = 35
                    versionCode = 1
                    versionName = "1.0.0"

                    // KSP para Hilt e Room
                    ksp {
                        arg("room.schemaLocation", "$projectDir/schemas")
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
                // Libs do catálogo centralizado (libs.xxx)
                val libs = project.extensions.getByType<org.gradle.api.plugins.VersionCatalogsExtension>().named("libs")

                // AndroidX Core
                add("implementation", libs.findLibrary("androidx-core")!!)

                // Lifecycle & ViewModel
                add("implementation", libs.findLibrary("androidx-lifecycle")!!)

                // Room
                add("implementation", libs.findLibrary("androidx-room")!!)
                add("ksp", libs.findLibrary("room-compiler")!!)
                add("testImplementation", libs.findLibrary("room-testing")!!)

                // Hilt
                add("implementation", libs.findLibrary("hilt-android")!!)
                add("ksp", libs.findLibrary("hilt-compiler")!!)

                // Coroutines
                add("implementation", libs.findLibrary("coroutines-android")!!)

                // Serialization
                add("implementation", libs.findLibrary("serialization-json")!!)

                // Testing
                add("testImplementation", libs.findLibrary("junit")!!)
                add("testImplementation", libs.findLibrary("mockk")!!)
                add("testImplementation", libs.findLibrary("coroutines-test")!!)
            }
        }
    }
}