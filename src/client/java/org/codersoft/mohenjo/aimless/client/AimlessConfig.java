package org.codersoft.mohenjo.aimless.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Persistent configuration for Aimless.
 *
 * <p>Setters deliberately do not write to disk. Call {@link #save()} once after a
 * batch of changes (for example when the Cloth Config screen is saved).</p>
 */
public class AimlessConfig {
    public enum AimPointMode {
        EYES,
        HITBOX_CENTER,
        BODY_FRACTION
    }

    public enum DetectionMode {
        OFF,
        BALANCED,
        STRICT
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("aimless");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("aimless.json");
    private static final int CURRENT_CONFIG_VERSION = 2;

    public static final AimlessConfig CONFIG = readFromDisk();

    private int configVersion = CURRENT_CONFIG_VERSION;

    // Aiming
    private int reactionTicks = 6;
    private double smoothing = 0.35;
    private double maxTurnSpeed = 30.0;
    private double aimRange = 4.0;
    private boolean requireLineOfSight = true;
    private boolean stickyTarget = true;
    private double switchHysteresis = 0.20;
    private double maxFov = 180.0;
    private double leadTicks = 0.0;
    private double leadStrength = 0.0;
    private double humanization = 0.0;
    private AimPointMode aimPointMode = AimPointMode.EYES;
    private double bodyHeight = 0.90;
    private double offsetX = 0.0;
    private double offsetZ = 0.0;

    // Targeting
    private boolean targetPlayers = true;
    private boolean targetHostile = true;
    private boolean targetNeutral = true;
    private boolean skipInvisible = true;

    // Detection
    private DetectionMode detectionMode = DetectionMode.BALANCED;
    private boolean requireTabListed = false;
    private boolean requireTextures = false;
    private boolean useKinematicScore = false;
    private int firstSeenGraceTicks = 20;

    private List<String> exceptions = new ArrayList<>();
    private transient Set<String> exceptionLookup = new LinkedHashSet<>();

    public AimlessConfig() {
        rebuildExceptionLookup();
    }

    public int getConfigVersion() {
        return configVersion;
    }

    public int getReactionTicks() {
        return reactionTicks;
    }

    public void setReactionTicks(int reactionTicks) {
        this.reactionTicks = clamp(reactionTicks, 1, 100);
    }

    public double getSmoothing() {
        return smoothing;
    }

    public void setSmoothing(double smoothing) {
        this.smoothing = clamp(smoothing, 0.01, 1.0);
    }

    public double getMaxTurnSpeed() {
        return maxTurnSpeed;
    }

    public void setMaxTurnSpeed(double maxTurnSpeed) {
        this.maxTurnSpeed = clamp(maxTurnSpeed, 1.0, 180.0);
    }

    public double getAimRange() {
        return aimRange;
    }

    public void setAimRange(double aimRange) {
        this.aimRange = clamp(aimRange, 1.0, 64.0);
    }

    public boolean isRequireLineOfSight() {
        return requireLineOfSight;
    }

    public void setRequireLineOfSight(boolean requireLineOfSight) {
        this.requireLineOfSight = requireLineOfSight;
    }

    public boolean isStickyTarget() {
        return stickyTarget;
    }

    public void setStickyTarget(boolean stickyTarget) {
        this.stickyTarget = stickyTarget;
    }

    public double getSwitchHysteresis() {
        return switchHysteresis;
    }

    public void setSwitchHysteresis(double switchHysteresis) {
        this.switchHysteresis = clamp(switchHysteresis, 0.0, 0.90);
    }

    public double getMaxFov() {
        return maxFov;
    }

    public void setMaxFov(double maxFov) {
        this.maxFov = clamp(maxFov, 10.0, 180.0);
    }

    public double getLeadTicks() {
        return leadTicks;
    }

    public void setLeadTicks(double leadTicks) {
        this.leadTicks = clamp(leadTicks, 0.0, 10.0);
    }

    public double getLeadStrength() {
        return leadStrength;
    }

    public void setLeadStrength(double leadStrength) {
        this.leadStrength = clamp(leadStrength, 0.0, 1.0);
    }

    public double getHumanization() {
        return humanization;
    }

    public void setHumanization(double humanization) {
        this.humanization = clamp(humanization, 0.0, 2.0);
    }

    public AimPointMode getAimPointMode() {
        return aimPointMode;
    }

    public void setAimPointMode(AimPointMode aimPointMode) {
        this.aimPointMode = aimPointMode == null ? AimPointMode.EYES : aimPointMode;
    }

    public double getBodyHeight() {
        return bodyHeight;
    }

    public void setBodyHeight(double bodyHeight) {
        this.bodyHeight = clamp(bodyHeight, 0.0, 1.0);
    }

    public double getOffsetX() {
        return offsetX;
    }

    public void setOffsetX(double offsetX) {
        this.offsetX = clamp(offsetX, -2.0, 2.0);
    }

    public double getOffsetZ() {
        return offsetZ;
    }

    public void setOffsetZ(double offsetZ) {
        this.offsetZ = clamp(offsetZ, -2.0, 2.0);
    }

    public boolean isTargetPlayers() {
        return targetPlayers;
    }

    public void setTargetPlayers(boolean targetPlayers) {
        this.targetPlayers = targetPlayers;
    }

    public boolean isTargetHostile() {
        return targetHostile;
    }

    public void setTargetHostile(boolean targetHostile) {
        this.targetHostile = targetHostile;
    }

    public boolean isTargetNeutral() {
        return targetNeutral;
    }

    public void setTargetNeutral(boolean targetNeutral) {
        this.targetNeutral = targetNeutral;
    }

    public boolean isSkipInvisible() {
        return skipInvisible;
    }

    public void setSkipInvisible(boolean skipInvisible) {
        this.skipInvisible = skipInvisible;
    }

    public DetectionMode getDetectionMode() {
        return detectionMode;
    }

    public void setDetectionMode(DetectionMode detectionMode) {
        this.detectionMode = detectionMode == null ? DetectionMode.BALANCED : detectionMode;
    }

    public boolean isRequireTabListed() {
        return requireTabListed;
    }

    public void setRequireTabListed(boolean requireTabListed) {
        this.requireTabListed = requireTabListed;
    }

    public boolean isRequireTextures() {
        return requireTextures;
    }

    public void setRequireTextures(boolean requireTextures) {
        this.requireTextures = requireTextures;
    }

    public boolean isUseKinematicScore() {
        return useKinematicScore;
    }

    public void setUseKinematicScore(boolean useKinematicScore) {
        this.useKinematicScore = useKinematicScore;
    }

    public int getFirstSeenGraceTicks() {
        return firstSeenGraceTicks;
    }

    public void setFirstSeenGraceTicks(int firstSeenGraceTicks) {
        this.firstSeenGraceTicks = clamp(firstSeenGraceTicks, 0, 200);
    }

    public List<String> getExceptions() {
        return List.copyOf(exceptions);
    }

    public void setExceptions(List<String> values) {
        exceptions = values == null ? new ArrayList<>() : new ArrayList<>(values);
        sanitizeExceptions();
    }

    public boolean isExcepted(String playerName) {
        return playerName != null && exceptionLookup.contains(playerName.toLowerCase(Locale.ROOT));
    }

    public boolean addException(String playerName) {
        String normalized = normalizeException(playerName);
        if (normalized == null || exceptionLookup.contains(normalized)) {
            return false;
        }
        exceptions.add(normalized);
        sanitizeExceptions();
        return true;
    }

    public boolean removeException(String playerName) {
        String normalized = normalizeException(playerName);
        if (normalized == null) {
            return false;
        }
        boolean removed = exceptions.removeIf(value -> value.equalsIgnoreCase(normalized));
        if (removed) {
            rebuildExceptionLookup();
        }
        return removed;
    }

    public boolean clearExceptions() {
        if (exceptions.isEmpty()) {
            return false;
        }
        exceptions.clear();
        rebuildExceptionLookup();
        return true;
    }

    public synchronized void save() {
        Path temp = CONFIG_PATH.resolveSibling("aimless.json.tmp");
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                GSON.toJson(this, writer);
            }
            try {
                Files.move(temp, CONFIG_PATH, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temp, CONFIG_PATH, StandardCopyOption.REPLACE_EXISTING);
            }
            LOGGER.debug("Saved config to {}", CONFIG_PATH);
        } catch (Exception e) {
            LOGGER.error("Failed to save config to {}: {}", CONFIG_PATH, e.getMessage(), e);
            try {
                Files.deleteIfExists(temp);
            } catch (Exception ignored) {
                // Best effort cleanup only.
            }
        }
    }

    public synchronized void reload() {
        AimlessConfig loaded = readFromDisk();
        copyFrom(loaded);
        LOGGER.info("Reloaded config from {}", CONFIG_PATH);
    }

    public void resetToDefaults() {
        copyFrom(new AimlessConfig());
        LOGGER.info("Configuration reset to defaults");
    }

    public AimlessConfig copy() {
        AimlessConfig copy = new AimlessConfig();
        copy.copyFrom(this);
        return copy;
    }

    public void copyFrom(AimlessConfig other) {
        if (other == null) {
            return;
        }
        configVersion = CURRENT_CONFIG_VERSION;
        reactionTicks = other.reactionTicks;
        smoothing = other.smoothing;
        maxTurnSpeed = other.maxTurnSpeed;
        aimRange = other.aimRange;
        requireLineOfSight = other.requireLineOfSight;
        stickyTarget = other.stickyTarget;
        switchHysteresis = other.switchHysteresis;
        maxFov = other.maxFov;
        leadTicks = other.leadTicks;
        leadStrength = other.leadStrength;
        humanization = other.humanization;
        aimPointMode = other.aimPointMode;
        bodyHeight = other.bodyHeight;
        offsetX = other.offsetX;
        offsetZ = other.offsetZ;
        targetPlayers = other.targetPlayers;
        targetHostile = other.targetHostile;
        targetNeutral = other.targetNeutral;
        skipInvisible = other.skipInvisible;
        detectionMode = other.detectionMode;
        requireTabListed = other.requireTabListed;
        requireTextures = other.requireTextures;
        useKinematicScore = other.useKinematicScore;
        firstSeenGraceTicks = other.firstSeenGraceTicks;
        exceptions = new ArrayList<>(other.exceptions);
        sanitize();
    }

    /**
     * Migrates older config files. v1 added offsetX/offsetZ directly as world
     * axes; v2 interprets them as target-relative, so old non-zero offsets are
     * reset instead of silently pointing somewhere else.
     */
    private void migrate() {
        if (configVersion < 2) {
            offsetX = 0.0;
            offsetZ = 0.0;
            configVersion = CURRENT_CONFIG_VERSION;
        }
    }

    /**
     * Clamps hand-edited or legacy values into safe ranges. Called after load and
     * after a batch of config-screen changes are copied into the live instance.
     */
    public void sanitize() {
        configVersion = CURRENT_CONFIG_VERSION;
        reactionTicks = clamp(reactionTicks, 1, 100);
        smoothing = clamp(smoothing, 0.01, 1.0);
        maxTurnSpeed = clamp(maxTurnSpeed, 1.0, 180.0);
        aimRange = clamp(aimRange, 1.0, 64.0);
        switchHysteresis = clamp(switchHysteresis, 0.0, 0.90);
        maxFov = clamp(maxFov, 10.0, 180.0);
        leadTicks = clamp(leadTicks, 0.0, 10.0);
        leadStrength = clamp(leadStrength, 0.0, 1.0);
        humanization = clamp(humanization, 0.0, 2.0);
        bodyHeight = clamp(bodyHeight, 0.0, 1.0);
        offsetX = clamp(offsetX, -2.0, 2.0);
        offsetZ = clamp(offsetZ, -2.0, 2.0);
        firstSeenGraceTicks = clamp(firstSeenGraceTicks, 0, 200);
        if (aimPointMode == null) {
            aimPointMode = AimPointMode.EYES;
        }
        if (detectionMode == null) {
            detectionMode = DetectionMode.BALANCED;
        }
        sanitizeExceptions();
    }

    private void sanitizeExceptions() {
        if (exceptions == null) {
            exceptions = new ArrayList<>();
        }
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String value : exceptions) {
            String cleaned = normalizeException(value);
            if (cleaned != null) {
                normalized.add(cleaned);
            }
            if (normalized.size() >= 200) {
                break;
            }
        }
        exceptions = new ArrayList<>(normalized);
        rebuildExceptionLookup();
    }

    private void rebuildExceptionLookup() {
        Set<String> lookup = new LinkedHashSet<>();
        if (exceptions != null) {
            for (String value : exceptions) {
                String normalized = normalizeException(value);
                if (normalized != null) {
                    lookup.add(normalized);
                }
            }
        }
        exceptionLookup = lookup;
    }

    private static String normalizeException(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > 64) {
            return null;
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clamp(double value, double min, double max) {
        if (!Double.isFinite(value)) {
            return min;
        }
        return Math.max(min, Math.min(max, value));
    }

    private static AimlessConfig readFromDisk() {
        if (!Files.exists(CONFIG_PATH)) {
            return new AimlessConfig();
        }
        try (Reader reader = Files.newBufferedReader(CONFIG_PATH, StandardCharsets.UTF_8)) {
            AimlessConfig config = GSON.fromJson(reader, AimlessConfig.class);
            if (config == null) {
                return new AimlessConfig();
            }
            config.migrate();
            config.sanitize();
            LOGGER.info("Loaded config from {}", CONFIG_PATH);
            return config;
        } catch (Exception e) {
            LOGGER.error("Failed to read config from {}; using defaults: {}", CONFIG_PATH, e.getMessage(), e);
            quarantineCorruptConfig();
            return new AimlessConfig();
        }
    }

    private static void quarantineCorruptConfig() {
        try {
            Path backup = CONFIG_PATH.resolveSibling("aimless.json.corrupt");
            Files.move(CONFIG_PATH, backup, StandardCopyOption.REPLACE_EXISTING);
            LOGGER.warn("Moved unreadable config to {}", backup);
        } catch (Exception e) {
            LOGGER.warn("Could not quarantine corrupt config: {}", e.getMessage());
        }
    }
}
