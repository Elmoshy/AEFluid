# ÆFluid

Offline GPU fluid simulation art for Android. Black screen, living color, your fingers drive the flow.
تطبيق محاكاة سوائل فني يشتغل بدون إنترنت وبدون إعلانات وبدون تتبع

- Real stable-fluids engine on the GPU (OpenGL ES 3): velocity, pressure, vorticity, dye advection
- Multi-touch: every finger is its own source, speed and direction shape the flow
- Zero dependencies and no INTERNET permission

## Status
Phase 05 — three worlds (Fluid, Particles, Silk) sharing one glass UI. Settings of every world are saved. Next: gallery export, app icon, Live Wallpaper.

## Build
Push to `main`: GitHub Actions builds one release APK and uploads it as a plain `AEFluid.apk` (no zip).
Tag `v0.5.0` to also publish it as a GitHub Release.
Local: `gradle assembleRelease` (Gradle 8.9, JDK 17).
