# Xboard

Keyboard Android open source dengan tampilan Material You.

Xboard adalah fork dari [HeliBoard](https://github.com/HeliBorg/HeliBoard) (berbasis OpenBoard / AOSP), dimodifikasi mulai 27 Desember 2026. Xboard bukan produk HeliBoard maupun Google dan tidak berafiliasi dengan keduanya.

## Yang diubah dari HeliBoard

- Nama, ikon, dan package ID (`io.github.tayibwini.xboard`)
- Default: gaya Material tanpa border, warna mengikuti wallpaper (Android 12+), baris angka aktif, toolbar selalu tampil
- Default: koreksi otomatis dan getar mati, riwayat clipboard tanpa batas waktu
- Panel emoji, clipboard, dan setelan dirapikan; keyboard menyesuaikan diri dengan cara mengetik pengguna

## GIF dan terjemahan

Dua fitur ini butuh internet dan mati sampai dinyalakan. Ketikan biasa tidak dikirim ke mana pun.

- **GIF** memakai [KLIPY](https://klipy.com). Isi API key di Setelan > Lanjutan, atau lewat secret `KLIPY_API_KEY` saat build (key di dalam APK bisa diekstrak orang).
- **Terjemahan** memakai server [LibreTranslate](https://libretranslate.com), bisa server sendiri. Teks dikirim hanya saat tombol Terjemahkan ditekan.

## Keamanan

- Password diisi oleh layanan isi otomatis Android (misalnya Google); Xboard tidak bisa membaca atau menyimpannya
- Hanya koneksi HTTPS, dan hanya untuk panel GIF dan terjemahan
- Panel GIF dan terjemahan diblokir di kolom kata sandi
- Backup otomatis Android dimatikan; API key tidak ikut di file backup manual maupun log
- Penyesuaian sentuhan hanya menyimpan rata-rata posisi ketukan di perangkat, dan tidak belajar di kolom kata sandi
- Panel terjemahan tidak muncul di screenshot

## Build

Jalankan manual lewat **Actions > Build APK > Run workflow**. Unduh hasilnya dari artifact `Xboard-apk`.

Tanpa keystore, hasilnya APK debug yang kuncinya berganti tiap build, jadi versi lama harus di-uninstall dulu. Agar bisa update langsung, buat keystore dan isi secrets `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Jangan commit keystore ke repo.

## Kamus Bahasa Indonesia

Sudah disertakan (`main_id.dict`), tidak perlu dipasang sendiri. Ini versi yang sudah diubah dari kamus eksperimental `main_id__experimental.dict` di [aosp-dictionaries](https://codeberg.org/Helium314/aosp-dictionaries): kata bentukan otomatis yang tidak pernah muncul di teks dibuang (229 ribu menjadi 55 ribu kata), kata gaul, singkatan chat, dan nama kota ditambahkan, dan kata kasar ditandai supaya bisa disembunyikan. Ejaan baku diutamakan: ejaan tidak baku yang umum (resiko, aktifitas, disini) dikoreksi menjadi ejaan bakunya (risiko, aktivitas, di sini). Dibuat dengan `tools/indonesian_dictionary.py`.

Daftar kata aslinya dibuat dari [sumber-sumber ini](https://codeberg.org/Helium314/aosp-dictionaries/src/branch/main/wordlists/main_id__experimental.source), berlisensi [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Kata tambahan dan frekuensinya memakai data [wordfreq](https://github.com/rspeer/wordfreq), jadi kamus hasil ubahan ini berlisensi [CC BY-SA 4.0](LICENSE-CC-BY-SA-4.0). Kata dasar dicocokkan dengan [hunspell-id](https://github.com/shuLhan/hunspell-id) (LGPL 3.0).

## Lisensi

GPL-3.0, sama seperti HeliBoard. Lihat [LICENSE](LICENSE), [LICENSE-Apache-2.0](LICENSE-Apache-2.0) (kode AOSP), dan [LICENSE-CC-BY-SA-4.0](LICENSE-CC-BY-SA-4.0). Statistik urutan huruf dibuat dari data [wordfreq](https://github.com/rspeer/wordfreq) (CC BY-SA 4.0). Terima kasih kepada kontributor HeliBoard, OpenBoard, dan AOSP.
