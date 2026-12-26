MouseSlam Backup 1.0 | Windows PowerShell 5.1 + Temurin JDK 25
Install the two source files under C:\Program Files\MouseSlamBackup (admin).
Review before running. Keep this directory and Java install admin-write-only.
Use a trusted Java installation on PATH. No RCON or plugin required.
From Windows PowerShell in this folder:
  powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File .\Backup.ps1 -Mode Estimate
Use the same command with the mode replaced as below. If Windows marks the downloaded
files as blocked, review them before unblocking via file Properties.

Estimate: reads the current size. May create backup folder and a lock file. No archive.
Offline: after Paper has fully stopped via stop, make the first clean backup.
  Requires world/session.lock and takes a file lock. Keep Paper stopped until done.
  Copy this first ZIP off the drive before scheduling. All automatic and offline
  archives in this folder share three retention slots.
Snapshot: run as administrator after pregeneration. On a quiet server, first run
  save-all flush in Paper and wait for completion. Uses Windows VSS on C: without
  application coordination. Scheduled snapshots do NOT flush Paper. They are
  crash-consistent only. Recent changes may be missing, plugin DBs may need
  recovery. VSS/NTFS support required. Never falls back to copying live files.
  Temporary VSS snapshot and directory link are removed on normal exit. After
  interruption check backup.log and vssadmin list shadows for leftover IDs.
Schedule: ONLY after a successful Snapshot and restore drill, as administrator.
  Creates ExampleSMP-Backup-v1, every 6 hours starting 6 hours after registration,
  under the current admin account while signed in (locked desktop OK).
  Requires trusted local users, protected scripts and Java. Check Task Scheduler
  Last Run Result, backup.log and actual ZIP timestamps regularly. No alerts.
RemoveSchedule: prompts to unregister the task. Does not erase archives.

Source C:\ExampleSMP\Server, world name world. Includes all dimensions under world,
datapacks, player files, plugins and local databases, configs and startup files.
Excludes logs, cache, libraries, versions, crash-reports, backups, session.lock,
and bluemap/web, bluemap/maps, plugins/BlueMap/web and plugins/BlueMap/maps.
Adjust exclusions for custom render storage. External databases and external
files need separate backups. Avoid links/junctions. ZIPs are NOT encrypted.
Restrict access: plugin credentials and player data may be present.
Output C:\ExampleSMP\Backups. Allows for input size plus 1 GiB margin above
25 GiB reserve, checks during writing. Concurrent disk activity and VSS can
consume more. Skips on low space, never prunes to make room first. ZIP entries
are read back and SHA-256 compared with source data before rotation. Keep
separate copies outside this folder to exempt them from automatic rotation.

Restore drill: use File Explorer Extract All to a NEW empty directory on a
drive with sufficient free space. Check world/level.dat, world/datapacks,
players, plugins, start.bat and server.properties. Never run the copied
start.bat without checking absolute paths. Test on an isolated machine with
external integrations disabled, no production database or public ports.
Confirm the server boots, seed <your recorded seed>, datapacks, items and player
progress. Record the archive name, time and test outcome. For actual recovery
stop Paper, disable scheduling, preserve the original server folder, restore
the checked copy into its place and verify privately before opening access.
Do not merge an archive into an existing world.
