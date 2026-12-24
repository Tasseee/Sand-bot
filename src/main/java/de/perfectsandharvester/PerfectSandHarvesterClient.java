package de.perfectsandharvester;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.client.render.RenderTickCounter;
import de.perfectsandharvester.hud.PshHud;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.input.MouseInput;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.boss.WitherEntity;
import net.minecraft.entity.mob.BlazeEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.mob.GhastEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.WardenEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

public class PerfectSandHarvesterClient implements ClientModInitializer {
    private static final String MOD_ID = "perfectsandharvester";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int BLOCKS_PER_PICKUP_SWEEP = 4;
    private static final int MAX_ITEM_TARGETS_PER_SWEEP = 5;
    private static final int MAX_PICKUP_SWEEP_TICKS = 160;
    private static final int BREAK_CONFIRMATION_TICKS = 7;
    private static final int NEXT_TARGET_SCAN_DELAY_TICKS = 1;
    // Keep target selection responsive after a target disappears without rescanning every tick.
    private static final int FAST_TARGET_RESCAN_TICKS = 2;
    private static final int FAILED_SAND_TARGET_COOLDOWN_TICKS = 240;
    // Count only failed aim/raycast checks after the view has reached the target.
    private static final int MAX_SAND_AIM_FAILURES = 5;
    private static final int MAX_LEARNED_REGIONS = 256;

    private static KeyBinding toggleKey;
    private static KeyBinding pauseKey;
    private static KeyBinding settingsKey;
    private static KeyBinding dashboardKey;
    private static KeyBinding hudEditorKey;
    private PshConfig config = new PshConfig();
    private final PshHud pshHud = new PshHud();
    private long sessionElapsedMillis;
    private long lastSessionTickMillis;
    private boolean manuallyPaused;
    private long lastMissingShovelNoticeMillis;

    private enum State {
        IDLE, ACTIVE, RTP_DELAY, RTP_WAIT_MENU, RTP_CLICK_MENU, RTP_WAIT_CLOSE,
        ORDER_WAIT_MENU, ORDER_SEARCH, ORDER_DELIVER, ORDER_CONFIRM, ORDER_CLOSE
    }

    private State state = State.IDLE;
    private int stateTicks;
    private int scanTicks;

    private BlockPos targetSand;
    private BlockPos lastMinedSandPos;
    private BlockPos miningTarget;
    private int miningTargetInitialColumnCount;
    // Broken blocks awaiting server confirmation; mining can continue meanwhile.
    private final Map<BlockPos, PendingBreak> pendingBreaks = new LinkedHashMap<>();
    private final Map<BlockPos, Integer> rollbackAttempts = new HashMap<>();
    private int sandAimFailureTicks;
    private int sandStuckTicks;
    private double lastSandDistance = Double.MAX_VALUE;
    // LinkedHashSet keeps scan order while avoiding repeated O(n) duplicate checks.
    private final Set<BlockPos> sandCache = new LinkedHashSet<>();
    private final Set<BlockPos> sandCacheRebuild = new LinkedHashSet<>();
    private final Map<BlockPos, Integer> sandColumnCountCache = new HashMap<>();
    private boolean sandCacheScanActive;
    private BlockPos sandCacheScanOrigin;
    private int sandCacheScanRadius;
    private int sandCacheScanMinY;
    private int sandCacheScanMaxY;
    private int sandCacheScanCursor;
    private BlockPos sandCacheCenter;
    private int sandCacheAge;
    private boolean sandCacheBuilt;
    private long targetSelectedAtMillis;
    private long targetApproachAtMillis;
    private final Map<BlockPos, Integer> blockedSandTargets = new HashMap<>();
    private final Map<String, RegionLearning> learnedRegions = new HashMap<>();
    // SandBrain is a small local learner for choosing productive, reachable sand targets.
    private final SandBrain sandBrain = new SandBrain();
    private BlockPos activeSandBrainTarget;
    private SandBrain.Features activeSandBrainFeatures;
    // Separate learning context for item routing and tool selection.
    private SandBrain.ItemFeatures nextItemBrainFeatures;
    private SandBrain.ItemFeatures activeItemBrainFeatures;
    private SandBrain.ToolFeatures activeToolBrainFeatures;
    private int learningChanges;
    private long lastLearningSaveMillis;
    private List<BlockPos> currentPath = List.of();
    private BlockPos pathGoal;
    private int pathAge;
    private int pathIndex;
    private int pathNoProgressTicks;
    private int pathReplanCount;
    private double lastWaypointDistance = Double.MAX_VALUE;
    // Cache the best safe standing position for a stable target to avoid searching
    // the same small block volume on every client tick.
    private BlockPos standSearchTarget;
    private BlockPos standSearchPosition;
    private double standSearchStopRange = Double.NaN;
    private int standSearchAge;
    private int stuckRecoveryCount;
    private float movementYawTarget = Float.NaN;
    private double movementDistanceHint;

    private int targetItemId = -1;
    private int itemStuckTicks;
    private int itemPickupWaitTicks;
    private int pendingItemCount;
    private Item pendingPickupItem;
    private int pendingPickupInventoryCount;
    private int pendingPickupMissingTicks;
    private double lastItemDistance = Double.MAX_VALUE;
    private int minedSinceLastPickupSweep;
    private int pickupSweepCollectedTargets;
    private int pickupSweepTicks;
    private boolean pickupSweepActive;
    private final Set<Integer> blockedItemIds = new HashSet<>();
    private int blockedItemClearTicks;

    private float lastHealth = -1.0f;
    private float lastSetYaw;
    private boolean modSetYawLastTick;
    private int pauseTicks;
    private int underwaterTicks;

    private int eatingTicks;
    private int slotBeforeEating = -1;

    private int orderTicks;
    private int orderDelay;
    private int orderPage;
    private int orderMenuSyncId = -1;

    private long statSand;
    private long statRtp;
    private long statItems;
    private long sessionSand;
    private long sessionRtp;
    private long sessionItems;
    private long sessionStarted;
    private int statsTicks;
    private String notificationText = "";
    private long notificationUntilMillis;
    private long totalScanNanos;
    private long lastScanNanos;
    private long scanCount;
    private final PshMetrics metrics = new PshMetrics();

    @Override
    public void onInitializeClient() {
        loadConfig();
        loadStats();
        loadLearning();
        config.achievementTier = Math.max(config.achievementTier, earnedAchievementTier(statSand));
        saveConfig();

        KeyBinding.Category category =
                KeyBinding.Category.create(Identifier.of(MOD_ID, "main"));
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.perfectsandharvester.toggle",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                category
        ));
        pauseKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.perfectsandharvester.pause",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_P,
                category
        ));
        settingsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.perfectsandharvester.settings",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_J,
                category
        ));
        dashboardKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.perfectsandharvester.dashboard",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_K,
                category
        ));
        hudEditorKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.perfectsandharvester.hud_editor",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_L,
                category
        ));

        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.of(MOD_ID, "stats_hud"),
                this::renderHud
        );
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
    }

    private void onClientTick(MinecraftClient client) {
        while (toggleKey.wasPressed()) toggleMod(client);
        while (pauseKey.wasPressed()) togglePause(client);

        if (!(client.currentScreen instanceof ChatScreen)) {
            while (settingsKey.wasPressed()) {
                client.setScreen(new PshSettingsScreen(client.currentScreen, config, this::saveConfig));
            }
            while (dashboardKey.wasPressed()) {
                client.setScreen(new PshStatsScreen(client.currentScreen,
                        statSand, statRtp, statItems, sessionSand, sessionRtp, sessionItems,
                        sessionElapsedMillis / 1000L, averageScanNanos(), scanCount,
                        metrics.averageBreakIntervalMillis(), metrics.historySnapshot(),
                        config.achievementTier, config.performanceMonitorEnabled));
            }
            while (hudEditorKey.wasPressed()) {
                client.setScreen(new PshHudEditorScreen(client.currentScreen, config, this::saveConfig,
                        pshHud, currentHudStatus(), statSand, sessionSand, sessionItems, sessionRtp,
                        sessionElapsedMillis / 1000L));
            }
        }

        if (client.currentScreen instanceof PshSettingsScreen
                || client.currentScreen instanceof PshHudEditorScreen
                || client.currentScreen instanceof PshStatsScreen) {
            stopMovement(client);
            stopMining(client);
            return;
        }

        if (client.player == null || client.world == null) {
            manuallyPaused = false;
            stopMovement(client);
            stopMining(client);
            if (config.autoPauseOnDisconnect && state != State.IDLE) {
                state = State.IDLE;
                resetTracking();
                saveStats();
                saveLearning();
            }
            return;
        }
        if (state == State.IDLE) return;

        // Dimension safety applies to every active workflow state, including
        // RTP delays and menu handling, not only the sand-mining state.
        if (config.dimensionCheck && client.world.getRegistryKey() != World.OVERWORLD) {
            stopMovement(client);
            stopMining(client);
            resetOrderTracking();
            targetSand = null;
            targetSelectedAtMillis = 0L;
            targetApproachAtMillis = 0L;
            pendingBreaks.clear();
            rollbackAttempts.clear();
            clearPath();
            state = State.IDLE;
            manuallyPaused = false;
            saveStats();
            saveLearning();
            sendMessage(client, "§cNicht in der Overworld – Farmer und RTP pausiert");
            return;
        }

        if (!config.hugoSmpEnabled && isOrderState(state)) {
            resetOrderTracking();
            state = State.ACTIVE;
            sendMessage(client, "§eHugoSMP-Modus aus – Order-Automation beendet");
        }
        if (!config.hugoSmpEnabled && (state == State.RTP_WAIT_MENU
                || state == State.RTP_CLICK_MENU || state == State.RTP_WAIT_CLOSE)) {
            resumeFarming(client, "§eHugoSMP-Modus aus – kein RTP-Menüklick");
        }

        if (config.chatPause && client.currentScreen instanceof ChatScreen) {
            stopMovement(client);
            stopMining(client);
            return;
        }
        if (state == State.ACTIVE && client.currentScreen != null) {
            stopMovement(client);
            stopMining(client);
            return;
        }

        tickBlockedItems();
        tickBlockedSandTargets();
        tickLearningPersistence();
        tickStats(client);

        switch (state) {
            case ACTIVE -> {
                long tickStartedAt = System.nanoTime();
                handleActive(client);
                boolean moving = client.options.forwardKey.isPressed()
                        || client.options.backKey.isPressed()
                        || client.options.leftKey.isPressed()
                        || client.options.rightKey.isPressed()
                        || client.options.jumpKey.isPressed();
                String report = metrics.tick(System.nanoTime() - tickStartedAt, moving);
                if (report != null && config.performanceMonitorEnabled) {
                    LoggerFactory.getLogger(MOD_ID).info("[PSH metrics] {}", report);
                }
            }
            case RTP_DELAY -> handleRtpDelay(client);
            case RTP_WAIT_MENU -> handleRtpWaitMenu(client);
            case RTP_CLICK_MENU -> handleRtpClickMenu(client);
            case RTP_WAIT_CLOSE -> handleRtpWaitClose(client);
            case ORDER_WAIT_MENU -> handleOrderWaitMenu(client);
            case ORDER_SEARCH -> handleOrderSearch(client);
            case ORDER_DELIVER -> handleOrderDeliver(client);
            case ORDER_CONFIRM -> handleOrderConfirm(client);
            case ORDER_CLOSE -> handleOrderClose(client);
            case IDLE -> { }
        }
    }

    private void togglePause(MinecraftClient client) {
        if (state == State.ACTIVE) {
            stopMovement(client); stopMining(client); releaseAllKeys(client);
            state = State.IDLE; manuallyPaused = true; saveStats(); saveLearning();
            sendMessage(client, "§ePerfect Sand Harvester pausiert – P zum Fortsetzen");
        } else if (state == State.IDLE && manuallyPaused && client.player != null && client.world != null) {
            manuallyPaused = false; state = State.ACTIVE; pauseTicks = 2;
            lastSessionTickMillis = System.currentTimeMillis();
            sendMessage(client, "§aPerfect Sand Harvester fortgesetzt");
        }
    }

    private void toggleMod(MinecraftClient client) {
        if (state == State.IDLE) {
            manuallyPaused = false;
            resetTracking();
            metrics.reset();
            state = State.ACTIVE;
            sessionStarted = System.currentTimeMillis();
            sessionElapsedMillis = 0;
            lastSessionTickMillis = sessionStarted;
            playSound(client, 1.25f);
            sendMessage(client, "§aPerfect Sand Harvester: AN");
        } else {
            manuallyPaused = false;
            state = State.IDLE;
            resetTracking();
            releaseAllKeys(client);
            saveStats();
            saveLearning();
            playSound(client, 0.75f);
            sendMessage(client, "§cPerfect Sand Harvester: AUS");
        }
    }

    private void resetTracking() {
        stateTicks = scanTicks = sandStuckTicks = 0;
        targetSand = null;
        targetSelectedAtMillis = 0L;
        targetApproachAtMillis = 0L;
        lastMinedSandPos = null;
        movementYawTarget = Float.NaN;
        miningTarget = null;
        miningTargetInitialColumnCount = 0;
        pendingBreaks.clear();
        rollbackAttempts.clear();
        sandAimFailureTicks = 0;
        lastSandDistance = Double.MAX_VALUE;
        targetItemId = -1;
        itemStuckTicks = itemPickupWaitTicks = pendingItemCount = 0;
        pendingPickupItem = null;
        pendingPickupInventoryCount = pendingPickupMissingTicks = 0;
        lastItemDistance = Double.MAX_VALUE;
        minedSinceLastPickupSweep = pickupSweepCollectedTargets = pickupSweepTicks = 0;
        pickupSweepActive = false;
        blockedItemIds.clear();
        blockedItemClearTicks = 0;
        blockedSandTargets.clear();
        lastHealth = -1.0f;
        underwaterTicks = pauseTicks = 0;
        modSetYawLastTick = false;
        eatingTicks = 0;
        slotBeforeEating = -1;
        orderTicks = orderDelay = orderPage = 0;
        orderMenuSyncId = -1;
        sessionSand = sessionRtp = sessionItems = 0;
        stuckRecoveryCount = 0;
        clearPath();
        sandCache.clear();
        sandCacheRebuild.clear();
        sandColumnCountCache.clear();
        sandCacheScanActive = false;
        sandCacheScanOrigin = null;
        sandCacheScanCursor = 0;
        sandCacheCenter = null;
        sandCacheAge = 0;
        sandCacheBuilt = false;
        // A paused or restarted run must not train on a stale target selection.
        activeSandBrainTarget = null;
        activeSandBrainFeatures = null;
        nextItemBrainFeatures = null;
        activeItemBrainFeatures = null;
        activeToolBrainFeatures = null;
    }

    private void handleActive(MinecraftClient client) {
        ClientPlayerEntity player = client.player;

        if (config.playerSafetyEnabled) {
            PlayerEntity nearbyPlayer = findVisibleOtherPlayer(client, player);
            if (nearbyPlayer != null) {
                stopMovement(client);
                String playerName = nearbyPlayer.getName().getString();
                if (config.playerAutoRtp) {
                    triggerRtp(client, "Spieler in Sichtweite: " + playerName);
                } else {
                    state = State.IDLE;
                    saveStats();
                    sendMessage(client, "§eSpieler in Sichtweite (" + playerName + ") – Farm pausiert");
                }
                return;
            }
        }
        if (hasTakenDamage(player)) {
            triggerRtp(client, "Schaden");
            return;
        }
        if (hasNearbyTnt(client)) {
            triggerRtp(client, "TNT");
            return;
        }
        if (hasDangerousMob(client)) {
            triggerRtp(client, "Gefährlicher Mob");
            return;
        }

        Box monsterBox = player.getBoundingBox().expand(config.dangerMobRadius);
        if (!client.world.getEntitiesByClass(
                LivingEntity.class, monsterBox,
                living -> living.isAlive() && living instanceof Monster
        ).isEmpty()) {
            triggerRtp(client, "Monster in der Nähe");
            return;
        }
        if (handleUnderwater(client, player)) return;

        if (config.autoWaterMlg && player.fallDistance > config.mlgMinFallDistance
                && !player.isOnGround() && !player.isTouchingWater()) {
            handleWaterMlg(client);
            return;
        }
        if (config.fallingBlockCheck && handleFallingBlock(client, player)) return;

        if (eatingTicks > 0) {
            eatingTicks--;
            stopMovement(client);
            stopMining(client);
            if (eatingTicks == 0) finishEating(client);
            return;
        }
        if (config.autoEat && player.getHungerManager().getFoodLevel() <= config.eatAtFoodLevel) {
            stopMining(client);
            handleEating(client);
            return;
        }
        if (isInventoryFull(player)) {
            stopMovement(client);
            stopMining(client);
            if (config.hugoSmpEnabled && config.autoOrderOnFullInventory) {
                triggerOrder(client);
            } else {
                sendMessage(client, "§eInventar voll – Order-Automation aus, Mod pausiert");
                state = State.IDLE;
                saveStats();
            }
            return;
        }

        processPendingBreaks(client);
        detectManualLookChange(player);
        if (pauseTicks > 0) {
            pauseTicks--;
            stopMovement(client);
            return;
        }
        // Mine a small batch first, then make one pickup pass through nearby drops.
        // This avoids interrupting the mining rhythm for every single item entity.
        int adaptivePickupBatchSize = getAdaptivePickupBatchSize(player);
        if (!pickupSweepActive && minedSinceLastPickupSweep >= adaptivePickupBatchSize) {
            pickupSweepActive = true;
            pickupSweepCollectedTargets = 0;
            pickupSweepTicks = 0;
        }
        // Never let an item sweep hold the farm indefinitely. Skip its current
        // target after eight seconds and return to normal sand mining.
        if (pickupSweepActive && ++pickupSweepTicks >= MAX_PICKUP_SWEEP_TICKS) {
            if (targetItemId != -1) blockedItemIds.add(targetItemId);
            finishPickupSweep(client);
        }
        if (pickupSweepActive) {
            if (pickupSweepCollectedTargets >= MAX_ITEM_TARGETS_PER_SWEEP) {
                finishPickupSweep(client);
            } else {
                int collectedBefore = pickupSweepCollectedTargets;
                if (handleItemPickup(client)) {
                    // When already inside normal pickup reach, stay still and let
                    // vanilla collect the item while ordinary grounded mining continues.
                    if (isPickupTargetWithinReach(client)) {
                        handleSandFarming(client);
                    } else {
                        stopMining(client);
                    }
                    return;
                }
                // A successfully collected target advances the sweep. Let the next
                // tick select the next drop once; don't run a second full item/path scan now.
                if (pickupSweepCollectedTargets > collectedBefore
                        && pickupSweepCollectedTargets < MAX_ITEM_TARGETS_PER_SWEEP) {
                    stopMining(client);
                    stopMovement(client);
                    return;
                }
                finishPickupSweep(client);
            }
        }
        tickSandCacheScan(client);
        handleSandFarming(client);
    }

    private PlayerEntity findVisibleOtherPlayer(MinecraftClient client, ClientPlayerEntity self) {
        double maxDistanceSquared = (double) config.playerDetectionRadius * config.playerDetectionRadius;
        for (PlayerEntity other : client.world.getPlayers()) {
            if (other == self || !other.isAlive() || other.isSpectator()) continue;
            if (self.squaredDistanceTo(other) > maxDistanceSquared) continue;
            if (self.canSee(other)) return other;
        }
        return null;
    }

    private void detectManualLookChange(ClientPlayerEntity player) {
        if (modSetYawLastTick) {
            float difference = Math.abs(normalizeAngle(player.getYaw() - lastSetYaw));
            if (difference > 15.0f && pauseTicks == 0) pauseTicks = config.pauseOnInputTicks;
        }
        modSetYawLastTick = false;
    }

    private boolean hasTakenDamage(ClientPlayerEntity player) {
        float health = player.getHealth();
        boolean damaged = lastHealth >= 0.0f && health < lastHealth - 0.01f;
        lastHealth = health;
        return damaged;
    }

    private boolean hasNearbyTnt(MinecraftClient client) {
        Box box = client.player.getBoundingBox().expand(config.tntDangerRange);
        return !client.world.getEntitiesByClass(TntEntity.class, box, Entity::isAlive).isEmpty();
    }

    private boolean hasDangerousMob(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        return nearby(client, player, CreeperEntity.class, config.creeperRange)
                || nearby(client, player, WardenEntity.class, config.wardenRange)
                || nearby(client, player, WitherEntity.class, config.witherRange)
                || nearby(client, player, BlazeEntity.class, config.blazeRange)
                || nearby(client, player, GhastEntity.class, config.ghastRange)
                || nearby(client, player, EndermanEntity.class, config.endermanRange);
    }

    private <T extends Entity> boolean nearby(
            MinecraftClient client, ClientPlayerEntity player, Class<T> type, double range) {
        Box box = player.getBoundingBox().expand(range);
        return !client.world.getEntitiesByClass(type, box, Entity::isAlive).isEmpty();
    }

    private boolean handleUnderwater(MinecraftClient client, ClientPlayerEntity player) {
        if (!player.isSubmergedInWater()) {
            underwaterTicks = 0;
            return false;
        }
        underwaterTicks++;
        client.options.jumpKey.setPressed(true);
        if (underwaterTicks > config.underwaterTimeoutTicks) triggerRtp(client, "Unterwasser");
        return true;
    }

    private boolean handleFallingBlock(MinecraftClient client, ClientPlayerEntity player) {
        BlockPos feet = player.getBlockPos();
        for (int y = 1; y <= 4; y++) {
            BlockState above = client.world.getBlockState(feet.up(y));
            if (above.isOf(Blocks.SAND) || above.isOf(Blocks.RED_SAND)
                    || above.isOf(Blocks.GRAVEL) || above.isOf(Blocks.ANVIL)) {
                double awayX = -Math.sin(Math.toRadians(player.getYaw()));
                double awayZ = Math.cos(Math.toRadians(player.getYaw()));
                walkTowardDirection(client, awayX, awayZ);
                return true;
            }
        }
        return false;
    }

    private void handleEating(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        int foodSlot = findFoodSlot(player);
        if (foodSlot < 0) {
            sendMessage(client, "§cKein geeignetes Essen in der Hotbar");
            state = State.IDLE;
            releaseAllKeys(client);
            return;
        }
        slotBeforeEating = player.getInventory().getSelectedSlot();
        player.getInventory().setSelectedSlot(foodSlot);
        client.options.useKey.setPressed(true);
        eatingTicks = 32;
        stopMovement(client);
    }

    private void finishEating(MinecraftClient client) {
        client.options.useKey.setPressed(false);
        if (client.player != null && slotBeforeEating >= 0 && slotBeforeEating < 9) {
            client.player.getInventory().setSelectedSlot(slotBeforeEating);
        }
        slotBeforeEating = -1;
    }

    private int findFoodSlot(ClientPlayerEntity player) {
        int bestSlot = -1;
        int bestPriority = 0;
        for (int i = 0; i < 9; i++) {
            int priority = getFoodPriority(player.getInventory().getStack(i));
            if (priority > bestPriority) {
                bestPriority = priority;
                bestSlot = i;
            }
        }
        return bestSlot;
    }

    private int getFoodPriority(ItemStack stack) {
        if (stack.isOf(Items.GOLDEN_CARROT)) return 10;
        if (stack.isOf(Items.COOKED_BEEF) || stack.isOf(Items.COOKED_PORKCHOP)) return 9;
        if (stack.isOf(Items.COOKED_MUTTON) || stack.isOf(Items.COOKED_CHICKEN)) return 8;
        if (stack.isOf(Items.BREAD) || stack.isOf(Items.COOKED_COD)
                || stack.isOf(Items.COOKED_SALMON)) return 7;
        if (stack.isOf(Items.BAKED_POTATO) || stack.isOf(Items.BEETROOT_SOUP)) return 6;
        if (stack.isOf(Items.APPLE) || stack.isOf(Items.CARROT)) return 5;
        if (stack.isOf(Items.MELON_SLICE) || stack.isOf(Items.SWEET_BERRIES)) return 3;
        return 0;
    }

    private void handleWaterMlg(MinecraftClient client) {
        if (client.interactionManager == null) return;
        ClientPlayerEntity player = client.player;
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getStack(i).isOf(Items.WATER_BUCKET)) {
                player.getInventory().setSelectedSlot(i);
                player.setPitch(90.0f);
                client.interactionManager.interactItem(player, Hand.MAIN_HAND);
                return;
            }
        }
    }

    private boolean isInventoryFull(ClientPlayerEntity player) {
        int occupied = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (stack.isEmpty()) continue;
            occupied++;
            if (config.smartInventoryEnabled && stack.isOf(Items.SAND)
                    && stack.getCount() < stack.getMaxCount()) return false;
        }
        int requiredSlots = (int)Math.ceil(36.0 * config.inventoryFullThresholdPercent / 100.0);
        return occupied >= requiredSlots;
    }

    private void triggerRtp(MinecraftClient client, String reason) {
        stopMovement(client);
        stopMining(client);
        targetSand = null;
        lastMinedSandPos = null;
        pendingBreaks.clear();
        rollbackAttempts.clear();
        targetItemId = -1;
        clearPath();
        sandCacheBuilt = false;
        if (!config.autoRtpEnabled) {
            state = State.IDLE;
            saveStats();
            sendMessage(client, "§eAuto-RTP ist aus – Farmen pausiert (" + reason + ")");
            return;
        }
        state = State.RTP_DELAY;
        stateTicks = 0;
        statRtp++;
        sessionRtp++;
        playSound(client, 1.0f);
        sendMessage(client, "§7[PSH] RTP: " + reason);
    }

    private void handleRtpDelay(MinecraftClient client) {
        stopMovement(client);
        if (++stateTicks < 5) return;
        if (client.player != null) client.player.networkHandler.sendChatCommand("rtp");
        if (!config.hugoSmpEnabled) {
            resumeFarming(client, "§a/rtp gesendet – automatischer Menüklick ist aus");
            return;
        }
        state = State.RTP_WAIT_MENU;
        stateTicks = 0;
    }

    private void handleRtpWaitMenu(MinecraftClient client) {
        if (isRtpMenuScreen(client)) {
            state = State.RTP_CLICK_MENU;
            stateTicks = 0;
            return;
        }
        if (++stateTicks > Math.min(config.rtpMenuTimeoutTicks, 40)) {
            resumeFarming(client, "§eKein passendes RTP-Menü erkannt – kein Klick ausgeführt");
        }
    }

    private void handleRtpClickMenu(MinecraftClient client) {
        Screen screen = client.currentScreen;
        if (screen == null) {
            resumeFarming(client, "§aRTP abgeschlossen");
            return;
        }
        if (!isRtpMenuScreen(client)) {
            resumeFarming(client, "§eRTP-Menü-Inhalt passt nicht – kein Klick ausgeführt");
            return;
        }
        if (++stateTicks < 2) return;

        int clickX = Math.max(0, Math.min(screen.width - 1,
                Math.round(screen.width * (config.rtpButtonX / 1920.0f))));
        int clickY = Math.max(0, Math.min(screen.height - 1,
                Math.round(screen.height * (config.rtpButtonY / 1080.0f))));
        Click click = new Click(clickX, clickY, new MouseInput(GLFW.GLFW_MOUSE_BUTTON_1, 0));
        boolean clicked = screen.mouseClicked(click, false);
        if (clicked) {
            screen.mouseReleased(click);
            state = State.RTP_WAIT_CLOSE;
            stateTicks = 0;
        } else if (stateTicks > 20) {
            resumeFarming(client, "§eRTP-Button nicht erkannt – setze fort");
        }
    }

    private void handleRtpWaitClose(MinecraftClient client) {
        if (client.currentScreen == null) {
            resumeFarming(client, "§aRTP abgeschlossen");
            return;
        }
        if (++stateTicks > config.rtpMenuTimeoutTicks) {
            resumeFarming(client, "§eRTP-Menü blieb offen – setze fort");
        }
    }

    private void resumeFarming(MinecraftClient client, String message) {
        state = State.ACTIVE;
        stateTicks = 0;
        pendingBreaks.clear();
        rollbackAttempts.clear();
        targetSand = null;
        targetItemId = -1;
        lastSandDistance = Double.MAX_VALUE;
        lastItemDistance = Double.MAX_VALUE;
        pauseTicks = 20;
        clearPath();
        sandCacheBuilt = false;
        sendMessage(client, message);
    }

    private boolean isOrderState(State current) {
        return current == State.ORDER_WAIT_MENU || current == State.ORDER_SEARCH
                || current == State.ORDER_DELIVER || current == State.ORDER_CONFIRM
                || current == State.ORDER_CLOSE;
    }

    private void resetOrderTracking() {
        orderTicks = 0;
        orderDelay = 0;
        orderPage = 0;
        orderMenuSyncId = -1;
    }

    private void triggerOrder(MinecraftClient client) {
        if (!config.hugoSmpEnabled) return;
        stopMovement(client);
        targetSand = null;
        targetItemId = -1;
        orderTicks = orderDelay = orderPage = 0;
        orderMenuSyncId = -1;
        state = State.ORDER_WAIT_MENU;
        client.player.networkHandler.sendChatCommand(config.orderCommand);
        sendMessage(client, "§eInventar voll – öffne /" + config.orderCommand);
    }

    private void handleOrderWaitMenu(MinecraftClient client) {
        if (isOrderContainerOpen(client)) {
            orderMenuSyncId = client.player.currentScreenHandler.syncId;
            state = State.ORDER_SEARCH;
            orderTicks = 0;
            return;
        }
        if (++orderTicks > config.orderMenuTimeoutTicks) {
            resumeFarming(client, "§cOrder-Menü Timeout – Mod setzt fort");
        }
    }

    private void handleOrderSearch(MinecraftClient client) {
        if (!isOrderContainerOpen(client)) {
            if (++orderTicks > config.orderMenuTimeoutTicks) {
                resumeFarming(client, "§cOrder-Menü geschlossen – Mod setzt fort");
            }
            return;
        }
        if (orderDelay > 0) {
            orderDelay--;
            return;
        }

        int sandSlot = findSandSlotInContainer(client);
        if (sandSlot >= 0) {
            clickContainerSlot(client, sandSlot);
            orderDelay = config.orderClickDelayTicks;
            state = State.ORDER_DELIVER;
            return;
        }

        if (orderPage >= config.orderMaxPages - 1) {
            sendMessage(client, "§cKein normaler Sand in " + config.orderMaxPages + " Seiten gefunden");
            state = State.ORDER_CLOSE;
            orderDelay = 2;
            return;
        }

        int nextPageSlot = findMenuSlot(client,
                "next", "weiter", "nächste", "naechste", "seite", "page");
        if (nextPageSlot < 0) nextPageSlot = config.orderNextPageSlot;
        if (clickContainerSlot(client, nextPageSlot)) {
            orderPage++;
            orderDelay = config.orderClickDelayTicks;
        } else {
            sendMessage(client, "§cWeiter-Button nicht gefunden – Order-Menü wird sicher geschlossen");
            state = State.ORDER_CLOSE;
            orderDelay = 2;
        }
    }

    private void handleOrderDeliver(MinecraftClient client) {
        if (orderDelay > 0) {
            orderDelay--;
            return;
        }
        if (!isOrderContainerOpen(client)) {
            state = State.ORDER_CLOSE;
            return;
        }
        int deliverSlot = findMenuSlot(client,
                "deliver", "abgeben", "verkaufen", "sell", "liefern", "ausliefern");
        if (deliverSlot < 0) deliverSlot = config.orderDeliverButtonSlot;
        if (clickContainerSlot(client, deliverSlot)) {
            orderDelay = config.orderClickDelayTicks;
            state = State.ORDER_CONFIRM;
        } else {
            sendMessage(client, "§cAbgabe-Button nicht gefunden – Order-Menü wird sicher geschlossen");
            state = State.ORDER_CLOSE;
        }
    }

    private void handleOrderConfirm(MinecraftClient client) {
        if (orderDelay > 0) {
            orderDelay--;
            return;
        }
        if (!isOrderContainerOpen(client)) {
            state = State.ORDER_CLOSE;
            return;
        }
        int confirmSlot = findMenuSlot(client,
                "confirm", "bestätigen", "bestaetigen", "ja", "yes", "accept", "annehmen");
        if (confirmSlot < 0) confirmSlot = config.orderConfirmButtonSlot;
        if (clickContainerSlot(client, confirmSlot)) {
            orderDelay = config.orderClickDelayTicks;
            state = State.ORDER_CLOSE;
        } else {
            sendMessage(client, "§cBestätigungs-Button nicht gefunden – Order-Menü wird sicher geschlossen");
            state = State.ORDER_CLOSE;
        }
    }

    private void handleOrderClose(MinecraftClient client) {
        if (orderDelay > 0) {
            orderDelay--;
            return;
        }
        if (isOrderContainerOpen(client)) {
            client.player.closeHandledScreen();
            orderDelay = 5;
            return;
        }
        resumeFarming(client, "§aOrder-Ablauf beendet – Farmen wird fortgesetzt");
    }

    private boolean isOrderContainerOpen(MinecraftClient client) {
        if (client.player == null || !(client.currentScreen instanceof HandledScreen<?>)
                || client.player.currentScreenHandler == null
                || client.player.currentScreenHandler.syncId == 0) return false;

        String title = client.currentScreen.getTitle().getString().toLowerCase(Locale.ROOT);
        if (containsAny(title, "order", "bestell", "auftrag", "sand")) return true;

        int containerSlots = Math.max(0, client.player.currentScreenHandler.slots.size() - 36);
        boolean hasSand = false;
        boolean hasOrderAction = false;
        for (int slot = 0; slot < containerSlots; slot++) {
            ItemStack stack = client.player.currentScreenHandler.getSlot(slot).getStack();
            if (stack.isEmpty()) continue;
            if (stack.isOf(Items.SAND)) hasSand = true;
            String name = stack.getName().getString().toLowerCase(Locale.ROOT);
            if (containsAny(name, "order", "bestell", "deliver", "abgeben",
                    "verkaufen", "sell", "confirm", "bestätig", "bestaetig")) {
                hasOrderAction = true;
            }
        }
        return hasSand && hasOrderAction;
    }

    private boolean isRtpMenuScreen(MinecraftClient client) {
        if (client.currentScreen == null) return false;
        String title = client.currentScreen.getTitle().getString().toLowerCase(Locale.ROOT);
        if (containsAny(title, "rtp", "teleport", "random", "zufall", "reise")) return true;
        if (!(client.currentScreen instanceof HandledScreen<?>)
                || client.player == null || client.player.currentScreenHandler == null) return false;
        int containerSlots = Math.max(0, client.player.currentScreenHandler.slots.size() - 36);
        for (int slot = 0; slot < containerSlots; slot++) {
            ItemStack stack = client.player.currentScreenHandler.getSlot(slot).getStack();
            if (stack.isEmpty()) continue;
            String name = stack.getName().getString().toLowerCase(Locale.ROOT);
            if (containsAny(name, "rtp", "teleport", "zufall", "random")) return true;
        }
        return false;
    }

    private boolean containsAny(String text, String... words) {
        for (String word : words) {
            if (text.contains(word)) return true;
        }
        return false;
    }

    private int findMenuSlot(MinecraftClient client, String... keywords) {
        if (!isOrderContainerOpen(client) || client.player == null) return -1;
        int containerSlots = Math.max(0, client.player.currentScreenHandler.slots.size() - 36);
        for (int slot = 0; slot < containerSlots; slot++) {
            ItemStack stack = client.player.currentScreenHandler.getSlot(slot).getStack();
            if (stack.isEmpty()) continue;
            String name = stack.getName().getString().toLowerCase(Locale.ROOT);
            if (containsAny(name, keywords)) return slot;
        }
        return -1;
    }

    private int findSandSlotInContainer(MinecraftClient client) {
        if (!isOrderContainerOpen(client)) return -1;
        var handler = client.player.currentScreenHandler;
        // A chest-like handler puts the player's 36 inventory slots at the end.
        int containerSlots = Math.max(0, handler.slots.size() - 36);
        int limit = Math.min(config.orderMenuSlots, containerSlots);
        for (int slot = 0; slot < limit; slot++) {
            if (handler.getSlot(slot).getStack().isOf(Items.SAND)) return slot;
        }
        return -1;
    }

    private boolean clickContainerSlot(MinecraftClient client, int slot) {
        if (!isOrderContainerOpen(client) || client.interactionManager == null) return false;
        var handler = client.player.currentScreenHandler;
        int containerSlots = Math.max(0, handler.slots.size() - 36);
        if (slot < 0 || slot >= containerSlots || handler.syncId != orderMenuSyncId) return false;
        client.interactionManager.clickSlot(
                handler.syncId, slot, 0, SlotActionType.PICKUP, client.player);
        return true;
    }

    private boolean isPickupTargetWithinReach(MinecraftClient client) {
        if (client.player == null || targetItemId < 0) return false;
        Entity entity = client.world.getEntityById(targetItemId);
        return entity instanceof ItemEntity item && item.isAlive()
                && client.player.squaredDistanceTo(item) <= 0.95 * 0.95;
    }

    private boolean handleItemPickup(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        ItemEntity target = null;

        if (targetItemId != -1) {
            Entity entity = client.world.getEntityById(targetItemId);
            if (entity instanceof ItemEntity item && item.isAlive()) {
                target = item;
            } else {
                int gained = reconcilePickupInventory(player);
                if (gained > 0) {
                    // Partial pickup is useful progress, but not a fully completed target.
                    if (pendingItemCount > 0) recordItemBrainOutcome(false);
                    clearItemTarget();
                    return false;
                }
                if (pendingPickupMissingTicks++ < 10) {
                    stopMovement(client);
                    return true;
                }
                // Do not count disappearance alone: the item may have despawned or
                // another player may have collected it.
                blockedItemIds.add(targetItemId);
                recordItemBrainOutcome(false);
                clearItemTarget();
                return false;
            }
        }

        if (target == null && targetItemId == -1) {
            target = findNearestItem(client, config.itemSearchRadius);
            if (target != null) {
                targetItemId = target.getId();
                pendingItemCount = target.getStack().getCount();
                pendingPickupItem = target.getStack().getItem();
                pendingPickupInventoryCount = countInventoryItem(player, pendingPickupItem);
                pendingPickupMissingTicks = 0;
                activeItemBrainFeatures = config.sandBrainEnabled ? nextItemBrainFeatures : null;
                nextItemBrainFeatures = null;
                itemStuckTicks = itemPickupWaitTicks = 0;
                lastItemDistance = Double.MAX_VALUE;
            }
        }
        if (target == null) return false;

        pendingItemCount = Math.max(pendingItemCount, target.getStack().getCount());
        reconcilePickupInventory(player);
        // If the server has already applied the pickup but the entity remains
        // visible for a moment, release it immediately instead of waiting on a ghost.
        if (pendingPickupItem != null && pendingItemCount <= 0) {
            clearItemTarget();
            return false;
        }

        double distance = Math.sqrt(player.squaredDistanceTo(target));
        if (distance <= 0.95) {
            stopMovement(client);
            itemPickupWaitTicks++;
            if (itemPickupWaitTicks > 20) {
                blockedItemIds.add(target.getId());
                recordItemBrainOutcome(false);
                clearItemTarget();
                return false;
            }
            return true;
        }

        itemPickupWaitTicks = 0;
        if (distance < lastItemDistance - 0.1) {
            lastItemDistance = distance;
            itemStuckTicks = 0;
            stuckRecoveryCount = 0;
        } else {
            itemStuckTicks++;
        }

        if (itemStuckTicks > config.maxStuckTicks) {
            // An unreachable drop is an item-level problem, not a reason to
            // consume the global anti-stuck retries or pause the whole farm.
            // Skip this entity for the normal blocked-item cooldown and resume.
            blockedItemIds.add(target.getId());
            recordItemBrainOutcome(false);
            clearItemTarget();
            clearPath();
            stopMovement(client);
            return false;
        }

        // Move closer than the previous 1.5-block stand-off distance.
        walkToPoint(client, new Vec3d(target.getX(), target.getY(), target.getZ()), 0.35);
        return true;
    }

    private int reconcilePickupInventory(ClientPlayerEntity player) {
        if (pendingPickupItem == null) return 0;
        int now = countInventoryItem(player, pendingPickupItem);
        int gained = Math.max(0, now - pendingPickupInventoryCount);
        if (gained <= 0) return 0;

        int confirmed = Math.min(gained, Math.max(0, pendingItemCount));
        if (confirmed > 0) {
            statItems += confirmed;
            sessionItems += confirmed;
            pendingItemCount -= confirmed;
            if (pendingItemCount == 0) {
                recordItemBrainOutcome(true);
                if (pickupSweepActive) pickupSweepCollectedTargets++;
            }
        }
        pendingPickupInventoryCount = now;
        return confirmed;
    }

    private int getAvailableItemCapacity(ClientPlayerEntity player, ItemStack itemStack) {
        int capacity = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack inventoryStack = player.getInventory().getStack(slot);
            if (inventoryStack.isEmpty()) {
                capacity += itemStack.getMaxCount();
            } else if (ItemStack.areItemsAndComponentsEqual(inventoryStack, itemStack)) {
                capacity += Math.max(0, inventoryStack.getMaxCount() - inventoryStack.getCount());
            }
        }
        return capacity;
    }

    private int countInventoryItem(ClientPlayerEntity player, Item item) {
        int count = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isOf(item)) count += stack.getCount();
        }
        return count;
    }

    private void finishPickupSweep(MinecraftClient client) {
        pickupSweepActive = false;
        minedSinceLastPickupSweep = 0;
        pickupSweepCollectedTargets = 0;
        pickupSweepTicks = 0;
        clearItemTarget();
        clearPath();
        stopMovement(client);
    }

    private void recordItemBrainOutcome(boolean success) {
        if (activeItemBrainFeatures != null) {
            sandBrain.observeItem(activeItemBrainFeatures, success);
            activeItemBrainFeatures = null;
        }
    }

    private void clearItemTarget() {
        targetItemId = -1;
        itemStuckTicks = itemPickupWaitTicks = pendingItemCount = 0;
        pendingPickupItem = null;
        pendingPickupInventoryCount = 0;
        pendingPickupMissingTicks = 0;
        lastItemDistance = Double.MAX_VALUE;
    }

    private ItemEntity findNearestItem(MinecraftClient client, double radius) {
        nextItemBrainFeatures = null;
        ClientPlayerEntity player = client.player;
        Box box = player.getBoundingBox().expand(radius);
        List<ItemEntity> items = client.world.getEntitiesByClass(
                ItemEntity.class, box, item -> item.isAlive() && !blockedItemIds.contains(item.getId()));

        List<ItemCandidate> ranked = new ArrayList<>();
        for (ItemEntity item : items) {
            ItemStack stack = item.getStack();
            int availableCapacity = getAvailableItemCapacity(player, stack);
            if (availableCapacity <= 0) continue;

            double dx = item.getX() - player.getX();
            double dy = item.getY() - player.getY();
            double dz = item.getZ() - player.getZ();
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            float itemYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
            double turnPenalty = Math.abs(normalizeAngle(itemYaw - player.getYaw())) / 180.0 * 2.5;
            double verticalPenalty = Math.abs(dy) * 1.1;
            int usefulCount = Math.min(stack.getCount(), availableCapacity);
            double stackValue = Math.min(2.2, Math.sqrt(usefulCount) * 0.42);
            double sandPriority = stack.isOf(Items.SAND) ? 1.15 : 0.0;
            double overflowPenalty = stack.getCount() > availableCapacity ? 1.25 : 0.0;
            double capacityPressure = availableCapacity <= 16 ? 1.4 : 0.0;

            double score = distance + turnPenalty + verticalPenalty
                    + overflowPenalty + capacityPressure - stackValue - sandPriority;
            double proximityUtility = 1.0 - Math.max(0.0, Math.min(1.0, distance / Math.max(1.0, radius)));
            double quantityUtility = Math.max(0.0, Math.min(1.0, usefulCount / 64.0));
            double capacityUtility = Math.max(0.0, Math.min(1.0,
                    (double) availableCapacity / Math.max(1, stack.getMaxCount())));
            double sandUtility = stack.isOf(Items.SAND) ? 1.0 : 0.35;
            ranked.add(new ItemCandidate(item, score, proximityUtility, quantityUtility,
                    capacityUtility, sandUtility));
        }

        ranked.sort(Comparator.comparingDouble(candidate -> candidate.baseScore));
        int limit = Math.min(config.itemCandidateLimit, ranked.size());
        if (limit == 0) return null;

        List<Vec3d> goals = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            ItemEntity item = ranked.get(i).item;
            goals.add(new Vec3d(item.getX(), item.getY(), item.getZ()));
        }
        List<Double> routeCosts = getMultiTargetPathCosts(client, goals, 0.35);

        ItemEntity best = null;
        double bestScore = Double.MAX_VALUE;
        double bestBrainScore = -Double.MAX_VALUE;
        SandBrain.ItemFeatures bestFeatures = null;
        for (int i = 0; i < limit; i++) {
            ItemCandidate candidate = ranked.get(i);
            double routeCost = routeCosts.get(i);
            if (!Double.isFinite(routeCost)) continue;
            double score = candidate.baseScore + routeCost * 0.35;
            if (config.sandBrainEnabled) {
                double routeUtility = 1.0 - Math.max(0.0, Math.min(1.0, routeCost / Math.max(1.0, radius * 2.0)));
                SandBrain.ItemFeatures features = new SandBrain.ItemFeatures(
                        candidate.proximityUtility, routeUtility, candidate.quantityUtility,
                        candidate.capacityUtility, candidate.sandUtility);
                double learned = sandBrain.scoreItem(features);
                double heuristic = 1.0 / (1.0 + Math.max(0.0, score));
                double combined = learned * 0.85 + heuristic * 0.15;
                if (combined > bestBrainScore) {
                    bestBrainScore = combined;
                    best = candidate.item;
                    bestFeatures = features;
                }
            } else if (score < bestScore) {
                bestScore = score;
                best = candidate.item;
            }
        }
        nextItemBrainFeatures = bestFeatures;
        return best;
    }

    private void handleSandFarming(MinecraftClient client) {
        ClientPlayerEntity player = client.player;

        releaseBrokenTarget(client);

        if (targetSand == null) {
            if (scanTicks > 0) {
                scanTicks--;
                stopMovement(client);
                return;
            }
            scanTicks = Math.min(config.scanIntervalTicks, FAST_TARGET_RESCAN_TICKS);
            long scanStartedAt = System.nanoTime();
            targetSand = findNearestSand(client);
            if (targetSand != null) {
                targetSelectedAtMillis = System.currentTimeMillis();
                targetApproachAtMillis = 0L;
            }
            if (config.performanceMonitorEnabled) recordScanTime(System.nanoTime() - scanStartedAt);
            if (targetSand == null) {
                stopMining(client);
                stopMovement(client);
                if (sandCacheScanActive) {
                    scanTicks = 1;
                    return;
                }
                if (!pendingBreaks.isEmpty()) {
                    scanTicks = 1;
                    return;
                }
                if (hasTemporarilyBlockedSand(client)) {
                    // Every currently known block has a temporary failure cooldown.
                    // Wait for those short cooldowns instead of starting an unnecessary RTP.
                    scanTicks = 10;
                    return;
                }
                triggerRtp(client, "Kein Sand in Reichweite");
                return;
            }
            sandAimFailureTicks = 0;
        }

        // Interaction reach is measured from the eyes, not from the feet.
        double distance = player.getEyePos().distanceTo(targetSand.toCenterPos());
        double effectiveMiningRange = config.miningRange;
        if (client.interactionManager != null) {
            effectiveMiningRange = Math.min(effectiveMiningRange,
                    Math.max(1.0, player.getBlockInteractionRange() - 0.35));
        }

        if (distance <= effectiveMiningRange) {
            // Capture approach time separately from the time spent breaking the block.
            if (targetApproachAtMillis == 0L) targetApproachAtMillis = System.currentTimeMillis();
            // Do not run anti-stuck while the player is already at a mining position.
            sandStuckTicks = 0;
            lastSandDistance = distance;
            stuckRecoveryCount = 0;
        } else if (distance < lastSandDistance - 0.1) {
            lastSandDistance = distance;
            sandStuckTicks = 0;
            stuckRecoveryCount = 0;
        } else {
            sandStuckTicks++;
        }

        if (sandStuckTicks > config.maxStuckTicks) {
            if (config.antiStuckEnabled) {
                handleStuckRecovery(client, "Sand-Ziel");
            } else {
                stopMining(client);
                if (targetSand != null) sandCache.remove(targetSand);
                targetSand = null;
                sandStuckTicks = 0;
                lastSandDistance = Double.MAX_VALUE;
                clearPath();
                stopMovement(client);
            }
            return;
        }

        if (distance <= effectiveMiningRange) {
            stopMovement(client);
            // Do not issue block-breaking actions while airborne or touching water.
            if (!canMineInNormalGroundState(player)) {
                stopMining(client);
                return;
            }
            if (!selectBestShovel(player)) {
                handleMissingShovel(client, "Keine Schaufel in der Hotbar");
                return;
            }

            // Snow layers directly above a sand block are a separate mine target.
            // Clear the cover first, then the next tick naturally resumes on the sand.
            BlockPos snowCover = findSnowCover(client, targetSand);
            BlockPos aimTarget = snowCover != null ? snowCover : targetSand;
            boolean aligned = turnTowardBlock(player, aimTarget);
            boolean crosshairOnTarget = player.raycast(player.getBlockInteractionRange(), 1.0f, false)
                    instanceof BlockHitResult early && early.getBlockPos().equals(aimTarget);
            if (!aligned && !crosshairOnTarget) {
                // Preserve an already-running interaction while the view finishes aligning.
                if (miningTarget != null) stopMining(client);
                return;
            }

            if (client.interactionManager != null) {
                var raycast = player.raycast(player.getBlockInteractionRange(), 1.0f, false);
                if (!(raycast instanceof BlockHitResult blockHit)) {
                    if (miningTarget != null) stopMining(client);
                    if (++sandAimFailureTicks >= MAX_SAND_AIM_FAILURES) {
                        skipUnhittableSandTarget(client);
                    }
                    return;
                }

                BlockPos blockToMine = blockHit.getBlockPos();
                BlockState hitState = client.world.getBlockState(blockToMine);
                boolean hitSandTarget = blockToMine.equals(targetSand);
                boolean hitSnowCover = snowCover != null && blockToMine.equals(snowCover)
                        && hitState.isOf(Blocks.SNOW);
                boolean hitClearableFoliage = config.clearFoliageEnabled
                        && isClearableFoliage(hitState);

                if (!hitSandTarget && !hitSnowCover && !hitClearableFoliage) {
                    if (client.world.getBlockState(blockToMine).isOf(Blocks.SAND)) {
                        // End an interaction with the previous block before
                        // changing the selected target to this verified sand block.
                        if (!blockToMine.equals(miningTarget)) stopMining(client);
                        targetSand = blockToMine.toImmutable();
                        targetSelectedAtMillis = System.currentTimeMillis();
                        targetApproachAtMillis = 0L;
                        if (!sandCache.contains(targetSand)) sandCache.add(targetSand);
                        sandAimFailureTicks = 0;
                    } else {
                        stopMining(client);
                        sandAimFailureTicks++;
                        if (sandAimFailureTicks >= MAX_SAND_AIM_FAILURES) {
                            skipUnhittableSandTarget(client);
                        } else {
                            double closerRange = Math.max(1.0,
                                    Math.min(effectiveMiningRange - 0.75, distance - 0.25));
                            walkToPoint(client, targetSand.toCenterPos(), closerRange);
                        }
                    }
                    return;
                }

                if (!canBreakBlockNormally(client, player, blockToMine, hitState)) {
                    skipUnavailableSandTarget(client);
                    return;
                }

                sandAimFailureTicks = 0;
                boolean hasMiningTool = hitClearableFoliage
                        ? selectBestFoliageTool(player) : selectBestShovel(player);
                if (!hasMiningTool) {
                    if (miningTarget != null) stopMining(client);
                    handleMissingShovel(client, hitClearableFoliage
                            ? "Keine passende Schaufel/Schere für das Hindernis"
                            : "Keine Schaufel in der Hotbar");
                    return;
                }
                if (!blockToMine.equals(miningTarget)) {
                    // Finish the previous target's interaction before starting
                    // another block. This prevents a stale break action from being
                    // sent for a position the server has already changed to air.
                    if (miningTarget != null) stopMining(client);
                    miningTargetInitialColumnCount = hitSandTarget
                            ? sandColumnHeight(client.world, targetSand) : 0;
                    if (!client.interactionManager.attackBlock(blockToMine, blockHit.getSide())) {
                        miningTargetInitialColumnCount = 0;
                        skipUnavailableSandTarget(client);
                        return;
                    }
                    miningTarget = blockToMine.toImmutable();
                }
                client.interactionManager.updateBlockBreakingProgress(blockToMine, blockHit.getSide());
                releaseBrokenTarget(client);
            }
        } else {
            stopMining(client);
            if (distance <= effectiveMiningRange + 3.0) easePitchToward(player, targetSand);
            walkToPoint(client, targetSand.toCenterPos(), effectiveMiningRange);
        }
    }

    private boolean canMineInNormalGroundState(ClientPlayerEntity player) {
        return player.isOnGround() && !player.isTouchingWater()
                && !player.isSubmergedInWater() && !player.isSwimming();
    }

    private boolean canBreakBlockNormally(MinecraftClient client, ClientPlayerEntity player,
                                           BlockPos pos, BlockState blockState) {
        if (client.interactionManager == null || blockState.isAir()) return false;
        if (blockState.getHardness(client.world, pos) < 0.0f) return false;
        return !player.isBlockBreakingRestricted(
                client.world, pos, client.interactionManager.getCurrentGameMode());
    }

    private void skipUnavailableSandTarget(MinecraftClient client) {
        BlockPos failedTarget = targetSand;
        if (failedTarget != null) markSandTargetFailed(client, failedTarget, 80);
        targetSand = null;
        targetSelectedAtMillis = 0L;
        targetApproachAtMillis = 0L;
        sandAimFailureTicks = 0;
        clearPath();
        stopMining(client);
        stopMovement(client);
        scanTicks = 0;
    }

    private void skipUnhittableSandTarget(MinecraftClient client) {
        BlockPos failedTarget = targetSand;
        if (failedTarget != null) {
            // Cool down this target and record a failed attempt so the next scan
            // can choose another reachable block instead of looping on the same one.
            markSandTargetFailed(client, failedTarget, FAILED_SAND_TARGET_COOLDOWN_TICKS);
        }
        targetSand = null;
        targetSelectedAtMillis = 0L;
        targetApproachAtMillis = 0L;
        sandAimFailureTicks = 0;
        sandStuckTicks = 0;
        lastSandDistance = Double.MAX_VALUE;
        clearPath();
        stopMining(client);
        stopMovement(client);
        scanTicks = 0;
    }

    private void releaseBrokenTarget(MinecraftClient client) {
        if (targetSand == null || client.world.getBlockState(targetSand).isOf(Blocks.SAND)) return;

        BlockPos broken = targetSand.toImmutable();
        if (broken.equals(miningTarget)) {
            long now = System.currentTimeMillis();
            boolean hasFeatures = broken.equals(activeSandBrainTarget);
            PendingBreak previous = pendingBreaks.put(broken, new PendingBreak(
                    Math.max(1, miningTargetInitialColumnCount),
                    hasFeatures ? activeSandBrainFeatures : null,
                    activeToolBrainFeatures,
                    targetApproachAtMillis > 0L
                            ? Math.max(0L, targetApproachAtMillis - targetSelectedAtMillis) : -1L,
                    Math.max(0L, now - targetSelectedAtMillis)));
            // A duplicate position means it was mined again before its old entry settled.
            if (previous != null) confirmBreak(client, broken, previous);
            if (hasFeatures) {
                activeSandBrainTarget = null;
                activeSandBrainFeatures = null;
            }
            activeToolBrainFeatures = null;
            lastMinedSandPos = broken;
        }

        // The target has disappeared locally. End any remaining interaction now
        // rather than carrying a finished block position into the next target.
        stopMining(client);
        targetSand = null;
        targetSelectedAtMillis = 0L;
        targetApproachAtMillis = 0L;
        sandAimFailureTicks = 0;
        sandStuckTicks = 0;
        lastSandDistance = Double.MAX_VALUE;
        clearPath();
        scanTicks = 0;
    }

    private void processPendingBreaks(MinecraftClient client) {
        var iterator = pendingBreaks.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            BlockPos pos = entry.getKey();
            PendingBreak pending = entry.getValue();
            pending.ticks++;

            int falling = countFallingBlocks(client.world, pos);
            if (falling > 0 && pending.ticks < 40) continue;

            boolean stillSand = client.world.getBlockState(pos).isOf(Blocks.SAND);
            int currentColumn = sandColumnHeight(client.world, pos);
            if (stillSand && currentColumn >= pending.columnCount) {
                iterator.remove();
                handleRollback(client, pos, pending);
                return;
            }
            if (pending.ticks >= BREAK_CONFIRMATION_TICKS) {
                iterator.remove();
                confirmBreak(client, pos, pending);
            }
        }
    }

    private void confirmBreak(MinecraftClient client, BlockPos pos, PendingBreak pending) {
        statSand++;
        sessionSand++;
        minedSinceLastPickupSweep++;
        metrics.confirmed(System.nanoTime());
        metrics.approach(pending.approachMillis);
        recordRegionOutcome(client, pos, true, pending.approachMillis);

        if (config.sandBrainEnabled) {
            double reward = Math.max(-0.5, Math.min(1.0,
                    1.0 - (pending.cycleMillis - 1_000L) / 2_000.0));
            if (pending.features != null) sandBrain.observe(pending.features, reward);
            if (pending.toolFeatures != null) sandBrain.observeTool(pending.toolFeatures, true);
        }

        rollbackAttempts.remove(pos);
        stuckRecoveryCount = 0;
        checkAchievements(client);
        lastMinedSandPos = pos.toImmutable();
        refreshSandNeighborhood(client, pos, 5);
    }

    private void handleRollback(MinecraftClient client, BlockPos pos, PendingBreak pending) {
        int attempts = rollbackAttempts.merge(pos.toImmutable(), 1, Integer::sum);
        int retryCooldown = Math.min(20, 6 + attempts * 4);

        if (config.sandBrainEnabled && pending.features != null) {
            sandBrain.observe(pending.features, -1.0);
        }

        if (attempts >= 3) {
            markSandTargetFailed(client, pos, FAILED_SAND_TARGET_COOLDOWN_TICKS);
            rollbackAttempts.remove(pos);
            sendMessage(client, "§eSand-Ziel nach wiederholtem Server-Rollback übersprungen");
        } else {
            recordRegionOutcome(client, pos, false);
            blockedSandTargets.put(pos.toImmutable(), retryCooldown);
            if (client.world.getBlockState(pos).isOf(Blocks.SAND) && !sandCache.contains(pos)) {
                sandCache.add(pos.toImmutable());
            }
        }

        // A late rollback must never stop or overwrite a different target that is
        // already being mined. The failed coordinate is cooled down independently.
    }

    private int countFallingBlocks(World world, BlockPos base) {
        Box column = new Box(base.getX(), base.getY(), base.getZ(),
                base.getX() + 1, base.getY() + 8, base.getZ() + 1);
        return world.getEntitiesByClass(FallingBlockEntity.class, column, Entity::isAlive).size();
    }

    private int sandColumnHeight(World world, BlockPos base) {
        return countSandColumn(world, base) + countFallingBlocks(world, base);
    }

    // Pending breaks temporarily reserve their vertical column while sand settles.
    private boolean hasPendingBreakBelow(BlockPos candidate) {
        int candidateY = candidate.getY();
        for (BlockPos pending : pendingBreaks.keySet()) {
            int verticalGap = candidateY - pending.getY();
            if (pending.getX() == candidate.getX()
                    && pending.getZ() == candidate.getZ()
                    && verticalGap >= 0 && verticalGap <= 8) return true;
        }
        return false;
    }

    // Fast path: visible, already-reachable sand should not require route ranking or A*.
    private BlockPos findDirectTarget(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        activeSandBrainTarget = null;
        activeSandBrainFeatures = null;
        double reach = Math.min(config.miningRange,
                Math.max(1.0, player.getBlockInteractionRange() - 0.35));
        Vec3d eye = player.getEyePos();
        BlockPos feet = player.getBlockPos();
        int range = (int) Math.ceil(reach);
        BlockPos.Mutable pos = new BlockPos.Mutable();
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;

        for (int dx = -range; dx <= range; dx++) {
            for (int dz = -range; dz <= range; dz++) {
                for (int dy = -range; dy <= range; dy++) {
                    pos.set(feet.getX() + dx, (int) Math.floor(eye.y) + dy, feet.getZ() + dz);
                    if (!client.world.getBlockState(pos).isOf(Blocks.SAND)) continue;
                    if (blockedSandTargets.containsKey(pos) || hasPendingBreakBelow(pos)) continue;

                    // Never mine the block directly supporting the player's feet.
                    if (pos.getX() == feet.getX() && pos.getZ() == feet.getZ()
                            && pos.getY() < feet.getY()) continue;

                    double x = pos.getX() + 0.5 - eye.x;
                    double y = pos.getY() + 0.5 - eye.y;
                    double z = pos.getZ() + 0.5 - eye.z;
                    double distance = Math.sqrt(x * x + y * y + z * z);
                    if (distance < 0.001 || distance > reach) continue;

                    float yaw = (float) Math.toDegrees(Math.atan2(-x, z));
                    float pitch = (float) Math.toDegrees(Math.asin(-y / distance));
                    double score = distance * 0.35
                            + Math.abs(normalizeAngle(yaw - player.getYaw())) / 60.0
                            + Math.abs(pitch - player.getPitch()) / 90.0;
                    if (pos.getY() < feet.getY() - 1) score += 2.0;
                    if (lastMinedSandPos != null
                            && lastMinedSandPos.getSquaredDistance(pos) <= 2.0) score -= 0.4;
                    if (score >= bestScore) continue;

                    BlockPos found = pos.toImmutable();
                    score += getRegionLearningPenalty(client, found) * 0.25;
                    if (score >= bestScore || !canSeeSandBlock(client, found)) continue;
                    bestScore = score;
                    best = found;
                }
            }
        }

        if (best != null && config.sandBrainEnabled) {
            int neighbors = 0;
            for (Direction side : Direction.Type.HORIZONTAL) {
                if (client.world.getBlockState(best.offset(side)).isOf(Blocks.SAND)) neighbors++;
            }
            double penalty = getRegionLearningPenalty(client, best);
            activeSandBrainTarget = best;
            activeSandBrainFeatures = new SandBrain.Features(
                    1.0 - eye.distanceTo(best.toCenterPos()) / Math.max(1.0, config.sandSearchRadius),
                    1.0,
                    (Math.min(8, countSandColumn(client.world, best)) - 1) / 7.0,
                    neighbors / 4.0,
                    1.0 - (penalty + 2.5) / 10.0,
                    1.0);
        } else if (best == null) {
            activeSandBrainTarget = null;
            activeSandBrainFeatures = null;
        }
        return best;
    }

    private BlockPos findNearestSand(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        BlockPos origin = player.getBlockPos();
        int radius = config.sandSearchRadius;
        boolean moved = sandCacheCenter == null
                || Math.abs(origin.getX() - sandCacheCenter.getX()) > Math.max(4, radius / 2)
                || Math.abs(origin.getZ() - sandCacheCenter.getZ()) > Math.max(4, radius / 2);
        if (!sandCacheBuilt || sandCacheAge <= 0 || moved) {
            refreshSandCache(client, origin);
        }
        if (sandCacheAge > 0) sandCacheAge--;

        BlockPos direct = findDirectTarget(client);
        if (direct != null) return direct;

        // Build a utility-ranked shortlist. Sand columns and nearby clusters have
        // higher yield per trip, while visibility and learned route outcomes keep
        // the planner grounded in reachable, previously reliable locations.
        int shortlistLimit = Math.max(24, config.routeCandidateLimit * 5);
        PriorityQueue<SandCandidate> candidates = new PriorityQueue<>(shortlistLimit,
                Comparator.comparingDouble((SandCandidate candidate) -> candidate.baseScore).reversed());
        double reach = player.getBlockInteractionRange();
        BlockPos playerFeet = player.getBlockPos();
        Map<Long, Double> regionPenalties = new HashMap<>();

        var iterator = sandCache.iterator();
        while (iterator.hasNext()) {
            BlockPos candidate = iterator.next();
            if (!client.world.getBlockState(candidate).isOf(Blocks.SAND)) {
                iterator.remove();
                continue;
            }
            if (blockedSandTargets.containsKey(candidate) || hasPendingBreakBelow(candidate)) continue;
            // Do not remove the sand column that currently supports the player.
            if (candidate.getX() == playerFeet.getX()
                    && candidate.getZ() == playerFeet.getZ()
                    && candidate.getY() < playerFeet.getY()) continue;

            Vec3d toCandidate = candidate.toCenterPos().subtract(player.getEyePos());
            double distance = toCandidate.length();
            float candidateYaw = (float) Math.toDegrees(Math.atan2(-toCandidate.x, toCandidate.z));
            double turnPenalty = Math.abs(normalizeAngle(candidateYaw - player.getYaw())) / 180.0 * 4.0;
            double verticalPenalty = Math.abs(toCandidate.y) * 0.35;
            long regionKey = BlockPos.asLong(candidate.getX() >> 3,
                    candidate.getY() >> 3, candidate.getZ() >> 3);
            double learnedPenalty = regionPenalties.computeIfAbsent(regionKey,
                    ignored -> getRegionLearningPenalty(client, candidate));

            // A taller column yields more sand without requiring another approach.
            int columnCount = Math.min(8, getCachedSandColumnCount(client.world, candidate));
            double columnBonus = Math.max(0, columnCount - 1) * 0.35;

            // Continue within the recently productive patch. The bonus fades with
            // horizontal distance and slightly favors the same vertical column,
            // without overriding a clearly better route or yield elsewhere.
            double continuityBonus = 0.0;
            if (lastMinedSandPos != null) {
                int dx = candidate.getX() - lastMinedSandPos.getX();
                int dy = Math.abs(candidate.getY() - lastMinedSandPos.getY());
                int dz = candidate.getZ() - lastMinedSandPos.getZ();
                double horizontalDistance = Math.sqrt(dx * dx + dz * dz);
                if (horizontalDistance <= config.sandClusterRadius && dy <= 4) {
                    double locality = 1.0 - horizontalDistance / (config.sandClusterRadius + 1.0);
                    continuityBonus = 0.4 + locality * 0.9;
                    if (dx == 0 && dz == 0) continuityBonus += 0.35;
                    if (horizontalDistance <= 1.5 && dy <= 1) continuityBonus += 0.25;
                }
            }

            double score = distance + turnPenalty + verticalPenalty + learnedPenalty
                    - columnBonus - continuityBonus;
            double proximityUtility = 1.0 - Math.max(0.0, Math.min(1.0, distance / Math.max(1.0, radius)));
            double yieldUtility = (columnCount - 1) / 7.0;
            double reliabilityUtility = 1.0
                    - Math.max(0.0, Math.min(1.0, (learnedPenalty + 2.5) / 10.0));
            SandCandidate scored = new SandCandidate(candidate, score,
                    proximityUtility, yieldUtility, reliabilityUtility);
            if (candidates.size() < shortlistLimit) {
                candidates.add(scored);
            } else if (score < candidates.peek().baseScore) {
                candidates.poll();
                candidates.add(scored);
            }
        }

        // Keep only the best utility-ranked candidates. A bounded heap avoids sorting
        // every cached sand block when a large region contains thousands of candidates.
        List<SandCandidate> shortlist = new ArrayList<>(candidates);
        shortlist.sort(Comparator.comparingDouble(candidate -> candidate.baseScore));

        int clusterChecks = shortlist.size();
        List<SandCandidate> clusterRanked = new ArrayList<>(clusterChecks);
        int clusterRadiusSquared = config.sandClusterRadius * config.sandClusterRadius;
        for (int i = 0; i < clusterChecks; i++) {
            SandCandidate candidate = shortlist.get(i);
            int neighbors = 0;
            int closeNeighbors = 0;
            BlockPos.Mutable neighborPos = new BlockPos.Mutable();

            // Count nearby cached blocks by bounded coordinate lookups. This keeps
            // cluster scoring proportional to the configured neighborhood rather
            // than scanning the full sand cache for every shortlist entry.
            neighborScan:
            for (int dy = -4; dy <= 4; dy++) {
                for (int dx = -config.sandClusterRadius; dx <= config.sandClusterRadius; dx++) {
                    for (int dz = -config.sandClusterRadius; dz <= config.sandClusterRadius; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        if (dx * dx + dz * dz > clusterRadiusSquared) continue;

                        neighborPos.set(candidate.pos.getX() + dx,
                                candidate.pos.getY() + dy,
                                candidate.pos.getZ() + dz);
                        if (!sandCache.contains(neighborPos)) continue;

                        neighbors++;
                        if (Math.abs(dx) <= 1 && Math.abs(dy) <= 1 && Math.abs(dz) <= 1) {
                            closeNeighbors++;
                        }
                        if (neighbors >= 5 && closeNeighbors >= 5) break neighborScan;
                    }
                }
            }

            // Immediate neighbors receive an extra bonus: a compact patch is more
            // useful than the same number of scattered blocks across the radius.
            double clusterBonus = Math.min(5, neighbors) * config.sandClusterBonus
                    + Math.min(5, closeNeighbors) * 0.20;
            boolean visible = player.getEyePos().distanceTo(candidate.pos.toCenterPos()) <= reach
                    && canSeeSandBlock(client, candidate.pos);
            double visibilityBonus = visible ? 1.5 : 0.0;
            clusterRanked.add(new SandCandidate(candidate.pos,
                    candidate.baseScore - clusterBonus - visibilityBonus,
                    candidate.proximityUtility, candidate.yieldUtility,
                    candidate.reliabilityUtility, Math.min(5, neighbors) / 5.0,
                    visible ? 1.0 : 0.0));
        }

        clusterRanked.sort(Comparator.comparingDouble(candidate -> candidate.baseScore));

        BlockPos chosen = null;
        double chosenRouteScore = Double.MAX_VALUE;
        double chosenBrainScore = -Double.MAX_VALUE;
        SandBrain.Features chosenFeatures = null;
        int checked = Math.min(config.routeCandidateLimit, clusterRanked.size());
        List<Vec3d> routeTargets = new ArrayList<>(checked);
        for (int i = 0; i < checked; i++) {
            routeTargets.add(clusterRanked.get(i).pos.toCenterPos());
        }

        // One bounded multi-goal traversal provides route costs for every shortlist candidate.
        List<Double> routeCosts = getMultiTargetPathCosts(client, routeTargets, config.miningRange);
        for (int i = 0; i < checked; i++) {
            SandCandidate candidate = clusterRanked.get(i);
            double routeCost = routeCosts.get(i);
            double eyeDistance = player.getEyePos().distanceTo(candidate.pos.toCenterPos());
            boolean directlyReachable = eyeDistance <= reach && canSeeSandBlock(client, candidate.pos);
            if (directlyReachable) routeCost = 0.0;
            if (!Double.isFinite(routeCost)) {
                // A missing path is not a confirmed mining failure; cool it down briefly.
                blockedSandTargets.put(candidate.pos.toImmutable(), 80);
                continue;
            }

            double routeScore = candidate.baseScore + routeCost * 0.30;
            if (config.sandBrainEnabled) {
                double routeUtility = 1.0 - Math.max(0.0, Math.min(1.0,
                        routeCost / Math.max(8.0, radius * 2.0)));
                SandBrain.Features features = new SandBrain.Features(
                        candidate.proximityUtility,
                        routeUtility,
                        candidate.yieldUtility,
                        candidate.clusterUtility,
                        candidate.reliabilityUtility,
                        candidate.visibilityUtility);
                double learnedUtility = sandBrain.score(features);
                // Keep a small deterministic heuristic component as a safe fallback.
                double heuristicUtility = 1.0 / (1.0 + Math.max(0.0, routeScore));
                double combinedUtility = learnedUtility * 0.85 + heuristicUtility * 0.15;
                if (combinedUtility > chosenBrainScore) {
                    chosenBrainScore = combinedUtility;
                    chosen = candidate.pos;
                    chosenFeatures = features;
                }
            } else if (routeScore < chosenRouteScore) {
                chosenRouteScore = routeScore;
                chosen = candidate.pos;
            }
        }

        activeSandBrainTarget = config.sandBrainEnabled && chosen != null ? chosen.toImmutable() : null;
        activeSandBrainFeatures = config.sandBrainEnabled ? chosenFeatures : null;
        return chosen;
    }
    private double getMiningApproachPathCost(MinecraftClient client, BlockPos sandPos) {
        ClientPlayerEntity player = client.player;
        double eyeDistance = player.getEyePos().distanceTo(sandPos.toCenterPos());
        if (eyeDistance <= player.getBlockInteractionRange() && canSeeSandBlock(client, sandPos)) return 0.0;

        BlockPos standPosition = findStandPosition(client, sandPos.toCenterPos(), config.miningRange);
        if (standPosition == null) return Double.POSITIVE_INFINITY;
        BlockPos currentPosition = player.getBlockPos();
        if (currentPosition.equals(standPosition)) return 0.0;

        List<BlockPos> path = findPath(client, currentPosition, standPosition);
        if (path.isEmpty()) return Double.POSITIVE_INFINITY;
        return path.size();
    }


    private List<Double> getMultiTargetPathCosts(MinecraftClient client,
                                                  List<Vec3d> targetPositions,
                                                  double stopRange) {
        ClientPlayerEntity player = client.player;
        List<Double> results = new ArrayList<>(targetPositions.size());
        if (!config.smartPathfindingEnabled) {
            for (Vec3d target : targetPositions) {
                results.add(Math.hypot(target.x - player.getX(), target.z - player.getZ()));
            }
            return results;
        }

        BlockPos start = player.getBlockPos();
        Map<BlockPos, List<Integer>> goalIndexes = new HashMap<>();
        for (int i = 0; i < targetPositions.size(); i++) {
            Vec3d target = targetPositions.get(i);
            BlockPos stand = findStandPosition(client, target, stopRange);
            if (stand == null) {
                results.add(Double.POSITIVE_INFINITY);
                continue;
            }
            if (stand.equals(start)) {
                results.add(0.0);
                continue;
            }
            results.add(Double.POSITIVE_INFINITY);
            goalIndexes.computeIfAbsent(stand, ignored -> new ArrayList<>()).add(i);
        }
        if (goalIndexes.isEmpty()) return results;

        PriorityQueue<PathNode> open = new PriorityQueue<>(Comparator.comparingDouble(node -> node.score));
        Map<BlockPos, Double> costs = new HashMap<>();
        Map<BlockPos, Boolean> walkableCache = new HashMap<>();
        Set<BlockPos> closed = new HashSet<>();
        Set<BlockPos> remainingGoals = new HashSet<>(goalIndexes.keySet());
        open.add(new PathNode(start, 0.0, 0.0));
        costs.put(start, 0.0);

        int visited = 0;
        int[][] directions = {
                {1, 0}, {-1, 0}, {0, 1}, {0, -1},
                {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
        };
        while (!open.isEmpty() && visited < config.pathfindingMaxNodes && !remainingGoals.isEmpty()) {
            PathNode current = open.poll();
            if (!closed.add(current.pos)) continue;
            visited++;

            List<Integer> reached = goalIndexes.get(current.pos);
            if (reached != null) {
                for (int index : reached) results.set(index, current.cost);
                remainingGoals.remove(current.pos);
                if (remainingGoals.isEmpty()) break;
            }

            for (int[] direction : directions) {
                boolean diagonal = direction[0] != 0 && direction[1] != 0;
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos next = current.pos.add(direction[0], dy, direction[1]);
                    if (diagonal) {
                        BlockPos sideX = current.pos.add(direction[0], dy, 0);
                        BlockPos sideZ = current.pos.add(0, dy, direction[1]);
                        if (!isPathNodeCached(client, sideX, walkableCache)
                                || !isPathNodeCached(client, sideZ, walkableCache)) continue;
                    }
                    if (Math.abs(next.getY() - start.getY()) > 4
                            || Math.abs(next.getX() - start.getX()) > 32
                            || Math.abs(next.getZ() - start.getZ()) > 32
                            || closed.contains(next)
                            || (!goalIndexes.containsKey(next)
                                && !isPathNodeCached(client, next, walkableCache))) continue;

                    double stepCost = (diagonal ? Math.sqrt(2.0) : 1.0) + Math.abs(dy) * 0.65;
                    double newCost = current.cost + stepCost;
                    if (newCost >= costs.getOrDefault(next, Double.MAX_VALUE)) continue;
                    costs.put(next, newCost);
                    open.add(new PathNode(next, newCost, newCost));
                }
            }
        }
        return results;
    }

    private BlockPos findSnowCover(MinecraftClient client, BlockPos sandPos) {
        // Snow layers sit in the block cell immediately above the supporting sand.
        // Return only an actual snow-layer block; powder snow is intentionally not
        // treated as a shovel-breakable cover.
        BlockPos above = sandPos.up();
        return client.world.getBlockState(above).isOf(Blocks.SNOW) ? above : null;
    }

    private boolean canSeeSandBlock(MinecraftClient client, BlockPos pos) {
        ClientPlayerEntity player = client.player;
        BlockHitResult hit = client.world.raycast(new RaycastContext(
                player.getEyePos(), pos.toCenterPos(),
                RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE,
                player
        ));
        return hit.getBlockPos().equals(pos);
    }

    private int countSandColumn(World world, BlockPos base) {
        int count = 0;
        for (int y = base.getY(); y <= world.getTopYInclusive(); y++) {
            if (!world.getBlockState(new BlockPos(base.getX(), y, base.getZ())).isOf(Blocks.SAND)) break;
            count++;
        }
        return count;
    }

    private int getCachedSandColumnCount(World world, BlockPos base) {
        BlockPos key = base.toImmutable();
        Integer cached = sandColumnCountCache.get(key);
        if (cached != null) return cached;
        int count = countSandColumn(world, base);
        if (sandColumnCountCache.size() > 4096) sandColumnCountCache.clear();
        sandColumnCountCache.put(key, count);
        return count;
    }

    private void refreshSandNeighborhood(MinecraftClient client, BlockPos center, int radius) {
        sandColumnCountCache.keySet().removeIf(pos ->
                Math.abs(pos.getX() - center.getX()) <= radius
                        && Math.abs(pos.getZ() - center.getZ()) <= radius);
        sandCache.removeIf(pos -> Math.abs(pos.getX() - center.getX()) <= radius
                && Math.abs(pos.getZ() - center.getZ()) <= radius
                && Math.abs(pos.getY() - center.getY()) <= 4
                && !client.world.getBlockState(pos).isOf(Blocks.SAND));

        BlockPos.Mutable mutable = new BlockPos.Mutable();
        int minY = Math.max(center.getY() - 4, client.world.getBottomY());
        int maxY = Math.min(center.getY() + 4, client.world.getTopYInclusive());
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int y = minY; y <= maxY; y++) {
                    mutable.set(center.getX() + dx, y, center.getZ() + dz);
                    if (client.world.getBlockState(mutable).isOf(Blocks.SAND)) {
                        BlockPos found = mutable.toImmutable();
                        if (!sandCache.contains(found)) sandCache.add(found);
                    }
                }
            }
        }
    }

    private void refreshSandCache(MinecraftClient client, BlockPos origin) {
        if (sandCacheScanActive && origin.equals(sandCacheScanOrigin)) return;
        sandCacheScanActive = true;
        sandCacheScanOrigin = origin.toImmutable();
        sandCacheScanRadius = config.sandSearchRadius;
        sandCacheScanMinY = Math.max(origin.getY() - config.sandDepthBelow, client.world.getBottomY());
        sandCacheScanMaxY = Math.min(origin.getY() + config.sandDepthAbove, client.world.getTopYInclusive());
        sandCacheScanCursor = 0;
        sandCacheRebuild.clear();
    }

    private void tickSandCacheScan(MinecraftClient client) {
        if (!sandCacheScanActive || client.world == null) return;
        int width = sandCacheScanRadius * 2 + 1;
        int columnCount = width * width;
        int height = sandCacheScanMaxY - sandCacheScanMinY + 1;
        int total = columnCount * height;
        int processed = 0;
        BlockPos.Mutable mutable = new BlockPos.Mutable();

        while (sandCacheScanCursor < total && processed < config.sandScanBlocksPerTick) {
            int index = sandCacheScanCursor++;
            processed++;
            int yOffset = index / columnCount;
            int columnIndex = index % columnCount;
            int dx = columnIndex / width - sandCacheScanRadius;
            int dz = columnIndex % width - sandCacheScanRadius;
            if (dx * dx + dz * dz > sandCacheScanRadius * sandCacheScanRadius) continue;

            mutable.set(sandCacheScanOrigin.getX() + dx,
                    sandCacheScanMinY + yOffset,
                    sandCacheScanOrigin.getZ() + dz);
            if (client.world.getBlockState(mutable).isOf(Blocks.SAND)) {
                sandCacheRebuild.add(mutable.toImmutable());
            }
        }

        if (sandCacheScanCursor >= total) {
            sandCache.clear();
            sandCache.addAll(sandCacheRebuild);
            sandCacheRebuild.clear();
            sandCacheCenter = sandCacheScanOrigin;
            sandCacheAge = config.sandCacheRefreshTicks;
            sandCacheBuilt = true;
            sandCacheScanActive = false;
            sandColumnCountCache.clear();
            recordRegionScan(client, sandCacheScanOrigin, sandCache.size());
            scanTicks = 0;
        }
    }

    private void handleStuckRecovery(MinecraftClient client, String targetName) {
        stopMovement(client);
        stopMining(client);
        if (targetSand != null) {
            markSandTargetFailed(client, targetSand, FAILED_SAND_TARGET_COOLDOWN_TICKS);
        }
        targetSand = null;
        clearItemTarget();
        sandStuckTicks = 0;
        lastSandDistance = Double.MAX_VALUE;
        clearPath();
        stuckRecoveryCount++;

        if (stuckRecoveryCount <= config.antiStuckRecoveryAttempts) {
            pauseTicks = 12;
            sendMessage(client, "§eAnti-Stuck: unerreichbares Ziel übersprungen ("
                    + stuckRecoveryCount + "/" + config.antiStuckRecoveryAttempts + ") – " + targetName);
            return;
        }

        stuckRecoveryCount = 0;
        if (config.autoRtpEnabled) {
            triggerRtp(client, "Anti-Stuck: kein Fortschritt");
        } else {
            state = State.IDLE;
            saveStats();
            sendMessage(client, "§cAnti-Stuck: Farmen pausiert, weil kein Weg gefunden wurde");
        }
    }

    private void clearPath() {
        currentPath = List.of();
        pathGoal = null;
        pathAge = 0;
        pathIndex = 0;
        pathNoProgressTicks = 0;
        pathReplanCount = 0;
        lastWaypointDistance = Double.MAX_VALUE;
        standSearchTarget = null;
        standSearchPosition = null;
        standSearchStopRange = Double.NaN;
        standSearchAge = 0;
        movementYawTarget = Float.NaN;
        movementDistanceHint = 0.0;
    }

    private void walkToPoint(MinecraftClient client, Vec3d target, double stopRange) {
        ClientPlayerEntity player = client.player;
        if (!config.smartPathfindingEnabled) {
            movementDistanceHint = Math.hypot(target.x - player.getX(), target.z - player.getZ());
            walkTowardDirection(client, target.x - player.getX(), target.z - player.getZ());
            return;
        }

        BlockPos targetKey = new BlockPos(
                (int) Math.floor(target.x), (int) Math.floor(target.y), (int) Math.floor(target.z));
        boolean sameStandSearch = targetKey.equals(standSearchTarget)
                && Math.abs(stopRange - standSearchStopRange) < 0.01;
        BlockPos goal;
        if (sameStandSearch && standSearchPosition != null && isPathNode(client, standSearchPosition)) {
            // Keep a valid destination; repeatedly picking another one causes steering flips.
            goal = standSearchPosition;
        } else if (sameStandSearch && standSearchPosition == null && standSearchAge > 0) {
            standSearchAge--;
            goal = null;
        } else {
            goal = findStandPosition(client, target, stopRange);
            standSearchTarget = targetKey;
            standSearchStopRange = stopRange;
            standSearchPosition = goal;
            standSearchAge = Math.max(2, config.pathCacheTicks);
        }

        if (goal == null) {
            // No safe standing position was found. Do not blindly walk through
            // obstacles; let the stuck recovery logic choose another target.
            movementDistanceHint = 0.0;
            stopMovement(client);
            return;
        }

        boolean pathInvalidated = false;
        if (pathGoal != null && pathGoal.equals(goal) && !currentPath.isEmpty()) {
            BlockPos previous = player.getBlockPos();
            int checkEnd = Math.min(currentPath.size(), pathIndex + 3);
            for (int i = pathIndex; i < checkEnd; i++) {
                BlockPos waypoint = currentPath.get(i);
                if (!isPathNode(client, waypoint)
                        || (i > pathIndex && !isPathStepStillValid(client, previous, waypoint))) {
                    pathInvalidated = true;
                    break;
                }
                previous = waypoint;
            }
        }

        if (pathInvalidated) {
            currentPath = List.of();
            pathGoal = null;
            pathAge = 0;
            pathIndex = 0;
        }

        boolean strayed = pathIndex < currentPath.size()
                && currentPath.get(pathIndex).getSquaredDistance(player.getBlockPos()) > 64.0;
        if (pathGoal == null || !pathGoal.equals(goal) || strayed
                || (currentPath.isEmpty() ? pathAge <= 0 : pathIndex >= currentPath.size())) {
            currentPath = findPath(client, player.getBlockPos(), goal);
            pathGoal = goal;
            pathAge = currentPath.isEmpty() ? 3 : 0;
            pathIndex = 0;
        } else if (pathAge > 0) {
            pathAge--;
        }

        movementDistanceHint = remainingPathDistance(player);

        int previousPathIndex = pathIndex;
        while (pathIndex < currentPath.size()) {
            BlockPos waypoint = currentPath.get(pathIndex);
            double dx = waypoint.getX() + 0.5 - player.getX();
            double dz = waypoint.getZ() + 0.5 - player.getZ();
            if (dx * dx + dz * dz > 0.55 * 0.55) break;
            pathIndex++;
        }

        int playerY = player.getBlockPos().getY();
        if (pathIndex < currentPath.size() && currentPath.get(pathIndex).getY() == playerY) {
            int limit = Math.min(currentPath.size(), pathIndex + 7);
            for (int i = pathIndex + 1; i < limit; i++) {
                BlockPos ahead = currentPath.get(i);
                if (ahead.getY() != playerY || !hasClearLine(client, ahead)) break;
                pathIndex = i;
            }
        }

        if (pathIndex != previousPathIndex) {
            pathNoProgressTicks = 0;
            lastWaypointDistance = Double.MAX_VALUE;
            pathReplanCount = 0;
        }

        if (pathIndex >= currentPath.size()) {
            // An empty path is normal only when we already occupy the goal block.
            // Otherwise wait for a fresh path calculation instead of walking through walls.
            if (player.getBlockPos().equals(goal)) {
                walkTowardDirection(client, target.x - player.getX(), target.z - player.getZ());
            } else {
                stopMovement(client);
            }
            return;
        }

        BlockPos waypoint = currentPath.get(pathIndex);
        double waypointDx = waypoint.getX() + 0.5 - player.getX();
        double waypointDz = waypoint.getZ() + 0.5 - player.getZ();
        double waypointDistance = Math.hypot(waypointDx, waypointDz);
        float wantedYaw = (float) Math.toDegrees(Math.atan2(-waypointDx, waypointDz));
        boolean facingWaypoint = Math.abs(normalizeAngle(wantedYaw - player.getYaw())) <= 12.0f;

        if (facingWaypoint && lastWaypointDistance < Double.MAX_VALUE
                && waypointDistance >= lastWaypointDistance - 0.035) {
            pathNoProgressTicks++;
        } else {
            pathNoProgressTicks = 0;
        }
        lastWaypointDistance = waypointDistance;

        if (pathNoProgressTicks >= 36) {
            pathNoProgressTicks = 0;
            pathReplanCount++;
            currentPath = List.of();
            pathGoal = null;
            pathAge = 0;
            pathIndex = 0;
            lastWaypointDistance = Double.MAX_VALUE;
            stopMovement(client);

            if (pathReplanCount >= 2 && targetSand != null) {
                markSandTargetFailed(client, targetSand, FAILED_SAND_TARGET_COOLDOWN_TICKS);
                targetSand = null;
                targetSelectedAtMillis = 0L;
                targetApproachAtMillis = 0L;
                sandStuckTicks = 0;
                pathReplanCount = 0;
            }
            return;
        }

        walkTowardDirection(client, waypointDx, waypointDz);
    }

    private boolean hasClearLine(MinecraftClient client, BlockPos to) {
        ClientPlayerEntity player = client.player;
        double dx = to.getX() + 0.5 - player.getX();
        double dz = to.getZ() + 0.5 - player.getZ();
        double length = Math.hypot(dx, dz);
        if (length < 0.001) return true;

        int samples = (int) Math.ceil(length / 0.25);
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int i = 1; i <= samples; i++) {
            double t = (double) i / samples;
            // Check the centre and both sides of the player's horizontal hitbox.
            for (int edge = -1; edge <= 1; edge++) {
                double x = player.getX() + dx * t - dz / length * 0.35 * edge;
                double z = player.getZ() + dz * t + dx / length * 0.35 * edge;
                pos.set((int) Math.floor(x), to.getY(), (int) Math.floor(z));
                if (!isPassable(client.world, pos) || !isPassable(client.world, pos.up())
                        || !isSafeGround(client.world.getBlockState(pos.down()))
                        || isWater(client.world.getBlockState(pos))) return false;
            }
        }
        return true;
    }

    private boolean isPathStepStillValid(MinecraftClient client, BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        if (Math.abs(dx) > 1 || Math.abs(dz) > 1
                || Math.abs(to.getY() - from.getY()) > 1) return false;
        if (dx != 0 && dz != 0) {
            BlockPos sideX = new BlockPos(from.getX() + dx, to.getY(), from.getZ());
            BlockPos sideZ = new BlockPos(from.getX(), to.getY(), from.getZ() + dz);
            return isPathNode(client, sideX) && isPathNode(client, sideZ);
        }
        return true;
    }

    private double remainingPathDistance(ClientPlayerEntity player) {
        double distance = 0.0;
        double x = player.getX();
        double z = player.getZ();
        for (int i = pathIndex; i < currentPath.size(); i++) {
            BlockPos waypoint = currentPath.get(i);
            double nextX = waypoint.getX() + 0.5;
            double nextZ = waypoint.getZ() + 0.5;
            distance += Math.hypot(nextX - x, nextZ - z);
            x = nextX;
            z = nextZ;
        }
        return distance;
    }

    private BlockPos findStandPosition(MinecraftClient client, Vec3d target, double stopRange) {
        ClientPlayerEntity player = client.player;
        int centerX = (int) Math.floor(target.x);
        int centerY = (int) Math.floor(target.y) + 1;
        int centerZ = (int) Math.floor(target.z);
        int radius = Math.max(2, (int) Math.ceil(stopRange) + 2);
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -3; dy <= 2; dy++) {
                    BlockPos candidate = new BlockPos(centerX + dx, centerY + dy, centerZ + dz);
                    if (!isPathNode(client, candidate)) continue;
                    double targetDistance = candidate.toCenterPos().distanceTo(target);
                    boolean outsideMiningRange = stopRange >= 2.0
                            ? candidate.toCenterPos().add(0.0, 1.12, 0.0).distanceTo(target) > stopRange - 0.1
                            : targetDistance > stopRange + 1.0;
                    if (outsideMiningRange) continue;

                    double score = player.squaredDistanceTo(candidate.toCenterPos())
                            + targetDistance * targetDistance * 2.0;
                    if (score < bestScore) {
                        bestScore = score;
                        best = candidate;
                    }
                }
            }
        }
        return best;
    }

    private List<BlockPos> findPath(MinecraftClient client, BlockPos start, BlockPos goal) {
        if (start.equals(goal)) return List.of();
        PriorityQueue<PathNode> open = new PriorityQueue<>(
                Comparator.comparingDouble(node -> node.score));
        Map<BlockPos, Double> costs = new HashMap<>();
        Map<BlockPos, BlockPos> previous = new HashMap<>();
        Map<BlockPos, Boolean> walkableCache = new HashMap<>();
        Set<BlockPos> closed = new HashSet<>();
        open.add(new PathNode(start, 0.0, pathHeuristic(start, goal)));
        costs.put(start, 0.0);

        int visited = 0;
        int[][] directions = {
                {1, 0}, {-1, 0}, {0, 1}, {0, -1},
                {1, 1}, {1, -1}, {-1, 1}, {-1, -1}
        };
        while (!open.isEmpty() && visited < config.pathfindingMaxNodes) {
            PathNode current = open.poll();
            if (!closed.add(current.pos)) continue;
            visited++;
            if (current.pos.equals(goal)) {
                List<BlockPos> path = new ArrayList<>();
                BlockPos cursor = goal;
                while (previous.containsKey(cursor)) {
                    path.add(cursor);
                    cursor = previous.get(cursor);
                }
                java.util.Collections.reverse(path);
                return path;
            }

            for (int[] direction : directions) {
                boolean diagonal = direction[0] != 0 && direction[1] != 0;
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos next = current.pos.add(direction[0], dy, direction[1]);
                    if (diagonal) {
                        // Prevent corner-cutting: both adjoining side cells must
                        // be valid standing nodes at the same elevation change.
                        BlockPos sideX = current.pos.add(direction[0], dy, 0);
                        BlockPos sideZ = current.pos.add(0, dy, direction[1]);
                        if (!isPathNodeCached(client, sideX, walkableCache)
                                || !isPathNodeCached(client, sideZ, walkableCache)) continue;
                    }
                    if (Math.abs(next.getY() - start.getY()) > 4
                            || Math.abs(next.getX() - start.getX()) > 32
                            || Math.abs(next.getZ() - start.getZ()) > 32
                            || closed.contains(next)
                            || (!next.equals(goal) && !isPathNodeCached(client, next, walkableCache))) continue;

                    double stepCost = (diagonal ? Math.sqrt(2.0) : 1.0) + Math.abs(dy) * 0.65;
                    double newCost = current.cost + stepCost;
                    if (newCost >= costs.getOrDefault(next, Double.MAX_VALUE)) continue;
                    costs.put(next, newCost);
                    previous.put(next, current.pos);
                    open.add(new PathNode(next, newCost, newCost + pathHeuristic(next, goal)));
                }
            }
        }
        return List.of();
    }

    private double pathHeuristic(BlockPos from, BlockPos to) {
        int dx = Math.abs(from.getX() - to.getX());
        int dz = Math.abs(from.getZ() - to.getZ());
        int diagonal = Math.min(dx, dz);
        int straight = Math.max(dx, dz) - diagonal;
        // Octile distance matches diagonal movement cost; vertical cost stays
        // conservative so A* does not overestimate a possible route.
        return diagonal * Math.sqrt(2.0) + straight
                + Math.abs(from.getY() - to.getY()) * 0.65;
    }

    private boolean isPathNode(MinecraftClient client, BlockPos feet) {
        if (!isPassable(client.world, feet) || !isPassable(client.world, feet.up())) return false;
        BlockState ground = client.world.getBlockState(feet.down());
        return isSafeGround(ground) || isWater(ground);
    }

    private boolean isPathNodeCached(MinecraftClient client, BlockPos feet,
                                     Map<BlockPos, Boolean> cache) {
        BlockPos immutable = feet.toImmutable();
        return cache.computeIfAbsent(immutable, pos -> isPathNode(client, pos));
    }

    private void handleMissingShovel(MinecraftClient client, String reason) {
        stopMining(client);
        long now = System.currentTimeMillis();
        if (now - lastMissingShovelNoticeMillis >= 8_000L) {
            sendMessage(client, "§c" + reason + (config.pauseOnMissingShovel ? " – Mod pausiert" : " – warte auf Werkzeug"));
            lastMissingShovelNoticeMillis = now;
        }
        if (config.pauseOnMissingShovel) {
            state = State.IDLE; manuallyPaused = false; releaseAllKeys(client); saveStats();
        } else {
            targetSand = null; clearPath(); sandCacheBuilt = false; pauseTicks = Math.max(pauseTicks, 40);
        }
    }

    private boolean selectBestShovel(ClientPlayerEntity player) {
        int selectedSlot = player.getInventory().getSelectedSlot();
        activeToolBrainFeatures = null;
        if (!config.autoToolManagement) {
            ItemStack selected = player.getInventory().getStack(selectedSlot);
            if (shovelTier(selected) <= 0) return false;
            return !selected.isDamageable()
                    || selected.getMaxDamage() - selected.getDamage() > 0;
        }

        int safestSlot = -1;
        int safestRemainingDurability = -1;
        double bestScore = -Double.MAX_VALUE;
        int plannedReserve = Math.max(config.shovelDurabilityThreshold,
                config.shovelDurabilityReserve + getAdaptivePickupBatchSize(player));

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            int tier = shovelTier(stack);
            if (tier <= 0) continue;
            int remaining = stack.isDamageable()
                    ? stack.getMaxDamage() - stack.getDamage()
                    : Integer.MAX_VALUE;
            if (remaining <= plannedReserve) continue;
            double durabilityRatio = stack.isDamageable()
                    ? (double) remaining / stack.getMaxDamage() : 1.0;
            SandBrain.ToolFeatures toolFeatures = new SandBrain.ToolFeatures(
                    tier / 5.0, durabilityRatio,
                    Math.min(1.0, remaining / 500.0));
            double learnedPreference = config.sandBrainEnabled ? sandBrain.scoreTool(toolFeatures) : 0.0;
            // Tool tier remains the primary rule; learned preference only breaks same-tier ties.
            // PlayerEntity's vanilla mining-speed calculation includes Efficiency.
            // Ranking by it selects the genuinely faster shovel for sand.
            double score = getSandMiningSpeedForSlot(player, slot) * 10_000.0
                    + tier * 100.0 + durabilityRatio * 700.0
                    + learnedPreference * 299.0 + Math.min(remaining, 2_000);
            if (score > bestScore) {
                safestSlot = slot;
                safestRemainingDurability = remaining;
                bestScore = score;
                activeToolBrainFeatures = toolFeatures;
            }
        }

        if (safestSlot < 0) {
            double fallbackScore = -Double.MAX_VALUE;
            for (int slot = 0; slot < 9; slot++) {
                ItemStack stack = player.getInventory().getStack(slot);
                int tier = shovelTier(stack);
                if (tier <= 0) continue;
                int remaining = stack.isDamageable()
                        ? stack.getMaxDamage() - stack.getDamage()
                        : Integer.MAX_VALUE;
                double durabilityRatio = stack.isDamageable()
                        ? (double) remaining / stack.getMaxDamage() : 1.0;
                SandBrain.ToolFeatures toolFeatures = new SandBrain.ToolFeatures(
                        tier / 5.0, durabilityRatio, Math.min(1.0, remaining / 500.0));
                double learnedPreference = config.sandBrainEnabled
                        ? sandBrain.scoreTool(toolFeatures) : 0.0;
                // Even below the preferred reserve, favor tool tier before remaining durability.
                double score = getSandMiningSpeedForSlot(player, slot) * 10_000.0
                        + tier * 100.0 + durabilityRatio * 700.0
                        + learnedPreference * 299.0 + Math.min(remaining, 2_000);
                if (score > fallbackScore) {
                    fallbackScore = score;
                    safestSlot = slot;
                    safestRemainingDurability = remaining;
                    activeToolBrainFeatures = toolFeatures;
                }
            }
        }

        if (safestSlot < 0) return false;
        player.getInventory().setSelectedSlot(safestSlot);
        if (!config.sandBrainEnabled) activeToolBrainFeatures = null;
        return true;
    }

    private float getSandMiningSpeedForSlot(ClientPlayerEntity player, int slot) {
        int previousSlot = player.getInventory().getSelectedSlot();
        if (previousSlot != slot) player.getInventory().setSelectedSlot(slot);
        float speed = player.getBlockBreakingSpeed(Blocks.SAND.getDefaultState());
        if (previousSlot != slot) player.getInventory().setSelectedSlot(previousSlot);
        return Math.max(0.0f, speed);
    }

    private boolean selectBestFoliageTool(ClientPlayerEntity player) {
        activeToolBrainFeatures = null;
        if (config.autoToolManagement) {
            int bestSlot = -1;
            int bestRemaining = -1;
            for (int slot = 0; slot < 9; slot++) {
                ItemStack stack = player.getInventory().getStack(slot);
                if (!stack.isOf(Items.SHEARS)) continue;
                int remaining = stack.isDamageable()
                        ? stack.getMaxDamage() - stack.getDamage()
                        : Integer.MAX_VALUE;
                if (remaining > bestRemaining && remaining > 0) {
                    bestRemaining = remaining;
                    bestSlot = slot;
                }
            }
            if (bestSlot >= 0) {
                player.getInventory().setSelectedSlot(bestSlot);
                return true;
            }
        }
        // If no shears are available, use the normal shovel fallback rather than
        // getting stuck on a leaf block that is directly between the player and sand.
        return selectBestShovel(player);
    }

    private boolean isClearableFoliage(BlockState state) {
        return state.isIn(BlockTags.LEAVES)
                || state.isOf(Blocks.VINE)
                || state.isOf(Blocks.GLOW_LICHEN)
                || state.isOf(Blocks.SHORT_GRASS)
                || state.isOf(Blocks.TALL_GRASS)
                || state.isOf(Blocks.FERN)
                || state.isOf(Blocks.LARGE_FERN)
                || state.isOf(Blocks.DEAD_BUSH)
                || state.isOf(Blocks.SHORT_DRY_GRASS)
                || state.isOf(Blocks.TALL_DRY_GRASS);
    }

    private int shovelTier(ItemStack stack) {
        if (stack.isOf(Items.NETHERITE_SHOVEL)) return 5;
        if (stack.isOf(Items.DIAMOND_SHOVEL)) return 4;
        if (stack.isOf(Items.IRON_SHOVEL)) return 3;
        if (stack.isOf(Items.GOLDEN_SHOVEL) || stack.isOf(Items.STONE_SHOVEL)) return 2;
        if (stack.isOf(Items.WOODEN_SHOVEL)) return 1;
        return 0;
    }

    private float smoothTurnStep(float delta, float maxStep, float minStep, float gain) {
        if (Math.abs(delta) < 0.001f) return 0.0f;
        float magnitude = Math.min(maxStep, Math.max(minStep, Math.abs(delta) * gain));
        return Math.copySign(Math.min(Math.abs(delta), magnitude), delta);
    }

    private void easePitchToward(ClientPlayerEntity player, BlockPos pos) {
        Vec3d difference = Vec3d.ofCenter(pos).subtract(player.getEyePos());
        double length = difference.length();
        if (length < 0.001) return;
        float wanted = (float) Math.toDegrees(Math.asin(-difference.y / length));
        player.setPitch(player.getPitch()
                + smoothTurnStep(wanted - player.getPitch(), 8.5f, 0.65f, 0.34f));
    }

    private boolean turnTowardBlock(ClientPlayerEntity player, BlockPos pos) {
        Vec3d difference = Vec3d.ofCenter(pos).subtract(player.getEyePos());
        double length = difference.length();
        if (length < 0.001) return true;

        float targetYaw = (float) Math.toDegrees(Math.atan2(-difference.x, difference.z));
        float targetPitch = (float) Math.toDegrees(Math.asin(-difference.y / length));
        float yawDelta = normalizeAngle(targetYaw - player.getYaw());
        float pitchDelta = targetPitch - player.getPitch();

        // Faster easing reduces long pauses while keeping the camera motion continuous.
        float yawStep = smoothTurnStep(yawDelta, 11.0f, 0.75f, 0.36f);
        float pitchStep = smoothTurnStep(pitchDelta, 8.5f, 0.65f, 0.34f);
        player.setYaw(player.getYaw() + yawStep);
        player.setPitch(Math.max(-90.0f, Math.min(90.0f, player.getPitch() + pitchStep)));

        lastSetYaw = player.getYaw();
        modSetYawLastTick = true;
        return Math.abs(yawDelta) <= 1.5f && Math.abs(pitchDelta) <= 1.5f;
    }

    private void walkTowardDirection(MinecraftClient client, double dx, double dz) {
        ClientPlayerEntity player = client.player;
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 0.001) {
            stopMovement(client);
            return;
        }
        double nx = dx / length;
        double nz = dz / length;
        float wantedYaw = (float) Math.toDegrees(Math.atan2(-nx, nz));
        float[] offsets = {0.0f, 30.0f, -30.0f, 60.0f, -60.0f,
                90.0f, -90.0f, 135.0f, -135.0f, 180.0f};
        float chosenYaw = Float.NaN;

        // Reuse a still-safe heading while it remains close to the route. This
        // prevents one-tick left/right changes when several directions score alike.
        if (Float.isFinite(movementYawTarget)
                && Math.abs(normalizeAngle(movementYawTarget - wantedYaw)) <= 60.0f
                && isDirectionSafe(client, movementYawTarget)) {
            chosenYaw = movementYawTarget;
        }

        if (Float.isNaN(chosenYaw)) {
            double bestDirectionScore = Double.MAX_VALUE;
            for (float offset : offsets) {
                float candidate = wantedYaw + offset;
                if (!isDirectionSafe(client, candidate)) continue;

                double deviationFromRoute = Math.abs(normalizeAngle(candidate - wantedYaw));
                double turnFromCurrent = Math.abs(normalizeAngle(candidate - player.getYaw()));
                double score = deviationFromRoute * 2.0 + turnFromCurrent * 0.12;
                if (score < bestDirectionScore) {
                    bestDirectionScore = score;
                    chosenYaw = candidate;
                }
            }
        }
        if (Float.isNaN(chosenYaw)) {
            movementYawTarget = Float.NaN;
            stopMovement(client);
            return;
        }

        movementYawTarget = chosenYaw;
        float yawDifference = normalizeAngle(chosenYaw - player.getYaw());
        float turnStep = smoothTurnStep(yawDifference, 10.0f, 0.75f, 0.34f);
        player.setYaw(player.getYaw() + turnStep);
        lastSetYaw = player.getYaw();
        modSetYawLastTick = true;

        // Re-check the remaining angle after the eased camera step. Begin moving
        // during the final part of the turn only when the current heading is safe.
        float remainingYaw = normalizeAngle(chosenYaw - player.getYaw());
        if (Math.abs(remainingYaw) > 70.0f || !isDirectionSafe(client, player.getYaw())) {
            stopMovement(client);
            return;
        }

        double moveRadians = Math.toRadians(player.getYaw());
        double moveX = -Math.sin(moveRadians);
        double moveZ = Math.cos(moveRadians);
        client.options.forwardKey.setPressed(true);
        // Sprint only on longer, safe approaches and when hunger permits it.
        // Near a block or item, keep normal walking speed for precise positioning.
        boolean jumpNeeded = needsJump(client, player, moveX, moveZ);
        boolean canSprint = config.sprintEnabled
                && movementDistanceHint >= config.sprintMinDistance
                && player.getHungerManager().getFoodLevel() > config.sprintFoodThreshold
                && player.isOnGround()
                && !jumpNeeded
                && !player.isTouchingWater()
                && !player.isSwimming();
        client.options.jumpKey.setPressed(jumpNeeded
                || player.isTouchingWater() || player.isSwimming());
        client.options.sprintKey.setPressed(canSprint);
        player.setSprinting(canSprint);
    }

    private boolean isDirectionSafe(MinecraftClient client, float yaw) {
        ClientPlayerEntity player = client.player;
        BlockPos playerPos = player.getBlockPos();
        double radians = Math.toRadians(yaw);
        double dx = -Math.sin(radians);
        double dz = Math.cos(radians);
        int y = playerPos.getY();

        for (int step = 1; step <= 3; step++) {
            int x = (int) Math.floor(player.getX() + dx * step);
            int z = (int) Math.floor(player.getZ() + dz * step);
            BlockPos feet = new BlockPos(x, y, z);

            if (!isPassable(client.world, feet)) {
                // A one-block step is allowed only with two clear blocks of headroom.
                if (!isSafeGround(client.world.getBlockState(feet))
                        || !isPassable(client.world, feet.up())
                        || !isPassable(client.world, feet.up(2))) return false;
                y++;
                continue;
            }

            if (!isPassable(client.world, feet.up())) return false;
            BlockState groundState = client.world.getBlockState(feet.down());
            if (isLava(groundState)) return false;
            if (isSafeGround(groundState) || isWater(groundState)) continue;
            if (!hasSafeLanding(client, x, y, z)) return false;

            // Follow a safe drop so subsequent samples use the new elevation.
            while (isPassable(client.world, new BlockPos(x, y - 1, z))
                    && !isWater(client.world.getBlockState(new BlockPos(x, y - 1, z)))) {
                y--;
            }
        }
        return true;
    }

    private boolean hasSafeLanding(MinecraftClient client, int x, int y, int z) {
        for (int drop = 1; drop <= config.maxSafeDrop + 1; drop++) {
            int checkY = y - drop;
            if (checkY < client.world.getBottomY()) return false;
            BlockState state = client.world.getBlockState(new BlockPos(x, checkY, z));
            if (isLava(state)) return false;
            if (isSafeGround(state) || isWater(state)) return drop <= config.maxSafeDrop;
        }
        return false;
    }

    private boolean needsJump(MinecraftClient client, ClientPlayerEntity player, double dx, double dz) {
        BlockPos current = player.getBlockPos();
        int x = (int) Math.floor(player.getX() + dx * 0.7);
        int z = (int) Math.floor(player.getZ() + dz * 0.7);
        int y = current.getY();
        boolean feetBlocked = !isPassable(client.world, new BlockPos(x, y, z));
        boolean headFree = isPassable(client.world, new BlockPos(x, y + 1, z));
        boolean aboveFree = isPassable(client.world, new BlockPos(x, y + 2, z));
        return feetBlocked && headFree && aboveFree;
    }

    private boolean isPassable(World world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return !isLava(state) && state.getCollisionShape(world, pos).isEmpty();
    }

    private boolean isSafeGround(BlockState state) {
        if (state.isAir() || isLava(state)) return false;
        return !state.isOf(Blocks.MAGMA_BLOCK)
                && !state.isOf(Blocks.CACTUS)
                && !state.isOf(Blocks.SWEET_BERRY_BUSH)
                && !state.isOf(Blocks.CAMPFIRE)
                && !state.isOf(Blocks.SOUL_CAMPFIRE)
                && !state.isOf(Blocks.WITHER_ROSE);
    }

    private boolean isLava(BlockState state) {
        return state.isOf(Blocks.LAVA);
    }

    private boolean isWater(BlockState state) {
        return state.isOf(Blocks.WATER) || state.isOf(Blocks.BUBBLE_COLUMN);
    }

    private void stopMovement(MinecraftClient client) {
        client.options.forwardKey.setPressed(false);
        client.options.jumpKey.setPressed(false);
        client.options.sprintKey.setPressed(false);
        if (client.player != null) client.player.setSprinting(false);
    }

    private void releaseAllKeys(MinecraftClient client) {
        stopMovement(client);
        stopMining(client);
        client.options.useKey.setPressed(false);
    }

    private void stopMining(MinecraftClient client) {
        // The vanilla interaction manager clears its breaking state itself when
        // a block is successfully destroyed. Do not send a second cancel for it.
        if (client.interactionManager != null && client.interactionManager.isBreakingBlock()) {
            client.interactionManager.cancelBlockBreaking();
        }
        miningTarget = null;
        miningTargetInitialColumnCount = 0;
    }

    private void tickBlockedItems() {
        if (blockedItemClearTicks <= 0) {
            blockedItemIds.clear();
            blockedItemClearTicks = 200;
        } else blockedItemClearTicks--;
    }

    private void tickBlockedSandTargets() {
        blockedSandTargets.replaceAll((pos, ticks) -> ticks - 1);
        blockedSandTargets.values().removeIf(ticks -> ticks == null || ticks <= 0);
    }

    private boolean hasTemporarilyBlockedSand(MinecraftClient client) {
        for (BlockPos pos : blockedSandTargets.keySet()) {
            if (client.world.getBlockState(pos).isOf(Blocks.SAND)) return true;
        }
        return false;
    }

    private void markSandTargetFailed(MinecraftClient client, BlockPos pos, int cooldownTicks) {
        if (pos == null) return;
        if (cooldownTicks >= FAILED_SAND_TARGET_COOLDOWN_TICKS) metrics.failedTarget();
        BlockPos immutable = pos.toImmutable();
        blockedSandTargets.put(immutable, Math.max(20, cooldownTicks));
        if (client.world.getBlockState(immutable).isOf(Blocks.SAND) && !sandCache.contains(immutable)) {
            sandCache.add(immutable);
        }
        recordRegionOutcome(client, immutable, false);
    }

    private int getAdaptivePickupBatchSize(ClientPlayerEntity player) {
        int emptySlots = 0;
        int partialSandStacks = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (stack.isEmpty()) {
                emptySlots++;
            } else if (stack.isOf(Items.SAND) && stack.getCount() < stack.getMaxCount()) {
                partialSandStacks++;
            }
        }

        int usableSandSlots = emptySlots + partialSandStacks;
        int foodLevel = player.getHungerManager().getFoodLevel();
        if (config.sandBrainEnabled) {
            double freeSlotRatio = Math.max(0.0, Math.min(1.0, usableSandSlots / 36.0));
            double foodRatio = Math.max(0.0, Math.min(1.0, foodLevel / 20.0));
            double urgency = sandBrain.scoreInventoryUrgency(
                    new SandBrain.InventoryFeatures(1.0 - freeSlotRatio, 1.0 - foodRatio));
            int batch = BLOCKS_PER_PICKUP_SWEEP - (int) Math.round(urgency * 3.0);
            if (foodLevel <= Math.max(6, config.sprintFoodThreshold)) batch = Math.min(batch, 2);
            return Math.max(1, Math.min(BLOCKS_PER_PICKUP_SWEEP, batch));
        }
        if (foodLevel <= Math.max(6, config.sprintFoodThreshold)) return 2;
        if (usableSandSlots <= 1) return 1;
        if (usableSandSlots <= 3) return 2;
        if (usableSandSlots <= 6) return 3;
        return BLOCKS_PER_PICKUP_SWEEP;
    }

    private void tickLearningPersistence() {
        if (learningChanges <= 0) return;
        if (System.currentTimeMillis() - lastLearningSaveMillis >= 15_000L) saveLearning();
    }

    private String learningRegionKey(MinecraftClient client, BlockPos pos) {
        return client.world.getRegistryKey().getValue() + ":"
                + Math.floorDiv(pos.getX(), 8) + ":" + Math.floorDiv(pos.getY(), 8)
                + ":" + Math.floorDiv(pos.getZ(), 8);
    }

    private double getRegionLearningPenalty(MinecraftClient client, BlockPos pos) {
        RegionLearning region = learnedRegions.get(learningRegionKey(client, pos));
        if (region == null) return 0.0;
        long ageMillis = Math.max(0L, System.currentTimeMillis() - region.updatedAt);
        double freshness = Math.max(0.0, 1.0 - ageMillis / (14.0 * 24.0 * 60.0 * 60.0 * 1000.0));
        double outcome = region.failures * 0.75 - region.successes * 0.12;
        double approachPenalty = region.approachSamples > 0
                ? Math.min(2.0, Math.max(0.0, region.averageApproachMillis / 1_000.0 - 1.0) * 0.18)
                : 0.0;
        double emptyScanPenalty = Math.min(2.0, region.emptyScans * 0.30);
        double yieldBonus = Math.min(2.0, Math.log1p(Math.max(0.0, region.averageSandYield)) * 0.45);
        return Math.max(-2.5, Math.min(7.5,
                (outcome + approachPenalty + emptyScanPenalty - yieldBonus) * freshness));
    }

    private void recordRegionScan(MinecraftClient client, BlockPos center, int sandCount) {
        String key = learningRegionKey(client, center);
        RegionLearning region = learnedRegions.computeIfAbsent(key, ignored -> new RegionLearning());
        int samples = Math.min(1_000, region.scanSamples + 1);
        region.averageSandYield += (sandCount - region.averageSandYield) / samples;
        region.scanSamples = samples;
        if (sandCount == 0) {
            region.emptyScans = Math.min(1_000, region.emptyScans + 1);
        } else {
            region.emptyScans = Math.max(0, region.emptyScans - 1);
        }
        region.updatedAt = System.currentTimeMillis();
        learningChanges++;
        pruneLearningRegions();
    }

    private void recordRegionOutcome(MinecraftClient client, BlockPos pos, boolean success) {
        recordRegionOutcome(client, pos, success, -1L);
    }

    private void recordRegionOutcome(MinecraftClient client, BlockPos pos, boolean success, long approachMillis) {
        String key = learningRegionKey(client, pos);
        RegionLearning region = learnedRegions.computeIfAbsent(key, ignored -> new RegionLearning());
        if (success) {
            region.successes = Math.min(1000, region.successes + 1);
            if (approachMillis >= 0L) {
                int nextSamples = Math.min(1000, region.approachSamples + 1);
                region.averageApproachMillis += (approachMillis - region.averageApproachMillis) / nextSamples;
                region.approachSamples = nextSamples;
            }
        } else {
            region.failures = Math.min(1000, region.failures + 1);
        }
        region.updatedAt = System.currentTimeMillis();
        if (pos != null && pos.equals(activeSandBrainTarget) && activeSandBrainFeatures != null) {
            sandBrain.observe(activeSandBrainFeatures, success);
            activeSandBrainTarget = null;
            activeSandBrainFeatures = null;
        }
        learningChanges++;
        pruneLearningRegions();
    }

    private void pruneLearningRegions() {
        learnedRegions.entrySet().removeIf(entry -> entry.getKey() == null || entry.getValue() == null);
        while (learnedRegions.size() > MAX_LEARNED_REGIONS) {
            String oldestKey = null;
            long oldestTimestamp = Long.MAX_VALUE;
            for (Map.Entry<String, RegionLearning> entry : learnedRegions.entrySet()) {
                long updatedAt = entry.getValue().updatedAt;
                if (updatedAt < oldestTimestamp) {
                    oldestTimestamp = updatedAt;
                    oldestKey = entry.getKey();
                }
            }
            if (oldestKey == null) break;
            learnedRegions.remove(oldestKey);
        }
    }

    private void loadLearning() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + "-learning.json");
        try {
            if (Files.exists(path)) {
                LearningData loaded = GSON.fromJson(Files.readString(path), LearningData.class);
                if (loaded != null) {
                    if (loaded.regions != null) {
                        learnedRegions.clear();
                        learnedRegions.putAll(loaded.regions);
                        pruneLearningRegions();
                    }
                    sandBrain.load(loaded.brain);
                }
            }
        } catch (Exception ignored) {
            learnedRegions.clear();
            // Learning is optional and must never prevent the mod from starting.
        }
        lastLearningSaveMillis = System.currentTimeMillis();
    }

    private void saveLearning() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + "-learning.json");
        try {
            pruneLearningRegions();
            LearningData data = new LearningData();
            data.regions.putAll(learnedRegions);
            data.brain = sandBrain.snapshot();
            writeJsonAtomically(path, data);
            learningChanges = 0;
            lastLearningSaveMillis = System.currentTimeMillis();
        } catch (Exception ignored) {
            // Learning data is optional; a write failure must not stop farming.
        }
    }

    private void renderHud(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!config.statsHudEnabled || client.player == null) return;

        if (client.currentScreen instanceof PshHudEditorScreen
                || client.currentScreen instanceof PshStatsScreen) return;
        if (config.statsHudEnabled) {
            pshHud.render(context, client, currentHudStatus(), statSand, sessionSand,
                    sessionItems, sessionRtp, sessionElapsedMillis / 1000L,
                    config.hudX, config.hudY, config.hudScalePercent, config.showInventoryHud);
        }
        renderNotification(context, client);
    }

    private PshHud.HudStatus currentHudStatus() {
        return state == State.ACTIVE ? PshHud.HudStatus.ACTIVE
                : state == State.IDLE ? PshHud.HudStatus.PAUSED
                : state.name().startsWith("RTP") ? PshHud.HudStatus.RTP : PshHud.HudStatus.ORDER;
    }

    private void renderNotification(DrawContext context, MinecraftClient client) {
        if (!config.smartNotificationsEnabled || notificationText.isBlank()) return;
        long remaining = notificationUntilMillis - System.currentTimeMillis();
        if (remaining <= 0) return;
        int x = config.hudX;
        int y = config.hudY + Math.round(156 * config.hudScalePercent / 100.0f);
        String message = notificationText;
        int maxWidth = Math.max(120, Math.min(300, client.getWindow().getScaledWidth() - x - 8));
        while (client.textRenderer.getWidth(message) > maxWidth - 18 && message.length() > 8) {
            message = message.substring(0, message.length() - 2);
        }
        int width = Math.min(maxWidth, client.textRenderer.getWidth(message) + 18);
        int alpha = Math.min(0xD8, (int) (0xD8 * Math.min(1.0, remaining / 350.0)));
        context.fill(x, y, x + width, y + 22, (alpha << 24) | 0x000B101A);
        context.fill(x, y, x + 2, y + 22, (alpha << 24) | 0x00E9C46A);
        context.drawText(client.textRenderer, message, x + 9, y + 7,
                (Math.min(255, alpha + 24) << 24) | 0x00F4F1E8, true);
    }

    private void recordScanTime(long nanos) {
        lastScanNanos = Math.max(0L, nanos);
        metrics.scan(lastScanNanos);
        totalScanNanos += lastScanNanos;
        scanCount++;
    }

    private long averageScanNanos() {
        return scanCount <= 0 ? 0L : totalScanNanos / scanCount;
    }

    private int earnedAchievementTier(long sand) {
        long[] thresholds = {100L, 1_000L, 5_000L, 10_000L, 50_000L, 100_000L};
        int tier = 0;
        while (tier < thresholds.length && sand >= thresholds[tier]) tier++;
        return tier;
    }

    private void checkAchievements(MinecraftClient client) {
        if (!config.achievementsEnabled) return;
        long[] thresholds = {100L, 1_000L, 5_000L, 10_000L, 50_000L, 100_000L};
        String[] names = {"Sandstarter", "Sand-Sammler", "Wüstenprofi",
                "Sand-Meister", "Sand-Legende", "Sand-Titan"};
        while (config.achievementTier < thresholds.length
                && statSand >= thresholds[config.achievementTier]) {
            config.achievementTier++;
            sendMessage(client, "§6Achievement freigeschaltet: " + names[config.achievementTier - 1]);
            saveConfig();
        }
    }

    private void tickStats(MinecraftClient client) {
        long now = System.currentTimeMillis();
        if (sessionStarted > 0 && state != State.IDLE && lastSessionTickMillis > 0) {
            sessionElapsedMillis += Math.max(0L, now - lastSessionTickMillis);
        }
        lastSessionTickMillis = now;
        if (state != State.ACTIVE || config.statsChatInterval <= 0) return;
        statsTicks++;
        if (statsTicks >= config.statsChatInterval) {
            statsTicks = 0;
            long seconds = Math.max(1, sessionElapsedMillis / 1000L);
            sendMessage(client, String.format(
                    "§b[PSH] §fSand: §e%d §7| §fRTP: §e%d §7| §fItems: §e%d §7| §fZeit: §e%ds",
                    statSand, statRtp, statItems, seconds));
        }
    }

    private float normalizeAngle(float angle) {
        while (angle > 180.0f) angle -= 360.0f;
        while (angle < -180.0f) angle += 360.0f;
        return angle;
    }

    private void playSound(MinecraftClient client, float pitch) {
        if (config.soundFeedback && client.player != null) {
            client.player.playSound(SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1.0f, pitch);
        }
    }

    private void sendMessage(MinecraftClient client, String message) {
        if (client.player != null) client.player.sendMessage(Text.literal(message), false);
        if (config.smartNotificationsEnabled) {
            notificationText = message.replaceAll("§.", "");
            notificationUntilMillis = System.currentTimeMillis() + 3_500L;
        }
    }

    private void writeJsonAtomically(Path path, Object value) throws IOException {
        Path parent = path.getParent();
        if (parent != null) Files.createDirectories(parent);
        Path temporary = path.resolveSibling(path.getFileName().toString() + ".tmp");
        Files.writeString(temporary, GSON.toJson(value));
        try {
            Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void loadConfig() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + ".json");
        try {
            Files.createDirectories(path.getParent());
            if (Files.exists(path)) {
                PshConfig loaded = GSON.fromJson(Files.readString(path), PshConfig.class);
                if (loaded != null) config = loaded;
            }
            config.sanitize();
            saveConfig();
        } catch (Exception exception) {
            config = new PshConfig();
            config.sanitize();
        }
    }

    private void saveConfig() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + ".json");
        try {
            config.sanitize();
            writeJsonAtomically(path, config);
        } catch (Exception ignored) {
            // Config saving should not crash the client.
        }
    }

    private void loadStats() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + "-stats.json");
        try {
            if (!Files.exists(path)) return;
            Stats loaded = GSON.fromJson(Files.readString(path), Stats.class);
            if (loaded == null) return;
            statSand = loaded.sand;
            statRtp = loaded.rtp;
            statItems = loaded.items;
        } catch (Exception ignored) {
            // Stats are optional; a broken stats file must not prevent startup.
        }
    }

    private void saveStats() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + "-stats.json");
        try {
            Stats stats = new Stats();
            stats.sand = statSand;
            stats.rtp = statRtp;
            stats.items = statItems;
            writeJsonAtomically(path, stats);
        } catch (Exception ignored) {
            // Statistics must never crash the client.
        }
    }

    private static class Stats {
        long sand;
        long rtp;
        long items;
    }

    private static class LearningData {
        Map<String, RegionLearning> regions = new HashMap<>();
        SandBrain.Model brain = new SandBrain.Model();
    }

    private static class RegionLearning {
        int successes;
        int failures;
        int approachSamples;
        double averageApproachMillis;
        int scanSamples;
        int emptyScans;
        double averageSandYield;
        long updatedAt;
    }

    private static final class PendingBreak {
        private final int columnCount;
        private final SandBrain.Features features;
        private final SandBrain.ToolFeatures toolFeatures;
        private final long approachMillis;
        private final long cycleMillis;
        private int ticks;

        private PendingBreak(int columnCount, SandBrain.Features features,
                             SandBrain.ToolFeatures toolFeatures, long approachMillis, long cycleMillis) {
            this.columnCount = columnCount;
            this.features = features;
            this.toolFeatures = toolFeatures;
            this.approachMillis = approachMillis;
            this.cycleMillis = cycleMillis;
        }
    }

    private static final class SandCandidate {
        private final BlockPos pos;
        private final double baseScore;
        private final double proximityUtility;
        private final double yieldUtility;
        private final double reliabilityUtility;
        private final double clusterUtility;
        private final double visibilityUtility;

        private SandCandidate(BlockPos pos, double baseScore, double proximityUtility,
                              double yieldUtility, double reliabilityUtility) {
            this(pos, baseScore, proximityUtility, yieldUtility, reliabilityUtility, 0.0, 0.0);
        }

        private SandCandidate(BlockPos pos, double baseScore, double proximityUtility,
                              double yieldUtility, double reliabilityUtility,
                              double clusterUtility, double visibilityUtility) {
            this.pos = pos;
            this.baseScore = baseScore;
            this.proximityUtility = proximityUtility;
            this.yieldUtility = yieldUtility;
            this.reliabilityUtility = reliabilityUtility;
            this.clusterUtility = clusterUtility;
            this.visibilityUtility = visibilityUtility;
        }
    }

    private static final class ItemCandidate {
        private final ItemEntity item;
        private final double baseScore;
        private final double proximityUtility;
        private final double quantityUtility;
        private final double capacityUtility;
        private final double sandUtility;

        private ItemCandidate(ItemEntity item, double baseScore, double proximityUtility,
                              double quantityUtility, double capacityUtility, double sandUtility) {
            this.item = item;
            this.baseScore = baseScore;
            this.proximityUtility = proximityUtility;
            this.quantityUtility = quantityUtility;
            this.capacityUtility = capacityUtility;
            this.sandUtility = sandUtility;
        }
    }

    private static final class PathNode {
        private final BlockPos pos;
        private final double cost;
        private final double score;

        private PathNode(BlockPos pos, double cost, double score) {
            this.pos = pos;
            this.cost = cost;
            this.score = score;
        }
    }
}
