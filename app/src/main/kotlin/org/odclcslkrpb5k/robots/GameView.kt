package org.odclcslkrpb5k.robots

import android.content.Context
import android.view.Choreographer
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import org.odclcslkrpb5k.robots.adapters.Speaker
import org.odclcslkrpb5k.robots.core.Event
import org.odclcslkrpb5k.robots.core.Input
import org.odclcslkrpb5k.robots.core.Point
import org.odclcslkrpb5k.robots.core.Session
import org.odclcslkrpb5k.robots.core.Tones
import org.odclcslkrpb5k.robots.core.World

/**
 * The game's screen. Each display frame (Choreographer) runs as many fixed ticks as the time since
 * the last frame holds, then draws once, so it plays at the same speed at 60 or 90 Hz. The game is
 * a core [Session]: the world lives there, never in a copy here.
 *
 * Touch: one finger held on the room walks her towards it, and lifting it stops her. A second
 * finger that lands within [TAP_MS] of the first is a two-finger tap: she fires at the point
 * between them (and the first finger does not walk her). A second finger that lands while the first
 * is already walking her fires at the second finger, and she keeps walking.
 */
class GameView(context: Context) :
    SurfaceView(context), SurfaceHolder.Callback, Choreographer.FrameCallback {
    private val painter = Painter()
    private val speaker = Speaker()
    private var surface = false
    private var running = false
    private var lastNanos = 0L
    private var owed = 0L

    /** The game being played; set before the view is resumed. */
    var session: Session? = null

    /** The best score so far: shown, and raised as she passes it. */
    var best: Int = 0
        set(value) {
            if (!loadedBest) bestBefore = value
            field = value
        }

    /** The best before this game: passing it makes the trophy bounce. */
    private var bestBefore = 0

    /** Set once the saved best is read; from then on [best] rises with her score. */
    var loadedBest = false

    /** Hears of every room she enters, and the score so far (to save a new best). */
    var onRoom: (World) -> Unit = {}

    private var walkPointer = NONE
    private var walkTo: Point? = null
    private var firstDownAt = 0L
    private var fireAt: Point? = null
    private var shownEntered = 0
    private var wipeAt = 0L

    init {
        holder.addCallback(this)
    }

    fun resume() {
        running = true
        lastNanos = 0L
        if (surface) schedule()
    }

    fun pause() {
        running = false
        walkPointer = NONE
        walkTo = null
        fireAt = null
        Choreographer.getInstance().removeFrameCallback(this)
    }

    private fun schedule() {
        Choreographer.getInstance().removeFrameCallback(this)
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surface = true
        if (running) schedule()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        painter.layout(width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surface = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        val s = session
        if (!running || !surface || s == null) return
        val elapsed = if (lastNanos == 0L) 0L else frameTimeNanos - lastNanos
        lastNanos = frameTimeNanos
        // A long stall (the app was in the background) is not played back as a burst of ticks.
        owed = (owed + elapsed).coerceAtMost(MAX_OWED_NANOS)
        val wiping = frameTimeNanos - wipeAt < WIPE_NANOS
        while (owed >= TICK_NANOS) {
            owed -= TICK_NANOS
            // The room holds still while it wipes in.
            if (!wiping) {
                s.step(Input(walkTo, fireAt)) { sound(it) }
                fireAt = null
            }
        }
        if (s.entered != shownEntered) {
            shownEntered = s.entered
            wipeAt = frameTimeNanos
            walkTo = null
            walkPointer = NONE
            onRoom(s.world)
        }
        if (s.world.score > best) best = s.world.score
        val canvas = holder.lockHardwareCanvas()
        if (canvas != null) {
            val k = (frameTimeNanos - wipeAt).toFloat() / WIPE_NANOS
            val from = s.world.leftBy?.opposite ?: entrySide(s)
            val wipe = if (k < 1f && from != null) Wipe(from, 1f - k) else null
            painter.draw(canvas, s.world, Best(best, beaten = s.world.score > bestBefore), wipe)
            holder.unlockCanvasAndPost(canvas)
        }
        schedule()
    }

    /** The side of the room she came in by: the door nearest where she entered. */
    private fun entrySide(s: Session) =
        s.world.room.doors.minByOrNull { side ->
            val e = org.odclcslkrpb5k.robots.core.Room.entry(side)
            kotlin.math.hypot(e.x - s.world.entry.x, e.y - s.world.entry.y)
        }

    private fun sound(event: Event) {
        val tone =
            when (event) {
                Event.ZAP -> Tones.ZAP
                Event.SHIELD -> Tones.SHIELD
                Event.PICKUP -> Tones.PICKUP
                Event.POP -> Tones.POP
                Event.LEFT -> Tones.ENTER
                Event.WOKE -> Tones.WOKE
                Event.SHOT -> Tones.SHOT
                Event.ROBOT_SHOT -> Tones.ROBOT_SHOT
            }
        speaker.play(tone)
    }

    /** The view is gone for good: its sounds are let go. */
    fun release() = speaker.release()

    /** A screen point in the room's tiles. */
    private fun room(x: Float, y: Float) =
        Point((x - painter.left) / painter.tile, (y - painter.top) / painter.tile)

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val i = event.actionIndex
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                walkPointer = event.getPointerId(i)
                firstDownAt = event.eventTime
                walkTo = room(event.getX(i), event.getY(i))
            }
            MotionEvent.ACTION_POINTER_DOWN -> secondFinger(event, i)
            MotionEvent.ACTION_MOVE -> {
                val p = event.findPointerIndex(walkPointer)
                if (p >= 0) walkTo = room(event.getX(p), event.getY(p))
            }
            MotionEvent.ACTION_POINTER_UP ->
                if (event.getPointerId(i) == walkPointer) {
                    walkPointer = NONE
                    walkTo = null
                }
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                walkPointer = NONE
                walkTo = null
                performClick()
            }
            else -> Unit
        }
        return true
    }

    /** A second finger: a two-finger tap fires between them; while walking, fires at it. */
    private fun secondFinger(event: MotionEvent, i: Int) {
        val walker = event.findPointerIndex(walkPointer)
        if (walker < 0) return
        if (event.eventTime - firstDownAt < TAP_MS) {
            fireAt =
                room(
                    (event.getX(walker) + event.getX(i)) / 2,
                    (event.getY(walker) + event.getY(i)) / 2,
                )
            walkPointer = NONE
            walkTo = null
        } else {
            fireAt = room(event.getX(i), event.getY(i))
        }
    }

    override fun performClick(): Boolean = super.performClick()

    companion object {
        /** Two fingers landing this close together, in milliseconds, are one two-finger tap. */
        const val TAP_MS: Long = 200
        private const val NONE = -1
        private const val NANOS_PER_SECOND = 1e9
        private const val TICK_NANOS = (NANOS_PER_SECOND / World.RATE).toLong()
        private const val MAX_OWED_NANOS = TICK_NANOS * 6
        private const val WIPE_NANOS = 350_000_000L
    }
}
