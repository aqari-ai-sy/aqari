# Aqari AI Android release signing

The Android build now supports a permanent release keystore without storing the keystore in Git.

## Create the keystore once

Run this on a trusted computer with a JDK installed:

```bash
keytool -genkeypair -v -keystore aqari-release.jks -alias aqari-release -keyalg RSA -keysize 4098 -validity 10000
```

Choose strong, unique passwords. Keep the generated `aqari-release.jks` and both passwords in an encrypted password manager and a separate secure backup. Never commit the keystore to this repository or send it in chat.

## Add GitHub Actions secrets

In the repository, open **Settings → Secrets and variables → Actions → New repository secret** and add:

- `AQARI_RELEASE_KEYSTORE_BASE64`: base64 encoding of the complete `aqari-release.jks` file.
- `AQARI_RELEASE_STORE_PASSWORD`: keystore password.
- `AQARI_RELEASE_KEY_ALIAS`: `aqari-release` (or the exact alias selected above).
- `AQARI_RELEASE_KEY_PASSWORD`: key password.

Linux/macOS base64:
```bash
base64 -w 0 aqari-release.jks
```

PowerShell:
```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("aqari-release.jks"))
```

Paste the resulting base64 string only into the GitHub secret value field. Do not put it in a commit, issue, pull request, or workflow log.

## Build behavior

- The workflow continues to build the debug APK for internal development.
- When all four secrets exist, it additionally builds, verifies, and uploads the signed release APK as `aqari-ai-sy-release`.
- The Gradle release configuration decodes the keystore only into the temporary build directory.
- App version baseline is now 1.01 / versionCode 101.

## Important migration warning

The existing debug APK certificate has not yet been compared with a locally installed copy. A release-signed APK may not install as an in-place update over an APK signed with a different debug certificate. Before distributing the release APK, compare its signing certificate with the installed build and back up any important local app data. Never uninstall the old app until its data is safe.

Keep this keystore for every future release. Losing it can prevent future updates under the same Android signing identity.
