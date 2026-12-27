import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.1.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.21"
    id("org.jetbrains.compose") version "1.8.2"
}

/**
 * PHOENIXA for Windows version X.Y.Z (each part 0-9: 1.0.9 → 1.1.0 … 1.9.9 → 2.0.0) and build number.
 * Every build on GitHub gets the next version by itself, so a new installer always updates the
 * installed PHOENIXA (Windows only updates when the version number goes up).
 */
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0) + 100
val appVersion = "${buildNumber / 100}.${(buildNumber / 10) % 10}.${buildNumber % 10}"

group = "org.phoenicx.nova"
version = appVersion

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.desktop.windows_x64)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(compose.animation)
    implementation(compose.foundation)

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.json:json:20250517")

    // Pictures (posters, backdrops) with a memory and disk cache
    implementation("io.coil-kt.coil3:coil-compose:3.2.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.2.0")
    // Frosted-glass bars
    implementation("dev.chrisbanes.haze:haze:1.2.2")
    // Player: libVLC (bundled with the app) plays every format directly: HEVC, AV1, HDR, DTS, TrueHD…
    implementation("uk.co.caprica:vlcj:4.8.3")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.addAll(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.ui.ExperimentalComposeUiApi",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "-opt-in=androidx.compose.animation.ExperimentalAnimationApi",
            "-opt-in=androidx.compose.animation.ExperimentalSharedTransitionApi",
        )
    }
}
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

// Version shown in Settings → About and sent to the server's Devices page
val genDir = layout.buildDirectory.dir("generated/version")
val genVersion by tasks.registering {
    val out = genDir
    inputs.property("v", appVersion)
    inputs.property("b", buildNumber)
    outputs.dir(out)
    doLast {
        val f = out.get().file("org/phoenicx/nova/BuildInfo.kt").asFile
        f.parentFile.mkdirs()
        f.writeText(
            "package org.phoenicx.nova\n\nobject BuildInfo {\n" +
                "    const val VERSION = \"$appVersion\"\n" +
                "    const val BUILD = $buildNumber\n}\n"
        )
    }
}
sourceSets.main { kotlin.srcDir(genDir) }
tasks.named("compileKotlin") { dependsOn(genVersion) }

compose.desktop {
    application {
        mainClass = "org.phoenicx.nova.MainKt"
        jvmArgs += listOf("-Xmx1536m", "-Dsun.java2d.uiScale.enabled=true", "-Dfile.encoding=UTF-8")
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "PHOENIXA"
            packageVersion = appVersion
            description = "PHOENIXA - a cinematic Jellyfin client"
            vendor = "Hanson D"
            copyright = "© 2026 Hanson D (phoenicx.org)"
            // The libVLC player files are put in here by the build workflow
            appResourcesRootDir.set(project.layout.projectDirectory.dir("appResources"))
            modules("java.net.http", "java.sql", "jdk.unsupported", "java.naming", "jdk.crypto.ec", "java.management", "jdk.localedata")
            windows {
                iconFile.set(project.file("src/main/resources/icons/phoenixa.ico"))
                menuGroup = "PHOENIXA"
                shortcut = true
                menu = true
                // Always into your own AppData folder on C: (installing for one user on another drive makes Windows Installer fail with "Could not set file security… Error 5")
                dirChooser = false
                perUserInstall = true
                upgradeUuid = "6f2b3d0e-8a1c-4c5e-9b7a-2d4f1e8c7a90"
            }
        }
        buildTypes.release.proguard { isEnabled.set(false) }
    }
}

/** Downloads every library once (used to fill the offline build cache) */
tasks.register("resolveAll") {
    doLast {
        configurations.filter { it.isCanBeResolved }.forEach { c -> runCatching { c.resolve() } }
    }
}
