<p align="center">
  <img src="docs/icon.png" width="112" alt="Lumen icon">
</p>

<h1 align="center">Lumen</h1>

<p align="center">
  A local video and music player for Android phones and tablets.<br>
  Your files stay on your device. Internet is used for subtitle search.
</p>

<p align="center">
  <a href="https://github.com/smith-png/Lumen/releases/latest"><img src="https://img.shields.io/github/v/release/smith-png/Lumen?label=download&color=c8713f" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-c8713f" alt="Android 8.0 or newer">
  <img src="https://img.shields.io/badge/Kotlin-Compose-c8713f" alt="Kotlin and Compose">
</p>

## Screenshots

| Library | Player |
| :---: | :---: |
| <img src="docs/screenshots/library.png" alt="Library"> | <img src="docs/screenshots/player.png" alt="Player"> |
| **Side panel** | **Playlists** |
| <img src="docs/screenshots/panel.png" alt="Side panel"> | <img src="docs/screenshots/playlists.png" alt="Playlists"> |

## Features

**Library**
- Videos, Music, Folders and Playlists tabs, with search and sorting
- Playlists you can create, rename, reorder and bulk delete
- Play queue, resume playback and mini player

**Video player**
- Gestures for seeking, brightness, volume, pinch to zoom and hold to speed up
- Playback speed, fit and aspect modes, rotation, screen lock
- Subtitles (SRT, VTT, SSA), with styling and manual subtitle and audio delay
- Picture-in-picture, background audio, A-B repeat, sleep timer
- Media3 ExoPlayer with an FFmpeg extension for extra formats

**Audio**
- Equaliser and volume boost

**Appearance**
- Light and dark themes, AMOLED black, a choice of accent colours with a matching app icon
- Separate layouts for phones and tablets

## Requirements

Android 8.0 (API 26) or newer.

## Permissions

| Permission | Why |
| --- | --- |
| Videos and audio (storage on older Android) | To list and play your files |
| Foreground service | To keep playing in the background |
| Notifications | To show playback controls |
| Internet | To search for subtitles online |

## Built with

Kotlin, Jetpack Compose, Material 3 and Media3. Icons are from [Phosphor](https://phosphoricons.com).

## Build a release

Releases are built by GitHub Actions, so no computer is needed.

1. Open **Actions**, then **Lumen Android Release**.
2. Choose **Run workflow** and enter a new tag, such as `v1.0.1`.
3. Download the APK from **Releases** when the run turns green.

The workflow needs these repository secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD` and `ANDROID_KEY_PASSWORD`. Never commit the keystore or its passwords.

## Apply an update

1. Upload one update zip to the repository root on `main`.
2. **Apply Update Zip** unpacks it, commits the changes and removes the zip.

The zip mirrors the repository paths. It can add or replace files, but not delete them, and it skips `.github`.

## Project layout

All code is under `app/src/main/java/com/example/`.

| Folder | Contents |
| --- | --- |
| `ui/screens` | Library, settings and splash screens |
| `ui/player` | Player, controls and side panel |
| `ui/components` | Shared interface pieces and playlists |
| `ui/theme`, `ui/icons` | Colours, type and icons |
| `playback` | Playback service and audio processing |
| `data` | Media scanning and saved preferences |
| `viewmodel` | App state |

---

<p align="center">Made by <a href="https://github.com/smith-png">smith-png</a></p>
