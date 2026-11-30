# Pirtok Native Android
Native Android client built with Kotlin, Jetpack Compose and Media3. It connects to the existing Firebase project and Cloudinary upload preset, keeping the current Firestore video collection as its data source.

## Stable app identity
- Application ID: `com.nokium.pirtok`
- First native release: `3.0.0`, versionCode `30`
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
