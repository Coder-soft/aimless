# Aimless

<p>
  <img alt="Requires Fabric API" height="56" src="https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/requires/fabric-api_64h.png">
  <img alt="Fabric" height="56" src="https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/supported/fabric_vector.svg">
  <img alt="Forge" height="56" src="https://cdn.jsdelivr.net/npm/@intergrav/devins-badges@3/assets/cozy/unsupported/forge_64h.png">
</p>

Client-side Fabric mod — press **V** to toggle aim assist that snaps your view to the nearest valid target.

## How it works

Once toggled on (`/aimless` to check, `/aimless <ticks>` to set reaction delay, `/aimless config` to choose targets), the mod scans nearby targets (max 4 blocks) every *reaction ticks* (default 6, ~300ms at 20 TPS) and snaps your crosshair to the nearest valid target's body position on each tick.

**What it checks:**
- Human players you can see (name-tagged, valid UUID)
- Hostile mobs (zombies, skeletons, creepers, and other `Monster` mobs)
- Neutral mobs (wolves, endermen, iron golems, and other `Angerable` mobs)
- Target types can be toggled independently in the config screen
- Skips yourself, dead entities, excepted players, and targets outside 4-block range
- Ignores NPCs, bots, passive animals, and other non-target entities

**Client-side only** — no server-side changes needed. Your rotation is updated locally via `setYaw`/`setPitch`. The `/aimless reaction` command is a Fabric client command; it resets to 6 when you rejoin.

## Install

1. [Fabric Loader](https://fabricmc.net/use/) for your MC version
2. [Fabric API](https://modrinth.com/mod/fabric-api) in `mods/`
3. Download from [releases](https://github.com/Coder-soft/aimless/releases)

## Build

```bash
./gradlew build
# JAR in build/libs/
```

MIT