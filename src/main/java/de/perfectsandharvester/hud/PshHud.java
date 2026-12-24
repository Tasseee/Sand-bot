package de.perfectsandharvester.hud;

import java.util.Locale;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/** Compact animated sand-gold live statistics HUD. */
public final class PshHud {
    private static final int X = 8, Y = 8, WIDTH = 150, HEIGHT = 150, PAD = 6;
    private static final int INNER = WIDTH - PAD * 2, GAP = 3;
    private static final int TILE = (INNER - GAP * 2) / 3;
    private static final long TRANSITION_NANOS = 300_000_000L;
    private static final int GOLD = 0xFFE9C46A, TEXT = 0xFFF4F1E8, MUTED = 0xFF8F98A8;
    private final ItemStack logo = new ItemStack(Items.SAND);
    private HudStatus status;
    private int statusFrom;
    private long statusChanged;
    private long shownTotal = Long.MIN_VALUE, shownItems = Long.MIN_VALUE;
    private long shownRtp = Long.MIN_VALUE, shownRate = Long.MIN_VALUE, shownSeconds = Long.MIN_VALUE;
    private String totalText = "0", itemsText = "0", rtpText = "0", rateText = "0", timeText = "00:00:00";

    public void render(DrawContext ctx, MinecraftClient client, HudStatus current,
                       long totalSand, long sessionSand, long sessionItems, long sessionRtp,
                       long elapsedSeconds, int hudX, int hudY, int scalePercent,
                       boolean showInventoryDetails) {
        long now = System.nanoTime();
        updateValues(totalSand, sessionSand, sessionItems, sessionRtp, elapsedSeconds);
        int accent = updateStatus(current, now);
        float transition = Math.min(1f, (now - statusChanged) / (float) TRANSITION_NANOS);
        float pulseTime = (now % 3_600_000_000_000L) / 1_000_000_000f;
        TextRenderer font = client.textRenderer;
        float scale = Math.max(0.70f, Math.min(1.50f, scalePercent / 100.0f));
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(hudX, hudY);
        ctx.getMatrices().scale(scale, scale);
        ctx.getMatrices().translate(-X, -Y);
        panel(ctx);
        drawHeader(ctx, font);
        drawStatus(ctx, font, accent, transition, pulseTime);
        drawHero(ctx, font, pulseTime);
        drawTiles(ctx, font);
        if (showInventoryDetails) drawDetails(ctx, font, client);
        drawFooter(ctx, font, accent);
        ctx.getMatrices().popMatrix();
    }

    private void updateValues(long total, long sand, long items, long rtp, long elapsed) {
        long seconds = Math.max(0, elapsed);
        long rate = seconds <= 0 ? 0 : Math.round(sand * 60.0 / seconds);
        if (total != shownTotal) totalText = compact(shownTotal = total);
        if (items != shownItems) itemsText = compact(shownItems = items);
        if (rtp != shownRtp) rtpText = compact(shownRtp = rtp);
        if (rate != shownRate) rateText = grouped(shownRate = rate);
        if (seconds != shownSeconds) timeText = duration(shownSeconds = seconds);
    }

    private int updateStatus(HudStatus next, long now) {
        if (status == null) {
            status = next;
            statusFrom = next.color;
            statusChanged = now - TRANSITION_NANOS;
        } else if (status != next) {
            statusFrom = accentAt(now);
            status = next;
            statusChanged = now;
        }
        return accentAt(now);
    }

    private int accentAt(long now) {
        return lerp(statusFrom, status.color, (now - statusChanged) / (float) TRANSITION_NANOS);
    }

    private void panel(DrawContext c) {
        // Layered rectangles create a subtle framed panel without allocating textures.
        c.fill(X - 3, Y - 3, X + WIDTH + 3, Y + HEIGHT + 3, 0x50000000);
        c.fill(X, Y, X + WIDTH, Y + HEIGHT, 0xE6161C28);
        c.fill(X, Y, X + WIDTH, Y + 1, 0xB3E9C46A);
        c.fill(X, Y + 1, X + 1, Y + HEIGHT - 1, 0x668A7446);
        c.fill(X + WIDTH - 1, Y + 1, X + WIDTH, Y + HEIGHT - 1, 0x338A7446);
        c.fill(X + PAD, Y + 48, X + WIDTH - PAD, Y + 84, 0x331F2936);
        c.fill(X + PAD, Y + 48, X + WIDTH - PAD, Y + 49, 0x404FD6C4);
        for (int i = 0; i < 3; i++) {
            int tx = X + PAD + i * (TILE + GAP);
            c.fill(tx, Y + 88, tx + TILE, Y + 112, 0x1AFFFFFF);
        }
        c.fill(X + PAD, Y + 115, X + WIDTH - PAD, Y + 132, 0x221F2936);
        c.fill(X + PAD + 2, Y + 133, X + WIDTH - PAD - 2, Y + 134, 0x28FFFFFF);
    }

    private void drawHeader(DrawContext c, TextRenderer f) {
        int x = X + PAD, y = Y + PAD;
        c.fill(x, y, x + 20, y + 20, 0x303F3020);
        c.fill(x, y, x + 20, y + 1, 0x88E9C46A);
        c.drawItem(logo, x + 2, y + 2);
        c.drawText(f, "PERFECT SAND", x + 25, y + 2, TEXT, true);
        c.drawText(f, "HARVESTER", x + 25, y + 11, GOLD, true);
    }

    private void drawStatus(DrawContext c, TextRenderer f, int accent, float transition, float time) {
        int x = X + PAD, y = Y + 30;
        c.fill(x, y, x + INNER, y + 14, 0x332F3442);
        c.fill(x, y, x + INNER, y + 1, fade(accent, .55f));
        int start = x + (INNER - f.getWidth(status.label) - 10) / 2;
        if (status != HudStatus.PAUSED) {
            float pulse = .5f + .5f * (float)Math.sin(time * 4f);
            c.fill(start - 2, y + 4, start + 6, y + 10, fade(accent, .12f + .2f * pulse));
        }
        c.fill(start, y + 5, start + 4, y + 9, accent);
        c.drawText(f, status.label, start + 10, y + 3,
                fade(accent, .25f + .75f * transition), false);
    }

    private void drawHero(DrawContext c, TextRenderer f, float time) {
        int x = X + PAD, y = Y + 48;
        if (status == HudStatus.ACTIVE) {
            for (int i = 0; i < 6; i++) {
                float p = (time * .7f + i * .37f) % 1f;
                int gx = x + INNER - 22 + i * 7 % 17;
                int gy = y + 4 + Math.round(p * 25);
                c.fill(gx, gy, gx + 1, gy + 2, fade(GOLD, (float)Math.sin(p * Math.PI)));
            }
        }
        c.drawText(f, "Sand pro Minute", x + 7, y + 5, MUTED, false);
        c.getMatrices().pushMatrix();
        c.getMatrices().translate(x + 7, y + 16);
        c.getMatrices().scale(2f, 2f);
        c.drawText(f, rateText, 0, 0, GOLD, true);
        c.getMatrices().popMatrix();
    }

    private void drawTiles(DrawContext c, TextRenderer f) {
        int y = Y + 88;
        drawTile(c, f, 0, y, "◆", GOLD, "Gesamt", totalText);
        drawTile(c, f, 1, y, "▣", 0xFF4FD6C4, "Items", itemsText);
        drawTile(c, f, 2, y, "↗", 0xFFA99BFF, "RTP", rtpText);
    }

    private void drawTile(DrawContext c, TextRenderer f, int index, int y,
                          String icon, int color, String label, String value) {
        int x = X + PAD + index * (TILE + GAP);
        int headX = x + (TILE - 9 - f.getWidth(label)) / 2;
        c.drawText(f, icon, headX, y + 3, color, false);
        c.drawText(f, label, headX + 9, y + 3, MUTED, false);
        c.drawText(f, value, x + (TILE - f.getWidth(value)) / 2, y + 14, TEXT, true);
    }

    private void drawDetails(DrawContext c, TextRenderer f, MinecraftClient client) {
        if (client.player == null) return;
        int occupied = 0;
        for (int slot = 0; slot < 36; slot++) if (!client.player.getInventory().getStack(slot).isEmpty()) occupied++;
        ItemStack held = client.player.getMainHandStack();
        String durability = held.isDamageable()
                ? Math.max(0, Math.round(100.0f * (held.getMaxDamage() - held.getDamage()) / held.getMaxDamage())) + "%"
                : "--";
        c.drawText(f, "Inv " + occupied + "/36   Schaufel " + durability,
                X + PAD + 3, Y + 119, MUTED, false);
    }

    private void drawFooter(DrawContext c, TextRenderer f, int accent) {
        int x = X + PAD, y = Y + 136;
        c.drawText(f, "◷", x + 3, y, accent, false);
        c.drawText(f, "Laufzeit", x + 13, y, MUTED, false);
        c.drawText(f, timeText, x + INNER - 3 - f.getWidth(timeText), y, TEXT, false);
    }

    private static int fade(int color, float factor) {
        int alpha = Math.round((color >>> 24) * Math.max(0f, Math.min(1f, factor)));
        return alpha << 24 | color & 0x00FFFFFF;
    }
    private static int lerp(int a, int b, float t) {
        float k = Math.max(0f, Math.min(1f, t));
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8)
            out |= Math.round((a >>> shift & 255) + ((b >>> shift & 255) - (a >>> shift & 255)) * k) << shift;
        return out;
    }
    private static String compact(long value) {
        if (value < 100_000) return grouped(value);
        if (value < 1_000_000) return value / 1_000 + "k";
        if (value < 100_000_000) return value / 1_000_000 + "," + value / 100_000 % 10 + "M";
        return value / 1_000_000 + "M";
    }
    private static String grouped(long value) { return String.format(Locale.GERMANY, "%,d", value); }
    private static String duration(long seconds) {
        return String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    public enum HudStatus {
        ACTIVE("AKTIV", 0xFF4FD6C4), PAUSED("PAUSIERT", 0xFF9AA3B2),
        RTP("RTP", 0xFFA99BFF), ORDER("ORDER", 0xFFE9C46A);
        final String label;
        final int color;
        HudStatus(String label, int color) { this.label = label; this.color = color; }
    }
}
