# MouseSlamAI 1.0

AI-assisted Paper plugin targeting Java 25 and Paper 26.4.1 build 90. [Design and request sequence](../docs/engineering.md) · [Project](../README.md)

## Build and install

1. From this directory run bash build.sh or ./Build.ps1 with a JDK 25 toolchain. The scripts check dependency hashes and run SmokeTest before packaging. Tests use local fixtures without an API key.
2. Copy only target/MouseSlamAI-1.0.jar into the test server's plugins directory while stopped. Start once to create the defaults and stop before editing.
3. Review Policy.java against your provider's current model access and pricing. The identifiers and rates reproduce the original deployment. Unknown priced models are rejected. Update the pricing tests alongside any code change.
4. Use a distinct state directory for every test instance. Replace the installed guide.txt with server rules that can be shared with players. Supply MOUSESLAM_OPENAI_API_KEY through the server account environment. Never put credentials in YAML or a commit.
5. The example starts paused with moderation disabled. Set enabled to true only after review. Restart Paper. Check AI availability with `aiadmin usage` in the console. A missing key disables outbound calls.

## Player and staff checks

| Workflow | Commands |
|---|---|
| Read and opt in | /ai privacy → /ai consent on → /ai consent confirm |
| Private question | /ai How do I use a compass? |
| Server guide | /guide How do I set a home? |
| Staff creates a villager in game | /npc create archivist A friendly librarian who remembers local history. |
| Nearby conversation | /npc list → /npc talk archivist What do you remember? |
| Delete local memory or revoke | /ai forget or /ai consent off |
| Staff diagnostics | /aiadmin usage, /aiadmin health, /aiadmin logs |
| Pause new requests | /aiadmin toggle off until restart |

LuckPerms member nodes are mouseslamai.chat, mouseslamai.guide and mouseslamai.npc. Reserve mouseslamai.npc.manage, mouseslamai.admin and mouseslamai.moderation.review for trusted staff. Verify permissions with a non-operator.

## Data handling and failure behavior

RateGate limits overlapping demand. Store persists consent, usage reservations and up to four exchanges per player and NPC, expiring after seven days. The ledger and memory are local plaintext. Protect them separately from the world. The local monthly limit is an estimate. Provider charges are authoritative.

The public-chat moderator has separate opt-in and staff alerts, with no automatic penalties. Leave the feature off unless players understand the external processing. Use /ai moderation off to revoke personal consent. Logs and third-party plugins may retain commands. Test revocation and cross-player memory isolation before opening access.
