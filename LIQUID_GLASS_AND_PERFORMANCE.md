# AetherX rendering update

## Rendering choice
- Compose screens: Material 3 controls plus a single Haze blur layer for the bottom navigation and selected overlay panels.
- Ordinary dashboard/list cards: static surface and border. No per-card backdrop capture, lens, dispersion, or chromatic aberration.
- No continuous ambient animation or animated refractive effects in the primary screen flow.

## QWEA0 Liquid-Glass Android v2.0.11

Added:
```kotlin
implementation("com.github.QWEA0:liquidglass:v2.0.11")
```

JitPack is configured in `settings.gradle.kts`. The app also declares AppCompat, Material Components, and ViewPager2 because the library marks some of these as `compileOnly` dependencies for its dialog/tab-layout helpers.

`LiquidGlassToast` is used by `Context.showAetherToast()` when an Activity context is available; the Android system Toast is retained as a safe fallback.

Important toolkit limitation: QWEA0's `LiquidGlassButton`, `LiquidGlassFab`, `LiquidGlassTabBar`, `LiquidGlassTabLayout`, chips, and list widgets are Android `View` classes, not Jetpack Compose composables. Its README explicitly recommends not wrapping the library with `AndroidView` in a Compose screen. Therefore they are not falsely presented as Compose replacements here. To use those widgets visually, the corresponding screen/component must be implemented as a native View/XML surface, rather than wrapping each widget inside Compose.

## Build caveat
The uploaded archive did not contain `app/src/main/cpp/CMakeLists.txt` or the C++ source directory referenced by `app/build.gradle.kts`. Gradle root files were added, but a full Android build will still stop at the missing native CMake project until those native sources are supplied/restored.
