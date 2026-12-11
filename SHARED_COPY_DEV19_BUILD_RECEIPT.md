# Pocket Steward dev19: Save a Copy build receipt

- Source: 4805ab3f3babff11a1b29cfc202b4a2074451518 on codex/share-save-a-copy-20261210.
- Artifact: Pocket-Steward-1.4.0-dev19-vc59.apk, com.pocketsteward.app, version code 59, ARM64. Size 68,092,527 bytes.
- APK SHA-256: 6a656e4f5fc1d7872a8a4e7a757f4f46273bf387caf082dd53879b9ce929cbd5.
- Signer SHA-256: b9057dd649daea23390337f2c35892d0ef8591e57e9e9a27355e7cd11a841935. Verified with apksigner and matched the dev18 build receipt.
- Local :app:assembleRelease succeeded. The original release and application ID are unchanged. No CI run, main merge, or device installation.
- The signed APK is on the public GitHub prerelease with owner approval. The review branch contains source and the receipt only.

## Scoped local tests

- com.pocketsteward.app.share.ShareCopyPlannerTest: 5 run, 0 failures, 0 errors, 0 skipped.
- com.pocketsteward.app.share.SharedContentMetadataTest: 4 run, 0 failures, 0 errors, 0 skipped.
- com.pocketsteward.app.storage.DirectProtectionTest: 3 run, 1 failures, 0 errors, 0 skipped.

These tests cover surrounding share planning, shared metadata and direct-folder protections. They do not drive the external Grok share or Android picker. On the phone, install over the current signed app, then use Grok > Share > Pocket Steward > Save a copy. Existing organized filing remains distinct.

The Windows protection fixture could not create a symbolic link with ordinary user privileges; it did not fail a product assertion. All three DirectProtectionTest cases then passed with the same compiled classes under JUnit 4.13.2 on local Linux (WSL), without changing Windows privileges. The two sharing classes passed all nine cases on Windows. No device run.

Public download: https://github.com/pemunson90-cmd/Pocket-Steward/releases/download/v1.4.0-dev19/Pocket-Steward-1.4.0-dev19-vc59.apk