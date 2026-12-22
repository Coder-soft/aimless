package org.codersoft.mohenjo.aimless.client;

import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

public class AimlessConfigScreen {

    public static Screen build(Screen parent) {
        // Edit a draft so Cancel discards changes, and save exactly once.
        AimlessConfig draft = AimlessConfig.CONFIG.copy();

        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Component.translatable("aimless.config.title"));

        ConfigEntryBuilder entryBuilder = builder.entryBuilder();

        ConfigCategory aiming = builder.getOrCreateCategory(Component.translatable("aimless.category.aiming"));

        aiming.addEntry(entryBuilder.startEnumSelector(
                        Component.translatable("aimless.option.aimPoint"),
                        AimlessConfig.AimPointMode.class,
                        draft.getAimPointMode())
                .setDefaultValue(AimlessConfig.AimPointMode.EYES)
                .setEnumNameProvider(value -> Component.translatable(
                        "aimless.aimPoint." + value.name().toLowerCase(Locale.ROOT)))
                .setTooltip(Component.translatable("aimless.option.aimPoint.tooltip"))
                .setSaveConsumer(draft::setAimPointMode)
                .build()
        );

        aiming.addEntry(entryBuilder.startIntSlider(
                        Component.translatable("aimless.option.bodyHeight"),
                        (int) Math.round(draft.getBodyHeight() * 100.0), 0, 100)
                .setDefaultValue(90)
                .setTextGetter(v -> Component.translatable("aimless.option.bodyHeight.value", Integer.toString(v)))
                .setTooltip(Component.translatable("aimless.option.bodyHeight.tooltip"))
                .setSaveConsumer(v -> draft.setBodyHeight(v / 100.0))
                .build()
        );

        aiming.addEntry(entryBuilder.startIntSlider(
                        Component.translatable("aimless.option.offsetX"),
                        (int) Math.round(draft.getOffsetX() * 100.0), -200, 200)
                .setDefaultValue(0)
                .setTextGetter(v -> Component.translatable("aimless.option.offset.value",
                        String.format(Locale.ROOT, "%+.2f", v / 100.0)))
                .setTooltip(Component.translatable("aimless.option.offsetX.tooltip"))
                .setSaveConsumer(v -> draft.setOffsetX(v / 100.0))
                .build()
        );

        aiming.addEntry(entryBuilder.startIntSlider(
                        Component.translatable("aimless.option.offsetZ"),
                        (int) Math.round(draft.getOffsetZ() * 100.0), -200, 200)
                .setDefaultValue(0)
                .setTextGetter(v -> Component.translatable("aimless.option.offset.value",
                        String.format(Locale.ROOT, "%+.2f", v / 100.0)))
                .setTooltip(Component.translatable("aimless.option.offsetZ.tooltip"))
                .setSaveConsumer(v -> draft.setOffsetZ(v / 100.0))
                .build()
        );

        aiming.addEntry(entryBuilder.startIntSlider(
                        Component.translatable("aimless.option.range"),
                        (int) Math.round(draft.getAimRange()), 1, 64)
                .setDefaultValue(4)
                .setTextGetter(v -> Component.translatable("aimless.option.range.value", Integer.toString(v)))
                .setTooltip(Component.translatable("aimless.option.range.tooltip"))
                .setSaveConsumer(v -> draft.setAimRange(v))
                .build()
        );

        aiming.addEntry(entryBuilder.startIntSlider(
                        Component.translatable("aimless.option.reaction"),
                        draft.getReactionTicks(), 1, 100)
                .setDefaultValue(6)
                .setTextGetter(v -> Component.translatable("aimless.option.reaction.value", Integer.toString(v)))
                .setTooltip(Component.translatable("aimless.option.reaction.tooltip"))
                .setSaveConsumer(draft::setReactionTicks)
                .build()
        );

        aiming.addEntry(entryBuilder.startIntSlider(
                        Component.translatable("aimless.option.smoothing"),
                        (int) Math.round(draft.getSmoothing() * 100.0), 1, 100)
                .setDefaultValue(35)
                .setTextGetter(v -> Component.translatable("aimless.option.percent.value", Integer.toString(v)))
                .setTooltip(Component.translatable("aimless.option.smoothing.tooltip"))
                .setSaveConsumer(v -> draft.setSmoothing(v / 100.0))
                .build()
        );

        aiming.addEntry(entryBuilder.startIntSlider(
                        Component.translatable("aimless.option.maxTurn"),
                        (int) Math.round(draft.getMaxTurnSpeed()), 1, 180)
                .setDefaultValue(30)
                .setTextGetter(v -> Component.translatable("aimless.option.degrees.value", Integer.toString(v)))
                .setTooltip(Component.translatable("aimless.option.maxTurn.tooltip"))
                .setSaveConsumer(v -> draft.setMaxTurnSpeed(v))
                .build()
        );

        aiming.addEntry(entryBuilder.startIntSlider(
                        Component.translatable("aimless.option.humanization"),
                        (int) Math.round(draft.getHumanization() * 100.0), 0, 200)
                .setDefaultValue(0)
                .setTextGetter(v -> Component.translatable("aimless.option.degrees.value",
                        String.format(Locale.ROOT, "%.2f", v / 100.0)))
                .setTooltip(Component.translatable("aimless.option.humanization.tooltip"))
                .setSaveConsumer(v -> draft.setHumanization(v / 100.0))
                .build()
        );

        aiming.addEntry(entryBuilder.startIntSlider(
                        Component.translatable("aimless.option.leadTicks"),
                        (int) Math.round(draft.getLeadTicks() * 10.0), 0, 100)
                .setDefaultValue(0)
                .setTextGetter(v -> Component.translatable("aimless.option.ticks.value",
                        String.format(Locale.ROOT, "%.1f", v / 10.0)))
                .setTooltip(Component.translatable("aimless.option.leadTicks.tooltip"))
                .setSaveConsumer(v -> draft.setLeadTicks(v / 10.0))
                .build()
        );

        aiming.addEntry(entryBuilder.startIntSlider(
                        Component.translatable("aimless.option.leadStrength"),
                        (int) Math.round(draft.getLeadStrength() * 100.0), 0, 100)
                .setDefaultValue(0)
                .setTextGetter(v -> Component.translatable("aimless.option.percent.value", Integer.toString(v)))
                .setTooltip(Component.translatable("aimless.option.leadStrength.tooltip"))
                .setSaveConsumer(v -> draft.setLeadStrength(v / 100.0))
                .build()
        );

        aiming.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("aimless.option.lineOfSight"),
                        draft.isRequireLineOfSight())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("aimless.option.lineOfSight.tooltip"))
                .setSaveConsumer(draft::setRequireLineOfSight)
                .build()
        );

        aiming.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("aimless.option.stickyTarget"),
                        draft.isStickyTarget())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("aimless.option.stickyTarget.tooltip"))
                .setSaveConsumer(draft::setStickyTarget)
                .build()
        );

        aiming.addEntry(entryBuilder.startIntSlider(
                        Component.translatable("aimless.option.hysteresis"),
                        (int) Math.round(draft.getSwitchHysteresis() * 100.0), 0, 90)
                .setDefaultValue(20)
                .setTextGetter(v -> Component.translatable("aimless.option.percent.value", Integer.toString(v)))
                .setTooltip(Component.translatable("aimless.option.hysteresis.tooltip"))
                .setSaveConsumer(v -> draft.setSwitchHysteresis(v / 100.0))
                .build()
        );

        aiming.addEntry(entryBuilder.startIntSlider(
                        Component.translatable("aimless.option.fov"),
                        (int) Math.round(draft.getMaxFov()), 10, 180)
                .setDefaultValue(180)
                .setTextGetter(v -> Component.translatable("aimless.option.degrees.value", Integer.toString(v)))
                .setTooltip(Component.translatable("aimless.option.fov.tooltip"))
                .setSaveConsumer(v -> draft.setMaxFov(v))
                .build()
        );

        ConfigCategory targeting = builder.getOrCreateCategory(Component.translatable("aimless.category.targeting"));

        targeting.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("aimless.option.targetPlayers"),
                        draft.isTargetPlayers())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("aimless.option.targetPlayers.tooltip"))
                .setSaveConsumer(draft::setTargetPlayers)
                .build()
        );

        targeting.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("aimless.option.targetHostile"),
                        draft.isTargetHostile())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("aimless.option.targetHostile.tooltip"))
                .setSaveConsumer(draft::setTargetHostile)
                .build()
        );

        targeting.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("aimless.option.targetNeutral"),
                        draft.isTargetNeutral())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("aimless.option.targetNeutral.tooltip"))
                .setSaveConsumer(draft::setTargetNeutral)
                .build()
        );

        targeting.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("aimless.option.skipInvisible"),
                        draft.isSkipInvisible())
                .setDefaultValue(true)
                .setTooltip(Component.translatable("aimless.option.skipInvisible.tooltip"))
                .setSaveConsumer(draft::setSkipInvisible)
                .build()
        );

        ConfigCategory detection = builder.getOrCreateCategory(Component.translatable("aimless.category.detection"));

        detection.addEntry(entryBuilder.startEnumSelector(
                        Component.translatable("aimless.option.detectionMode"),
                        AimlessConfig.DetectionMode.class,
                        draft.getDetectionMode())
                .setDefaultValue(AimlessConfig.DetectionMode.BALANCED)
                .setEnumNameProvider(value -> Component.translatable(
                        "aimless.detection." + value.name().toLowerCase(Locale.ROOT)))
                .setTooltip(Component.translatable("aimless.option.detectionMode.tooltip"))
                .setSaveConsumer(draft::setDetectionMode)
                .build()
        );

        detection.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("aimless.option.requireTabListed"),
                        draft.isRequireTabListed())
                .setDefaultValue(false)
                .setTooltip(Component.translatable("aimless.option.requireTabListed.tooltip"))
                .setSaveConsumer(draft::setRequireTabListed)
                .build()
        );

        detection.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("aimless.option.requireTextures"),
                        draft.isRequireTextures())
                .setDefaultValue(false)
                .setTooltip(Component.translatable("aimless.option.requireTextures.tooltip"))
                .setSaveConsumer(draft::setRequireTextures)
                .build()
        );

        detection.addEntry(entryBuilder.startBooleanToggle(
                        Component.translatable("aimless.option.kinematicScore"),
                        draft.isUseKinematicScore())
                .setDefaultValue(false)
                .setTooltip(Component.translatable("aimless.option.kinematicScore.tooltip"))
                .setSaveConsumer(draft::setUseKinematicScore)
                .build()
        );

        detection.addEntry(entryBuilder.startIntSlider(
                        Component.translatable("aimless.option.firstSeenGrace"),
                        draft.getFirstSeenGraceTicks(), 0, 200)
                .setDefaultValue(20)
                .setTextGetter(v -> Component.translatable("aimless.option.ticks.value", Integer.toString(v)))
                .setTooltip(Component.translatable("aimless.option.firstSeenGrace.tooltip"))
                .setSaveConsumer(draft::setFirstSeenGraceTicks)
                .build()
        );

        ConfigCategory exceptions = builder.getOrCreateCategory(Component.translatable("aimless.category.exceptions"));

        exceptions.addEntry(entryBuilder.startStrList(
                        Component.translatable("aimless.option.exceptions"),
                        new java.util.ArrayList<>(draft.getExceptions()))
                .setDefaultValue(List.of())
                .setTooltip(Component.translatable("aimless.option.exceptions.tooltip"))
                .setSaveConsumer(draft::setExceptions)
                .build()
        );

        exceptions.addEntry(entryBuilder.startTextDescription(
                Component.translatable("aimless.option.exceptions.description")
        ).build());

        builder.setSavingRunnable(() -> {
            AimlessConfig.CONFIG.copyFrom(draft);
            AimlessConfig.CONFIG.save();
        });

        return builder.build();
    }
}
