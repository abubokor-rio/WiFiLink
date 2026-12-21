package com.wifilink.app.net

/** How a network protects itself. */
enum class Protection { NONE, WPA2, WPA3 }

/** Everything needed to describe one Wi-Fi network, in memory only. */
data class NetworkSpec(
    val name: String,
    val secret: String?,
    val protection: Protection,
    val concealed: Boolean
)

/** A network this app has suggested previously; deliberately has no secret. */
data class SavedNetwork(
    val name: String,
    val protection: Protection,
    val concealed: Boolean,
    val addedAt: Long
)
