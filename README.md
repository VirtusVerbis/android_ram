# RAM Monitor

Sideload-only Android utility (minSdk 26) for live RAM display: status-bar overlay, foreground notification, and resizable home-screen widget.

## Open in Android Studio

1. **File → Open** → `D:\android_ram`
2. Let Gradle sync (install SDK 35 if prompted).
3. Run on device (RedMagic 11 Air).

## Overlay appearance

By default **Match system** is on: overlay text color follows `textColorPrimary` (light/dark theme), size follows **display font scale** (accessibility text size), and contrast shadow follows automatically. Turn off **Match system** under **Appearance** to use manual size, color, and outline.

## Behavior

- Monitoring runs **only while the screen is on**; service stops on `SCREEN_OFF`.
- Overlay position **(0,0)** is centered in the status bar; X/Y are deltas from that point.
- See [docs/REDMAGIC_PROBES.md](docs/REDMAGIC_PROBES.md) for physical vs extended RAM probes.