# SherLED

Customize the LED light on your Meta Quest headset with root.

Pick a color with the red/green/blue sliders (the big swatch previews it, and the color is applied as root as soon as you let go of a slider or tap **Apply Color**), tap a preset (off, red, green, blue, cyan, purple, orange, white), or flip the **Rainbow gradient** toggle to cycle the LED smoothly through the full rainbow.

Under the hood it writes 0-255 brightness values to the headset LED sysfs nodes, the same ones used by FreeXR's [safe-root-things](https://github.com/FreeXR/safe-root-things) rainbow script:

- `/sys/class/leds/red/brightness`
- `/sys/class/leds/green/brightness`
- `/sys/class/leds/blue/brightness`

For the rainbow mode, SherLED keeps one root shell open and streams hue updates to it instead of spawning `su` for every frame.

## Requirements

- Meta Quest 3 (eureka) or Quest 3S (panther)
- Active root (e.g. Tiramisu) granted to SherLED
- If writes fail, your root setup may need SELinux permissive for sysfs LED writes — the app reports this in its status line when it happens

No network access, no data collected. Reboot the headset to restore the stock LED behavior.

## Building

No Gradle in this repo — `build.ps1` builds the APK manually with the Android SDK (`aapt2` + `javac` + `d8` + `zipalign` + `apksigner`). It needs a signing keystore (default `%USERPROFILE%\sherroot-release.jks`, alias `sherroot`) and the `SHERROOT_KEYSTORE_PASSWORD` environment variable set. Never commit a keystore.

## License

MIT, see [LICENSE](LICENSE).
