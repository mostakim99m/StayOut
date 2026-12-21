# StayOut

An Android app for focused phone use: timed full-phone lock, app and website blocking, daily limits and Shorts/Reels blocking.

<p align="center"><img src="docs/screenshot.png" alt="StayOut" width="560"></p>

## Features

- **Lock** the whole phone for a set time or on a schedule; survives restarts.
- **Block** apps and websites in all major browsers; daily per-app limits.
- **Shorts / Reels blocking** in YouTube, Instagram and Facebook, in apps and browsers.
- **Strict mode** (1 hour to 30 days) that cannot be undone early.
- Emergency dialer while locked, fingerprint lock and usage stats.

## Install

1. Download the latest `StayOut-x.y.z.apk` from **[Releases](https://github.com/mostakim99m/StayOut/releases/latest)**.
2. Open it on your phone and allow *Install unknown apps* when asked. New versions install over the old one.
3. In **Settings**, grant all permissions (Accessibility, Usage access, battery: Unrestricted).
4. On Android 13+, if Accessibility is greyed out: **App info › ⋮ › Allow restricted settings**.

## Building

Every push to `main` builds the APK with GitHub Actions and publishes it under Releases (the last 5 are kept). To build manually: **Actions › Build APK › Run workflow**.

---

Developed by **Mostakim Alam**
