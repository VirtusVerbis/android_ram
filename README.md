# RAM Monitor

Sideload-only Android utility (minSdk 26) for live RAM display: status-bar overlay, foreground notification, and resizable home-screen widget.

## Open in Android Studio

1. **File → Open** → `D:\android_ram`
2. Let Gradle sync (install SDK 35 if prompted).
3. Run on device (RedMagic 11 Air).

## Overlay appearance

By default **Match system** is on: overlay uses status-bar-style colors (dark/light by theme) and **display font scale**. A **semi-transparent background** behind overlay text is on by default for readability.

## Behavior

- Monitoring **pauses** on `SCREEN_OFF` (no polling/overlay); the foreground notification stays so resume on wake is reliable on Android 14+.
- Overlay position **(0,0)** is centered in the status bar; X/Y are deltas from that point.
- See [docs/REDMAGIC_PROBES.md](docs/REDMAGIC_PROBES.md) for physical vs extended RAM probes.