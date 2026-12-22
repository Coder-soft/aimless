# Aimless

<p>
  <img alt="Requires Fabric API" height="56" src="https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/requires/fabric-api_64h.png">
  <img alt="Fabric" height="56" src="https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/supported/fabric_vector.svg">
  <img alt="Forge" height="56" src="https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/unsupported/forge_64h.png">
</p>

Client-side Fabric mod. Press **V** to toggle aim assist that smoothly tracks a valid nearby target.

## Features

- Smooth incremental aim instead of a per-interval snap.
- Separate acquisition delay (`reactionTicks`) and per-tick correction.
- Eye, hitbox-center, or body-fraction aim points.
- Target-relative horizontal/forward offsets, rotated with the target's facing.
- Configurable range, smoothing, maximum turn speed, FOV, and optional jitter.
- Optional line-of-sight raycast, sticky target lock, and switch hysteresis.
- Optional velocity lead prediction with a clamped displacement.
- Player verification with hard structural checks and configurable soft scoring.
- Players, hostile mobs, and neutral mobs can be toggled independently.
- Player exceptions by name.
- Cloth Config screen and Mod Menu integration.

## Aiming

Once enabled, the mod selects a target within **Aim Range** (default 4 blocks). A newly acquired target waits **Reaction Ticks** (default 6, ~300 ms at 20 TPS). After that, rotation is corrected every tick:

- `Smoothing` controls how much of the remaining angle is applied each tick.
- `Max Turn Speed` caps degrees per tick.
- `Line of Sight` prevents locking through walls.
- `Sticky Target` keeps the current target until it becomes invalid or a much better candidate appears.
- `Targeting FOV` rejects targets outside your horizontal view cone.

Aim points:

- **Eyes** uses the target's real eye position (pose-aware).
- **Hitbox Center** uses the middle of the bounding box.
- **Body Fraction** uses the Body Height slider (`0%` feet, `90%` eye level, `100%` head top).

X/Z offsets are target-relative: right/left and forward/backward, rotated by the target's yaw, and clamped to ±2 blocks.

## Target detection

Player targeting runs deterministic structural checks first:

- valid, alive, non-removed, same dimension, not spectator, not yourself
- a matching `PlayerListEntry` entry with matching UUID and profile name
- invisible-to-you entities skipped when configured
- range, FOV, and optional line-of-sight checks

Then detection mode controls the heuristic layer:

- **OFF** — structural checks only.
- **BALANCED** (default) — weak signals score points and only reject when they combine. Ping, empty profile properties, entity age, and remote kinematics are not hard gates.
- **STRICT** — rejects any suspicious signal. Useful on controlled online servers; may reject unusual offline/proxy setups.

Signals include tab-list membership, skin textures (online-mode only), username shape, NPC-style name markers, invisibility without an invisibility effect, first-seen grace, and optional kinematic scoring. Ping `0`, empty properties, and `RemotePlayer` motion are deliberately treated as unreliable rather than proof of a bot.

Mobs use the same alive/dimension/visibility/range/LOS pipeline; only the hostile/neutral classification differs.

## Commands

| Command | Description |
| --- | --- |
| `/aimless` or `/aimless status` | Show aiming state, reaction ticks, range, detection mode, and target |
| `/aimless toggle` / `on` / `off` | Control aiming |
| `/aimless reaction <ticks>` or `/aimless <ticks>` | Set acquisition delay (1–100) |
| `/aimless config` | Open the configuration screen |
| `/aimless exception add <player>` | Never target that player |
| `/aimless exception remove <player>` | Remove an exception |
| `/aimless exception list` | List exceptions |
| `/aimless exception clear` | Clear all exceptions |
| `/aimless reload` | Reload `config/aimless.json` |
| `/aimless reset` | Restore every setting to its default |
| `/aimless help` | Show command help |

Settings persist in `config/aimless.json`. The reaction delay does **not** reset when you rejoin.

## Install

1. [Fabric Loader](https://fabricmc.net/use/) for Minecraft 1.21.11
2. [Fabric API](https://modrinth.com/mod/fabric-api)
3. [Cloth Config](https://modrinth.com/mod/cloth-config) — required for the configuration screen
4. Optional: [Mod Menu](https://modrinth.com/mod/modmenu) to open the config from the mod list
5. Put the Aimless jar in `mods/`

## Build

```bash
./gradlew build
# JAR in build/libs/
```

Requires Java 21.

## Notes

This is a client-side mod. It changes your local rotation only; no server-side installation is required. It does not bypass server anti-cheat rules, and server-side movement/rotation checks still apply. Use it only where allowed.

MIT
