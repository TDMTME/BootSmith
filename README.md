# BootSmith

Turn any **video, GIF, or image** into your Android's **boot animation** — the screen that plays while your phone starts up. BootSmith auto-crops it to your exact screen, packages it correctly, and installs it. It keeps a **library** of boot screens you can switch between, and can **restore the original** any time.

Stock Material You look — it follows your system colors/wallpaper.

## Requirements

- A **rooted** phone with **Magisk**.
- That's it. (Built and tested on a Moto G Stylus 5G 2024 on PixelOS, but it's generic.)

## Install

1. Download **app-debug.apk**.
2. Copy it to your phone and tap it.
3. If prompted, allow **install from unknown apps**, then **Install**.

## How to use

1. Open BootSmith → tap **New boot screen**.
2. **Choose file** → pick a video, GIF, or image.
3. Set the options:
   - **Fit** — Fill (crop), Fit (letterbox), or Stretch.
   - **Frame rate** and **Max length**.
   - **Loop** — keep playing until the phone finishes booting.
   - **Play sound at boot** — uses the video's audio, or tap **Choose sound** for a separate file. *(Requires ROM support — not every build plays boot audio.)*
4. **Build boot screen** → it's saved to your library.
5. Tap **Apply** → grant **root** when Magisk asks → **Reboot now**.
6. Your new boot animation plays on the next startup.

Want the stock one back? Tap **Restore original** on the home screen and reboot.

## How it works

- Installs as a small **Magisk module**, so it never touches the read-only system partition and uninstalling/restoring is clean.
- Frames are stored as JPG inside the boot zip to keep the size reasonable.
- Boot audio is enabled via the module's `system.prop` and embedded as `part0/audio.wav`.

## Troubleshooting

- **"Root access was denied"** — open Magisk → Superuser and grant BootSmith, then try Apply again.
- **Animation didn't change** — make sure you rebooted, and that Magisk is working (`Superuser` shows BootSmith granted).
- **No sound** — your ROM's boot animation may not support audio; the animation still plays.

The version and build are shown at the bottom of the app.
