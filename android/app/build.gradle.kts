import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// A values-<qualifier> folder is a UI locale when it is either a two-letter
// language code with an optional two-letter region (values-es,
// values-es-rMX) or a BCP 47 tag (values-b+zh+Hans, values-b+es+419).
// Three-letter language codes need the b+ form in Android resources, and
// UI-mode qualifiers such as values-car or values-day are not locales.
fun isUiLocaleQualifier(qualifier: String): Boolean =
    Regex("^(?:b\\+[a-z]{2,3}(?:\\+(?:[A-Za-z]{4}|[A-Z]{2}|[0-9]{3}|[A-Za-z0-9]{4,8}))*|[a-z]{2}(?:-r[A-Z]{2})?)$").matches(qualifier)

// Package English plus any UI locale resource folder under res
// (values-<locale>/strings.xml), while still stripping unused AndroidX
// library locales.
val uiLocaleFilters: List<String> = buildList {
    add("en")
    file("src/main/res").listFiles()?.forEach { dir ->
        val qualifier = dir.name.removePrefix("values-")
        if (dir.isDirectory && dir.name.startsWith("values-") && isUiLocaleQualifier(qualifier)) {
            add(qualifier)
        }
    }
}.distinct()

// Play upload key. Kept out of the repository; see tools/make-upload-key.sh.
val uploadPropsFile = rootProject.file("keystore.properties")
val uploadProps = Properties().apply {
    if (uploadPropsFile.exists()) uploadPropsFile.inputStream().use { load(it) }
}
val hasUploadKey = uploadPropsFile.exists()

// The sideload key lives outside the repository. When it is present, debug
// and release builds share it, so installing one over the other is an
// upgrade rather than a signature mismatch. CI writes the keystore from the
// EMMAUS_TESTING_KEYSTORE_BASE64 secret for release builds; dry runs and
// local builds without the keystore fall back to Gradle's debug signing.
val testKeystore = rootProject.file("emmaus-testing.jks")
val hasTestKeystore = testKeystore.exists()
val playUpload = providers.gradleProperty("playUpload").isPresent && hasUploadKey

// Release passwords may come from Gradle properties (-P) or the environment;
// debug builds keep the historical local fallback so adb upgrades still work.
val releaseKeystorePassword = providers.gradleProperty("EMMAUS_KEYSTORE_PASSWORD")
    .orElse(providers.environmentVariable("EMMAUS_KEYSTORE_PASSWORD"))
val releaseKeyAlias = providers.gradleProperty("EMMAUS_KEY_ALIAS")
    .orElse(providers.environmentVariable("EMMAUS_KEY_ALIAS"))
val releaseKeyPassword = providers.gradleProperty("EMMAUS_KEY_PASSWORD")
    .orElse(providers.environmentVariable("EMMAUS_KEY_PASSWORD"))

if (hasTestKeystore && !playUpload) {
    gradle.taskGraph.whenReady {
        val wantsRelease = allTasks.any { task ->
            task.project == project &&
                Regex("^(assemble|bundle|package|sign|install).*Release").matches(task.name)
        }
        if (wantsRelease &&
            (releaseKeystorePassword.orNull.isNullOrBlank() || releaseKeyPassword.orNull.isNullOrBlank())
        ) {
            throw GradleException(
                "EMMAUS_KEYSTORE_PASSWORD and EMMAUS_KEY_PASSWORD are required to sign a release build. " +
                    "Set them in the environment or as Gradle properties; there is no default release password."
            )
        }
    }
}

android {
    namespace = "com.btaylor.emmaus"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.btaylor.emmaus"
        minSdk = 26
        targetSdk = 37
        versionCode = 12
        versionName = "1.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        localeFilters += uiLocaleFilters
    }

    signingConfigs {
        if (hasTestKeystore) {
            // Debug builds keep the historical local fallback so a developer can
            // install over an existing build without passing passwords.
            create("testingDebug") {
                storeFile = testKeystore
                storePassword = releaseKeystorePassword.getOrElse("emmaus-testing")
                keyAlias = releaseKeyAlias.getOrElse("emmaus")
                keyPassword = releaseKeyPassword.getOrElse("emmaus-testing")
            }
            // Release builds must receive the keystore passwords explicitly
            // (environment or Gradle properties); there is no default password.
            create("testingRelease") {
                storeFile = testKeystore
                storePassword = releaseKeystorePassword.orNull
                keyAlias = releaseKeyAlias.getOrElse("emmaus")
                keyPassword = releaseKeyPassword.orNull
            }
        }
        if (hasUploadKey) {
            create("upload") {
                storeFile = rootProject.file(uploadProps.getProperty("storeFile"))
                storePassword = uploadProps.getProperty("storePassword")
                keyAlias = uploadProps.getProperty("keyAlias")
                keyPassword = uploadProps.getProperty("keyPassword")
            }
        }
    }

    // The sideload APK keeps the testing key so existing installs upgrade. The
    // Play bundle uses the upload key when you ask for it:
    //   ./gradlew :app:bundleRelease -PplayUpload
    buildTypes {
        debug {
            if (hasTestKeystore) signingConfig = signingConfigs.getByName("testingDebug")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            val config = when {
                playUpload -> signingConfigs.getByName("upload")
                hasTestKeystore -> signingConfigs.getByName("testingRelease")
                else -> null
            }
            if (config != null) signingConfig = config
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20261213")
    testImplementation("org.xerial:sqlite-jdbc:3.55.0.0")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation("androidx.test:rules:1.6.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
