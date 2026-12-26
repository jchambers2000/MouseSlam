# MouseSlamResourcePacks 1.1

A small AI-assisted Java plugin for Paper 26.4.1 build 90 and JDK 25. It sends exactly six named resource packs through the public Adventure/Paper API after a configurable join delay, logs each client's response by pack UUID, and optionally requires acceptance. It neither hosts packs nor uses NMS. The compatibility overlay must be last (highest priority).

## Build

Run `bash build.sh` (Linux) or `.\Build.ps1` (Windows PowerShell) with JDK 25 on PATH. Dependencies are pinned by SHA-256 in `dependencies.tsv`. Both scripts compile the actual v1.1 Java sources, run the settings smoke test, and package a source-built JAR in `target/`. The public layout is flat to match v1.0; the test supplies a dummy overlay URL and hash in memory. Neither test downloads resource packs. No third-party JARs are included in Git.

## Install

1. Stop Paper cleanly and back up the server and old configuration. Remove the v1.0 JAR from the active plugin directory.
2. Install the new JAR. Copy the six-entry example configuration into the generated plugin folder, replacing the old five-entry configuration.
3. Review publisher URLs and compare actual downloaded archives with the configured SHA-1. Supply your own authorized compatibility ZIP URL and digest. The public example deliberately defaults to disabled and optional. Set `enabled: true` only after configuring it; existing configuration is not overwritten automatically.
4. Restart and check the six-pack readiness message. Use one sender only; the request replaces the old server pack stack. Join with a clean Java client and inspect the six individual status events.

See [From The Fog integration](../docs/from-the-fog.md) for the sixth pack, server-only guard, command conflicts and test record.

## Evidence and limitations

The deployed 1.1 archive was assembled from the Java 25 v1.0 listener with two count strings changed and PackSettings compiled with Java 21 against local API signature fixtures. External call descriptors were checked against the earlier Paper build; no fixtures were bundled. An offline fixture checked order, stable IDs, optional acceptance, delay, overlay priority and rejection of the old five-pack config. The operator's Windows startup log on December 25, 2026 confirms v1.1 enabled on build 90, with six packs and optional acceptance. The operator subsequently confirmed successful loads and a vanilla launcher check. That is evidence for the deployed binary, not a new compilation of this public edition. A complete Java 25 build using the pinned dependencies and the adapted public smoke test is still pending. Mandatory-mode decline/failure and each individual item/encounter effect remain unverified.

The public Java runtime source is taken from the recovered 1.1 source archive; build scripts are adapted to the repository's existing flat layout. The private overlay digest and URL are excluded; only publisher links and their expected hashes are retained. Do not redistribute the original overlay or third-party assets without permission.

## Compatibility Overlay V2

Incendium 6.0.0 contains an incorrect fallback model for ordinary gold ingots. The fallback references the netherite scrap model instead of the gold ingot model.

The [compatibility overlay generator](../docs/compatibility_overlay.py) corrects this reference while preserving custom model dispatch and existing overlay contents.

Usage:

```text
python docs/compatibility_overlay.py Incendium_RP_v6.0.0.zip MouseSlam_Compatibility_v1.0.zip MouseSlam_Compatibility_v2.0.zip
```

Host the generated archive using an authorized resource pack hosting service and configure its actual URL and SHA-1. Keep the compatibility overlay last in the resource pack stack.

Archive content validation passed on December 26, 2026. In-game gold ingot verification remains pending.

See the [Changelog](../docs/changelog.md) for additional details.
