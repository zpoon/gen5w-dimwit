# Dimwit: notes for Claude

Steady screen brightness for Gen5W head units (Android 4.4). One app (`com.nemesis.dimwit`) as a NEMESIS package
(`package/`, id `dimwit`) and an HMG-API mod (`dimwit/`). Maintainer: zpoon (Nick). Not on a car yet (2026-12-28; installed on Nick's car 2026-12-29, 0.1.0-beta.13 made for what it showed).

## Rules
- The only things set: the screen's mode (automatic / by hand), its level, the light or dark look (`setDim`), and with its own switch the car's brightness slider (`setRheostatLevel`: center screen and instrument cluster; Nick's OK 2026-12-29) (`Screen`; review in `notes/brightness.md`). Nothing else in the car, and never the car's own `Settings.System` keys (read only).
- What the car had is on storage (`files/taken`) before the first change, and goes back on every way out: the switch, NEMESIS removal (`preun.sh`), HMG-API off or removal (`dimwit/svc/guard.sh`). A new way out needs a test in `tests/test_scripts.sh`.
- The tint (`Tint`, `core/Shade`) never covers a camera: off at any sign of one (`Cameras`), and never shown if the car's camera service can't be reached. A new camera sign only ever adds to that. No sleep or health claims for warmth.
- No list of car models: the car tells (`isNewLightSensorOn`, from its MICOM at start; the service has the same structure in the US Ioniq 5, a US Kia and an Indian Hyundai build). A US 2023 Ioniq 5 SEL (Nick's, 260903) says no (2026-12-29): `Keeper.pair`: a day and a night level that the car jumps between, and a sensor that only gives day or night (`getIlluminateStatus`; the reading is always 0). There the look is held (`setDim`), which holds the brightness with it, seen on his car; the levels stay the car's (the same number is brighter by day than by night, so they can't be made equal). Say "should work" until an owner's log confirms a model.
- Brightness there is drawn like warmth (`Panel.levels`, Nick, 2026-12-29: it was one long list of settings): a day, a night and the next day, two levels to drag, and the wait as a gap before the drop, counting down. New settings go elsewhere, not on that page.
- Warmth on those cars is a level for day (`warmDay`, 0 as it comes) and one for night (`warmNight`; `Panel.levels`), not a curve: there's no light reading to put one on.
- The owner's own change of brightness wins. No reading from the sensor: touch nothing.
- Dark road mode (`Keeper.road`) starts only in the dark, ends by itself in daylight and is never kept over a restart: a screen that dim can't be read by day.
- A curve is only changed by the owner: dragged, "Keep it", or `core/Lesson` with "Learn by itself" on. No questions or pop-ups while driving, only the answer to a key press.
- The cluster's small step in shadow can't be seen by the head unit: looked at everything it is told (`notes/brightness.md`, "A step between day and night"). Don't look again without something new.
- `light.csv` holds light, level, day/night and Park only: no position, no speed.
- Commits authored as Nick, Claude only as co-author, no links to sessions. Builds for cars come from GitHub Actions once there's a repo.

## Layout
- `core/Light` (sensor scale), `core/Curve`, `core/Steady` (when to change; all the judgement is here: add a drive to `CoreTest` for every change).
- `Keeper` (service, one thread), `Screen` (the car's managers by name), `Panel` (Brightness, Warmth, Settings), `Keys` (the star keys, after Kilowatch's), `Cameras`, `Tint`, `Restore` (gives the screen back without the app).
- `tests/java/CarTest` runs the real `Keeper` against a pretend car (`tools/preview/stubs/com/hkmc`) on a virtual clock. `tools/preview/run.sh` draws the screens and checks them; there should be no AUDIT line.

- How much it asks (performance pass, 2026-12-29): what kind of car it is only twice a minute (`Screen.trait`); everything off, a look every 5 s (`idle`), light every 10 s for the star key and the log; the car switched off
  (`getIGNStatus`) and its screen off too, nothing at all (`off`), only whether the car is on again. With only the screen off it goes on: the cluster can go by it. Test: `CarTest.quiet`.

## Not known yet (light.csv from a car answers most)
- The fade on older cars is off as it comes (Nick, 2026-12-29): the veil and the car's own light can't be timed to each other well enough (`notes/brightness.md`). On, it leans to a dark blink, never a flash; don't tune it finer. `Keeper.veil`, how dark, is measured with night at 14 (0.73) and 20 (0.45) only.
- Day and night brightness (`Keeper.cluster`, beta.16 as Steady cluster, two places since beta.19): the car's own slider in Display settings is the rheostat (Nick's car, 2026-12-29: 15 to 20 there read as cluster 20 here), for the center screen and the cluster. Not known: whether the buttons' light follows it, and how smooth the steps down look.
- Whether rain-sensing wipers mean the newer sensor (Nick's idea, 2026-12-29; the README says it as a guess). For it: US Ioniq 5 2022-2024 has them on the Limited only, a parts seller lists one windshield unit for rain and light. Firmware: byte 0x82 of the MICOM's first car info (0 older, above 0 the newer one's type); how the MICOM picks it isn't known. An owner's EV6 with those wipers says newer (a photo of the curve, beta.35 or so, 2026-12-29): two cars, both fit. Real readings come there: its curve sat at light 0 in a garage (the stand-in for night would be 2).
- What the sensor reads at noon (an EV6: 0 to 658 so far, counted from 0; `notes/brightness.md`). It only answers when asked: keep asking (`Keeper.step`), and never go by an old reading (`MISSED`).
- By hand also sets the instrument cluster on the newer sensor (that EV6's owner, 2026-12-29: "it got brighter, including my dash cluster"), so there the curve holds both. In his garage 30 % by hand was brighter than the car's automatic: the Everyday curve's dark end may be too high. Wanted: the % that matches, from him and others, before changing it. Whether it survives a restart isn't known.
- The star keys here (Kilowatch's same calls work on a US Ioniq 5 260903), as the package and as the mod.
- Whether the car notes a hand-set level in `LEVEL_KEYS` at once: learning depends on it.
- Whether the car notes levels set this way in its own settings (`Keeper.owner` allows for it).
- Whether the tint shows over CarPlay's and Android Auto's video (they're ordinary video surfaces, and the tint is on the top layer), and whether it costs smoothness there: "Try it for 30 s".
- How soon it goes when reverse is chosen, and whether surround-view cars name their pictures as `Cameras` expects (only a rear-camera car can be tried by Nick).
- Whether `setDim` changes the brightness on a car with the newer sensor. In case it does, the steady look comes on with Steady brightness there too (Nick, 2026-12-29), until the owner chooses (`theme`).
- `app/stubs`: a few of the car's classes, to compile against; they must never be in the app.
