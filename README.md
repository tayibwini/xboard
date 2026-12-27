# Xboard

Keyboard Android open source, offline, dengan tampilan Material You.

Xboard adalah fork dari [HeliBoard](https://github.com/HeliBorg/HeliBoard) (berbasis OpenBoard / AOSP), dimodifikasi mulai 27 Desember 2026. Xboard bukan produk HeliBoard maupun Google dan tidak berafiliasi dengan keduanya.

## Yang diubah dari HeliBoard

- Nama, ikon, dan package ID (`io.github.tayibwini.xboard`)
- Default: tombol membulat dengan border, warna mengikuti wallpaper (Android 12+), palet terang/gelap baru
- Default: tombol emoji di baris bawah, mikrofon di samping saran, getar aktif, riwayat clipboard 60 menit
- Toolbar: emoji, clipboard, setelan, satu tangan, mengambang, layar terpisah, undo/redo, pilih semua, salin, tempel

## Build

Setiap push ke `main` menjalankan **Actions > Build APK**. Unduh hasilnya dari artifact `Xboard-apk`.

Tanpa keystore, hasilnya APK debug yang kuncinya berganti tiap build, jadi versi lama harus di-uninstall dulu. Agar bisa update langsung, buat keystore dan isi secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Jangan commit keystore ke repo.

## Kamus Bahasa Indonesia

Tidak disertakan. Unduh `main_id.dict` (eksperimental) dari [aosp-dictionaries](https://codeberg.org/Helium314/aosp-dictionaries), lalu tambahkan lewat setelan bahasa Xboard.

## Lisensi

GPL-3.0, sama seperti HeliBoard. Lihat [LICENSE](LICENSE), [LICENSE-Apache-2.0](LICENSE-Apache-2.0) (kode AOSP), dan [LICENSE-CC-BY-SA-4.0](LICENSE-CC-BY-SA-4.0). Terima kasih kepada kontributor HeliBoard, OpenBoard, dan AOSP.
