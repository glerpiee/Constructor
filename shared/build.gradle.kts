import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    jvmToolchain(17)
    android {
        namespace = "com.bot.telegram.constructor.shared"
        compileSdk = 37
        minSdk = 29
        compilerOptions { jvmTarget.set(JvmTarget.JVM_11) }
    }
    jvm("desktop")
    sourceSets {
        commonMain.dependencies {
            api(compose.runtime)
            api(compose.foundation)
            api("org.jetbrains.compose.material3:material3:1.10.0-alpha05")
            api(compose.materialIconsExtended)
            api(compose.ui)
            implementation(compose.components.uiToolingPreview)
            implementation(compose.components.resources)
            api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
        }
        val jvmSharedMain by creating {
            dependsOn(commonMain.get())
            dependencies { api(libs.gson) }
        }
        androidMain {
            dependsOn(jvmSharedMain)
            dependencies { implementation("androidx.documentfile:documentfile:1.1.0"); implementation(libs.androidx.activity.compose) }
        }
        val desktopMain by getting {
            dependsOn(jvmSharedMain)
            dependencies { implementation(compose.desktop.common) }
        }
        val desktopTest by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation("org.jetbrains.compose.ui:ui-test-junit4-desktop:1.9.3")
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
        }
    }
}

compose.resources {
    publicResClass = false
    packageOfResClass = "com.bot.telegram.constructor.resources"
    generateResClass = always
}
