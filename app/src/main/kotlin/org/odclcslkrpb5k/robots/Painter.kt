package org.odclcslkrpb5k.robots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint as Brush
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.odclcslkrpb5k.robots.core.Paint
import org.odclcslkrpb5k.robots.core.Point
import org.odclcslkrpb5k.robots.core.Robot
import org.odclcslkrpb5k.robots.core.Room
import org.odclcslkrpb5k.robots.core.Sprite
import org.odclcslkrpb5k.robots.core.Sprites
import org.odclcslkrpb5k.robots.core.World

/**
 * Draws a room being played: its walls (a dark blue core with a thin light-blue skin where they
 * face the floor), the robots with their scanning eyes, shots, popping robots, and her, pulsing
 * when zapped; over it, her score and the best. Pixel art is scaled without smoothing, so it stays
 * crisp. Main thread or the render thread only.
 */
class Painter {
    private val crisp = Brush().apply { isFilterBitmap = false }
    private val fill = Brush()
    private val text =
        Brush(Brush.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            isFakeBoldText = true
            setShadowLayer(SHADOW, 0f, 0f, Color.BLACK)
        }
    private val rect = RectF()
    private val flip = Matrix()
    private val player: List<Bitmap> = Sprites.PLAYER.map { bitmap(it, Sprites.BASE) }
    private val robots: Map<Paint, List<Bitmap>> =
        Paint.entries.associateWith { p -> Sprites.ROBOT.map { bitmap(it, Sprites.palette(p)) } }
    private var walls: Bitmap? = null
    private var wallsOf: Room? = null

    /** Pixels a tile, and where the room's top-left corner is on the screen. */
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
        walls = null
        text.textSize = tile * TEXT
    }

    /** Draws [world], [best] being the best score; [wipe] (0 to 1) of the screen still black. */
    fun draw(canvas: Canvas, world: World, best: Int, wipe: Wipe?) {
        canvas.drawColor(FLOOR)
        val w =
            walls?.takeIf { wallsOf === world.room }
                ?: wallsFor(world.room).also {
                    walls = it
                    wallsOf = world.room
                }
        canvas.drawBitmap(w, left, top, crisp)
        for (r in world.robots) robot(canvas, r, world.tick)
        for (s in world.shots) {
            fill.color = if (s.mine) Color.WHITE else Sprites.colors(world.robots[s.by].paint).first
            val half = SHOT_SIZE / 2
            box(canvas, s.x - half, s.y - half, SHOT_SIZE, SHOT_SIZE)
        }
        her(canvas, world)
        canvas.drawText("${world.score}", tile * SCORE_X, top + tile * SCORE_Y, text)
        val bestText = "★ $best"
        canvas.drawText(
            bestText,
            canvas.width - tile * SCORE_X - text.measureText(bestText),
            top + tile * SCORE_Y,
            text,
        )
        wipe?.let { wipe(canvas, it) }
    }

    /** She walks with her legs, or pulses and jitters while the electricity has her. */
    private fun her(canvas: Canvas, world: World) {
        val zapped = world.zappedAt
        val frame = if (world.walking) ((world.tick / STEP_TICKS) % player.size).toInt() else 0
        if (zapped == null) {
            sprite(canvas, player[frame], Point(world.x, world.y), PLAYER_W, flipped = false)
            return
        }
        val t = world.tick - zapped
        val on = (t / PULSE_TICKS) % 2 == 0L
        val jitter = if (on) JITTER else -JITTER
        sprite(canvas, player[0], Point(world.x + jitter, world.y), PLAYER_W, flipped = !on)
        // A ring of electricity round her, growing and shrinking.
        fill.color = if (on) ZAP_A else ZAP_B
        val r = ZAP_RING * (1f + sin(t * ZAP_SPEED).toFloat() * ZAP_SWELL)
        for (i in 0 until SPARKS) {
            val a = i * 2 * Math.PI / SPARKS + t * SPARK_SPIN
            box(
                canvas,
                world.x + (cos(a) * r).toFloat(),
                world.y + (sin(a) * r).toFloat(),
                SPARK,
                SPARK,
            )
        }
    }

    private fun robot(canvas: Canvas, r: Robot, tick: Long) {
        val popped = r.poppedAt
        if (popped != null) {
            val t = tick - popped
            if (t < POP_TICKS) pop(canvas, r, t)
            return
        }
        val frames = robots.getValue(r.paint)
        val frame = if (r.awake) ((tick / ROBOT_STEP_TICKS) % frames.size).toInt() else 0
        sprite(canvas, frames[frame], Point(r.x, r.y), ROBOT_W, flipped = false)
        // The eye sweeps along the visor: slowly while it waits, fast once it has seen her.
        val period = if (r.awake) EYE_FAST else EYE_SLOW
        val phase = (tick % period).toFloat() / period
        val along = 1f - abs(1f - 2f * phase)
        val px = ROBOT_W / Sprites.ROBOT_STAND.width
        val x =
            r.x - ROBOT_W / 2 +
                px * (Sprites.EYE_FROM + along * (Sprites.EYE_TO - Sprites.EYE_FROM - 1))
        val y = r.y - ROBOT_H / 2 + px * Sprites.EYE_ROW
        fill.color = if (r.awake) EYE_AWAKE else EYE
        box(canvas, x, y, px * 2, px)
    }

    /** A popped robot: its pieces fly out like a burst balloon's, and fade. */
    private fun pop(canvas: Canvas, r: Robot, t: Long) {
        val k = t.toFloat() / POP_TICKS
        val color = Sprites.colors(r.paint).first
        fill.color =
            Color.argb(
                ((1 - k) * OPAQUE).toInt(),
                Color.red(color),
                Color.green(color),
                Color.blue(color),
            )
        for (i in 0 until PIECES) {
            val a = i * 2 * Math.PI / PIECES + i * PIECE_TWIST
            val d = k * POP_REACH * (1 + (i % 3) * PIECE_SPREAD)
            box(canvas, r.x + (cos(a) * d).toFloat(), r.y + (sin(a) * d).toFloat(), PIECE, PIECE)
        }
    }

    /** Black over the part of the room not yet wiped in, from the side she came in by. */
    private fun wipe(canvas: Canvas, w: Wipe) {
        fill.color = Color.BLACK
        val width = canvas.width.toFloat()
        val height = canvas.height.toFloat()
        val k = w.left
        when (w.from) {
            org.odclcslkrpb5k.robots.core.Side.WEST ->
                canvas.drawRect(width * (1 - k), 0f, width, height, fill)
            org.odclcslkrpb5k.robots.core.Side.EAST ->
                canvas.drawRect(0f, 0f, width * k, height, fill)
            org.odclcslkrpb5k.robots.core.Side.NORTH ->
                canvas.drawRect(0f, height * (1 - k), width, height, fill)
            org.odclcslkrpb5k.robots.core.Side.SOUTH ->
                canvas.drawRect(0f, 0f, width, height * k, fill)
        }
    }

    /** A box in tiles, top-left ([x], [y]). */
    private fun box(canvas: Canvas, x: Float, y: Float, w: Float, h: Float) {
        rect.set(left + x * tile, top + y * tile, left + (x + w) * tile, top + (y + h) * tile)
        canvas.drawRect(rect, fill)
    }

    /** A sprite [width] tiles wide, keeping its shape, centred on [at]. */
    private fun sprite(canvas: Canvas, b: Bitmap, at: Point, width: Float, flipped: Boolean) {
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

    /** The room's walls once, as a bitmap the room's size. */
    private fun wallsFor(room: Room): Bitmap {
        val t = tile
        val b =
            createBitmap(
                (Room.COLS * t).toInt().coerceAtLeast(1),
                (Room.ROWS * t).toInt().coerceAtLeast(1),
            )
        val c = Canvas(b)
        val skin = (t * SKIN).coerceAtLeast(1f)
        for (y in 0 until Room.ROWS) for (x in 0 until Room.COLS) {
            if (!room.wall(x, y)) continue
            fill.color = CORE
            c.drawRect(x * t, y * t, (x + 1) * t, (y + 1) * t, fill)
            fill.color = SKIN_COLOR
            if (open(room, x - 1, y)) c.drawRect(x * t, y * t, x * t + skin, (y + 1) * t, fill)
            if (open(room, x + 1, y))
                c.drawRect((x + 1) * t - skin, y * t, (x + 1) * t, (y + 1) * t, fill)
            if (open(room, x, y - 1)) c.drawRect(x * t, y * t, (x + 1) * t, y * t + skin, fill)
            if (open(room, x, y + 1))
                c.drawRect(x * t, (y + 1) * t - skin, (x + 1) * t, (y + 1) * t, fill)
        }
        return b
    }

    /**
     * Floor inside the room (off its edge is not floor: no skin on the outside of the outer wall).
     */
    private fun open(room: Room, x: Int, y: Int) =
        x in 0 until Room.COLS && y in 0 until Room.ROWS && !room.wall(x, y)

    private fun bitmap(sprite: Sprite, palette: Map<Char, Int>): Bitmap =
        Bitmap.createBitmap(
            sprite.pixels(palette),
            sprite.width,
            sprite.height,
            Bitmap.Config.ARGB_8888,
        )

    private companion object {
        const val FLOOR = 0xFF000000.toInt()
        const val CORE = 0xFF1A237E.toInt()
        const val SKIN_COLOR = 0xFF64B5F6.toInt()
        const val SKIN = 0.14f
        const val PLAYER_W = 1f
        const val ROBOT_W = 1.5f
        const val ROBOT_H = 2f
        const val SHOT_SIZE = 0.22f
        const val STEP_TICKS = 8L
        const val ROBOT_STEP_TICKS = 14L
        const val EYE_SLOW = 120L
        const val EYE_FAST = 40L
        const val EYE = 0xFFFFEB3B.toInt()
        const val EYE_AWAKE = 0xFFFF1744.toInt()
        const val PULSE_TICKS = 4L
        const val JITTER = 0.06f
        const val ZAP_A = 0xFFFFFF00.toInt()
        const val ZAP_B = 0xFF00E5FF.toInt()
        const val ZAP_RING = 1.2f
        const val ZAP_SPEED = 0.5
        const val ZAP_SWELL = 0.25f
        const val SPARKS = 10
        const val SPARK = 0.18f
        const val SPARK_SPIN = 0.2
        const val POP_TICKS = 30L
        const val PIECES = 14
        const val PIECE = 0.2f
        const val PIECE_TWIST = 0.37
        const val PIECE_SPREAD = 0.3f
        const val POP_REACH = 1.8f
        const val OPAQUE = 255
        const val TEXT = 0.7f
        const val SCORE_X = 0.4f
        const val SCORE_Y = 0.75f
        const val SHADOW = 6f
    }
}

/** A wipe into a new room: from the side she came in by, with [left] (1 to 0) still black. */
class Wipe(val from: org.odclcslkrpb5k.robots.core.Side, val left: Float)
