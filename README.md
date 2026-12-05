# Call Record (Android 11+ & Windows PC)

> **made by darshil**

A dual-platform call recording suite built for **Android 11+ (with dedicated Samsung One UI Mode)** and **Windows PC**:

- **Android (`CallRecord-Android.apk`)**:
  - **Clean 3-Tab Material 3 UI** (`Home`, `Recordings`, `Settings`) with Dynamic Color, Live Activity Log, Quick Panel tile (`Call Record`), and `BOOT_COMPLETED` autostart readiness.
  - **Samsung One UI Mode**: Optimized for Galaxy S23 / One UI using dual-mic `CAMCORDER` priority, One UI call audio mode detection (`MODE_IN_COMMUNICATION`, `MODE_IN_CALL`, `MODE_COMMUNICATION_REDIRECT`, active VoIP playback), and 1-tap shortcuts for *Allow restricted settings* and *Unrestricted battery*.
  - **All Phones & All Apps Toggle**: Switch between *WhatsApp Only* and *All Phone + VoIP Apps* (Cellular Phone, WhatsApp, WA Business, Discord, Telegram, Zoom, Google Meet, Microsoft Teams, Signal).
  - **Custom Save Folder**: Defaults to `Downloads/Call Record`, or choose any folder via Storage Access Framework. Records locally to cache first and exports cleanly to `.m4a`.
  - **Important Android OS Limitation**: Unrooted Android blocks third-party apps from tapping internal VoIP downlink streams directly (`USAGE_VOICE_COMMUNICATION`). Your microphone records anytime on Android 11+; switching to **Speakerphone** captures both sides. Enabling **Accessibility Helper** enables hands-free start on Android 14+.

- **Windows PC (`CallRecord-PC.exe`)**:
  - **True Two-Way Audio (Speakers + Bluetooth Headsets)**: Captures **both** `Communications` and `Multimedia` WASAPI loopback endpoints + `Communications` microphone (`NAudio`), encoding cleanly to `.m4a` (with `.wav` fallback).
  - **Real-Time Call Detection**: Monitors live WASAPI capture sessions + Windows microphone consent store for **Discord, WhatsApp Desktop, Telegram, Zoom, Google Meet, Microsoft Teams**, and browser calls.
  - **Autostart & Tray Integration**: Minimizes to a custom System Tray icon, registers in `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`, and wakes the window to the front when re-opened.

---

*made by darshil*
