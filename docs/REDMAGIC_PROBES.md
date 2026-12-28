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