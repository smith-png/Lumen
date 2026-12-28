# Lumen handoff: Batch A and Rainforest fix (29 Dec 2026)

Base: `main` at `290d405`. Delivered as `update.zip`. **Not compiled**: the chat had no Android SDK.

## Changed
- **Rainforest:** countdowns keep one daylight, so leaf layers are painted once. Clock mode still follows the day, without gliding between colours. Alarm screen fades up from the sky colour.
- **Headers:** one `PageHeader` (`ui/components/PageHeader.kt`) for Timer, Wellbeing, Games, 2048, Cube and Nearby Share; library titles use the same style. 28sp tablet, 22sp phone.
- **Transitions:** `TabletRailFrame` stays outside the page animation; rail icons crossfade between library and modules.
- **App update:** Settings > About > App update. Code in `update/`. Needs `REQUEST_INSTALL_PACKAGES`; uses AndroidX FileProvider. A release needs an `.apk` asset with a GitHub sha256 digest and a `vX.Y.Z` tag.

## To do
1. Run Build Check. Fix any compile errors before releasing.
2. Edit `.github/workflows/cleanup.yml` on GitHub before running Cleanup releases (it keeps only `v1.0.0`):
   remove the `KEEP: v1.0.0` line and add `KEEP=$(gh release view --json tagName -q .tagName)` after `set -euo pipefail`.
3. Release `v1.0.13`, install by hand, then release `v1.0.14` to test the updater.
4. Test phone and tablet, portrait and landscape.

## Next
- Batch B (Nearby Share), prototype first. Then C (timer controls).
- Cherry blossom and Pine forest: optimise after the planned batches.
