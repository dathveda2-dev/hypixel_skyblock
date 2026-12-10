package com.necroclient.autoexperiments.fishing

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import java.util.Locale

/**
 * Compact NecroClient-styled HUD box for AutoFishing status, cast timer, and catch rate.
 * Uses Minecraft 26.2's native Vulkan + OpenGL [GuiGraphicsExtractor].
 */
object AutoFishingHud {
    const val HUD_KEY = "autofishing"
    const val BOX_WIDTH = 152
    const val BOX_HEIGHT = 48

    private const val BG_COLOR = 0xDD0B0E0D.toInt()
    private const val BORDER_COLOR = 0xFF00E676.toInt()
    private const val HEADER_BG = 0xEE101714.toInt()
    private const val TEXT_PRIMARY = 0xFFE8F5EC.toInt()
    private const val TEXT_MUTED = 0xFF8FA397.toInt()

    fun render(g: GuiGraphicsExtractor, mc: Minecraft, x: Int, y: Int, config: AutoFishingConfig) {
        val font = mc.font
        val x2 = x + BOX_WIDTH
        val y2 = y + BOX_HEIGHT

        // Background + 1px emerald frame
        g.fill(x, y, x2, y2, BG_COLOR)
        g.fill(x, y, x2, y + 13, HEADER_BG)
        g.fill(x, y, x2, y + 1, BORDER_COLOR)
        g.fill(x, y2 - 1, x2, y2, BORDER_COLOR)
        g.fill(x, y, x + 1, y2, BORDER_COLOR)
        g.fill(x2 - 1, y, x2, y2, BORDER_COLOR)

        // Header row: title + live state badge
        g.text(font, "AUTOFISH", x + 5, y + 3, BORDER_COLOR, true)
        val stateLabel = AutoFishingEngine.state.label
        val stateW = font.width(stateLabel)
        g.text(font, stateLabel, x2 - stateW - 5, y + 3, AutoFishingEngine.state.colorArgb, true)

        // Line 1: Catches & rate
        val cph = String.format(Locale.US, "%.0f/h", AutoFishingEngine.catchesPerHour())
        val line1 = "Catches: ${AutoFishingEngine.totalCatches} ($cph)"
        g.text(font, line1, x + 5, y + 17, TEXT_PRIMARY, true)

        // Line 2: Cast timer / Slug timer + mode
        val ageStr = String.format(Locale.US, "%.1fs", AutoFishingEngine.currentHookAgeSec)
        val modeTag = buildString {
            append(config.detectMode.label)
            if (config.slugMode) append(" · Slug")
            else if (config.lavaFishing) append(" · Lava")
        }
        val line2 = "Cast: $ageStr  [$modeTag]"
        g.text(font, line2, x + 5, y + 29, TEXT_MUTED, true)
    }
}
