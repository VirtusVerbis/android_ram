# RedMagic / ZTE RAM probes

This app shows physical vs extended RAM when the OS exposes enough data without root.

## Typical readable sources on Nubia / RedMagic

| Probe | Path / API | Meaning |
|-------|------------|---------|
| `ActivityManager.availMem` | SDK | System “available” RAM (consolidated fallback) |
| `ActivityManager.totalMem` | SDK | Physical RAM total (usual marketing size minus reserved) |
| `MemAvailable` | `/proc/meminfo` | Kernel estimate of reclaimable RAM |
| `SwapTotal` / `SwapFree` | `/proc/meminfo` | Swap pool (often includes zRAM-backed expansion) |
| `/proc/swaps` | file | Active swap devices |
| `zram0/disksize` | sysfs | Configured zRAM capacity |
| `zram0/mem_used_total` | sysfs | Bytes used by zRAM (when readable) |
| `persist.zte.mindsync.zram.wb_size` | `getprop` | ZTE MindSync writeback size (configuration) |

## UI labels

- **Physical** — `MemAvailable` (when readable) vs `totalMem`.
- **Extended** — `SwapFree` / `SwapTotal` or zRAM headroom when swap lines are missing.
- **Consolidated overlay** — sum of reliable parts, else `availMem`.

## When you see N/A

SELinux or permissions may block `/sys/block/zram0/*` or `getprop` from app context. Use the in-app **Diagnostics** table after install on your RedMagic 11 Air and refresh once; successful probes are cached until you refresh diagnostics again.

## System breakdown / diagnostics

| Probe | Source | Notes |
|-------|--------|--------|
| Battery temp | `BatteryManager.EXTRA_TEMPERATURE` | Usually available |
| CPU / GPU temp | `/sys/class/thermal/thermal_zone*/{type,temp}` | Picks first matching zone name; full zone list is in **System probes** |
| CPU utilization | Δ from `/proc/stat` `cpu` line, else `HardwarePropertiesManager.getCpuUsages()` | Often **N/A** for sideloaded apps; FGS/widget omit CPU % when unresolved |
| Load average (1m) | `/proc/loadavg` first field | Rough busy-ness, **not** CPU percent; often blocked together with `/proc/stat` |
| GPU utilization | `kgsl-3d0/gpu_busy_percentage`, `gpubusy`, etc. | Qualcomm paths; may be N/A if sysfs is blocked |

Widget and **System breakdown** show resolved values; **Diagnostics → System probes** lists each path so you can see what your build exposes.

## Memory composition (in-app)

The **Memory composition** section reads additional `/proc/meminfo` keys on **Refresh** only (not on overlay poll interval). Values are system-wide kernel categories, not per-app RAM.

| Key | Role |
|-----|------|
| `MemAvailable` | Same family as **Physical** in RAM breakdown / overlay |
| `AnonPages` | Anonymous pages (typical app RAM growth signal) |
| `Cached` | Page cache (often reclaimable) |
| `Buffers` | Block I/O buffers |
| `SReclaimable` / `Slab` | Slab reclaimable vs total slab |
| `Shmem` | Shared memory |
| `SwapCached` | Swap-backed cache when present |

**Reset baseline** stores the current snapshot so deltas show change since that point. Sideloaded apps cannot attribute memory to other packages; use Developer options / `adb shell dumpsys meminfo` for per-app inspection.

## Self-trim

RAM Monitor trims its own optional UI/diagnostic state on memory pressure and when the monitor pauses for `SCREEN_OFF`, without killing other apps.