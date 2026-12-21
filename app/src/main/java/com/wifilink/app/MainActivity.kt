package com.wifilink.app

import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.AttrRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.widget.ImageViewCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.wifilink.app.databinding.ActivityMainBinding
import com.wifilink.app.net.NetworkBook
import com.wifilink.app.net.NetworkSpec
import com.wifilink.app.net.QrFind
import com.wifilink.app.net.QrInspector
import com.wifilink.app.net.SavedNetwork
import com.wifilink.app.net.WifiConnector
import com.wifilink.app.ui.Appearance
import com.wifilink.app.ui.Words
import com.wifilink.app.ui.clearOfSystemBars

/** Holds scanned details in memory only, so a rotation can re-show the dialog. */
class WaitingNetwork : ViewModel() {
    var spec: NetworkSpec? = null
    /** True when [spec] is waiting for the "Already added - replace?" confirmation. */
    var replacing: Boolean = false
}

class MainActivity : AppCompatActivity() {

    private enum class Tone(@AttrRes val color: Int) {
        GOOD(R.attr.appAccent), BAD(R.attr.appBad), CALM(R.attr.appMuted)
    }

    /** Actions a status card can offer; stored by name so rotation can rebuild the button. */
    private enum class NoticeAction { OPEN_SETTINGS }

    private data class Notice(
        val tone: Tone,
        val title: String,
        val text: String,
        val action: NoticeAction? = null
    )

    private lateinit var ui: ActivityMainBinding
    private val connector by lazy { WifiConnector(this) }
    private val book by lazy { NetworkBook(this) }
    private val waiting by lazy { ViewModelProvider(this)[WaitingNetwork::class.java] }
    private val listAdapter = SavedAdapter { askForget(it) }
    private val versionLabel by lazy {
        runCatching {
            @Suppress("DEPRECATION")
            getString(R.string.version_tag, packageManager.getPackageInfo(packageName, 0).versionName)
        }.getOrDefault("")
    }

    private var dialog: AlertDialog? = null
    private var notice: Notice? = null

    private val scanResult =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                result.data?.getStringExtra(ScanActivity.PAYLOAD)?.let { inspect(it) }
            }
        }

    private val formResult =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            // Refresh even on "Keep" / back: the manual screen may have added the network to the
            // notebook while resolving an "already added" conflict without returning a result.
            refreshList()
            if (result.resultCode == RESULT_OK) {
                result.data?.getStringExtra(ManualActivity.MESSAGE)?.let { message ->
                    announce(Tone.GOOD, getString(R.string.done_title), message)
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Apply the chosen theme before the window/decor is created.
        setTheme(Appearance.themeRes(this))
        super.onCreate(savedInstanceState)

        bindUi()
        refreshList()
        waiting.spec?.let { spec ->
            if (waiting.replacing) askToReplace(spec) else askToAdd(spec)
        }
        if (savedInstanceState != null) restoreNotice(savedInstanceState)
    }

    /** Wires the current content view. Called again after an in-place theme switch. */
    private fun bindUi() {
        // Detach the adapter from the discarded view so its data observer cannot leak on
        // repeated theme switches.
        if (::ui.isInitialized) ui.savedList.adapter = null
        ui = ActivityMainBinding.inflate(layoutInflater)
        setContentView(ui.root)
        ui.root.clearOfSystemBars()
        updateSystemBars()

        ui.savedList.layoutManager = LinearLayoutManager(this)
        ui.savedList.adapter = listAdapter
        // The list is wrap_content inside a NestedScrollView, so its height depends on its rows.
        // setHasFixedSize(true) here would skip the re-measure after an insert and hide new rows.
        ui.savedList.setHasFixedSize(false)
        ui.savedList.itemAnimator = null

        ui.scanAction.setOnClickListener {
            hideNotice()
            scanResult.launch(Intent(this, ScanActivity::class.java))
        }
        ui.manualAction.setOnClickListener {
            hideNotice()
            formResult.launch(Intent(this, ManualActivity::class.java))
        }
        ui.headerTheme.setImageResource(Appearance.iconFor(this))
        ui.headerTheme.setOnClickListener {
            // Instant switch: no setDefaultNightMode(), no recreate(), no black flash.
            Appearance.flip(this)
            setTheme(Appearance.themeRes(this))
            bindUi()
            refreshList()
            notice?.let { announce(it.tone, it.title, it.text, it.action) }
        }
        ui.versionLabel.text = versionLabel
        ui.clearAll.setOnClickListener { askClearAll() }
        ui.statusPanel.setOnClickListener { hideNotice() }
        applyColors()
    }

    /**
     * Re-inflating resolves most ?attr/ values, but text colours and icon tints
     * can stay stale on some devices. Apply them explicitly so day/night is
     * always correct the instant the theme changes.
     */
    private fun applyColors() {
        val text = colorOf(R.attr.appText)
        val muted = colorOf(R.attr.appMuted)
        val accent = colorOf(R.attr.appAccent)
        val surface = colorOf(R.attr.appSurface)
        val outline = colorOf(R.attr.appOutline)
        val bad = colorOf(R.attr.appBad)

        ui.root.setBackgroundColor(colorOf(R.attr.appBg))
        ui.heroCard.setBackgroundResource(
            if (Appearance.isNight(this)) R.drawable.bg_hero_night else R.drawable.bg_hero_day
        )
        ui.heroTitle.setTextColor(text)
        ui.heroNote.setTextColor(text)
        ui.versionLabel.setTextColor(text)
        ui.savedTitle.setTextColor(text)
        ui.savedCount.setTextColor(muted)
        ui.emptyNote.setTextColor(muted)
        ui.statusDetail.setTextColor(text)
        ui.clearAll.setTextColor(bad)

        ImageViewCompat.setImageTintList(ui.heroLogo, ColorStateList.valueOf(accent))
        ImageViewCompat.setImageTintList(ui.headerTheme, ColorStateList.valueOf(accent))

        ui.statusPanel.setCardBackgroundColor(surface)
        ui.statusPanel.strokeColor = outline
    }

    /** Window colours are not refreshed by setTheme(), so apply them explicitly. */
    @Suppress("DEPRECATION") // Still needed on Android 10-14; Android 15+ draws edge-to-edge.
    private fun updateSystemBars() {
        val background = colorOf(R.attr.appBg)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(background))
        window.statusBarColor = background
        window.navigationBarColor = background
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !Appearance.isNight(this)
        controller.isAppearanceLightNavigationBars = !Appearance.isNight(this)
    }

    private fun colorOf(@AttrRes attr: Int): Int {
        val value = TypedValue()
        theme.resolveAttribute(attr, value, true)
        return value.data
    }

    override fun onDestroy() {
        dialog?.dismiss()
        dialog = null
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        notice?.let {
            outState.putString(KEY_TONE, it.tone.name)
            outState.putString(KEY_TITLE, it.title)
            outState.putString(KEY_TEXT, it.text)
            outState.putString(KEY_ACTION, it.action?.name)
        }
    }

    // ---------- scanning ----------

    private fun inspect(raw: String) {
        when (val found = QrInspector.inspect(raw)) {
            is QrFind.Usable -> {
                waiting.spec = found.spec
                askToAdd(found.spec)
            }
            is QrFind.Damaged -> announce(
                Tone.BAD, getString(R.string.bad_title), getString(Words.issue(found.issue))
            )
            is QrFind.Unsupported -> announce(
                Tone.BAD, getString(R.string.bad_title), getString(Words.unsupported(found.kind))
            )
        }
    }

    private fun askToAdd(spec: NetworkSpec) {
        waiting.spec = spec
        waiting.replacing = false
        showDialog(
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.ask_title)
                .setMessage(
                    getString(
                        R.string.ask_message,
                        spec.name,
                        getString(Words.protection(spec.protection)),
                        getString(if (spec.concealed) R.string.yes else R.string.no)
                    )
                )
                .setPositiveButton(R.string.add_it) { _, _ -> performAdd(spec, false) }
                .setNegativeButton(R.string.skip) { _, _ -> clearWaiting() }
                .setOnCancelListener { clearWaiting() }
        )
    }

    private fun askToReplace(spec: NetworkSpec) {
        waiting.spec = spec
        waiting.replacing = true
        showDialog(
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.known_title)
                .setMessage(getString(R.string.known_message, spec.name))
                .setPositiveButton(R.string.replace) { _, _ -> performAdd(spec, true) }
                .setNegativeButton(R.string.keep) { _, _ -> clearWaiting() }
                .setOnCancelListener { clearWaiting() }
        )
    }

    private fun clearWaiting() {
        waiting.spec = null
        waiting.replacing = false
    }

    private fun performAdd(spec: NetworkSpec, replace: Boolean) {
        when (val attempt = connector.connect(spec, replace)) {
            is WifiConnector.Attempt.Added -> {
                clearWaiting()
                book.remember(spec)
                refreshList()
                var message = getString(
                    if (attempt.wasUpdated) R.string.added_updated else R.string.added_new,
                    spec.name
                )
                if (attempt.wifiIsOff) message += "\n\n" + getString(R.string.wifi_off_note)
                announce(Tone.GOOD, getString(R.string.done_title), message)
            }
            is WifiConnector.Attempt.AlreadyThere -> {
                if (book.all().none { it.name == spec.name && it.protection == spec.protection }) {
                    book.remember(spec)
                    refreshList()
                }
                askToReplace(spec)
            }
            is WifiConnector.Attempt.Refused -> {
                clearWaiting()
                if (attempt.previousRemoved) {
                    // The old suggestion is gone; keep the saved list honest.
                    book.forget(spec.name, spec.protection)
                    refreshList()
                }
                val message = if (attempt.cause == WifiConnector.Cause.OTHER) {
                    getString(R.string.fail_code, attempt.code ?: -1)
                } else {
                    getString(Words.cause(attempt.cause))
                }
                if (attempt.cause == WifiConnector.Cause.PERMISSION) {
                    announce(Tone.BAD, getString(R.string.bad_title), message,
                        NoticeAction.OPEN_SETTINGS)
                } else {
                    announce(Tone.BAD, getString(R.string.bad_title), message)
                }
            }
        }
    }

    // ---------- saved networks ----------

    private fun refreshList() {
        val items = book.all().sortedByDescending { it.addedAt }
        listAdapter.show(items)
        ui.savedCount.text = resources.getQuantityString(
            R.plurals.saved_count, items.size, items.size
        )
        ui.emptyNote.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        ui.clearAll.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun askForget(entry: SavedNetwork) {
        showDialog(
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.forget_title)
                .setMessage(getString(R.string.forget_message, entry.name))
                .setPositiveButton(R.string.forget) { _, _ ->
                    if (connector.forget(entry)) {
                        book.forget(entry)
                        refreshList()
                        announce(
                            Tone.CALM, getString(R.string.forgot_title),
                            getString(R.string.forgot_message, entry.name)
                        )
                    } else {
                        announce(
                            Tone.BAD, getString(R.string.bad_title),
                            getString(R.string.forget_failed)
                        )
                    }
                }
                .setNegativeButton(R.string.skip, null)
        )
    }

    private fun askClearAll() {
        val count = book.all().size
        showDialog(
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.clear_title)
                .setMessage(resources.getQuantityString(R.plurals.clear_message, count, count))
                .setPositiveButton(R.string.clear) { _, _ ->
                    if (connector.forgetAll()) {
                        book.wipe()
                        refreshList()
                        announce(
                            Tone.CALM, getString(R.string.forgot_title),
                            getString(R.string.cleared_message)
                        )
                    } else {
                        announce(
                            Tone.BAD, getString(R.string.bad_title),
                            getString(R.string.forget_failed)
                        )
                    }
                }
                .setNegativeButton(R.string.skip, null)
        )
    }

    // ---------- small helpers ----------

    private fun showDialog(builder: MaterialAlertDialogBuilder) {
        dialog?.dismiss()
        dialog = builder.show()
    }

    private fun openOwnSettings() {
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
            )
        } catch (e: Exception) {
            // The user can still open Settings manually.
        }
    }

    private fun announce(
        kind: Tone,
        title: String,
        text: String,
        action: NoticeAction? = null
    ) {
        notice = Notice(kind, title, text, action)
        ui.statusPanel.visibility = View.VISIBLE
        ui.statusHeadline.text = title
        ui.statusHeadline.setTextColor(colorOf(kind.color))
        ui.statusDetail.text = text
        if (action != null) {
            ui.statusLink.setText(R.string.open_settings)
            ui.statusLink.setOnClickListener { openOwnSettings() }
            ui.statusLink.visibility = View.VISIBLE
        } else {
            ui.statusLink.setOnClickListener(null)
            ui.statusLink.visibility = View.GONE
        }
    }

    private fun hideNotice() {
        notice = null
        ui.statusPanel.visibility = View.GONE
    }

    private fun restoreNotice(saved: Bundle) {
        val kind = saved.getString(KEY_TONE)?.let { name ->
            Tone.values().firstOrNull { it.name == name }
        } ?: return
        val title = saved.getString(KEY_TITLE) ?: return
        val text = saved.getString(KEY_TEXT) ?: return
        val action = saved.getString(KEY_ACTION)?.let { name ->
            NoticeAction.values().firstOrNull { it.name == name }
        }
        announce(kind, title, text, action)
    }

    private companion object {
        const val KEY_TONE = "tone"
        const val KEY_TITLE = "title"
        const val KEY_TEXT = "text"
        const val KEY_ACTION = "action"
    }
}
