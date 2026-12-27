# MouseSlam | Operating a self-hosted Minecraft server

I built MouseSlam to run a private hard-survival world on a six-core desktop with 16 GB of RAM. Friends could join from a standard Java client, explore three customized dimensions, trade through player shops and talk to an optional AI guide. The engineering question was how to keep all of that responsive while the same machine generated terrain, rendered a browser map and took backups.

**Recorded deployment** · December 2026 · Paper 26.4.1 build 90 · Temurin Java 25 · Windows 10

| Measured result | What it establishes |
|---|---|
| 16,129 chunks in 187 seconds | The 1,000-block Overworld pilot averaged 86.3 chunks per second. |
| 3.0 ms median tick, 4.2 ms p95 | One minute of light multiplayer activity during map rendering. |
| 6 of 6 client packs loaded | v1.1 deployment confirmed by the operator, including a standard vanilla client check. The earlier v1.0 result was 5 of 5. |
| 1,555 files verified in a 172-second snapshot run | ZIP contents matched the source snapshot. Application recovery remains a separate test. |

[Deployment and gameplay](docs/deployment.md) · [Custom software](docs/engineering.md) · [Performance and incidents](docs/measurements.md) · [Operations and recovery](docs/operations.md)

## AI-assisted source code

I used AI to generate and refine two Java plugins and a backup utility, then deployed and tested them on the server. These public editions use example settings and omit runtime data.

| Project | Start here | Code worth reviewing |
|---|---|---|
| [MouseSlamAI](MouseSlamAI/) | Optional chat, server guide, NPCs and diagnostic summaries | [Queue and consent checks](MouseSlamAI/MouseSlamAI.java) · [Local ledger](MouseSlamAI/Store.java) · [Tests](MouseSlamAI/SmokeTest.java) |
| [MouseSlamResourcePacks](MouseSlamResourcePacks/) | Six ordered client packs sent on join (v1.1) | [Request validation](MouseSlamResourcePacks/PackSettings.java) · [Event handler](MouseSlamResourcePacks/MouseSlamResourcePacks.java) |
| [MouseSlamBackup](MouseSlamBackup/) | Standalone Windows backup tool | [VSS orchestration](MouseSlamBackup/Backup.ps1) · [Archive verification](MouseSlamBackup/MouseBackup.java) |

### Build and test

Use a fresh checkout and a JDK 25 installation. From either plugin folder, run `bash build.sh` on Linux or `.\Build.ps1` in Windows PowerShell. The scripts read the pinned dependencies, check SHA-256, compile the named Java files, run offline fixtures and package the descriptor and defaults in `target/`. Keep the original example files for the tests. Configure the installed copies after first launch. Do not copy build dependencies or test classes into the server.

The original deployment recorded 27 AI and 12 resource-pack smoke checks. The public layout and example files were adapted afterward. The publication environment had Java 21, so full Java 25 builds, Paper integration and Windows task scheduling have not been repeated on this edition. Standalone tests covered the redaction policy, rate gate, example pricing, diagnostic summaries and backup estimate. Recheck API model availability, rates and pack permissions before enabling integrations.

## Latest integration: From The Fog

[Technical integration and vanilla testing](docs/from-the-fog.md) covers Herobrine encounters, the six-pack stack, Fog Guard, EssentialsX command resolution and pending checks. The public source is updated to v1.1; the deployed binary was verified on the target server, but a fresh Java 25 build of the public edition is pending.

## Architecture

```mermaid
flowchart LR
  Player[Java client] -->|Authenticated game session| Paper[Paper JVM]
  Player -->|Optional downloads| Packs[Pack hosts]
  Browser[Map viewer] --> Map[BlueMap web server]
  subgraph PC[Single Windows host]
    Paper --> World[(World and plugin data)]
    Paper --> Map
    Map --> Tiles[(Rendered tiles)]
    Paper --> AI[MouseSlamAI]
    AI --> Ledger[(Consent and usage state)]
    World -->|VSS snapshot| Backup[Backup worker]
    Backup --> Archive[(Verified ZIPs)]
  end
  AI -->|Opted-in assistance or staff diagnostics| API[OpenAI API]
```

The map is a separate web service inside the server process. Minecraft authentication protects the game. It does not grant or restrict browser access. The backup worker also runs separately and needs different Windows privileges from Paper.

## Design decisions

- **Move generation work ahead of player exploration.** I tested a small square, checked throughput and disk growth, then generated each dimension separately. Players can still travel beyond those squares.
- **Keep the client simple.** Datapacks control server gameplay. A custom Java plugin offers the matching visual assets on join. Client mods remain optional.
- **Keep external requests away from the tick loop.** The AI plugin uses one worker, a bounded queue and an estimated monthly spending limit. Players can decline AI entirely.
- **Separate recoverable data from rebuildable files.** The world, inventories and plugin databases belong in the main backup. Rendered tiles can be rebuilt. The AI ledger needs independent handling because restoring old consent and spending records has real consequences.

## What remains open

The configured 40 slots are a ceiling. The target is 10–20 concurrent players, and the recorded multiplayer measurements cover a much smaller session. Other open checks include an isolated restore boot, independent backup storage, end-to-end custom boss fights and verification of the scheduled job after its first unattended run.

## Scope and attribution

This repository combines a deployment case study with the custom source files. The results come from the operator’s console captures, saved configuration presets, build checks and deployment notes. AI assistance was used for development and documentation. Third-party plugins and datapacks remain their authors’ work. No server distribution, player files, live configuration, API keys, world download or third-party binaries are included.

Project references: [Paper](https://papermc.io/) · [Chunky](https://github.com/pop4959/Chunky) · [BlueMap](https://bluemap.bluecolored.de/) · [LuckPerms](https://luckperms.net/) · [spark](https://spark.lucko.me/) · [QuickShop-Hikari](https://quickshop-community.github.io/QuickShop-Hikari-Documents/)

## Recent Updates

See the [MouseSlam Changelog](docs/changelog.md) for compatibility fixes and validation results.

## Local security monitoring: Sentinel

[MouseSlamSentinel v1.0](MouseSlamSentinel/) is a fourth custom project:
a local-only Paper audit and notification plugin. It observes privileged
command attempts separately from gameplay event records, writes daily
categorized files through a bounded worker, and offers private staff
alerts and retained-log investigations. No database, remote telemetry or
automatic punishments are required.

The deployment smoke check showed 171 saved events with zero dropped
tasks, zero queued tasks and zero write/cleanup failures in one snapshot.
Login briefings, command/game-mode detection, a sampled permission change,
acknowledgement and synthetic alert retrieval were observed. Comprehensive
gameplay coverage and load impact remain open.

[December 27 deployment update and verification boundaries](docs/deployment-2026-12-27.md)
