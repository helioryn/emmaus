import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.2.21"
    id("org.jetbrains.compose") version "1.9.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21"
}

group = "com.btaylor.emmaus"
version = "1.0.6"

repositories {
    google()
    mavenCentral()
    maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.xerial:sqlite-jdbc:3.55.0.0")
    implementation("org.json:json:20260814")
    testImplementation(kotlin("test"))
}

val sharedDataDir = layout.buildDirectory.dir("generated/shared-data")
val syncSharedData = tasks.register<Sync>("syncSharedData") {
    from("../android/app/src/main/java") {
        include(
            "com/btaylor/emmaus/data/Models.kt",
            "com/btaylor/emmaus/data/Morphology.kt",
            "com/btaylor/emmaus/data/Plans.kt",
            "com/btaylor/emmaus/data/SearchQuery.kt",
            "com/btaylor/emmaus/data/Sermons.kt",
            "com/btaylor/emmaus/data/StrongsSearch.kt",
            "com/btaylor/emmaus/data/Trail.kt",
            "com/btaylor/emmaus/data/NoteSearch.kt",
            "com/btaylor/emmaus/data/VerseCardSpec.kt",
            "com/btaylor/emmaus/data/NoteExport.kt",
            "com/btaylor/emmaus/data/Handout.kt",
            "com/btaylor/emmaus/data/BookIntros.kt"
        )
    }
    into(sharedDataDir)
}

sourceSets {
    main {
        kotlin.srcDir(sharedDataDir)
    }
}

tasks.named("compileKotlin") {
    dependsOn(syncSharedData)
}

compose.desktop {
    application {
        mainClass = "com.btaylor.emmaus.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Deb, TargetFormat.Rpm, TargetFormat.AppImage)
            packageName = "Emmaus"
            packageVersion = "1.0.6"
            description = "A free, offline study Bible"
            vendor = "Helioryn"
        }
    }
}
