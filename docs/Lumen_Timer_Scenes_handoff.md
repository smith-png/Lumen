# Lumen handoff: animated timer scenes

## Status (28 Dec 2026)
Mountain dawn, Moonlit night and City skyline are in this update. **Not compiled**: run Build Check after applying.
Ocean sunset is on hold.

## Changed
- `timer/SceneArt.kt` (new): one draw function per new scene.
- `timer/Scenes.kt`: three entries added at the end of `Scene`, their colours, dial backing, city blur and window easing.
- `timer/ClockDigits.kt`: digit colours.
- `timer/TimerScreen.kt`: status bar icons, dial backing.
- `ui/screens/TimeSettings.kt`: picker lists every scene.

## Notes
- Dawn hills and Desert dusk are kept. Widgets are unchanged.
- City blur uses `Modifier.blur`, which needs Android 12. Older versions show it sharp.
- Add Ocean sunset at the end of `Scene`; the saved choice is an ordinal.

## Check on device
1. Each scene in Pomodoro, Timer and Clock, portrait and landscape, tablet and phone.
2. Immersive: sun or moon stays above the digits; the scene button cycles all six choices.
3. Alarm screen shows the still picture.
4. City: smoothness, and battery over a long session.
