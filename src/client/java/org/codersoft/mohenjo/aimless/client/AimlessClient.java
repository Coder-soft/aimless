package org.codersoft.mohenjo.aimless.client;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.codersoft.mohenjo.aimless.util.PlayerEntityVerifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;

public class AimlessClient implements ClientModInitializer {

    private static final Logger LOGGER = LoggerFactory.getLogger("aimless");
    private static AimlessClient instance;

    private final TargetSelector targetSelector = new TargetSelector();

    private KeyBinding aimKeyBind;
    private boolean aiming;
    private LivingEntity activeTarget;
    private int acquisitionTicks;
    private ClientWorld lastLevel;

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

        aimKeyBind = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aimless.track",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_V,
                KeyBinding.Category.create(Identifier.of("aimless", "category"))
        ));

        registerCommands();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ClientPlayerEntity player = client.player;
            ClientWorld level = client.world;

            if (level != lastLevel) {
                lastLevel = level;
                setAiming(false);
                PlayerEntityVerifier.resetSession();
            }

            while (aimKeyBind.wasPressed()) {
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
            MinecraftClient client = MinecraftClient.getInstance();
            ClientWorld level = client.world;
            if (level != null) {
                for (PlayerEntity player : level.getPlayers()) {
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
                dispatcher.register(ClientCommandManager.literal("aimless")
                        .executes(ctx -> status(ctx.getSource()))
                        .then(ClientCommandManager.literal("status")
                                .executes(ctx -> status(ctx.getSource()))
                        )
                        .then(ClientCommandManager.literal("help")
                                .executes(ctx -> help(ctx.getSource()))
                        )
                        .then(ClientCommandManager.literal("toggle")
                                .executes(ctx -> toggle(ctx.getSource()))
                        )
                        .then(ClientCommandManager.literal("on")
                                .executes(ctx -> setState(ctx.getSource(), true))
                        )
                        .then(ClientCommandManager.literal("off")
                                .executes(ctx -> setState(ctx.getSource(), false))
                        )
                        .then(ClientCommandManager.literal("reload")
                                .executes(ctx -> reload(ctx.getSource()))
                        )
                        .then(ClientCommandManager.literal("reset")
                                .executes(ctx -> reset(ctx.getSource()))
                        )
                        .then(ClientCommandManager.literal("config")
                                .executes(ctx -> openConfig())
                        )
                        .then(ClientCommandManager.literal("reaction")
                                .then(ClientCommandManager.argument("ticks", IntegerArgumentType.integer(1, 100))
                                        .executes(ctx -> setReaction(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "ticks")))
                                )
                        )
                        .then(ClientCommandManager.literal("exception")
                                .then(ClientCommandManager.literal("add")
                                        .then(ClientCommandManager.argument("player", StringArgumentType.word())
                                                .suggests(playerSuggestions)
                                                .executes(ctx -> addException(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "player")))
                                        )
                                )
                                .then(ClientCommandManager.literal("remove")
                                        .then(ClientCommandManager.argument("player", StringArgumentType.word())
                                                .suggests(playerSuggestions)
                                                .executes(ctx -> removeException(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "player")))
                                        )
                                )
                                .then(ClientCommandManager.literal("list")
                                        .executes(ctx -> listExceptions(ctx.getSource()))
                                )
                                .then(ClientCommandManager.literal("clear")
                                        .executes(ctx -> clearExceptions(ctx.getSource()))
                                )
                        )
                        .then(ClientCommandManager.argument("ticks", IntegerArgumentType.integer(1, 100))
                                .executes(ctx -> setReaction(ctx.getSource(),
                                        IntegerArgumentType.getInteger(ctx, "ticks")))
                        )
                )
        );
    }

    private void tickAim(ClientPlayerEntity player, ClientWorld level) {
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

    private void applyAim(ClientPlayerEntity player, LivingEntity target, AimlessConfig config) {
        Vec3d aimPoint = TargetSelector.aimPoint(target, config).add(TargetSelector.leadPoint(target, config));
        if (!finite(aimPoint)) {
            return;
        }

        Vec3d eye = player.getEyePos();
        double dx = aimPoint.x - eye.x;
        double dy = aimPoint.y - eye.y;
        double dz = aimPoint.z - eye.z;
        double distanceXZ = Math.sqrt(dx * dx + dz * dz);
        double flatDistanceSquared = dx * dx + dz * dz;

        float targetYaw;
        float targetPitch;
        if (flatDistanceSquared < 1.0E-8) {
            targetYaw = player.getYaw();
            targetPitch = dy >= 0 ? -90.0f : 90.0f;
        } else {
            targetYaw = MathHelper.wrapDegrees((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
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

        float yawDelta = MathHelper.wrapDegrees(targetYaw - player.getYaw());
        float pitchDelta = targetPitch - player.getPitch();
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

        player.setYaw(MathHelper.wrapDegrees(player.getYaw() + yawStep));
        player.setPitch((float) Math.max(-90.0, Math.min(90.0, player.getPitch() + pitchStep)));
    }

    private void toggleAiming(ClientPlayerEntity player) {
        aiming = !aiming;
        if (!aiming) {
            resetTarget();
        }
        player.sendMessage(Text.translatable(
                        aiming ? "aimless.overlay.enabled" : "aimless.overlay.disabled")
                .formatted(aiming ? Formatting.GREEN : Formatting.RED), true);
    }

    private boolean canToggle(MinecraftClient client, ClientPlayerEntity player) {
        return player != null
                && client.world != null
                && client.currentScreen == null
                && !player.isDead()
                && !player.isSpectator();
    }

    private boolean canAim(MinecraftClient client, ClientPlayerEntity player) {
        return client.currentScreen == null
                && client.getOverlay() == null
                && !player.isDead()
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
        source.sendFeedback(Text.translatable("aimless.command.status",
                Text.translatable(aiming ? "aimless.state.on" : "aimless.state.off")
                        .formatted(aiming ? Formatting.GREEN : Formatting.RED),
                Text.literal(Integer.toString(config.getReactionTicks())),
                Text.literal(String.format(Locale.ROOT, "%.1f", config.getAimRange())),
                Text.translatable("aimless.detection." + config.getDetectionMode().name().toLowerCase(Locale.ROOT)),
                target.isEmpty() ? Text.translatable("aimless.target.none") : Text.literal(target)
        ).formatted(Formatting.GRAY));
        return 1;
    }

    private int help(FabricClientCommandSource source) {
        source.sendFeedback(Text.translatable("aimless.command.help.header").formatted(Formatting.GOLD));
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
            source.sendFeedback(Text.translatable(key).formatted(Formatting.GRAY));
        }
        return 1;
    }

    private int toggle(FabricClientCommandSource source) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            source.sendFeedback(Text.translatable("aimless.command.no_player").formatted(Formatting.RED));
            return 0;
        }
        toggleAiming(player);
        return 1;
    }

    private int setState(FabricClientCommandSource source, boolean state) {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player == null) {
            source.sendFeedback(Text.translatable("aimless.command.no_player").formatted(Formatting.RED));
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
        source.sendFeedback(Text.translatable("aimless.command.reaction", ticks).formatted(Formatting.GREEN));
        return 1;
    }

    private int openConfig() {
        MinecraftClient client = MinecraftClient.getInstance();
        client.execute(() -> client.setScreen(AimlessConfigScreen.build(client.currentScreen)));
        return 1;
    }

    private int reload(FabricClientCommandSource source) {
        AimlessConfig.CONFIG.reload();
        source.sendFeedback(Text.translatable("aimless.command.reloaded").formatted(Formatting.GREEN));
        return 1;
    }

    private int reset(FabricClientCommandSource source) {
        AimlessConfig.CONFIG.resetToDefaults();
        AimlessConfig.CONFIG.save();
        source.sendFeedback(Text.translatable("aimless.command.reset").formatted(Formatting.GREEN));
        return 1;
    }

    private int addException(FabricClientCommandSource source, String name) {
        if (AimlessConfig.CONFIG.addException(name)) {
            AimlessConfig.CONFIG.save();
            source.sendFeedback(Text.translatable("aimless.command.exception.added", name)
                    .formatted(Formatting.GREEN));
        } else {
            source.sendFeedback(Text.translatable("aimless.command.exception.already", name)
                    .formatted(Formatting.YELLOW));
        }
        return 1;
    }

    private int removeException(FabricClientCommandSource source, String name) {
        if (AimlessConfig.CONFIG.removeException(name)) {
            AimlessConfig.CONFIG.save();
            source.sendFeedback(Text.translatable("aimless.command.exception.removed", name)
                    .formatted(Formatting.GREEN));
        } else {
            source.sendFeedback(Text.translatable("aimless.command.exception.missing", name)
                    .formatted(Formatting.YELLOW));
        }
        return 1;
    }

    private int listExceptions(FabricClientCommandSource source) {
        var exceptions = AimlessConfig.CONFIG.getExceptions();
        if (exceptions.isEmpty()) {
            source.sendFeedback(Text.translatable("aimless.command.exception.none").formatted(Formatting.YELLOW));
        } else {
            source.sendFeedback(Text.translatable("aimless.command.exception.list",
                    String.join(", ", exceptions)).formatted(Formatting.GRAY));
        }
        return 1;
    }

    private int clearExceptions(FabricClientCommandSource source) {
        if (AimlessConfig.CONFIG.clearExceptions()) {
            AimlessConfig.CONFIG.save();
            source.sendFeedback(Text.translatable("aimless.command.exception.cleared")
                    .formatted(Formatting.GREEN));
        } else {
            source.sendFeedback(Text.translatable("aimless.command.exception.none").formatted(Formatting.YELLOW));
        }
        return 1;
    }

    private static boolean finite(Vec3d vector) {
        return Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
