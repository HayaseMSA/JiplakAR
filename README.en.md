# Jiplak AR

[English](README.en.md) · [Bahasa Indonesia](README.md)

![Jiplak AR screenshots: home, tracing mode choice, Camera mode, and Screen mode](docs/screenshots.jpg)

A lightweight Android tracing app in 5 languages (Indonesian, English,
Japanese, Russian, Spanish): pick a reference image, then trace it
through the camera as a translucent overlay on your paper, or place
the paper on top of the screen. Written in native Java without
AndroidX. The APK is about 74 KB, with no ads, no built-in images, and
no internet permission.

Latest source version: **2.7**. Published APKs are on the
[Releases](https://github.com/HayaseMSA/JiplakAR/releases) page.

## Features

- **Take Photo / Gallery / Saved**: pick a reference from the camera,
  the gallery (opens straight into your photos), or images saved in
  the app before.
- **Draw with Camera**: a translucent overlay above your paper, with
  screen lock, torch, front/back camera switch, and photo and video
  capture buttons.
- **Draw on Screen**: place paper over the display and trace the
  full-screen image with the same tools.
- Tools: **Outline** with line strength, transparency, brightness,
  mirror, zoom, rotate 90°, change photo, save, and reset. The Save
  button stays disabled after saving until the photo changes.

## Requirements

- Android 8.0 (API 26) or above.
- Camera permission only for Camera mode. No internet permission; on
  Android 9 and below the app asks for storage permission only to save
  results to the public gallery.

## Building from source

You need JDK 17 and Android SDK platform 34 + build-tools 34.0.0.
Adjust the paths in `build.sh`, then run:

```bash
./build.sh
```

The built APK lands in the folder above the project folder. A debug
signing key is generated automatically on the first build and is not
included in this repository.

## License

[GPL-3.0](LICENSE) © 2026 HayaseMSA.
