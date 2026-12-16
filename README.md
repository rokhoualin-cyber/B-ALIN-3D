# B-ALIN 3D Android v1.2.0

- Android app using a WebView interface and Media3 ExoPlayer.
- Loads M3U playlists over HTTP/HTTPS, parses channel names and group-title.
- Search, category filters, favorites, Arabic/French/English UI.
- Plays selected streams inside the app.

## Build
Open this folder in Android Studio, allow Gradle sync, then choose Build > Build Bundle(s) / APK(s) > Build APK(s).

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`

The GitHub Actions Android build has completed successfully. Playback and remote-control behavior still need verification on a physical phone and Android TV device. Use only streams you are authorized to access. Cleartext HTTP is enabled for compatibility; HTTPS is recommended.
