package org.odclcslkrpb5k.robots.core

import kotlin.random.Random

/** A point in a room, in tiles (a tile spans [x, x + 1)). */
data class Point(val x: Float, val y: Float)

/**
 * One room: [COLS] by [ROWS] tiles, each a wall or open, and its [doors]. The outer wall goes all
 * round except a gap on each side with a door; inside are the room's own walls. Off the room's edge
 * (through a door) is open: that is the way out.
 */
class Room internal constructor(private val walls: BooleanArray, val doors: Set<Side>) {
    init {
        require(walls.size == COLS * ROWS) { "tiles" }
    }

    /** The walls, row by row: two rooms with the same layout are the same room to look at. */
    val layout: List<Boolean>
        get() = walls.toList()

    /** Whether tile ([x], [y]) is a wall; off the room is never one. */
    fun wall(x: Int, y: Int): Boolean =
        x in 0 until COLS && y in 0 until ROWS && walls[y * COLS + x]

    /** Whether a box centred on ([x], [y]), [hw] and [hh] to each side, touches a wall. */
    fun touches(x: Float, y: Float, hw: Float, hh: Float): Boolean {
        val x0 = kotlin.math.floor(x - hw).toInt()
        val x1 = kotlin.math.floor(x + hw - EDGE).toInt()
        val y0 = kotlin.math.floor(y - hh).toInt()
        val y1 = kotlin.math.floor(y + hh - EDGE).toInt()
        for (ty in y0..y1) for (tx in x0..x1) if (wall(tx, ty)) return true
        return false
    }

    /**
     * Whether nothing but open tiles lies on the straight line from [a] to [b]: every tile the line
     * passes through counts ([tilesOn]), so nothing slips through a wall, nor past its corner.
     */
    fun sees(a: Point, b: Point): Boolean = tilesOn(a, b).none { (x, y) -> wall(x, y) }

    /**
     * Whether the player can walk between every pair of doors (and from [also], when given), with a
     * tile to spare on every side of her, and reach all of the room's floor: no corner of it is
     * sealed off (a robot there could never be reached). The room's proof that it can be played.
     */
    fun walkable(also: Point? = null): Boolean {
        val starts = doors.map { entry(it) } + listOfNotNull(also)
        val cells = starts.map { Spot(it.x.toInt(), (it.y - PLAYER_HALF_H).toInt()) }
        if (cells.any { !roomy(it) }) return false
        val reached = mutableSetOf(cells.first())
        val queue = ArrayDeque(listOf(cells.first()))
        while (queue.isNotEmpty()) {
            val c = queue.removeFirst()
            for ((dx, dy) in STEPS) {
                val n = Spot(c.x + dx, c.y + dy)
                if (n !in reached && roomy(n)) {
                    reached += n
                    queue.addLast(n)
                }
            }
        }
        return cells.all { it in reached } && reaches(reached)
    }

    /**
     * Every open tile inside the room lies under her body, or the tile spare round it, somewhere.
     */
    private fun reaches(spots: Set<Spot>): Boolean {
        val covered = BooleanArray(COLS * ROWS)
        for (s in spots) {
            for (ty in s.y - 1..s.y + 2) for (tx in s.x - 1..s.x + 1) covered[ty * COLS + tx] = true
        }
        for (y in 1 until ROWS - 1) for (x in 1 until COLS - 1) {
            if (!wall(x, y) && !covered[y * COLS + x]) return false
        }
        return true
    }

    /** A spot for the player: column [x], rows [y] and y + 1. */
    private data class Spot(val x: Int, val y: Int)

    /** The player's two tiles and one more all round are open and inside the room. */
    private fun roomy(s: Spot): Boolean {
        for (ty in s.y - 1..s.y + 2) for (tx in s.x - 1..s.x + 1) {
            if (tx !in 0 until COLS || ty !in 0 until ROWS || wall(tx, ty)) return false
        }
        return true
    }

    companion object {
        const val COLS: Int = 31
        const val ROWS: Int = 19

        /** Rows of the west and east doors, columns of the north and south doors. */
        val SIDE_DOOR: IntRange = 7..11
        val END_DOOR: IntRange = 13..17

        /** Half the player's size, in tiles: the room's proof walks her with this body. */
        const val PLAYER_HALF_H: Float = 0.85f

        private const val EDGE = 1e-4f
        private val STEPS = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)

        /** Where the player stands on coming in by [side]: just inside its door. */
        fun entry(side: Side): Point =
            when (side) {
                Side.WEST -> Point(IN_SIDE, MID_Y)
                Side.EAST -> Point(COLS - IN_SIDE, MID_Y)
                Side.NORTH -> Point(MID_X, IN_END)
                Side.SOUTH -> Point(MID_X, ROWS - IN_END)
            }

        /** The first room's middle, inside its box: where every game begins. */
        val MIDDLE: Point = Point(MID_X, MID_Y)
        private const val MID_X = COLS / 2f
        private const val MID_Y = ROWS / 2f
        private const val IN_SIDE = 2.5f
        private const val IN_END = 3f

        /** An outer wall with a gap for each of [doors]. */
        private fun shell(doors: Set<Side>): BooleanArray {
            val w = BooleanArray(COLS * ROWS)
            for (x in 0 until COLS) {
                w[x] = !(Side.NORTH in doors && x in END_DOOR)
                w[(ROWS - 1) * COLS + x] = !(Side.SOUTH in doors && x in END_DOOR)
            }
            for (y in 0 until ROWS) {
                w[y * COLS] = !(Side.WEST in doors && y in SIDE_DOOR)
                w[y * COLS + COLS - 1] = !(Side.EAST in doors && y in SIDE_DOOR)
            }
            return w
        }

        /**
         * The first room, always the same: doors west and east, and the player's box in the middle
         * with one gap at the bottom.
         */
        fun first(): Room {
            val w = shell(setOf(Side.WEST, Side.EAST))
            for (x in BOX_X) {
                w[BOX_Y.first * COLS + x] = true
                if (x !in BOX_GAP) w[BOX_Y.last * COLS + x] = true
            }
            for (y in BOX_Y) {
                w[y * COLS + BOX_X.first] = true
                w[y * COLS + BOX_X.last] = true
            }
            return Room(w, setOf(Side.WEST, Side.EAST))
        }

        /**
         * The room at [cell] of the game made from [seed], with [doors]: the first layout made for
         * it that the player can walk through. The same seed and cell always give the same room.
         */
        fun make(seed: Long, cell: Cell, doors: Set<Side>): Room {
            for (attempt in 0 until ATTEMPTS) {
                val random = Random(seed * SEED_MIX + cell.x * X_MIX + cell.y * Y_MIX + attempt)
                val room = Room(lay(random, doors), doors)
                if (room.walkable()) return room
            }
            // Never reached in practice (the tests sweep thousands of rooms); a bare room is safe.
            return Room(shell(doors), doors)
        }

        /**
         * Walls on a loose lattice: four vertical and two horizontal lines, each nudged a tile or
         * so per room, cut into segments between crossings; each segment is left out, built whole,
         * or built with a gap (at least [VERTICAL_GAP] tiles in an up-and-down wall, the player
         * being taller than wide, and [ACROSS_GAP] in a side-to-side one). Lines never cross a
         * door's gap, so a door always opens onto a hall.
         */
        private fun lay(random: Random, doors: Set<Side>): BooleanArray {
            val w = shell(doors)
            val xs = listOf(0) + LINES_X.map { random.nextInt(it.first, it.last + 1) } + (COLS - 1)
            val ys = listOf(0) + LINES_Y.map { random.nextInt(it.first, it.last + 1) } + (ROWS - 1)
            for (y in ys.subList(1, ys.size - 1)) {
                for ((a, b) in xs.zipWithNext()) segment(random, a, b, ACROSS_GAP) { i ->
                    w[y * COLS + i] = true
                }
            }
            for (x in xs.subList(1, xs.size - 1)) {
                for ((a, b) in ys.zipWithNext()) segment(random, a, b, VERTICAL_GAP) { i ->
                    w[i * COLS + x] = true
                }
            }
            return w
        }

        /** One segment from [a] to [b]: none, whole, or with a gap of at least [gap] tiles. */
        private fun segment(random: Random, a: Int, b: Int, gap: Int, put: (Int) -> Unit) {
            val roll = random.nextFloat()
            when {
                roll < NONE -> Unit
                roll < NONE + WHOLE -> for (i in a..b) put(i)
                else -> {
                    val room = b - a - 1
                    if (room < gap) return
                    val size = random.nextInt(gap, room + 1).coerceAtMost(gap + 2)
                    val start = random.nextInt(a + 1, b - size + 1)
                    for (i in a..b) if (i !in start until start + size) put(i)
                }
            }
        }

        /** Where each inside wall line may fall: never across a door's gap. */
        private val LINES_X = listOf(5..6, 11..12, 18..19, 24..25)
        private val LINES_Y = listOf(5..6, 12..13)

        /** The first room's box round the middle, and the gap in its bottom. */
        private val BOX_X = 11..19
        private val BOX_Y = 5..13
        private val BOX_GAP = 14..16

        private const val ATTEMPTS = 500
        private const val SEED_MIX = 1_000_003L
        private const val X_MIX = 101L
        private const val Y_MIX = 10_007L
        private const val NONE = 0.3f
        private const val WHOLE = 0.35f
        const val VERTICAL_GAP: Int = 4
        const val ACROSS_GAP: Int = 3
    }
}
