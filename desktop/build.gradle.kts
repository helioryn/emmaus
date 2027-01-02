import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.5.0"
    id("org.jetbrains.compose") version "1.13.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
}

group = "com.btaylor.emmaus"
version = "1.3.1"

val appVersion = version.toString()

repositories {
    google()
    mavenCentral()
    maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.xerial:sqlite-jdbc:3.55.0.0")
    implementation("org.json:json:20261213")
    // Apache PDFBox 2.0.x (Apache-2.0): headless PDF writing for chapter handouts.
    // 2.0 avoids the optional BouncyCastle jars 3.x requires (about 4.4 MB total).
    implementation("org.apache.pdfbox:pdfbox:2.0.37")
    testImplementation(kotlin("test"))
}

val sharedDataDir = layout.buildDirectory.dir("generated/shared-data")
val syncSharedData = tasks.register<Sync>("syncSharedData") {
    from("../android/app/src/main/java") {
        include(
            "com/btaylor/emmaus/audio/ReadingSpeed.kt",
            "com/btaylor/emmaus/data/Models.kt",
            "com/btaylor/emmaus/data/CommentaryCatalog.kt",
            "com/btaylor/emmaus/data/Morphology.kt",
            "com/btaylor/emmaus/data/Plans.kt",
            "com/btaylor/emmaus/data/SearchQuery.kt",
            "com/btaylor/emmaus/data/Support.kt",
            "com/btaylor/emmaus/data/Sermons.kt",
            "com/btaylor/emmaus/data/SermonNotes.kt",
            "com/btaylor/emmaus/data/ReferenceParser.kt",
            "com/btaylor/emmaus/data/StrongsSearch.kt",
            "com/btaylor/emmaus/data/Trail.kt",
            "com/btaylor/emmaus/data/NoteSearch.kt",
            "com/btaylor/emmaus/data/VerseCardSpec.kt",
            "com/btaylor/emmaus/data/NoteExport.kt",
            "com/btaylor/emmaus/data/Handout.kt",
            "com/btaylor/emmaus/data/BookIntros.kt",
            "com/btaylor/emmaus/data/Paths.kt",
            "com/btaylor/emmaus/data/Milestones.kt",
            "com/btaylor/emmaus/data/PackCatalog.kt",
            "com/btaylor/emmaus/data/UrlPolicy.kt",
            "com/btaylor/emmaus/data/Threads.kt",
            "com/btaylor/emmaus/data/PassageHistory.kt",
            "com/btaylor/emmaus/data/CatchUp.kt",
            "com/btaylor/emmaus/data/ThematicPlans.kt",
            "com/btaylor/emmaus/data/FirstRunLanguage.kt",
            "com/btaylor/emmaus/data/SyncDiff3.kt",
            "com/btaylor/emmaus/data/SyncDoc.kt",
            "com/btaylor/emmaus/data/SyncCrypto.kt",
            "com/btaylor/emmaus/data/SyncStore.kt",
            "com/btaylor/emmaus/data/NearbySync.kt"
        )
    }
    into(sharedDataDir)
}

val generatedVersionDir = layout.buildDirectory.dir("generated/app-version")
val generateVersionSource = tasks.register("generateVersionSource") {
    inputs.property("version", appVersion)
    outputs.dir(generatedVersionDir)
    doLast {
        val file = generatedVersionDir.get()
            .file("com/btaylor/emmaus/desktop/AppVersion.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            |package com.btaylor.emmaus.desktop
            |
            |/** Generated from the Gradle app version; do not edit by hand. */
            |internal object AppVersion {
            |    const val VERSION = "$appVersion"
            |}
            |""".trimMargin()
        )
    }
}

sourceSets {
    main {
        kotlin.srcDir(sharedDataDir)
        kotlin.srcDir(generatedVersionDir)
    }
}

tasks.named("compileKotlin") {
    dependsOn(syncSharedData, generateVersionSource)
}

// Ship the repository's Git LFS library inside every desktop distribution.
// A fresh clone must have run `git lfs pull`; fail packaging if it did not.
tasks.named<org.gradle.language.jvm.tasks.ProcessResources>("processResources") {
    val bibleDb = rootProject.file("../Resources/bible.db")
    inputs.file(bibleDb)
    doFirst {
        require(bibleDb.isFile) { "Missing Resources/bible.db. Run git lfs pull before packaging Emmaus." }
        val signature = bibleDb.inputStream().use { input -> ByteArray(16).also { input.read(it) } }
        require(String(signature, Charsets.US_ASCII).startsWith("SQLite format 3\u0000")) {
            "Resources/bible.db is a Git LFS pointer or invalid file. Run git lfs pull before packaging Emmaus."
        }
    }
    from(bibleDb) {
        into("")
        rename { "bible.db" }
    }
}

compose.desktop {
    application {
        mainClass = "com.btaylor.emmaus.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Deb, TargetFormat.Rpm, TargetFormat.Msi)
            packageName = "Emmaus"
            packageVersion = appVersion
            description = "A free, offline study Bible"
            vendor = "Helioryn"
            // java.sql backs JDBC (sqlite-jdbc) and java.net.http fetches the
            // Bible library on first run; neither is in jpackage's defaults.
            modules("java.sql", "java.net.http")
            linux {
                // Rounded-tile PNG (512px): jpackage puts it at
                // /opt/emmaus/lib/Emmaus.png for the .desktop launcher, and
                // the AppImage script uses docs/play/icon-512.png (same art).
                iconFile.set(project.file("src/main/resources/icon.png"))
            }
            macOS {
                iconFile.set(project.file("../Resources/AppIcon.icns"))
            }
            windows {
                // Multi-size .ico (16..256): MSI installer, Start menu and
                // desktop shortcut icons. Generated by tools/make_icons.py.
                iconFile.set(project.file("src/main/resources/icon.ico"))
                // Stable MSI UpgradeCode (do not change): newer builds upgrade
                // an existing install instead of sitting beside it.
                upgradeUuid = "b66fa6bf-64c5-547e-95c4-536eed580c2c"
                menuGroup = "Emmaus"
                shortcut = true
                // Per-machine install (C:\Program Files\Emmaus, the jpackage
                // MSI default). jpackage's per-user MSI would install into
                // %LOCALAPPDATA%\Emmaus, the same folder the app uses for user
                // data (bible.db, packs, user.json) via DesktopPlatform.
                perUserInstall = false
            }
        }
    }
}
