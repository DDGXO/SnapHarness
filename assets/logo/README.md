# Logo SnapHarness

Logo final konsep A “Snapshot Ref”: frame snapshot empat sudut,
simbol `@` besar sebagai referensi elemen, dan titik oranye sebagai
tap agent. Geometri master sudah berupa outline ter-expand, tanpa
live text, gradien, robot, atau shutter.

## Palet

- Deep teal `#0B3B39` — warna utama frame dan `@`; tenang,
  teknis, dan kontras kuat di latar terang.
- Tap orange `#E4572E` — aksen tunggal titik tap; cukup panas
  untuk terlihat pada ukuran kecil tanpa menjadi neon.
- Cream `#F4EFE6` — latar app icon dan favicon.
- Hitam `#111111` dan putih `#FFFFFF` — versi satu warna dan
  reversed.

## File

- `snapharness-logo.svg` — master warna transparan.
- `snapharness-logo-black.svg` — versi hitam.
- `snapharness-logo-white.svg` — versi putih/reversed.
- `snapharness-logo-mono.svg` — versi mono deep teal.
- `snapharness-lockup-horizontal.svg` — lockup horizontal;
  wordmark sudah dikonversi menjadi outline dari Noto Sans Bold.
- `snapharness-lockup-horizontal-black.svg` dan
  `snapharness-lockup-horizontal-white.svg` — lockup satu warna.
- `snapharness-app-icon.svg` — app icon berlatar cream.
- `snapharness-favicon.svg`, `favicon-*.png`, `favicon.ico` —
  favicon.
- `snapharness-logo-{1024,512,256,128,64,32,16}.png` — PNG
  transparan.
- `snapharness-app-icon-{1024,512,192}.png` — PNG app icon.
- `snapharness-lockup-horizontal.png` — PNG lockup transparan.
- `preview.png` — preview master, reversed, app icon, ukuran
  asli 64/32/16 px, dan palet.
- `build_logo.py` — generator aset final dari geometri outline.

Adaptive icon Android ada di
`android/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` dan
`ic_launcher_round.xml`, foreground/monochrome vector di
`res/drawable/`, latar cream di
`res/values/ic_launcher_background.xml`.

Ruang aman minimum di sekeliling mark adalah lebar satu sudut
frame. Jangan mengubah proporsi, mengganti titik tap menjadi
warna utama pada versi warna, atau menaruh master deep teal di
latar gelap; pakai versi putih untuk latar gelap.
