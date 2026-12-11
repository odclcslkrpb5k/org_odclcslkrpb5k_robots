package org.odclcslkrpb5k.robots.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** An empty room: only the outer wall, with doors west and east. */
private fun open(): Room {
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

private fun her(weapon: Weapon = Weapon.PLAIN, shield: Int = 0, robots: List<Robot> = emptyList()) =
    World(open(), Point(15.5f, 9.5f), robots, weapon = weapon, shield = shield)

private fun degrees(s: Shot) = Math.toDegrees(atan2(s.dy, s.dx).toDouble())

class GearTest :
    StringSpec({
        "the shotgun fires four pellets in a slight fan, two triggers a second" {
            var w = her(Weapon.SHOTGUN)
            w = w.step(Input(fireAt = Point(25.5f, 9.5f)))
            w.shots.size shouldBe 4
            val angles = w.shots.map { degrees(it) }.sorted()
            check(angles.first() < -5 && angles.last() > 5 && angles.all { abs(it) <= 15 }) {
                "$angles"
            }
            repeat(World.RATE / 2 - 2) { w = w.step(Input(fireAt = Point(25.5f, 9.5f))) }
            w.fired shouldBe 1
        }

        "the machine gun fires one shot at a time, several times a second, sprayed a little" {
            var w = her(Weapon.MACHINE_GUN)
            val angles = mutableListOf<Double>()
            repeat(World.RATE) {
                val before = w
                w = w.step(Input(fireAt = Point(25.5f, 9.5f)))
                if (w.fired > before.fired) angles += degrees(w.shots.last())
            }
            check(w.fired >= 6) { "only ${w.fired} a second" }
            check(angles.any { abs(it) > 3 } && angles.all { abs(it) <= 20 }) { "$angles" }
            check(angles.toSet().size > 1) { "no spray" }
        }

        "walking onto an item picks it up: a weapon to fire with, a shield of four hits" {
            for (item in Item.entries) {
                var w = her().copy(items = listOf(Placed(item, Point(18.5f, 9.5f))))
                var heard: Event? = null
                repeat(World.RATE) {
                    val before = w
                    w = w.step(Input(walkTo = Point(19f, 9.5f)))
                    if (w.picked != null) heard = w.eventSince(before)
                }
                w.items shouldBe emptyList()
                heard shouldBe Event.PICKUP
                when (item) {
                    Item.SHIELD -> w.shield shouldBe SHIELD_HITS
                    Item.SHOTGUN,
                    Item.MACHINE_GUN -> w.weapon shouldBe item.weapon
                }
            }
        }

        "the shield takes four hits, walls too, then the next one zaps her" {
            var w = her(shield = SHIELD_HITS)
            var absorbed = 0
            while (!w.zapped && w.tick < 30 * World.RATE) {
                val before = w
                // Into the bottom wall, again and again.
                w = w.step(Input(walkTo = Point(15.5f, Room.ROWS - 0.5f)))
                if (w.absorbed > before.absorbed) {
                    absorbed++
                    w.eventSince(before) shouldBe Event.SHIELD
                    check(!w.room.touches(w.x, w.y, World.PLAYER_HW, World.PLAYER_HH)) {
                        "in the wall"
                    }
                }
            }
            absorbed shouldBe SHIELD_HITS
            w.zapped shouldBe true
            w.shield shouldBe 0
        }

        "while the shield keeps her safe after a hit, nothing takes another" {
            val w = her(shield = 2).copy(guardUntil = 30)
            val robot = Robot(15.5f, 9.5f, Paint.RED)
            val touched = w.copy(robots = listOf(robot)).step(Input())
            touched.shield shouldBe 2
            touched.zapped shouldBe false
        }

        "a robot that touches her shield pops, for no point" {
            val robot = Robot(15.9f, 9.5f, Paint.BLUE, awake = true, readyAt = Long.MAX_VALUE)
            val w = her(shield = SHIELD_HITS, robots = listOf(robot)).step(Input())
            w.robots.single().standing shouldBe false
            w.score shouldBe 0
            w.shield shouldBe SHIELD_HITS - 1
            w.zapped shouldBe false
        }

        "a zap costs her the weapon she found, and it lies again where it was found" {
            val s = Session(9, itemsFirst = true)
            val at = s.world.items.single { it.item == Item.SHOTGUN }.at
            s.world = s.world.copy(x = at.x, y = at.y, robots = emptyList())
            s.step(Input())
            s.world.weapon shouldBe Weapon.SHOTGUN
            // Into the bottom wall: zapped.
            // Bounded, so a broken rule fails the test rather than hanging it.
            repeat(10 * World.RATE) {
                if (!s.world.zapped) s.step(Input(walkTo = Point(at.x, Room.ROWS - 0.5f)))
            }
            s.world.zapped shouldBe true
            s.world.weapon shouldBe Weapon.PLAIN
            s.world.items.single { it.item == Item.SHOTGUN }.at shouldBe at
            repeat(World.ZAP_TICKS.toInt() + 1) { s.step(Input()) }
            s.world.weapon shouldBe Weapon.PLAIN
        }

        "a spent shield lies again where it was found" {
            val s = Session(9, itemsFirst = true)
            val at = s.world.items.single { it.item == Item.SHIELD }.at
            s.world = s.world.copy(x = at.x, y = at.y, robots = emptyList())
            s.step(Input())
            s.world.shield shouldBe SHIELD_HITS
            s.world.items.none { it.item == Item.SHIELD } shouldBe true
            // Into the bottom wall until the shield is spent.
            repeat(30 * World.RATE) {
                if (s.world.shield > 0) s.step(Input(walkTo = Point(at.x, Room.ROWS - 0.5f)))
            }
            s.world.shield shouldBe 0
            s.world.items.single { it.item == Item.SHIELD }.at shouldBe at
        }

        "for trying them out, all three items can lie in the first room, reachable, waking no one" {
            checkAll(Arb.long()) { seed ->
                val s = Session(seed, itemsFirst = true)
                s.world.items.map { it.item }.toSet() shouldBe Item.entries.toSet()
                for (p in s.world.items) {
                    check(!s.world.room.touches(p.at.x, p.at.y, 1f, 1f)) { "${p.item} in a wall" }
                    for (r in s.world.robots) check(hypot(p.at.x - r.x, p.at.y - r.y) > World.WAKE)
                }
                check(s.world.room.walkable(s.world.items.first().at)) {
                    "the items cannot be reached"
                }
                Session(seed).world.items shouldBe emptyList()
            }
        }

        "the shield is worn as well as a weapon: picking it up puts no weapon back" {
            val s = Session(5, itemsFirst = true)
            fun take(item: Item) {
                val at = s.world.items.single { it.item == item }.at
                s.world = s.world.copy(x = at.x, y = at.y, robots = emptyList())
                s.step(Input())
            }
            take(Item.MACHINE_GUN)
            take(Item.SHIELD)
            s.world.weapon shouldBe Weapon.MACHINE_GUN
            s.world.shield shouldBe SHIELD_HITS
            s.world.items.map { it.item } shouldBe listOf(Item.SHOTGUN)
        }

        "one of each item in the game, each in a room of its own, never the first" {
            checkAll(Arb.long()) { seed ->
                val s = Session(seed)
                s.homes.keys shouldBe Item.entries.toSet()
                s.homes.values.toSet().size shouldBe Item.entries.size
                check(Grid.START !in s.homes.values)
            }
        }

        "an item lies on open floor in its room, clear of walls and doors" {
            checkAll(20, Arb.long()) { seed ->
                val s = Session(seed)
                for ((item, c) in s.homes) {
                    s.arrive(c, s.room(c).doors.first())
                    val placed = s.world.items.single { it.item == item }
                    check(!s.world.room.touches(placed.at.x, placed.at.y, 1f, 1f)) {
                        "$item in a wall"
                    }
                    for (d in s.world.room.doors) {
                        check(
                            hypot(placed.at.x - Room.entry(d).x, placed.at.y - Room.entry(d).y) > 4f
                        )
                    }
                }
            }
        }

        "picking up the other weapon puts the first back where it was found; the shield never returns" {
            checkAll(10, Arb.long()) { seed ->
                val s = Session(seed)
                fun pick(item: Item) {
                    val c = s.homes.getValue(item)
                    s.arrive(c, s.room(c).doors.first())
                    val at = s.world.items.single { it.item == item }.at
                    s.world = s.world.copy(x = at.x, y = at.y, robots = emptyList())
                    s.step(Input())
                }
                pick(Item.SHOTGUN)
                s.world.weapon shouldBe Weapon.SHOTGUN
                pick(Item.MACHINE_GUN)
                s.world.weapon shouldBe Weapon.MACHINE_GUN
                // Back in the shotgun's room, it lies there again; the machine gun's room is bare.
                val sc = s.homes.getValue(Item.SHOTGUN)
                s.arrive(sc, s.room(sc).doors.first())
                s.world.items.map { it.item } shouldBe listOf(Item.SHOTGUN)
                s.world.weapon shouldBe Weapon.MACHINE_GUN
                pick(Item.SHIELD)
                s.world.shield shouldBe SHIELD_HITS
                val hc = s.homes.getValue(Item.SHIELD)
                s.arrive(hc, s.room(hc).doors.first())
                s.world.items.none { it.item == Item.SHIELD } shouldBe true
            }
        }
    })
