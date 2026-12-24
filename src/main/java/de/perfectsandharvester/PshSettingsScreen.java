package de.perfectsandharvester;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

public final class PshSettingsScreen extends Screen {
    private final Screen parent;
    private final PshConfig config;
    private final Runnable saveCallback;
    private final int page;

    public PshSettingsScreen(Screen parent, PshConfig config, Runnable saveCallback) {
        this(parent, config, saveCallback, 0);
    }

    private PshSettingsScreen(Screen parent, PshConfig config, Runnable saveCallback, int page) {
        super(Text.translatable("screen.perfectsandharvester.title"));
        this.parent = parent;
        this.config = config;
        this.saveCallback = saveCallback;
        this.page = page;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int top = Math.max(76, this.height / 2 - 88);
        int columnWidth = Math.min(210, (this.width - 44) / 2);
        int leftX = centerX - columnWidth - 8;
        int rightX = centerX + 8;
        int rowGap = 31;

        if (page == 0) {
            addToggle("screen.perfectsandharvester.hugosmp", leftX, top,
                    () -> config.hugoSmpEnabled, value -> config.hugoSmpEnabled = value);
            addToggle("screen.perfectsandharvester.auto_order", leftX, top + rowGap,
                    () -> config.autoOrderOnFullInventory, value -> config.autoOrderOnFullInventory = value);
            addToggle("screen.perfectsandharvester.auto_rtp", leftX, top + rowGap * 2,
                    () -> config.autoRtpEnabled, value -> config.autoRtpEnabled = value);
            addToggle("screen.perfectsandharvester.auto_eat", leftX, top + rowGap * 3,
                    () -> config.autoEat, value -> config.autoEat = value);
            addToggle("screen.perfectsandharvester.smart_inventory", leftX, top + rowGap * 4,
                    () -> config.smartInventoryEnabled, value -> config.smartInventoryEnabled = value);

            addToggle("screen.perfectsandharvester.pathfinding", rightX, top,
                    () -> config.smartPathfindingEnabled, value -> config.smartPathfindingEnabled = value);
            addToggle("screen.perfectsandharvester.anti_stuck", rightX, top + rowGap,
                    () -> config.antiStuckEnabled, value -> config.antiStuckEnabled = value);
            addToggle("screen.perfectsandharvester.stats_hud", rightX, top + rowGap * 2,
                    () -> config.statsHudEnabled, value -> config.statsHudEnabled = value);
            addToggle("screen.perfectsandharvester.tool_manager", rightX, top + rowGap * 3,
                    () -> config.autoToolManagement, value -> config.autoToolManagement = value);
            addToggle("screen.perfectsandharvester.player_safety", leftX, top + rowGap * 5,
                    () -> config.playerSafetyEnabled, value -> config.playerSafetyEnabled = value);
            addToggle("screen.perfectsandharvester.player_auto_rtp", leftX, top + rowGap * 6,
                    () -> config.playerAutoRtp, value -> config.playerAutoRtp = value);
            addToggle("screen.perfectsandharvester.auto_pause_disconnect", leftX, top + rowGap * 7,
                    () -> config.autoPauseOnDisconnect, value -> config.autoPauseOnDisconnect = value);
            addToggle("screen.perfectsandharvester.smart_notifications", rightX, top + rowGap * 4,
                    () -> config.smartNotificationsEnabled, value -> config.smartNotificationsEnabled = value);
            addToggle("screen.perfectsandharvester.performance_monitor", rightX, top + rowGap * 5,
                    () -> config.performanceMonitorEnabled, value -> config.performanceMonitorEnabled = value);
            addToggle("screen.perfectsandharvester.achievements", rightX, top + rowGap * 6,
                    () -> config.achievementsEnabled, value -> config.achievementsEnabled = value);
            addToggle("screen.perfectsandharvester.sand_brain", rightX, top + rowGap * 7,
                    () -> config.sandBrainEnabled, value -> config.sandBrainEnabled = value);
        } else {
            addSlider("screen.perfectsandharvester.sand_radius", leftX, top, columnWidth,
                    4, 64, config.sandSearchRadius, value -> config.sandSearchRadius = value);
            addSlider("screen.perfectsandharvester.scan_interval", leftX, top + rowGap, columnWidth,
                    1, 200, config.scanIntervalTicks, value -> config.scanIntervalTicks = value);
            addSlider("screen.perfectsandharvester.mining_range", leftX, top + rowGap * 2, columnWidth,
                    1, 6, (int) Math.round(config.miningRange), value -> config.miningRange = value);
            addSlider("screen.perfectsandharvester.item_radius", rightX, top, columnWidth,
                    1, 32, (int) Math.round(config.itemSearchRadius), value -> config.itemSearchRadius = value);
            addSlider("screen.perfectsandharvester.safe_drop", rightX, top + rowGap, columnWidth,
                    0, 8, config.maxSafeDrop, value -> config.maxSafeDrop = value);
            addSlider("screen.perfectsandharvester.food_level", rightX, top + rowGap * 2, columnWidth,
                    1, 20, config.eatAtFoodLevel, value -> config.eatAtFoodLevel = value);
            addSlider("screen.perfectsandharvester.player_radius", leftX, top + rowGap * 3, columnWidth,
                    4, 48, config.playerDetectionRadius, value -> config.playerDetectionRadius = value);
            addSlider("screen.perfectsandharvester.hud_x", leftX, top + rowGap * 4, columnWidth,
                    0, Math.max(0, this.width - 155), config.hudX, value -> config.hudX = value);
            addSlider("screen.perfectsandharvester.hud_y", leftX, top + rowGap * 5, columnWidth,
                    0, Math.max(0, this.height - 135), config.hudY, value -> config.hudY = value);
            addSlider("screen.perfectsandharvester.hud_scale", rightX, top + rowGap * 3, columnWidth,
                    70, 150, config.hudScalePercent, value -> config.hudScalePercent = value);
            addSlider("screen.perfectsandharvester.route_candidates", rightX, top + rowGap * 4, columnWidth,
                    2, 12, config.routeCandidateLimit, value -> config.routeCandidateLimit = value);
            addSlider("screen.perfectsandharvester.cluster_radius", rightX, top + rowGap * 5, columnWidth,
                    1, 10, config.sandClusterRadius, value -> config.sandClusterRadius = value);
            addSlider("screen.perfectsandharvester.path_cache", rightX, top + rowGap * 6, columnWidth,
                    4, 40, config.pathCacheTicks, value -> config.pathCacheTicks = value);
            addSlider("screen.perfectsandharvester.scan_budget", leftX, top + rowGap * 6, columnWidth,
                    100, 2500, config.sandScanBlocksPerTick, value -> config.sandScanBlocksPerTick = value);
            addSlider("screen.perfectsandharvester.item_candidates", leftX, top + rowGap * 7, columnWidth,
                    1, 10, config.itemCandidateLimit, value -> config.itemCandidateLimit = value);
            addSlider("screen.perfectsandharvester.shovel_reserve", rightX, top + rowGap * 7, columnWidth,
                    0, 100, config.shovelDurabilityReserve, value -> config.shovelDurabilityReserve = value);
            addToggle("screen.perfectsandharvester.clear_foliage", leftX, top + rowGap * 8,
                    () -> config.clearFoliageEnabled, value -> config.clearFoliageEnabled = value);
        }

        this.addDrawableChild(ButtonWidget.builder(
                Text.translatable(page == 0
                        ? "screen.perfectsandharvester.next"
                        : "screen.perfectsandharvester.back"),
                button -> {
                    saveCallback.run();
                    if (this.client != null) {
                        this.client.setScreen(new PshSettingsScreen(parent, config, saveCallback, page == 0 ? 1 : 0));
                    }
                }
        ).dimensions(centerX - 104, this.height - 34, 100, 20).build());

        this.addDrawableChild(ButtonWidget.builder(
                Text.translatable("screen.perfectsandharvester.done"),
                button -> close()
        ).dimensions(centerX + 4, this.height - 34, 100, 20).build());
    }

    private void addToggle(String key, int x, int y, BooleanSupplier getter, Consumer<Boolean> setter) {
        ButtonWidget widget = ButtonWidget.builder(toggleLabel(key, getter.getAsBoolean()), button -> {
            boolean next = !getter.getAsBoolean();
            setter.accept(next);
            button.setMessage(toggleLabel(key, next));
            saveCallback.run();
        }).dimensions(x, y, Math.min(210, (this.width - 44) / 2), 22).build();
        this.addDrawableChild(widget);
    }

    private Text toggleLabel(String key, boolean enabled) {
        return Text.translatable(key).append(Text.literal(enabled ? ": ON" : ": OFF"));
    }

    private void addSlider(String key, int x, int y, int width, int min, int max,
                           int initial, IntConsumer changed) {
        this.addDrawableChild(new ConfigSlider(x, y, width, 20,
                Text.translatable(key).getString(), min, max, initial, changed));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        super.render(context, mouseX, mouseY, deltaTicks);
        context.drawCenteredTextWithShadow(
                this.textRenderer, this.title, this.width / 2, 24, 0xFFFFFF
        );
        context.drawCenteredTextWithShadow(
                this.textRenderer,
                Text.translatable(page == 0
                        ? "screen.perfectsandharvester.features"
                        : "screen.perfectsandharvester.tuning"),
                this.width / 2, 45, 0xA0A0A0
        );
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.translatable("screen.perfectsandharvester.shortcuts"),
                this.width / 2, 61, 0xE9C46A);
    }

    @Override
    public void close() {
        saveCallback.run();
        if (this.client != null) this.client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    private static final class ConfigSlider extends SliderWidget {
        private final String label;
        private final int min;
        private final int max;
        private final IntConsumer changed;

        private ConfigSlider(int x, int y, int width, int height, String label,
                             int min, int max, int initial, IntConsumer changed) {
            super(x, y, width, height, Text.empty(),
                    max == min ? 0.0 : (double) (initial - min) / (max - min));
            this.label = label;
            this.min = min;
            this.max = max;
            this.changed = changed;
            updateMessage();
        }

        private int currentValue() {
            return (int) Math.round(min + this.value * (max - min));
        }

        @Override
        protected void updateMessage() {
            setMessage(Text.literal(label + ": " + currentValue()));
        }

        @Override
        protected void applyValue() {
            changed.accept(currentValue());
        }
    }
}
