package org.codersoft.mohenjo.aimless.client;

import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.Angerable;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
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

    public LivingEntity select(ClientPlayerEntity player, ClientWorld level, AimlessConfig config) {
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

    private Candidate scan(ClientPlayerEntity player, ClientWorld level, AimlessConfig config) {
        double range = config.getAimRange();
        Box searchBox = player.getBoundingBox().expand(range + 2.0);
        Candidate best = null;

        for (Entity entity : level.getOtherEntities(player, searchBox,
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

    private boolean isValid(ClientPlayerEntity player, ClientWorld level, AimlessConfig config, LivingEntity target) {
        if (target == null || target == player || target.isRemoved() || !target.isAlive()
                || target.isSpectator() || target.getEntityWorld() != level) {
            return false;
        }

        if (config.isSkipInvisible() && target.isInvisibleTo(player)) {
            return false;
        }

        // Cheap spatial rejection happens before the player verifier so
        // out-of-range players never pay for profile/identity work.
        Vec3d aimPoint = aimPoint(target, config);
        if (!isFinite(aimPoint)) {
            return false;
        }

        Vec3d eye = player.getEyePos();
        double rangeSquared = config.getAimRange() * config.getAimRange();
        if (eye.squaredDistanceTo(aimPoint) > rangeSquared) {
            return false;
        }

        if (!withinFov(player, aimPoint, config.getMaxFov())) {
            return false;
        }

        if (target instanceof PlayerEntity targetPlayer) {
            if (!config.isTargetPlayers() || config.isExcepted(targetPlayer.getGameProfile().name())) {
                return false;
            }
            if (!PlayerEntityVerifier.isLegitimateHumanPlayer(targetPlayer, config)) {
                return false;
            }
        } else {
            boolean hostile = target instanceof Monster;
            boolean neutral = !hostile && target instanceof Angerable;
            if ((hostile && !config.isTargetHostile())
                    || (neutral && !config.isTargetNeutral())
                    || (!hostile && !neutral)) {
                return false;
            }
        }

        return !config.isRequireLineOfSight() || hasLineOfSight(player, level, aimPoint);
    }

    private double score(ClientPlayerEntity player, LivingEntity target, AimlessConfig config) {
        Vec3d aimPoint = aimPoint(target, config);
        Vec3d eye = player.getEyePos();
        double distanceSquared = eye.squaredDistanceTo(aimPoint);
        double angle = Math.abs(MathHelper.wrapDegrees(targetYaw(player, aimPoint) - player.getYaw()));
        double anglePenalty = Math.pow(angle / 45.0, 2.0);
        return distanceSquared + anglePenalty;
    }

    private static boolean withinFov(ClientPlayerEntity player, Vec3d aimPoint, double maxFov) {
        double angle = Math.abs(MathHelper.wrapDegrees(targetYaw(player, aimPoint) - player.getYaw()));
        return angle <= maxFov * 0.5;
    }

    private static float targetYaw(ClientPlayerEntity player, Vec3d point) {
        Vec3d eye = player.getEyePos();
        double dx = point.x - eye.x;
        double dz = point.z - eye.z;
        if (Math.abs(dx) < 1.0E-6 && Math.abs(dz) < 1.0E-6) {
            return player.getYaw();
        }
        return MathHelper.wrapDegrees((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
    }

    private static boolean hasLineOfSight(ClientPlayerEntity player, ClientWorld level, Vec3d aimPoint) {
        Vec3d eye = player.getEyePos();
        BlockHitResult hit = level.raycast(new RaycastContext(
                eye, aimPoint, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, player));
        if (hit.getType() == HitResult.Type.MISS) {
            return true;
        }
        double eyeToAim = eye.squaredDistanceTo(aimPoint);
        double eyeToHit = eye.squaredDistanceTo(hit.getPos());
        // Allow a tiny epsilon so the target block itself is never treated as a wall.
        return eyeToHit >= eyeToAim - 1.0E-4;
    }

    /**
     * Computes the point the crosshair should move toward. X/Z offsets are
     * rotated by the target's yaw so "right" and "forward" mean what the UI says.
     */
    public static Vec3d aimPoint(LivingEntity target, AimlessConfig config) {
        Vec3d base;
        switch (config.getAimPointMode()) {
            case HITBOX_CENTER -> base = target.getBoundingBox().getCenter();
            case BODY_FRACTION -> {
                Box box = target.getBoundingBox();
                double y = box.minY + config.getBodyHeight() * target.getHeight();
                base = new Vec3d(target.getX(), y, target.getZ());
            }
            case EYES -> base = target.getEyePos();
            default -> base = target.getEyePos();
        }

        double offsetX = config.getOffsetX();
        double offsetZ = config.getOffsetZ();
        if (offsetX == 0.0 && offsetZ == 0.0) {
            return base;
        }

        double yaw = Math.toRadians(target.getYaw());
        double forwardX = -Math.sin(yaw);
        double forwardZ = Math.cos(yaw);
        double rightX = -Math.cos(yaw);
        double rightZ = -Math.sin(yaw);

        return new Vec3d(
                base.x + rightX * offsetX + forwardX * offsetZ,
                base.y,
                base.z + rightZ * offsetX + forwardZ * offsetZ
        );
    }

    public static Vec3d leadPoint(LivingEntity target, AimlessConfig config) {
        double ticks = config.getLeadTicks();
        double strength = config.getLeadStrength();
        if (ticks <= 0.0 || strength <= 0.0) {
            return Vec3d.ZERO;
        }
        Vec3d lead = target.getVelocity().multiply(ticks * strength);
        double maxLead = 2.0;
        if (lead.lengthSquared() > maxLead * maxLead) {
            lead = lead.normalize().multiply(maxLead);
        }
        return lead;
    }

    private static boolean isFinite(Vec3d vector) {
        return Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }

    private record Candidate(LivingEntity entity, double score) {
    }
}
