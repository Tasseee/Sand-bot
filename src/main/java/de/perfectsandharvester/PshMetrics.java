package de.perfectsandharvester;

import java.util.Locale;

/** Plain counters for before/after comparisons. No Minecraft dependencies. */
public final class PshMetrics {
    private static final long IDLE_GAP_NANOS = 10_000_000_000L;
    public static final int REPORT_TICKS = 1200;

    private long ticks, tickNanos, maxTickNanos;
    private long blocks, intervals, intervalNanos, lastBlockNanos;
    private long scans, scanNanos, maxScanNanos;
    private long approaches, approachMillis;
    private long stops, failedTargets;
    private boolean wasMoving;

    public void confirmed(long now) {
        blocks++;
        if (lastBlockNanos != 0L && now - lastBlockNanos < IDLE_GAP_NANOS) {
            intervals++;
            intervalNanos += now - lastBlockNanos;
        }
        lastBlockNanos = now;
    }

    public void scan(long nanos) {
        scans++;
        scanNanos += nanos;
        maxScanNanos = Math.max(maxScanNanos, nanos);
    }

    public void approach(long millis) {
        if (millis < 0L) return;
        approaches++;
        approachMillis += millis;
    }

    public void failedTarget() {
        failedTargets++;
    }

    /** Returns a report once per minute of active ticks, otherwise null. */
    public String tick(long nanos, boolean moving) {
        ticks++;
        tickNanos += nanos;
        maxTickNanos = Math.max(maxTickNanos, nanos);
        if (wasMoving && !moving) stops++;
        wasMoving = moving;
        if (ticks < REPORT_TICKS) return null;
        String report = report();
        reset();
        return report;
    }

    public String report() {
        return String.format(Locale.ROOT,
                "ticks=%d blocks=%d blocksPerMin=%.1f avgBreakIntervalMs=%.0f avgApproachMs=%.0f "
                        + "stops=%d failedTargets=%d scans=%d avgScanMs=%.3f maxScanMs=%.3f "
                        + "avgTickMs=%.3f maxTickMs=%.3f",
                ticks, blocks, ticks == 0 ? 0.0 : blocks * 1200.0 / ticks,
                ratio(intervalNanos, intervals) / 1e6, ratio(approachMillis, approaches),
                stops, failedTargets, scans, ratio(scanNanos, scans) / 1e6, maxScanNanos / 1e6,
                ratio(tickNanos, ticks) / 1e6, maxTickNanos / 1e6);
    }

    public void reset() {
        ticks = tickNanos = maxTickNanos = 0L;
        blocks = intervals = intervalNanos = 0L;
        scans = scanNanos = maxScanNanos = 0L;
        approaches = approachMillis = stops = failedTargets = 0L;
        lastBlockNanos = 0L;
        wasMoving = false;
    }

    private static double ratio(long sum, long count) {
        return count == 0L ? 0.0 : (double) sum / count;
    }
}
