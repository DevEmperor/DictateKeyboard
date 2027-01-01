/*
 * Copyright (C) 2022-2025 The FlorisBoard Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.agp.application)
    alias(libs.plugins.kotlin.plugin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.mikepenz.aboutlibraries)
    alias(libs.plugins.kotest)
    alias(libs.plugins.kotlinx.kover)
}

val projectMinSdk: String by project
val projectTargetSdk: String by project
val projectCompileSdk: String by project
val projectVersionCode: String by project
val projectVersionName: String by project
val projectVersionNameSuffix = projectVersionName.substringAfter("-", "").let { suffix ->
    if (suffix.isNotEmpty()) {
        "-$suffix"
    } else {
        suffix
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
        freeCompilerArgs.set(listOf(
            "-opt-in=kotlin.contracts.ExperimentalContracts",
            "-jvm-default=enable",
            "-Xwhen-guards",
            "-Xexplicit-backing-fields",
            "-Xcontext-parameters",
            "-XXLanguage:+LocalTypeAliases",
        ))
    }
}

configure<ApplicationExtension> {
    namespace = "dev.patrickgold.florisboard"
    compileSdk = projectCompileSdk.toInt()
    buildToolsVersion = tools.versions.buildTools.get()
    ndkVersion = tools.versions.ndk.get()

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    defaultConfig {
        applicationId = "net.devemperor.dictate"
        minSdk = projectMinSdk.toInt()
        targetSdk = projectTargetSdk.toInt()
        versionCode = projectVersionCode.toInt()
        versionName = projectVersionName.substringBefore("-")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // sherpa-onnx on-device STT (issue #104): ship the ABIs the vendored native libs cover —
        // arm64-v8a (modern phones), armeabi-v7a (older 32-bit devices) and x86_64.
        //
        // x86_64 exists for emulators rather than for hardware: without it Play reports the app as
        // incompatible on every emulator image, which rules out rehearsing a purchase on a throwaway
        // account. Real users pay nothing for it — the bundle is split per architecture, so a phone
        // only ever downloads the libraries it can run. See tools/fetch-sherpa-onnx.sh.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }

        buildConfigField("String", "BUILD_COMMIT_HASH", "\"${getGitCommitHash().get()}\"")

        sourceSets {
            maybeCreate("main").apply {
                assets.directories += "src/main/assets"
                // The catalog of the on-device models (#549), which the app otherwise fetches from the
                // repository: this is the copy it starts with.
                resources.directories += "$rootDir/models"
            }
        }
    }

    bundle {
        language {
            // We disable language split because FlorisBoard does not use
            // runtime Google Play Service APIs and thus cannot dynamically
            // request to download the language resources for a specific locale.
            enableSplit = false
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    // Release signing. Credentials live in a local, untracked `keystore.properties` at the repo root
    // (see keystore.properties.template) so the keystore/passwords never get committed. When the file
    // is absent (e.g. on CI without secrets, or a contributor's machine) the release build simply has
    // no signing config attached and falls back to an unsigned build, exactly as before.
    //
    // IMPORTANT: For uploads to Google Play this must be the *upload key* the existing
    // net.devemperor.dictate listing expects (the old Java app's key) — a fresh key gets rejected.
    val keystorePropsFile = rootProject.file("keystore.properties")
    val keystoreProps = if (keystorePropsFile.exists()) {
        Properties().apply { keystorePropsFile.inputStream().use { load(it) } }
    } else {
        null
    }
    signingConfigs {
        keystoreProps?.let { props ->
            create("release") {
                storeFile = rootProject.file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        named("debug") {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug+${getGitCommitHash(short = true).get()}"

            isDebuggable = true
            isJniDebuggable = false
        }

        create("beta") {
            applicationIdSuffix = ".beta"
            versionNameSuffix = projectVersionNameSuffix

            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            isMinifyEnabled = true
            isShrinkResources = true
        }

        named("release") {
            versionNameSuffix = projectVersionNameSuffix

            if (keystoreProps != null) {
                signingConfig = signingConfigs.getByName("release")
            }

            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            isMinifyEnabled = true
            isShrinkResources = true
        }

        create("benchmark") {
            initWith(getByName("release"))

            applicationIdSuffix = ".bench"
            versionNameSuffix = "-bench+${getGitCommitHash(short = true).get()}"

            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }

    // No `baseline` here on purpose: app/lint.xml is lint's *configuration* file, which lint picks up
    // from the module directory on its own. Naming it as a baseline made lint read the severity
    // overrides as recorded findings and left every real issue unbaselined, so any fatal one failed
    // the release build (issue #332).

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
        unitTests.all {
            it.useJUnitPlatform()
        }
    }
}

aboutLibraries {
    collect {
        configPath = file("src/main/config")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
    arg("room.expandProjection", "true")
}

tasks.withType<Test> {
    testLogging {
        events = setOf(TestLogEvent.FAILED, TestLogEvent.PASSED, TestLogEvent.SKIPPED)
    }
    // Gradle hands a test JVM 512 MB unless told otherwise, and the property tests in
    // ImeWindowControllerEditorMoveTest build a datastore and a controller per iteration — with the
    // coverage agent attached that runs out of heap partway through the suite. On a memory-tight
    // machine it surfaces as an OutOfMemoryError, on a roomier one as a test worker that never
    // finishes shutting down (issue #331).
    maxHeapSize = "2g"
    useJUnitPlatform()
}

kover {
    useJacoco()
}

dependencies {
    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    // testImplementation(composeBom)
    // androidTestImplementation(composeBom)

    // Play Billing for the optional Dictate Cloud credit packs (#255 follow-up). Version 8 is
    // not a choice: from 31.08.2026 Play refuses uploads built against anything older.
    implementation(libs.android.billing.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.autofill)
    implementation(libs.androidx.collection.ktx)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.runtime.livedata)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.emoji2)
    implementation(libs.androidx.emoji2.views)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.profileinstaller)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.window.core)
    implementation(libs.cache4k)
    // GIF search (Klipy): Compose image loading + animated GIF/WebP decoding + OkHttp network fetcher.
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.network.okhttp)
    implementation(libs.kotlin.reflect)
    implementation(libs.kotlinx.coroutines)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.mikepenz.aboutlibraries.core)
    implementation(libs.mikepenz.aboutlibraries.compose)
    // Scan text (issue #390): on-device OCR for the printed IBAN/serial/address nobody wants to retype.
    // Deliberately the BUNDLED model rather than com.google.android.gms:play-services-mlkit-text-
    // recognition, which fetches the model over the network on first use — #390 promises that nothing
    // about this feature talks to a network, and a first tap that says "still downloading" would break
    // that twice over. Measured in the built APK (2026-09-16), arm64-v8a, which is the only number that
    // matters once the bundle splits per ABI:
    //   download  ~5.7 MB — libmlkit_google_ocr_pipeline.so compresses to 4.41 MB, the tflite models
    //                       under assets/mlkit-google-ocr-models/ to 1.28 MB
    //   installed ~12.6 MB — the .so is stored uncompressed and page-aligned (11.06 MB) plus 1.49 MB
    //                       of models. armeabi-v7a is 6.78 MB, x86_64 11.63 MB.
    // Next to the 26 MB of libonnxruntime.so this app already ships, and play-services-base/-basement
    // already come in via play-services-wearable.
    implementation(libs.mlkit.text.recognition)
    implementation(libs.okhttp)
    implementation(libs.patrickgold.compose.tooltip)
    implementation(libs.patrickgold.jetpref.datastore.model)
    ksp(libs.patrickgold.jetpref.datastore.model.processor)
    implementation(libs.patrickgold.jetpref.datastore.ui)
    implementation(libs.patrickgold.jetpref.material.ui)

    // sherpa-onnx on-device STT spike (issue #104). Vendored from the v1.13.3 GitHub release AAR:
    // the Kotlin/JNI API as a jar here; the matching native .so live in src/main/jniLibs/<abi>/.
    // Not on Maven Central, so consumed as a local file (see private/docs/research/sherpa-onnx-feasibility.md).
    implementation(files("libs/sherpa-onnx-1.13.3.jar"))
    // Generic ONNX Runtime Java/JNI bridge for Smart Turn v3. The matching 1.24.3 runtime is already
    // shipped by sherpa-onnx; tools/fetch-sherpa-onnx.sh extracts only the API jar + tiny JNI bridge,
    // avoiding a second ~20–27 MB copy of libonnxruntime per ABI.
    implementation(files("libs/onnxruntime-android-1.24.3.jar"))

    implementation(projects.lib.android)
    implementation(projects.lib.color)
    implementation(projects.lib.dictateCore)
    implementation(projects.lib.compose)

    // Wearable Data Layer: settings sync + tethered transcription with the Wear OS app (#106).
    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(projects.lib.kotlin)
    implementation(projects.lib.snygg)

    testImplementation(libs.kotest.assertions.core)
    testImplementation(libs.kotest.property)
    testImplementation(libs.kotest.runner.junit5)
    testImplementation(libs.kotlin.test.junit5)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    androidTestImplementation(libs.androidx.test.ext)
    androidTestImplementation(libs.androidx.test.espresso.core)
}

// On-device STT (issue #104): the sherpa-onnx native libs are vendored, not committed (see
// .gitignore). Fail early with a clear instruction instead of a cryptic linker error if a fresh
// clone hasn't fetched them yet.
val verifySherpaOnnxLibs by tasks.registering {
    // Resolve paths at configuration time so the action captures only plain Files (configuration
    // cache cannot serialize references to Gradle script/Project objects).
    val projectDir = layout.projectDirectory
    val required = buildList {
        add(projectDir.file("libs/sherpa-onnx-1.13.3.jar").asFile)
        add(projectDir.file("libs/onnxruntime-android-1.24.3.jar").asFile)
        // Must match the abiFilters above. A missing ABI here would not fail the build — it would
        // produce a split for that architecture carrying no sherpa-onnx at all, which installs
        // happily and then dies the first time on-device transcription or the VAD is touched.
        for (abi in listOf("arm64-v8a", "armeabi-v7a", "x86_64")) {
            add(projectDir.file("src/main/jniLibs/$abi/libonnxruntime.so").asFile)
            add(projectDir.file("src/main/jniLibs/$abi/libonnxruntime4j_jni.so").asFile)
            add(projectDir.file("src/main/jniLibs/$abi/libsherpa-onnx-jni.so").asFile)
        }
    }
    doLast {
        val missing = required.filterNot { it.exists() }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Missing vendored sherpa-onnx native libs:\n" +
                    missing.joinToString("\n") { "  - ${it.name}" } +
                    "\n\nRun:  tools/fetch-sherpa-onnx.sh",
            )
        }
    }
}
tasks.named("preBuild").configure { dependsOn(verifySherpaOnnxLibs) }

// On-device translation (issue #424): libdictate_bergamot.so is built from Mozilla's sources by
// tools/bergamot/build-android.sh and not committed. arm64 only: Marian's x86 path does not compile
// against the NDK (faiss finds no SSE headers) and 32-bit ARM is untried. On those the translate bar
// says the device is not supported, so a missing arm64 build is the one that must stop the build —
// otherwise it ships a feature that cannot run on any phone at all.
val verifyBergamotLib by tasks.registering {
    val library = layout.projectDirectory.file("src/main/jniLibs/arm64-v8a/libdictate_bergamot.so").asFile
    doLast {
        if (!library.exists()) {
            throw GradleException("Missing libdictate_bergamot.so for arm64-v8a.\n\nRun:  tools/bergamot/build-android.sh")
        }
    }
}
tasks.named("preBuild").configure { dependsOn(verifyBergamotLib) }

// TinyASR (issue #549): libdictate_tinyasr.so is built from Telegram's sources by tools/tinyasr/build-android.sh
// and not committed. For every architecture of the app, since most of the models in the catalog run on it.
val verifyTinyAsrLib by tasks.registering {
    val libraries = listOf("arm64-v8a", "armeabi-v7a", "x86_64").associateWith { abi ->
        layout.projectDirectory.file("src/main/jniLibs/$abi/libdictate_tinyasr.so").asFile
    }
    doLast {
        val missing = libraries.filterValues { !it.exists() }.keys
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Missing libdictate_tinyasr.so for ${missing.joinToString()}.\n\nRun:  tools/tinyasr/build-android.sh",
            )
        }
    }
}
tasks.named("preBuild").configure { dependsOn(verifyTinyAsrLib) }

fun getGitCommitHash(short: Boolean = false): Provider<String> {
    if (!File(".git").exists()) {
        return providers.provider { "null" }
    }

    val execProvider = providers.exec {
        if (short) {
            commandLine("git", "rev-parse", "--short", "HEAD")
        } else {
            commandLine("git", "rev-parse", "HEAD")
        }
    }
    return execProvider.standardOutput.asText.map { it.trim() }
}
