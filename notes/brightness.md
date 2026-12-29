# The head unit's brightness, as used here

Read from US Ioniq 5 firmware 260903 (method names checked on the six US builds 260507 and 260903 of Ioniq 5 and EV6).

- On automatic, the car's MICOM picks the level from the auto headlight sensor (`Lamp_AutoLtSnsrHorVal`). Android only says "automatic", or "by hand" and a level.
- `com.hkmc.setup.VideoSetupManager`: `setNewBrightnessSettingOption(1 automatic | 2 by hand)`, `setManualBrightness(level x 10)`: what the car's display settings call. No permission check seen in the service.
- `isNewLightSensorOn()` false: the older way, below.
- The older way (`VideoSetupService`, 260903): a level for day (mode 1) and one for night (mode 2), `setDimmingDayBrightness(level)` / `setDimmingNightBrightness(level)`, one byte each, sent as command 0x807 (mode, level). When the car's day or night changes (`onIlluminateStatus`) and the look is automatic, the service sends the other level at once: the jump. Setting both to the same number doesn't help: on a US 2023 Ioniq 5 SEL 5 by day is brighter than 5 by night. With the look fixed (`setDim(1)` or `(2)`) the center screen doesn't jump (seen there, 2026-12-29); the instrument cluster still does. Each change is broadcast as `mobis.intent.action.ACTION_DIMMING_BRIGHTNESS_CHANGED` (`mode`, `level`). The instrument lights' knob (rheostat) may scale it too.
- Sensor: broadcast `com.hkmc.intent.action.CLUSTER_BRIGHTNESS_SENSOR_INTENT`, int `VALUE`; asked for with `ClusterManager.requestBrightnessSensorValue()`. It comes only when asked for (a message to the MICOM, `Lamp_AutoLtSnsrHorVal_Req`, one answer each), or hardly ever by itself: on a US EV6 asked once at start, the log shows two changes in a 25-minute outing, and 658 still while the car already said night (2026-12-29, before beta.37). So it's asked every 2 s while something goes by it, every 10 s otherwise. `getBrightnessSensorSingalValue()` is only the last answer kept.
- Readings on that EV6 (rain-sensing wipers): 3 in a garage, 337 and 658 outside on a late December afternoon, 0 in the garage after dark. Counted from 0. Both times in the garage the owner dragged the dark end down to 1 %.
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
- Again with beta.26, night at 20 too (a video, fade 3 s): the fade is smooth and ends at 0.146 of day, then night at 0.53: a jump up. Day under the veil passed 0.53 with the veil at 0.45. So from beta.27 the veil goes by the night's place on the slider (`Keeper.veil`): 0.71 at 14, 0.45 at 20, a straight line through them. The switch itself takes one frame of the video (1/30 s) in which both are on.
- Both ways with beta.27, day 20 and night 14 (a video, 30 frames a second). Into night: 0.155 at the end of the fade, then night at 0.118, so the veil belongs at about 0.76 there, not 0.71. At both switches one dark frame and one half dark (some 40 to 50 ms): night and the veil together. Into night the car changes some 40 ms before the veil is seen to go; into the day the veil had 70 ms and needed some 20 to 30. From beta.28: 0.76 at 14; the veil goes 20 ms before the car is told of night, and the car is told of day 40 ms after the veil goes on: about half the blink each, rather that than a flash. The way back is smooth otherwise (1.3 s).
- Beta.28, the same (a video): into night 0.183 at the end of the fade, then one dark frame, then 0.251: 0.76 is as much too dark as 0.71 was too light, so 0.73. A head start of 20 ms still left a whole dark frame: 35 ms from beta.29. Into the day only half a frame dark is left, with 40 ms: kept.
- Never switching at all (the day look held at night too, only the veil and the slider) would have no blink, but the veil must come off for a camera, so a rear camera at night would be shown at day's light; and blacks would glow. Not built.
- Beta.29 (a video, and his eye: "a flash for a single frame, very noticeable"): the levels meet (0.50 and 0.51 of day). Into night the veil went some 11 ms too early, a flash; into the day a whole dark frame. With the same waits the videos differ by up to a refresh, as a wait begun at any moment meets the screen's next refresh sooner or later. So from beta.30 the veil comes and goes with a frame (`Tint.veilWithFrame`, Choreographer) and the wait counts from there: 8 ms into night, 24 ms into the day, worked out from the four videos, some 8 ms to the dark side. A flash is worse than a blink: never the other side of that.
- Fade "Off" from beta.30: no veil, one clean change after the wait.
- Beta.30 still showed a flash, on the way back to day. The car's own time to change isn't steady enough to meet. From beta.31 the fade is off as it comes (Nick), and with it on the waits are well to the dark side: 0 and 55 ms. Don't tune these two finer: a blink is what a fade costs here.

## A step between day and night (Nick, 2026-12-29)

- With the sensor in shadow, not covered: the headlights come on and, with Steady brightness off, the center screen gets a little darker, while the car still says day (`getIlluminateStatus`). With Steady brightness on, the held day look holds this too. The instrument cluster dims there too, held or not (Nick).
- No use on his car (beta.21): `VehicleInfoManager.getAvTailStatus()` is only day or night the other way round (true by day and in shadow, false at night), and `getClusterBrightness()` always says 1.
- Nor the lamps from the telematics service (beta.22: `tm_hscan_service`, `getAFLS11_`/`getCGW5_`/`getCGWCP6_HeadLampStatus`, the low, front and rear ones): 3 0 3 and zeros in full light, in shadow and covered. Faults, most likely.
- Nor the body control service's `onLampStatusChanged` (beta.24): all zeros in full light, in shadow and covered.
- The whole look (beta.25's shadow test, taken out again; in git at 11841ef): some 270 plain values of six services and what three of them announce, in full light, in shadow and in full light again. Only three differed, all running times. So the car doesn't tell its head unit of this step in anything we may read, and nothing can answer to it. No dusk brightness.
- The slider does dim the cluster in full light (Nick). So the full step to night, which is told, could be made up for in part (day lower on the slider, up to 20 at the dark signal, the veil taking it off the center screen), but the step in shadow would show more, as day would be lower on the slider. Not done: shade is what bothers him.
- With the headlight switch off AUTO it still dims in shadow, the headlights staying off (Nick): it goes by the sensor, not by the lights.

## Other apps that go by the car's day and night

- Gen5WLauncher (DVWburner, MIT; read 2026-12-29 at v0.6.8, `CarLight`): its themes' day and night. It reads the same two values, `getDim` first (1 or 2: taken at once), else `getIlluminateStatus` after 4 s. It sets nothing. So with Dimwit holding the look it follows Dimwit, and its theme changes at the moment of the switch, at the end of our fade.
