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

## Publish to GitHub

### One-time setup on this PC

1. Install [Git](https://git-scm.com/download/win) and sign in to GitHub (browser or [GitHub CLI](https://cli.github.com/): `gh auth login`).
2. Open the project in **Android Studio** once so it can create the Gradle Wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`) if they are not in the repo yet. Commit those wrapper files so others can build without installing Gradle globally.

### Create the repo and push

From PowerShell in the project folder:

```powershell
cd D:\android_ram

# If you have not initialized git yet:
git init
git add .
git commit -m "Initial commit: RAM Monitor Android app"

# Create a new GitHub repo (pick YOUR name instead of ram-monitor-android):
gh repo create ram-monitor-android --private --source=. --remote=origin --push

# Or public:
# gh repo create ram-monitor-android --public --source=. --remote=origin --push
```

**Without GitHub CLI:** create an empty repo on [github.com/new](https://github.com/new) (no README), then:

```powershell
cd D:\android_ram
git init
git add .
git commit -m "Initial commit: RAM Monitor Android app"
git branch -M main
git remote add origin https://github.com/YOUR_USERNAME/ram-monitor-android.git
git push -u origin main
```

Replace `YOUR_USERNAME` and the repo name with yours. Use SSH remote (`git@github.com:...`) if you prefer SSH keys.