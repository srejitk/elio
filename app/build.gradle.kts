import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Release signing: elio.keystore / elio.keystorePassword / elio.keyAlias / elio.keyPassword in local.properties,
// or ELIO_KEYSTORE / ELIO_KEYSTORE_PASSWORD / ELIO_KEY_ALIAS / ELIO_KEY_PASSWORD in the environment.
// Without a keystore the release APK stays unsigned. Every release must use the same key, or the install has to be wiped.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}
fun signingValue(prop: String, env: String): String? = localProps.getProperty(prop) ?: System.getenv(env)

android {
    namespace = "io.github.srejitk.elio"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    // the exported Room schemas, for MigrationTestHelper: Robolectric reads the debug variant's assets, so they go
    // there (debug APKs only; release builds carry none)
    sourceSets.getByName("debug").assets.directories.add("$projectDir/schemas")
    // -Pelio.testAbroad: the same unit tests on a German phone in Kathmandu (decimal commas, UTC+5:45)
    if (project.hasProperty("elio.testAbroad")) {
        sourceSets.getByName("test").resources.directories.add("$projectDir/src/testAbroad/resources")
    }

    defaultConfig {
        applicationId = "io.github.srejitk.elio"
        minSdk = 28
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // CI passes the release tag and run number; local builds keep the defaults
        versionCode = (project.findProperty("elio.versionCode") as String?)?.toInt() ?: 1
        versionName = (project.findProperty("elio.versionName") as String?) ?: "0.1.0"
    }

    val releaseKeystore = signingValue("elio.keystore", "ELIO_KEYSTORE")?.let { file(it) }
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = signingValue("elio.keystorePassword", "ELIO_KEYSTORE_PASSWORD")
                keyAlias = signingValue("elio.keyAlias", "ELIO_KEY_ALIAS") ?: "elio"
                keyPassword = signingValue("elio.keyPassword", "ELIO_KEY_PASSWORD")
                    ?: signingValue("elio.keystorePassword", "ELIO_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // -Pelio.cloud: a side-by-side debug build ("Elio cloud") that installs next to one signed elsewhere
            if (project.hasProperty("elio.cloud")) {
                applicationIdSuffix = ".cloud"
                versionNameSuffix = "-cloud"
                manifestPlaceholders["appLabel"] = "Elio cloud"
            } else {
                manifestPlaceholders["appLabel"] = "@string/app_name"
            }
        }
        release {
            // -Pelio.cloud: a side-by-side release build, as for debug
            if (project.hasProperty("elio.cloud")) {
                applicationIdSuffix = ".cloud"
                versionNameSuffix = "-cloud"
                manifestPlaceholders["appLabel"] = "Elio cloud"
            } else {
                manifestPlaceholders["appLabel"] = "@string/app_name"
            }
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // shot tests always record into design/compose-shots (git-ignored)
            it.systemProperty("roborazzi.test.record", "true")
            it.systemProperty("elio.shotsDir", rootProject.file("design/compose-shots").absolutePath)
            if (project.hasProperty("elio.testAbroad")) {
                it.systemProperty("user.language", "de")
                it.systemProperty("user.country", "DE")
                it.systemProperty("user.timezone", "Asia/Kathmandu")
            }
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.health.connect)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(project(":engine"))
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.glance.appwidget)
    constraints {
        implementation(libs.guava) { because("Health Connect brings 32.0.0, which has GHSA-xxph-c9ww-hj94") }
    }

    testImplementation(libs.junit)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
