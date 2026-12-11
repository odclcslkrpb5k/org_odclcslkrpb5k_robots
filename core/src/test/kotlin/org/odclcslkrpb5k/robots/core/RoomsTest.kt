package org.odclcslkrpb5k.robots.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.float
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll

private val cells = (0 until Grid.SIZE).flatMap { y -> (0 until Grid.SIZE).map { x -> Cell(x, y) } }

/**
 * Whether the door on [side] of [room] is a gap in its outer wall, and the rest of that side wall.
 */
private fun gap(room: Room, side: Side): Boolean =
    when (side) {
        Side.WEST -> Room.SIDE_DOOR.all { !room.wall(0, it) }
        Side.EAST -> Room.SIDE_DOOR.all { !room.wall(Room.COLS - 1, it) }
        Side.NORTH -> Room.END_DOOR.all { !room.wall(it, 0) }
        Side.SOUTH -> Room.END_DOOR.all { !room.wall(it, Room.ROWS - 1) }
    }

/** Every outer tile is wall except the door gaps. */
private fun sealed(room: Room): Boolean {
    val outer =
        (0 until Room.COLS).flatMap { listOf(it to 0, it to Room.ROWS - 1) } +
            (0 until Room.ROWS).flatMap { listOf(0 to it, Room.COLS - 1 to it) }
    return outer.all { (x, y) ->
        val inDoor =
            (x == 0 && y in Room.SIDE_DOOR && Side.WEST in room.doors) ||
                (x == Room.COLS - 1 && y in Room.SIDE_DOOR && Side.EAST in room.doors) ||
                (y == 0 && x in Room.END_DOOR && Side.NORTH in room.doors) ||
                (y == Room.ROWS - 1 && x in Room.END_DOOR && Side.SOUTH in room.doors)
        room.wall(x, y) != inDoor
    }
}

class RoomsTest :
    StringSpec({
        "every game's rooms: 2 or 3 doors, never 4, each door the same from both sides, all reached" {
            checkAll(200, Arb.long()) { seed ->
                val grid = Grid.make(seed)
                val reached = mutableSetOf(Grid.START)
                val queue = ArrayDeque(listOf(Grid.START))
                for (c in cells) {
                    check(grid.doors(c).size in 2..3) { "$c has ${grid.doors(c)}" }
                    for (s in grid.doors(c)) {
                        check(s.opposite in grid.doors(grid.next(c, s))) {
                            "$c $s has no door back"
                        }
                    }
                }
                while (queue.isNotEmpty()) {
                    val c = queue.removeFirst()
                    for (s in grid.doors(c)) if (reached.add(grid.next(c, s)))
                        queue.addLast(grid.next(c, s))
                }
                reached.size shouldBe Grid.SIZE * Grid.SIZE
                grid.doors(Grid.START) shouldBe setOf(Side.WEST, Side.EAST)
            }
        }

        "the grid wraps: out of one edge is in at the other" {
            val grid = Grid.make(1)
            grid.next(Cell(0, 3), Side.WEST) shouldBe Cell(Grid.SIZE - 1, 3)
            grid.next(Cell(Grid.SIZE - 1, 3), Side.EAST) shouldBe Cell(0, 3)
            grid.next(Cell(2, 0), Side.NORTH) shouldBe Cell(2, Grid.SIZE - 1)
        }

        "every room can be walked from each door to every other, with room to spare" {
            checkAll(40, Arb.long()) { seed ->
                val grid = Grid.make(seed)
                for (c in cells.filter { it != Grid.START }) {
                    val room = Room.make(seed, c, grid.doors(c))
                    check(room.walkable()) { "seed $seed, $c" }
                    check(sealed(room)) { "seed $seed, $c: a gap that is not a door" }
                    for (s in room.doors) check(gap(room, s)) { "seed $seed, $c: $s door blocked" }
                    for (s in room.doors) {
                        val e = Room.entry(s)
                        check(!room.touches(e.x, e.y, World.PLAYER_HW, World.PLAYER_HH)) {
                            "entry in a wall"
                        }
                    }
                }
            }
        }

        "no part of a room's floor is sealed off: every open tile is somewhere she can walk" {
            checkAll(20, Arb.long()) { seed ->
                val grid = Grid.make(seed)
                for (c in cells.filter { it != Grid.START }) {
                    val room = Room.make(seed, c, grid.doors(c))
                    // Her body's middle can come within a tile of every open tile: flood from a
                    // door
                    // with her footprint, the same way robots' placement and her walking see it.
                    val start = Room.entry(room.doors.first())
                    val reached = mutableSetOf(start.x.toInt() to start.y.toInt())
                    val queue = ArrayDeque(reached.toList())
                    fun fits(x: Int, y: Int) =
                        x in 0 until Room.COLS &&
                            y in 0 until Room.ROWS &&
                            !room.touches(x + 0.5f, y + 0.5f, World.PLAYER_HW, World.PLAYER_HH)
                    while (queue.isNotEmpty()) {
                        val (x, y) = queue.removeFirst()
                        for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                            val n = x + dx to y + dy
                            if (n !in reached && fits(n.first, n.second)) {
                                reached += n
                                queue.addLast(n)
                            }
                        }
                    }
                    for (y in 1 until Room.ROWS - 1) for (x in 1 until Room.COLS - 1) {
                        if (room.wall(x, y)) continue
                        val near =
                            (-1..1).any { dx ->
                                (-1..1).any { dy -> (x + dx to y + dy) in reached }
                            }
                        check(near) { "seed $seed, $c: tile ($x, $y) is sealed off" }
                    }
                }
            }
        }

        "a room is made the same every time from its seed and place" {
            checkAll(Arb.long(), Arb.int(0, Grid.SIZE - 1), Arb.int(0, Grid.SIZE - 1)) { seed, x, y
                ->
                val grid = Grid.make(seed)
                val c = Cell(x, y)
                Room.make(seed, c, grid.doors(c)).layout shouldBe
                    Room.make(seed, c, grid.doors(c)).layout
            }
        }

        "rooms are not all alike" {
            val grid = Grid.make(2026)
            cells
                .filter { it != Grid.START }
                .map { Room.make(2026, it, grid.doors(it)).layout }
                .toSet()
                .size shouldBe cells.size - 1
        }

        "the first room: doors west and east, a box round the middle open only at the bottom" {
            val room = Room.first()
            room.doors shouldBe setOf(Side.WEST, Side.EAST)
            check(sealed(room))
            check(room.walkable(Room.MIDDLE)) { "the middle cannot reach the doors" }
            val m = Room.MIDDLE
            check(!room.touches(m.x, m.y, World.PLAYER_HW, World.PLAYER_HH))
            // Looking out of the box: walls left, right and above; the way out is below.
            check(!room.sees(m, Point(m.x - 8, m.y)))
            check(!room.sees(m, Point(m.x + 8, m.y)))
            check(!room.sees(m, Point(m.x, m.y - 8)))
            check(room.sees(m, Point(m.x, m.y + 6)))
        }

        "sight passes only where every point on the line is open (checked against fine steps)" {
            val grid = Grid.make(5)
            val rooms =
                listOf(Room.first()) +
                    (1 until 6).map { Room.make(5, Cell(it, 2), grid.doors(Cell(it, 2))) }
            checkAll(
                Arb.int(0, rooms.size - 1),
                Arb.float(0.01f, Room.COLS - 0.01f, includeNaNs = false),
                Arb.float(0.01f, Room.ROWS - 0.01f, includeNaNs = false),
                Arb.float(0.01f, Room.COLS - 0.01f, includeNaNs = false),
                Arb.float(0.01f, Room.ROWS - 0.01f, includeNaNs = false),
            ) { i, ax, ay, bx, by ->
                val room = rooms[i]
                val fine =
                    (0..4000).none { k ->
                        val t = k / 4000f
                        room.wall(
                            kotlin.math.floor(ax + (bx - ax) * t).toInt(),
                            kotlin.math.floor(ay + (by - ay) * t).toInt(),
                        )
                    }
                // Exact sight may only be stricter than fine steps (at a corner), never looser.
                if (room.sees(Point(ax, ay), Point(bx, by))) check(fine) { "sees through a wall" }
            }
        }

        "sight stops at walls" {
            val room = Room.first()
            check(room.sees(Point(2.5f, 9.5f), Point(8.5f, 9.5f)))
            check(!room.sees(Point(2.5f, 9.5f), Room.MIDDLE))
        }
    })
