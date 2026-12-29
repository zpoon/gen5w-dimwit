# The head unit's brightness, as used here

Read from US Ioniq 5 firmware 260903 (method names checked on the six US builds 260507 and 260903 of Ioniq 5 and EV6).

- On automatic, the car's MICOM picks the level from the auto headlight sensor (`Lamp_AutoLtSnsrHorVal`). Android only says "automatic", or "by hand" and a level.
- `com.hkmc.setup.VideoSetupManager`: `setNewBrightnessSettingOption(1 automatic | 2 by hand)`, `setManualBrightness(level x 10)`: what the car's display settings call. No permission check seen in the service.
- `isNewLightSensorOn()` false: the older way, below.
- The older way (`VideoSetupService`, 260903): a level for day (mode 1) and one for night (mode 2), `setDimmingDayBrightness(level)` / `setDimmingNightBrightness(level)`, one byte each, sent as command 0x807 (mode, level). When the car's day or night changes (`onIlluminateStatus`) and the look is automatic, the service sends the other level at once: the jump. Setting both to the same number doesn't help: on a US 2023 Ioniq 5 SEL 5 by day is brighter than 5 by night. With the look fixed (`setDim(1)` or `(2)`) the center screen doesn't jump (seen there, 2026-12-29); the instrument cluster still does. Each change is broadcast as `mobis.intent.action.ACTION_DIMMING_BRIGHTNESS_CHANGED` (`mode`, `level`). The instrument lights' knob (rheostat) may scale it too.
- Sensor: broadcast `com.hkmc.intent.action.CLUSTER_BRIGHTNESS_SENSOR_INTENT`, int `VALUE`; asked for with `ClusterManager.requestBrightnessSensorValue()`.
- The car's own day/night rule: night at 5 or less, day at 46 or more; a second sensor type has the same steps from 256.

## Other screen settings (read 2026-12-29, 260903; nothing tried on a car)

- Blue light: `com.hkmc.bluelight.BluelightManager` (`setEnable(0|1)`, `setBluelightLevel(1..9)`, `setMode(0 at night | 1 scheduled)`): a tinted window over the screen, kept per driver in `bluelight_*_dr1/_dr2`. `BluelightService` hides it over CarPlay (`DipoActivity`), Android Auto (`projection.sink.ui.MainActivity`), the rear camera and the drive recorder.
- Its window: type 2049 (0x801), the top layer (39) in `PhoneWindowManager`, no permission asked, flags 0x318. CarPlay is skipped by name, not because it can't be covered: `DipoActivity` shows its video on an ordinary `SurfaceView`. Our `Tint` uses the same window.
- Cameras: `com.hkmc.pgs.PgsManager.registerPgsStatusListener` (rear view, surround view mode, rear view while driving), `requestReverseStatus()`, and the windows that come and go (`ExtendedWindowManager.registerWindowVisibilityListener`). On all nine US and Canadian builds here (260206, 260507, 260903).
- Light or dark look: `VideoSetupManager.setDim(0 automatic | 1 day | 2 night | 3 automatic)`. CarPlay's night mode follows it (`DipoService`'s listener).
- `VideoSetupManager.setDisplayAttribute(mode, attribute, value)`: attributes 1 contrast, 2 hue, 3 saturation, for the main screen and each camera apart. The camera ones stay the car's.

## The instrument cluster (firmware read 2026-12-29, 260903)

- Its day and night: no call found that holds it. The cluster goes by the car's own signal, whatever `setDim` says to the center screen.
- Its light level (with the buttons' light, probably): `com.hkmc.micom.VehicleInfoManager` `getAvailableRheostatLevel()` (0: not on this car; the car's Vehicle settings take 1 as levels 1 to 20), `getRheostatLevel()`, `setRheostatLevel(int)` (a message to the MICOM), `getClusterBrightness()` (read only); changes come as `com.mobis.intent.action.RHEOSTAT_LEVEL_CHANGED`.
- Used since 0.1.0-beta.16 (Nick's OK, 2026-12-29), only for older cars, with its own switch, off by default: while day is held the level is at its highest, so the cluster's own jump to night is small; once it's really dark it steps down to the owner's. His test on a US 2023 Ioniq 5 SEL, 260903, by hand: level 20 and a light on the sensor, "much less noticeable than before"; the car offers him 1 to 20. Not yet seen: the call itself on a car, and whether the buttons' light follows.
- `setRheostatLevel` review: one int; the system service hands it to the MICOM as the car's own Vehicle settings do. Only 1 to 20 (21 where the car says kind 2) is ever sent, only when the car says it has levels. The owner's level is in `taken` (4th figure) before the first change and goes back on every way out. No commands under a bridge. Another level seen for 3 s is the owner's, unless it came with the car's own change to day or night or is one off right after ours.

## The fade on older cars, seen on Nick's car (a video, 2026-12-29, beta.16)

- Into the day the car's light changed at once, and the veil put on in the same go was seen 0.1 s later: a flash, then darker, then up. The window has to be put up first, which takes that long. From beta.17 the window is up beforehand (as good as clear), the veil goes on, and the car is told 70 ms later (250 if the window wasn't up).
- Night at level 5 (of 0 to 20) is far darker than day at 5 under a 60 % veil: 80 % from beta.17. After the switch to night the veil goes in 0.7 s instead of 1.8, as both together were very dark.

## The car's own Brightness slider on Nick's car (2026-12-29)

- Settings > Display has one slider (it showed 15), no day and night. Moving it left `getDimmingDayBrightness`/`getDimmingNightBrightness` at 5 and 5. It isn't the rheostat either: the 15 in Dimwit's Steady cluster row was a coincidence (Nick).
- Most likely it's `VideoSetupManager.setUserBrightness(int)`, two bytes to the MICOM, kept in `user_bright` (`_dr1`, `_dr2`): read in the framework only, as the car's display settings app isn't among the files here. Nick's test (Dimwit off, sensor covered): it changes the screen in night too, so there's one slider for both and night is some way below day at the same position. How far below, and whether as a fixed step or a share, isn't known.
- The two 5s aren't what an owner sets, so the page's "How bright" row (day 5, night 5) misleads. Not known: whether they change anything on his car.
