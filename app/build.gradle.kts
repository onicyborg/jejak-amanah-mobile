import java.util.Properties
import org.openapitools.generator.gradle.plugin.tasks.GenerateTask

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
    alias(libs.plugins.openapi.generator)
}

val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}
// Kunci tanda tangan rilis TIDAK disimpan di repo (NFR-SEC-09). Isi keystore.properties secara lokal.
val keystoreProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}

// Client API dari salinan kontrak backend (scripts/sync-openapi.sh). Jangan edit hasilnya.
val openApiOut = layout.buildDirectory.dir("generated/openapi")
val generateApiClient by tasks.registering(GenerateTask::class) {
    generatorName.set("kotlin")
    // URI, bukan path biasa: folder proyek mengandung spasi.
    inputSpec.set(rootProject.file("openapi.json").toURI().toString())
    outputDir.set(openApiOut.get().asFile.absolutePath)
    packageName.set("id.jejakamanah.data.remote.api")
    library.set("jvm-retrofit2")
    configOptions.set(
        mapOf(
            "serializationLibrary" to "kotlinx_serialization",
            "useCoroutines" to "true",
            "omitGradleWrapper" to "true",
            "sourceFolder" to "src/main/kotlin",
        ),
    )
    // Isi bebas (audit before/after, payload sinkron, nilai pengaturan) jadi JsonElement agar bisa dibaca.
    // `number` jadi Double agar terkirim sebagai angka JSON (adapter BigDecimal bawaan mengirim string). Rupiah wajib `integer` di kontrak.
    typeMappings.set(mapOf("AnyType" to "kotlinx.serialization.json.JsonElement", "object" to "kotlinx.serialization.json.JsonElement", "number" to "kotlin.Double"))
    importMappings.set(mapOf("kotlinx.serialization.json.JsonElement" to "kotlinx.serialization.json.JsonElement"))
    globalProperties.set(mapOf("apis" to "", "models" to "", "supportingFiles" to "", "apiTests" to "false", "modelTests" to "false", "apiDocs" to "false", "modelDocs" to "false"))
}

android {
    namespace = "id.jejakamanah"
    compileSdk = 37

    defaultConfig {
        applicationId = "id.jejakamanah"
        minSdk = 26 // SRS §2.4: Android 8.0
        targetSdk = 37
        versionCode = 1 // naikkan setiap rilis APK (D6)
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Peta open source (MapLibre + OpenStreetMap dari OpenFreeMap), tanpa kunci API. Bisa diganti di local.properties.
        val mapStyle = localProps.getProperty("map.styleUrl", "https://tiles.openfreemap.org/styles/liberty")
        buildConfigField("String", "MAP_STYLE_URL", "\"$mapStyle\"")
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            buildConfigField(
                "String",
                "API_BASE_URL",
                "\"${localProps.getProperty("api.baseUrl", "http://10.0.2.2:3000/")}\"",
            )
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            buildConfigField(
                "String",
                "API_BASE_URL",
                "\"${keystoreProps.getProperty("api.baseUrl", "https://api.jejakamanah.id/")}\"",
            )
            signingConfig = signingConfigs.findByName("release")
            // HP lapangan semuanya ARM: buang library native x86 MapLibre agar APK jauh lebih kecil.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Direktori biasa (bukan Provider); urutan dijaga lewat preBuild.dependsOn(generateApiClient).
    sourceSets.getByName("main").kotlin.directories.add(openApiOut.get().dir("src/main/kotlin").asFile.absolutePath)
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

tasks.named("preBuild") { dependsOn(generateApiClient) }

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.work.runtime.ktx)
    implementation(libs.datastore.preferences)

    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.retrofit.scalars)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.mlkit.barcode)
    implementation(libs.play.location)
    implementation(libs.kotlinx.coroutines.play)
    implementation(libs.maplibre.android)
    implementation(libs.exifinterface)
    implementation(libs.coil.compose)
    implementation(libs.coil.okhttp)
    implementation(libs.compose.icons.extended)
    implementation(libs.biometric)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
