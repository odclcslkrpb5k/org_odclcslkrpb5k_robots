package org.odclcslkrpb5k.robots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint as Brush
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.sin
import org.odclcslkrpb5k.robots.core.Item
import org.odclcslkrpb5k.robots.core.Placed
import org.odclcslkrpb5k.robots.core.Point
import org.odclcslkrpb5k.robots.core.SHIELD_HITS
import org.odclcslkrpb5k.robots.core.Sprites
import org.odclcslkrpb5k.robots.core.Weapon
import org.odclcslkrpb5k.robots.core.World

/**
 * What the game adds over the room: the items lying on the floor, her shield, and the scores (hers
 * top left with the weapon she holds; the best top right, gold, with a trophy).
 */
class Overlay(private val screen: Screen) {
    private val items: Map<Item, Bitmap> =
        Item.entries.associateWith { pixelBitmap(Sprites.of(it), Sprites.BASE) }
    private val trophy: Bitmap = pixelBitmap(Sprites.TROPHY, Sprites.BASE)
    private val edge = Brush(Brush.ANTI_ALIAS_FLAG).apply { style = Brush.Style.STROKE }
    private val rect = RectF()
    private val text =
        Brush(Brush.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            isFakeBoldText = true
            setShadowLayer(SHADOW, 0f, 0f, Color.BLACK)
        }

    /** An item on the floor, bobbing gently so it catches the eye. */
    fun item(canvas: Canvas, p: Placed, tick: Long) {
        val bob = sin(tick * ITEM_BOB_SPEED).toFloat() * ITEM_BOB
        screen.sprite(canvas, items.getValue(p.item), Point(p.at.x, p.at.y + bob), ITEM_W)
    }

    /**
     * Her shield: an outline round her that jiggles, faster and fainter as it weakens; white while
     * it keeps her safe after a hit.
     */
    fun shield(canvas: Canvas, world: World) {
        val guarded = world.tick < world.guardUntil
        if (world.shield <= 0 && !guarded) return
        val hits = world.shield.coerceAtLeast(1)
        val period = (SHAKE_SLOWEST * hits / SHIELD_HITS).coerceAtLeast(2)
        val shake = if ((world.tick / period) % 2 == 0L) SHAKE else -SHAKE
        val alpha = (OPAQUE * (FAINTEST + (1 - FAINTEST) * hits / SHIELD_HITS)).toInt()
        val color = if (guarded) Color.WHITE else SHIELD_COLOR
        edge.color = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
        val t = screen.tile
        edge.strokeWidth = t * LINE
        val hw = World.PLAYER_HW + PAD
        val hh = World.PLAYER_HH + PAD
        rect.set(
            screen.left + (world.x - hw + shake) * t,
            screen.top + (world.y - hh - shake) * t,
            screen.left + (world.x + hw - shake) * t,
            screen.top + (world.y + hh + shake) * t,
        )
        canvas.drawRoundRect(rect, t * ROUND, t * ROUND, edge)
    }

    /**
     * Her score top left, the weapon she holds beside it; the best top right, in gold with a
     * trophy, which bounces once she has passed it this game.
     */
    fun scores(canvas: Canvas, world: World, best: Best) {
        val t = screen.tile
        val base = screen.top + t * SCORE_Y
        text.textSize = t * TEXT
        text.color = Color.WHITE
        val score = "${world.score}"
        canvas.drawText(score, t * SCORE_X, base, text)
        if (world.weapon != Weapon.PLAIN) {
            val gun = if (world.weapon == Weapon.SHOTGUN) Item.SHOTGUN else Item.MACHINE_GUN
            val x = t * SCORE_X + text.measureText(score) + t * GAP
            screen.picture(canvas, items.getValue(gun), x, screen.top + t * HUD_TOP, t * HUD_GUN)
        }
        text.color = GOLD
        val number = "${best.score}"
        val numberLeft = canvas.width - t * SCORE_X - text.measureText(number)
        canvas.drawText(number, numberLeft, base, text)
        val bounce =
            if (best.beaten) abs(sin(world.tick * BOUNCE_SPEED)).toFloat() * t * BOUNCE else 0f
        val trophyLeft = numberLeft - t * (GAP + HUD_TROPHY)
        screen.picture(
            canvas,
            trophy,
            trophyLeft,
            screen.top + t * HUD_TOP - bounce,
            t * HUD_TROPHY,
        )
    }

    private companion object {
        const val OPAQUE = 255
        const val TEXT = 0.7f
        const val SCORE_X = 0.4f
        const val SCORE_Y = 0.75f
        const val SHADOW = 6f
        const val GOLD = 0xFFFFD54F.toInt()
        const val GAP = 0.25f
        const val HUD_TOP = 0.12f
        const val HUD_GUN = 1.2f
        const val HUD_TROPHY = 0.75f
        const val BOUNCE = 0.2f
        const val BOUNCE_SPEED = 0.2
        const val ITEM_W = 1.1f
        const val ITEM_BOB = 0.08f
        const val ITEM_BOB_SPEED = 0.1
        const val SHAKE_SLOWEST = 12L
        const val SHAKE = 0.05f
        const val FAINTEST = 0.35f
        const val SHIELD_COLOR = 0xFF00E5FF.toInt()
        const val LINE = 0.08f
        const val PAD = 0.3f
        const val ROUND = 0.4f
    }
}

/** The best score, and whether this game has passed the best from before it. */
class Best(val score: Int, val beaten: Boolean)
