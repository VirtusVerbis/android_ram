# App icon source

Use **`RAM_monitor_icon.png`** as the launcher master.

After editing it, regenerate mipmaps from the project root (PowerShell):

```powershell
$src = 'design\RAM_monitor_icon.png'
Add-Type -AssemblyName System.Drawing
$img = [System.Drawing.Image]::FromFile((Resolve-Path $src))
$sizes = @{ 'mipmap-mdpi' = 48; 'mipmap-hdpi' = 72; 'mipmap-xhdpi' = 96; 'mipmap-xxhdpi' = 144; 'mipmap-xxxhdpi' = 192 }
$base = 'app\src\main\res'
foreach ($folder in $sizes.Keys) {
  $dir = Join-Path $base $folder
  $px = $sizes[$folder]
  $bmp = New-Object System.Drawing.Bitmap $px, $px
  $g = [System.Drawing.Graphics]::FromImage($bmp)
  $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
  $g.DrawImage($img, 0, 0, $px, $px)
  $g.Dispose()
  $bmp.Save((Join-Path $dir 'ram_launcher.png'), [System.Drawing.Imaging.ImageFormat]::Png)
  $bmp.Save((Join-Path $dir 'ram_launcher_round.png'), [System.Drawing.Imaging.ImageFormat]::Png)
  $bmp.Dispose()
}
$img.Dispose()
Copy-Item -Force $src 'app\src\main\ic_launcher-playstore.png'
```

Manifest icons: `@mipmap/ram_launcher` and `@mipmap/ram_launcher_round`.

`RAM_icon.png` is kept for reference only; it is **not** packaged in the app.