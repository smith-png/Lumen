# Lumen handoff: scene tint, clock widget, scene stills (28 Dec 2026)

Base: 38ae132. Delivered as lumen-ocean-scene.zip (replaces the earlier zip). Not compiled.

- Removed the disc behind the timer dial (Mountain dawn, Moonlit night, City skyline).
- Removed the clock widget. Placed clock widgets disappear after installing.
- Music widget: songs without a cover show one of six scene stills, fixed per song.
- Picker previews for Now playing and Continue watching redrawn with the new scene art.
- Stills are hand-drawn approximations of the app scenes, not captures.

## Check
1. Run Build Check.
2. All three timer tabs on the three scenes: tick and digit readability, especially City skyline.
3. Play a song without a cover, and one with a cover.
4. Widget picker: three widgets, no Clock.

## Ocean sunset scene
- New timer scene, added at the end of the enum. Drawn by drawOcean in SceneArt.kt, ported from the prototype.
- Check: smoothness and battery, reset (sets, then rises), immersive view, alarm screen, landscape.

## Follow-up (28 Dec)
- Ocean: only the sun reflection on the water, flowing towards the viewer; soft clouds pass overhead.
- Moonlit night: no ridge outline, softer far colour, mist; plain moon without glow or craters.
- Not compiled. Run Build Check, then check cloud smoothness and the night hills.

## Waves (28 Dec)
- Ocean sunset: sets of three broken crests roll towards the viewer. Not compiled. Check smoothness on the tablet.
