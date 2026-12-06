# ÆFluid

**An interactive GPU-powered art experience for Android**

ÆFluid transforms touch gestures into living visual art through three real-time creative environments — Fluid, Particles, and Silk. Designed to be responsive, immersive, and completely offline.

[![Build APK](https://github.com/Elmoshy/AEFluid/actions/workflows/build.yml/badge.svg)](https://github.com/Elmoshy/AEFluid/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/Elmoshy/AEFluid)](https://github.com/Elmoshy/AEFluid/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android-green.svg)](https://www.android.com/)

---

## Overview

ÆFluid is a touch-driven visual art application built for Android. It combines real-time graphics, interactive physics, customizable effects, and a unified interface into one lightweight experience.

The application includes three distinct visual environments and a live wallpaper feature. All visual processing runs locally on the device.

## Creative Environments

### 1. Fluid

An interactive fluid simulation powered by a stable-fluids engine.

- Multi-touch interaction with support for up to four fingers
- Black Hole, Repel, and Vortex touch tools
- Tilt-based gravity
- Symmetry controls
- Built-in visual presets
- Color Lab and adjustable physics parameters

### 2. Particles

A dynamic particle visualizer featuring up to 15,000 glowing points.

- Five visual modes: Wave, Particle, Gravity, Linear, and Lightning
- Multiple effects and visual presets
- Light trails and symmetry controls
- Real-time touch interaction

### 3. Silk

A generative drawing environment inspired by flowing threads and mirrored patterns.

- Smooth light trails and symmetrical drawing
- Up to 16 folds with mirror support
- Animated color cycling
- Connected thread webs
- Spin effects and lightning details

## Live Wallpaper

Turn your creations into a live Android wallpaper.

- Choose between Fluid and Particles
- Reuse the visual appearance configured inside the app
- Optional 30 FPS battery-saving limit

## Additional Features

- Unified interface across all three environments
- Save and reuse custom presets
- Built-in Color Lab
- One-tap PNG capture
- Captured images are saved to `Pictures/AEFluid`
- No account or registration required

## Privacy First

ÆFluid is designed to work offline.

- No internet permission
- No advertisements
- No analytics or tracking
- No user accounts
- Visual processing and saved creations remain on your device

## Compatibility

| Requirement | Minimum |
|---|---|
| Operating System | Android 8.0 (API 26) |
| Graphics | OpenGL ES 3.0 |
| Architecture | Android devices with OpenGL ES 3.0 support |

## Download

Get the latest APK from the [GitHub Releases](https://github.com/Elmoshy/AEFluid/releases) page.

1. Open the latest release
2. Download `AEFluid.apk`
3. Install the APK on your Android device

You may need to allow installation from your browser or file manager.

## Build From Source

### Requirements

- JDK 17
- Gradle 8.9
- Android SDK with the required Android 34 platform

### Build

Clone the repository:

```bash
git clone https://github.com/Elmoshy/AEFluid.git
cd AEFluid
```

Build the release APK:

```bash
gradle assembleRelease
```

The generated APK is located at:

```text
app/build/outputs/apk/release/app-release.apk
```

## Automated Builds

ÆFluid uses GitHub Actions to build the release APK.

- Push to `main` to trigger an automated build
- Create and push a version tag such as `v1.0.1` to publish a GitHub Release
- The workflow uploads `AEFluid.apk` as a build artifact and attaches it to tagged releases
- GitHub automatically provides source-code archives for each release

## Release Signing

The repository supports signing release builds using a private Java Keystore.

Add the following GitHub Actions repository secrets:

| Secret | Description |
|---|---|
| `AEFLUID_KEYSTORE_B64` | Base64-encoded JKS file |
| `AEFLUID_STORE_PASSWORD` | Keystore password |
| `AEFLUID_KEY_ALIAS` | Key alias |
| `AEFLUID_KEY_PASSWORD` | Key password |

The signing key must remain private. Never commit your `.jks` file or signing passwords to the repository.

Without signing secrets, the workflow uses the Android debug signing key for testing builds.

## Open Source and License

ÆFluid is released under the **MIT License**. You are free to use, study, modify, and distribute the project in accordance with the license terms.

See [LICENSE](LICENSE) for details.

### Third-Party Credits

- **Abril Fatface** font — licensed under the SIL Open Font License
- **Triple A** — inspiration for the Particles visual experience
- **Weave Silk** — inspiration for the Silk visual experience

Third-party license information is available in the `licenses/` directory.

---

**ÆFluid — Create motion. Shape light. Explore color.**
