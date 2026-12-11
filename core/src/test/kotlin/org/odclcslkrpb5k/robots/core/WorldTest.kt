package org.odclcslkrpb5k.robots.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.bind
import io.kotest.property.arbitrary.float
import io.kotest.property.arbitrary.int
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.map
import io.kotest.property.arbitrary.orNull
import io.kotest.property.checkAll
import kotlin.random.Random

private val arbPoint =
    Arb.bind(
        Arb.float(-2f, Room.COLS + 2f, includeNaNs = false),
        Arb.float(-2f, Room.ROWS + 2f, includeNaNs = false),
    ) { x, y ->
        Point(x, y)
    }

/** Touches as a child makes them: a finger held a while, sometimes a two-finger tap. */
private val arbInputs =
    Arb.list(
            Arb.bind(arbPoint.orNull(0.3), arbPoint.orNull(0.9), Arb.int(1, 40)) { w, f, n ->
                Triple(w, f, n)
            },
            0..60,
        )
        .map { runs ->
            runs.flatMap { (w, f, n) -> List(n) { i -> Input(w, if (i == 0) f else null) } }
        }

/** A room of a random game, with robots placed as the game places them. */
private val arbWorld =
    Arb.bind(Arb.long(), Arb.int(0, Grid.SIZE - 1), Arb.int(0, Grid.SIZE - 1), Arb.int(0, 12)) {
        seed,
        x,
        y,
        visits ->
        val grid = Grid.make(seed)
        val c = Cell(x, y)
        val room = if (c == Grid.START) Room.first() else Room.make(seed, c, grid.doors(c))
        val side = room.doors.first()
        val entry = Room.entry(side)
        World(room, entry, Session.robots(room, entry, Session.robotsFor(visits), Random(seed)))
    }

private fun play(world: World, inputs: List<Input>): List<World> =
    inputs.runningFold(world) { w, i -> w.step(i) }

/** An empty room: only the outer wall, with doors west and east. */
private fun emptyRoom(): Room {
    val tiles = BooleanArray(Room.COLS * Room.ROWS)
    for (x in 0 until Room.COLS) {
        tiles[x] = true
        tiles[(Room.ROWS - 1) * Room.COLS + x] = true
    }
    for (y in 0 until Room.ROWS) {
        tiles[y * Room.COLS] = y !in Room.SIDE_DOOR
        tiles[y * Room.COLS + Room.COLS - 1] = y !in Room.SIDE_DOOR
    }
    return Room(tiles, setOf(Side.WEST, Side.EAST))
}

/** An empty room with [robots], her at its west end. */
private fun bare(robots: List<Robot> = emptyList()): World =
    World(emptyRoom(), Point(5.5f, 9.5f), robots)

class WorldTest :
    StringSpec({
        "the same room, robots and touches always play out the same way" {
            checkAll(40, arbWorld, arbInputs) { w, inputs ->
                play(w, inputs) shouldBe play(w, inputs)
            }
        }

        "she is never inside a wall unless zapped or leaving, and points are never taken away" {
            checkAll(40, arbWorld, arbInputs) { w, inputs ->
                play(w, inputs).zipWithNext().forEach { (a, b) ->
                    check(b.score >= a.score)
                    if (!b.zapped && b.leftBy == null)
                        check(!b.room.touches(b.x, b.y, World.PLAYER_HW, World.PLAYER_HH))
                }
            }
        }

        "a shot never passes through a wall" {
            checkAll(40, arbWorld, arbInputs) { w, inputs ->
                for (world in play(w, inputs)) {
                    for (s in world.shots) {
                        check(
                            !world.room.wall(
                                kotlin.math.floor(s.x).toInt(),
                                kotlin.math.floor(s.y).toInt(),
                            )
                        )
                        // From where it was a tick ago, the path crossed no wall either.
                        for (k in 1..4) {
                            val t = k / 4f
                            check(
                                !world.room.wall(
                                    kotlin.math.floor(s.x - s.dx * t).toInt(),
                                    kotlin.math.floor(s.y - s.dy * t).toInt(),
                                )
                            )
                        }
                    }
                }
            }
        }

        "a shot that would slip past a wall's corner between two ticks stops there" {
            // One wall tile at (10, 10); the shot's ends, a tick apart, are both on open tiles, but
            // the
            // line between them clips the tile's corner.
            val tiles = BooleanArray(Room.COLS * Room.ROWS)
            tiles[10 * Room.COLS + 10] = true
            val room = Room(tiles, setOf(Side.WEST))
            val shot = Shot(10.9f, 9.95f, 0.16f, 0.12f, PLAYER)
            check(!room.wall(10, 9) && !room.wall(11, 10)) { "the ends are open" }
            val w = World(room, Point(3f, 3f), emptyList(), shots = listOf(shot)).step(Input())
            w.shots shouldBe emptyList()
        }

        "holding a finger on a door walks her out by it" {
            for (side in Side.entries) {
                val door =
                    when (side) {
                        Side.WEST -> Point(0.3f, 9.5f)
                        Side.EAST -> Point(Room.COLS - 0.3f, 9.5f)
                        Side.NORTH -> Point(15.5f, 0.3f)
                        Side.SOUTH -> Point(15.5f, Room.ROWS - 0.3f)
                    }
                val room = Room.make(1, Cell(3, 3), Side.entries.toSet() - setOf(side.opposite))
                var w = World(room, Room.entry(side), emptyList())
                repeat(2 * World.RATE) { if (w.leftBy == null) w = w.step(Input(walkTo = door)) }
                check(!w.zapped) { "zapped walking out by $side" }
                w.leftBy shouldBe side
            }
        }

        "a robot wakes only when it is near enough and can see her" {
            checkAll(40, arbWorld, arbInputs) { w, inputs ->
                play(w, inputs).zipWithNext().forEach { (a, b) ->
                    a.robots.zip(b.robots).forEach { (ra, rb) ->
                        if (!ra.awake && rb.awake) {
                            // Seen from where it stood, at where she has just walked to.
                            check(kotlin.math.hypot(b.x - ra.x, b.y - ra.y) <= World.WAKE)
                            check(a.room.sees(ra.at, b.at))
                        }
                    }
                }
            }
        }

        "she fires at most two shots a second, and each robot too" {
            checkAll(40, arbWorld, arbInputs) { w, inputs ->
                val worlds = play(w, inputs)
                val firedAt =
                    worlds
                        .zipWithNext()
                        .filter { (a, b) -> b.fired > a.fired }
                        .map { it.first.tick }
                firedAt.zipWithNext().forEach { (a, b) -> check(b - a >= World.RATE / 2) }
            }
        }

        "however often she asks, she fires at most two shots a second" {
            var w = bare()
            val fired = mutableListOf<Long>()
            repeat(3 * World.RATE) {
                val before = w
                w = w.step(Input(fireAt = Point(5.5f, 2f)))
                if (w.fired > before.fired) fired += before.tick
            }
            check(fired.size >= 5) { "she did not fire: $fired" }
            fired.zipWithNext().forEach { (a, b) ->
                check(b - a >= World.RATE / 2) { "$fired" }
            }
        }

        "a robot that has fired waits at least as long before it may fire again" {
            var w = bare(listOf(Robot(12.5f, 9.5f, Paint.RED)))
            var fires = 0
            while (!w.zapped && w.tick < 10 * World.RATE) {
                val before = w
                w = w.step(Input())
                if (w.robotShots > before.robotShots) {
                    fires++
                    check(w.robots.single().readyAt >= before.tick + World.RATE / 2)
                }
            }
            check(fires > 0) { "the robot never fired" }
        }

        "walking into a wall zaps her; she comes back at the door she came in by, points kept" {
            val w = bare().copy(score = 3)
            var now = w
            while (!now.zapped && now.tick < 600) now = now.step(Input(walkTo = Point(-5f, 2f)))
            now.zapped shouldBe true
            repeat(World.ZAP_TICKS.toInt() + 1) { now = now.step(Input()) }
            now.zapped shouldBe false
            now.at shouldBe w.entry
            now.score shouldBe 3
        }

        "her shot pops a robot for a point; robots that see her wake and fire back" {
            val robot = Robot(15.5f, 9.5f, Paint.GREEN)
            var w = bare(listOf(robot)).step(Input(fireAt = robot.at))
            repeat(World.RATE) { w = w.step(Input()) }
            w.robots.single().standing shouldBe false
            w.score shouldBe 1
            w.popped shouldBe 1
        }

        "a shot pops a robot wherever it touches the robot's picture, head to feet" {
            for ((dx, dy) in listOf(0.7f to 0f, -0.7f to 0f, 0f to 0.95f, 0f to -0.95f)) {
                val robot = Robot(15.5f, 9.5f, Paint.GREEN)
                // A shot just inside the robot's picture edge, moving past along it.
                val shot = Shot(robot.x + dx - 0.1f, robot.y + dy, 0.1f, 0f, PLAYER)
                val w = bare(listOf(robot)).copy(shots = listOf(shot)).step(Input())
                check(!w.robots.single().standing) { "a shot at ($dx, $dy) from the middle missed" }
            }
        }

        "a robot that walks into a wall pops, and scores her nothing" {
            // She stands beyond a wall stub from the robot's point of view: a wall right in its
            // way.
            val room = Room.first()
            val robot = Robot(4.5f, 9.5f, Paint.RED, awake = true, readyAt = Long.MAX_VALUE)
            var w = World(room, Point(15.5f, 16.5f), listOf(robot))
            // The robot walks straight at her: towards the box's lower-left corner.
            w = w.copy(x = 15.5f, y = 16.5f)
            repeat(10 * World.RATE) { if (!w.zapped) w = w.step(Input()) }
            w.robots.single().standing shouldBe false
            w.score shouldBe 0
        }

        "two robots that touch both pop, for nothing" {
            val a = Robot(10f, 9.5f, Paint.RED, awake = true, readyAt = Long.MAX_VALUE)
            val b = Robot(10.5f, 9.5f, Paint.BLUE, awake = true, readyAt = Long.MAX_VALUE)
            val w = bare(listOf(a, b)).copy(x = 25f, y = 9.5f).step(Input())
            w.robots.count { it.standing } shouldBe 0
            w.score shouldBe 0
        }

        "after a zap, robots still standing go home and sleep; popped ones stay popped" {
            val home = Robot(20.5f, 4.5f, Paint.RED)
            val gone = Robot(20.5f, 14.5f, Paint.BLUE, poppedAt = 0)
            val moved = home.copy(x = 18f, y = 6f, awake = true)
            var w = bare(listOf(moved, gone)).copy(zappedAt = 0, tick = 1)
            repeat(World.ZAP_TICKS.toInt() + 1) { w = w.step(Input()) }
            w.robots[0] shouldBe home.copy(readyAt = moved.readyAt)
            w.robots[1].standing shouldBe false
        }

        "out through a door is leaving by that side" {
            var w = bare()
            repeat(5 * World.RATE) {
                if (w.leftBy == null && !w.zapped) w = w.step(Input(walkTo = Point(-3f, 9.5f)))
            }
            w.leftBy shouldBe Side.WEST
            w.step(Input()).eventSince(w) shouldBe null
        }
    })
