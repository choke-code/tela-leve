package com.screentime.convention

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

class BuildLogicConventionPlugin : Plugin<Project> {
    override fun apply(project: Project) {
        with(project) {
            pluginManager.apply("kotlin-dsl")

            repositories {
                gradlePluginPortal()
                google()
                mavenCentral()
            }

            dependencies {
                implementation(gradleApi())
                implementation("com.android.tools.build:gradle:8.6.0")
                implementation("org.jetbrains.kotlin:kotlin-gradle-plugin:2.0.20")
                implementation("com.google.dagger:hilt-android-gradle-plugin:2.51.1")
                implementation("androidx.room:room-compiler:2.6.1")
            }
        }
    }
}