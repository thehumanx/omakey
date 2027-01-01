import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Local, gitignored — release builds are unsigned (and un-installable as an upgrade path) for
// anyone who doesn't have keystore/keystore.properties. That's expected for other contributors;
// only the release keystore's owner can produce an installable signed release APK.
val keystorePropertiesFile = rootProject.file("keystore/keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) load(keystorePropertiesFile.inputStream())
}

android {
    namespace = "dev.omakey.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "dev.omakey.app"
        minSdk = 26
        targetSdk = 36
        // versionName intentionally stays fixed across iterative dev-build installs within a
        // release cycle (per user preference) — only versionCode increments, since adb install -r
        // refuses same-or-lower versionCode as a downgrade and uninstalling first would wipe local
        // app data (learned words, settings, clipboard history). Bump versionName only when
        // actually cutting a release.
        versionCode = 98
        versionName = "7.3.1"
    }

    // Two distribution channels from one codebase. `sideload` is the GitHub Releases APK and keeps
    // the in-app update check. `play` is the Google Play bundle: Play forbids an app updating
    // itself, or steering users to an APK outside Play, by any route but Play, so that build has
    // no update UI, no background worker and no POST_NOTIFICATIONS permission (declared only in
    // src/sideload/AndroidManifest.xml). SELF_UPDATE is the single switch the code reads.
    // What `play` may do is ask the Play Store itself, through Google's library, and open its page
    // (src/play/.../StoreUpdate.kt).
    flavorDimensions += "dist"
    productFlavors {
        create("sideload") {
            dimension = "dist"
            buildConfigField("boolean", "SELF_UPDATE", "true")
        }
        create("play") {
            dimension = "dist"
            buildConfigField("boolean", "SELF_UPDATE", "false")
        }
    }

    androidResources {
        // The language model is read by memory-mapping it straight out of the APK
        // (LanguageModel.mapAsset). A compressed asset has no mappable file offset — AssetManager
        // .openFd() throws for one — so it would silently fall back to reading the whole multi-
        // megabyte model onto the heap of a process Android kills for memory. Storing it
        // uncompressed costs APK size and buys zero-copy loading.
        noCompress += "bin"
        // SoundPool opens key sounds by asset file descriptor, which needs them stored uncompressed.
        noCompress += "ogg"
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = rootProject.file("keystore/${keystoreProperties["storeFileName"]}")
                storePassword = keystoreProperties["storePassword"] as String
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
            }
        }
    }

    buildTypes {
        debug {
            // The developer's phone runs the Play install, which Play re-signs with its own key, so
            // a locally signed build can never replace it. Debug builds install beside it as
            // "omakey dev" (label in src/debug/res) with their own data, leaving the real
            // keyboard's learned words and settings alone.
            applicationIdSuffix = ".dev"
        }
        release {
            // R8: shrinks and obfuscates. Play Console flags an app below 25 % obfuscation, and it
            // cuts the APK. What must survive by name is listed in proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // As in core: android.jar's stubs return defaults instead of throwing, so the JVM tests can
    // build EditorInfo and a stand-in Context (keyboard/KeyboardHarness).
    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }
}


// Settings → About → What's new reads CHANGELOG.md, copied into the APK's assets at build time so
// it is never out of date. A generated source directory (not a srcDir) so Gradle knows which task
// makes it.
abstract class CopyChangelog : DefaultTask() {
    @get:InputFile abstract val source: RegularFileProperty
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction fun copy() {
        val out = outputDir.get().asFile.apply { mkdirs() }
        source.get().asFile.copyTo(File(out, "CHANGELOG.md"), overwrite = true)
    }
}

val copyChangelog = tasks.register<CopyChangelog>("copyChangelog") {
    source.set(rootProject.layout.projectDirectory.file("CHANGELOG.md"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copyChangelog, CopyChangelog::outputDir)

        // Renames every built APK from the default "app-<flavor>-<buildType>.apk" to
        // "omakey-<versionName>.apk" (e.g. "omakey-2.1.0.apk"); each variant has its own output
        // directory, so the same name across build types never collides. Tracks versionName, so
        // bumping it above is all a release needs. AGP 9 removed `applicationVariants`; the new
        // API has no public setter for the file name yet, hence the cast to AGP's own output type.
        // Sideload keeps the historical name; the Play flavor is tagged so the two never mix.
        val tag = if (variant.flavorName == "play") "-play" else ""
        variant.outputs.forEach { output ->
            (output as com.android.build.api.variant.impl.VariantOutputImpl).outputFileName.set(
                output.versionName.map { "omakey$tag-$it.apk" },
            )
        }
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":extensions-api"))
    implementation(project(":extensions-builtin"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.savedstate.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    // Only the sideload flavor runs the periodic update check; Play has no WorkManager at all.
    "sideloadImplementation"(libs.androidx.work.runtime.ktx)
    // Asks the Play Store whether an update is waiting. Play flavor only: it is closed source.
    "playImplementation"(libs.play.app.update)
    constraints {
        "playImplementation"(libs.androidx.fragment) {
            because("app-update brings a Fragment older than 1.3, which breaks registerForActivityResult")
        }
    }
    // Inline autofill's style bundle (UiVersions / InlineSuggestionUi): the format password managers read.
    implementation(libs.androidx.autofill)

    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
    // Virtual time for the KeyboardViewModel tests (keyboard/KeyboardHarness).
    testImplementation(libs.kotlinx.coroutines.test)
}

// With product flavors AGP no longer creates plain `compileDebugKotlin` / `testDebugUnitTest`.
// CI, AGENTS.md and the Stop hook all call those names, so keep them as aggregates that cover both
// distribution flavors — a change that breaks only the Play build must still fail the check.
tasks.register("compileDebugKotlin") {
    dependsOn("compileSideloadDebugKotlin", "compilePlayDebugKotlin")
}
tasks.register("testDebugUnitTest") {
    dependsOn("testSideloadDebugUnitTest", "testPlayDebugUnitTest")
}
