package com.wifilink.app.ui

import androidx.annotation.StringRes
import com.wifilink.app.R
import com.wifilink.app.net.Protection
import com.wifilink.app.net.QrFind
import com.wifilink.app.net.WifiConnector

/** Maps internal results to short, human-readable messages. */
object Words {

    @StringRes
    fun protection(value: Protection): Int = when (value) {
        Protection.NONE -> R.string.kind_open
        Protection.WPA2 -> R.string.kind_wpa2
        Protection.WPA3 -> R.string.kind_wpa3
    }

    @StringRes
    fun issue(issue: QrFind.Issue): Int = when (issue) {
        QrFind.Issue.NOT_WIFI -> R.string.bad_not_wifi
        QrFind.Issue.BROKEN -> R.string.bad_broken
        QrFind.Issue.NO_NAME -> R.string.bad_no_name
        QrFind.Issue.NAME_TOO_LONG -> R.string.bad_name_long
        QrFind.Issue.NO_SECRET -> R.string.bad_no_secret
        QrFind.Issue.SECRET_TOO_SHORT -> R.string.bad_secret_short
        QrFind.Issue.SECRET_TOO_LONG -> R.string.bad_secret_long
    }

    @StringRes
    fun unsupported(kind: QrFind.Kind): Int = when (kind) {
        QrFind.Kind.WEP -> R.string.bad_wep
        QrFind.Kind.ENTERPRISE -> R.string.bad_enterprise
        QrFind.Kind.UNKNOWN -> R.string.bad_unknown_type
    }

    @StringRes
    fun cause(cause: WifiConnector.Cause): Int = when (cause) {
        WifiConnector.Cause.NO_WIFI -> R.string.fail_no_wifi
        WifiConnector.Cause.WPA3_UNSUPPORTED -> R.string.fail_wpa3
        WifiConnector.Cause.BAD_DETAILS -> R.string.fail_bad_details
        WifiConnector.Cause.PERMISSION -> R.string.fail_permission
        WifiConnector.Cause.TOO_MANY -> R.string.fail_too_many
        WifiConnector.Cause.POLICY -> R.string.fail_policy
        WifiConnector.Cause.INTERNAL -> R.string.fail_internal
        WifiConnector.Cause.REPLACE_FAILED -> R.string.fail_replace
        WifiConnector.Cause.OTHER -> R.string.fail_other
    }
}
