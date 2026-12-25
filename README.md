# LUMEN Camera

A native Android Camera2-based camera project, initially focused on hardware diagnostics for Xiaomi Redmi Note 10 Pro (sweet).

## Diagnostic v0.1

The first milestone inspects Camera2 characteristics exposed by the device:

- Camera IDs and lens facing
- Camera2 hardware level
- Sensor pixel and active array dimensions
- Focal lengths and physical sensor dimensions
- Maximum digital zoom
- ISO and exposure-time ranges
- Autofocus modes and flash availability
- Camera2 capabilities, including MANUAL_SENSOR and RAW
- JPEG, RAW_SENSOR, and YUV output sizes
- AE target FPS ranges
- Logical camera physical IDs, when exposed
- JSON report export through Android's document picker

## Build

Requires JDK 17 and Gradle 8.7.

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`

## Target device

- Xiaomi Redmi Note 10 Pro (M2101K6G / sweet)
- Android 13 / MIUI Global 14
- Snapdragon 732G, 6 GB RAM

The app reports only capabilities exposed through the device's public Camera2 API. It does not assume that every physical sensor or vendor feature is accessible to third-party applications.
