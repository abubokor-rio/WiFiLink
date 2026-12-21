package com.wifilink.app.ui

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Keeps content clear of status bar, navigation bar and cutouts on Android 15+.
 *
 * When [includeIme] is true the bottom padding also grows with the on-screen keyboard, so a
 * scrollable screen targeting Android 15 (where edge-to-edge is enforced) can still scroll its
 * fields above the keyboard. [onInsets] receives the keyboard height (0 when it is closed).
 */
fun View.clearOfSystemBars(
    includeIme: Boolean = false,
    onInsets: ((imeBottom: Int) -> Unit)? = null
) {
    val initialLeft = paddingLeft
    val initialTop = paddingTop
    val initialRight = paddingRight
    val initialBottom = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val bars = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        val imeBottom = if (includeIme) {
            insets.getInsets(WindowInsetsCompat.Type.ime()).bottom
        } else {
            0
        }
        v.setPadding(
            initialLeft + bars.left,
            initialTop + bars.top,
            initialRight + bars.right,
            initialBottom + maxOf(bars.bottom, imeBottom)
        )
        onInsets?.invoke(imeBottom)
        insets
    }
    ViewCompat.requestApplyInsets(this)
}
