# Release procedure

- Update versionName and versionCode in app/build.gradle (versionCode must increase).
- Run ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug.
- Configure repository Actions secrets ANDROID_SIGNING_KEY_BASE64 and ANDROID_SIGNING_PASSWORD using the existing release key (PKCS12, alias nothing-schedule). Never commit the key or password. Restrict write access and protect release tags.
- Commit and push to main, then create and push a matching tag (e.g. v3.0.5).
- The tag workflow verifies the version, tests, builds, verifies the APK signature and publishes APK, checksum, LICENSE and NOTICE. It preserves an existing release without overwriting its assets.
- Local Windows release: build-release.ps1 uses the existing local signing configuration. Maintain an offline backup of the signing key.
- Keep APK signing identity unchanged for upgrades. Check device UI, widgets, offline data and notifications before tagging. Instrumentation is a separate device test.
