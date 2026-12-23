package dev.lsands.tvhome.photos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.ImageDecoder
import android.graphics.LightingColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.util.Size
import java.io.File
import java.io.IOException

/** Makes a photo fill the screen. Used on a worker thread only. */
class PhotoLoader(private val width: Int, private val height: Int) {
    /** Null if the photo cannot be read. */
    fun load(file: File): Bitmap? = try {
        decode(file)
    } catch (e: IOException) {
        null
    }

    private fun decode(file: File): Bitmap {
        var fills = false
        val photo = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            fills = info.size.width >= info.size.height * WIDE
            val size = scaled(info.size, fills)
            decoder.setTargetSize(size.width, size.height)
            if (fills) {
                val left = (size.width - width) / 2
                val top = (size.height - height) / 2
                decoder.crop = Rect(left, top, left + width, top + height)
            } else {
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        return if (fills) photo else framed(photo)
    }

    /** Large enough to cover the screen, or small enough to fit in it. */
    private fun scaled(size: Size, cover: Boolean): Size {
        val across = width.toFloat() / size.width
        val down = height.toFloat() / size.height
        val scale = if (cover) maxOf(across, down) else minOf(across, down)
        val w = Math.round(size.width * scale)
        val h = Math.round(size.height * scale)
        return if (cover) Size(maxOf(w, width), maxOf(h, height)) else Size(w.coerceIn(1, width), h.coerceIn(1, height))
    }

    /** The whole of a taller photo, in front of a dark blur of itself. */
    private fun framed(photo: Bitmap): Bitmap {
        val screen = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(screen)
        val slice = photo.width * height / width
        val middle = Rect(0, (photo.height - slice) / 2, photo.width, (photo.height + slice) / 2)
        val small = Bitmap.createBitmap(BLUR_WIDTH, BLUR_HEIGHT, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        val step = Bitmap.createScaledBitmap(photo, BLUR_WIDTH * 4, maxOf(1, BLUR_WIDTH * 4 * photo.height / photo.width), true)
        val zoom = step.width.toFloat() / photo.width
        val from = Rect(0, (middle.top * zoom).toInt(), step.width, maxOf(1, (middle.bottom * zoom).toInt()))
        Canvas(small).drawBitmap(step, from, Rect(0, 0, BLUR_WIDTH, BLUR_HEIGHT), paint)
        val pixels = IntArray(BLUR_WIDTH * BLUR_HEIGHT)
        small.getPixels(pixels, 0, BLUR_WIDTH, 0, 0, BLUR_WIDTH, BLUR_HEIGHT)
        repeat(2) { Blur.soften(pixels, BLUR_WIDTH, BLUR_HEIGHT, BLUR_REACH) }
        small.setPixels(pixels, 0, BLUR_WIDTH, 0, 0, BLUR_WIDTH, BLUR_HEIGHT)
        paint.colorFilter = DARKER
        canvas.drawBitmap(small, null, Rect(0, 0, width, height), paint)
        paint.colorFilter = null
        canvas.drawBitmap(photo, (width - photo.width) / 2f, (height - photo.height) / 2f, paint)
        val done = screen.copy(Bitmap.Config.HARDWARE, false) ?: return screen
        for (used in arrayOf(photo, small, step, screen)) used.recycle()
        return done
    }

    private companion object {
        /** From about 3:2 a photo fills the screen and loses little. A phone's 4:3 would lose a quarter. */
        const val WIDE = 1.45f
        const val BLUR_WIDTH = 64
        const val BLUR_HEIGHT = 36
        const val BLUR_REACH = 4
        val DARKER: ColorFilter = LightingColorFilter(0x808080, 0)
    }
}

object Blur {
    /** Each pixel becomes the average of those up to [reach] away, along the rows and then the columns. */
    fun soften(pixels: IntArray, width: Int, height: Int, reach: Int) {
        for (y in 0 until height) line(pixels, y * width, 1, width, reach)
        for (x in 0 until width) line(pixels, x, width, height, reach)
    }

    private fun line(pixels: IntArray, start: Int, step: Int, length: Int, reach: Int) {
        val before = IntArray(length) { pixels[start + it * step] }
        for (i in 0 until length) {
            var red = 0
            var green = 0
            var blue = 0
            for (j in i - reach..i + reach) {
                val pixel = before[j.coerceIn(0, length - 1)]
                red += pixel shr 16 and 0xFF
                green += pixel shr 8 and 0xFF
                blue += pixel and 0xFF
            }
            val count = 2 * reach + 1
            pixels[start + i * step] = 0xFF shl 24 or (red / count shl 16) or (green / count shl 8) or blue / count
        }
    }
}
