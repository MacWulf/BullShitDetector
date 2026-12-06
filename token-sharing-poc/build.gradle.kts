plugins { id("com.android.application"); kotlin("android") }
android {
    namespace = "bsd.tokenpoc"
    compileSdk = 35
    defaultConfig {
        applicationId = "hu.macwulf.bullshitdetector.tokenpoc"
        minSdk = 29
        targetSdk = 35
        manifestPlaceholders["appAuthRedirectScheme"] = "unused-bsd-token-probe"
        versionCode = 1
        versionName = "0.1-token-probe"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(project(":sdk-openai"))
    implementation("net.openid:appauth:0.11.1")
    implementation("androidx.browser:browser:1.8.0")
    implementation("com.nimbusds:oauth2-oidc-sdk:11.38.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // For this private diagnostic only, never linked by the product module.
    implementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("junit:junit:4.13.2")
}
