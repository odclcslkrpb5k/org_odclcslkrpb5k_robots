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
class Session(private val seed: Long, itemsFirst: Boolean = false) {
    private val grid = Grid.make(seed)
    private val rooms = mutableMapOf<Cell, Room>()

    /**
     * Where each item lies, one of each in the whole game: in a room of its own (never the first),
     * chosen with the rooms. With [itemsFirst] (for trying the items out: a launch switch the
     * launcher never sets), all three lie in the first room instead, in a row below the box.
     */
    val homes: Map<Item, Cell> = run {
        val random = Random(seed * ITEMS_MIX)
        val cells =
            (0 until Grid.SIZE)
                .flatMap { y -> (0 until Grid.SIZE).map { x -> Cell(x, y) } }
                .filter { it != Grid.START }
                .shuffled(random)
        if (itemsFirst) Item.entries.associateWith { Grid.START }
        else Item.entries.zip(cells).toMap()
    }

    /** Items not lying in their rooms: hers, or (the shield) spent. */
    private val gone = mutableSetOf<Item>()

    /** The room she is in, its place, and how many rooms she has entered after the first. */
    var cell: Cell = Grid.START
        private set

    var visits: Int = 0
        private set

    /** The room being played. Internal to set, so a test can put her somewhere without walking. */
    var world: World = firstWorld()
        internal set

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
        world.picked?.let { picked(it, before.weapon) }
        lost(before)
        world.leftBy?.let { enter(it) }
    }

    /**
     * What she lost this tick goes back where it was found: a weapon a zap cost her (not one she
     * swapped, which [picked] puts back), and a shield whose last hit is spent.
     */
    private fun lost(before: World) {
        val weapon = Item.entries.firstOrNull { it.weapon == before.weapon }
        if (weapon != null && world.weapon == Weapon.PLAIN && world.picked == null) back(weapon)
        if (before.shield > 0 && world.shield == 0) back(Item.SHIELD)
    }

    /** [item] lies again where it was found: at once, when that is the room she is in. */
    private fun back(item: Item) {
        gone -= item
        if (homes[item] == cell) world = world.copy(items = world.items + lying(item, cell))
    }

    /**
     * She picked up [item]: it is gone from its room; a weapon she put down goes back to its own.
     */
    private fun picked(item: Item, had: Weapon) {
        gone += item
        // Only a weapon takes the place of another; the shield is worn as well.
        if (item.weapon == null) return
        val dropped = Item.entries.firstOrNull { it.weapon == had && it != item } ?: return
        back(dropped)
    }

    /** The items lying in the room at [c]. */
    private fun lyingIn(c: Cell): List<Placed> =
        Item.entries.filter { homes[it] == c && it !in gone }.map { lying(it, c) }

    /**
     * Where [item] lies in the room at [c]: the same open place every time, clear of walls by a
     * tile all round and away from the doors.
     */
    private fun lying(item: Item, c: Cell): Placed {
        if (c == Grid.START) return Placed(item, Point(FIRST_ROOM_X[item.ordinal], FIRST_ROOM_Y))
        val room = room(c)
        val random = Random(seed * ITEMS_MIX + c.x * PLACE_X + c.y * PLACE_Y + item.ordinal)
        val spot =
            (1 until Room.ROWS - 1)
                .flatMap { y -> (1 until Room.COLS - 1).map { x -> Point(x + HALF, y + HALF) } }
                .filter { p ->
                    !room.touches(p.x, p.y, 1 + HALF, 1 + HALF) &&
                        room.doors.all { d ->
                            hypot(p.x - Room.entry(d).x, p.y - Room.entry(d).y) > ITEM_FROM_DOOR
                        }
                }
                .shuffled(random)
                .firstOrNull() ?: Room.MIDDLE
        return Placed(item, spot)
    }

    /**
     * Out by [side]: in by the opposite door of the next room, the score carried. Internal so a
     * test can go through a door without walking there.
     */
    internal fun enter(side: Side) = arrive(grid.next(cell, side), side.opposite)

    /** Into the room at [c] by its [door]: robots placed, items lying, her gear and score kept. */
    internal fun arrive(c: Cell, door: Side) {
        val side = door.opposite
        cell = c
        visits++
        entered++
        val room = room(cell)
        val entry = Room.entry(side.opposite)
        val random = Random(seed * VISIT_MIX + visits)
        val old = world
        world =
            World(
                room,
                entry,
                robots(room, entry, robotsFor(visits), random),
                score = old.score,
                items = lyingIn(cell),
                weapon = old.weapon,
                shield = old.shield,
            )
    }

    private fun firstWorld(): World {
        val room = room(Grid.START)
        val guards =
            listOf(
                Robot(GUARD_X, Room.MIDDLE.y, Paint.RED),
                Robot(Room.COLS - GUARD_X, Room.MIDDLE.y, Paint.BLUE),
            )
        return World(room, Room.MIDDLE, guards, items = lyingIn(Grid.START))
    }

    companion object {
        private const val VISIT_MIX = 6_700_417L
        private const val ITEMS_MIX = 4_256_249L
        private const val PLACE_X = 131L
        private const val PLACE_Y = 9_973L
        private const val ITEM_FROM_DOOR = 5f

        /**
         * Where the items lie when they are all in the first room: in a row below the box, the
         * machine gun under its gap, each far enough from the guards that picking it up wakes none.
         */
        private val FIRST_ROOM_X = floatArrayOf(11.5f, 15.5f, 19.5f)
        private const val FIRST_ROOM_Y = 16.5f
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
