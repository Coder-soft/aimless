# Player Detection

This document describes the detection actually implemented by `PlayerEntityVerifier`. It is a **targeting filter**, not a render-isolation or anti-cheat system. There are no render mixins in Aimless.

## Goals

- Do not reject legitimate players on LAN, offline-mode, Geyser/Floodgate, proxy, or tab-hiding servers.
- Do not treat client-visible, server-controlled data as proof that an entity is a bot.
- Still filter obvious NPC/plugin entities and defensive fake players when independent signals combine.
- Keep the hot path cheap: bounded scans, squared distances, cached identity work.

## Hard gates (always enforced)

These run before any configurable heuristic:

- non-null, not self
- `!isRemoved()`, `isAlive()`, `!isDead()`
- `!isSpectator()`
- same `Level`/dimension as the local player
- invisible-to-you entities skipped when `skipInvisible` is on
- a matching `PlayerListEntry` entry exists
- `PlayerListEntry.profile.id()` matches the entity UUID
- `PlayerListEntry.profile.name()` matches the entity profile name (case-insensitive)
- `PlayerListEntry.getGameMode() != SPECTATOR`

Range, FOV, and line of sight are enforced by `TargetSelector`, not by the verifier, so players and mobs share the same spatial pipeline.

## Why the old hard gates were removed

| Old gate | Problem |
| --- | --- |
| `ping <= 0` | Latency starts at 0 and is updated only after keepalives; LAN/localhost/new joins are legitimately 0. Servers can spoof it. |
| empty `GameProfile.properties()` | Offline, Geyser/Floodgate, and some proxy players have no textures. NPC plugins can spoof properties. |
| `tickCount < 20` | Client entity age resets when a real player enters tracking range. |
| `deltaMovement.y == 0` while airborne | `RemotePlayer` has no client physics; position updates do not integrate velocity, and remote abilities are not synced. |
| `activeEffects.isEmpty()` for invisible players | Any unrelated potion effect bypasses it, and team/vanish invisibility has no effect entry. |

## Detection modes

`AimlessConfig.DetectionMode` controls the soft layer.

### OFF

Only the hard gates and spatial checks run. Best for unusual servers or when the player wants zero heuristic rejection.

### BALANCED (default)

Independent weak signals add points. A single weak signal must not reject a player; three or more points reject.

| Signal | Points | Notes |
| --- | --- | --- |
| absent from `getPlayerList()` | 2 | Strong NPC signal, but tab-hiding servers can hide real players |
| missing `textures` property | 1 | Only counted on `getConnection().isEncrypted()` connections |
| username fails `^[a-zA-Z0-9_]{3,16}$` | 1 | Offline/crossplay names can legally differ |
| NPC-style marker (`CIT-`, `npc`, `dummy`) | 2 | Profile name or custom name, `Locale.ROOT`; combines with other signals |
| invisible without `StatusEffects.INVISIBILITY` | 2 | Uses the entity flag, not "has any effect" |
| first seen nearby within grace ticks | 1 | Per-UUID first-seen tracking, not `tickCount` |
| kinematic anomaly | 1 | Only when `useKinematicScore` is enabled |

Reject threshold: score `>= 3`. No single weak signal reaches it, so a listed player with a valid name and textures is never rejected by one heuristic.

### STRICT

Intended for controlled online servers:

- optional `requireTabListed` hard-requires tab-list membership
- optional `requireTextures` hard-requires a textures property on online-mode connections
- invalid usernames and NPC markers reject immediately
- invisible-without-effect, first-seen-nearby, and optional kinematic anomalies reject immediately

Strict can reject real players on servers that hide tab entries, use non-Mojang names, or strip profiles. That trade-off is explicit.

## Tab-list semantics

`ClientPlayNetworkHandler.getPlayerListEntry(UUID)` searches `playerInfoMap`, which includes entries with `listed=false`. Real tab membership is `getPlayerList()`.

`getPlayerListEntry(UUID) == null` is nearly dead code for vanilla `RemotePlayer`: the client refuses to spawn a player entity without a `PlayerListEntry`. NPC plugins normally send a fake entry, so the useful signal is whether that entry is listed and whether the profile looks real.

## Invisibility

- `skipInvisible` uses `target.isInvisibleTo(localPlayer)`, which accounts for team visibility and viewer state.
- A detected invisible flag without `StatusEffects.INVISIBILITY` is a soft signal, not proof.
- Spectators are always rejected.

## Caching and performance

- `IDENTITY_CACHE` stores static profile data per UUID, invalidated when the `PlayerListEntry` object changes.
- `listedPlayerIds` is rebuilt once per tick.
- `FIRST_SEEN` tracks per-UUID first-seen ticks and is cleared on disconnect/dimension change.
- Target selection performs a bounded `level.getOtherEntities(...)` query around the player.
- Squared distances are used throughout; exceptions use an O(1) lowercase set.

## Offline / proxy compatibility

- Empty properties, `0` ping, and non-Mojang names are never hard gates in BALANCED.
- `requireTextures` is ignored when the connection is not online-mode.
- `requireTabListed` is off by default.
- `DetectionMode.OFF` disables all soft heuristics.

## Limitations

- A server can send a fully valid profile, listed entry, latency, and textures for an NPC. No client-side filter can distinguish that from a real player with certainty.
- Detection is not a substitute for server-side anti-cheat.
- Aimless does not hide entities, cancel rendering, or manipulate packets.
