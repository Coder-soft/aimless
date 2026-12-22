# Aimless Architecture

Aimless is a client-only Fabric mod for Minecraft 1.21.11 using Yarn mappings, Java 21, and Loom's split client/common source sets.

## Source layout

| File | Responsibility |
| --- | --- |
| `AimlessClient` | Keybind, commands, per-tick controller, rotation application |
| `AimlessConfig` | Persistent settings, sanitization, atomic save, migration |
| `AimlessConfigScreen` | Cloth Config UI built from a draft copy |
| `TargetSelector` | Sticky target selection, range/FOV/LOS checks, aim-point and lead math |
| `PlayerEntityVerifier` | Hard gates and configurable player soft scoring |

## Tick flow

```
END_CLIENT_TICK
  ├─ level changed? reset aiming + verifier session
  ├─ PlayerEntityVerifier.beginTick()
  ├─ drain key clicks -> toggle aiming
  ├─ not aiming? return
  ├─ screen/overlay/death/spectator? suspend and clear target
  └─ tickAim()
       ├─ TargetSelector.select()
       │    ├─ revalidate current target
       │    └─ bounded AABB scan when needed
       ├─ newly acquired target? wait reactionTicks
       └─ applyAim() every tick after acquisition
```

## Aiming model

`reactionTicks` is an acquisition delay, not a correction cooldown. Once a target is locked, corrections happen every client tick.

`applyAim` computes the desired yaw/pitch from the player's eye to the configured aim point, optionally adds clamped velocity lead, then moves toward the angle with:

- `smoothing` — fraction of the remaining angle per tick
- `maxTurnSpeed` — hard degrees-per-tick cap
- `humanization` — optional random jitter
- `MathHelper.wrapDegrees` — shortest-path yaw interpolation across ±180°

Rotation is applied at `END_CLIENT_TICK`. Vanilla's `sendChanges()` runs earlier in `Minecraft.tick()`, so the server receives the new rotation on the next tick. This keeps vanilla camera interpolation (`yRotO`/`xRotO`) smooth instead of producing a hard visual snap.

## Aim-point math

All aim points are eye-space points on the target:

- `EYES`: `target.getEyePos()`
- `HITBOX_CENTER`: `target.getBoundingBox().getCenter()`
- `BODY_FRACTION`: bounding-box `minY + bodyHeight * height`

Offsets use the target's yaw:

```
forward = (-sin(yaw),  cos(yaw))
right   = (-cos(yaw), -sin(yaw))
point  += right * offsetX + forward * offsetZ
```

This makes the UI's "right/left" and "forward/backward" labels correct in every world orientation.

## Selection model

Candidates come from a bounded AABB query, not a full `entitiesForRendering()` scan. A candidate must:

- be a living, alive, non-removed entity in the same level
- not be the local player or a spectator
- match the enabled player/hostile/neutral category
- pass the player verifier (players only) and exception list
- be within `aimRange` from the eye to the final aim point
- be inside the configured horizontal FOV
- have line of sight when enabled

Sticky mode keeps the current target and rescan the bounded box periodically. A new target must beat the current score by `switchHysteresis` before the mod switches.

## Config lifecycle

- `AimlessConfig.CONFIG` is loaded once at class initialization.
- `readFromDisk()` catches parse/runtime failures, quarantines the bad file as `aimless.json.corrupt`, and falls back to defaults.
- `migrate()` upgrades v1 configs: old world-axis offsets are reset because v2 offsets are target-relative.
- `sanitize()` clamps every numeric field, normalizes exceptions with `Locale.ROOT`, and replaces null collections.
- Setters never write to disk.
- `save()` writes `aimless.json.tmp`, then atomically moves it over `aimless.json`.
- The config screen edits a draft copy; Cancel discards, Save copies once and writes once.

## Compatibility notes

- `PlayerListEntry` latency is often `0` initially on LAN/localhost/new joins and is server-controlled, so it is not a hard detection gate.
- Offline-mode, Geyser/Floodgate, and proxy players can have empty `GameProfile.properties()`.
- `RemotePlayer` does not simulate gravity; `velocity`, `onGround`, and remote abilities are not reliable kinematic evidence.
- `PlayerListEntry.getGameMode()` and `PlayerEntity.isSpectator()` are checked before targeting.
- Exceptions are player-name based. Mobs are classified by `Monster`/`Angerable`, not by name.
