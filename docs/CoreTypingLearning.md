# CoreTypingLearning

Mesin Xboard untuk mengurangi typo dan belajar gaya mengetik. Semua proses berjalan di HP.

## Isi modul

| Berkas | Tugas |
|---|---|
| `coretypinglearning/CoreTypingLearning.kt` | Pintu masuk: menghubungkan mesin ke keyboard, menyimpan hasil belajar, menyaring sentuhan ganda |
| `coretypinglearning/TypingModel.kt` | Perhitungan inti, tidak bergantung pada Android sehingga bisa diuji terpisah |
| `coretypinglearning/WordLearner.kt` | Mencocokkan ketukan dengan kata akhir, lalu belajar dari situ |
| `coretypinglearning/PersonalLetters.kt` | Statistik urutan huruf dari kata yang ditulis pengguna |
| `assets/letter_costs.bin` | Statistik urutan huruf Indonesia dan Inggris, dibuat oleh `tools/letter_costs.py` |

Dipanggil dari `PointerTracker.java` (sentuhan), `InputLogic.java` (kata selesai, koreksi dibatalkan), dan `LatinIME.java` (pindah kolom, memilih saran).

## Aturan

- Yang disimpan hanya angka rata-rata dan jumlah urutan tiga huruf, bukan teks. Tidak ada yang dikirim lewat internet.
- Tidak belajar di kolom password.
- Ketukan di tengah tombol tidak pernah diubah.
- Kode ditulis sendiri. Kode, model, dan aset keyboard lain tidak disalin.
- Perubahan mekanisme dibandingkan dulu dengan versi sebelumnya lewat simulasi.
- Berkas penyimpanan tetap bernama `touch_model` supaya hasil belajar dari versi lama tidak hilang.

## Sudah ada

1.2.1

- Posisi jari per huruf
- Pemilihan huruf di dekat batas tombol berdasarkan posisi jari dan dua huruf sebelumnya
- Koreksi berkurang sendiri kalau sering ditolak
- Penyaring sentuhan ganda dari layar

1.2.2

- Belajar setelah kata selesai, dari kata akhirnya (termasuk koreksi otomatis, saran yang dipilih, dan huruf yang dihapus lalu diganti). Dua kata terakhir ditahan dulu, dan tidak dipelajari kalau dihapus
- Pola huruf dari kata yang sering dipakai, supaya slang dan nama lebih dikenal. Tidak dipelajari dalam mode incognito
- Model terpisah: normal, lebar, satu tangan kiri, satu tangan kanan, melayang
- Pelindung salah pencet untuk koma, titik, emoji, bahasa, ?123, shift, hapus, dan enter. Hanya di tepi tombol saat mengetik cepat, dan menyesuaikan kalau tombolnya langsung dibatalkan

1.2.8

- Statistik mengetik (Lanjutan > Statistik mengetik), untuk memeriksa mesin dengan data dari HP asli. Mati secara bawaan, berhenti setelah 7 hari, dan bisa dihapus. Isinya jumlah dan pasangan huruf yang tertukar, bukan kata atau urutan huruf. Password dan mode incognito tidak dihitung. Hanya keluar dari HP kalau dibagikan sendiri
- "Tombol yang kena salah" dibandingkan "Masih salah setelah mesin" menunjukkan pengaruh mesin. Hanya kesalahan yang diperbaiki pengguna atau koreksi otomatis yang bisa dihitung, jadi angka sebenarnya lebih tinggi

## Hasil simulasi 1.2.1 ke 1.2.2

Rata-rata 6 percobaan mengetik cepat, 6000 kata, jari dan koreksi kata buatan. Bukan hasil dari HP asli.

| Jenis kata | Salah huruf | Huruf benar yang malah berubah |
|---|---|---|
| Umum | 4,9% ke 4,7% | 0,34% ke 0,34% |
| Slang dan nama yang sering dipakai | 6,5% ke 4,3% | 0,85% ke 0,23% |
| Belum pernah dipakai | 5,4% ke 5,6% | 0,43% ke 0,63% |

Dicoba tapi tidak dipakai: lebih jarang mengubah huruf langsung. Salah huruf naik, dan koreksi kata tidak menutupinya.

## Rencana

- Penyaring sentuhan tidak sengaja di tepi layar, perlu data dari HP asli dulu
- Sebaran jari per tombol
