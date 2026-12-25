# BootSmith

An Android app that turns a **video, GIF, or image** into your phone's **boot animation** — auto-cropped to your screen, packaged correctly, and installed with **root**. Stock Material You look (pulls colors from your wallpaper). Keeps a **library** of boot screens you can swap between, and can **restore the original**.

Requires: a **rooted** phone (Magisk) with an unlocked bootloader. Built for the Moto G Stylus 5G 2024 (boston) on PixelOS, but it's generic.

---

## Get the APK built (no Android Studio needed)

Everything below is done from a web browser on any computer.

1. Make a free account at **github.com** if you don't have one.
2. Click **+** (top right) → **New repository**. Name it `bootsmith`, set it **Private** or Public, click **Create repository**.
3. On the new repo page, click **uploading an existing file**.
4. **Drag the entire contents of this folder** (the `app` folder, `.github` folder, `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `.gitignore`) into the upload box. Keep the folder structure.
5. Scroll down, click **Commit changes**.
6. Go to the **Actions** tab. A build called **Build APK** starts automatically.
7. When it finishes (green check, ~3–5 min), click into the run → scroll to **Artifacts** → download **BootSmith-debug-apk**.
8. Unzip it → you get `app-debug.apk`. Copy that to your phone and install it (allow "install unknown apps").

If the build **fails** (red X): open the failed run, click the **Build debug APK** step, copy the error text, and send it back — compile fixes are quick.

---

## Using the app

1. Open BootSmith, tap **New boot screen**.
2. **Choose file** → pick a video / GIF / image.
3. Set frame rate, length, fit, loop, (sound is experimental).
4. **Build boot screen** → it's saved to your library.
5. Tap **Apply** on it → grant **root** when Magisk asks → **Reboot now**.
6. First reboot shows your new boot animation.

**Restore original** is on the home screen if you want the stock one back.

---

## Notes

- Frames are stored as JPG inside the zip (bootanimation supports it) to keep size sane.
- It installs to `/product/media/bootanimation.zip` (falls back to `/system/media`), backing up the existing one first.
- Sound/boot audio is ROM-dependent and off by default; treat it as experimental.
