<div align="center">

# SouhiPNX

**PowerNukkitX backend for Souhi player actions, permissions, world transitions and state synchronization.**

SouhiPNX receives validated actions from the Souhi Bedrock proxy, dispatches them through PNX's native player handlers, and synchronizes authoritative backend state back to the proxy.

[![CI](https://github.com/souhiac/souhi-pnx/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/souhiac/souhi-pnx/actions/workflows/build.yml)
[![Release](https://img.shields.io/github/v/release/souhiac/souhi-pnx?display_name=tag&color=7c5cff)](https://github.com/souhiac/souhi-pnx/releases)
[![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![PowerNukkitX](https://img.shields.io/badge/PowerNukkitX-3.0.6-31a8ff)](https://github.com/PowerNukkitX/PowerNukkitX/releases/tag/3.0.6)

<br>

</div>

## Compatibility

- PowerNukkitX 3.0.6, source commit [`c57499365737654eca32df008751ef6bca5af142`](https://github.com/PowerNukkitX/PowerNukkitX/tree/c57499365737654eca32df008751ef6bca5af142)
- Minecraft Bedrock 1.26.60, protocol 2225
- Java 21
- Souhi proxy and SouhiPM packet IDs `0x1F8`–`0x1FF`

The repository's `transport-pnx` dependency resolves to the same PNX 3.0.6 source commit. The plugin extends each player's negotiated native `BedrockCodec`; it does not create a second network pool. The IDs are absent from the base codec in the pinned PNX build and fit its packet header.

## Architecture

- `PacketCodecRegistry` registers all eight shared packet serializers with the native Cloudburst codec.
- `protocol/` keeps each shared packet in its own class; `protocol/action/` gives each action payload its own type and codec.
- `PacketCodecInstaller` extends the negotiated player codec during `PlayerLoginEvent`, before PNX sends `StartGame`, and preserves that connection's existing codec helper and registries.
- `InternalPacketHandler` is the single ingress dispatcher for Souhi packets decoded through PNX's `PacketReceiveEvent`.
- `BackendSession` owns per-player permission attachments, action sequence, transition barrier and snapshot state.
- `ActionProcessor` checks slot selection with PNX's `equipItem` and tracks native transactions through packet events. A processed transaction means PNX dispatched it. Gameplay plugins may still cancel its effect.
- `ResyncProcessor` refreshes abilities, adventure settings and position on explicit state requests, including when the player is stationary. Block updates include both layers.
- `WorldTransitionManager` announces actual level changes and waits for the matching ready packet. It refreshes player state before confirming. The backend closes a stalled session after 20 seconds, allowing the proxy its 15-second deadline.
- Operators and players with `souhi.admin` receive the declared Souhi command permissions, subject to explicit denials. No proxy-wide wildcard is granted.

Item stacks come from PNX. Item-use transactions retain finite interaction coordinates and placement predictions. PNX 3.0.6 and 3.0.8 read the main hand in their native transaction handler regardless of the hand flag. Offhand block placement uses the level placement API directly. Elytra boosts use the offhand rocket and the PNX interaction event. Other unsupported offhand actions are rejected without substituting the main hand.

## Protocol

All integer and vector fields use the existing Souhi binary encoding. `Teleport` has no UUID. `PositionAck` contains only the transition ID and position. `Action` uses the shared action discriminants, fields and hand byte. Resync payloads are bounded to 16 blocks and 4 chunks; action result batches are bounded to 128 entries.

| ID | Direction | Packet | Purpose |
| --- | --- | --- | --- |
| `0x1F8` | Both | Permissions | Publish effective Souhi command permissions to the proxy and receive proxy-managed attachments |
| `0x1F9` | Proxy → PNX | Teleport | Apply an anticheat position correction through PNX teleport handling |
| `0x1FA` | Proxy → PNX | Action | Submit a validated action through native PNX packet handlers |
| `0x1FB` | PNX → Proxy | Change world | Publish the PNX level, position and transition ID |
| `0x1FC` | Both | World ready | Acknowledge the transition barrier |
| `0x1FD` | PNX → Proxy | Position snapshot | Report accepted PNX position without ground-state or input-tick claims |
| `0x1FE` | Proxy → PNX | Resync | Request bounded inventory, attributes, player state, blocks or chunks |
| `0x1FF` | PNX → Proxy | Action results | Return ordered action statuses |

## Installation

1. Build `souhi-pnx.jar` with the commands below.
2. Copy `build/libs/souhi-pnx.jar` to the PNX server's `plugins/` directory.
3. Install and configure Souhi's `transport-pnx` backend and proxy so client sessions reach this PNX server.
4. Restart PNX. The plugin targets the pinned PNX API and should be upgraded alongside the server.

## Build and checks

Use JDK 21 and the included Gradle wrapper:

```powershell
.\gradlew.bat spotlessApply
.\gradlew.bat test
.\gradlew.bat check
.\gradlew.bat jar
```

The distributable is `build/libs/souhi-pnx.jar`. The formatter uses the four-space AOSP Java style; the PNX 3.0.6 source repository itself uses four-space Java indentation and does not configure a formatter plugin.

## Known limits

- PNX's native inventory handlers do not expose an action-completion callback. Results indicate whether the action was accepted into the normal PNX processing path (`PROCESSED`) or rejected before submission; they do not claim that a cancellable gameplay event applied an effect.
- PNX reports accepted player positions only. The protocol has no `inputTick` or `onGround` field in `PositionAck`; no synthetic ground-state assertion is sent.
- Virtual containers are not managed by a parallel inventory system. Plugins can use PNX's ordinary `Player.addWindow(FakeInventory)` and `ItemStackRequestHandler` flow; this plugin does not add a virtual container implementation of its own.
- Live proxy/backend ordering, transition timeout recovery and interaction behavior still need an in-game integration run against the pinned server and proxy versions.

## License

SouhiPNX is licensed under GPL-3.0-or-later. See [LICENSE](LICENSE).

## Code layout

```text
src/main/java/dev/souhi/pnx/
├── protocol/       One class per internal packet, with its serializer
│   └── action/     Typed action payloads and their codecs
├── handler/        Packet dispatch and PNX backend processing
└── session/        Per-player permissions, action ordering, and transition state
```
