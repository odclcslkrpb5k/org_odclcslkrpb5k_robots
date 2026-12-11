package org.odclcslkrpb5k.robots.core

import kotlin.math.hypot
import kotlin.random.Random

/**
 * One game, as the screen runs it: the rooms (made from [seed]), the room she is in, and her score.
 * It starts in the first room, in the middle, with a robot by each door. Leaving by a door enters
 * the next room by the door opposite; a room comes back with the same walls every time (made again
 * from the seed, and kept), and new robots: more of them as she visits more rooms. The world lives
 * here and nowhere else (Crossing's looping-goal bug: a screen's own copy of the world was written
 * back over the next one).
 */
class Session(private val seed: Long) {
    private val grid = Grid.make(seed)
    private val rooms = mutableMapOf<Cell, Room>()

    /** The room she is in, its place, and how many rooms she has entered after the first. */
    var cell: Cell = Grid.START
        private set

    var visits: Int = 0
        private set

    var world: World = firstWorld()
        private set

    /** Counts room changes, so the screen knows to wipe to the new one. */
    var entered: Int = 0
        private set

    fun room(c: Cell): Room =
        rooms.getOrPut(c) {
            if (c == Grid.START) Room.first() else Room.make(seed, c, grid.doors(c))
        }

    /** Runs one tick; [heard] is told each tick's event, for its sound. */
    fun step(input: Input, heard: (Event) -> Unit = {}) {
        val before = world
        world = before.step(input)
        world.eventSince(before)?.let(heard)
        world.leftBy?.let { enter(it) }
    }

    /**
     * Out by [side]: in by the opposite door of the next room, the score carried. Internal so a
     * test can go through a door without walking there.
     */
    internal fun enter(side: Side) {
        cell = grid.next(cell, side)
        visits++
        entered++
        val room = room(cell)
        val entry = Room.entry(side.opposite)
        val random = Random(seed * VISIT_MIX + visits)
        world =
            World(room, entry, robots(room, entry, robotsFor(visits), random), score = world.score)
    }

    private fun firstWorld(): World {
        val room = room(Grid.START)
        val guards =
            listOf(
                Robot(GUARD_X, Room.MIDDLE.y, Paint.RED),
                Robot(Room.COLS - GUARD_X, Room.MIDDLE.y, Paint.BLUE),
            )
        return World(room, Room.MIDDLE, guards)
    }

    companion object {
        private const val VISIT_MIX = 6_700_417L
        private const val GUARD_X = 4.5f
        private const val FIRST_ROBOTS = 3
        private const val MOST_ROBOTS = 8
        private const val VISITS_PER_ROBOT = 2

        /** Keep this far from where she comes in, in tiles. */
        const val BUFFER: Float = 8f

        /** Robots in a room: three at first, one more every two rooms, up to eight. */
        fun robotsFor(visits: Int): Int =
            minOf(FIRST_ROBOTS + visits / VISITS_PER_ROBOT, MOST_ROBOTS)

        /**
         * Up to [count] robots on open ground: each with a tile clear all round it, outside
         * [BUFFER] of [entry], and clear of each other. Fewer if the room has no more such places.
         */
        fun robots(room: Room, entry: Point, count: Int, random: Random): List<Robot> {
            val places =
                (1 until Room.ROWS - 1)
                    .flatMap { y -> (1 until Room.COLS - 1).map { x -> Point(x + HALF, y + HALF) } }
                    .filter { p ->
                        hypot(p.x - entry.x, p.y - entry.y) >= BUFFER &&
                            !room.touches(p.x, p.y, World.ROBOT_HW + 1, World.ROBOT_HH + 1)
                    }
                    .shuffled(random)
            val chosen = mutableListOf<Point>()
            for (p in places) {
                if (chosen.size == count) break
                if (chosen.all { hypot(it.x - p.x, it.y - p.y) >= APART }) chosen += p
            }
            return chosen.map {
                Robot(it.x, it.y, Paint.entries[random.nextInt(Paint.entries.size)])
            }
        }

        private const val HALF = 0.5f
        private const val APART = 3f
    }
}
