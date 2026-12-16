# Money

Money is an Android finance tracker built with Kotlin and Jetpack Compose. Add your own bank, savings, credit card, or cash accounts and track balances and transactions manually. Optional Gmail import supports only the bank alerts the app can recognize, and a Gemini-powered spending coach is available through Firebase AI Logic.

## Get Money on Android

### [Download the latest APK for Android](https://github.com/vaibbhubb/Money/releases/latest/download/app-debug.apk)

Download the APK on your Android phone, open it, and follow the install prompt. If asked, allow your browser or file manager to install apps from this source. Money supports Android 7.0 (API 24) and newer.

The APK is published with each versioned GitHub Release. You can also [browse all releases](https://github.com/vaibbhubb/Money/releases) or [read about the app](https://vaibbhubb.in/money/).

## Set up your accounts

1. Sign in and choose **Add account**.
2. Enter your own bank or wallet name, choose an account type, and set its opening balance. For a credit card, enter the outstanding amount rather than your available credit.
3. Open the ledger to add transactions. No bank login or Gmail connection is needed for manual tracking.

Existing accounts and transactions stay in place. Gmail import is optional and currently checks for recognized Kotak, Slice, and Punjab National Bank alerts. It skips alerts it cannot safely match; you can enter those transactions manually.

## Google sign-in and CI signing

Google sign-in requires the Android app's signing certificate SHA-1 to be registered in Firebase. CI must reuse the same keystore on every build; a newly generated key changes the fingerprint and breaks Google sign-in and in-place app updates.

1. Create a persistent debug keystore with the alias and passwords expected by `app/build.gradle.kts` (`androiddebugkey` / `android`), or use an existing key you control. Run this in PowerShell from the project root (use Android Studio's JBR `keytool` if it is not on `PATH`):

	```powershell
	keytool -genkeypair -v -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Money Debug,O=Money,C=IN"
	```
2. Read its SHA-1 with `keytool -list -v -keystore debug.keystore -alias androiddebugkey -storepass android`.
3. In Firebase Console, add that SHA-1 to the Android app `com.aistudio.moneytracker.kzvqpm`. Ensure Google is enabled under Authentication sign-in providers, then download the refreshed `google-services.json` and replace `app/google-services.json`.
4. Add a GitHub Actions repository secret named `ANDROID_DEBUG_KEYSTORE_BASE64`. On Windows, generate its value locally with `[Convert]::ToBase64String([IO.File]::ReadAllBytes('.\debug.keystore'))`. Do not commit or share the keystore itself.
5. Push to `main` or run the workflow manually. CI compares the keystore SHA-1 with the Android OAuth client in `google-services.json` and refuses to package on a mismatch. The job summary shows the signing fingerprints used by the build. Google sign-in must still be exercised on a device with Google Play services; CI cannot verify the interactive account flow.

The current Firebase config contains a registered Android certificate fingerprint. If you choose a different keystore, register its SHA-1 in Firebase and refresh `google-services.json` before expecting Google sign-in to work.

## Making the app available to other users

The app does not restrict sign-in to particular email addresses. Enable Google as a Firebase Authentication provider to allow Google accounts to sign in; user data is separated by Firebase UID. For Gmail sync, the app requests `https://www.googleapis.com/auth/gmail.readonly`. Configure the Google OAuth consent screen for an external audience. While the consent screen is in Testing, only listed test users can use it; broad Gmail access requires completing Google's verification requirements for the requested scope. Register the signing SHA-1 for every distributed signing certificate, including Google Play App Signing if the app is later published through Play.

## Local development

Open the project in Android Studio and allow Gradle sync. Provide `app/google-services.json` for the configured Firebase project and a matching root `debug.keystore` for the debug build. Run the app on an Android device or emulator with Google Play services. Gmail access is requested separately from Google sign-in and remains user-authorized.

Run the local unit tests with:

```bash
./gradlew testDebugUnitTest
```

## Data and security

Transaction and coach data is stored in user-scoped Firestore paths protected by `firestore.rules`. Gmail sync is user-initiated and uses the Gmail read-only scope. Firebase client configuration values in `google-services.json` are public app identifiers, not server secrets; restrict the associated APIs in Google Cloud and never add service-account private keys to the app or repository.