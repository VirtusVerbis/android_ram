# RAM Monitor

Sideload-only Android utility (minSdk 26) for live RAM display: status-bar overlay, foreground notification, and resizable home-screen widget. Optional readouts include physical vs extended RAM split and battery/CPU/GPU temperatures where the device exposes them.

**Testing:** Development and manual testing have been done on a **RedMagic 11 Air** only. The app targets standard Android APIs and sysfs paths used on many devices, so it should work elsewhere, but extended-RAM labeling, thermal zones, and overlay behavior can differ by OEM—see [docs/REDMAGIC_PROBES.md](docs/REDMAGIC_PROBES.md).

## Screenshots

*Status bar overlay (compact free RAM) and breakdown home-screen widget.*

<img src="docs/images/overlay-and-panel.png" width="280" alt="Status bar overlay showing free RAM and a resizable widget with physical and extended memory plus temperatures" />

*Foreground notification (lock-screen friendly when the display is on).*

<img src="docs/images/notification.png" width="400" alt="RAM Monitor notification showing free RAM and battery temperature" />

*In-app monitor, overlay, and appearance settings.*

<img src="docs/images/settings.png" width="280" alt="RAM Monitor settings for polling, overlay permission, and position offsets" />

## Open in Android Studio

1. **File → Open** → select this repository folder.
2. Let Gradle sync (install SDK 35 if prompted).
3. Run on a connected device or emulator (API 26+).

## Overlay appearance

By default **Match system** is on: the overlay uses status-bar-style colors (dark/light by theme) and **display font scale**. A **semi-transparent background** behind overlay text is on by default for readability.

## Behavior

- Enable **monitor** to run a foreground service with configurable **poll interval** (1–60s).
- Monitoring **pauses** on `SCREEN_OFF` (no polling/overlay updates); the foreground notification stays attached so resume on wake is reliable on Android 14+.
- The **overlay** needs “display over other apps”; position **(0,0)** is the center of the status bar, with X/Y deltas (optional separate landscape offsets).
- Android often blocks third-party overlays on the PIN/pattern lock screen—use the **notification** for RAM there; the overlay typically appears after unlock.
- The **home-screen widget** resizes between compact, wide, and breakdown layouts; thermal lines follow the same formatter as the notification when probes succeed.
- See [docs/REDMAGIC_PROBES.md](docs/REDMAGIC_PROBES.md) for how physical vs extended RAM and system metrics are probed on the reference device.