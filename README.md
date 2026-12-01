# ÆFluid

Offline GPU fluid simulation art for Android. Black screen, living color, your fingers drive the flow.
تطبيق محاكاة سوائل فني يشتغل بدون إنترنت وبدون إعلانات وبدون تتبع

- Real stable-fluids engine on the GPU (OpenGL ES 3): velocity, pressure, vorticity, dye advection
- Multi-touch: every finger is its own source, speed and direction shape the flow
- Zero dependencies and no INTERNET permission

## Status
Phase 02 — UI & Controls: quick pills, bottom sheet, 8 presets, Color Lab, physics sliders, custom presets, Randomize, Freeze, Clear, Auto Save. Next: Black Hole, Vortex, Symmetry, Gyroscope.

## Build
Push to `main`: GitHub Actions builds debug and release APKs (artifact `AEFluid-apks`).
Tag `v0.2.0` to publish them as a GitHub Release.
Local: `gradle assembleDebug` (Gradle 8.9, JDK 17).
