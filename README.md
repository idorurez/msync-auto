# msync-auto

Android Auto music player companion app for msync.

## Features

- **Android Auto Integration** — Browse and play music from your car
- **Browse by**: All Songs, Artists, Albums, Folders
- **Plays any music** synced via msync or already on your device
- **MediaStore integration** — Uses Android's media database
- **ExoPlayer** — High-quality audio playback

## Building

1. Open in Android Studio (Arctic Fox or later)
2. Sync Gradle
3. Build → Build APK

## Installing

1. Install the APK on your phone
2. Open the app once to grant storage permissions
3. Connect phone to car with Android Auto
4. Open "msync auto" from the Android Auto music apps

## Project Structure

```
app/src/main/
├── java/com/msync/auto/
│   ├── MusicService.kt      # MediaBrowserService for Android Auto
│   ├── PlaybackManager.kt   # ExoPlayer wrapper
│   ├── MusicLibrary.kt      # Scans device for music
│   └── MainActivity.kt      # Phone UI (permissions)
├── res/
│   ├── xml/automotive_app_desc.xml   # Android Auto declaration
│   ├── layout/activity_main.xml
│   └── values/
└── AndroidManifest.xml
```

## How It Works

1. **MusicService** extends `MediaBrowserServiceCompat`
2. When Android Auto connects, it calls `onGetRoot()` and `onLoadChildren()`
3. We return `MediaItem` objects for browsing (artists, albums, songs)
4. When user taps a song, `onPlayFromMediaId()` is called
5. **PlaybackManager** uses ExoPlayer to play the audio
6. **MediaSession** sends playback state back to Android Auto

## Permissions

- `READ_MEDIA_AUDIO` (Android 13+) or `READ_EXTERNAL_STORAGE`
- `FOREGROUND_SERVICE_MEDIA_PLAYBACK`

## TODO

- [ ] Ratings sync from msync metadata
- [ ] Playlists support
- [ ] Search functionality
- [ ] Now playing queue management
- [ ] Album art improvements

## License

MIT
