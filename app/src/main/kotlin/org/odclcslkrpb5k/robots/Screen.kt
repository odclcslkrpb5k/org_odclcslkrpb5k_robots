package org.odclcslkrpb5k.robots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint as Brush
import android.graphics.RectF
import org.odclcslkrpb5k.robots.core.Point
import org.odclcslkrpb5k.robots.core.Room
import org.odclcslkrpb5k.robots.core.Sprite

/**
 * Where the room sits on the screen ([tile] pixels a tile, its top-left at [left], [top]), and
 * drawing in tiles: boxes, and pixel art scaled without smoothing so it stays crisp.
 */
class Screen {
    private val crisp = Brush().apply { isFilterBitmap = false }
    private val rect = RectF()
    private val flip = Matrix()

    var tile: Float = 1f
        private set

    var left: Float = 0f
        private set

    var top: Float = 0f
        private set

    /** Fits the room into a [width] by [height] screen, centred. */
    fun layout(width: Int, height: Int) {
        tile = minOf(width.toFloat() / Room.COLS, height.toFloat() / Room.ROWS)
        left = (width - tile * Room.COLS) / 2
        top = (height - tile * Room.ROWS) / 2
    }

    /** A box [w] by [h] tiles with its top-left at [at], in [brush]. */
    fun box(canvas: Canvas, brush: Brush, at: Point, w: Float, h: Float) {
        rect.set(
            left + at.x * tile,
            top + at.y * tile,
            left + (at.x + w) * tile,
            top + (at.y + h) * tile,
        )
        canvas.drawRect(rect, brush)
    }

    /**
     * A picture [width] tiles wide, keeping its shape, centred on [at]; [flipped] left for right.
     */
    fun sprite(canvas: Canvas, b: Bitmap, at: Point, width: Float, flipped: Boolean = false) {
        val w = width * tile
        val h = w * b.height / b.width
        val px = left + at.x * tile - w / 2
        val py = top + at.y * tile - h / 2
        if (!flipped) {
            rect.set(px, py, px + w, py + h)
            canvas.drawBitmap(b, null, rect, crisp)
        } else {
            flip.setScale(-w / b.width, h / b.height)
            flip.postTranslate(px + w, py)
            canvas.drawBitmap(b, flip, crisp)
        }
    }

    /** A picture in screen pixels: [width] wide, its top-left at ([x], [y]). */
    fun picture(canvas: Canvas, b: Bitmap, x: Float, y: Float, width: Float) {
        rect.set(x, y, x + width, y + width * b.height / b.width)
        canvas.drawBitmap(b, null, rect, crisp)
    }
}

/** A sprite in a palette, as a bitmap. */
fun pixelBitmap(sprite: Sprite, palette: Map<Char, Int>): Bitmap =
    Bitmap.createBitmap(
        sprite.pixels(palette),
        sprite.width,
        sprite.height,
        Bitmap.Config.ARGB_8888,
    )
