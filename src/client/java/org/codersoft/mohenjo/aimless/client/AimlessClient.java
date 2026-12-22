package org.codersoft.mohenjo.aimless.client;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.codersoft.mohenjo.aimless.util.PlayerEntityVerifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;

public class AimlessClient implements ClientModInitializer {

    private static final Logger LOGGER = LoggerFactory.getLogger("aimless");
    private static AimlessClient instance;

    private final TargetSelector targetSelector = new TargetSelector();

    private KeyMapping aimKeyBind;
    private boolean aiming;
    private LivingEntity activeTarget;
    private int acquisitionTicks;
    private ClientLevel lastLevel;

    public static AimlessClient getInstance() {
        return instance;
    }

    public boolean isAiming() {
        return aiming;
    }

    public void setAiming(boolean aiming) {
        this.aiming = aiming;
        if (!aiming) {
            resetTarget();
        }
    }

    public String getTargetName() {
        return activeTarget == null ? "" : activeTarget.getName().getString();
    }

    @Override
    public void onInitializeClient() {
        instance = this;

        aimKeyBind = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.aimless.track",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_V,
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath("aimless", "category"))
        ));

        registerCommands();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            LocalPlayer player = client.player;
            ClientLevel level = client.level;

            if (level != lastLevel) {
                lastLevel = level;
                setAiming(false);
                PlayerEntityVerifier.resetSession();
            }

            while (aimKeyBind.consumeClick()) {
                if (canToggle(client, player)) {
                    toggleAiming(player);
                }
            }

            if (!aiming) {
                return;
            }

            PlayerEntityVerifier.beginTick();

            if (player == null || level == null || !canAim(client, player)) {
                resetTarget();
                return;
            }

            try {
                tickAim(player, level);
            } catch (RuntimeException e) {
                LOGGER.error("Aimless tick failed; disabling aim", e);
                setAiming(false);
            }
        });
    }

    private void registerCommands() {
        SuggestionProvider<FabricClientCommandSource> playerSuggestions = (ctx, builder) -> {
            Minecraft client = Minecraft.getInstance();
            ClientLevel level = client.level;
            if (level != null) {
                for (Player player : level.players()) {
                    if (player != client.player) {
                        builder.suggest(player.getGameProfile().name());
                    }
                }
            }
            for (String exception : AimlessConfig.CONFIG.getExceptions()) {
                builder.suggest(exception);
            }
            return builder.buildFuture();
        };

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommands.literal("aimless")
                        .executes(ctx -> status(ctx.getSource()))
                        .then(ClientCommands.literal("status")
                                .executes(ctx -> status(ctx.getSource()))
                        )
                        .then(ClientCommands.literal("help")
                                .executes(ctx -> help(ctx.getSource()))
                        )
                        .then(ClientCommands.literal("toggle")
                                .executes(ctx -> toggle(ctx.getSource()))
                        )
                        .then(ClientCommands.literal("on")
                                .executes(ctx -> setState(ctx.getSource(), true))
                        )
                        .then(ClientCommands.literal("off")
                                .executes(ctx -> setState(ctx.getSource(), false))
                        )
                        .then(ClientCommands.literal("reload")
                                .executes(ctx -> reload(ctx.getSource()))
                        )
                        .then(ClientCommands.literal("reset")
                                .executes(ctx -> reset(ctx.getSource()))
                        )
                        .then(ClientCommands.literal("config")
                                .executes(ctx -> openConfig())
                        )
                        .then(ClientCommands.literal("reaction")
                                .then(ClientCommands.argument("ticks", IntegerArgumentType.integer(1, 100))
                                        .executes(ctx -> setReaction(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "ticks")))
                                )
                        )
                        .then(ClientCommands.literal("exception")
                                .then(ClientCommands.literal("add")
                                        .then(ClientCommands.argument("player", StringArgumentType.word())
                                                .suggests(playerSuggestions)
                                                .executes(ctx -> addException(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "player")))
                                        )
                                )
                                .then(ClientCommands.literal("remove")
                                        .then(ClientCommands.argument("player", StringArgumentType.word())
                                                .suggests(playerSuggestions)
                                                .executes(ctx -> removeException(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "player")))
                                        )
                                )
                                .then(ClientCommands.literal("list")
                                        .executes(ctx -> listExceptions(ctx.getSource()))
                                )
                                .then(ClientCommands.literal("clear")
                                        .executes(ctx -> clearExceptions(ctx.getSource()))
                                )
                        )
                        .then(ClientCommands.argument("ticks", IntegerArgumentType.integer(1, 100))
                                .executes(ctx -> setReaction(ctx.getSource(),
                                        IntegerArgumentType.getInteger(ctx, "ticks")))
                        )
                )
        );
    }

    private void tickAim(LocalPlayer player, ClientLevel level) {
        AimlessConfig config = AimlessConfig.CONFIG;
        LivingEntity found = targetSelector.select(player, level, config);

        if (found == null) {
            resetTarget();
            return;
        }

        if (found != activeTarget) {
            activeTarget = found;
            acquisitionTicks = 0;
        }

        if (acquisitionTicks < config.getReactionTicks()) {
            acquisitionTicks++;
            return;
        }

        applyAim(player, found, config);
    }

    private void applyAim(LocalPlayer player, LivingEntity target, AimlessConfig config) {
        Vec3 aimPoint = TargetSelector.aimPoint(target, config).add(TargetSelector.leadPoint(target, config));
        if (!finite(aimPoint)) {
            return;
        }

        Vec3 eye = player.getEyePosition();
        double dx = aimPoint.x - eye.x;
        double dy = aimPoint.y - eye.y;
        double dz = aimPoint.z - eye.z;
        double distanceXZ = Math.sqrt(dx * dx + dz * dz);
        double flatDistanceSquared = dx * dx + dz * dz;

        float targetYaw;
        float targetPitch;
        if (flatDistanceSquared < 1.0E-8) {
            targetYaw = player.getYRot();
            targetPitch = dy >= 0 ? -90.0f : 90.0f;
        } else {
            targetYaw = Mth.wrapDegrees((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
            targetPitch = (float) -Math.toDegrees(Math.atan2(dy, distanceXZ));
        }

        double humanization = config.getHumanization();
        if (humanization > 0.0) {
            targetYaw += (player.getRandom().nextDouble() - 0.5) * 2.0 * humanization;
            targetPitch += (player.getRandom().nextDouble() - 0.5) * 2.0 * humanization;
        }

        targetPitch = (float) Math.max(-90.0, Math.min(90.0, targetPitch));
        if (!Float.isFinite(targetYaw) || !Float.isFinite(targetPitch)) {
            return;
        }

        float yawDelta = Mth.wrapDegrees(targetYaw - player.getYRot());
        float pitchDelta = targetPitch - player.getXRot();
        float maxStep = (float) config.getMaxTurnSpeed();
        float smoothing = (float) config.getSmoothing();

        float yawStep = clamp(yawDelta * smoothing, -maxStep, maxStep);
        float pitchStep = clamp(pitchDelta * smoothing, -maxStep, maxStep);

        if (Math.abs(yawDelta) < 0.05f) {
            yawStep = yawDelta;
        }
        if (Math.abs(pitchDelta) < 0.05f) {
            pitchStep = pitchDelta;
        }

        player.setYRot(Mth.wrapDegrees(player.getYRot() + yawStep));
        player.setXRot((float) Math.max(-90.0, Math.min(90.0, player.getXRot() + pitchStep)));
    }

    private void toggleAiming(LocalPlayer player) {
        aiming = !aiming;
        if (!aiming) {
            resetTarget();
        }
        player.sendOverlayMessage(Component.translatable(
                        aiming ? "aimless.overlay.enabled" : "aimless.overlay.disabled")
                .withStyle(aiming ? ChatFormatting.GREEN : ChatFormatting.RED));
    }

    private boolean canToggle(Minecraft client, LocalPlayer player) {
        return player != null
                && client.level != null
                && client.gui.screen() == null
                && !player.isDeadOrDying()
                && !player.isSpectator();
    }

    private boolean canAim(Minecraft client, LocalPlayer player) {
        return client.gui.screen() == null
                && client.gui.overlay() == null
                && !player.isDeadOrDying()
                && !player.isSpectator();
    }

    private void resetTarget() {
        activeTarget = null;
        acquisitionTicks = 0;
        targetSelector.reset();
    }

    private int status(FabricClientCommandSource source) {
        AimlessConfig config = AimlessConfig.CONFIG;
        String target = activeTarget == null ? "" : activeTarget.getName().getString();
        source.sendFeedback(Component.translatable("aimless.command.status",
                Component.translatable(aiming ? "aimless.state.on" : "aimless.state.off")
                        .withStyle(aiming ? ChatFormatting.GREEN : ChatFormatting.RED),
                Component.literal(Integer.toString(config.getReactionTicks())),
                Component.literal(String.format(Locale.ROOT, "%.1f", config.getAimRange())),
                Component.translatable("aimless.detection." + config.getDetectionMode().name().toLowerCase(Locale.ROOT)),
                target.isEmpty() ? Component.translatable("aimless.target.none") : Component.literal(target)
        ).withStyle(ChatFormatting.GRAY));
        return 1;
    }

    private int help(FabricClientCommandSource source) {
        source.sendFeedback(Component.translatable("aimless.command.help.header").withStyle(ChatFormatting.GOLD));
        String[] keys = {
                "aimless.command.help.status",
                "aimless.command.help.toggle",
                "aimless.command.help.reaction",
                "aimless.command.help.config",
                "aimless.command.help.exception",
                "aimless.command.help.reload",
                "aimless.command.help.reset"
        };
        for (String key : keys) {
            source.sendFeedback(Component.translatable(key).withStyle(ChatFormatting.GRAY));
        }
        return 1;
    }

    private int toggle(FabricClientCommandSource source) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            source.sendFeedback(Component.translatable("aimless.command.no_player").withStyle(ChatFormatting.RED));
            return 0;
        }
        toggleAiming(player);
        return 1;
    }

    private int setState(FabricClientCommandSource source, boolean state) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            source.sendFeedback(Component.translatable("aimless.command.no_player").withStyle(ChatFormatting.RED));
            return 0;
        }
        if (aiming != state) {
            toggleAiming(player);
        }
        return 1;
    }

    private int setReaction(FabricClientCommandSource source, int ticks) {
        AimlessConfig.CONFIG.setReactionTicks(ticks);
        AimlessConfig.CONFIG.save();
        source.sendFeedback(Component.translatable("aimless.command.reaction", ticks).withStyle(ChatFormatting.GREEN));
        return 1;
    }

    private int openConfig() {
        Minecraft client = Minecraft.getInstance();
        client.execute(() -> client.setScreenAndShow(AimlessConfigScreen.build(client.gui.screen())));
        return 1;
    }

    private int reload(FabricClientCommandSource source) {
        AimlessConfig.CONFIG.reload();
        source.sendFeedback(Component.translatable("aimless.command.reloaded").withStyle(ChatFormatting.GREEN));
        return 1;
    }

    private int reset(FabricClientCommandSource source) {
        AimlessConfig.CONFIG.resetToDefaults();
        AimlessConfig.CONFIG.save();
        source.sendFeedback(Component.translatable("aimless.command.reset").withStyle(ChatFormatting.GREEN));
        return 1;
    }

    private int addException(FabricClientCommandSource source, String name) {
        if (AimlessConfig.CONFIG.addException(name)) {
            AimlessConfig.CONFIG.save();
            source.sendFeedback(Component.translatable("aimless.command.exception.added", name)
                    .withStyle(ChatFormatting.GREEN));
        } else {
            source.sendFeedback(Component.translatable("aimless.command.exception.already", name)
                    .withStyle(ChatFormatting.YELLOW));
        }
        return 1;
    }

    private int removeException(FabricClientCommandSource source, String name) {
        if (AimlessConfig.CONFIG.removeException(name)) {
            AimlessConfig.CONFIG.save();
            source.sendFeedback(Component.translatable("aimless.command.exception.removed", name)
                    .withStyle(ChatFormatting.GREEN));
        } else {
            source.sendFeedback(Component.translatable("aimless.command.exception.missing", name)
                    .withStyle(ChatFormatting.YELLOW));
        }
        return 1;
    }

    private int listExceptions(FabricClientCommandSource source) {
        var exceptions = AimlessConfig.CONFIG.getExceptions();
        if (exceptions.isEmpty()) {
            source.sendFeedback(Component.translatable("aimless.command.exception.none").withStyle(ChatFormatting.YELLOW));
        } else {
            source.sendFeedback(Component.translatable("aimless.command.exception.list",
                    String.join(", ", exceptions)).withStyle(ChatFormatting.GRAY));
        }
        return 1;
    }

    private int clearExceptions(FabricClientCommandSource source) {
        if (AimlessConfig.CONFIG.clearExceptions()) {
            AimlessConfig.CONFIG.save();
            source.sendFeedback(Component.translatable("aimless.command.exception.cleared")
                    .withStyle(ChatFormatting.GREEN));
        } else {
            source.sendFeedback(Component.translatable("aimless.command.exception.none").withStyle(ChatFormatting.YELLOW));
        }
        return 1;
    }

    private static boolean finite(Vec3 vector) {
        return Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
