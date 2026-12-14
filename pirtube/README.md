# PirTube

PirTube is an independent Android video discovery client built with Kotlin and Jetpack Compose.

## Current functionality
- Popular videos through YouTube Data API v3.
- Video search through YouTube Data API v3.
- API key setting stored locally in app preferences.
- Video thumbnails and channel names.
- Opens selected videos in the official YouTube app or browser.
- Dark Material 3 interface and bottom navigation.

## Configure YouTube Data API
1. Create a project in Google Cloud Console.
2. Enable YouTube Data API v3.
3. Create an API key and restrict it to the Android application before public distribution.
4. Paste the key in PirTube Settings.

The public YouTube Data API does not expose Google's personalized Home recommendations feed or user subscriptions without OAuth scopes and consent. The current Home screen uses the most-popular chart; personalized local ranking and OAuth-based subscription support are future work.

## Build
Requires JDK 17 and Gradle 8.9:
`gradle -p pirtube :app:assembleDebug`

APK output: `pirtube/app/build/outputs/apk/debug/app-debug.apk`

## Licensing
NewPipeExtractor is GPL-3.0. Review its obligations before distributing builds that include it.
