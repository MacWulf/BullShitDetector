plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.serialization")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}
val previewClaimConcurrency = providers.gradleProperty("bsdPreviewClaimConcurrency").orNull ?: "8"
require(previewClaimConcurrency in setOf("1", "2", "4", "8"))
val liveEnabled=providers.gradleProperty("bsdOpenAiLiveEnabled").orNull=="true"
val oidcClient=providers.gradleProperty("bsdOpenAiClientId").orNull.orEmpty()
val redirectHost=providers.gradleProperty("bsdOpenAiRedirectHost").orNull ?: "invalid.example"
val redirectPath=providers.gradleProperty("bsdOpenAiRedirectPath").orNull ?: "/bsd-callback"
require(oidcClient.matches(Regex("[A-Za-z0-9._-]*")))
require(redirectHost.matches(Regex("[a-z0-9.-]+")) && redirectPath.matches(Regex("/[A-Za-z0-9/_-]+")))
if(liveEnabled) require(oidcClient.isNotBlank() && redirectHost!="invalid.example")
android {
    if (providers.gradleProperty("bsdPlanInstrumentation").orNull == "true") testBuildType = "planPreview"
    namespace = "bsd.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "hu.macwulf.bullshitdetector"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-dev"
        buildConfigField("boolean", "PLAN_PREVIEW", "false")
        buildConfigField("int", "CLAIM_CONCURRENCY", "1")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        debug { applicationIdSuffix = ".demo"; versionNameSuffix = "-demo"; buildConfigField("boolean", "DEMO", "true") }
        create("planPreview") {
            applicationIdSuffix = ".planflow"
            versionNameSuffix = "-plan-flow"
            buildConfigField("boolean", "PLAN_PREVIEW", "true")
            buildConfigField("int", "CLAIM_CONCURRENCY", previewClaimConcurrency)
            manifestPlaceholders["appAuthRedirectScheme"] = "bsd-planpreview-disabled"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
            buildConfigField("boolean", "DEMO", "false")
        }
        release {
            isMinifyEnabled = false
            buildConfigField("boolean", "DEMO", "false")
            buildConfigField("boolean", "LIVE_ENABLED", liveEnabled.toString())
            buildConfigField("String", "OPENAI_CLIENT_ID", "\"$oidcClient\"")
            buildConfigField("String", "OPENAI_REDIRECT_URI", "\"https://$redirectHost$redirectPath\"")
            manifestPlaceholders["appAuthRedirectScheme"]="bsd-disabled"
            manifestPlaceholders["bsdRedirectHost"]=redirectHost
            manifestPlaceholders["bsdRedirectPath"]=redirectPath
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
dependencies {
    implementation(project(":core"))
    "planPreviewImplementation"(project(":provider-openai"))
    "planPreviewImplementation"("net.openid:appauth:0.11.1")
    "planPreviewImplementation"("com.nimbusds:oauth2-oidc-sdk:11.38.2")
    // Existing disposable browser callback harness; never bundled in debug or release.
    "planPreviewImplementation"("com.squareup.okhttp3:mockwebserver:4.12.0")
    "releaseImplementation"(project(":provider-openai"))
    "releaseImplementation"("net.openid:appauth:0.11.1")
    "releaseImplementation"("com.nimbusds:oauth2-oidc-sdk:11.38.2")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    debugImplementation("androidx.compose.ui:ui-tooling")
}

