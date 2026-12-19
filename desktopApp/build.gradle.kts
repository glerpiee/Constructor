import org.gradle.api.file.ArchiveOperations
import javax.inject.Inject

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    jvmToolchain(17)
}

sourceSets {
    main {
        resources.srcDir("../app/src/main/resources")

    }
}

compose.desktop {
    application {
        mainClass = "com.bot.telegram.constructor.desktop.MainKt"
        jvmArgs("--add-exports=java.desktop/com.apple.eawt.event=ALL-UNNAMED")
        nativeDistributions {
            targetFormats(
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Dmg,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Exe,
            )
            packageName = "Constructor"
            packageVersion = "1.2.0"
            description = "BotConstructor — Visual & Code Studio for Telegram Bots"
            copyright = "© 2026 BotConstructor Contributors"
            vendor = "BotConstructor"
            modules(
                "java.instrument", "java.logging", "java.management", "java.naming", "java.net.http",
                "java.prefs", "java.sql", "jdk.accessibility", "jdk.charsets", "jdk.crypto.ec",
                "jdk.localedata", "jdk.unsupported", "jdk.zipfs",
            )
            macOS {
                bundleID = "com.bot.telegram.constructor.desktop"
                iconFile.set(project.file("src/main/resources/AppIcon.icns"))
            }
            windows {
                menuGroup = "BotConstructor"
                // Не менять: ломает обновление поверх существующей установки
                upgradeUuid = "b7d4e2a8-4f1c-49e6-9b3a-8c2d5e7f10a4"
                shortcut = true
                menu = true
                dirChooser = true
                perUserInstall = true
                iconFile.set(project.file("src/main/resources/app_icon.ico"))
            }
        }
    }
}

val windowsNatives = configurations.create("windowsRuntime")

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(compose.materialIconsExtended)
    implementation(libs.gson)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.1")

    windowsNatives("org.jetbrains.skiko:skiko-awt-runtime-windows-x64:0.9.22.2")
    windowsNatives("org.jetbrains.skiko:skiko-awt-runtime-windows-arm64:0.9.22.2")
}

interface InjectedArchiveOps {
    @get:Inject
    val archiveOps: ArchiveOperations
}

val archiveOps = objects.newInstance<InjectedArchiveOps>().archiveOps
val stageDirProvider = layout.buildDirectory.dir("compose/binaries/main/windows/stage")
val winIconSrc = layout.projectDirectory.file("src/main/resources/app_icon.ico")

val packageWindowsJar = tasks.register<Jar>("packageWindowsJar") {
    group = "compose desktop"
    notCompatibleWithConfigurationCache("Bundles Windows Skiko native jars")
    dependsOn(tasks.named("jar"))
    archiveFileName.set("BotConstructor-Windows.jar")
    destinationDirectory.set(stageDirProvider)
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE

    manifest {
        attributes["Main-Class"] = "com.bot.telegram.constructor.desktop.MainKt"
    }

    val mainJar = tasks.named<Jar>("jar").flatMap { it.archiveFile }
    val runtimeCp = configurations.runtimeClasspath
    val winRt = windowsNatives
    from(mainJar.map { archiveOps.zipTree(it) })
    from(runtimeCp.flatMap { it.elements }.map { elems ->
        elems.map { it.asFile }
            .filter { it.name.endsWith(".jar") && !it.name.contains("skiko-awt-runtime-macos") }
            .map { archiveOps.zipTree(it) }
    })
    from(winRt.elements.map { elems ->
        elems.map { it.asFile }.filter { it.name.endsWith(".jar") }.map { archiveOps.zipTree(it) }
    })
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
}

val prepareWindowsLaunchers = tasks.register("prepareWindowsLaunchers") {
    group = "compose desktop"
    dependsOn(packageWindowsJar)
    val outDir = stageDirProvider
    val iconFile = winIconSrc
    inputs.file(iconFile)
    outputs.dir(outDir)
    doLast {
        val dir = outDir.get().asFile
        dir.mkdirs()
        val ico = iconFile.asFile
        if (ico.exists()) ico.copyTo(File(dir, "app_icon.ico"), overwrite = true)

        File(dir, "Constructor.bat").writeText(
            """
            @echo off
            setlocal
            cd /d "%~dp0"
            set "JAVA_BIN=runtime\bin\javaw.exe"
            if not exist "%JAVA_BIN%" (
                for /f "delims=" %%J in ('where javaw 2^>nul') do set "JAVA_BIN=%%J"
            )
            if not exist "%JAVA_BIN%" (
                echo Embedded runtime missing and no system Java found.
                pause
                exit /b 1
            )
            start "" /b "%JAVA_BIN%" -Xms128m -Xmx512m -XX:+UseG1GC -Dskiko.vsync.enabled=false -jar "BotConstructor-Windows.jar"
            """.trimIndent().replace("\n", "\r\n"),
            Charsets.UTF_8
        )

        File(dir, "Constructor-LowSpec-Software.bat").writeText(
            """
            @echo off
            setlocal
            cd /d "%~dp0"
            set "JAVA_BIN=runtime\bin\javaw.exe"
            if not exist "%JAVA_BIN%" set "JAVA_BIN=javaw"
            start "" /b "%JAVA_BIN%" -Xms128m -Xmx384m -XX:+UseG1GC -Dskiko.renderApi=SOFTWARE -Dskiko.vsync.enabled=false -jar "BotConstructor-Windows.jar" --software
            """.trimIndent().replace("\n", "\r\n"),
            Charsets.UTF_8
        )

        File(dir, "Constructor.vbs").writeText(
            """
            Set fso = CreateObject("Scripting.FileSystemObject")
            Set sh = CreateObject("WScript.Shell")
            dir = fso.GetParentFolderName(WScript.ScriptFullName)
            sh.CurrentDirectory = dir
            javaBin = dir & "\runtime\bin\javaw.exe"
            If Not fso.FileExists(javaBin) Then javaBin = "javaw"
            sh.Run Chr(34) & javaBin & Chr(34) & " -Xms128m -Xmx512m -XX:+UseG1GC -Dskiko.vsync.enabled=false -jar " & Chr(34) & dir & "\BotConstructor-Windows.jar" & Chr(34), 0, False
            """.trimIndent().replace("\n", "\r\n"),
            Charsets.UTF_8
        )

        File(dir, "Create-Desktop-Shortcut.vbs").writeText(
            """
            Set fso = CreateObject("Scripting.FileSystemObject")
            Set sh = CreateObject("WScript.Shell")
            dir = fso.GetParentFolderName(WScript.ScriptFullName)
            lnkPath = sh.SpecialFolders("Desktop") & "\Constructor 1.2.lnk"
            Set lnk = sh.CreateShortcut(lnkPath)
            javaBin = dir & "\runtime\bin\javaw.exe"
            If Not fso.FileExists(javaBin) Then javaBin = "javaw"
            lnk.TargetPath = javaBin
            lnk.Arguments = "-Xms128m -Xmx512m -XX:+UseG1GC -Dskiko.vsync.enabled=false -jar " & Chr(34) & dir & "\BotConstructor-Windows.jar" & Chr(34)
            lnk.WorkingDirectory = dir
            lnk.IconLocation = dir & "\app_icon.ico"
            lnk.Save
            MsgBox "Ярлык Constructor 1.2 создан на рабочем столе!", 64, "Constructor 1.2"
            """.trimIndent().replace("\n", "\r\n"),
            Charsets.UTF_8
        )

        File(dir, "README-Windows.txt").writeText(
            """
            Constructor 1.2 - Standalone Windows x64 Portable Edition (Java Embedded)
            ==========================================================================
            Ничего скачивать и устанавливать НЕ нужно (Java 21 JRE уже внутри папки runtime\).

            1. Распакуйте этот архив в любую папку (например C:\Constructor).
            2. Запустите Constructor.vbs (тихий запуск без окна консоли) или Constructor.bat.
            3. Чтобы создать ярлык с иконкой на Рабочем столе, запустите Create-Desktop-Shortcut.vbs.
            4. Для старого/слабого ПК или виртуальной машины запустите Constructor-LowSpec-Software.bat.
            """.trimIndent().replace("\n", "\r\n"),
            Charsets.UTF_8
        )
    }
}

val winJreCache = File(System.getProperty("user.home"), ".gradle/caches/botconstructor-win-jre/runtime")

val packageWindowsBundle = tasks.register<Zip>("packageWindowsBundle") {
    group = "compose desktop"
    dependsOn(prepareWindowsLaunchers)
    archiveFileName.set("Constructor-Windows-Standalone.zip")
    destinationDirectory.set(layout.buildDirectory.dir("compose/binaries/main/windows"))
    from(stageDirProvider)
    if (winJreCache.exists()) {
        from(winJreCache) {
            into("runtime")
        }
    }
}

// Keep the original, separate jars so service descriptors and multi-release classes remain intact.
val macNatives by configurations.creating { isTransitive = false }
dependencies {
    macNatives("org.jetbrains.skiko:skiko-awt-runtime-macos-x64:0.9.22.2")
    macNatives("org.jetbrains.skiko:skiko-awt-runtime-macos-arm64:0.9.22.2")
    testImplementation(libs.junit)
}
tasks.register<Sync>("stageInstallers") {
    group = "compose desktop"
    dependsOn(tasks.named("jar"))
    into(layout.buildDirectory.dir("installers"))
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    into("lib") {
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        from(tasks.named<Jar>("jar").flatMap { it.archiveFile })
        from(configurations.runtimeClasspath) { exclude("skiko-awt-runtime-*") }
    }
    into("natives") {
        from(windowsNatives) { include("skiko-awt-runtime-windows-*.jar") }
        from(macNatives)
    }
}
