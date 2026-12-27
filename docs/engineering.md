# Inside the custom software

[Overview](../README.md) · [Deployment](deployment.md) · [Measurements](measurements.md) · [Operations](operations.md)

## One resource-pack request, six identifiable results

The server needed custom item models and encounter assets without asking every friend to manage ZIP files. MouseSlamResourcePacks uses Paper’s public event interfaces and Adventure resource-pack requests. The join handler schedules a send after ten ticks and checks that the player is still online. Acceptance is optional.

| Priority, low to high | Client assets | Integration detail |
|---:|---|---|
| 1 | True Ending music | Separate client archive |
| 2 | Dungeons and Taverns | Same archive as the datapack, used by both sides |
| 3 | Wither’s Wrath | Client and server version labels differ |
| 4 | Incendium | Dedicated companion resource pack |
| 5 | From The Fog | Same publisher archive as the server datapack |
| 6 | MouseSlam compatibility overlay | Wins conflicts with earlier resources |

The configuration parser checks the SHA-1 format and derives a stable UUID from each pack name and digest. Changing the file and digest changes its identity. A UUID-to-name map turns client events into readable status records. The request replaces the existing server pack stack, so a second plugin sending a replacement request could displace it.

The initial v1.0 client returned five acceptances, downloads and successful loads. The v1.1 rollout added From The Fog, and the operator confirmed six successful loads and vanilla client testing. See [integration and evidence](from-the-fog.md). This isolated delivery from visual correctness. A final in-game check should equip representative items and trigger encounter effects. The game’s SHA-1 field identifies expected content. Pack origin and redistribution permission require separate review.

## MouseSlamAI request lifecycle

The plugin has three player entry points. General chat answers Minecraft questions. The guide includes a local server reference. A named villager uses a character description and limited conversation history. A staff path provides health and log analysis from aggregate counters.

```mermaid
sequenceDiagram
    participant P as Player
    participant S as Paper handler
    participant W as AI worker
    participant L as Local state
    participant A as OpenAI API
    P->>S: Ask a question
    S->>S: Check access, consent and rate limits
    S->>W: Enqueue accepted request
    W->>L: Read current consent and relevant history
    W->>L: Reserve estimated spend
    alt Reservation accepted and consent still current
        W->>A: Send bounded request
        A-->>W: Reply and usage if available
        W->>L: Reconcile known usage
        W-->>S: Deliver private result
        S-->>P: Plain text
    else Limit reached or consent changed
        W-->>S: No provider request
    end
```

### Backpressure and withdrawal

A single worker takes requests from a queue with 16 waiting slots. A per-actor pending set prevents one player from submitting overlapping requests. Cooldowns and a global per-minute gate limit traffic before the queue. The tradeoff is head-of-line blocking when one provider call is slow.

The worker checks consent again after reserving spend. A generation counter distinguishes an old request from a fresh opt-in, even when a player revokes consent and re-enables it before the old request finishes. NPC memory writes also check that the request is still current. Revocation cannot recall a request already transmitted.

### Spending control

The local ledger stores integer microdollars. For the deployment’s configured rates per million tokens, the reservation follows this approximation:

```text
input allowance = UTF-8 bytes of instructions and prompt + 2,048
estimated microdollars = round up(
    1.25 × (input allowance × input rate + maximum output tokens × output rate)
)
```

This deliberately overestimates many short English prompts. Actual token counts allow reconciliation. If a request times out with an unknown outcome, the reservation remains. The plugin does not automatically retry a provider error. The local calendar-month ceiling is USD 5 in UTC. Pricing changes, other API clients and uncertain outcomes can make it differ from the provider bill.

One early sample showed 10 requests reconciled, 3,618 input tokens, 756 output tokens and a local estimate of USD 0.0061. That is an observed sample of a particular workload, not a monthly forecast.

### Data boundaries

| Data | Handling in this build |
|---|---|
| General and guide questions | Explicit command consent, private in-game response. Other server software can still log commands. |
| NPC memory | Up to four exchanges per player and NPC, seven-day expiry and a global limit of 200 conversation keys. |
| Public chat | Separate moderation opt-in. Advisory flags only. The operator requested global disablement after testing. |
| Staff reports | Aggregate warning and error counts or performance measurements. No raw log lines are needed for those requests. |
| API credentials | Read from the server account’s environment. Never included in published configuration. |

The NPC is a tagged, stationary villager. A right-click displays instructions. Talking requires proximity within eight blocks. Model replies are displayed as text and have no path to execute game commands.

### Evidence and limits

The recorded Java 25 build targeted the Paper 26.4.1 build 90 API. The project verification record shows 27 offline smoke checks and an isolated Linux boot without an API key. Separate Windows tests exercised live questions, a remembered NPC exchange, admin reports and a moderation flag. Neither test set establishes that all races, outages or spending boundaries were exercised under load.

## Backup worker

PowerShell coordinates Volume Shadow Copy Service (VSS) and scheduling. A Java worker acquires a destination lock, walks the selected tree, calculates source hashes while writing a temporary ZIP and reads the archive back. The file count and each SHA-256 value must agree before the archive receives its final name. Rotation happens afterward. This order keeps an older verified backup available when the new write fails.

[Recovery procedure and known gaps](operations.md)

## MouseSlamSentinel 1.0: local evidence collection

Paper events and command observations feed a bounded I/O queue. The
worker writes per-category logs and a parallel alert archive, processes
queries and rotates old daily files. Staff notifications remain inside
Minecraft and the Paper console. Review cursors are local per reviewer.
See [source and evidence model](../MouseSlamSentinel/README.md) for the
distinction between command attempts, accepted events, sampled state
changes and container estimates.

[Recorded runtime verification and open checks](deployment-2026-12-27.md).
