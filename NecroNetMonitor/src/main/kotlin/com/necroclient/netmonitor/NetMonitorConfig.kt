package com.necroclient.netmonitor

/**
 * Immutable runtime configuration snapshot for NecroNetMonitor.
 */
data class NetMonitorConfig(
    val showS2C: Boolean = true,
    val showC2S: Boolean = true,
    val hideSpam: Boolean = true,
    val minRatePps: Double = 0.0,
    val feedLines: Int = 6,
    val feedMode: FeedMode = FeedMode.TOP_RATE,
    val showSparkline: Boolean = true,
    val sparkMetric: SparkMetric = SparkMetric.BANDWIDTH,
    val showBungee: Boolean = true,
    val showHud: Boolean = true,
    val streamEnabled: Boolean = false,
    val streamProtocol: StreamProtocol = StreamProtocol.UDP,
    val streamPort: Int = 25599,
) {
    enum class PacketDir(val tag: String) {
        S2C("S2C"),
        C2S("C2S"),
    }

    enum class FeedMode(val label: String) {
        TOP_RATE("TopRate"),
        LIVE_FEED("LiveFeed");

        companion object {
            fun fromLabel(label: String): FeedMode =
                entries.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: TOP_RATE
        }
    }

    enum class SparkMetric(val label: String) {
        BANDWIDTH("Bandwidth"),
        PACKETS("Packets"),
        TPS("TPS"),
        PING("Ping");

        companion object {
            fun fromLabel(label: String): SparkMetric =
                entries.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: BANDWIDTH
        }
    }

    enum class StreamProtocol(val label: String) {
        UDP("UDP"),
        TCP("TCP");

        companion object {
            fun fromLabel(label: String): StreamProtocol =
                entries.firstOrNull { it.label.equals(label, ignoreCase = true) } ?: UDP
        }
    }

    companion object {
        /**
         * High-frequency background/noise packets hidden when [hideSpam] is enabled.
         */
        val SPAM_PACKET_NAMES: Set<String> = setOf(
            "keep_alive",
            "ping",
            "pong",
            "level_chunk_with_light",
            "forget_level_chunk",
            "chunk_batch_start",
            "chunk_batch_finished",
            "chunk_batch_received",
            "light_update",
            "move_entity_pos",
            "move_entity_pos_rot",
            "move_entity_rot",
            "rotate_head",
            "set_entity_motion",
            "set_entity_data",
            "entity_position_sync",
            "teleport_entity",
            "move_player_pos",
            "move_player_pos_rot",
            "move_player_rot",
            "move_player_status_only",
            "client_tick_end",
            "set_time",
            "bundle",
            "bundle_delimiter",
        )

        fun isSpamPacket(name: String): Boolean = name in SPAM_PACKET_NAMES
    }
}
