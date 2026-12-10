package com.necroclient.autoexperiments.fishing

/**
 * Immutable configuration snapshot passed into [AutoFishingEngine.tick] each client tick.
 */
data class AutoFishingConfig(
    val detectMode: DetectMode = DetectMode.AUTO,
    val lavaFishing: Boolean = false,
    val slugMode: Boolean = false,
    val slugWaitSec: Double = 20.0,
    val reelDelayMs: Int = 180,
    val recastDelayMs: Int = 320,
    val delayJitterMs: Int = 85,
    val maxCastSec: Int = 45,
    val bobberDipThreshold: Double = 0.08,
    val autoCast: Boolean = true,
    val autoRodSwap: Boolean = true,
    val pauseInGui: Boolean = true,
    val stopOnMove: Boolean = false,
    val antiAfkMode: AntiAfkMode = AntiAfkMode.MICRO_LOOK,
    val lookJitterDeg: Double = 2.5,
    val afkIntervalSec: Int = 18,
    val pauseOnSeaCreature: Boolean = true,
    val seaCreatureRadius: Double = 6.0,
    val weaponKill: Boolean = false,
    val weaponTrigger: WeaponTrigger = WeaponTrigger.ON_SC,
    val weaponSlot: Int = 1,
    val weaponClicks: Int = 2,
    val weaponDelayMs: Int = 260,
    val weaponLookDown: Boolean = false,
    val alertSound: Boolean = true,
    val showHud: Boolean = true,
) {
    enum class WeaponTrigger(val label: String) {
        ON_SC("OnSC"),
        EVERY_CATCH("EveryCatch"),
        BOTH("Both");

        companion object {
            fun fromLabel(value: String): WeaponTrigger =
                entries.firstOrNull { it.label.equals(value, ignoreCase = true) } ?: ON_SC
        }
    }

    enum class DetectMode(val label: String) {
        AUTO("Auto"),
        ARMOR_STAND("ArmorStand"),
        BOBBER("Bobber"),
        HYBRID("Hybrid");

        companion object {
            fun fromLabel(value: String): DetectMode =
                entries.firstOrNull { it.label.equals(value, ignoreCase = true) } ?: AUTO
        }
    }

    enum class AntiAfkMode(val label: String) {
        OFF("Off"),
        MICRO_LOOK("MicroLook"),
        STRAFE_TAP("StrafeTap"),
        BOTH("Both");

        companion object {
            fun fromLabel(value: String): AntiAfkMode =
                entries.firstOrNull { it.label.equals(value, ignoreCase = true) } ?: OFF
        }
    }
}
