# Dimwit: notes for Claude

Steady screen brightness for Gen5W head units (Android 4.4). One app (`com.nemesis.dimwit`) as a NEMESIS package
(`package/`, id `dimwit`) and an HMG-API mod (`dimwit/`). Maintainer: zpoon (Nick). Not on a car yet (2026-12-28; installed on Nick's car 2026-12-29, brightness not working yet).

## Rules
- The only things set: the screen's mode (automatic / by hand), its level, and the light or dark look (`setDim`) (`Screen`; review in `notes/brightness.md`). Nothing else in the car, and never the car's own `Settings.System` keys (read only).
- What the car had is on storage (`files/taken`) before the first change, and goes back on every way out: the switch, NEMESIS removal (`preun.sh`), HMG-API off or removal (`dimwit/svc/guard.sh`). A new way out needs a test in `tests/test_scripts.sh`.
- The tint (`Tint`, `core/Shade`) never covers a camera: off at any sign of one (`Cameras`), and never shown if the car's camera service can't be reached. A new camera sign only ever adds to that. No sleep or health claims for warmth.
- No list of car models: the car tells (`isNewLightSensorOn`, from its MICOM at start; the service has the same structure in the US Ioniq 5, a US Kia and an Indian Hyundai build). A US 2023 Ioniq 5 SEL (Nick's, 260903) says no (2026-12-29): `Screen.PAIR`, a day and a night level that the car jumps between; both are set to the same. Their range isn't in the firmware, so it's learned from the car's own slider (`Keeper.setup`): never guess it. Say "should work" until an owner's log confirms a model.
- The owner's own change of brightness wins. No reading from the sensor: touch nothing.
- Dark road mode (`Keeper.road`) starts only in the dark, ends by itself in daylight and is never kept over a restart: a screen that dim can't be read by day.
- A curve is only changed by the owner: dragged, "Keep it", or `core/Lesson` with "Learn by itself" on. No questions or pop-ups while driving, only the answer to a key press.
- `light.csv` holds light, level, day/night and Park only: no position, no speed.
- Commits authored as Nick, Claude only as co-author, no links to sessions. Builds for cars come from GitHub Actions once there's a repo.

## Layout
- `core/Light` (sensor scale), `core/Curve`, `core/Steady` (when to change; all the judgement is here: add a drive to `CoreTest` for every change).
- `Keeper` (service, one thread), `Screen` (the car's managers by name), `Panel` (Brightness, Warmth, Settings), `Keys` (the star keys, after Kilowatch's), `Cameras`, `Tint`, `Restore` (gives the screen back without the app).
- `tests/java/CarTest` runs the real `Keeper` against a pretend car (`tools/preview/stubs/com/hkmc`) on a virtual clock. `tools/preview/run.sh` draws the screens and checks them; there should be no AUDIT line.

## Not known yet (light.csv from a car answers most)
- On an older car: what range the levels have, whether setting the level not in use changes the screen, and whether the sensor's readings come at all (without: the car's own day or night after a minute).
- Nick's car, 2026-12-29 1 AM: day 5, night 5, light 0, as a broadcast. Whether 0 is the dark or no sensor: a torch on the dash or a morning tells. Until it has said anything else, 0 isn't used (`Keeper.lit`).
- What the sensor really reads, night to noon, and which of its two scales a car has (`Light`).
- Whether manual mode also sets the instrument cluster, and whether it survives a restart.
- The star keys here (Kilowatch's same calls work on a US Ioniq 5 260903), as the package and as the mod.
- Whether the car notes a hand-set level in `LEVEL_KEYS` at once: learning depends on it.
- Whether the car notes levels set this way in its own settings (`Keeper.owner` allows for it).
- Whether the tint shows over CarPlay's and Android Auto's video (they're ordinary video surfaces, and the tint is on the top layer), and whether it costs smoothness there: "Try it for 30 s".
- How soon it goes when reverse is chosen, and whether surround-view cars name their pictures as `Cameras` expects (only a rear-camera car can be tried by Nick).
- Whether `setDim` also changes the instrument cluster, or the brightness while that is the car's.
- `app/stubs`: a few of the car's classes, to compile against; they must never be in the app.
