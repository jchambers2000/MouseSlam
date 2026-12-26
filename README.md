# MouseSlam | Operating a self-hosted Minecraft server

I built MouseSlam to run a private hard-survival world on a six-core desktop with 16 GB of RAM. Friends could join from a standard Java client, explore three customized dimensions, trade through player shops and talk to an optional AI guide. The engineering question was how to keep all of that responsive while the same machine generated terrain, rendered a browser map and took backups.

**Recorded deployment** · December 2026 · Paper 26.4.1 build 90 · Temurin Java 25 · Windows 10

| Measured result | What it establishes |
|---|---|
| 16,129 chunks in 187 seconds | The 1,000-block Overworld pilot averaged 86.3 chunks per second. |
| 3.0 ms median tick, 4.2 ms p95 | One minute of light multiplayer activity during map rendering. |
| 5 of 5 client packs loaded | A client accepted, downloaded and reported success for each pack in the stack. |
| 1,555 files verified in a 172-second snapshot run | ZIP contents matched the source snapshot. Application recovery remains a separate test. |

[Deployment and gameplay](docs/deployment.md) · [Custom software](docs/engineering.md) · [Performance and incidents](docs/measurements.md) · [Operations and recovery](docs/operations.md)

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

This is a documentation repository. The results come from the operator’s console captures, saved configuration presets, build checks and deployment notes. AI assistance was used for development and documentation. Third-party plugins and datapacks remain their authors’ work. No server distribution, player files, live configuration, API keys, world download or third-party binaries are included.

Project references: [Paper](https://papermc.io/) · [Chunky](https://github.com/pop4959/Chunky) · [BlueMap](https://bluemap.bluecolored.de/) · [LuckPerms](https://luckperms.net/) · [spark](https://spark.lucko.me/) · [QuickShop-Hikari](https://quickshop-community.github.io/QuickShop-Hikari-Documents/)
