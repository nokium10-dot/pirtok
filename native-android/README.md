# Pirtok Native Android
Native Android client built with Kotlin, Jetpack Compose and Media3. It connects to the existing Firebase project and Cloudinary upload preset, keeping the current Firestore video collection as its data source.

## Stable app identity
- Application ID: `com.nokium.pirtok`
- First native release: `3.0.0`, versionCode `30`
- Current feature build: `3.1.0`, versionCode `31`
- Keep the application ID and signing key unchanged for every future release. Increase versionCode for each update.

## First release signing setup
Before producing the first installable release, create one private Android keystore and add it to GitHub repository Actions secrets. Never commit the keystore or passwords.

Add these secrets:
- `PIRTOK_KEYSTORE_BASE64` — base64 content of the JKS file
- `PIRTOK_KEYSTORE_PASSWORD`
- `PIRTOK_KEY_ALIAS`
- `PIRTOK_KEY_PASSWORD`

Keep a secure backup of the keystore and passwords. Losing the signing key prevents ordinary in-place updates. The workflow intentionally refuses to publish an APK without the stable key.

## First migration milestone
Firebase anonymous authentication, live Firestore video feed, Cloudinary upload, basic search, profile shell and live like counts. Comments, follows, history, notifications and the remaining profile/settings features will be migrated next.


## Version 3.1.0 features
- Compact floating bottom navigation.
- Media3 seek bar with elapsed/total time and tap-to-pause.
- Email/password registration and sign-in (Firebase Authentication).
- Google sign-in UI and Firebase credential flow.
- Editable display name, handle, bio and avatar upload.
- Comments, likes, follows, favorites and watch history.
- Notifications for likes, comments and new followers.
- Direct-message threads stored in Firestore.

## Google sign-in setup
1. In Firebase Console, open Authentication -> Sign-in method and enable Email/Password and Google.
2. Configure the Android app OAuth client for package `com.nokium.pirtok` and the SHA-1/SHA-256 fingerprints of the release signing key.
3. Create or locate the OAuth **Web application** client ID in Google Cloud credentials.
4. Add a GitHub Actions repository secret named `PIRTOK_GOOGLE_WEB_CLIENT_ID` containing that Web client ID.
5. Run the native APK workflow again.

Email/password registration works without the Google secret. Google sign-in displays a setup message until the secret is configured and the Firebase provider is enabled.

## Firestore collections used by 3.1.0
- `users/{uid}`: profile fields.
- `users/{uid}/following/{targetUid}`
- `users/{uid}/favorites/{videoId}`
- `users/{uid}/history/{videoId}`
- `users/{uid}/notifications/{notificationId}`
- `users/{uid}/chats/{chatId}`
- `videos/{videoId}/likes/{uid}`
- `videos/{videoId}/comments/{commentId}`
- `chats/{chatId}/messages/{messageId}`

The updated firestore.rules file is included in this branch, but GitHub commits do not automatically publish Firebase rules. Before using comments, notifications and direct messages, copy the rules from this file into Firebase Console -> Firestore Database -> Rules and click Publish. Do not enable public unrestricted writes.
