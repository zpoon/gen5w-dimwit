# The head unit's brightness, as used here

Read from US Ioniq 5 firmware 260903 (method names checked on the six US builds 260507 and 260903 of Ioniq 5 and EV6).

- On automatic, the car's MICOM picks the level from the auto headlight sensor (`Lamp_AutoLtSnsrHorVal`). Android only says "automatic", or "by hand" and a level.
- `com.hkmc.setup.VideoSetupManager`: `setNewBrightnessSettingOption(1 automatic | 2 by hand)`, `setManualBrightness(level x 10)`: what the car's display settings call. No permission check seen in the service.
- `isNewLightSensorOn()` false: a head unit that does this another way. Nothing is touched there.
- Sensor: broadcast `com.hkmc.intent.action.CLUSTER_BRIGHTNESS_SENSOR_INTENT`, int `VALUE`; asked for with `ClusterManager.requestBrightnessSensorValue()`.
- The car's own day/night rule: night at 5 or less, day at 46 or more; a second sensor type has the same steps from 256.

## Other screen settings (read 2026-12-29, 260903; nothing used yet, nothing tried on a car)

- Blue light: `com.hkmc.bluelight.BluelightManager` (`setEnable(0|1)`, `setBluelightLevel(1..9)`, `setMode(0 at night | 1 scheduled)`): a tinted window over the screen, kept per driver in `bluelight_*_dr1/_dr2`. `BluelightService` hides it over CarPlay (`DipoActivity`), Android Auto (`projection.sink.ui.MainActivity`), the rear camera and the drive recorder.
- Day/night colours: `VideoSetupManager.setDim(0 automatic | 1 day | 2 night)`.
- `VideoSetupManager.setDisplayAttribute(mode, attribute, value)`: attributes 1 contrast, 2 hue, 3 saturation, for the main screen and each camera apart. The camera ones stay the car's.
