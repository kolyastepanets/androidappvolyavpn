# Volya VPN — Android

WireGuard-based VPN client for the Volya backend.

- **Min SDK:** 26 · **Target/Compile SDK:** 35
- **Stack:** Kotlin, Jetpack Compose, Hilt, Retrofit/OkHttp/Moshi, WireGuard tunnel
- **Auth:** JWT issued by the Rails backend; stored in `EncryptedSharedPreferences`
  and attached/harvested by `AuthInterceptor`.

## Build

```bash
./gradlew :app:assembleDebug
```

Debug builds talk to `http://10.0.2.2:4000` (host machine from the emulator);
release builds talk to `https://volyavpn.com`.

## Sign in with Google

The app obtains a Google ID token natively via Credential Manager and posts it to
`POST /api/v1/auth/google`; the backend verifies it and returns a JWT, exactly like
email/password login. **No client secret is involved** — only OAuth client IDs.

### One-time Google Cloud setup

1. **Get your signing SHA-1.** For debug:
   ```bash
   keytool -list -v -keystore ~/.android/debug.keystore \
     -alias androiddebugkey -storepass android -keypass android | grep SHA1
   ```
   Repeat with your release keystore (or Play App Signing SHA-1) for production.

2. In [Google Cloud Console](https://console.cloud.google.com) → **APIs & Services**:
   - **OAuth consent screen** — External; fill app name + support email. Add your
     test accounts (or Publish). Default `email`/`profile`/`openid` scopes are enough.
   - **Credentials → Create credentials → OAuth client ID → Android**
     - Package name: `com.volya.vpn`
     - SHA-1: the value(s) from step 1.
   - **Credentials → Create credentials → OAuth client ID → Web application**
     - This is the **server client ID**. Copy its Client ID
       (`...apps.googleusercontent.com`). The web *secret* is **not used**.

3. **Configure the app.** Put the **Web** client ID into `~/.gradle/gradle.properties`
   (preferred — stays out of git) or this project's `gradle.properties`:
   ```properties
   GOOGLE_SERVER_CLIENT_ID=1234567890-abcdefg.apps.googleusercontent.com
   ```
   See `gradle.properties.example`. It is read into `BuildConfig.GOOGLE_SERVER_CLIENT_ID`.

4. **Configure the server.** Set the same Web client ID as the Rails backend's
   `GOOGLE_WEB_CLIENT_ID` env var, and the Android client ID as `GOOGLE_ANDROID_CLIENT_ID`.
   These are the audiences the server verifies ID tokens against.

### Which value goes where

| Value | Type | Used by |
|---|---|---|
| Android client ID | Android OAuth client | `GOOGLE_ANDROID_CLIENT_ID` (server); ties package + SHA-1 |
| **Web client ID** | Web OAuth client | `GOOGLE_SERVER_CLIENT_ID` (app) **and** `GOOGLE_WEB_CLIENT_ID` (server) |
| Web client *secret* | — | Not used |

### Troubleshooting

- **No accounts shown / `getCredential` fails** → SHA-1 doesn't match the keystore you
  built with. Add the correct debug/release/Play SHA-1.
- **Helper throws "GOOGLE_SERVER_CLIENT_ID is not configured"** → property missing/blank;
  rebuild after editing `gradle.properties`.
- **Server returns 401 "Google sign in failed"** → audience mismatch; the app's
  `GOOGLE_SERVER_CLIENT_ID` must equal the server's `GOOGLE_WEB_CLIENT_ID`.
- **"Access blocked: app not verified"** during testing → add the account under
  OAuth consent screen → Test users, or publish the consent screen.
