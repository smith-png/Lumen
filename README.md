<h1 align="center">Lumen</h1>

<p align="center">
  Media player, notes and timers for Android phones and tablets.<br>
  Your files stay on your device. Internet is used for subtitle search.
</p>

<p align="center">
  <a href="https://github.com/smith-png/Lumen/releases/latest"><img src="https://img.shields.io/github/v/release/smith-png/Lumen?label=download&color=c8713f" alt="Latest release"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-c8713f" alt="Android 8.0 or newer">
  <img src="https://img.shields.io/badge/Kotlin-Compose-c8713f" alt="Kotlin and Compose">
</p>

## Features

The welcome screen opens four modules: Notes, Media Player, Timers and Miscellaneous. You can switch between them from the menu or set one to open at launch.

### Media Player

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

### Notes (early version)

- Markdown notes saved as plain `.md` files, with labels, pins, archive and trash
- Live preview, checklists, callouts and a formatting toolbar
- `[[links]]`, backlinks, tags and a Recent filter
- A test screen for PDF highlighting and stylus writing (marks are not saved yet)

See the [notes build plan](docs/Lumen_Notes_build_plan.md) for what comes next.

### Timers

- Clock with scenes and a flip style, Pomodoro, countdown timers and alarms

### Miscellaneous

- Games, including a 3×3 cube and 2048
- Direct file sharing between Android devices, paired by QR code
- Digital wellbeing page showing how you use Lumen

## Requirements

Android 8.0 (API 26) or newer.

## Permissions

| Permission | Why |
| --- | --- |
| Videos and audio (storage on older Android) | To list and play your files |
| All files access (optional) | To keep notes in Documents/Lumen Notes |
| Foreground service and wake lock | To keep playback, alarms and transfers running |
| Notifications, exact alarms, full screen, vibrate, start at boot | For playback controls, timers and alarms |
| Camera | To scan the sharing QR code |
| Wi-Fi, network and location (Android 12 and older) | To connect two devices for sharing |
| Internet | To search for subtitles online |

## Built with

Kotlin, Jetpack Compose, Material 3, Media3, Jetpack Ink, CameraX and ZXing. Icons are from [Phosphor](https://phosphoricons.com).

## Project layout

All code is under `app/src/main/java/com/example/`.

| Folder | Contents |
| --- | --- |
| `ui/screens` | Library, settings and splash screens |
| `ui/player` | Player, controls and side panel |
| `ui/components` | Shared interface pieces and playlists |
| `ui/theme`, `ui/icons` | Colours, type and icons |
| `playback` | Playback service and audio processing |
| `notes` | Markdown notes and the stylus test |
| `timer` | Clock, Pomodoro, timers and alarms |
| `games`, `share`, `wellbeing` | Miscellaneous modules |
| `data` | Media scanning and saved preferences |
| `viewmodel` | App state |

---

<p align="center">Made by <a href="https://github.com/smith-png">smith-png</a></p>
