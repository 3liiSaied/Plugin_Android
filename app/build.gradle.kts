import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

fun quotedBuildConfigValue(value: String): String =
    "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""

val edfaApiKey = providers.gradleProperty("EDFAPAY_API_KEY")
    .orElse(providers.environmentVariable("EDFAPAY_API_KEY"))
    .getOrElse("574991A0E3817371784632FAA08B3EDB690877893FCE85A289869B354BA675CE")
val edfaBaseUrl = providers.gradleProperty("EDFAPAY_BASE_URL")
    .orElse(providers.environmentVariable("EDFAPAY_BASE_URL"))
    .getOrElse("https://demo-api.edfapay.com")
val edfaSuccessUrl = providers.gradleProperty("EDFAPAY_SUCCESS_URL")
    .orElse(providers.environmentVariable("EDFAPAY_SUCCESS_URL"))
    .getOrElse("https://edfapay.com/process-completed")
val edfaFailureUrl = providers.gradleProperty("EDFAPAY_FAILURE_URL")
    .orElse(providers.environmentVariable("EDFAPAY_FAILURE_URL"))
    .getOrElse("https://edfapay.com/process-failed")

android {
    namespace = "com.example.new_plugin"
    compileSdk {
        version = release(36)
    }

    defaultConfig {
        applicationId = "com.example.new_plugin"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        buildConfigField("String", "EDFAPAY_API_KEY", quotedBuildConfigValue(edfaApiKey))
        buildConfigField("String", "EDFAPAY_BASE_URL", quotedBuildConfigValue(edfaBaseUrl))
        buildConfigField("String", "EDFAPAY_SUCCESS_URL", quotedBuildConfigValue(edfaSuccessUrl))
        buildConfigField("String", "EDFAPAY_FAILURE_URL", quotedBuildConfigValue(edfaFailureUrl))

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {


    implementation("com.edfapay.sdk:pg-android:1.0.0-beta.3")


    implementation("io.ktor:ktor-client-core:3.3.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)



}