# Pixel Pro AI Camera

Native Android computational camera built with **Kotlin**, **Jetpack Compose**, **Material 3**, **CameraX**, **Camera2 Interop**, **ML Kit**, **MediaStore**, and **Firebase AI Logic** (optional Online AI Coach).

Optimized for **Redmi 10 (2022) / Android 13 (ARM64)** and adaptive across Android 7.0–15+ hardware.

## Key Features
- **Pixel + iPhone Hybrid Dark Camera UI**: Full-bleed edge-to-edge obsidian viewfinder, animated shutter button, top glass controls, mode selector carousel, pinch-to-zoom & zoom preset pills (`0.6×`, `1×`, `2×`, `5×`), tap-to-focus reticle, EV compensation slider, grid overlays (`3×3`, Golden Ratio, Level), and timer (`0s`, `3s`, `10s`).
- **Camera Modes**: Photo, Portrait (ML Kit Selfie Segmentation bokeh / hardware `BOKEH` extension), Night (multi-frame exposure fusion + edge-preserving denoise / hardware `NIGHT`), Video (`720p` / `1080p` / `4K` where supported, `30`/`60` FPS where supported, EIS/OIS stabilization, synchronized audio, torch), Pro (Camera2-detected ISO, shutter speed, manual focus, WB, EV, RAW/DNG status, live luminance histogram), Panorama (guided multi-frame horizontal strip stitching), Slow Motion (shown only when hardware reports 120+ fps), and Time Lapse.
- **Computational Processing Pipeline**: Multi-frame Mertens-style HDR+ & Night Sight merging, edge-preserving noise reduction, shadow lift & highlight recovery, skin-tone-aware color grading, and 6 selectable styles (*Hybrid Auto, Pixel Natural, iPhone Natural, Cinematic, Vibrant, Portrait Natural*).
- **Dual AI Camera Engine**:
  - **Offline AI (default, 100% local)**: ML Kit face detection overlays, Y-plane luminance histogram, scene classification, low-light / HDR detection, and exposure suggestions.
  - **Online AI (opt-in with explicit consent)**: Firebase AI Logic (`gemini-4-hydrogen` with `gemini-3.5-flash-lite` failover) for scene analysis, composition coaching, and lighting critique.
- **MediaStore Gallery & Storage**: Saves photos and videos automatically to `DCIM/PixelProAI/` with high-quality JPEG (96%) & MP4 video, EXIF metadata viewer, full-screen viewer, `VideoView` cinema player with seek bar, share intent, delete confirmation, and zero-permission Android Photo Picker import.
- **Non-Destructive Photo Editor**: Brightness, Contrast, Saturation, Temperature, Tint, Sharpness, Highlights, Shadows, Filter presets, Crop & 90° Rotate, ML Kit Portrait bokeh blur slider, AI Auto-Enhance, hold-to-compare Original/Edited, and Save Edited Copy.
- **Least-Privilege Permissions**: Requests only `CAMERA` and (when recording video with sound) `RECORD_AUDIO`. Uses scoped MediaStore storage with zero broad storage permissions on Android 10+.

## Building
1. Open the project in Android Studio.
2. Sync Gradle and build the `app` module (`./gradlew assembleDebug`).
3. Install on an Android 7.0+ (API 24+) device (recommended: Android 13 ARM64).
