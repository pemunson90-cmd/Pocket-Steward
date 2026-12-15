# Pocket Steward dev20 build receipt (2026-12-15)

- Source: 75db5c9a352170984d97dc1732d009da1aa84508 on claude/files-browser-gaps-20261215, fresh clone on Pat's PC.
- Artifact: PocketSteward-1.4.0-dev20-vc60.apk, com.pocketsteward.app, versionName 1.4.0-dev20, versionCode 60, ARM64 (arm64-v8a). Size 68,403,939 bytes.
- APK SHA-256: 1a781efbebdff0544cbc285aebe6eddcebe8749e9a701e0c33f265c69036a178.
- Built with tools/build_signed_release.py (unchanged), JDK 17.0.21.1, Android SDK build-tools 36.0.0, NDK 27.2.12479018. A scratch wrapper outside the repo only mapped gradlew/apksigner/aapt to their Windows names. Gradle: "BUILD SUCCESSFUL in 4m 2s".
- Signed with the canonical Pocket Steward key (same key as dev19). The key stays on the PC and is not in this repo.

## Signer fingerprints (apksigner verify --print-certs)

- dev20 (this build): b9057dd649daea23390337f2c35892d0ef8591e57e9e9a27355e7cd11a841935
- dev19 (PocketSteward-1.4.0-dev19-arm64.apk and Pocket-Steward-1.4.0-dev19-vc59.apk): b9057dd649daea23390337f2c35892d0ef8591e57e9e9a27355e7cd11a841935
- Match: yes. dev20 installs over dev19 and keeps its data.

## Checks that ran

- build_signed_release.py verification: "signerSHA256": "b9057dd6...1935", "versionCode": 60, "internetPermission": false.
- aapt dump badging: "versionCode='60' versionName='1.4.0-dev20'", "native-code: 'arm64-v8a'".
- aapt dump permissions: INTERNET count 0.
- Zip check: the APK extracted from the delivered zip has the same SHA-256 as the APK.

## Checks that did not run

- Launch check PocketStewardSmokeTest (the only kept test) was audited and is still relevant, but it did not run. `adb devices` printed an empty "List of devices attached" and no emulator is installed on this PC.
- No install on the phone. No CI run. No merge to main.

## Delivery

- OneDrive > Patbox > Games: PocketSteward-1.4.0-dev20-vc60.apk and PocketSteward-1.4.0-dev20-vc60.zip (zip SHA-256 0faf5b767aefcb207f5f7b6ee618ab590cb9fa6da55ea6e76b5616d8255e17b7).
