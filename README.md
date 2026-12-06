# ÆFluid

Touch art for Android. Three worlds of living light, all on the GPU, all offline.
تطبيق فن تفاعلي بالمس يشتغل بدون إنترنت وبدون إعلانات وبدون تتبع

## The three worlds

**Fluid** — a real stable-fluids simulation (velocity, pressure, vorticity, dye) driven by up to 4 fingers.
Touch tools (Black Hole, Repel, Vortex), tilt gravity, symmetry, 8 presets, Color Lab and physics sliders.

**Particles** — up to 15000 glowing points with light trails. 5 art modes (Wave, Particle, Gravity, Linear, Lightning),
3 effects each, symmetry and 11 presets.

**Silk** — smooth threads of light copied around the center (up to 16 folds plus mirror). The colors travel through
your palette, close threads are joined by fine webs, the drawing can spin and lightning jumps out of the lines.

Every world has the same glass interface, presets you can save, a Color Lab and a camera button that saves the
drawing (without any buttons) to `Pictures/AEFluid`.

## Live wallpaper

Start menu → *Live wallpaper*. Pick Fluid or Particles, optionally cap it at 30 fps to save battery, then set it.
The wallpaper uses the look you last set inside the app.

## Privacy

No internet permission, no ads, no analytics, no accounts. Everything stays on the device.

## Build

Push to `main` and GitHub Actions builds `AEFluid.apk` (download it from the run's artifacts).
Push a tag like `v1.0.0` to also publish it as a GitHub Release.
Local build: Gradle 8.9 and JDK 17, then `gradle assembleRelease`.

### Signing (optional)

Without any setup the APK is signed with the debug key, which is fine for testing. To sign with your own key,
create one and add four repository secrets (Settings → Secrets and variables → Actions):

```powershell
keytool -genkeypair -v -keystore aefluid.jks -alias aefluid -keyalg RSA -keysize 2048 -validity 36500
[Convert]::ToBase64String([IO.File]::ReadAllBytes("aefluid.jks")) | Set-Clipboard
```

| Secret | Value |
| --- | --- |
| `AEFLUID_KEYSTORE_B64` | the base64 text copied above |
| `AEFLUID_STORE_PASSWORD` | the keystore password |
| `AEFLUID_KEY_ALIAS` | `aefluid` |
| `AEFLUID_KEY_PASSWORD` | the key password |

Keep a backup of `aefluid.jks` somewhere safe and never commit it.

## Credits and license

Code: MIT, see `LICENSE`. The title font Abril Fatface is licensed under the SIL Open Font License, see
`licenses/OFL-AbrilFatface.txt`. The Particles world is inspired by the touch visualizer Triple A and Silk by Weave Silk.
