# <a href="../README.md"><img src="../docs/art/icon-speed.svg" width="40" align="center" alt="Back to the main page"></a> Performance

Each drill plants a fault, measures it, fixes it and measures again. If the fix does not show in the numbers, the drill fails.

| Drill | File |
|---|---|
| Lock contention, allocation, thread pinning, ThreadLocal, garbage collectors | [JvmDrills.java](JvmDrills.java) |
| Missing index, deadlock, write skew, unbalanced booking | [sql-drills.sh](sql-drills.sh) |
| Steady load with a latency limit | [load.js](load.js) |

One run of the Java and database drills:

| Fault | Before | After |
|---|---:|---:|
| Slow work inside a lock | 187 ms | 13 ms |
| `String.format` on a hot path | 816 bytes a call | 48 bytes a call |
| A buffer for each virtual thread | 134 MB | 5 MB |
| Longest pause, Parallel against ZGC | 126 ms | 0.1 ms |
| Missing index | 3,294 pages read | 23 pages read |

Numbers change with the machine. The [latest run](../../../actions/workflows/ci.yml) has fresh ones.

[← Back to the main page](../README.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
