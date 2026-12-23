package dev.lsands.tvhome.data

import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import dev.lsands.tvhome.looks.Tiles

/** Turns an app's icon into a square tile with Home's corners, at the size it is shown. */
class IconMaker(private val packages: PackageManager, private val size: Int) {
    fun make(activity: ActivityInfo): Bitmap {
        val square = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(square)
        val hasIcon = activity.iconResource != 0
        val banner = if (hasIcon) null else activity.loadBanner(packages)
        val icon = banner ?: activity.loadIcon(packages)
        when {
            banner != null -> drawFitted(canvas, banner, 1f)
            icon is AdaptiveIconDrawable -> drawAdaptive(canvas, icon)
            else -> drawFitted(canvas, icon, if (fillsItsSquare(icon)) 1f else .74f)
        }
        return rounded(square)
    }

    /** An adaptive icon's layers are half as big again as the part that shows. */
    private fun drawAdaptive(canvas: Canvas, icon: AdaptiveIconDrawable) {
        canvas.drawColor(BACKING)
        val extra = size / 4
        for (layer in arrayOf(icon.background, icon.foreground)) {
            layer?.setBounds(-extra, -extra, size + extra, size + extra)
            layer?.draw(canvas)
        }
    }

    private fun drawFitted(canvas: Canvas, picture: Drawable, share: Float) {
        val wide = picture.intrinsicWidth.coerceAtLeast(1)
        val high = picture.intrinsicHeight.coerceAtLeast(1)
        val scale = size * share / maxOf(wide, high)
        val w = Math.round(wide * scale)
        val h = Math.round(high * scale)
        val left = (size - w) / 2
        val top = (size - h) / 2
        canvas.drawColor(if (share == 1f && w != h) cornerColor(picture) else BACKING)
        picture.setBounds(left, top, left + w, top + h)
        picture.draw(canvas)
    }

    private fun fillsItsSquare(icon: Drawable): Boolean {
        if (icon.intrinsicWidth != icon.intrinsicHeight) return false
        val small = small(icon)
        // Not the very corners: many square icons round them a little.
        return listOf(4 to 4, 19 to 4, 4 to 19, 19 to 19).all { (x, y) -> Color.alpha(small.getPixel(x, y)) > 240 } &&
            listOf(12 to 0, 0 to 12, 23 to 12, 12 to 23).all { (x, y) -> Color.alpha(small.getPixel(x, y)) > 240 }
    }

    private fun cornerColor(picture: Drawable) = small(picture).getPixel(1, 1).let { if (Color.alpha(it) > 240) it else BACKING }

    private fun small(picture: Drawable): Bitmap {
        val bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888)
        picture.setBounds(0, 0, 24, 24)
        picture.draw(Canvas(bitmap))
        return bitmap
    }

    private fun rounded(square: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val radius = Tiles.RADIUS / Tiles.SIZE * size
        Canvas(result).drawRoundRect(0f, 0f, size.toFloat(), size.toFloat(), radius, radius, paint)
        return result
    }

    private companion object {
        val BACKING = Color.rgb(36, 42, 58)
    }
}
