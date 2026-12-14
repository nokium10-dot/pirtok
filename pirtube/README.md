# PirTube
Android app foundation in Kotlin + Jetpack Compose / Material 3.

Build with JDK 17 and Gradle 8.9:
`gradle -p pirtube :app:assembleDebug`

APK: `pirtube/app/build/outputs/apk/debug/app-debug.apk`

Included: Compose black/red UI, Dynamic Color, OkHttp DoH DNS, NewPipeExtractor Downloader adapter, Media3 ExoPlayer controller, SponsorBlock API client, Room offline metadata, WorkManager direct-file transfer, and GitHub Actions workflow.

Limitations of this initial commit: YouTube feed/search/channel/comments/Shorts extraction is not yet wired to UI; the current download worker accepts a direct media URL and does not merge adaptive audio/video tracks; background playback, PiP, gesture controls, and SponsorBlock timeline seeking still need player-screen integration. The compatibility toggle does not perform TCP/TLS ClientHello fragmentation. NewPipeExtractor is GPL-3.0; observe its license obligations before distribution.
