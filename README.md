# Dimwit

Steady screen brightness and night warmth for Hyundai and Kia Gen5W head units (Ioniq 5, Ioniq 6, EV6).

![The curve, with the screen holding its level under a bridge](docs/screen.png)

The car's automatic brightness follows every bridge, tree and shadow. Dimwit reads the same light sensor and only
dims when it has really been dark for a while (a minute, unless you choose otherwise). It brightens again within seconds.

- **Curves:** drag the points to choose how bright the screen is for each amount of light. Tap to add a point. There are three curves, each with a reset.
- **Night warmth:** a second curve takes blue away as it gets dark, over CarPlay and Android Auto too (the car's own filter leaves those out). It disappears while a camera is showing.
- **Extra dim:** darker than the car goes, only when it's dark outside.
- **Steady day and night look:** the light or dark look, on CarPlay and Android Auto too, stops flipping under bridges.
- **Waits and fade:** how long before it dims or brightens, and how fast it fades.
- **Your own level:** set the brightness in the car's settings and it stays until the light really changes. Turning the car's automatic brightness on switches Dimwit off.
- **Off means off:** switching it off or removing it gives the screen back to the car as it was.

![The warmth curve](docs/warmth.png)

Curves can only be changed in Park.

**Not tested on a car yet.** It should run on head units that set the screen by the car's light sensor; on others the app says so and changes nothing.

## Install

Use one, not both:

- **HMG-API:** install `dimwit-<version>.zip` in the HMG-API app.
- **NEMESIS:** unpack `gen5w-Dimwit-USB.zip` to the top of a USB drive and plug it in.

Then open Dimwit and switch on what you want: everything starts off.

If the screen ever stays at one level after a removal, turn "Brightness Auto-Adjusts" on in the car's display settings, and set the display mode back to automatic.

## Building

`ANDROID_SDK=... tools/build_apk.sh`, `tools/make_package.sh`, `tools/make_hmgapi_mod.sh <HMG-API mod SDK> <key>`. Tests: `tests/run.sh`, `tests/test_scripts.sh`, `tools/preview/run.sh`.

AGPL-3.0.
