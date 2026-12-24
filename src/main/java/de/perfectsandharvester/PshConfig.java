package de.perfectsandharvester;

public class PshConfig {
    public int sandSearchRadius = 32;
    public int sandDepthBelow = 5;
    public int sandDepthAbove = 2;
    public int scanIntervalTicks = 10;
    public int sandCacheRefreshTicks = 400;
    public int maxSafeDrop = 2;
    public double miningRange = 4.0;

    public double itemPickupRange = 1.5;
    public double itemSearchRadius = 8.0;
    public int maxStuckTicks = 100;
    public int antiStuckRecoveryAttempts = 3;

    public boolean smartPathfindingEnabled = true;
    public int pathfindingMaxNodes = 1800;
    // Performance tuning for resource-aware sand target planning.
    public int routeCandidateLimit = 6;
    public int sandClusterRadius = 4;
    public int pathCacheTicks = 12;
    public double sandClusterBonus = 0.45;
    public int sandScanBlocksPerTick = 1200;
    public int itemCandidateLimit = 5;
    public int shovelDurabilityReserve = 24;
    public boolean smartInventoryEnabled = true;
    public int inventoryFullThresholdPercent = 100;
    public boolean pauseOnMissingShovel = true;
    public boolean showInventoryHud = true;
    // Break only foliage blocks that directly obscure the selected sand target.
    public boolean clearFoliageEnabled = true;
    // Local adaptive decision model; does not automate or alter input timing.
    public boolean sandBrainEnabled = true;
    public boolean antiStuckEnabled = true;
    public boolean autoToolManagement = true;
    public boolean autoRtpEnabled = true;
    public boolean statsHudEnabled = true;

    public int hudX = 8;
    public int hudY = 8;
    public int hudScalePercent = 100;
    public boolean playerSafetyEnabled = true;
    public boolean playerAutoRtp = true;
    public int playerDetectionRadius = 12;
    public boolean smartNotificationsEnabled = true;
    public boolean performanceMonitorEnabled = true;
    public boolean achievementsEnabled = true;
    public boolean autoPauseOnDisconnect = true;
    public int achievementTier = 0;

    public double dangerMobRadius = 6.0;
    public double creeperRange = 4.0;
    public double wardenRange = 12.0;
    public double witherRange = 20.0;
    public double blazeRange = 8.0;
    public double ghastRange = 8.0;
    public double endermanRange = 5.0;
    public double tntDangerRange = 8.0;

    // RTP coordinates are used only after an RTP menu has been recognized.
    public int rtpButtonX = 960;
    public int rtpButtonY = 551;
    public int rtpMenuTimeoutTicks = 200;

    public int eatAtFoodLevel = 14;
    public boolean autoEat = true;

    public int pauseOnInputTicks = 60;
    public boolean chatPause = true;

    public boolean sprintEnabled = true;
    public int sprintFoodThreshold = 6;
    public double sprintMinDistance = 8.0;

    public boolean autoWaterMlg = true;
    public double mlgMinFallDistance = 3.0;

    public boolean dimensionCheck = true;
    public boolean fallingBlockCheck = true;
    public int underwaterTimeoutTicks = 100;

    public int shovelDurabilityThreshold = 5;
    public int statsChatInterval = 1200;
    public boolean soundFeedback = true;

    // HugoSMP order settings. Slots remain fallback values if menu labels cannot be read.
    public boolean hugoSmpEnabled = true;
    public boolean autoOrderOnFullInventory = true;
    public String orderCommand = "order sand";
    public int orderMenuSlots = 54;
    public int orderNextPageSlot = 40;
    public int orderDeliverButtonSlot = 3;
    public int orderConfirmButtonSlot = 6;
    public int orderMenuTimeoutTicks = 200;
    public int orderMaxPages = 5;
    public int orderClickDelayTicks = 10;

    public void sanitize() {
        sandSearchRadius = clamp(sandSearchRadius, 4, 64);
        sandDepthBelow = clamp(sandDepthBelow, 0, 32);
        sandDepthAbove = clamp(sandDepthAbove, 0, 32);
        scanIntervalTicks = clamp(scanIntervalTicks, 1, 200);
        sandCacheRefreshTicks = clamp(sandCacheRefreshTicks, 40, 7200);
        maxSafeDrop = clamp(maxSafeDrop, 0, 8);
        miningRange = clamp(miningRange, 1.0, 6.0);
        itemPickupRange = clamp(itemPickupRange, 0.5, 4.0);
        itemSearchRadius = clamp(itemSearchRadius, 1.0, 32.0);
        maxStuckTicks = clamp(maxStuckTicks, 10, 1200);
        antiStuckRecoveryAttempts = clamp(antiStuckRecoveryAttempts, 1, 10);
        pathfindingMaxNodes = clamp(pathfindingMaxNodes, 100, 5000);
        routeCandidateLimit = clamp(routeCandidateLimit, 2, 12);
        sandClusterRadius = clamp(sandClusterRadius, 1, 10);
        pathCacheTicks = clamp(pathCacheTicks, 4, 40);
        sandClusterBonus = clamp(sandClusterBonus, 0.0, 2.0);
        sandScanBlocksPerTick = clamp(sandScanBlocksPerTick, 100, 5000);
        itemCandidateLimit = clamp(itemCandidateLimit, 1, 10);
        shovelDurabilityReserve = clamp(shovelDurabilityReserve, 0, 250);
        inventoryFullThresholdPercent = clamp(inventoryFullThresholdPercent, 50, 100);
        rtpButtonX = clamp(rtpButtonX, 0, 1920);
        rtpButtonY = clamp(rtpButtonY, 0, 1080);
        rtpMenuTimeoutTicks = clamp(rtpMenuTimeoutTicks, 20, 1200);
        eatAtFoodLevel = clamp(eatAtFoodLevel, 1, 20);
        pauseOnInputTicks = clamp(pauseOnInputTicks, 0, 1200);
        sprintFoodThreshold = clamp(sprintFoodThreshold, 0, 20);
        mlgMinFallDistance = clamp(mlgMinFallDistance, 1.0, 20.0);
        underwaterTimeoutTicks = clamp(underwaterTimeoutTicks, 20, 1200);
        shovelDurabilityThreshold = clamp(shovelDurabilityThreshold, 0, 100);
        statsChatInterval = clamp(statsChatInterval, 0, 72000);
        hudX = clamp(hudX, 0, 2000);
        hudY = clamp(hudY, 0, 1200);
        hudScalePercent = clamp(hudScalePercent, 70, 150);
        playerDetectionRadius = clamp(playerDetectionRadius, 4, 48);
        dangerMobRadius = clamp(dangerMobRadius, 1.0, 64.0);
        creeperRange = clamp(creeperRange, 1.0, 24.0);
        wardenRange = clamp(wardenRange, 1.0, 64.0);
        witherRange = clamp(witherRange, 1.0, 64.0);
        blazeRange = clamp(blazeRange, 1.0, 32.0);
        ghastRange = clamp(ghastRange, 1.0, 64.0);
        endermanRange = clamp(endermanRange, 1.0, 32.0);
        tntDangerRange = clamp(tntDangerRange, 1.0, 32.0);
        sprintMinDistance = clamp(sprintMinDistance, 1.0, 64.0);
        achievementTier = clamp(achievementTier, 0, 6);
        orderMenuSlots = clamp(orderMenuSlots, 1, 54);
        orderNextPageSlot = clamp(orderNextPageSlot, 0, 53);
        orderDeliverButtonSlot = clamp(orderDeliverButtonSlot, 0, 53);
        orderConfirmButtonSlot = clamp(orderConfirmButtonSlot, 0, 53);
        orderMenuTimeoutTicks = clamp(orderMenuTimeoutTicks, 20, 1200);
        orderMaxPages = clamp(orderMaxPages, 1, 30);
        orderClickDelayTicks = clamp(orderClickDelayTicks, 1, 100);
        if (orderCommand == null) {
            orderCommand = "order sand";
        } else {
            // Commands are single-line chat input; strip control characters and
            // cap the length so a malformed profile cannot inject extra lines.
            orderCommand = orderCommand.replaceAll("[\\r\\n\\t]", " ").trim();
            if (orderCommand.isBlank()) orderCommand = "order sand";
            if (orderCommand.length() > 128) orderCommand = orderCommand.substring(0, 128).trim();
            if (orderCommand.isBlank()) orderCommand = "order sand";
        }
    }

    /** Copies the public plain-data settings from a loaded profile. */
    public void copyFrom(PshConfig other) {
        if (other == null) return;
        for (java.lang.reflect.Field field : PshConfig.class.getFields()) {
            if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
            try { field.set(this, field.get(other)); } catch (IllegalAccessException ignored) { }
        }
        sanitize();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double clamp(double value, double min, double max) {
        if (!Double.isFinite(value)) return min;
        return Math.max(min, Math.min(max, value));
    }
}
