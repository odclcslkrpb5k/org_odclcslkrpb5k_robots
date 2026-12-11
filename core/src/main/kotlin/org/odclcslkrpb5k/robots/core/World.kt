package org.odclcslkrpb5k.robots.core

import kotlin.math.abs
import kotlin.math.hypot

/** A robot's color: looks only. Saved nowhere; append only, the art's order. */
enum class Paint {
    RED,
    GREEN,
    BLUE,
}

/**
 * A robot: where it stands now and where it started (a zap puts the room back), its color, whether
 * it has seen the player, when it may fire next, and when it popped (null while it stands).
 */
data class Robot(
    val x: Float,
    val y: Float,
    val paint: Paint,
    val home: Point = Point(x, y),
    val awake: Boolean = false,
    val readyAt: Long = 0,
    val poppedAt: Long? = null,
) {
    val standing: Boolean
        get() = poppedAt == null

    val at: Point
        get() = Point(x, y)
}

/** A shot in the air: where it is, its velocity in tiles a tick, and who fired it (-1: her). */
data class Shot(val x: Float, val y: Float, val dx: Float, val dy: Float, val by: Int) {
    val mine: Boolean
        get() = by == PLAYER
}

/** What she asks for this tick: walk towards [walkTo] (null: stand), and fire at [fireAt]. */
data class Input(val walkTo: Point? = null, val fireAt: Point? = null)

/**
 * One room being played, as a value: each [step] is one tick ([DT] seconds), so the same room, the
 * same robots and the same touches always play out the same way.
 *
 * She walks towards her finger at [WALK] tiles a second; walls, robots and robots' shots are
 * electric: touching one zaps her ([zappedAt]); after [ZAP_TICKS] she is back at [entry], the
 * robots still standing back where they started and asleep, the popped ones still popped, and her
 * points kept. A robot wakes when she is within [WAKE] tiles and it can see her; awake, it walks
 * straight at her (into a wall, if one is between: then it pops) and fires at where she is, one
 * shot in the air at a time. Shots fly at three times her walking speed and stop at walls. Her shot
 * pops a robot and scores a point; a robot's shot pops a robot too, but scores nothing; two robots
 * that touch both pop. Walking out through a door ends the room ([leftBy]).
 */
data class World(
    val room: Room,
    val entry: Point,
    val robots: List<Robot>,
    val x: Float = entry.x,
    val y: Float = entry.y,
    val shots: List<Shot> = emptyList(),
    val tick: Long = 0,
    val score: Int = 0,
    val readyAt: Long = 0,
    val zappedAt: Long? = null,
    val zaps: Int = 0,
    val fired: Int = 0,
    val robotShots: Int = 0,
    val woken: Int = 0,
    val walking: Boolean = false,
    val leftBy: Side? = null,
    /** What lies on the floor here, what she fires with, and her shield's hits left. */
    val items: List<Placed> = emptyList(),
    val weapon: Weapon = Weapon.PLAIN,
    val shield: Int = 0,
    /** After the shield takes a hit, nothing hurts her before this tick. */
    val guardUntil: Long = 0,
    /** Hits the shield has taken in this room, and what she picked up this tick, if anything. */
    val absorbed: Int = 0,
    val picked: Item? = null,
) {
    val zapped: Boolean
        get() = zappedAt != null

    val at: Point
        get() = Point(x, y)

    /** Robots popped in this room, by any means. */
    val popped: Int
        get() = robots.count { !it.standing }

    fun step(input: Input): World {
        if (leftBy != null) return copy(tick = tick + 1, picked = null)
        val z = zappedAt
        if (z != null) {
            return if (tick - z >= ZAP_TICKS) respawn().copy(picked = null)
            else copy(tick = tick + 1, picked = null)
        }
        val start = copy(picked = null)
        return start
            .walk(input.walkTo)
            .fire(input.fireAt)
            .robotsMove()
            .shotsFly()
            .touched(start.at)
            .pickUp()
            .left()
    }

    /** Back at the door she came in by; the room as it was, less the robots already popped. */
    private fun respawn(): World =
        copy(
            x = entry.x,
            y = entry.y,
            tick = tick + 1,
            zappedAt = null,
            shots = emptyList(),
            walking = false,
            robots =
                robots.map {
                    if (it.standing) it.copy(x = it.home.x, y = it.home.y, awake = false) else it
                },
        )

    private fun walk(to: Point?): World {
        if (to == null) return copy(walking = false)
        val dx = to.x - x
        val dy = to.y - y
        val far = hypot(dx, dy)
        if (far < ARRIVED) return copy(walking = false)
        val step = minOf(WALK_STEP, far)
        return copy(x = x + dx / far * step, y = y + dy / far * step, walking = true)
    }

    private fun fire(at: Point?): World {
        if (at == null || tick < readyAt) return this
        if (room.wall(kotlin.math.floor(x).toInt(), kotlin.math.floor(y).toInt())) return this
        val volley = volley(Point(x, y), at, weapon, tick)
        if (volley.isEmpty()) return this
        return copy(shots = shots + volley, readyAt = tick + weapon.reload, fired = fired + 1)
    }

    private fun robotsMove(): World {
        var woke = 0
        var fires = 0
        val newShots = mutableListOf<Shot>()
        val moved = robots.mapIndexed { i, r ->
            if (!r.standing) return@mapIndexed r
            val near = hypot(x - r.x, y - r.y) <= WAKE
            val sees = near && room.sees(r.at, at)
            var robot = r
            if (!r.awake && sees) {
                woke++
                robot = r.copy(awake = true, readyAt = tick + FIRST_SHOT_TICKS)
            }
            if (!robot.awake) return@mapIndexed robot
            val dx = x - robot.x
            val dy = y - robot.y
            val far = hypot(dx, dy)
            if (far > CLOSE) {
                robot =
                    robot.copy(
                        x = robot.x + dx / far * ROBOT_STEP,
                        y = robot.y + dy / far * ROBOT_STEP,
                    )
            }
            val inAir = shots.any { it.by == i }
            if (sees && !inAir && tick >= robot.readyAt) {
                room.aim(robot.x, robot.y, at, i)?.let {
                    newShots += it
                    fires++
                    robot = robot.copy(readyAt = tick + RELOAD_TICKS + wait(i))
                }
            }
            robot
        }
        return copy(
            robots = moved,
            shots = shots + newShots,
            woken = woken + woke,
            robotShots = robotShots + fires,
        )
    }

    /** A little more wait between a robot's shots, different for each robot and shot. */
    private fun wait(i: Int): Int =
        Math.floorMod((tick * HASH_A + i * HASH_B).toInt(), JITTER_TICKS)

    private fun shotsFly(): World {
        var robotsNow = robots
        var scored = 0
        val flying = shots.mapNotNull { s ->
            val moved = s.copy(x = s.x + s.dx, y = s.y + s.dy)
            // Every tile on the way counts, so a shot never slips past a wall's corner.
            val gone =
                !room.sees(Point(s.x, s.y), Point(moved.x, moved.y)) ||
                    moved.x !in 0f..Room.COLS.toFloat() ||
                    moved.y !in 0f..Room.ROWS.toFloat()
            if (gone) return@mapNotNull null
            val hit =
                robotsNow.indices.firstOrNull { j ->
                    val r = robotsNow[j]
                    r.standing &&
                        j != s.by &&
                        inside(Point(moved.x, moved.y), r.x, r.y, HIT_HW, HIT_HH)
                }
            if (hit == null) return@mapNotNull moved
            robotsNow = robotsNow.toMutableList().also { it[hit] = it[hit].copy(poppedAt = tick) }
            if (s.mine) scored++
            null
        }
        return copy(shots = flying, robots = robotsNow, score = score + scored)
    }

    /**
     * Walls pop robots; robots pop each other; walls, robots and robots' shots zap her, unless her
     * shield takes it ([guarded]).
     */
    private fun touched(from: Point): World {
        val popped = robots.mapIndexed { i, r ->
            if (!r.standing) return@mapIndexed r
            val wall = room.touches(r.x, r.y, ROBOT_HW, ROBOT_HH)
            val bumped =
                robots.indices.any { j ->
                    j != i &&
                        robots[j].standing &&
                        abs(robots[j].x - r.x) < 2 * ROBOT_HW &&
                        abs(robots[j].y - r.y) < 2 * ROBOT_HH
                }
            if (wall || bumped) r.copy(poppedAt = tick) else r
        }
        val next = copy(robots = popped, tick = tick + 1)
        val wall = room.touches(x, y, PLAYER_HW, PLAYER_HH)
        val robot = popped.any { it.standing && next.against(it) }
        val shot = shots.any { !it.mine && inside(Point(it.x, it.y), x, y, PLAYER_HW, PLAYER_HH) }
        return when {
            !wall && !robot && !shot -> next
            tick < guardUntil || shield > 0 -> next.guarded(from, wall)
            // A zap costs her the weapon she found: it goes back where it was found (Session).
            else ->
                next.copy(zappedAt = tick, zaps = zaps + 1, walking = false, weapon = Weapon.PLAIN)
        }
    }

    /** Whether a standing robot touches her. */
    private fun against(r: Robot): Boolean =
        abs(r.x - x) < ROBOT_HW + PLAYER_HW && abs(r.y - y) < ROBOT_HH + PLAYER_HH

    /**
     * The shield takes it: a wall holds her where she was ([from]), robots touching her pop (no
     * point), robots' shots on her are gone; and, unless still safe from the last hit, the shield
     * loses a hit and keeps her safe a while.
     */
    private fun guarded(from: Point, wall: Boolean): World {
        val held = if (wall) copy(x = from.x, y = from.y, walking = false) else this
        val now = tick - 1
        val robotsNow =
            held.robots.map { if (it.standing && held.against(it)) it.copy(poppedAt = now) else it }
        val shotsNow =
            held.shots.filter {
                it.mine || !inside(Point(it.x, it.y), held.x, held.y, PLAYER_HW, PLAYER_HH)
            }
        val safe = now < guardUntil
        return held.copy(
            robots = robotsNow,
            shots = shotsNow,
            shield = if (safe) shield else shield - 1,
            guardUntil = if (safe) guardUntil else now + GUARD_TICKS,
            absorbed = if (safe) absorbed else absorbed + 1,
        )
    }

    /**
     * Out through a door: her middle in the doorway, the outer wall's line. (The room fills the
     * screen edge to edge, so a finger cannot be held beyond the edge: holding it on the door is
     * how she walks out.)
     */
    private fun left(): World {
        val side =
            when {
                zapped -> null
                x < DOORWAY -> Side.WEST
                x > Room.COLS - DOORWAY -> Side.EAST
                y < DOORWAY -> Side.NORTH
                y > Room.ROWS - DOORWAY -> Side.SOUTH
                else -> null
            }
        return if (side == null) this else copy(leftBy = side, shots = emptyList())
    }

    companion object {
        /** Ticks per second: the simulation's fixed step, independent of the screen's rate. */
        const val RATE: Int = 60
        const val DT: Float = 1f / RATE

        /** Her walking speed, tiles a second, and a shot's: three times as fast. */
        const val WALK: Float = 4f
        const val SHOT: Float = WALK * 3
        const val ROBOT_WALK: Float = 1.4f
        private const val WALK_STEP = WALK * DT
        private const val ROBOT_STEP = ROBOT_WALK * DT
        private const val SHOT_STEP = SHOT * DT

        /** Two shots a second at most, for her and for each robot. */
        const val RELOAD_TICKS: Long = RATE / 2L

        /** A robot that has just seen her waits this long before its first shot. */
        const val FIRST_SHOT_TICKS: Long = RATE.toLong()
        private const val JITTER_TICKS = RATE / 2
        const val WAKE: Float = 9f

        /** A robot this close stops walking (it fires instead of shoving into her). */
        private const val CLOSE = 1.6f
        const val ZAP_TICKS: Long = RATE * 3L / 2
        private const val ARRIVED = 0.05f

        /** How far into the outer wall's line her middle goes to be through the door. */
        const val DOORWAY: Float = 0.6f

        /** Half sizes, in tiles: her body and a robot's. */
        const val PLAYER_HW: Float = 0.35f
        const val PLAYER_HH: Float = Room.PLAYER_HALF_H
        const val ROBOT_HW: Float = 0.6f
        const val ROBOT_HH: Float = 0.85f

        /** Where a shot hits a robot: all of its picture, so a shot seen to touch one pops it. */
        const val HIT_HW: Float = 0.75f
        const val HIT_HH: Float = 1f
        private const val HASH_A = 2_654_435_761L
        private const val HASH_B = 40_503

        private fun inside(p: Point, cx: Float, cy: Float, hw: Float, hh: Float) =
            abs(p.x - cx) < hw && abs(p.y - cy) < hh

        /**
         * A shot from ([fx], [fy]) towards [to]; none when [to] is where it starts, or when it
         * would start inside a wall (a robot or she, walking into one, fires as the wall zaps
         * them).
         */
        private fun Room.aim(fx: Float, fy: Float, to: Point, by: Int): Shot? {
            if (wall(kotlin.math.floor(fx).toInt(), kotlin.math.floor(fy).toInt())) return null
            val dx = to.x - fx
            val dy = to.y - fy
            val far = hypot(dx, dy)
            if (far < ARRIVED) return null
            return Shot(fx, fy, dx / far * SHOT_STEP, dy / far * SHOT_STEP, by)
        }
    }
}

/** Who fired a shot when it was not a robot. */
const val PLAYER: Int = -1

/** What a tick did that she should hear, at most one, the most important first. */
enum class Event {
    ZAP,
    SHIELD,
    POP,
    PICKUP,
    LEFT,
    WOKE,
    SHOT,
    ROBOT_SHOT,
}

/** The event between [before] and this world, one tick apart in the same room, or null. */
fun World.eventSince(before: World): Event? =
    when {
        zaps > before.zaps -> Event.ZAP
        absorbed > before.absorbed -> Event.SHIELD
        popped > before.popped -> Event.POP
        picked != null -> Event.PICKUP
        leftBy != null && before.leftBy == null -> Event.LEFT
        woken > before.woken -> Event.WOKE
        fired > before.fired -> Event.SHOT
        robotShots > before.robotShots -> Event.ROBOT_SHOT
        else -> null
    }
