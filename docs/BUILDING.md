# Building secur-ify

## Building in the cloud (GitHub Actions)

The workflow (`.github/workflows/build-apk.yml`) runs on every pull request, on
pushes to `main`, and by hand from the Actions tab. It has two jobs:

- **Build secur-ify APK**: unit tests, then one signed release APK.
- **Smoke test on an emulator**: opens every screen and flips every setting on an
  Android emulator, then taps around the shrunk release build at random. It's slow,
  so it only runs by hand with "emulator tests" ticked, or on a pull request with the
  `emulator-tests` label.

### Getting the APK

1. Open the repository's **Actions** tab and pick the latest green **Build APK** run.
2. Under **Artifacts**, download `securify-<run number>`.
3. Unzip it to get `securify-<run number>.apk`, copy it to the device and open it.
   Android will ask you to allow installs from that app the first time.

Artifacts are kept for 30 days. Android 10 or newer is needed.

### Release signing

The APK is signed with the key in these repository secrets, so each build installs
over the last one:

- `ANDROID_KEYSTORE_BASE64` (the `.jks` file, base64 encoded)
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

Without them the APK is signed with the debug key. Keep the `.jks` file and its
password backed up outside the repository: losing them means users have to
uninstall before they can update. Key files are listed in `.gitignore`.

### Google backup set-up

Sync and backup use Google Play services sign-in and the Drive API's private app folder
(`drive.appdata` scope). It needs, once, in a Google Cloud project:

1. The Google Drive API turned on.
2. An OAuth consent screen (External, Testing is fine; add your own Google account as a test user).
3. An OAuth client of type Android, for package `com.zr.securify` and the SHA-1 of the release signing key.

No client ID goes in the code: Play services matches the app by its package and key.

## Building locally

Needs JDK 17 and the Android SDK (platform 37). On Linux, `tools/setup.sh` installs the SDK.

```bash
tools/shots.sh                       # pictures of the main screens, no phone needed
tools/readme/make.sh                 # the pictures in the README
./gradlew testDebugUnitTest          # unit tests
./gradlew connectedDebugAndroidTest  # emulator tests, with a device running
./gradlew assembleRelease            # app/build/outputs/apk/release/
```

## Permissions

Internet and network state. Camera, microphone and location are asked only when a
normal tab's site asks and you allow it; secure tabs never get them.

[Back to the README](../README.md)
