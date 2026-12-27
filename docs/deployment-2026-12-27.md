# Deployment update — December 27, 2026

Baseline: `b0cbb27` (From The Fog guard and Incendium gold ingot
fix), which was already present on the remote main branch. This record
describes subsequent work. Values below were confirmed from selected
local configuration lines, not from a complete runtime validation.

## Sentinel 1.0: local Minecraft security monitoring

[Source, configuration, build and operations](../MouseSlamSentinel/README.md)

Added the fourth custom project. The Paper plugin collects command
attempts, non-cancelled gameplay event observations and sampled effective
permission changes. One bounded I/O worker writes categorized UTF-8 daily
logs. High/critical activity produces private notifications to authorized
reviewers and console warnings, while medium-or-higher events are retained
in the default alert archive. Offline alerts are summarized at login.
There is no external service, database, AI integration or automatic
punishment.

Verification from the operator's deployment:

- 43 deterministic offline checks passed for the command classifier,
  storage, redaction, counters, retention, review cursor and queue behavior.
- In-game output showed command attempts and an accepted creative-mode
  transition as separate evidence records.
- A sampled effective permission grant was detected.
- Login briefing returned retained unreviewed alerts.
- After acknowledging earlier alerts, a synthetic test was generated,
  displayed privately and retrieved as the sole remaining unreviewed alert.
- One status capture reported 171 stored events, zero queued tasks,
  zero dropped tasks and zero write/cleanup failures, with 90-day retention.

These observations establish basic runtime operation, not a load
benchmark or comprehensive grief/inventory attribution test. The
original build transcript and exact installed JAR hash were not supplied.
The published source is the delivered 1.0 source, with fictional example
player names and updated verification notes. The unfinished 1.1 ideas
are not included.

The two explicitly assigned staff permissions are
`mouseslamsentinel.admin` and `mouseslamsentinel.alerts`. Reviewers use
`/sentinel status`, `/sentinel alerts`, `/sentinel investigate <player>`,
`/sentinel acknowledge all` and `/sentinel test`. The private
`plugins/MouseSlamSentinel/logs/` and review directories must not be
published. Retain both through a plugin upgrade. Permission sampling does
not replace LuckPerms node audit logs; container counts are interaction
estimates. A suspicious event alone does not prove malicious intent.

### Actor privilege and incident review

The normal member role's effective LuckPerms check for
`essentials.fly` returned undefined (neither explicitly assigned nor
inherited). An explicit deny was proposed, but its application was not
observed. Owner flight was investigated; the final cause was not confirmed.
Administrative activity is monitored even when performed by an operator.
A prior command-log investigation motivated Sentinel; no player identities,
locations, historical incident records or private chat are published here.

## MouseSlamAI: high-usage evaluation

The operator confirmed these values in the installed configuration:

| Setting | Saved value |
|---|---:|
| budget.monthly-usd | 20.0 |
| limits.daily-per-player | 500 |
| limits.cooldown-seconds | 3 |
| limits.global-per-minute | 30 |
| limits.output-tokens | 500 |
| limits.admin-output-tokens | 700 |
| limits.moderation-cooldown-seconds | 15 |
| limits.moderation-global-per-minute | 10 |

The intent is to observe actual API use during a higher-usage trial.
These are **saved settings**, not proof of successful startup or of an
enforced provider billing limit. The previously reviewed public AI source
has stricter startup limits (budget, per-player requests and cooldown),
so an installed build may reject this profile. Check the startup log and
`aiadmin health` / `aiadmin usage`; provider billing remains authoritative.
Do not publish API keys, state files or live configuration, and do not
replace the public conservative build defaults with this trial profile
without reconciling the source validation and measuring usage.

## EssentialsX: AFK protection

The following values were confirmed in the installed configuration:

```yaml
freeze-afk-players: true
disable-item-pickup-while-afk: true
cancel-afk-on-interact: true
cancel-afk-on-move: true
cancel-afk-on-chat: true
cancel-afk-on-fish: true
```

The intent is AFK protection and cancellation when a player resumes
activity. These are configuration observations; a regular-player damage
and movement test was not supplied. AFK protection can be abused in combat,
so monitor it. No AFK kick setting was added to this record because its
value was not verified.

## Resource-pack compatibility follow-up

The already-pushed guard and gold-ingot changes remain intact. A
separate missing-texture investigation recovered the six configured pack
archives, validated ZIP integrity, compared From The Fog paths and reviewed
its custom asset references. No direct missing referenced custom texture or
model was established. Dynamically constructed skin-preview models remain
a possible cause, not a confirmed defect. No further overlay was deployed,
no original archives or datapacks were removed, and no live server change
was made during the investigation.

Distant Horizons Support 0.14.0's published Minecraft support and DH
client-version range lagged the Paper target and current client. A newer
upstream source tag was identified but not built or runtime-tested.
No server-side Distant Horizons installation is recorded; client-side
rendering/shader experiments do not require a server change.

## Next checks

- Confirm actual AI startup/usage at the new limits.
- Monitor Sentinel queue health, test inventory/grief events using
  controlled scenarios, and test review persistence after a normal restart.
- Test AFK protection with a non-staff player and confirm normal flight
  permissions.
- Investigate the precise missing item model before further resource changes.
- Improve alert formatting, distinguish read-only LuckPerms commands and
  correlate related command/event observations in a future Sentinel release.
