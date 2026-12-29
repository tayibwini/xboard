# Catatan: tinggi baris keyboard

Belum diterapkan. Disimpan sebagai bahan pertimbangan kalau ukuran keyboard mau diubah lagi.

## Ukuran SwiftKey

Dibaca dari SwiftKey 9.13.21.4 (nilai bawaan, HP posisi tegak). Hanya angkanya yang dicatat, tidak ada kode atau aset yang disalin.

| Baris | Bobot | Baris angka menyala | Baris angka mati |
|---|---|---|---|
| Angka | 0,85 | 6,9 mm | - |
| Qwerty | 1 | 8,2 mm | 8,6 mm |
| Asdf | 1 | 8,2 mm | 8,6 mm |
| Zxcv | 1 | 8,2 mm | 8,6 mm |
| Spasi | 1 | 8,2 mm | 8,6 mm |

- Tinggi dasar 8,6 mm per baris, paling tinggi 10% dari tinggi layar
- Kalau baris angka menyala, semua baris dikali 0,95
- Ukuran dihitung dari kerapatan layar asli, jadi sama di semua HP

## Xboard

- Dihitung dari dp, bukan mm. Semua baris sama tinggi, termasuk baris angka
- Di HP pemilik proyek (1080 x 2436, Skala tinggi keyboard sekitar 115%), baris huruf sekitar 168 px atau 9,7 sampai 10,4 mm. Perkiraan dari screenshot
- Jarak `z x c` ke baris spasi diatur sendiri (Jarak ke baris spasi)

## Keputusan 29 Desember 2026

Ukuran Xboard dipertahankan karena sudah nyaman, dan tombol yang lebih besar lebih sulit salah pencet.

Kalau nanti mau dicoba:

1. Ambil perbandingannya saja: baris angka 85%, tinggi baris huruf tetap
2. Ukuran penuh dalam mm. Pernah dibuat di commit `aca71ac` lalu dibatalkan, belum pernah di-build
