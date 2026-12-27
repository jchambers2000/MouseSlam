# MouseSlamSentinel 1.0 — local Minecraft audit plugin

**Status: deployed and basic runtime smoke checks observed.** Target:
Paper `26.4.1.build.90-beta`, Java 25, Windows. This is a standalone plugin.
No Discord, web dashboard, database, AI, telemetry, HTTP calls, punitive
actions, extra server dependency, datapack modifications or world changes.

## What it does

* Writes human-readable UTF-8 daily audit logs, Central Time by default
  (each timestamp includes its UTC offset). The server console and in-game
  investigation output may use UTC.
* Records player/console/RCON command attempts separately from accepted
  event observations. Unknown and private command arguments are redacted.
* Records game mode, teleport and command-sourced potion events; verifies
  game mode one tick later when still observable.
* Observes actual creative inventory slot changes, player block events,
  container interactions, explosions, named/tamed animal deaths and sessions.
* Detects changes in online players' operator status and selected effective
  permissions every five seconds. Privilege command attempts also alert.
* Maintains configurable 90-day retention of daily log files.
* Sends high/critical alerts to explicitly authorized online players and
  to console; all medium/high/critical events are saved in alerts by default.
* Suppresses repetitive *notifications*, not file records. Unreviewed
  alert count on next login; per-reviewer persistent acknowledgement cursor.
* One bounded I/O worker handles log persistence, reads and cleanup.
  No database or external dependencies at runtime.

## Build on your Windows server or another trusted Windows machine

1. Extract this ZIP into a separate development directory (for example
   `C:\Minecraft\MouseSlam-Dev\MouseSlamSentinel`). Do not extract into
   the live server's plugins folder.
2. Use a **JDK 25** (not just a Java runtime). Verify `javac -version`
   and `java -version`. The build compiles with `--release 25`.
3. From the extracted folder, run:

   ```powershell
   powershell -NoProfile -File .\Build.ps1
   ```

   If execution policy blocks the downloaded script, first inspect it
   and the dependency manifest. If you trust the file, use a process-only
   policy override:

   ```powershell
   powershell -NoProfile -ExecutionPolicy Bypass -File .\Build.ps1
   ```

4. The script downloads the pinned Paper API and Maven Central libraries,
   checks SHA-256 values inherited from the previously verified MouseSlamAI
   build inputs, compiles all plugin sources, runs SmokeTest and creates
   `target\MouseSlamSentinel-1.0.jar`. It stops on any failed step.
   Do not install anything if compilation, checksums or tests fail.

   Linux alternatives: JDK 25 + `./build.sh`; Maven project provided for
   compilation (`mvn clean package`), but use the direct scripts for the
   deterministic smoke tests. No runtime library downloads are performed.

## Stage before installing on MouseSlam

Use a **separate test server folder** with the same Paper 26.4.1 build 90
and a fresh test world, preferably on a test PC. If running on the same
machine as production, use another port, restrict access to a trusted
local network (or loopback for same-machine testing), keep online-mode
enabled, and never point it at the live world, plugins or server directory.
Do not copy world credentials or production data into the test instance.

Copy the freshly built JAR to the **test server's** `plugins\` directory
and boot Paper normally. Do not hot-reload plugins. Confirm that the
console reports `Sentinel ready` and that `sentinel status` reports
running, zero dropped tasks and no I/O failures. Watch for exceptions.

Use the console to grant permissions to your own exact Minecraft username
with LuckPerms installed in the test instance:

```text
lp user YOUR_USERNAME permission set mouseslamsentinel.admin true
lp user YOUR_USERNAME permission set mouseslamsentinel.alerts true
```

Replace YOUR_USERNAME with your actual Minecraft account name. No
automatic OP notification grant: both permissions default false. A broad
LuckPerms wildcard could still grant them, so verify effective permissions.
Do not grant either permission to normal members. Console can read/administer
without the player permissions. RCON commands are audited but cannot use the
plugin's administrative interface.

### Acceptance checklist (test world only)

- [ ] `sentinel status` displays running, queue counters and retention.
- [ ] While your authorized player is online, type `sentinel test` in
      console. An explicitly synthetic HIGH alert appears privately in game,
      in console and in the alerts/system files.
- [ ] As a normal member, attempt a disallowed `/minecraft:gamemode creative`.
      The command attempt is recorded; the player's game mode does not change.
- [ ] As authorized staff, use `/minecraft:gamemode creative` then
      `/minecraft:gamemode survival`. The attempt and non-cancelled game
      mode event are separate records. Wait a tick between commands to
      corroborate current-mode state; check log timestamps.
- [ ] In creative, modify a few inventory slots; verify creative slot records.
- [ ] In the test world, move an item out of a chest, place and break a block,
      and teleport. Verify item/location and accepted/estimate labels.
- [ ] Toggle a harmless watched permission on a disposable online test user,
      wait at least five seconds and check the permissions log; revert it.
- [ ] Verify an ordinary user cannot run /sentinel or see private alerts.
- [ ] Log out the authorized player; from console type `sentinel test`.
      Rejoin and check the unreviewed count, then acknowledge it.
- [ ] Restart *test* Paper; verify persisted acknowledgement and no startup errors.
- [ ] Confirm console/test log `sentinel status` shows zero write failures
      and no unexpected dropped tasks.

Only after the above passes, back up the production server; stop it with
its normal shutdown procedure, copy the JAR to the production plugins folder,
restart normally, grant permissions to your own user in production,
and use the synthetic test alert once. Do not grant yourself extra
permissions beyond the two listed above just for Sentinel.

Rollback: stop Paper, remove this plugin's JAR and restart. Leave the
`plugins\MouseSlamSentinel\logs` and review files intact for investigations.
No changes to world data or datapacks are required.

## Commands

| Command | Behavior |
| --- | --- |
| /sentinel status | Running, event writes, queued and dropped tasks, I/O errors |
| /sentinel alerts | Most recent 12 unreviewed alerts and total within retention |
| /sentinel alerts high | HIGH and CRITICAL unreviewed alerts |
| /sentinel alerts critical | CRITICAL only |
| /sentinel investigate ExamplePlayer | Newest 15 matching actor/affected player records for today's date |
| /sentinel investigate ExamplePlayer 7 | Last seven calendar dates, including today, username or UUID |
| /sentinel acknowledge all | Mark your retained alerts through now reviewed; never deletes logs |
| /sentinel toggle | Mute/unmute live notifications for current login; file logging continues |
| /sentinel test | Generate clearly marked synthetic alert |
| /sentinel reload | Explains that a normal restart is required for configuration changes |

In-game command access: `mouseslamsentinel.admin`; live alerts and join
briefings: `mouseslamsentinel.alerts`. Grant both to the intended reviewer.
The console has its own review cursor. Queries have bounded results,
a short per-reviewer request cooldown and a concurrent reader limit.
Acknowledgement is per reviewer, not global. The live mute resets at
logout/restart.

## Logs

```text
plugins/MouseSlamSentinel/
  config.yml
  logs/
    alerts/YYYY-MM-DD.log
    commands/YYYY-MM-DD.log
    gamemode/YYYY-MM-DD.log
    teleport/YYYY-MM-DD.log
    effects/YYYY-MM-DD.log
    permissions/YYYY-MM-DD.log
    inventory/YYYY-MM-DD.log
    grief/YYYY-MM-DD.log
    sessions/YYYY-MM-DD.log
    system/YYYY-MM-DD.log
  review/<reviewer UUID>.txt
```

Each line:
`timestamp | severity | category | rule | associated player | UUID | evidence | details`

The alerts folder contains a copy of each event at or above the file minimum.
Investigate searches the original categories only to prevent double counting.
A command attempt and its associated game mode event are **different evidence
records**, not two separate proven incidents. Alert counts count records.

PowerShell review on your existing Windows server:

```powershell
cd C:\Minecraft\Server\plugins\MouseSlamSentinel
Get-ChildItem .\logs\alerts
Get-Content (Join-Path .\logs\alerts ((Get-Date -Format yyyy-MM-dd) + '.log')) -Tail 30
Get-ChildItem .\logs -Recurse -Filter *.log | Select-String -SimpleMatch 'ExamplePlayer'
```

Use the server's configured log timezone when locating date files. If today's
alert file does not exist, no qualifying event may have been logged yet.
Use `sentinel test` on a stage instance to check the pipeline.

## Detection rules / interpretation

| Rule | Default severity | Evidence |
| --- | --- | --- |
| MS-001 | High | Administrative game mode command, accepted creative/spectator change, or joining in that mode |
| MS-002 | High | Item spawn command attempt (not proof items were received) |
| MS-003 | Critical on privilege command or observed privilege grant; medium on observed removal | OP/LP commands; watched effective permissions or OP changed |
| MS-004 | High | Other selected privileged commands including execute, sudo, fill, kill, flight and WorldEdit |
| MS-005 | Medium for command; info for other teleport causes | Teleport command attempt or teleport event |
| MS-006 | Medium | Effect command attempt or command-sourced effect event |
| MS-007 | High | 12 creative inventory slot changes within one per-player detection window |
| MS-008 | High | 100 accepted player block breaks within one detection window |
| MS-009 | High | 3 accepted gamemode changes within one detection window |
| MS-010 | High | Estimated withdrawal volume of 256 items within one detection window |
| MS-011 | Medium | Accepted entity/block explosion event |
| MS-012 | Medium | Named/tamed animal death event |

Thresholds are per-player fixed 60-second windows from the first observed
event, not sliding windows. The entire window fires once. Alerts flag
activity for human review, **not unauthorized intent or proven grief**.
All staff, including the owner, are monitored. No automatic punishments.

## Evidence and limits

* COMMAND_ATTEMPT: a command was seen before execution. This is not proof
  of permission, success, or any resulting changes. CANCELLED_COMMAND means
  a cancellation was visible at monitor priority. A rejected vanilla
  command can still be logged as an attempt.
* ACCEPTED_EVENT: the event was not canceled when the listener ran at
  MONITOR priority. It is stronger than a command alone, not an absolute
  completion guarantee. Plugins can subsequently change state. The affected
  player may differ from the initiating operator.
* OBSERVED_STATE / OBSERVED_SLOT_CHANGE / OBSERVED_STATE_CHANGE: sampled
  state or Paper inventory slot-change event. Creative inventory changes
  also include rearrangements, and do not prove new items were created.
* INTERACTION_ESTIMATE: container click/drag, not an authoritative
  transaction ledger. Withdrawal estimates may overcount shift clicks,
  swaps and failed capacity transfers, miss other actions or report a
  cursor pickup rather than permanent removal. Concurrent or automated
  hoppers, golems and arbitrary plugin/NBT changes are not fully tracked.
* Permission changes: this implementation does not subscribe directly to
  LuckPerms node events. Offline-user/group mutations, short-lived changes
  between polls, and unwatched nodes may be missed; LP command roots are
  logged as privilege attempts. Effective-permission changes can also be
  caused by switching worlds or contexts, not necessarily a privilege grant.
  Attribution to the modifying administrator is not established.
* A single block event, including multi-place actions, need not represent
  every affected block. Explosions use the event's block list size and only
  name a player when Paper reports a TNT source. Direct edits via plugins,
  WorldEdit, datapacks, fluids and other mechanics are not fully captured.
  CoreProtect is a separate tool for comprehensive block history/rollback.
* Commands dispatched internally by other plugins, command blocks, and
  custom/nested aliases may bypass preprocess coverage; nested privileged
  commands are flagged at their root without retaining private arguments.
* Redaction: only roots and limited simple tokens for recognized commands
  are retained. LP/unknown/chat/auth arguments, selectors with components,
  NBT and book text are deliberately withheld. This is conservative rather
  than perfect: whitelisted arguments may still reveal player-chosen data.
  No raw chat, IP addresses, passwords or arbitrary item metadata are collected.
  Protect the server log folder; ordinary Paper logs have separate policies.
* Files are ordinary local logs, not tamper-proof or forensic-grade storage.
  Someone with OS/server control can modify them. Abrupt power failure,
  saturated queue or disk errors may lose records; the console warns on
  failures, and status exposes counters (since restart). The writer closes
  on clean shutdown, waiting up to 10 seconds for the queue.
* Retention applies only to dated *.log files in known categories.
  No archival export is automatic. Local storage is the only destination.
* A busy reader can temporarily delay the same I/O worker's writes.
  Monitor queue depth on large servers; the default is intended for a
  small friend server. No measured production performance is claimed.

## Verification

The 43 offline smoke checks cover the pure-Java classifier, evidence encoding,
storage, redaction, retention, queries, review cursor and queue behavior.
The operator subsequently demonstrated basic runtime use of Sentinel on
MouseSlam: command and game-mode monitoring, a sampled permission change,
login briefing, acknowledgement and a synthetic alert. A status capture
showed 171 saved events, with zero queued tasks, drops or write failures.
See verification.txt and the deployment note for remaining checks.


API references reviewed:
* https://jd.papermc.io/paper/26.4.1/org/bukkit/event/player/PlayerGameModeChangeEvent.html
* https://jd.papermc.io/paper/26.4.1/io/papermc/paper/event/player/PlayerInventorySlotChangeEvent.html
* https://jd.papermc.io/paper/26.4.1/org/bukkit/event/entity/EntityPotionEffectEvent.html
* https://docs.papermc.io/paper/dev/project-setup/
