import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

// Schema Room esportato e versionato in git: serve alle migrazioni (vedi docs/unita/06-room).
room {
    schemaDirectory("$projectDir/schemas")
}

// Credenziali di firma: file locale non versionato (vedi docs/unita/01-build/README.md).
val keystoreFile = rootProject.file("keystore.properties")
val hasKeystore = keystoreFile.exists()
val keystoreProperties = Properties().apply {
    if (hasKeystore) keystoreFile.inputStream().use { load(it) }
}

fun keystoreProp(name: String): String =
    requireNotNull(keystoreProperties.getProperty(name)) { "$name mancante in keystore.properties" }

android {
    namespace = "it.mirkolorusso.paintlapse"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "it.mirkolorusso.paintlapse"
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // URL del manifest di aggiornamento (gradle.properties). Vuoto = aggiornamento disattivato.
        // Una build installata sul telefono di lei con URL vuoto o http non potrebbe mai aggiornarsi da sola.
        val updateManifestUrl = providers.gradleProperty("updateManifestUrl").getOrElse("").trim()
        if (updateManifestUrl.isNotEmpty() && !updateManifestUrl.startsWith("https://")) {
            throw GradleException("updateManifestUrl deve iniziare con https:// (valore: '$updateManifestUrl'): il network config blocca http.")
        }
        // Release con URL vuoto: APK con la firma giusta ma che non si aggiornerà mai (vicolo cieco se finisse sul telefono di lei).
        // È un errore, salvo -PconsentiUrlVuoto per i controlli di sviluppo (es. scripts/verifica.sh assembleRelease -PconsentiUrlVuoto).
        if (updateManifestUrl.isEmpty() &&
            !providers.gradleProperty("consentiUrlVuoto").isPresent &&
            gradle.startParameter.taskNames.any { it.contains("release", ignoreCase = true) }
        ) {
            throw GradleException(
                "updateManifestUrl è vuoto: una release così NON potrebbe aggiornarsi da sola. " +
                    "Per una release vera usa scripts/rilascia.sh; per un controllo di sviluppo aggiungi -PconsentiUrlVuoto."
            )
        }
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"$updateManifestUrl\"")
    }

    signingConfigs {
        if (hasKeystore) {
            create("release") {
                storeFile = file(keystoreProp("storeFile"))
                storePassword = keystoreProp("storePassword")
                keyAlias = keystoreProp("keyAlias")
                keyPassword = keystoreProp("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // L'emulatore è x86_64, il Pixel arm64.
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        }
        release {
            if (hasKeystore) {
                signingConfig = signingConfigs.getByName("release")
            } else {
                logger.warn("keystore.properties assente: la release uscirà NON firmata.")
            }
            optimization {
                enable = true
                // OpenCV non porta regole proprie e il suo codice nativo cerca le classi Java per nome.
                keepRules { files.add(file("opencv.pro")) }
            }
            // Solo i telefoni (Pixel e A25 sono arm64): le altre architetture aggiungerebbero oltre 100 MB all'APK.
            ndk { abiFilters += "arm64-v8a" }
        }
        // Come la release (R8, firma di release, stesso applicationId) ma con il manifest su un server
        // locale raggiunto con `adb reverse`. Solo per provare l'aggiornamento: vedi scripts/pubblica-locale.sh.
        create("staging") {
            initWith(getByName("release"))
            buildConfigField("String", "UPDATE_MANIFEST_URL", "\"http://127.0.0.1:8000/update.json\"")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    // Nei test sul PC le classi di Android sono vuote: `Log` non deve farli fallire.
    testOptions { unitTests.isReturnDefaultValues = true }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// -PversionCode=N e -PversionName=X valgono per staging e release (scripts/rilascia.sh); senza le property
// restano i default di defaultConfig, e la debug non le legge mai.
androidComponents {
    onVariants { variant ->
        if (variant.buildType == "debug") return@onVariants
        providers.gradleProperty("versionCode").orNull?.toInt()?.let { code ->
            variant.outputs.forEach { it.versionCode.set(code) }
        }
        providers.gradleProperty("versionName").orNull?.let { name ->
            variant.outputs.forEach { it.versionName.set(name) }
        }
    }
}

// Il changelog finisce negli assets: l'app lo legge per l'avviso dopo un aggiornamento e per la pagina «Novità».
abstract class CopyChangelog : DefaultTask() {
    @get:InputFile
    abstract val changelog: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        changelog.get().asFile.copyTo(outputDir.get().file("CHANGELOG.md").asFile, overwrite = true)
    }
}

androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val task = tasks.register<CopyChangelog>("copy${name}Changelog") { changelog = rootProject.file("CHANGELOG.md") }
        variant.sources.assets?.addGeneratedSourceDirectory(task, CopyChangelog::outputDir)
    }
}

// ChangelogTest legge il file vero: senza dichiararlo, Gradle non rifarebbe i test quando cambia solo quello.
tasks.withType<Test>().configureEach { inputs.file(rootProject.file("CHANGELOG.md")).withPathSensitivity(PathSensitivity.RELATIVE) }

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.compose)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.work.runtime)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.opencv)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.test.rules)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}