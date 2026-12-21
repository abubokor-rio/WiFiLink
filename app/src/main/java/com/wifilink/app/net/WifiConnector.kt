package com.wifilink.app.net

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build

/** The only place that talks to the system Wi-Fi service. */
class WifiConnector(context: Context) {

    sealed class Attempt {
        data class Added(val wasUpdated: Boolean, val wifiIsOff: Boolean) : Attempt()
        object AlreadyThere : Attempt()

        /**
         * [previousRemoved] is true when replacing an existing suggestion had already removed
         * the old one before adding the new one failed, so the saved list can drop it.
         */
        data class Refused(
            val cause: Cause,
            val code: Int? = null,
            val previousRemoved: Boolean = false
        ) : Attempt()
    }

    enum class Cause {
        NO_WIFI, WPA3_UNSUPPORTED, BAD_DETAILS, PERMISSION, TOO_MANY,
        POLICY, INTERNAL, REPLACE_FAILED, OTHER
    }

    private val wifi: WifiManager? =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    @SuppressLint("InlinedApi")
    fun connect(spec: NetworkSpec, replace: Boolean = false): Attempt {
        val wm = wifi ?: return Attempt.Refused(Cause.NO_WIFI)

        if (spec.protection == Protection.WPA3 &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !wm.isWpa3SaeSupported
        ) {
            return Attempt.Refused(Cause.WPA3_UNSUPPORTED)
        }

        val suggestion = try {
            val builder = WifiNetworkSuggestion.Builder()
                .setSsid(spec.name)
                .setIsHiddenSsid(spec.concealed)
            when (spec.protection) {
                Protection.NONE -> Unit
                Protection.WPA2 -> builder.setWpa2Passphrase(requireNotNull(spec.secret))
                Protection.WPA3 -> builder.setWpa3Passphrase(requireNotNull(spec.secret))
            }
            builder.build()
        } catch (e: RuntimeException) {
            return Attempt.Refused(Cause.BAD_DETAILS)
        }

        return try {
            var status = wm.addNetworkSuggestions(listOf(suggestion))
            var updated = false
            var removedPrevious = false
            if (status == WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_DUPLICATE) {
                if (!replace) return Attempt.AlreadyThere
                // Android matches suggestions for removal by SSID + security type, so the
                // suggestion carrying the new passphrase removes the old one.
                removedPrevious = wm.removeNetworkSuggestions(listOf(suggestion)) ==
                    WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS
                status = wm.addNetworkSuggestions(listOf(suggestion))
                updated = true
            }
            if (status == WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS) {
                Attempt.Added(updated, !wm.isWifiEnabled)
            } else {
                Attempt.Refused(translate(status), status, previousRemoved = removedPrevious)
            }
        } catch (e: SecurityException) {
            Attempt.Refused(Cause.PERMISSION)
        } catch (e: RuntimeException) {
            Attempt.Refused(Cause.INTERNAL)
        }
    }

    fun forget(entry: SavedNetwork): Boolean {
        val wm = wifi ?: return false
        return try {
            val builder = WifiNetworkSuggestion.Builder()
                .setSsid(entry.name)
                .setIsHiddenSsid(entry.concealed)
            when (entry.protection) {
                Protection.NONE -> Unit
                Protection.WPA2 -> builder.setWpa2Passphrase("remove-only")
                Protection.WPA3 -> builder.setWpa3Passphrase("remove-only")
            }
            val status = wm.removeNetworkSuggestions(listOf(builder.build()))
            status == WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS ||
                status == WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_REMOVE_INVALID
        } catch (e: RuntimeException) {
            false
        }
    }

    fun forgetAll(): Boolean {
        val wm = wifi ?: return false
        return try {
            wm.removeNetworkSuggestions(emptyList()) ==
                WifiManager.STATUS_NETWORK_SUGGESTIONS_SUCCESS
        } catch (e: RuntimeException) {
            false
        }
    }

    @SuppressLint("InlinedApi")
    private fun translate(status: Int): Cause = when (status) {
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_APP_DISALLOWED -> Cause.PERMISSION
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_EXCEEDS_MAX_PER_APP -> Cause.TOO_MANY
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_NOT_ALLOWED -> Cause.POLICY
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_INVALID -> Cause.BAD_DETAILS
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_INTERNAL -> Cause.INTERNAL
        WifiManager.STATUS_NETWORK_SUGGESTIONS_ERROR_ADD_DUPLICATE -> Cause.REPLACE_FAILED
        else -> Cause.OTHER
    }
}
