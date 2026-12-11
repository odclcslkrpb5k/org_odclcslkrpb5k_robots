package org.odclcslkrpb5k.robots.core

import kotlin.random.Random

/** A room's sides, each with the way it leads in the grid of rooms. */
enum class Side(val dx: Int, val dy: Int) {
    WEST(-1, 0),
    EAST(1, 0),
    NORTH(0, -1),
    SOUTH(0, 1);

    /** The side of the next room a door on this side leads in by. */
    val opposite: Side
        get() =
            when (this) {
                WEST -> EAST
                EAST -> WEST
                NORTH -> SOUTH
                SOUTH -> NORTH
            }
}

/** A room's place in the grid of rooms. */
data class Cell(val x: Int, val y: Int)

/**
 * The rooms of one game: a [SIZE] by [SIZE] grid that wraps round (leaving the east edge enters the
 * west edge), and which sides of each room have a door. A door is the same door from both rooms it
 * joins. Every room has two or three doors, never four, and every room can be reached from every
 * other. The first room, [START], has exactly a west and an east door. Made from a seed alone, so a
 * game's rooms are the same every time they are made.
 */
class Grid private constructor(private val doors: Map<Cell, Set<Side>>) {
    /** The doors of the room at [cell]. */
    fun doors(cell: Cell): Set<Side> = doors.getValue(wrap(cell))

    /** The room a door on [side] of [cell] leads to. */
    fun next(cell: Cell, side: Side): Cell = wrap(Cell(cell.x + side.dx, cell.y + side.dy))

    companion object {
        const val SIZE: Int = 8
        val START: Cell = Cell(0, 0)

        /** The most attempts a seed is given; each is a different deterministic try. */
        private const val ATTEMPTS = 1_000
        private const val MIX = 7_919L

        fun wrap(cell: Cell): Cell = Cell(Math.floorMod(cell.x, SIZE), Math.floorMod(cell.y, SIZE))

        /** The rooms for [seed]: the first attempt that keeps every rule. */
        fun make(seed: Long): Grid {
            for (attempt in 0 until ATTEMPTS) {
                val doors = attempt(Random(seed * MIX + attempt))
                if (doors != null && valid(doors)) return Grid(doors)
            }
            error("no grid for seed $seed")
        }

        private val cells: List<Cell> =
            (0 until SIZE).flatMap { y -> (0 until SIZE).map { x -> Cell(x, y) } }

        private fun neighbour(c: Cell, s: Side) = wrap(Cell(c.x + s.dx, c.y + s.dy))

        /**
         * One try: a random walk tree (depth first, never giving a room a fourth door), from the
         * first room's two doors outwards; then every dead end gets a second door to a neighbour
         * with room for one. Null when a room is left out or a dead end has nowhere to go.
         */
        private fun attempt(random: Random): Map<Cell, Set<Side>>? {
            val doors = cells.associateWith { mutableSetOf<Side>() }
            val whole = tree(random, doors) && deadEnds(random, doors)
            return if (whole) doors else null
        }

        private fun join(doors: Map<Cell, MutableSet<Side>>, c: Cell, s: Side) {
            doors.getValue(c) += s
            doors.getValue(neighbour(c, s)) += s.opposite
        }

        /** The walk; false when it leaves a room out. */
        private fun tree(random: Random, doors: Map<Cell, MutableSet<Side>>): Boolean {
            val seen = mutableSetOf(START)
            val stack = ArrayDeque<Cell>()
            for (s in listOf(Side.WEST, Side.EAST)) {
                join(doors, START, s)
                seen += neighbour(START, s)
                stack.addLast(neighbour(START, s))
            }
            while (stack.isNotEmpty()) {
                val c = stack.last()
                val open =
                    Side.entries.shuffled(random).firstOrNull { s ->
                        val n = neighbour(c, s)
                        n !in seen && doors.getValue(c).size < MAX_DOORS
                    }
                if (open == null) {
                    stack.removeLast()
                } else {
                    join(doors, c, open)
                    seen += neighbour(c, open)
                    stack.addLast(neighbour(c, open))
                }
            }
            return seen.size == cells.size
        }

        /** A second door for every dead end; false when one has nowhere to put it. */
        private fun deadEnds(random: Random, doors: Map<Cell, MutableSet<Side>>): Boolean =
            cells.shuffled(random).all { c ->
                if (doors.getValue(c).size >= MIN_DOORS) return@all true
                val s =
                    Side.entries.shuffled(random).firstOrNull { s ->
                        val n = neighbour(c, s)
                        s !in doors.getValue(c) && n != START && doors.getValue(n).size < MAX_DOORS
                    }
                if (s != null) join(doors, c, s)
                s != null
            }

        /** Every rule, checked again on the finished grid (the walk above is not trusted). */
        internal fun valid(doors: Map<Cell, Set<Side>>): Boolean {
            val counts = cells.all { doors.getValue(it).size in MIN_DOORS..MAX_DOORS }
            val start = doors.getValue(START) == setOf(Side.WEST, Side.EAST)
            val matched = cells.all { c ->
                doors.getValue(c).all { s -> s.opposite in doors.getValue(neighbour(c, s)) }
            }
            val reached = mutableSetOf(START)
            val queue = ArrayDeque(listOf(START))
            while (queue.isNotEmpty()) {
                val c = queue.removeFirst()
                for (s in doors.getValue(c)) {
                    val n = neighbour(c, s)
                    if (reached.add(n)) queue.addLast(n)
                }
            }
            return counts && start && matched && reached.size == cells.size
        }

        const val MIN_DOORS: Int = 2
        const val MAX_DOORS: Int = 3
    }
}
