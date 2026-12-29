# Evenlight: notes for Claude

Steady screen brightness for Gen5W head units (Android 4.4). One app (`com.nemesis.evenlight`) as a NEMESIS package
(`package/`, id `evenlight`) and an HMG-API mod (`evenlight/`). Maintainer: zpoon (Nick). Not on a car yet (2026-12-28).

## Rules
- The only things set: the screen's mode (automatic / by hand) and its level (`Screen`; review in `notes/brightness.md`). Nothing else in the car, and never the car's own `Settings.System` keys (read only).
- What the car had is on storage (`files/taken`) before the first change, and goes back on every way out: the switch, NEMESIS removal (`preun.sh`), HMG-API off or removal (`evenlight/svc/guard.sh`). A new way out needs a test in `tests/test_scripts.sh`.
- The owner's own change of brightness wins. No reading from the sensor: touch nothing.
- `light.csv` holds light, level, day/night and Park only: no position, no speed.
- Commits authored as Nick, Claude only as co-author, no links to sessions. Builds for cars come from GitHub Actions once there's a repo.

## Layout
- `core/Light` (sensor scale), `core/Curve`, `core/Steady` (when to change; all the judgement is here: add a drive to `CoreTest` for every change).
- `Keeper` (service, one thread), `Screen` (the car's managers by name), `Panel` (the one screen), `Restore` (gives the screen back without the app).
- `tests/java/CarTest` runs the real `Keeper` against a pretend car (`tools/preview/stubs/com/hkmc`) on a virtual clock. `tools/preview/run.sh` draws the screens and checks them; there should be no AUDIT line.

## Not known yet (light.csv from a car answers most)
- What the sensor really reads, night to noon, and which of its two scales a car has (`Light`).
- Whether manual mode also sets the instrument cluster, and whether it survives a restart.
- Whether the car notes levels set this way in its own settings (`Keeper.owner` allows for it).
- Day/night colours of the screen are the car's own and still change with its own rule.
