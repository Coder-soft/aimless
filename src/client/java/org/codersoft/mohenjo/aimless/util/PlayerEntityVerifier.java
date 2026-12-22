package org.codersoft.mohenjo.aimless.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import org.codersoft.mohenjo.aimless.client.AimlessConfig;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Client-side player verification.
 *
 * <p>The old verifier treated ping, profile properties, entity age and remote
 * kinematics as absolute proof of a bot. All four are either legitimately empty
 * for real players (LAN/offline/proxy joins) or impossible to observe reliably
 * for a {@code RemotePlayer}. This version keeps deterministic structural gates
 * hard, then scores the remaining signals according to a configurable mode.</p>
 */
public final class PlayerEntityVerifier {

    private static final Pattern MODERN_USERNAME = Pattern.compile("^[a-zA-Z0-9_]{3,16}$");
    private static final int MAX_CACHE_ENTRIES = 512;

    private static final Map<UUID, IdentityCache> IDENTITY_CACHE = new HashMap<>();
    private static final Map<UUID, Integer> FIRST_SEEN = new HashMap<>();
    private static final int MAX_FIRST_SEEN_ENTRIES = 1024;

    private static ClientLevel trackedLevel;
    private static Set<UUID> listedPlayerIds = Set.of();
    private static int sessionTick;

    private PlayerEntityVerifier() {
    }

    /** Called once per client tick before target selection. */
    public static void beginTick() {
        Minecraft client = Minecraft.getInstance();
        ClientLevel level = client.level;
        if (level != trackedLevel) {
            resetSession();
            trackedLevel = level;
        }
        sessionTick++;

        ClientPacketListener connection = client.getConnection();
        if (connection == null) {
            listedPlayerIds = Set.of();
        } else {
            Set<UUID> listed = new HashSet<>();
            for (PlayerInfo info : connection.getListedOnlinePlayers()) {
                listed.add(info.getProfile().id());
            }
            listedPlayerIds = listed;
        }
    }

    /** Clears per-session caches. Safe to call on disconnect or dimension changes. */
    public static void resetSession() {
        IDENTITY_CACHE.clear();
        FIRST_SEEN.clear();
        listedPlayerIds = Set.of();
        sessionTick = 0;
    }

    public static boolean isLegitimateHumanPlayer(Player target, AimlessConfig config) {
        if (target == null || config == null) {
            return false;
        }

        Minecraft client = Minecraft.getInstance();
        LocalPlayer local = client.player;
        ClientLevel level = client.level;
        ClientPacketListener connection = client.getConnection();

        if (local == null || level == null || connection == null || target == local) {
            return false;
        }

        // Deterministic structural gates. These are never configurable because
        // aiming at a removed/spectator/other-world entity is always wrong.
        if (target.isRemoved() || !target.isAlive() || target.isSpectator()
                || target.level() != level || target.isDeadOrDying()) {
            return false;
        }

        if (config.isSkipInvisible() && target.isInvisibleTo(local)) {
            return false;
        }

        PlayerInfo info = connection.getPlayerInfo(target.getUUID());
        if (info == null) {
            return false;
        }

        String profileName = target.getGameProfile().name();
        if (profileName == null || profileName.isEmpty()) {
            return false;
        }

        // Defensive profile/entity consistency check. Vanilla normally guarantees
        // this, but NPC plugins have been known to send mismatched entries.
        if (!info.getProfile().id().equals(target.getUUID())
                || info.getProfile().name() == null
                || !info.getProfile().name().equalsIgnoreCase(profileName)) {
            return false;
        }

        GameType gameMode = info.getGameMode();
        if (gameMode == GameType.SPECTATOR) {
            return false;
        }

        if (config.getDetectionMode() == AimlessConfig.DetectionMode.OFF) {
            return true;
        }

        IdentityCache identity = identity(target, info, profileName);
        boolean listed = listedPlayerIds.contains(target.getUUID());
        boolean onlineMode = connection.getConnection().isEncrypted();
        boolean invisibleWithoutEffect = target.isInvisible()
                && !target.hasEffect(MobEffects.INVISIBILITY);
        boolean freshNearby = isFreshNearby(target, local, config.getFirstSeenGraceTicks());
        boolean kinematicAnomaly = config.isUseKinematicScore() && hasKinematicAnomaly(target);

        if (config.getDetectionMode() == AimlessConfig.DetectionMode.STRICT) {
            if (config.isRequireTabListed() && !listed) {
                return false;
            }
            if (config.isRequireTextures() && onlineMode && !identity.hasTextures()) {
                return false;
            }
            if (!identity.validName() || identity.npcMarker()) {
                return false;
            }
            if (invisibleWithoutEffect || freshNearby || kinematicAnomaly) {
                return false;
            }
            return true;
        }

        // BALANCED: a single weak signal must not reject a real player. Only a
        // combination of independent NPC-ish signals crosses the threshold.
        int score = 0;
        if (!listed) {
            score += 2;
        }
        if (onlineMode && !identity.hasTextures()) {
            score += 1;
        }
        if (!identity.validName()) {
            score += 1;
        }
        if (identity.npcMarker()) {
            // Deliberately 2: an NPC-ish name is suspicious but a real player
            // can legally be called "npc123", so it must combine with another
            // independent signal to reach the rejection threshold (3).
            score += 2;
        }
        if (invisibleWithoutEffect) {
            score += 2;
        }
        if (freshNearby) {
            score += 1;
        }
        if (kinematicAnomaly) {
            score += 1;
        }

        return score < 3;
    }

    private static IdentityCache identity(Player target, PlayerInfo info, String profileName) {
        IdentityCache cached = IDENTITY_CACHE.get(target.getUUID());
        if (cached != null && cached.info() == info) {
            return cached;
        }

        if (IDENTITY_CACHE.size() > MAX_CACHE_ENTRIES) {
            IDENTITY_CACHE.clear();
        }

        String customName = "";
        Component custom = target.getCustomName();
        if (custom != null) {
            customName = custom.getString();
        }

        String lower = profileName.toLowerCase(Locale.ROOT);
        String lowerCustom = customName.toLowerCase(Locale.ROOT);
        boolean validName = MODERN_USERNAME.matcher(profileName).matches();
        boolean npcMarker = lower.startsWith("cit-")
                || lowerCustom.startsWith("cit-")
                || lower.contains("npc")
                || lowerCustom.contains("npc")
                || lower.equals("dummy")
                || lowerCustom.equals("dummy");
        // The tab-list profile is authoritative; the entity profile can be a
        // stripped copy on some servers and proxies.
        boolean hasTextures = info.getProfile().properties().containsKey("textures")
                || target.getGameProfile().properties().containsKey("textures");

        IdentityCache created = new IdentityCache(info, validName, npcMarker, hasTextures);
        IDENTITY_CACHE.put(target.getUUID(), created);
        return created;
    }

    private static boolean isFreshNearby(Player target, LocalPlayer local, int graceTicks) {
        if (graceTicks <= 0) {
            return false;
        }
        if (FIRST_SEEN.size() > MAX_FIRST_SEEN_ENTRIES) {
            FIRST_SEEN.clear();
        }
        int firstSeen = FIRST_SEEN.computeIfAbsent(target.getUUID(), uuid -> sessionTick);
        int age = sessionTick - firstSeen;
        if (age >= graceTicks) {
            return false;
        }
        // Only a soft signal while the player is close; a player entering render
        // distance at 30 blocks is not suspicious at all.
        return target.distanceToSqr(local) <= 36.0;
    }

    private static boolean hasKinematicAnomaly(Player target) {
        if (target.onGround() || target.isFallFlying() || target.isPassenger()
                || target.isInWater() || target.isInLava() || target.isSwimming()
                || target.isSpectator() || target.isNoGravity() || target.getAbilities().flying) {
            return false;
        }
        double dy = target.getDeltaMovement().y;
        double horizontal = target.getDeltaMovement().horizontalDistance();
        return Math.abs(dy) < 1.0E-4 && horizontal > 0.01;
    }

    private record IdentityCache(PlayerInfo info, boolean validName, boolean npcMarker, boolean hasTextures) {
    }
}
