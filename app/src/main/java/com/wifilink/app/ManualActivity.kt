package com.wifilink.app

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import androidx.annotation.AttrRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.widget.ImageViewCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.wifilink.app.databinding.ActivityManualBinding
import com.wifilink.app.net.NetworkBook
import com.wifilink.app.net.NetworkSpec
import com.wifilink.app.net.Protection
import com.wifilink.app.net.WifiConnector
import com.wifilink.app.ui.Appearance
import com.wifilink.app.ui.Words
import com.wifilink.app.ui.clearOfSystemBars
import java.nio.charset.StandardCharsets

/** Type the network details instead of scanning a QR code. */
class ManualActivity : AppCompatActivity() {

    companion object {
        const val MESSAGE = "com.wifilink.app.extra.MESSAGE"
    }

    private lateinit var ui: ActivityManualBinding
    private val connector by lazy { WifiConnector(this) }
    private val book by lazy { NetworkBook(this) }
    private var dialog: AlertDialog? = null
    private var secretShown = false

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(Appearance.themeRes(this))
        super.onCreate(savedInstanceState)
        ui = ActivityManualBinding.inflate(layoutInflater)
        setContentView(ui.root)
        // Android 15 draws edge-to-edge and ignores adjustResize, so pad for the keyboard too
        // and scroll the focused field back into view when it opens.
        ui.root.clearOfSystemBars(includeIme = true) { imeBottom ->
            if (imeBottom > 0) revealFocusedField()
        }
        applyColors()

        ui.backButton.setOnClickListener { finish() }
        ui.securityGroup.setOnCheckedChangeListener { _, _ -> updateSecretField() }
        updateSecretField()

        ui.secretToggle.setOnClickListener {
            secretShown = !secretShown
            ui.secretField.inputType = if (secretShown) {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            } else {
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            ui.secretField.setSelection(ui.secretField.text?.length ?: 0)
            updateSecretToggle()
        }

        ui.joinButton.setOnClickListener { collect()?.let { join(it, false) } }
    }

    override fun onDestroy() {
        dialog?.dismiss()
        dialog = null
        super.onDestroy()
    }

    @Suppress("DEPRECATION") // Still needed on Android 10-14; Android 15+ draws edge-to-edge.
    private fun applyColors() {
        val bg = colorOf(R.attr.appBg)
        val text = colorOf(R.attr.appText)
        val muted = colorOf(R.attr.appMuted)
        val accent = colorOf(R.attr.appAccent)

        window.setBackgroundDrawable(ColorDrawable(bg))
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val bars = WindowInsetsControllerCompat(window, window.decorView)
        bars.isAppearanceLightStatusBars = !Appearance.isNight(this)
        bars.isAppearanceLightNavigationBars = !Appearance.isNight(this)

        ui.root.setBackgroundColor(bg)
        ImageViewCompat.setImageTintList(ui.backButton, ColorStateList.valueOf(accent))
        ImageViewCompat.setImageTintList(ui.secretToggle, ColorStateList.valueOf(accent))
        ui.formError.setTextColor(colorOf(R.attr.appBad))

        // Force-correct every text-bearing view so system night-mode defaults
        // can never leak light text onto a light surface (or the reverse).
        tintTextTree(ui.root, text, muted)
        ui.nameField.setTextColor(text)
        ui.nameField.setHintTextColor(muted)
        ui.secretField.setTextColor(text)
        ui.secretField.setHintTextColor(muted)
    }

    private fun tintTextTree(view: View, text: Int, muted: Int) {
        when (view) {
            is EditText -> {
                view.setTextColor(text)
                view.setHintTextColor(muted)
            }
            is MaterialButton -> {
                if (view.id != R.id.joinButton) view.setTextColor(colorOf(R.attr.appAccent))
            }
            is android.widget.RadioButton -> view.setTextColor(text)
            is android.widget.CheckBox -> view.setTextColor(text)
            is TextView -> {
                if (view.id == R.id.formError) view.setTextColor(colorOf(R.attr.appBad))
                else if (view.id == R.id.manualNote) view.setTextColor(muted)
                else view.setTextColor(text)
            }
        }
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) tintTextTree(view.getChildAt(i), text, muted)
        }
    }

    private fun colorOf(@AttrRes attr: Int): Int {
        val value = TypedValue()
        theme.resolveAttribute(attr, value, true)
        return value.data
    }

    /** Scrolls the ScrollView just enough to keep the focused input above the keyboard. */
    private fun revealFocusedField() {
        val focused = currentFocus as? EditText ?: return
        val content = ui.root.getChildAt(0) as? ViewGroup ?: return
        ui.root.post {
            val rect = Rect()
            focused.getDrawingRect(rect)
            content.offsetDescendantRectToMyCoords(focused, rect)
            ui.root.requestChildRectangleOnScreen(content, rect, true)
        }
    }

    private fun chosenProtection(): Protection = when (ui.securityGroup.checkedRadioButtonId) {
        R.id.protectNone -> Protection.NONE
        R.id.protectWpa3 -> Protection.WPA3
        else -> Protection.WPA2
    }

    private fun updateSecretField() {
        val secured = chosenProtection() != Protection.NONE
        ui.secretField.isEnabled = secured
        ui.secretToggle.isEnabled = secured
        ui.secretToggle.alpha = if (secured) 1f else 0.4f
        if (!secured) {
            ui.secretField.text?.clear()
            secretShown = false
            ui.secretField.inputType =
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            updateSecretToggle()
        }
    }

    /** Eye icon shows the current state; tapping flips it. */
    private fun updateSecretToggle() {
        ui.secretToggle.setImageResource(
            if (secretShown) R.drawable.ic_visibility else R.drawable.ic_visibility_off
        )
        ui.secretToggle.contentDescription = getString(
            if (secretShown) R.string.hide_password else R.string.show_password
        )
    }

    private fun collect(): NetworkSpec? {
        ui.formError.visibility = View.GONE
        val name = ui.nameField.text.toString()
        if (name.isEmpty()) return complain(R.string.err_name_empty)
        if (name.toByteArray(StandardCharsets.UTF_8).size > 32) {
            return complain(R.string.err_name_long)
        }
        val protection = chosenProtection()
        val secret = if (protection == Protection.NONE) null else ui.secretField.text.toString()
        if (protection == Protection.WPA2 && secret!!.length !in 8..63) {
            return complain(R.string.err_secret_wpa2)
        }
        if (protection == Protection.WPA3 &&
            (secret!!.isEmpty() || secret.toByteArray(StandardCharsets.UTF_8).size > 63)
        ) {
            return complain(R.string.err_secret_wpa3)
        }
        return NetworkSpec(name, secret, protection, ui.hiddenBox.isChecked)
    }

    private fun complain(message: Int): Nothing? {
        ui.formError.setText(message)
        ui.formError.visibility = View.VISIBLE
        return null
    }

    private fun join(spec: NetworkSpec, replace: Boolean) {
        when (val attempt = connector.connect(spec, replace)) {
            is WifiConnector.Attempt.Added -> {
                // Record it in the same password-free notebook the home list reads,
                // otherwise the network cannot be removed from this app later.
                book.remember(spec)
                var message = getString(
                    if (attempt.wasUpdated) R.string.added_updated else R.string.added_new,
                    spec.name
                )
                if (attempt.wifiIsOff) message += "\n\n" + getString(R.string.wifi_off_note)
                setResult(RESULT_OK, Intent().putExtra(MESSAGE, message))
                finish()
            }
            is WifiConnector.Attempt.AlreadyThere -> {
                // Keep the saved list in sync even if the suggestion already existed in Android
                // but was missing from this app's notebook.
                if (book.all().none { it.name == spec.name && it.protection == spec.protection }) {
                    book.remember(spec)
                }
                dialog?.dismiss()
                dialog = MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.known_title)
                    .setMessage(getString(R.string.known_message, spec.name))
                    .setPositiveButton(R.string.replace) { _, _ -> join(spec, true) }
                    .setNegativeButton(R.string.keep, null)
                    .setOnDismissListener { dialog = null }
                    .show()
            }
            is WifiConnector.Attempt.Refused -> {
                if (attempt.previousRemoved) {
                    // The old suggestion was removed before the replacement failed.
                    book.forget(spec.name, spec.protection)
                }
                val message = if (attempt.cause == WifiConnector.Cause.OTHER) {
                    getString(R.string.fail_code, attempt.code ?: -1)
                } else {
                    getString(Words.cause(attempt.cause))
                }
                ui.formError.text = message
                ui.formError.visibility = View.VISIBLE
            }
        }
    }
}
