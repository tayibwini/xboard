# CoreTypingLearning

Mesin Xboard untuk mengurangi typo dan belajar gaya mengetik. Semua proses berjalan di HP.

## Isi modul

| Berkas | Tugas |
|---|---|
| `coretypinglearning/CoreTypingLearning.kt` | Pintu masuk: menghubungkan mesin ke keyboard, menyimpan hasil belajar, menyaring sentuhan ganda |
| `coretypinglearning/TypingModel.kt` | Perhitungan inti, tidak bergantung pada Android sehingga bisa diuji terpisah |
| `assets/letter_costs.bin` | Statistik urutan huruf Indonesia dan Inggris, dibuat oleh `tools/letter_costs.py` |

Dipanggil dari `PointerTracker.java` (sentuhan) dan `LatinIME.java` (pindah kolom, memilih saran).

## Aturan

- Yang disimpan hanya angka rata-rata, bukan teks. Tidak ada yang dikirim lewat internet.
- Tidak belajar di kolom password.
- Ketukan di tengah tombol tidak pernah diubah.
- Kode ditulis sendiri. Kode, model, dan aset keyboard lain tidak disalin.
- Perubahan mekanisme dibandingkan dulu dengan versi sebelumnya lewat simulasi.
- Berkas penyimpanan tetap bernama `touch_model` supaya hasil belajar dari versi lama tidak hilang.

## Sudah ada (1.2.1)

- Posisi jari per huruf, terpisah untuk layout normal dan lebar
- Pemilihan huruf di dekat batas tombol berdasarkan posisi jari dan dua huruf sebelumnya
- Belajar dari huruf yang dihapus lalu diganti
- Koreksi berkurang sendiri kalau sering ditolak
- Penyaring sentuhan ganda dari layar

## Rencana

- Belajar setelah teks selesai, dari kata akhirnya
- Lebih jarang mengubah huruf langsung, kasus ragu diserahkan ke koreksi kata
- Model terpisah untuk satu tangan kiri, kanan, dan keyboard melayang
- Pola huruf dari kata yang sering dipakai
- Mematuhi permintaan "jangan belajar" dari aplikasi
- Pelindung salah pencet untuk tombol selain huruf, dan penyaring sentuhan di tepi layar
- Ekspor statistik mengetik (angka saja, mati secara bawaan)
