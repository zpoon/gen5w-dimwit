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

- Settings > Display has one slider, no day and night. It is the rheostat (`getRheostatLevel`, 1 to 20): moved from 15 to 20 there, the only thing that moved among all the car's brightness settings was this, to 20, with our own cluster switch off (beta.18's watch, a photo). It lights the center screen and the instrument cluster.
- It works in night too (his test with Dimwit off): night is some way below day at the same place. The `getDimming...` 5 and 5 don't move with it.
- So from beta.19: `clusterDay` and `clusterNight`, two places for that slider. A hand on the car's slider sets the one it's in. The place it had before goes back on every way out.

## The fade into night, measured (a video of beta.19, 2026-12-29; day at 20, night at 14, fade 12 s)

- In the camera's light: day 1, night 0.30. Under the full veil (80 %) day went down to 0.15, then the car switched with the veil still on: under 0.01 for 0.3 s, and the veil's 0.7 s lift brought it to 0.30. Night's 0.30 was passed with the veil at 71 to 73 %.
- So from beta.20 the veil ends at 71 % and goes in the same moment as the switch. The car's light changes within a few hundredths of a second of `setDim`.

## A step between day and night (Nick, 2026-12-29)

- With the sensor in shadow, not covered: the headlights come on and, with Steady brightness off, the center screen gets a little darker, while the car still says day (`getIlluminateStatus`). With Steady brightness on, the held day look holds this too. The instrument cluster dims there too, held or not (Nick).
- No use on his car (beta.21): `VehicleInfoManager.getAvTailStatus()` is only day or night the other way round (true by day and in shadow, false at night), and `getClusterBrightness()` always says 1.
- Nor the lamps from the telematics service (beta.22: `tm_hscan_service`, `getAFLS11_`/`getCGW5_`/`getCGWCP6_HeadLampStatus`, the low, front and rear ones): 3 0 3 and zeros in full light, in shadow and covered. Faults, most likely.
- Nor the body control service's `onLampStatusChanged` (beta.24): all zeros in full light, in shadow and covered.
- From beta.25 the shadow test (`Finder`, Settings, older cars) looks at everything at once: every plain getter of six services (some 270; checked in the 260903 firmware: those of the system, screen, body, climate and cluster services send nothing) and what three of them announce, in full light, in shadow and in full light again, and shows what differed in shadow only. One question goes out: the screen's brightness now (`requestCurrentBrightness`). No text, no raw bytes, nothing named for a key, phone or serial.
- If something is found, for the cluster: it can't be held, so its step is made up for with the slider: "By day" under 20, and higher while the lights are on by day. The center screen, held in day, would get brighter with it, so the veil has to take that off there. Not known: whether the slider changes the cluster at all in full day.
- Another way to try: with the headlight switch not on AUTO, does the cluster still dim in shadow? If not, it goes by the lights and not by the sensor.
