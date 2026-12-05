# Test status — NOT RUN
Owner requested implementation before testing. No build, unit, UI, device or live acceptance run is claimed.
- BSD-29: PolicyTest canonical identity.
- BSD-34/35/37/38/39: PolicyTest concentration, evidence, expiry, conflict, closure, URL syntax.
- BSD-43/44: AlternativesTest fresh pricing and safety.
- BSD-30/31/32/33/36/40/41/42: Android/authorized integration tests to complete.
- BSD-25 and BSD-28: gates remain closed.
Run Windows JDK 17, Android SDK 35, Gradle 8.9: gradle :core:test :provider-openai:compileKotlin :app:lintDebug :app:assembleDebug :app:testDebugUnitTest. For emulator install: adb install -r app/build/outputs/apk/debug/app-debug.apk; adb shell am start -n hu.macwulf.bullshitdetector.demo/bsd.app.MainActivity. This is debug synthetic mode only. No signed release or actual APK was produced. Build version/dependency compatibility is NOT RUN.
