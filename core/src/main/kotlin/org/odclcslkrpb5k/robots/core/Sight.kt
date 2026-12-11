package org.odclcslkrpb5k.robots.core

import kotlin.math.abs
import kotlin.math.floor

/**
 * Every tile the straight line from [a] to [b] passes through, in order (a grid walk, so none is
 * missed however the line runs). Where the line passes exactly through a corner, both tiles beside
 * the corner are on it too: a shot or a look never squeezes between two tiles that touch at a
 * corner.
 */
fun tilesOn(a: Point, b: Point): List<Pair<Int, Int>> {
    val walk = Walk(a, b)
    val tiles = mutableListOf(walk.x to walk.y)
    while (!walk.done) tiles += walk.next()
    return tiles
}

/** One grid walk along a line: [next] steps to the tile or tiles the line enters next. */
private class Walk(a: Point, b: Point) {
    var x = floor(a.x).toInt()
    var y = floor(a.y).toInt()
    private val endX = floor(b.x).toInt()
    private val endY = floor(b.y).toInt()
    private val dx = b.x - a.x
    private val dy = b.y - a.y
    private val stepX = if (dx > 0) 1 else -1
    private val stepY = if (dy > 0) 1 else -1
    private val deltaX = if (dx == 0f) Float.MAX_VALUE else 1f / abs(dx)
    private val deltaY = if (dy == 0f) Float.MAX_VALUE else 1f / abs(dy)
    private var nextX = first(dx, a.x, x, deltaX)
    private var nextY = first(dy, a.y, y, deltaY)

    val done: Boolean
        get() = (x == endX && y == endY) || (nextX > 1f && nextY > 1f)

    fun next(): List<Pair<Int, Int>> =
        when {
            nextX < nextY -> {
                x += stepX
                nextX += deltaX
                listOf(x to y)
            }
            nextY < nextX -> {
                y += stepY
                nextY += deltaY
                listOf(x to y)
            }
            else -> {
                val corner = listOf(x + stepX to y, x to y + stepY)
                x += stepX
                y += stepY
                nextX += deltaX
                nextY += deltaY
                corner + (x to y)
            }
        }

    private companion object {
        /** How far along the line (0 to 1) it first crosses a tile edge on one axis. */
        fun first(d: Float, from: Float, tile: Int, delta: Float): Float =
            when {
                d > 0 -> (tile + 1 - from) * delta
                d < 0 -> (from - tile) * delta
                else -> Float.MAX_VALUE
            }
    }
}
