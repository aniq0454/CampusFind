# CampusFind

CampusFind is a native Android lost-and-found board for UiTM Shah Alam. Signed-in users can browse and search the shared board, publish item reports, and edit, mark returned or delete their own reports.

## Open and build

Open this folder in Android Studio. Use the bundled JBR, Android SDK Platform 36 and the included Gradle wrapper. The app supports Android 7.0 (API 24) and later. In Git Bash on the coursework machine:

```bash
export JAVA_HOME='C:\Program Files\Android\Android Studio\jbr'
export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_HOME='C:/Users/PC/AppData/Local/Android/Sdk'
./gradlew.bat :app:assembleProductionDebug :app:assembleDemoDebug
./gradlew.bat :app:testProductionDebugUnitTest :app:testDemoDebugUnitTest :app:lintProductionDebug :app:lintDemoDebug
```

| Flavor | Package | Installable development APK |
| --- | --- | --- |
| Production | `my.edu.uitm.campusfind` | `app/build/outputs/apk/production/debug/app-production-debug.apk` |
| Coursework demo | `my.edu.uitm.campusfind.demo` | `app/build/outputs/apk/demo/debug/app-demo-debug.apk` |

Both APKs use the Android debug certificate. For distribution, configure your own release signing and build `:app:assembleProductionRelease`.

## Coursework demo without a Firebase account

From this project folder, start the Firebase CLI Emulator Suite with JDK 21+ and Node.js installed. This command uses the tested CLI version and does not require a global Firebase install or a sign-in:

```bash
npx firebase-tools@15.39.0 emulators:start --only auth,database --project demo-campusfind
```

Wait for **All emulators ready!** before opening the app or running the rules smoke test.

The Auth and Realtime Database emulators listen on localhost ports `9099` and `9000`; the UI is `http://127.0.0.1:4000`. The demo APK uses `10.0.2.2` by default for Android Virtual Devices and reads `demo-campusfind-default-rtdb`. Use fictional emails (such as `demo-owner@example.test` and `demo-viewer@example.test`), fictional reports and a staged object photo. The demo database starts empty. Reset links are shown by the Auth Emulator, not sent as real mail.

### Physical Android over USB

With USB debugging enabled, the device authorized, and the same localhost Firebase emulators running, use:

```bash
./gradlew.bat :app:assembleDemoDebug -PdemoHost=127.0.0.1
adb reverse tcp:9099 tcp:9099
adb reverse tcp:9000 tcp:9000
adb install -r app/build/outputs/apk/demo/debug/app-demo-debug.apk
```

If you have the prebuilt `CampusFind-Demo-USB.apk` from the coursework folder, install it instead of rebuilding; you still need both `adb reverse` commands. With multiple devices connected, add `adb -s <device-serial>` to each ADB command. Gradle writes both demo configurations to the same output path. Rebuild without `-PdemoHost` to use the AVD host again. For a trusted LAN instead, set `-PdemoHost=<computer-LAN-IPv4>`, bind `emulators.auth.host` and `emulators.database.host` to `0.0.0.0` in a local copy of `firebase.json`, and allow those two ports on the private network. Never expose the emulator services publicly or use real data in any demo build.

### Device walkthrough

1. On the sign-in screen select **Create account**, then enter a synthetic address and a password of at least six characters. The board opens after sign-up.
2. Tap **Report** in the bottom navigation. Choose **Found**, enter `Demo blue bottle`, choose a campus area, then enter a fictional description such as `Empty blue bottle beside the reading tables`.
3. Scroll to **Optional attachments**. Use **Take photo** for a staged object. Present [`demo-tag.png`](demo-tag.png) on another screen or paper for **Scan QR tag** (`CF-DEMO-001`). Use **Capture GPS**, grant precise permission, and provide a mock GPS fix on the AVD (for example 3.07328 latitude, 101.49763 longitude). The board gets only the rounded pair, `3.073, 101.498`. On a physical device use GPS only where you are comfortable sharing the approximate position with the local demo board.
4. Tap **Publish report**, open it from **Browse**, then exercise **Edit report**, **Save changes**, and **Mark returned**. The detail page is also where attachments appear. Search for the title or the tag. Sign in with a second synthetic account to confirm it can see the report but is not offered owner actions. Switch back to the owner to test **Delete report**.
5. Tap **Account** → **Test reminder in 5 seconds**, allow notifications and keep the device unlocked with sound/heads-up enabled. The quick test requires the app process to stay alive. **Remind me tomorrow** uses an inexact local alarm; Android may delay it, and it does not survive reboot or force-stop. **Cancel reminder** and signing out clear pending reminders. Android notification and Do Not Disturb settings control whether the banner appears.
6. From the sign-in screen use **Forgot password?** to test the email password-reset request. On the demo, get the local link from the Auth Emulator.

Use a fresh UI hierarchy for pixel coordinates: resolution and runtime permission dialogs affect placement. No fixed tap coordinates are required.

After the emulators have started, `python tests/emulator_rules_smoke.py` checks the REST rules with temporary synthetic accounts and removes the report it creates. It never contacts a live project.

## Connect your own production Firebase project

Enable **Authentication → Sign-in method → Email/Password**. Create a **Realtime Database** and install `database.rules.json` as its rules before opening the app to users. Add these optional settings to the ignored root `local.properties`, or pass the same keys with Gradle `-P`:

```properties
CAMPUSFIND_FIREBASE_API_KEY=your_firebase_web_api_key
CAMPUSFIND_FIREBASE_DB_URL=https://your-project-default-rtdb.firebaseio.com
```

Use the exact HTTPS database root URL from the console (regional `firebasedatabase.app` is also supported). Rebuild the production flavor. No Firebase Gradle plugin, service account key or `google-services.json` is used. The production build does not fall back to the demo and reports missing configuration. This setup uses Firebase email/password sign-in, not UiTM SSO or institutional verification; decide who may enroll before using it outside coursework.

The board does not store account emails, addresses or contact fields in reports. It screens common contact patterns in free text, but cannot guarantee removal of all personal data from descriptions or photos. Photograph only the item. The app re-encodes photos as small JPEG thumbnails (at most 320 pixels per side and 64,000 Base64 characters) and never reverse-geocodes or retains exact GPS coordinates. The RTDB rules require authentication for board reads, enforce owner-only mutations and validate the report schema.
