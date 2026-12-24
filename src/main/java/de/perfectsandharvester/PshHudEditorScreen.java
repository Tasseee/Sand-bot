package de.perfectsandharvester;

import de.perfectsandharvester.hud.PshHud;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.function.IntConsumer;

/** Live HUD position and scale editor. */
public final class PshHudEditorScreen extends Screen {
    private final Screen parent;
    private final PshConfig config;
    private final Runnable saveCallback;
    private final PshHud hud;
    private final PshHud.HudStatus status;
    private final long totalSand, sessionSand, sessionItems, sessionRtp, elapsedSeconds;

    public PshHudEditorScreen(Screen parent, PshConfig config, Runnable saveCallback, PshHud hud,
                              PshHud.HudStatus status, long totalSand, long sessionSand,
                              long sessionItems, long sessionRtp, long elapsedSeconds) {
        super(Text.translatable("screen.perfectsandharvester.hud_editor"));
        this.parent = parent;
        this.config = config;
        this.saveCallback = saveCallback;
        this.hud = hud;
        this.status = status;
        this.totalSand = totalSand;
        this.sessionSand = sessionSand;
        this.sessionItems = sessionItems;
        this.sessionRtp = sessionRtp;
        this.elapsedSeconds = elapsedSeconds;
    }

    @Override
    protected void init() {
        int center = width / 2;
        int top = Math.max(80, height / 2 - 56);
        int sliderWidth = Math.min(240, width - 36);
        int left = center - sliderWidth / 2;
        addSlider(left, top, sliderWidth, "HUD X", 0, Math.max(0, width - 155),
                config.hudX, value -> config.hudX = value);
        addSlider(left, top + 32, sliderWidth, "HUD Y", 0, Math.max(0, height - 140),
                config.hudY, value -> config.hudY = value);
        addSlider(left, top + 64, sliderWidth, "Größe", 70, 150,
                config.hudScalePercent, value -> config.hudScalePercent = value);

        addDrawableChild(ButtonWidget.builder(Text.translatable("screen.perfectsandharvester.hud_reset"),
                button -> {
                    config.hudX = 8;
                    config.hudY = 8;
                    config.hudScalePercent = 100;
                    clearAndInit();
                }).dimensions(center - 104, height - 58, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.translatable("screen.perfectsandharvester.done"),
                button -> close()).dimensions(center + 4, height - 58, 100, 20).build());
    }

    private void addSlider(int x, int y, int width, String label, int min, int max,
                           int initial, IntConsumer changed) {
        addDrawableChild(new EditorSlider(x, y, width, 20, label, min, max, initial, changed));
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        super.render(context, mouseX, mouseY, deltaTicks);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 22, 0xFFE9C46A);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable("screen.perfectsandharvester.hud_editor_hint"),
                width / 2, 42, 0xFFD4D7DE);
        if (client != null) {
            hud.render(context, client, status, totalSand, sessionSand, sessionItems, sessionRtp,
                    elapsedSeconds, config.hudX, config.hudY, config.hudScalePercent,
                    config.showInventoryHud);
        }
    }

    @Override
    public void close() {
        saveCallback.run();
        if (client != null) client.setScreen(parent);
    }

    @Override
    public boolean shouldPause() { return false; }

    private static final class EditorSlider extends SliderWidget {
        private final String label;
        private final int min, max;
        private final IntConsumer changed;
        private EditorSlider(int x, int y, int width, int height, String label,
                             int min, int max, int initial, IntConsumer changed) {
            super(x, y, width, height, Text.empty(),
                    max == min ? 0.0 : (double)(initial - min) / (max - min));
            this.label = label;
            this.min = min;
            this.max = max;
            this.changed = changed;
            updateMessage();
        }
        private int current() { return (int)Math.round(min + value * (max - min)); }
        @Override protected void updateMessage() { setMessage(Text.literal(label + ": " + current())); }
        @Override protected void applyValue() { changed.accept(current()); }
    }
}
