package com.wifilink.app

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Size
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.wifilink.app.databinding.ActivityScanBinding
import com.wifilink.app.ui.QrDecoder
import com.wifilink.app.ui.ScanGeometry
import com.wifilink.app.ui.ScanWindow
import com.wifilink.app.ui.clearOfSystemBars
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Live camera scanner: decodes QR codes locally and returns the first Wi-Fi payload. */
class ScanActivity : AppCompatActivity() {

    companion object {
        const val PAYLOAD = "com.wifilink.app.extra.PAYLOAD"
    }

    private lateinit var ui: ActivityScanBinding
    private var cameraProvider: ProcessCameraProvider? = null
    private var worker: ExecutorService? = null
    private var camera: Camera? = null
    private var torchOn = false
    private var cameraStarted = false
    private var scanLineAnimator: ObjectAnimator? = null
    private var hintShowsOther = false

    /** Updated on the UI thread whenever the preview or scan frame is laid out. */
    @Volatile
    private var scanWindow: ScanWindow? = null
    private val decoder = QrDecoder()
    private val finished = AtomicBoolean(false)
    private val vibrator by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private val resetHint = Runnable {
        hintShowsOther = false
        ui.scanHint.setText(R.string.scan_tip)
    }

    private val scanLayoutListener =
        View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateScanWindow() }

    private val askCamera =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
            if (allowed) startCamera() else showProblem(R.string.camera_denied)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Scanner keeps its own dark system bars regardless of the app theme.
        setTheme(R.style.Theme_WiFiLink_Scan)
        super.onCreate(savedInstanceState)
        ui = ActivityScanBinding.inflate(layoutInflater)
        setContentView(ui.root)
        ui.root.clearOfSystemBars()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // ScanGeometry assumes the preview fills its bounds with a centre crop.
        ui.preview.scaleType = PreviewView.ScaleType.FILL_CENTER
        ui.preview.addOnLayoutChangeListener(scanLayoutListener)
        ui.scanFrame.addOnLayoutChangeListener(scanLayoutListener)

        ui.cancelScan.setOnClickListener { finish() }
        ui.grantCamera.setOnClickListener {
            if (hasCameraPermission()) startCamera() else askCamera.launch(Manifest.permission.CAMERA)
        }
        ui.openSettings.setOnClickListener { openAppSettings() }
        ui.torch.setOnClickListener { flipTorch() }
        setUpScanLine()

        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
            showProblem(R.string.no_camera, canRetry = false)
            return
        }
        if (hasCameraPermission()) startCamera() else {
            showProblem(R.string.camera_needed)
            askCamera.launch(Manifest.permission.CAMERA)
        }
    }

    private fun hasCameraPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    /** Records where the scan frame sits relative to the preview so frames can be cropped to it. */
    private fun updateScanWindow() {
        val preview = ui.preview
        val frame = ui.scanFrame
        if (preview.width <= 0 || preview.height <= 0 || frame.width <= 0 || frame.height <= 0) {
            scanWindow = null
            return
        }
        scanWindow = ScanWindow(
            viewWidth = preview.width,
            viewHeight = preview.height,
            frameLeft = (frame.left - preview.left).toFloat(),
            frameTop = (frame.top - preview.top).toFloat(),
            frameWidth = frame.width.toFloat(),
            frameHeight = frame.height.toFloat()
        )
    }

    private fun showProblem(
        @StringRes message: Int,
        canRetry: Boolean = true,
        @StringRes buttonText: Int = R.string.allow_camera
    ) {
        stopScanLine()
        ui.problemPanel.visibility = View.VISIBLE
        ui.problemText.setText(message)
        ui.grantCamera.setText(buttonText)
        ui.grantCamera.visibility = if (canRetry) View.VISIBLE else View.GONE
        ui.openSettings.visibility = if (canRetry) View.VISIBLE else View.GONE
        ui.scanHint.visibility = View.GONE
        ui.torch.visibility = View.GONE
    }

    private fun startCamera() {
        if (cameraStarted) return
        cameraStarted = true
        ui.problemPanel.visibility = View.GONE
        ui.scanHint.visibility = View.VISIBLE
        hintShowsOther = false
        ui.scanHint.removeCallbacks(resetHint)
        ui.scanHint.setText(R.string.scan_tip)

        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (isDestroyed || isFinishing) return@addListener
            try {
                cameraProvider = future.get()
                bind()
            } catch (e: Exception) {
                cameraStarted = false
                showProblem(R.string.camera_busy, buttonText = R.string.try_again)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun bind() {
        val provider = cameraProvider ?: return
        if (!provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
            showProblem(R.string.no_camera, canRetry = false)
            return
        }
        try {
            // Both streams prefer the same 16:9 field of view and fall back together when a
            // device cannot provide it, so the preview and the analysis image stay aligned with
            // the on-screen scan frame (ScanGeometry uses the actual analysis dimensions).
            val previewSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                .build()
            val analysisSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(1280, 720),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
                .build()

            val viewFinder = Preview.Builder()
                .setResolutionSelector(previewSelector)
                .build().also {
                    it.setSurfaceProvider(ui.preview.surfaceProvider)
                }
            val frames = ImageAnalysis.Builder()
                .setResolutionSelector(analysisSelector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            val executor = worker ?: Executors.newSingleThreadExecutor().also { worker = it }
            frames.setAnalyzer(executor) { readFrame(it) }

            provider.unbindAll()
            camera = provider.bindToLifecycle(
                this, CameraSelector.DEFAULT_BACK_CAMERA, viewFinder, frames
            )
            // A fresh binding starts with the torch off; keep the button in sync.
            torchOn = false
            ui.torch.alpha = 0.6f
            ui.torch.visibility = if (camera?.cameraInfo?.hasFlashUnit() == true) {
                View.VISIBLE
            } else {
                View.GONE
            }
            startScanLine()
        } catch (e: Exception) {
            cameraStarted = false
            showProblem(R.string.camera_busy, buttonText = R.string.try_again)
        }
    }

    private fun flipTorch() {
        val cam = camera ?: return
        torchOn = !torchOn
        cam.cameraControl.enableTorch(torchOn)
        ui.torch.alpha = if (torchOn) 1f else 0.6f
    }

    /** Thin line sweeping inside the frame so the scanner visibly feels alive. */
    private fun setUpScanLine() {
        val travel = resources.displayMetrics.density * 108f
        scanLineAnimator = ObjectAnimator.ofFloat(
            ui.scanLine, View.TRANSLATION_Y, -travel, travel
        ).apply {
            duration = 1700L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
        }
    }

    private fun startScanLine() {
        val animator = scanLineAnimator ?: return
        ui.scanLine.visibility = View.VISIBLE
        // Honour the system "Remove animations" setting: show a calm static line instead.
        if (!ValueAnimator.areAnimatorsEnabled()) {
            ui.scanLine.translationY = 0f
            return
        }
        if (!animator.isStarted) animator.start() else if (animator.isPaused) animator.resume()
    }

    private fun stopScanLine() {
        scanLineAnimator?.let { if (it.isStarted && !it.isPaused) it.pause() }
        ui.scanLine.visibility = View.INVISIBLE
    }

    override fun onPause() {
        super.onPause()
        scanLineAnimator?.let { if (it.isStarted && !it.isPaused) it.pause() }
    }

    override fun onResume() {
        super.onResume()
        val animator = scanLineAnimator
        if (ui.scanLine.visibility == View.VISIBLE && animator != null && animator.isPaused) {
            animator.resume()
        }
        // Coming back from system settings with camera access granted: start right away.
        if (!cameraStarted && hasCameraPermission() &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
        ) {
            startCamera()
        }
    }

    /**
     * Runs on the analysis thread; only the area inside the on-screen scan frame is decoded,
     * so a QR code lying outside the frame is ignored.
     */
    private fun readFrame(frame: ImageProxy) {
        try {
            if (finished.get()) return
            val window = scanWindow ?: return
            val crop = ScanGeometry.cropFor(
                frame.width,
                frame.height,
                frame.imageInfo.rotationDegrees,
                window
            ) ?: return

            val plane = frame.planes[0]
            val buffer = plane.buffer
            val stride = plane.rowStride
            val luma = ByteArray(crop.width * crop.height)
            for (row in 0 until crop.height) {
                val position = (crop.top + row) * stride + crop.left
                if (position + crop.width > buffer.limit()) return
                buffer.position(position)
                buffer.get(luma, row * crop.width, crop.width)
            }

            val text = decoder.read(luma, crop.width, crop.height)
            if (text != null) runOnUiThread { handleText(text) }
        } catch (e: Exception) {
            // A broken frame must never kill the scanner.
        } finally {
            frame.close()
        }
    }

    private fun handleText(raw: String) {
        if (isFinishing || isDestroyed || finished.get()) return
        if (!raw.trim().startsWith("WIFI:", ignoreCase = true)) {
            // Frames arrive many times a second; only touch the hint when its text changes.
            if (!hintShowsOther) {
                hintShowsOther = true
                ui.scanHint.setText(R.string.scan_other_code)
            }
            ui.scanHint.removeCallbacks(resetHint)
            ui.scanHint.postDelayed(resetHint, 2500)
            return
        }
        if (finished.compareAndSet(false, true)) {
            vibrateOnSuccess()
            setResult(RESULT_OK, Intent().putExtra(PAYLOAD, raw))
            finish()
        }
    }

    /** A short two-pulse pattern confirms the scan even in a silent pocket. */
    private fun vibrateOnSuccess() {
        val vib = vibrator ?: return
        try {
            vib.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 70, 45, 110), -1))
        } catch (e: Exception) {
            // Some devices restrict vibration; scanning still succeeds.
        }
    }

    private fun openAppSettings() {
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
            )
        } catch (e: Exception) {
            // Nothing else to do here.
        }
    }

    override fun onDestroy() {
        ui.preview.removeOnLayoutChangeListener(scanLayoutListener)
        ui.scanFrame.removeOnLayoutChangeListener(scanLayoutListener)
        ui.scanHint.removeCallbacks(resetHint)
        scanLineAnimator?.cancel()
        scanLineAnimator = null
        try {
            cameraProvider?.unbindAll()
        } catch (e: Exception) {
            // ignore
        }
        worker?.shutdown()
        super.onDestroy()
    }
}
