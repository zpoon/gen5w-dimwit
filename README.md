<img src="docs/icon.png" width="96" alt="">

# Dimwit

Steady screen brightness and night warmth for Hyundai and Kia Gen5W head units.

![The curve, with the screen holding its level under a bridge](docs/screen.png)

The car's automatic brightness follows every bridge, tree and shadow. Dimwit reads the same light sensor and only
dims when it has really been dark for a while (a minute, unless you choose otherwise). It brightens again within seconds.

- **Curves:** drag the points to choose how bright the screen is for each amount of light. Tap to add a point. There are three curves, each with a reset.
- **Night warmth:** a second curve takes blue away as it gets dark, over CarPlay and Android Auto too (the car's own filter leaves those out). It disappears while a camera is showing. On a car that only tells day from night it's a level for each; by day none, unless you want it.
- **Dark road:** one press of the ★ key gives a very dim, warm screen for a road without lights. Another press, or daylight, ends it. As an HMG-API mod, choose "Dimwit: Dark road" in the car's button settings; with NEMESIS, choose the key on Dimwit's Dark road page.
- **Learns from you:** set the brightness in the car's settings and leave it, and Dimwit offers to move the curve to match, or does it by itself if you switch that on.
- **Extra dim:** darker than the car goes, only when it's dark outside.
- **Steady day and night look:** the light or dark look, on CarPlay and Android Auto too, stops flipping under bridges. It comes on with steady brightness; switch it off in Settings if you'd rather not.
- **Waits and fade:** how long before it dims or brightens, and how fast it fades.
- **Your own level:** set the brightness in the car's settings and it stays until the light really changes. Turning the car's automatic brightness on switches Dimwit off.
- **Off means off:** switching it off or removing it gives the screen back to the car as it was.

![The warmth curve](docs/warmth.png)

Curves can only be changed in Park.

**Experimental: tried on two cars so far, and the starting curve still needs tuning.** No car model is ruled out, as the car itself says what it has:

| Car | Expected |
|---|---|
| Gen5W with the newer light sensor (probably trims with rain-sensing wipers; a Kia EV6 with them is one) | Everything should work, and the curve sets the instrument cluster too (seen on that EV6); not yet tried on a drive |
| Gen5W with one brightness for day and one for night (probably trims without them; a US 2023 Ioniq 5 SEL is one) | No curve, as its sensor only says day or night. Dimwit keeps it from jumping to night under a bridge, then changes in one go, or with a fade if you like; "Day and night levels" gives each its own place on the car's one brightness slider. The instrument cluster still switches by itself, but a high day brightness makes that jump small |
| Genesis | Unknown |
| ccNC, Display Audio | Not supported |

### Which sensor does my car have?

Our best guess: **if your car has rain-sensing wipers, it has the newer sensor.** Those wipers use a sensor on the windshield that can measure light as well as rain. Cars without them seem to only tell day from night. On the 2022 to 2024 US Ioniq 5, that would mean the Limited has the newer one, and the SE and SEL don't.

Two cars checked so far, and both fit: a Kia EV6 with rain-sensing wipers has the newer kind, and a 2023 Ioniq 5 SEL without them has the older one. That's still a guess for other cars: the car tells the head unit which kind it has when it starts, but not why.

To find out, open Dimwit's Brightness page. A curve means the newer sensor; Day, Night and Next day means the older one. If you have rain-sensing wipers, please open an issue and say which one you see, with your car's model, year and trim.

### Before you rely on it

If you have surround-view cameras, try "Try it for 30 s" on the Warmth page while parked, and check that the tint goes when a camera shows. If it doesn't, turn Night warmth and Extra dim off and open an issue. For a car not confirmed yet, "Save to USB" in Settings makes a log to attach: light, brightness, the car's model and firmware, nothing about you or where you've been.

## Install

Use one, not both:

- **HMG-API:** install `dimwit-<version>.zip` in the HMG-API app.
- **NEMESIS:** unpack `gen5w-Dimwit-USB.zip` to the top of a USB drive and plug it in.

Then open Dimwit and switch on what you want: everything starts off.

If the screen ever stays at one level after a removal, turn "Brightness Auto-Adjusts" on in the car's display settings, and set the display mode back to automatic.

## Building

`ANDROID_SDK=... tools/build_apk.sh`, `tools/make_package.sh`, `tools/make_hmgapi_mod.sh <HMG-API mod SDK> <key>`. Tests: `tests/run.sh`, `tests/test_scripts.sh`, `tools/preview/run.sh`.

AGPL-3.0.
