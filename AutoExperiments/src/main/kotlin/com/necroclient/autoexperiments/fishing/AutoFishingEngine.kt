package com.necroclient.autoexperiments.fishing

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.player.LocalPlayer
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.decoration.ArmorStand
import net.minecraft.world.entity.monster.Enemy
import net.minecraft.world.entity.npc.villager.AbstractVillager
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.projectile.FishingHook
import net.minecraft.world.item.FishingRodItem
import net.minecraft.world.phys.AABB
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Hypixel SkyBlock & Vanilla AutoFishing state machine written in Kotlin.
 *
 * Input safety design (no direct packet spoofing):
 * - Casting, reeling, and weapon right-clicks invoke Minecraft's real `KeyMapping.click(...)`
 *   plus a brief `options.keyUse.isDown = true` hold (55-105ms) so vanilla's
 *   `handleKeybinds()` -> `consumeClick()` -> `startUseItem()` pipeline runs unmodified.
 * - Anti-AFK micro-look and optional weapon look-down quantize every rotation delta to
 *   the exact client mouse-sensitivity GCD via `player.turn(dx, dy)`.
 * - Hotbar swaps and cast-spawn latency waits prevent double-casts and premature slot swaps.
 */
object AutoFishingEngine {
    enum class State(val label: String, val colorArgb: Int) {
        IDLE("IDLE", 0xFF9AA7A0.toInt()),
        CASTING("CASTING", 0xFF39FF88.toInt()),
        WAITING("WAITING", 0xFF5CE1E6.toInt()),
        SLUG_WAIT("SLUG WAIT", 0xFFFFB74D.toInt()),
        BITING("BITE!", 0xFF00FF66.toInt()),
        RECASTING("RECAST", 0xFF69F0AE.toInt()),
        WEAPON_KILL("WEAPON", 0xFFFF6E40.toInt()),
        PAUSED_GUI("GUI PAUSE", 0xFFFFD54F.toInt()),
        PAUSED_MOVE("MOVING", 0xFFFFD54F.toInt()),
        PAUSED_SC("SC ALERT", 0xFFFF5252.toInt()),
        NO_ROD("NO ROD", 0xFFFF5252.toInt()),
    }

    private enum class WeaponPhase {
        NONE,
        WAIT_REEL_FINISH,
        AIM_DOWN,
        CLICKING,
        AIM_RESTORE,
    }

    private val STRIP_COLOR_REGEX = Regex("§[0-9a-fk-or]", RegexOption.IGNORE_CASE)
    private val HYPIXEL_TIMER_REGEX = Regex("^\\d+\\.\\d+$")

    var state: State = State.IDLE
        private set

    var totalCatches: Int = 0
        private set

    var sessionStartMs: Long = 0L
        private set

    var castStartMs: Long = 0L
        private set

    var lastBiteSource: String = "-"
        private set

    var currentHookAgeSec: Double = 0.0
        private set

    private var scheduledActionAtMs: Long = 0L
    private var pendingReel: Boolean = false
    private var pendingRecast: Boolean = false
    private var castPendingUntilMs: Long = 0L
    private var swapSettleUntilMs: Long = 0L

    // Weapon swap & right-click routine state
    private var weaponPhase: WeaponPhase = WeaponPhase.NONE
    private var weaponClicksRemaining: Int = 0
    private var weaponNextActionAtMs: Long = 0L
    private var savedRodSlot: Int = -1
    private var savedPitch: Float = Float.NaN
    private var weaponTargetPitch: Float = 82f
    private var weaponCooldownUntilMs: Long = 0L

    // Simulated keybind release timers (prevents stuck keys on pause/disable)
    private var useKeyReleaseAtMs: Long = 0L
    private var strafePulseUntilMs: Long = 0L
    private var strafeDir: Int = 1

    // Bobber physics & Hypixel stand tracking
    private var lastHookId: Int = -1
    private var hookSettledAtMs: Long = 0L
    private var prevBobberY: Double = Double.NaN
    private var baselineBobberY: Double = Double.NaN
    private var dipStreak: Int = 0
    private var sawHypixelTimer: Boolean = false

    // Anti-AFK GCD-aligned look state
    private var anchorYaw: Float = Float.NaN
    private var anchorPitch: Float = Float.NaN
    private var targetYaw: Float = Float.NaN
    private var targetPitch: Float = Float.NaN
    private var nextAfkActionMs: Long = 0L

    // Sea creature alert cooldown
    private var lastScAlertMs: Long = 0L

    fun reset(mc: Minecraft? = Minecraft.getInstance()) {
        releaseAllKeys(mc)
        state = State.IDLE
        scheduledActionAtMs = 0L
        pendingReel = false
        pendingRecast = false
        castPendingUntilMs = 0L
        swapSettleUntilMs = 0L
        weaponPhase = WeaponPhase.NONE
        weaponClicksRemaining = 0
        weaponNextActionAtMs = 0L
        savedRodSlot = -1
        savedPitch = Float.NaN
        weaponCooldownUntilMs = 0L
        clearBobberTracking()
        anchorYaw = Float.NaN
        anchorPitch = Float.NaN
        targetYaw = Float.NaN
        targetPitch = Float.NaN
        currentHookAgeSec = 0.0
    }

    fun resetStats() {
        totalCatches = 0
        sessionStartMs = System.currentTimeMillis()
        lastBiteSource = "-"
    }

    fun catchesPerHour(): Double {
        if (totalCatches <= 0 || sessionStartMs <= 0L) return 0.0
        val elapsedHours = (System.currentTimeMillis() - sessionStartMs).coerceAtLeast(1000L) / 3_600_000.0
        return totalCatches / elapsedHours
    }

    fun tick(mc: Minecraft, config: AutoFishingConfig) {
        val now = System.currentTimeMillis()
        tickKeyReleases(mc, now)

        val player = mc.player
        val level = mc.level
        if (player == null || level == null) {
            reset(mc)
            return
        }

        if (sessionStartMs == 0L) {
            sessionStartMs = now
        }

        // 1. GUI guard
        if (config.pauseInGui && mc.gui.screen() != null) {
            releaseAllKeys(mc)
            state = State.PAUSED_GUI
            return
        }

        // 2. Active weapon swap & right-click routine takes priority until complete
        if (weaponPhase != WeaponPhase.NONE) {
            tickWeaponRoutine(mc, player, config, now)
            return
        }

        // 3. Movement guard
        if (config.stopOnMove && isPlayerMoving(player)) {
            releaseUseKey(mc)
            state = State.PAUSED_MOVE
            pendingReel = false
            pendingRecast = false
            castPendingUntilMs = 0L
            return
        }

        // 4. Sea Creature / hostile proximity guard (or weapon kill trigger)
        val scNearby = hasNearbySeaCreature(mc, player, config.seaCreatureRadius)
        if (scNearby) {
            val triggerOnSc = config.weaponKill &&
                (config.weaponTrigger == AutoFishingConfig.WeaponTrigger.ON_SC ||
                    config.weaponTrigger == AutoFishingConfig.WeaponTrigger.BOTH)
            if (triggerOnSc && now >= weaponCooldownUntilMs && useKeyReleaseAtMs == 0L) {
                startWeaponRoutine(player, config, now, waitForReelFinish = false)
                return
            }
            if (config.pauseOnSeaCreature) {
                releaseUseKey(mc)
                state = State.PAUSED_SC
                pendingRecast = false
                castPendingUntilMs = 0L
                if (config.alertSound && now - lastScAlertMs > 4500L) {
                    lastScAlertMs = now
                    player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.7f, 0.65f)
                }
                return
            }
        }

        // 5. Ensure holding a fishing rod (with humanized settle delay after hotbar swap)
        when (ensureFishingRod(player, config.autoRodSwap, now)) {
            RodStatus.MISSING -> {
                releaseUseKey(mc)
                state = State.NO_ROD
                pendingReel = false
                pendingRecast = false
                castPendingUntilMs = 0L
                clearBobberTracking()
                return
            }
            RodStatus.SWAPPED_SETTLING -> {
                state = State.IDLE
                return
            }
            RodStatus.READY -> Unit
        }

        // 6. Smooth GCD-quantized Anti-AFK micro-look / micro-strafe
        tickAntiAfk(mc, player, config, now)

        // Do not start a new click while the previous keyUse press is still being held
        if (useKeyReleaseAtMs > 0L) {
            return
        }

        val hook = player.fishing

        // Clear cast-spawn wait early once the server's FishingHook entity arrives
        if (hook != null) {
            castPendingUntilMs = 0L
        }

        // 7. Execute scheduled reel-in via keyUse press
        if (pendingReel) {
            if (hook == null) {
                pendingReel = false
                scheduleRecast(config, now)
                return
            }
            if (now >= scheduledActionAtMs) {
                pendingReel = false
                pressUseKey(mc, now)
                totalCatches++
                clearBobberTracking()

                val triggerOnCatch = config.weaponKill &&
                    (config.weaponTrigger == AutoFishingConfig.WeaponTrigger.EVERY_CATCH ||
                        config.weaponTrigger == AutoFishingConfig.WeaponTrigger.BOTH)
                if (triggerOnCatch) {
                    // Wait for the rod reel click to complete before swapping to the weapon slot
                    startWeaponRoutine(player, config, now, waitForReelFinish = true)
                } else {
                    scheduleRecast(config, now)
                }
            } else {
                state = State.BITING
            }
            return
        }

        // 8. Execute scheduled recast via keyUse press
        if (pendingRecast) {
            if (hook != null) {
                pendingRecast = false
            } else if (now >= scheduledActionAtMs) {
                pendingRecast = false
                if (config.autoCast) {
                    castRod(mc, now)
                } else {
                    state = State.IDLE
                }
                return
            } else {
                state = State.RECASTING
                return
            }
        }

        // 9. No active hook in world
        if (hook == null) {
            // Wait for server bobber spawn packet after casting so we don't double-cast / cancel our own cast
            if (now < castPendingUntilMs) {
                state = State.CASTING
                return
            }
            clearBobberTracking()
            if (config.autoCast) {
                castRod(mc, now)
            } else {
                state = State.IDLE
            }
            return
        }

        // 10. Track active hook lifecycle
        if (hook.id != lastHookId) {
            lastHookId = hook.id
            castStartMs = now
            hookSettledAtMs = now + if (config.lavaFishing) 1600L else 1200L
            prevBobberY = hook.y
            baselineBobberY = hook.y
            dipStreak = 0
            sawHypixelTimer = false
        }

        val castElapsedMs = now - castStartMs
        currentHookAgeSec = castElapsedMs / 1000.0

        // Timeout protection (recast if stuck / bobber vanished on server)
        if (castElapsedMs >= config.maxCastSec * 1000L) {
            lastBiteSource = "Timeout"
            pressUseKey(mc, now)
            clearBobberTracking()
            scheduleRecast(config, now)
            return
        }

        // Wait for bobber to settle in water/lava
        if (now < hookSettledAtMs) {
            prevBobberY = hook.y
            baselineBobberY = hook.y
            state = State.WAITING
            return
        }

        // Slugfish Trophy Fish minimum wait guard
        if (config.slugMode && currentHookAgeSec < config.slugWaitSec) {
            updateBobberBaseline(hook)
            state = State.SLUG_WAIT
            return
        }

        // 11. Bite detection
        val biteSource = detectBite(mc, hook, config)
        if (biteSource != null) {
            lastBiteSource = biteSource
            pendingReel = true
            scheduledActionAtMs = now + jitteredDelay(config.reelDelayMs, config.delayJitterMs, minMs = 45)
            state = State.BITING
            if (config.alertSound) {
                player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.55f, 1.35f)
            }
        } else {
            state = State.WAITING
        }
    }

    private fun startWeaponRoutine(
        player: LocalPlayer,
        config: AutoFishingConfig,
        now: Long,
        waitForReelFinish: Boolean,
    ) {
        val targetSlot = (config.weaponSlot - 1).coerceIn(0, 8)
        savedRodSlot = player.inventory.selectedSlot
        savedPitch = player.xRot
        weaponTargetPitch = (78f + Random.nextFloat() * 8f).coerceIn(70f, 88f)
        weaponClicksRemaining = config.weaponClicks.coerceIn(1, 8)
        pendingReel = false
        pendingRecast = false
        castPendingUntilMs = 0L

        if (waitForReelFinish) {
            // Keep fishing rod selected until the reel click finishes and releases
            weaponNextActionAtMs = max(now, useKeyReleaseAtMs) + Random.nextLong(120L, 190L)
            weaponPhase = WeaponPhase.WAIT_REEL_FINISH
        } else {
            val settleDelay = Random.nextLong(150L, 260L)
            player.inventory.selectedSlot = targetSlot
            weaponNextActionAtMs = max(now, useKeyReleaseAtMs) + settleDelay
            weaponPhase = if (config.weaponLookDown) WeaponPhase.AIM_DOWN else WeaponPhase.CLICKING
        }
        state = State.WEAPON_KILL
    }

    private fun tickWeaponRoutine(mc: Minecraft, player: LocalPlayer, config: AutoFishingConfig, now: Long) {
        state = State.WEAPON_KILL
        val targetSlot = (config.weaponSlot - 1).coerceIn(0, 8)

        when (weaponPhase) {
            WeaponPhase.WAIT_REEL_FINISH -> {
                if (useKeyReleaseAtMs > 0L || now < weaponNextActionAtMs) return
                player.inventory.selectedSlot = targetSlot
                weaponNextActionAtMs = now + Random.nextLong(140L, 230L)
                weaponPhase = if (config.weaponLookDown) WeaponPhase.AIM_DOWN else WeaponPhase.CLICKING
            }

            WeaponPhase.AIM_DOWN -> {
                if (player.inventory.selectedSlot != targetSlot) {
                    player.inventory.selectedSlot = targetSlot
                }
                val doneAiming = stepGcdTurn(mc, player, 0.0, (weaponTargetPitch - player.xRot).toDouble(), 0.32)
                if (doneAiming && now >= weaponNextActionAtMs) {
                    weaponPhase = WeaponPhase.CLICKING
                }
            }

            WeaponPhase.CLICKING -> {
                if (player.inventory.selectedSlot != targetSlot) {
                    player.inventory.selectedSlot = targetSlot
                }
                if (useKeyReleaseAtMs > 0L) return

                if (weaponClicksRemaining > 0) {
                    if (now >= weaponNextActionAtMs) {
                        pressUseKey(mc, now)
                        weaponClicksRemaining--
                        weaponNextActionAtMs = now + jitteredDelay(config.weaponDelayMs, config.delayJitterMs, minMs = 135)
                    }
                } else {
                    if (config.weaponLookDown && !savedPitch.isNaN()) {
                        weaponPhase = WeaponPhase.AIM_RESTORE
                    } else {
                        finishWeaponRoutine(player, config, now)
                    }
                }
            }

            WeaponPhase.AIM_RESTORE -> {
                val doneRestore = stepGcdTurn(mc, player, 0.0, (savedPitch - player.xRot).toDouble(), 0.30)
                if (doneRestore) {
                    finishWeaponRoutine(player, config, now)
                }
            }

            WeaponPhase.NONE -> Unit
        }
    }

    private fun finishWeaponRoutine(player: LocalPlayer, config: AutoFishingConfig, now: Long) {
        weaponPhase = WeaponPhase.NONE
        weaponCooldownUntilMs = now + Random.nextLong(900L, 1450L)

        // Swap back to the saved fishing rod slot (if valid) and settle before recasting
        if (savedRodSlot in 0..8 && player.inventory.getItem(savedRodSlot).item is FishingRodItem) {
            player.inventory.selectedSlot = savedRodSlot
            swapSettleUntilMs = now + Random.nextLong(150L, 260L)
        }
        savedRodSlot = -1
        savedPitch = Float.NaN
        scheduleRecast(config, now)
    }

    private fun detectBite(mc: Minecraft, hook: FishingHook, config: AutoFishingConfig): String? {
        val checkArmorStand = when (config.detectMode) {
            AutoFishingConfig.DetectMode.AUTO,
            AutoFishingConfig.DetectMode.ARMOR_STAND,
            AutoFishingConfig.DetectMode.HYBRID -> true
            AutoFishingConfig.DetectMode.BOBBER -> false
        }

        if (checkArmorStand && hasHypixelBiteLabel(mc, hook)) {
            return "Hypixel !!!"
        }

        // In Auto mode, if we already observed Hypixel's countdown timer above this hook,
        // wait exclusively for "!!!" instead of false-triggering on wave bobbing.
        val checkBobber = when (config.detectMode) {
            AutoFishingConfig.DetectMode.BOBBER,
            AutoFishingConfig.DetectMode.HYBRID -> true
            AutoFishingConfig.DetectMode.AUTO -> !config.lavaFishing && !sawHypixelTimer
            AutoFishingConfig.DetectMode.ARMOR_STAND -> false
        }

        if (checkBobber && isBobberDipping(hook, config)) {
            return "Bobber Dip"
        }

        return null
    }

    private fun hasHypixelBiteLabel(mc: Minecraft, hook: FishingHook): Boolean {
        val level = mc.level ?: return false
        val pos = hook.position()
        val box = AABB(
            pos.x - 3.0, pos.y - 2.0, pos.z - 3.0,
            pos.x + 3.0, pos.y + 3.5, pos.z + 3.0
        )

        // 1. Check ArmorStands (classic Hypixel SkyBlock fishing indicator)
        val stands = level.getEntitiesOfClass(ArmorStand::class.java, box) { it.hasCustomName() }
        for (stand in stands) {
            val raw = stand.customName?.string ?: continue
            val clean = STRIP_COLOR_REGEX.replace(raw, "").trim()
            if (clean == "!!!" || clean.contains("!!!")) {
                return true
            }
            if (HYPIXEL_TIMER_REGEX.matches(clean)) {
                sawHypixelTimer = true
            }
        }

        // 2. Check TextDisplay entities (modern 1.21+/26.2 display labels)
        val displays = level.getEntitiesOfClass(Display.TextDisplay::class.java, box)
        for (display in displays) {
            val raw = display.text.string
            if (raw.isEmpty()) continue
            val clean = STRIP_COLOR_REGEX.replace(raw, "").trim()
            if (clean == "!!!" || clean.contains("!!!")) {
                return true
            }
            if (HYPIXEL_TIMER_REGEX.matches(clean)) {
                sawHypixelTimer = true
            }
        }

        return false
    }

    private fun isBobberDipping(hook: FishingHook, config: AutoFishingConfig): Boolean {
        val currentY = hook.y
        val dy = if (prevBobberY.isNaN()) 0.0 else currentY - prevBobberY
        val vel = hook.deltaMovement
        val horizSpeedSq = vel.x * vel.x + vel.z * vel.z
        val dropFromBase = if (baselineBobberY.isNaN()) 0.0 else baselineBobberY - currentY

        prevBobberY = currentY

        val threshold = config.bobberDipThreshold.coerceAtLeast(0.02)
        val sharpDrop = (vel.y < -threshold || dy < -threshold) && horizSpeedSq < 0.015
        val sustainedSubmerge = dropFromBase > (threshold * 1.8) && vel.y < -0.025

        if (sharpDrop || sustainedSubmerge) {
            dipStreak++
        } else {
            dipStreak = 0
            if (baselineBobberY.isNaN()) {
                baselineBobberY = currentY
            } else {
                baselineBobberY = baselineBobberY * 0.90 + currentY * 0.10
            }
        }

        val requiredTicks = if (config.lavaFishing) 3 else 2
        return dipStreak >= requiredTicks
    }

    private fun updateBobberBaseline(hook: FishingHook) {
        val y = hook.y
        prevBobberY = y
        baselineBobberY = if (baselineBobberY.isNaN()) y else baselineBobberY * 0.85 + y * 0.15
        dipStreak = 0
    }

    private enum class RodStatus { READY, SWAPPED_SETTLING, MISSING }

    private fun ensureFishingRod(player: LocalPlayer, autoSwap: Boolean, now: Long): RodStatus {
        if (player.mainHandItem.item is FishingRodItem) {
            return if (now < swapSettleUntilMs) RodStatus.SWAPPED_SETTLING else RodStatus.READY
        }
        if (!autoSwap) return RodStatus.MISSING

        val inv = player.inventory
        for (slot in 0..8) {
            val stack = inv.getItem(slot)
            if (stack.item is FishingRodItem) {
                inv.selectedSlot = slot
                swapSettleUntilMs = now + Random.nextLong(140L, 260L)
                return RodStatus.SWAPPED_SETTLING
            }
        }
        return RodStatus.MISSING
    }

    private fun castRod(mc: Minecraft, now: Long) {
        state = State.CASTING
        castStartMs = now
        castPendingUntilMs = now + 850L
        pressUseKey(mc, now)
    }

    private fun scheduleRecast(config: AutoFishingConfig, now: Long) {
        if (!config.autoCast) {
            state = State.IDLE
            return
        }
        pendingRecast = true
        scheduledActionAtMs = now + jitteredDelay(config.recastDelayMs, config.delayJitterMs, minMs = 150)
        state = State.RECASTING
    }

    /**
     * Triggers Minecraft's real `keyUse` click + brief human hold (55-105ms) so vanilla's
     * `handleKeybinds()` -> `consumeClick()` -> `startUseItem()` pipeline fires reliably
     * without custom packets or double-firing.
     */
    private fun pressUseKey(mc: Minecraft, now: Long) {
        val keyUse = mc.options.keyUse
        val boundKey = InputConstants.getKey(keyUse.saveString())
        KeyMapping.click(boundKey)
        keyUse.isDown = true
        useKeyReleaseAtMs = now + Random.nextLong(55L, 105L)
    }

    private fun tickKeyReleases(mc: Minecraft, now: Long) {
        if (useKeyReleaseAtMs > 0L && now >= useKeyReleaseAtMs) {
            releaseUseKey(mc)
        }
        if (strafePulseUntilMs > 0L && now >= strafePulseUntilMs) {
            mc.options.keyLeft.isDown = false
            mc.options.keyRight.isDown = false
            strafePulseUntilMs = 0L
        }
    }

    private fun releaseUseKey(mc: Minecraft?) {
        if (useKeyReleaseAtMs > 0L) {
            mc?.options?.keyUse?.isDown = false
            useKeyReleaseAtMs = 0L
        }
    }

    private fun releaseAllKeys(mc: Minecraft?) {
        releaseUseKey(mc)
        if (strafePulseUntilMs > 0L) {
            mc?.options?.keyLeft?.isDown = false
            mc?.options?.keyRight?.isDown = false
            strafePulseUntilMs = 0L
        }
    }

    private fun hasNearbySeaCreature(mc: Minecraft, player: LocalPlayer, radius: Double): Boolean {
        val level = mc.level ?: return false
        val box = player.boundingBox.inflate(radius, 3.5, radius)
        val entities = level.getEntitiesOfClass(LivingEntity::class.java, box) { entity ->
            entity != player &&
                entity.isAlive &&
                entity !is ArmorStand &&
                entity !is Player &&
                entity !is AbstractVillager &&
                player.hasLineOfSight(entity) &&
                (entity is Enemy || isNamedSkyblockCombatMob(entity))
        }
        return entities.isNotEmpty()
    }

    private fun isNamedSkyblockCombatMob(entity: LivingEntity): Boolean {
        val name = entity.customName?.string ?: return false
        val clean = STRIP_COLOR_REGEX.replace(name, "")
        return clean.contains("❤") && clean.contains("[Lv")
    }

    private fun isPlayerMoving(player: LocalPlayer): Boolean {
        val v = player.deltaMovement
        return (v.x * v.x + v.z * v.z) > 0.004
    }

    /**
     * Smooth Anti-AFK micro-look using mouse-sensitivity GCD quantization + `player.turn(dx, dy)`.
     */
    private fun tickAntiAfk(mc: Minecraft, player: LocalPlayer, config: AutoFishingConfig, now: Long) {
        if (config.antiAfkMode == AutoFishingConfig.AntiAfkMode.OFF) {
            anchorYaw = Float.NaN
            anchorPitch = Float.NaN
            return
        }

        val doLook = config.antiAfkMode == AutoFishingConfig.AntiAfkMode.MICRO_LOOK ||
            config.antiAfkMode == AutoFishingConfig.AntiAfkMode.BOTH
        val doStrafe = config.antiAfkMode == AutoFishingConfig.AntiAfkMode.STRAFE_TAP ||
            config.antiAfkMode == AutoFishingConfig.AntiAfkMode.BOTH

        if (doLook) {
            if (anchorYaw.isNaN() || abs(wrapDeg(player.yRot - anchorYaw)) > 14f || abs(player.xRot - anchorPitch) > 12f) {
                anchorYaw = player.yRot
                anchorPitch = player.xRot
                targetYaw = anchorYaw
                targetPitch = anchorPitch
                nextAfkActionMs = now + jitteredDelay(config.afkIntervalSec * 1000, 3000, minMs = 3000)
            }

            if (now >= nextAfkActionMs) {
                val maxDeg = config.lookJitterDeg.toFloat().coerceIn(0.3f, 8.0f)
                val yawOff = (Random.nextFloat() * 2f - 1f) * maxDeg
                val pitchOff = (Random.nextFloat() * 2f - 1f) * (maxDeg * 0.55f)
                targetYaw = anchorYaw + yawOff
                targetPitch = (anchorPitch + pitchOff).coerceIn(-85f, 85f)
                nextAfkActionMs = now + jitteredDelay(config.afkIntervalSec * 1000, 4000, minMs = 4000)

                if (doStrafe) {
                    startStrafeTap(mc, now)
                }
            }

            stepGcdTurn(
                mc,
                player,
                wrapDeg(targetYaw - player.yRot).toDouble(),
                (targetPitch - player.xRot).toDouble(),
                0.18
            )
        } else if (doStrafe && now >= nextAfkActionMs) {
            startStrafeTap(mc, now)
            nextAfkActionMs = now + jitteredDelay(config.afkIntervalSec * 1000, 4000, minMs = 4000)
        }
    }

    /**
     * Applies one smooth, mouse-sensitivity GCD-quantized turn step via `player.turn(dx, dy)`.
     * Returns true when within 1.2° of the target angle.
     */
    private fun stepGcdTurn(mc: Minecraft, player: LocalPlayer, dyaw: Double, dpitch: Double, factor: Double): Boolean {
        if (abs(dyaw) < 1.2 && abs(dpitch) < 1.2) {
            return true
        }
        val sens = mc.options.sensitivity().get() * 0.6 + 0.2
        val gcd = (sens * sens * sens * 8.0 * 0.15).coerceAtLeast(0.001)
        val stepYaw = ((dyaw * factor) / gcd).roundToInt() * gcd
        val stepPitch = ((dpitch * factor) / gcd).roundToInt() * gcd
        if (stepYaw != 0.0 || stepPitch != 0.0) {
            player.turn(stepYaw / 0.15, stepPitch / 0.15)
        }
        return abs(dyaw - stepYaw) < 1.5 && abs(dpitch - stepPitch) < 1.5
    }

    private fun startStrafeTap(mc: Minecraft, now: Long) {
        strafeDir = -strafeDir
        mc.options.keyLeft.isDown = strafeDir < 0
        mc.options.keyRight.isDown = strafeDir > 0
        strafePulseUntilMs = now + Random.nextLong(85L, 140L)
    }

    private fun clearBobberTracking() {
        lastHookId = -1
        hookSettledAtMs = 0L
        prevBobberY = Double.NaN
        baselineBobberY = Double.NaN
        dipStreak = 0
        sawHypixelTimer = false
        currentHookAgeSec = 0.0
    }

    private fun jitteredDelay(baseMs: Int, jitterMs: Int, minMs: Int): Long {
        if (jitterMs <= 0) return max(minMs, baseMs).toLong()
        val delta = Random.nextInt(-jitterMs, jitterMs + 1)
        return max(minMs, baseMs + delta).toLong()
    }

    private fun wrapDeg(angle: Float): Float {
        var a = angle % 360f
        if (a >= 180f) a -= 360f
        if (a < -180f) a += 360f
        return a
    }
}
