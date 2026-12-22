package org.codersoft.mohenjo.aimless.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.codersoft.mohenjo.aimless.util.PlayerEntityVerifier;

/**
 * Sticky, angle-aware target selection. Keeps one target until it becomes
 * invalid, then scans a bounded box around the player.
 */
public final class TargetSelector {

    private static final int RESCAN_INTERVAL = 10;

    private LivingEntity currentTarget;
    private int rescanTicks;

    public void reset() {
        currentTarget = null;
        rescanTicks = 0;
    }

    public LivingEntity getTarget() {
        return currentTarget;
    }

    public LivingEntity select(LocalPlayer player, ClientLevel level, AimlessConfig config) {
        if (currentTarget != null && isValid(player, level, config, currentTarget)) {
            if (!config.isStickyTarget()) {
                if (++rescanTicks < 2) {
                    return currentTarget;
                }
                rescanTicks = 0;
            } else {
                if (++rescanTicks < RESCAN_INTERVAL) {
                    return currentTarget;
                }
                rescanTicks = 0;

                Candidate best = scan(player, level, config);
                if (best != null && best.entity() != currentTarget) {
                    double currentScore = score(player, currentTarget, config);
                    double threshold = currentScore * (1.0 - config.getSwitchHysteresis());
                    if (best.score() < threshold) {
                        currentTarget = best.entity();
                    }
                }
                return currentTarget;
            }
        }

        Candidate best = scan(player, level, config);
        currentTarget = best == null ? null : best.entity();
        rescanTicks = 0;
        return currentTarget;
    }

    private Candidate scan(LocalPlayer player, ClientLevel level, AimlessConfig config) {
        double range = config.getAimRange();
        AABB searchBox = player.getBoundingBox().inflate(range + 2.0);
        Candidate best = null;

        for (Entity entity : level.getEntities(player, searchBox,
                candidate -> candidate instanceof LivingEntity && candidate != player)) {
            LivingEntity target = (LivingEntity) entity;
            if (!isValid(player, level, config, target)) {
                continue;
            }
            double score = score(player, target, config);
            if (best == null || score < best.score()) {
                best = new Candidate(target, score);
            }
        }
        return best;
    }

    private boolean isValid(LocalPlayer player, ClientLevel level, AimlessConfig config, LivingEntity target) {
        if (target == null || target == player || target.isRemoved() || !target.isAlive()
                || target.isSpectator() || target.level() != level) {
            return false;
        }

        if (config.isSkipInvisible() && target.isInvisibleTo(player)) {
            return false;
        }

        // Cheap spatial rejection happens before the player verifier so
        // out-of-range players never pay for profile/identity work.
        Vec3 aimPoint = aimPoint(target, config);
        if (!isFinite(aimPoint)) {
            return false;
        }

        Vec3 eye = player.getEyePosition();
        double rangeSquared = config.getAimRange() * config.getAimRange();
        if (eye.distanceToSqr(aimPoint) > rangeSquared) {
            return false;
        }

        if (!withinFov(player, aimPoint, config.getMaxFov())) {
            return false;
        }

        if (target instanceof Player targetPlayer) {
            if (!config.isTargetPlayers() || config.isExcepted(targetPlayer.getGameProfile().name())) {
                return false;
            }
            if (!PlayerEntityVerifier.isLegitimateHumanPlayer(targetPlayer, config)) {
                return false;
            }
        } else {
            boolean hostile = target instanceof Enemy;
            boolean neutral = !hostile && target instanceof NeutralMob;
            if ((hostile && !config.isTargetHostile())
                    || (neutral && !config.isTargetNeutral())
                    || (!hostile && !neutral)) {
                return false;
            }
        }

        return !config.isRequireLineOfSight() || hasLineOfSight(player, level, aimPoint);
    }

    private double score(LocalPlayer player, LivingEntity target, AimlessConfig config) {
        Vec3 aimPoint = aimPoint(target, config);
        Vec3 eye = player.getEyePosition();
        double distanceSquared = eye.distanceToSqr(aimPoint);
        double angle = Math.abs(Mth.wrapDegrees(targetYaw(player, aimPoint) - player.getYRot()));
        double anglePenalty = Math.pow(angle / 45.0, 2.0);
        return distanceSquared + anglePenalty;
    }

    private static boolean withinFov(LocalPlayer player, Vec3 aimPoint, double maxFov) {
        double angle = Math.abs(Mth.wrapDegrees(targetYaw(player, aimPoint) - player.getYRot()));
        return angle <= maxFov * 0.5;
    }

    private static float targetYaw(LocalPlayer player, Vec3 point) {
        Vec3 eye = player.getEyePosition();
        double dx = point.x - eye.x;
        double dz = point.z - eye.z;
        if (Math.abs(dx) < 1.0E-6 && Math.abs(dz) < 1.0E-6) {
            return player.getYRot();
        }
        return Mth.wrapDegrees((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
    }

    private static boolean hasLineOfSight(LocalPlayer player, ClientLevel level, Vec3 aimPoint) {
        Vec3 eye = player.getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(
                eye, aimPoint, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        double eyeToAim = eye.distanceToSqr(aimPoint);
        double eyeToHit = eye.distanceToSqr(hit.getLocation());
        // Allow a tiny epsilon so the target block itself is never treated as a wall.
        return eyeToHit >= eyeToAim - 1.0E-4;
    }

    /**
     * Computes the point the crosshair should move toward. X/Z offsets are
     * rotated by the target's yaw so "right" and "forward" mean what the UI says.
     */
    public static Vec3 aimPoint(LivingEntity target, AimlessConfig config) {
        Vec3 base;
        switch (config.getAimPointMode()) {
            case HITBOX_CENTER -> base = target.getBoundingBox().getCenter();
            case BODY_FRACTION -> {
                AABB box = target.getBoundingBox();
                double y = box.minY + config.getBodyHeight() * target.getBbHeight();
                base = new Vec3(target.getX(), y, target.getZ());
            }
            case EYES -> base = target.getEyePosition();
            default -> base = target.getEyePosition();
        }

        double offsetX = config.getOffsetX();
        double offsetZ = config.getOffsetZ();
        if (offsetX == 0.0 && offsetZ == 0.0) {
            return base;
        }

        double yaw = Math.toRadians(target.getYRot());
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        double rightX = -Math.cos(yaw);
        double rightZ = -Math.sin(yaw);

        return new Vec3(
                base.x + rightX * offsetX + forwardX * offsetZ,
                base.y,
                base.z + rightZ * offsetX + forwardZ * offsetZ
        );
    }

    public static Vec3 leadPoint(LivingEntity target, AimlessConfig config) {
        double ticks = config.getLeadTicks();
        double strength = config.getLeadStrength();
        if (ticks <= 0.0 || strength <= 0.0) {
            return Vec3.ZERO;
        }
        Vec3 lead = target.getDeltaMovement().scale(ticks * strength);
        double maxLead = 2.0;
        if (lead.lengthSqr() > maxLead * maxLead) {
            lead = lead.normalize().scale(maxLead);
        }
        return lead;
    }

    private static boolean isFinite(Vec3 vector) {
        return Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }

    private record Candidate(LivingEntity entity, double score) {
    }
}
