# Measurements and incident notes

[Overview](../README.md) · [Deployment](deployment.md) · [Software design](engineering.md) · [Operations](operations.md)

## Measuring the game loop

I used spark snapshots from the Paper console. At 20 ticks per second, the nominal tick interval is 50 milliseconds. A low median can hide individual stalls, so I kept the 95th percentile and maximum alongside the average tick rate.

| Observed workload | TPS, 1 min | Median ms | p95 ms | Max ms | System CPU, 1 min |
|---|---:|---:|---:|---:|---:|
| Early idle baseline | 20.00 | 0.3 | 0.4 | 220.8 | 1% |
| Overworld generation at 61.53% | 20.00 | 0.5 | 1.3 | 19.4 | 32% |
| BlueMap, one render thread | 20.00 | 0.2 | 0.3 | 1.9 | 20% |
| BlueMap, four threads, transient stall | 19.81 | 1.1 | 2.5 | 880.7 | 64% |
| Light multiplayer during rendering | 20.00 | 3.0 | 4.2 | 6.7 | 58% |
| Near completion of the render queue | 20.00 | 0.3 | 0.5 | 2.8 | 14% |

Each row describes one minute. These are observations with changing player activity and background work. There was no controlled A/B test of the renderer. The 880.7 ms maximum warrants attention if it recurs. The snapshots do not identify its cause.

## The pilot that informed pregeneration

I selected a square with a radius of 1,000 blocks, kept the origin fixed and checked Chunky’s final log line. The run processed 16,129 chunks in 3 minutes 7 seconds. Dividing by 187 seconds gives 86.3 chunks per second. A final “no tasks running” message by itself would not distinguish completion from cancellation.

The 4,000-block Overworld selection reported 154,432 chunks processed at 61.53% in a later sample. The live rate was 94.7 chunks per second. That rate is a momentary estimate and includes no guarantee about other dimensions. The operator subsequently confirmed completion of all three dimensions.

## Why the map started as disconnected patches

Chunky generated game terrain. BlueMap then read that terrain and produced browser tiles. The first browser view showed only a few visible patches, while the task list showed an active Overworld update and two pending dimensions. That was consistent with unfinished rendering. The last task query showed an empty queue.

The BlueMap directory measured 7.06 GiB at the end. A prior world measurement was 3.20 GiB. The observations came from different times, but they were enough to justify keeping regenerable tiles outside the rotating backup set. Free space ended near 49.61 GiB. Changes in free space also include other Windows and backup activity.

## Incident review

| Symptom | Evidence and response | Remaining check |
|---|---|---|
| True Ending function failed during boot | A command referenced a missing advancement. A small override loaded after the original pack cleared the startup error. | Test portal entry, dragon defeat and respawn before removing the override. |
| Paper could not lock its world | A second launch encountered a directory lock. Startup later succeeded after the previous session was gone. | Prevent duplicate starts. Never remove a live lock file. |
| Unknown command at the game prompt | PowerShell pipelines had been pasted into Paper. | Keep a separate terminal for Windows administration. |
| AI commands felt too slow | A three-second paid cooldown fell outside the plugin’s accepted range. The revised configuration used a valid cooldown. | Separate cooldowns, pending requests, daily limits and provider failures when diagnosing. |
| Repeated structure pool warning | A log search counted 180 matching lines during generation. | Source remains unresolved. Inspect affected structures before attributing this to a specific pack. |

## Next test

Record three 15-minute runs at 5, 10 and 20 players with the render queue idle. Repeat with predictable map activity. Include simultaneous exploration, a busy farming area, shop purchases and one backup. Log player count, loaded chunks, median and p95 tick duration, maximum pause, process CPU, free disk space and backup duration. Capture a spark profile during repeated stalls before changing JVM flags.

A proposed operating target is sustained 20 TPS with p95 ticks under 40 ms to preserve headroom. This is a future acceptance criterion, not a measured capacity claim.
