# MouseSlam Changelog

## December 26, 2026

### From The Fog — Fog Guard V2

- Resolved permission errors observed when non-operator players placed torches and doors.
- Replaced problematic return commands in advancement-triggered raycasting functions with conditional execution.
- Preserved the ten-iteration raycasting limit, shrine detection and duplicate-position checks.
- Retained the original gamerule safeguard.
- No additional player permissions required.
- Updated the local patch generator.

**Validation:** Operator confirmed placement errors were resolved. All four regenerated functions match the deployed patch, ignoring line endings.

### Resource Pack Compatibility V2

- Corrected an incorrect Incendium 6.0.0 gold ingot fallback model that displayed ordinary gold ingots as netherite scrap.
- Preserved the custom Warren Crest model dispatch.
- Preserved existing stone sword, trial key and sound compatibility definitions.
- Added a reproducible compatibility overlay generator.

**Validation:** All five regenerated archive entries match the hosted overlay by content or JSON equivalence. In-game verification remains pending a server restart.

### Deployment

- Paper 26.4.1 build 90.
- MouseSlamResourcePacks remains version 1.1.
- No original datapacks removed or modified.
- No additional Java plugin changes required.
- Private production configuration and third-party archives remain excluded from Git.