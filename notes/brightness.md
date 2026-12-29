# The head unit's brightness, as used here

Read from US Ioniq 5 firmware 260903 (method names checked on the six US builds 260507 and 260903 of Ioniq 5 and EV6).

- On automatic, the car's MICOM picks the level from the auto headlight sensor (`Lamp_AutoLtSnsrHorVal`). Android only says "automatic", or "by hand" and a level.
- `com.hkmc.setup.VideoSetupManager`: `setNewBrightnessSettingOption(1 automatic | 2 by hand)`, `setManualBrightness(level x 10)`: what the car's display settings call. No permission check seen in the service.
- `isNewLightSensorOn()` false: a head unit that does this another way. Nothing is touched there.
- Sensor: broadcast `com.hkmc.intent.action.CLUSTER_BRIGHTNESS_SENSOR_INTENT`, int `VALUE`; asked for with `ClusterManager.requestBrightnessSensorValue()`.
- The car's own day/night rule: night at 5 or less, day at 46 or more; a second sensor type has the same steps from 256.
