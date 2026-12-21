package com.wifilink.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanGeometryTest {

    /** 1080x2280 preview with a 260dp (780px) frame centred: 150px margins, 750px top. */
    private fun window(
        viewWidth: Int = 1080,
        viewHeight: Int = 2280,
        frameLeft: Float = 150f,
        frameTop: Float = 750f,
        frameWidth: Float = 780f,
        frameHeight: Float = 780f
    ) = ScanWindow(viewWidth, viewHeight, frameLeft, frameTop, frameWidth, frameHeight)

    @Test
    fun portraitFrameMapsToCentreSquareOfRotatedBuffer() {
        // Analysis buffer 1280x720 rotated 90 degrees clockwise for portrait.
        val crop = ScanGeometry.cropFor(1280, 720, 90, window())
        assertEquals(CropRect(421, 141, 438, 438), crop)
    }

    @Test
    fun uprightBufferMapsToCentreSquare() {
        val crop = ScanGeometry.cropFor(720, 1280, 0, window())
        assertEquals(CropRect(141, 421, 438, 438), crop)
    }

    @Test
    fun cropIsCentredInTheBufferForEveryRotation() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val sideways = rotation == 90 || rotation == 270
            val bufferWidth = if (sideways) 1280 else 720
            val bufferHeight = if (sideways) 720 else 1280
            val crop = ScanGeometry.cropFor(bufferWidth, bufferHeight, rotation, window())
                ?: error("Expected a crop for rotation $rotation")
            assertTrue("x centre for $rotation", kotlin.math.abs(crop.left + crop.width / 2 - bufferWidth / 2) <= 1)
            assertTrue("y centre for $rotation", kotlin.math.abs(crop.top + crop.height / 2 - bufferHeight / 2) <= 1)
            // The crop must be clearly smaller than the old full-width square of the buffer.
            assertTrue("crop should be tighter than the buffer for $rotation", crop.width < minOf(bufferWidth, bufferHeight))
        }
        // Negative angles are normalised (for example -90 == 270).
        assertEquals(
            ScanGeometry.cropFor(1280, 720, 270, window()),
            ScanGeometry.cropFor(1280, 720, -90, window())
        )
    }

    @Test
    fun rotationDirectionIsRespected() {
        // 1:1 mapping: 720x1280 view, frame in the view's top-left corner.
        val topLeft = window(
            viewWidth = 720, viewHeight = 1280,
            frameLeft = 0f, frameTop = 0f, frameWidth = 100f, frameHeight = 100f
        )
        // Buffer 1280x720 rotated 90 clockwise: the view's top-left is the buffer's bottom-left.
        assertEquals(CropRect(0, 620, 100, 100), ScanGeometry.cropFor(1280, 720, 90, topLeft))
        // Rotated 270: the view's top-left is the buffer's top-right.
        assertEquals(CropRect(1180, 0, 100, 100), ScanGeometry.cropFor(1280, 720, 270, topLeft))
        // Upright buffer 720x1280 rotated 180: the view's top-left is the buffer's bottom-right.
        assertEquals(CropRect(620, 1180, 100, 100), ScanGeometry.cropFor(720, 1280, 180, topLeft))
    }

    @Test
    fun frameOutsideThePreviewIsClamped() {
        val topLeft = window(
            viewWidth = 720, viewHeight = 1280,
            frameLeft = -50f, frameTop = -50f, frameWidth = 100f, frameHeight = 100f
        )
        assertEquals(CropRect(0, 670, 50, 50), ScanGeometry.cropFor(1280, 720, 90, topLeft))
    }

    @Test
    fun oversizedFrameCoversOnlyTheVisiblePreview() {
        // 720x960 view with an 800px frame overflowing sideways: scale is 1, vertical offset -160.
        val overflowing = window(
            viewWidth = 720, viewHeight = 960,
            frameLeft = -40f, frameTop = 80f, frameWidth = 800f, frameHeight = 800f
        )
        assertEquals(CropRect(240, 0, 800, 720), ScanGeometry.cropFor(1280, 720, 90, overflowing))
    }

    @Test
    fun invalidInputsProduceNoCrop() {
        assertNull(ScanGeometry.cropFor(1280, 720, 90, window(viewWidth = 0, viewHeight = 0)))
        assertNull(ScanGeometry.cropFor(1280, 720, 90, window(frameWidth = 0f, frameHeight = 0f)))
        assertNull(ScanGeometry.cropFor(1280, 720, 90, window(frameLeft = 5000f, frameTop = 5000f)))
        assertNull(ScanGeometry.cropFor(1280, 720, 45, window()))
        assertNull(ScanGeometry.cropFor(0, 0, 90, window()))
    }
}
