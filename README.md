# Jiplak AR

[English](README.en.md) · [Bahasa Indonesia](README.md)

![Tangkapan layar Jiplak AR: beranda, pilihan cara menjiplak, mode Kamera, dan mode Layar](docs/screenshots.jpg)

Aplikasi Android ringan dalam 5 bahasa (Indonesia, English, 日本語,
Русский, Español) untuk menjiplak gambar: pilih gambar referensi, lalu
jiplak tembus pandang di atas kertas lewat kamera, atau letakkan kertas
di atas layar. Ditulis native Java tanpa AndroidX. Ukuran APK sekitar
74 KB, tanpa iklan, tanpa gambar bawaan, dan tanpa izin internet.

Versi sumber terbaru: **2.7**. APK versi terbit tersedia di halaman
[Releases](https://github.com/HayaseMSA/JiplakAR/releases).

> **English summary:** Jiplak AR is a lightweight Android tracing app
> (about 74 KB, no ads, no built-in images, no internet permission,
> 5 languages, Android 8.0+). Pick a reference image, then trace it
> through the camera as a translucent overlay on your paper, or place
> the paper on top of the screen. Outline mode, transparency and
> brightness controls, mirror, rotate, zoom, lock, photo and video
> capture. Download the APK from
> [Releases](https://github.com/HayaseMSA/JiplakAR/releases).

## Fitur

- **Ambil Foto / Galeri / Tersimpan**: pilih gambar referensi dari
  kamera, galeri (langsung menampilkan isi galeri), atau gambar yang
  pernah disimpan di aplikasi.
- **Menggambar dengan Kamera**: gambar tembus pandang di atas kertas,
  lengkap dengan kunci layar, senter, ganti kamera depan/belakang,
  serta tombol foto dan video.
- **Menggambar di Layar**: kertas diletakkan di atas layar, gambar
  tampil penuh dengan alat yang sama.
- Alat bantu: **Outline** dengan kekuatan garis, transparansi,
  kecerahan, cermin, perbesar, putar 90°, ganti foto, simpan, dan reset.
  Tombol Simpan nonaktif sesudah menyimpan sampai foto diganti.

## Syarat

- Android 8.0 (API 26) ke atas.
- Izin kamera hanya untuk mode Kamera. Tanpa izin internet; di
  Android 9 ke bawah aplikasi meminta izin penyimpanan hanya untuk
  menyimpan hasil ke galeri publik.

## Membangun dari sumber

Butuh JDK 17 dan Android SDK platform 34 + build-tools 34.0.0.
Sesuaikan path di `build.sh`, lalu jalankan:

```bash
./build.sh
```

APK hasil build ada di folder di atas folder proyek. Kunci penandatanganan
debug dibuat otomatis saat build pertama dan tidak ikut di repo ini.

## Lisensi

[GPL-3.0](LICENSE) © 2026 HayaseMSA.
