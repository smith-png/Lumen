# Lumen optimization handoff

29 December 2026. The update bar and panel fixes were built on commit `885b48b`. **Not compiled or run**: run Build Check, then test on the tablet.

## Done

**Transfer and update bars:** both now use the player's seek bar gradient line (`drawLineBar`). In this project "glow bar" means that line, not a glow effect.

**Batch 1, cleanup:** removed `roundButton` (and `WidgetIcons.kt`), `blit`, `env`, `showAll`, `openModuleActivity`, the helpers only they used (including `openTimers`), and 14 unreferenced drawables.

**Batch 2, smoothness:**
- Player checks position every 1 s when paused (250 ms when playing); seeks update at once.
- Position changes redraw the player's bottom controls, not the whole player.
- City skyline: the blur pass is replaced by drawing at one third size and scaling up. Adjust `CITY_SOFT` in `Scenes.kt`.
- Dawn hills and Desert dusk reuse their shapes between frames.
- Watch progress is only collected while the screen is visible.

**Batch 3, startup and size:**
- Added a hand-written `baseline-prof.txt` (not measured).
- APK now ships `arm64-v8a` and `armeabi-v7a` only, so x86 emulators cannot run it. To undo, delete the `ndk` line in `app/build.gradle.kts`.

**Resource monitor:** new row on About. Graphs processor, memory, download, upload, frames and threads, plus storage. Samples only while open, or with "Keep recording" on (5 minutes; off again after an app restart). Code: `monitor/ResourceMonitor.kt`, `ui/screens/ResourceMonitorOverlay.kt`. No GPU or per-app battery figures.

**Update panel lag:** its window now covers the screen and stays one size, so only the card animates (`update/UpdateOverlay.kt`). Tap outside still closes it.

## Left alone
- Hidden-scene animation: not changed; the frame clock is expected to pause in the background (not tested).
- Gradients that change every frame.
- Subtitle search results list: no reliably unique ID to use as a key.
- Splitting the large player and timer files (optional).

## Check on the tablet
1. Send and receive a file: thin bar.
2. Video: play, pause, double-tap seek, drag the seek bar.
3. City skyline: softness should look close to before.
4. Aurora, Dawn hills, Desert dusk: look unchanged.
5. A video format that needed the extra decoder still plays.
6. Widgets and the share notification look right.
7. Compare the new APK size with the previous release.
8. Open About, Resource monitor: graphs move. Turn on Keep recording, play a video, come back.
9. Send a file with recording on: check upload and download show the transfer.
10. Open Update: the card should grow smoothly, close on an outside tap, and stay open on a tap inside.

## Visual fixes

- Scene picker: picture inset inside its frame, so no colour bleeds past the edge; selected scene has a thin accent outline.
- Aurora night: stays night at every hour in Clock mode (it had a washed-out daytime sky). Timer mode still moves from dusk to sunrise.
- Selection: thin accent outline on video and song artwork (grid and Continue watching), on list rows, and on the selected folder. Same tick as before, much lighter tint.
- To check: long-press a video, a song and a list row; open the scene picker; view Aurora night on Clock in daytime.
