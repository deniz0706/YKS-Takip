plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.squareup.sqldelight") version "1.5.5"
}

val ciRunNumber = providers.environmentVariable("GITHUB_RUN_NUMBER").orNull?.toIntOrNull()
val ciBranchName = providers.environmentVariable("GITHUB_REF_NAME").orNull
val appVersionFamily = if (ciBranchName == "2.0") "2.0" else "4.0"
val explicitVersionCode = providers.environmentVariable("YKS_VERSION_CODE").orNull?.let {
    requireNotNull(it.toIntOrNull()) { "Invalid YKS_VERSION_CODE" }
}
val appVersionCode = explicitVersionCode ?: (1000 + (ciRunNumber ?: 0))
require(appVersionCode in 1..2100000000) { "Android versionCode out of range" }
val appVersionName = ciRunNumber?.let { "$appVersionFamily.$it" } ?: "4.0-dev"

val releaseKeystorePath = System.getenv("YKS_RELEASE_KEYSTORE")
val releaseStorePassword = System.getenv("YKS_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = System.getenv("YKS_RELEASE_KEY_ALIAS")
val releaseKeyPassword = System.getenv("YKS_RELEASE_KEY_PASSWORD")
val hasReleaseSigning = listOf(
    releaseKeystorePath,
    releaseStorePassword,
    releaseKeyAlias,
    releaseKeyPassword
).all { !it.isNullOrBlank() }

android {
    namespace = "com.deniz0706.ykstakip"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.deniz0706.ykstakip"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        getByName("debug") {
            val ciPreviewKeystore = System.getenv("YKS_PREVIEW_DEBUG_KEYSTORE")
            if (!ciPreviewKeystore.isNullOrBlank()) {
                storeFile = file(ciPreviewKeystore)
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
        create("release") {
            if (hasReleaseSigning) {
                storeFile = file(requireNotNull(releaseKeystorePath))
                storePassword = requireNotNull(releaseStorePassword)
                keyAlias = requireNotNull(releaseKeyAlias)
                keyPassword = requireNotNull(releaseKeyPassword)
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = false
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

// Keep Robolectric/JUnit failures actionable in CI instead of only reporting class-level failures.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

    sourceSets {
        named("main") {
            java.srcDirs("src/main/kotlin")
        }
    }
}

sqldelight {
    database("YksDatabase") {
        packageName = "com.deniz0706.ykstakip.data.local"
    }
}

val lifecycleVersion = "2.9.4"

configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "androidx.lifecycle") {
            useVersion(lifecycleVersion)
            because("Keep direct and transitive Lifecycle artifacts on the same version.")
        }
    }
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":core:domain"))
    implementation(project(":core:database"))
    implementation(project(":composeApp"))

    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:$lifecycleVersion")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:$lifecycleVersion")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("androidx.activity:activity-ktx:1.9.1")

    implementation("androidx.navigation:navigation-compose:2.8.2")

    implementation("androidx.sqlite:sqlite:2.4.0")
    implementation("com.squareup.sqldelight:runtime:1.5.5")
    implementation("com.squareup.sqldelight:android-driver:1.5.5")
    implementation("com.squareup.sqldelight:coroutines-extensions:1.5.5")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core:1.6.0")
    testImplementation("org.json:json:20260814")
    testImplementation("com.squareup.sqldelight:sqlite-driver:1.5.5")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.0")

    androidTestImplementation(platform("androidx.compose:compose-bom:2024.10.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.compose.ui:ui-test")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
