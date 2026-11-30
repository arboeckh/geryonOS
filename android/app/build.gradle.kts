import java.net.URI
import java.security.MessageDigest
import java.util.zip.ZipInputStream

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "io.github.arboeckh.geryon"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.arboeckh.geryon"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // The speech recogniser ships native code; phones are arm64, the emulator on a Mac too.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

/**
 * Fetches the offline speech model the prayer screen listens with and adds it to the APK's
 * assets, so recognition works with no network and no audio ever leaves the phone.
 */
abstract class FetchSpeechModel : DefaultTask() {
    @get:Input abstract val url: Property<String>
    @get:Input abstract val sha256: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun fetch() {
        val zip = temporaryDir.resolve("model.zip")
        if (!zip.exists() || hash(zip) != sha256.get()) {
            URI(url.get()).toURL().openStream().use { input -> zip.outputStream().use { input.copyTo(it) } }
        }
        check(hash(zip) == sha256.get()) { "Speech model checksum mismatch for ${url.get()}" }

        val root = outputDir.get().asFile.resolve("speech-model")
        root.deleteRecursively()
        ZipInputStream(zip.inputStream().buffered()).use { entries ->
            generateSequence { entries.nextEntry }.filterNot { it.isDirectory }.forEach { entry ->
                // Drop the archive's top-level "vosk-model-…/" folder.
                val out = root.resolve(entry.name.substringAfter('/'))
                check(out.canonicalPath.startsWith(root.canonicalPath)) { "Bad path in model zip: ${entry.name}" }
                out.parentFile.mkdirs()
                out.outputStream().use { entries.copyTo(it) }
            }
        }
    }

    private fun hash(file: File): String =
        MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
}

val fetchSpeechModel = tasks.register<FetchSpeechModel>("fetchSpeechModel") {
    url = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"
    sha256 = "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498"
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(fetchSpeechModel, FetchSpeechModel::outputDir)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    // Offline speech recognition. JNA must be the Android (aar) build.
    implementation(libs.vosk.android) { exclude(group = "net.java.dev.jna") }
    implementation(libs.jna) { artifact { type = "aar" } }
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
}
