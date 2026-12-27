# Deployment and gameplay

[Overview](../README.md) · [Software design](engineering.md) · [Measurements](measurements.md) · [Operations](operations.md)

## Host and runtime

I used a Ryzen 5 1600X, 16 GB of RAM and a single SSD. Paper started with a 4 GB initial heap and an 8 GB maximum. This left room in the machine’s memory budget for Windows, native JVM allocations and filesystem caching. The maximum heap is not a cap on the Java process.

Example launch from the server working directory, with a placeholder filename:

```bat
java -Xms4G -Xmx8G -XX:+UseG1GC -jar paper.jar --nogui
```

The recorded build ran on Temurin 25.0.5.1+2. Survival was set to hard, with PvP enabled, a view distance of 10 chunks and simulation distance of 5. Online authentication and whitelist enforcement were enabled. I left remote console and query services disabled. The game remained active when empty so background work could continue.

## Deployment sequence

1. Start Paper in a clean directory, review the license and configure the server. Use a test world to validate the terrain packs before committing to a seed.
2. Place the world-generation packs under the world’s datapack folder. Check startup for function and registry failures, then compare the enabled list with the expected inventory. Inspect all dimensions in game.
3. Add structure and gameplay packs before bulk generation. Existing terrain can predate a pack and lack its structures. Keep a record of the exact versions alongside backups.
4. Pilot generation, check disk headroom and run one dimension at a time. Take an offline backup before introducing the economy and gameplay layers.
5. Bring up permissions and economy providers first. Test shops, graves, the resource-pack stack and AI with a normal account. An operator account can mask missing permissions.
6. Render the map, review which player information is visible and test connectivity from outside the home network. Keep the game and web checks independent.

## World generation

| Dimension | Terrain pack | Square radius | Approximate side length |
|---|---|---:|---:|
| Overworld | Terralith 3.0.0+26.4 | 4,000 blocks | 8,000 blocks |
| Nether | Incendium 6.0.0+26.4 | 1,500 blocks | 3,000 blocks |
| End | Nullscape 2.0.1+26.4 | 2,000 blocks | 4,000 blocks |

All squares were centered on the origin. The selected area controls generation work. No gameplay border was imposed. Exact chunk counts depend on how the selection intersects chunk edges.

Before the Fog integration the server reported 14 enabled packs including vanilla and Paper. The nine additional file packs alongside the terrain set were:

| Pack | Recorded version | Purpose |
|---|---|---|
| Dungeons and Taverns | 6.2.0 | Exploration and structures |
| Structory | 1.3.18+26.4 | Landmarks and ruins |
| Structory Towers | 1.0.20+26.4 | Towers |
| Wither’s Wrath | 1.17.2 | Wither encounter changes |
| True Ending | 1.1.4d for 26.4.1 | Dragon encounter changes |
| MouseSlam TrueEnding Fix | 1.0 | Local function override loaded after True Ending |
| Advancements+ | 1.7.4 | Additional progression goals |
| Alex’s Mob Heads | 1.0.3 | Collectible drops |
| Death Coordinates | 1.0 for MC26.x | Death location assistance |
| From The Fog | 1.11.4 for 26.4 | Herobrine encounters (later addition) |
| MouseSlam Fog Guard | Local override | Keeps the existing block modification gamerule (later addition) |

The final inventory reported 16 enabled packs. See [From The Fog integration](from-the-fog.md) for the exact integration and checks.

The version labels identify the files in this deployment. Startup success alone cannot establish that every structure, reward or boss phase works correctly.

## Plugin inventory

| Component | Version | Role and integration |
|---|---|---|
| LuckPerms | 5.5.95 | Group inheritance, prefixes and H2 storage |
| VaultUnlocked | 2.21.1 | Registered as Vault, connecting permissions and economy providers |
| EssentialsX | 2.22.1 | Homes, teleport requests, random travel, payments and balances |
| QuickShop-Hikari | 6.3.0.6 | Player shops using the economy bridge |
| GSit | 3.9.0 | Seating and poses |
| AxGraves | 1.34.0 | Inventory recovery at death sites |
| AuraSkills | 2.4.2 | Skills, XP and combat modifiers |
| TAB | 6.3.0 | Rank prefixes, player counts, TPS and ping |
| Chunky | 1.5.123 | Pregeneration |
| ChunkyBorder | 1.2.89 | Loaded during setup with no saved borders |
| BlueMap | 5.31 | Three web maps and a background renderer |
| MouseSlamResourcePacks | 1.1 | Six ordered client packs, optional at recorded startup |
| MouseSlamAI | 1.0 | Assistance, NPC interaction and diagnostics |

Paper supplied spark. I used EssentialsX for random travel and a separate backup worker instead of adding overlapping plugins.

## Gameplay tradeoffs

The saved member preset allows three homes, a five-second teleport delay and a one-minute general cooldown. Random travel targets the Overworld within 3,700 blocks of center, with a 30-minute cooldown. This keeps most new arrivals inside the pregenerated area while allowing exploration beyond it.

A new economy account starts with 100 units. Shops cost 10 to open, with a default limit of 20 and a 2% tax on the recipient. A 50-unit sale should credit 49 to a non-exempt seller. I used the buyer’s balance, seller’s balance and inventory delta as the three checks for a trade.

Graves preserve a route back to lost gear. The preset restricts access to the owner with a staff exception, keeps half the XP and drops remaining items after an hour. Death Coordinates supplies the location. A separate teleport-on-death permission would undermine that recovery loop.

AuraSkills reduces fighting and archery progression from spawners to one quarter of the normal rate. Dungeon spawners are affected too. That is a balance decision worth revisiting after real gameplay.

## December 27 deployment follow-up

[Sentinel deployment, current AI/AFK configuration and remaining compatibility checks](deployment-2026-12-27.md).
The newer selected configuration values in this follow-up supersede earlier
deployment observations, not the conservative defaults in the source repository.
