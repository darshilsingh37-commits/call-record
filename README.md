# Call Record (Android 11+ & Windows PC)

> **made by darshil**

A dual-platform call recording suite built for **Android 11+ (including Samsung One UI)** and **Windows PC**:

- **Android (`CallRecord-Android.apk`)**:
  - **All Phones & All Apps Mode** (toggle between *WhatsApp Only* and *All Phone + VoIP Apps* including WhatsApp, WA Business, Discord, Telegram, Zoom, Google Meet, Microsoft Teams, Signal, and cellular calls).
  - **Custom Save Folder** via Android Storage Access Framework (`Choose Folder`), defaulting to `Downloads/Call Record`.
  - **System UI Integration**: Material 3 + Dynamic Color, Quick Panel tile (`Call Record`), silent ongoing notification, `BOOT_COMPLETED` autostart readiness, and built-in audio player/share/rename/delete.
  - **Important Android OS Limitation**: Unrooted Android blocks third-party apps from tapping internal VoIP downlink streams directly (`USAGE_VOICE_COMMUNICATION`). Your microphone records anytime on Android 11+; switching to **Speakerphone** captures both sides cleanly. On Android 14+, tap the heads-up prompt or Quick Panel tile if silent background mic start is restricted.

- **Windows PC (`CallRecord-PC.exe`)**:
  - **True Two-Way Audio**: Uses **WASAPI Loopback + Microphone** mixing (`NAudio`) to capture both sides of **Discord, WhatsApp Desktop, Telegram, Zoom, Google Meet, Microsoft Teams**, and browser calls cleanly.
  - **Auto-Record in Background**: Monitors active microphone sessions, starts recording automatically when a call app opens the mic, and saves `.m4a` (or `.wav` fallback) files to `Downloads/Call Record` (or any custom folder you choose).
  - **System Tray & Autostart on Boot**: Minimizes to the Windows System Tray and registers in `HKCU\Software\Microsoft\Windows\CurrentVersion\Run` (toggleable in UI).

---

*made by darshil*
