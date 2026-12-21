package com.wifilink.app.ui

/** A rectangle in pixels of the camera analysis buffer. */
data class CropRect(val left: Int, val top: Int, val width: Int, val height: Int)

/**
 * Where the scan frame sits on screen, in pixels relative to the preview view.
 */
data class ScanWindow(
    val viewWidth: Int,
    val viewHeight: Int,
    val frameLeft: Float,
    val frameTop: Float,
    val frameWidth: Float,
    val frameHeight: Float
)

/**
 * Works out which part of a camera analysis frame lies inside the on-screen scan frame.
 *
 * PreviewView fills its bounds with the camera image, scaling it up and cropping the overflow
 * ("fill center"). The preview and analysis streams are requested with the same aspect-ratio
 * strategy (16:9 preferred, the same fallback otherwise), so a point in the view maps linearly
 * to the upright analysis image. All inputs are plain numbers, which keeps this testable
 * without Android.
 */
object ScanGeometry {

    /**
     * @param bufferWidth width of the analysis buffer (sensor orientation)
     * @param bufferHeight height of the analysis buffer (sensor orientation)
     * @param rotationDegrees clockwise rotation that makes the buffer upright
     * @return the crop in buffer pixels, or null when there is nothing to read
     */
    fun cropFor(
        bufferWidth: Int,
        bufferHeight: Int,
        rotationDegrees: Int,
        window: ScanWindow
    ): CropRect? {
        if (bufferWidth <= 0 || bufferHeight <= 0) return null
        if (window.viewWidth <= 0 || window.viewHeight <= 0) return null
        if (window.frameWidth <= 0f || window.frameHeight <= 0f) return null

        val rotation = ((rotationDegrees % 360) + 360) % 360
        if (rotation != 0 && rotation != 90 && rotation != 180 && rotation != 270) return null
        val sideways = rotation == 90 || rotation == 270
        val uprightWidth = if (sideways) bufferHeight else bufferWidth
        val uprightHeight = if (sideways) bufferWidth else bufferHeight

        // PreviewView's "fill center": scale the upright image to cover the view, then centre it.
        val scale = maxOf(
            window.viewWidth.toFloat() / uprightWidth,
            window.viewHeight.toFloat() / uprightHeight
        )
        val offsetX = (window.viewWidth - uprightWidth * scale) / 2f
        val offsetY = (window.viewHeight - uprightHeight * scale) / 2f

        // The scan frame in upright image pixels, clamped to the image bounds.
        val maxUx = uprightWidth.toFloat()
        val maxUy = uprightHeight.toFloat()
        val uLeft = ((window.frameLeft - offsetX) / scale).coerceIn(0f, maxUx)
        val uTop = ((window.frameTop - offsetY) / scale).coerceIn(0f, maxUy)
        val uRight = ((window.frameLeft + window.frameWidth - offsetX) / scale).coerceIn(0f, maxUx)
        val uBottom = ((window.frameTop + window.frameHeight - offsetY) / scale).coerceIn(0f, maxUy)
        if (uRight <= uLeft || uBottom <= uTop) return null

        // Rotate the upright rectangle back into buffer coordinates.
        val bufferLeft: Float
        val bufferTop: Float
        val bufferRight: Float
        val bufferBottom: Float
        when (rotation) {
            0 -> {
                bufferLeft = uLeft
                bufferTop = uTop
                bufferRight = uRight
                bufferBottom = uBottom
            }
            90 -> {
                bufferLeft = uTop
                bufferTop = bufferHeight - uRight
                bufferRight = uBottom
                bufferBottom = bufferHeight - uLeft
            }
            180 -> {
                bufferLeft = bufferWidth - uRight
                bufferTop = bufferHeight - uBottom
                bufferRight = bufferWidth - uLeft
                bufferBottom = bufferHeight - uTop
            }
            else -> { // 270
                bufferLeft = bufferWidth - uBottom
                bufferTop = uLeft
                bufferRight = bufferWidth - uTop
                bufferBottom = uRight
            }
        }

        val left = kotlin.math.floor(bufferLeft.toDouble()).toInt().coerceIn(0, bufferWidth)
        val top = kotlin.math.floor(bufferTop.toDouble()).toInt().coerceIn(0, bufferHeight)
        val right = kotlin.math.ceil(bufferRight.toDouble()).toInt().coerceIn(0, bufferWidth)
        val bottom = kotlin.math.ceil(bufferBottom.toDouble()).toInt().coerceIn(0, bufferHeight)
        val width = right - left
        val height = bottom - top
        if (width <= 0 || height <= 0) return null
        return CropRect(left, top, width, height)
    }
}
