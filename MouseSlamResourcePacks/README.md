# MouseSlamResourcePacks 1.0

AI-assisted Java 25 plugin for Paper 26.4.1 build 90. [Design and pack order](../docs/engineering.md) · [Project](../README.md)

## Build and configure

1. From this directory run bash build.sh or ./Build.ps1 with JDK 25. Keep the example config unchanged for PackSettingsSmokeTest. The tests use a synthetic overlay URL and digest, with no actual asset downloads.
2. With the test server stopped, copy target/MouseSlamResourcePacks-1.0.jar into plugins. Start once to create the installed config and stop before editing it.
3. Check the original publishers' asset permissions and current URLs. Provide your own authorized compatibility overlay. The project includes no third-party archives or overlay assets. Substitute the direct HTTPS URL and SHA-1 of the exact ZIP in the installed config. On Windows use `Get-FileHash -Algorithm SHA1 -LiteralPath .\overlay.zip`.
4. Keep the five expected names. The final compatibility entry has highest priority. Set enabled to true and keep required false for optional acceptance. Avoid simultaneous resource-pack providers. Restart normally.

## Validation

PackSettings validates the five labels, location syntax, digest shape and overlay position. It derives an ID from each label and digest. The listener maps each status event back to that label. Validation does not contact the hosts or inspect ZIP contents.

Connect with no local copies. Accept the prompt and look for five SUCCESSFULLY_LOADED events. Verify representative item models and effects in game. Rejoin with downloads declined and confirm optional access. Replace one test archive and its digest together to check cache refresh. If delivery fails, compare the downloaded bytes with the configured hash before changing load order.
