import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

val appVersion = libs.versions.appVersion.get()
val appVersionDir = layout.buildDirectory.dir("generated/appVersion/commonMain/kotlin")
val generateAppVersion = tasks.register("generateAppVersion") {
    description = ""
    inputs.property("version", appVersion)
    outputs.dir(appVersionDir)
    doLast {
        val file = appVersionDir.get()
            .file("com/github/rtgitsrc/note/app/AppVersion.kt")
            .asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            package com.github.rtgitsrc.note.app

            internal const val APP_VERSION = "$appVersion"
            """.trimIndent() + "\n",
        )
    }
}

kotlin {
    android {
        namespace = "com.github.rtgitsrc.note.app"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = libs.versions.minSdk.get().toInt()
        androidResources { enable = true }
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(generateAppVersion.map { appVersionDir.get().asFile })
        }
        commonMain.dependencies {
            api(project(":platform"))
            implementation(project(":domain"))
            implementation(project(":data"))
            implementation(project(":ui"))
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.navigation.compose)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.glass)
        }
    }
}
