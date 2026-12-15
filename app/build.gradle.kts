plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose)
    alias(libs.plugins.ksp)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

android {
    sourceSets["androidTest"].assets.srcDir("schemas")
    buildFeatures {
        compose = true
        buildConfig = true
    }
    namespace = "dev.amacomputernerd.smartledger"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "dev.amacomputernerd.smartledger"
        minSdk = 29
        targetSdk = 37
        versionCode = providers.gradleProperty("smartLedgerVersionCode").get().toInt()
        versionName = providers.gradleProperty("smartLedgerVersionName").get()

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.datastore.preferences)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.icons)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.test)
    debugImplementation(libs.androidx.compose.test.manifest)
    implementation(libs.androidx.room.runtime)
    androidTestImplementation(libs.androidx.room.testing)
    // MigrationTestHelper shares the debug APK's serialization runtime with DataStore.
    constraints {
        debugImplementation(libs.kotlinx.serialization.json)
    }
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}