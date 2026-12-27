# Operating and recovering MouseSlam

[Overview](../README.md) · [Deployment](deployment.md) · [Software design](engineering.md) · [Measurements](measurements.md)

## Trust boundaries

The game and the web map are separate entry points. I tested the game with a whitelisted friend outside the LAN and confirmed external map access separately. Direct HTTP map access exposes whatever markers and terrain the viewer publishes. For a private deployment, restrict web access independently and use authenticated HTTPS before sharing the map broadly.

The normal game account should not run elevated. VSS requires elevated access for the backup job, so the backup scripts and Java installation need protection from writes by the game account. A server warning during one elevated launch prompted this separation in the runbook. The final account configuration still needs confirmation.

LuckPerms assigns new players to Default, which inherits Member. Moderator inherits Member, Admin inherits Moderator and Owner inherits Admin. Prefixes label roles. Individual permission nodes grant capabilities. Test a regular player’s ability to trade, set homes and recover a grave alongside denials for staff commands and access to somebody else’s grave.

## Checks after a change

Run these individually in the **Paper console**. For the custom AI command, check only the status and counters. Avoid sharing raw outputs publicly.

```text
plugins
datapack list enabled
whitelist list
bluemap tasks
spark tps
aiadmin usage
```

- Compare versions and startup errors with the last working deployment. Check that the true-ending override and Fog Guard follow their respective base packs.
- Join with a clean client. Confirm all six pack statuses and look at representative items in game.
- Test teleports and an inexpensive shop transaction with a member account. Confirm that AI consent can be withdrawn.
- Verify the map in each dimension. Review storage and recent backup timestamps.

Run the following in **Windows PowerShell** on the host to inspect the local drive and scheduled job:

```powershell
Get-PSDrive C
Get-ScheduledTask -TaskName 'MouseSlam-Backup-v1' | Get-ScheduledTaskInfo
```

A registered task can be Ready before its first execution. Check the last result, archive timestamp and verification log together.

## Backup design

| Mode | When used | Limitation |
|---|---|---|
| Offline | After a clean Paper shutdown. The worker obtains a world file lock. | Requires downtime. |
| Snapshot | Live VSS snapshot. For a manual run, flush game saves first and wait for completion. | Crash-consistent. Recent changes or database transactions can require recovery. |
| Scheduled | Snapshot every six hours under the registering administrator while signed in. | No automatic game flush. A signed-out account or low disk space can interrupt coverage. |

The worker checks for input size plus a 1 GiB allowance above a 25 GiB reserve. It keeps three rotating archives shared across offline and snapshot modes. A separate baseline copy was on the same disk. That protects against rotation, not drive loss. Backup ZIPs are unencrypted and may contain private data.

| Observed run | Files | Input | Elapsed | Result |
|---|---:|---:|---:|---|
| First manual snapshot | 1,545 | 3.37 GiB | 145 s | SHA-256 readback passed |
| Later manual snapshot | 1,555 | 3.38 GiB | 172 s | SHA-256 readback passed |

The first snapshot was extracted into a separate directory for inspection. The unattended task was registered. A successful unattended run and a full isolated application restore were not evidenced in the deployment notes. The six-hour schedule is a goal, not a guaranteed recovery point.

## Recovery drill

1. Preserve the original archive. Extract a copy into a new empty directory. Inspect world metadata, dimension data, datapacks, player files, plugin databases and startup files.
2. Isolate the test server from production services, public listeners and credentials. Check absolute paths before launching. Give it its own state directory and disable outbound integrations.
3. Boot the copy privately. Compare the seed against the private deployment record. Verify all dimensions, sample inventories, role inheritance, shop balances and grave data.
4. Review the AI ledger separately. It lives outside the server tree so a world rollback does not restore withdrawn consent or erase recorded spend. Do not enable AI against a stale ledger.
5. Record archive identity, duration, missing dependencies and test results. For live recovery, stop Paper, suspend scheduled writes, preserve the affected directory and restore into a clean location. Verify privately before reopening access and resuming backups.

## Remaining work

- Confirm the scheduled job runs unattended and keep a protected copy on a separate device.
- Test isolated recovery, including rebuilding the map after tile exclusions.
- Review public map exposure and the Windows account used to launch Paper.
- Verify the requested global moderation disablement after restart and refresh the local AI guide after server changes.
- Complete the multiplayer load test and custom boss regression checks.

## Security review (Sentinel 1.0)

Use the [Sentinel guide](../MouseSlamSentinel/README.md) for authorized
in-game review and local audit files. Check `/sentinel status` after a normal
restart; the queue should drain and dropped-task/write-failure counters
should remain zero. Test with a clearly marked synthetic alert. Preserve
the private logs and review cursors during backup and upgrade. Alert
counts are evidence records, not counts of proven incidents.

For the confirmed current AI and AFK settings, see the
[December 27 deployment update](deployment-2026-12-27.md). The high-usage AI
values require a runtime validation check before relying on them.
