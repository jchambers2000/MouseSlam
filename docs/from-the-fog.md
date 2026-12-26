# From The Fog integration | December 25, 2026

[Overview](../README.md) · [Resource-pack source](../MouseSlamResourcePacks/) · [Deployment](deployment.md)

MouseSlam added [From The Fog 1.11.4 for 26.4](https://modrinth.com/datapack/from-the-fog/version/cYef6IaH) by Lunar Eclipse Studios to the already-generated hard-survival world. Herobrine appearances, audio and other encounters are server-side datapack mechanics paired with client resources. No Fabric or other client loader is required for this integration.

## Six-pack stack (low to high)

| Rank | Resource pack | Source |
|---:|---|---|
| 1 | True Ending dragon music | Publisher companion archive |
| 2 | Dungeons and Taverns 6.2.0 | Dual-purpose datapack/resource ZIP |
| 3 | Wither's Wrath 1.3 | Companion resource ZIP |
| 4 | Incendium 6.0.0 | Dedicated resource ZIP |
| 5 | From The Fog 1.11.4 | Same publisher ZIP on server and client |
| 6 | MouseSlam compatibility overlay | Operator-hosted, not distributed here |

The [example configuration](../MouseSlamResourcePacks/config.yml) supplies publisher URLs and SHA-1 values, with a placeholder for the operator's overlay. The pack UUID derives from name and digest. A matching SHA-1 confirms file identity relative to the recorded checksum, not trust or licensing. The operator's local preflight compared the downloaded From The Fog ZIP with the reviewed local archive and reported PASS. No resource assets are included here.

## Fog Guard

Inspection of the exact upstream ZIP (SHA-1 `798dc63d31148ee2ad60f4fe87112fe059024e0e`) revealed that its reload function sets `max_block_modifications` to 999999999, globally raising the per-command block modification limit. The local guard replaces just that assignment with a comment; it preserves the rest of the reload behavior and does not change the rule back retroactively. This is a narrow configuration safeguard, not a blanket performance fix or security sandbox. A lower limit can prevent some large fill effects.

The deployed guard contains adapted upstream functions. Instead of publishing it or the original ZIP, the repository supplies [a local generator](fog_guard.py) which checks the original archive's exact SHA-1, applies the gamerule safeguard and V2 raycasting fixes and carries through its license and attribution. Requires Python 3. Run outside the server with the original publisher ZIP:

```text
python fog_guard.py From-The-Fog-Data-Resource-Pack-26.4-v1.11.4.zip MouseSlam-Fog-Guard.zip
```

With the server stopped, back up the existing world and config, then install the original and generated guard in the world datapack directory. Do not send the guard to clients. Confirm the guard appears after From The Fog in `datapack list enabled`. If it does not, correct the order in an isolated test instance before production use. Record the pre-Fog gamerule from a known-good backup, restore that recorded value if necessary, and confirm it survives restart. Do not guess the old rule. Removing the guard or disabling it can let the original reload function run; remove or regenerate the guard when updating upstream. Removing a datapack does not undo its world changes.

## EssentialsX conflict resolution

On this server, EssentialsX 2.22.1 intercepted command names used by datapack functions. The operator adjusted its existing `disabled-commands` list (merge, do not replace unrelated entries):

```yaml
disabled-commands:
  - socialspy
  - tp
  - teleport
  - return
```

The `tp`, `teleport` and `return` entries were intended to restore vanilla command routing; `socialspy` was an existing operator preference. Restart Paper after editing. For administrative tests use explicit `/minecraft:tp` where appropriate; do not grant player access to raw teleports. This does not disable home or teleport-request commands. Recheck non-OP permissions and collisions after plugin upgrades. The operator observed no error after a teleport command test following the change; not all affected function paths were exercised.

## Recorded tests

| Check | Outcome |
|---|---|
| Local Fog ZIP and downloaded copy | Operator reported checksum preflight PASS. |
| Datapack inventory | Console reported 16 enabled packs, including vanilla, Paper, From The Fog and Fog Guard; guard listed last. |
| Paper startup | Actual saved log: v1.1 enabled, ready to send 6 packs, required=false, completed in 24.484 s. Nonfatal warnings remained, including an ignored invalid datapack path and entity serialization warnings. |
| Join and stack | Operator confirmed all six loaded and compatibility overlay highest. |
| Standard vanilla Java client | Operator confirmed joining and resource-pack testing without a client mod loader. |
| Datapack mechanics | Configuration GUI worked; a Dwelling event was scheduled. Operator adjusted audio/sighting settings. Actual visible Herobrine encounter not yet confirmed. |

## Still pending

- Record and verify the original gamerule and its preservation across restart.
- Observe actual Herobrine sightings, sound frequency, shader interaction and representative custom item models. Some pack metadata warnings can coexist with successful downloads.
- Test required-mode refusal/failure behavior if it is ever enabled, and ordinary member permissions for teleport commands.
- Run a clean Java 25 source build using the public example and pinned API dependencies.
- Run isolated rollback/restore and validate post-Fog backup; stress test with the intended 10–20 players. A successful startup and vanilla join are not a full behavioral compatibility certification.

## Attribution

From The Fog is by Lunar Eclipse Studios; the reviewed upstream archive and local guard identify CC BY-NC-SA 4.0. See [the publisher release](https://modrinth.com/datapack/from-the-fog/version/cYef6IaH) and [license](https://creativecommons.org/licenses/by-nc-sa/4.0/). The local generator produces modified functions from the user's own authorized copy; the generated archive carries the original license and notice. No upstream functions, models, textures, audio, JARs, private overlay archive or production settings are committed.

## Fog Guard V2 - December 26, 2026

The local Fog Guard V2 generator verifies the original publisher archive's SHA-1, preserves the gamerule safeguard, and patches three raycasting-related functions, including one new storage helper. The workaround avoids problematic return commands in advancement-triggered execution without granting additional permissions to players.

The operator confirmed that torch and door placement errors were resolved. All four generated functions were subsequently compared against the deployed guard and matched, ignoring line-ending differences. The underlying Paper command-routing behavior has not been independently confirmed at source-code level.

See [Changelog](changelog.md) for the December 26 compatibility update.
