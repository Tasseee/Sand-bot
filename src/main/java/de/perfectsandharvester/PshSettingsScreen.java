package de.perfectsandharvester;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public final class PshSettingsScreen extends Screen {
    private final Screen parent;
    private final PshConfig config;
    private final Runnable saveCallback;

    private ButtonWidget hugoSmpButton;

    public PshSettingsScreen(Screen parent, PshConfig config, Runnable saveCallback) {
        super(Text.translatable("screen.perfectsandharvester.title"));
        this.parent = parent;
        this.config = config;
        this.saveCallback = saveCallback;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int buttonY = this.height / 2 - 5;

        hugoSmpButton = this.addDrawableChild(ButtonWidget.builder(hugoSmpLabel(), button -> {
            config.hugoSmpEnabled = !config.hugoSmpEnabled;
            button.setMessage(hugoSmpLabel());
            saveCallback.run();
        }).dimensions(centerX - 120, buttonY, 240, 24).build());

        this.addDrawableChild(ButtonWidget.builder(
                Text.translatable("screen.perfectsandharvester.done"),
                button -> close()
        ).dimensions(centerX - 120, buttonY + 36, 240, 20).build());
    }

    private Text hugoSmpLabel() {
        return Text.translatable(config.hugoSmpEnabled
                ? "screen.perfectsandharvester.hugosmp_on"
                : "screen.perfectsandharvester.hugosmp_off");
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        super.render(context, mouseX, mouseY, deltaTicks);
        context.drawCenteredTextWithShadow(
                this.textRenderer,
                this.title,
                this.width / 2,
                this.height / 2 - 55,
                0xFFFFFF
        );
        context.drawCenteredTextWithShadow(
                this.textRenderer,
                Text.translatable("screen.perfectsandharvester.description"),
                this.width / 2,
                this.height / 2 - 32,
                0xA0A0A0
        );
    }

    @Override
    public void close() {
        saveCallback.run();
        if (this.client != null) {
            this.client.setScreen(parent);
        }
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
