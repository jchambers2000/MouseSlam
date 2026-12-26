# MouseSlamBackup 1.0

Standalone AI-assisted backup utility for Windows PowerShell 5.1 and a Java 25 JDK. This runs outside Paper. [Setup and modes](README.txt) · [Recovery drill](../docs/operations.md)

Backup.ps1 coordinates VSS and Task Scheduler. MouseBackup.java streams the selected files into a temporary archive, reopens it and verifies every entry before rotating older backups.

## Before running

- Review the example paths in Backup.ps1, including the snapshot-relative path. The example assumes one C: volume and a world named world. Use a fresh destination outside the source. Keep Java and the installed scripts writable only by administrators.
- Run Estimate on a disposable copy first. Confirm the correct server.properties, start.bat and world/level.dat are present. Stop Paper completely for Offline mode. Test a restore before scheduling anything.
- Snapshot mode uses elevated privileges and produces a crash-consistent view. Flush saves before a manual snapshot. Scheduled runs require the registering administrator to remain signed in. Verify the task result, log and archive timestamp.
- Three rotating slots are shared across offline and snapshot archives. The archive is unencrypted. Keep a protected copy on another device. External databases and the separate AI ledger require their own recovery plan.

The original Windows deployment verified manual snapshots against source hashes. The public example paths have only been checked with a synthetic Java estimate in the publishing environment. A successful estimate does not exercise Windows VSS or prove recovery.
