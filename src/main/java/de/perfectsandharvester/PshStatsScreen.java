package de.perfectsandharvester;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.Locale;

/** Read-only live and lifetime statistics dashboard. */
public final class PshStatsScreen extends Screen {
    private final Screen parent;
    private final long totalSand, totalRtp, totalItems;
    private final long sessionSand, sessionRtp, sessionItems, elapsedSeconds;
    private final long averageScanNanos, scanCount;
    private final int achievementTier;
    private final boolean performanceEnabled;

    public PshStatsScreen(Screen parent, long totalSand, long totalRtp, long totalItems,
                          long sessionSand, long sessionRtp, long sessionItems, long elapsedSeconds,
                          long averageScanNanos, long scanCount, int achievementTier,
                          boolean performanceEnabled) {
        super(Text.translatable("screen.perfectsandharvester.dashboard"));
        this.parent = parent;
        this.totalSand = totalSand;
        this.totalRtp = totalRtp;
        this.totalItems = totalItems;
        this.sessionSand = sessionSand;
        this.sessionRtp = sessionRtp;
        this.sessionItems = sessionItems;
        this.elapsedSeconds = elapsedSeconds;
        this.averageScanNanos = averageScanNanos;
        this.scanCount = scanCount;
        this.achievementTier = achievementTier;
        this.performanceEnabled = performanceEnabled;
    }

    @Override
    protected void init() {
        addDrawableChild(ButtonWidget.builder(Text.translatable("screen.perfectsandharvester.done"),
                button -> close()).dimensions(width / 2 - 50, height - 34, 100, 20).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        super.render(context, mouseX, mouseY, deltaTicks);
        int panelWidth = Math.min(360, width - 24);
        int left = (width - panelWidth) / 2;
        int top = 72;
        context.fill(left, top, left + panelWidth, top + 300, 0xE6161C28);
        context.fill(left, top, left + panelWidth, top + 2, 0xFFE9C46A);
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 28, 0xFFE9C46A);
        context.drawCenteredTextWithShadow(textRenderer,
                Text.translatable("screen.perfectsandharvester.dashboard_subtitle"),
                width / 2, 48, 0xFFD0D5DF);

        int x = left + 18;
        int y = top + 18;
        section(context, x, y, "SESSION");
        line(context, x, y + 19, "Sand abgebaut", grouped(sessionSand), 0xFFE9C46A);
        line(context, x, y + 36, "Items gesammelt", grouped(sessionItems), 0xFF4FD6C4);
        line(context, x, y + 53, "RTPs", grouped(sessionRtp), 0xFFA99BFF);
        line(context, x, y + 70, "Laufzeit", duration(elapsedSeconds), 0xFFF4F1E8);

        section(context, x, y + 103, "GESAMT");
        line(context, x, y + 122, "Sand insgesamt", grouped(totalSand), 0xFFE9C46A);
        line(context, x, y + 139, "Items insgesamt", grouped(totalItems), 0xFF4FD6C4);
        line(context, x, y + 156, "RTPs insgesamt", grouped(totalRtp), 0xFFA99BFF);

        section(context, x, y + 189, "SYSTEM");
        String scan = performanceEnabled
                ? String.format(Locale.ROOT, "%.2f ms (%d Scans)", averageScanNanos / 1_000_000.0, scanCount)
                : "Aus";
        line(context, x, y + 208, "Ø Sand-Scan", scan, 0xFF85C8FF);
        line(context, x, y + 225, "Achievements", achievementTier + " / 6", 0xFFE9C46A);
        int barX = x, barY = y + 252, barW = panelWidth - 36;
        context.fill(barX, barY, barX + barW, barY + 6, 0x553F4654);
        context.fill(barX, barY, barX + Math.round(barW * (achievementTier / 6.0f)), barY + 6, 0xFFE9C46A);
    }

    private void section(DrawContext c, int x, int y, String label) {
        c.drawTextWithShadow(textRenderer, label, x, y, 0xFF8F98A8);
    }
    private void line(DrawContext c, int x, int y, String label, String value, int color) {
        c.drawText(textRenderer, label, x, y, 0xFFF4F1E8, false);
        c.drawText(textRenderer, value, x + Math.min(190, width / 2 - 20), y, color, true);
    }
    private static String grouped(long value) { return String.format(Locale.GERMANY, "%,d", value); }
    private static String duration(long seconds) {
        return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    @Override
    public void close() { if (client != null) client.setScreen(parent); }
    @Override
    public boolean shouldPause() { return false; }
}
