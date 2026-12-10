package bsd.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import bsd.app.data.PhotoStore
import org.junit.Assert.*
import org.junit.Test
import java.util.Base64
import kotlin.math.abs

class PhotoOrientationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val store = PhotoStore(context)
    private val palette = listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW)

    @Test fun exifOrientationIsBakedIntoBothPreviewAndOutboundJpeg() {
        val expected = mapOf(
            null to listOf(0, 1, 2, 3), 1 to listOf(0, 1, 2, 3),
            2 to listOf(1, 0, 3, 2), 3 to listOf(3, 2, 1, 0), 4 to listOf(2, 3, 0, 1),
            5 to listOf(0, 2, 1, 3), 6 to listOf(2, 0, 3, 1),
            7 to listOf(3, 1, 2, 0), 8 to listOf(1, 3, 0, 2)
        )
        for ((orientation, corners) in expected) {
            withPhoto(120, 80, orientation) { id ->
                val swapped = orientation != null && orientation >= 5
                val width = if (swapped) 80 else 120
                val height = if (swapped) 120 else 80
                checkPixels(store.preview(id), width, height, corners, "preview EXIF $orientation")
                val jpeg = outboundBytes(id)
                checkPixels(requireNotNull(BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)),
                    width, height, corners, "request EXIF $orientation")
                val exif = ExifInterface(jpeg.inputStream())
                // The encoded pixels are already upright; stale orientation must not rotate them twice.
                assertTrue(exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) in 0..1)
            }
        }
    }

    @Test fun rotatedPhotoRetainsAspectRatioAndRespectsEachPixelBound() {
        withPhoto(2200, 1100, 6) { id ->
            val clockwise = listOf(2, 0, 3, 1)
            checkPixels(store.preview(id), 320, 640, clockwise, "bounded preview")
            val jpeg = outboundBytes(id)
            checkPixels(requireNotNull(BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)),
                1024, 2048, clockwise, "bounded request")
        }
    }

    private fun withPhoto(width: Int, height: Int, orientation: Int?, test: (String) -> Unit) {
        val (id, uri) = store.newCapture()
        try {
            val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                val canvas = android.graphics.Canvas(image)
                val paint = android.graphics.Paint()
                for (i in palette.indices) {
                    val x = (i % 2) * width / 2f
                    val y = (i / 2) * height / 2f
                    paint.color = palette[i]
                    canvas.drawRect(x, y, x + width / 2f, y + height / 2f, paint)
                }
                requireNotNull(context.contentResolver.openOutputStream(uri)).use {
                    assertTrue(image.compress(Bitmap.CompressFormat.JPEG, 98, it))
                }
            } finally { image.recycle() }
            if (orientation != null) {
                requireNotNull(context.contentResolver.openFileDescriptor(uri, "rw")).use {
                    ExifInterface(it.fileDescriptor).apply {
                        setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                        saveAttributes()
                    }
                }
            }
            test(id)
        } finally { store.delete(id) }
    }

    private fun outboundBytes(id: String): ByteArray {
        val dataUrl = store.dataUrl(id)
        val prefix = "data:image/jpeg;base64,"
        assertTrue(dataUrl.startsWith(prefix))
        return Base64.getDecoder().decode(dataUrl.removePrefix(prefix))
    }

    private fun checkPixels(bitmap: Bitmap, w: Int, h: Int, corners: List<Int>, label: String) {
        try {
            assertEquals("$label width", w, bitmap.width)
            assertEquals("$label height", h, bitmap.height)
            for ((i, corner) in corners.withIndex()) {
                val src = palette[corner]
                val actual = bitmap.getPixel(w * (1 + 2 * (i % 2)) / 4, h * (1 + 2 * (i / 2)) / 4)
                assertTrue("$label quadrant $i: expected ${src.toUInt().toString(16)}, got ${actual.toUInt().toString(16)}",
                    abs(Color.red(actual) - Color.red(src)) < 24 &&
                        abs(Color.green(actual) - Color.green(src)) < 24 &&
                        abs(Color.blue(actual) - Color.blue(src)) < 24)
            }
        } finally { bitmap.recycle() }
    }
}
