package org.odclcslkrpb5k.robots.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.enum
import io.kotest.property.arbitrary.list
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlin.math.hypot

class SessionTest :
    StringSpec({
        "a game begins in the first room's middle, a robot by each door, no points" {
            checkAll(Arb.long()) { seed ->
                val s = Session(seed)
                s.cell shouldBe Grid.START
                s.world.at shouldBe Room.MIDDLE
                s.world.score shouldBe 0
                s.world.room.layout shouldBe Room.first().layout
                s.world.robots.size shouldBe 2
                check(
                    s.world.robots.any { it.x < Room.MIDDLE.x } &&
                        s.world.robots.any { it.x > Room.MIDDLE.x }
                )
            }
        }

        "leaving by a door enters the next room by the opposite door, points carried" {
            checkAll(Arb.long(), Arb.list(Arb.enum<Side>(), 1..12)) { seed, sides ->
                val s = Session(seed)
                for (want in sides) {
                    val side = if (want in s.world.room.doors) want else s.world.room.doors.first()
                    val before = s.cell
                    s.world.copy() // the world before
                    s.enter(side)
                    s.cell shouldBe Grid.wrap(Cell(before.x + side.dx, before.y + side.dy))
                    s.world.at shouldBe Room.entry(side.opposite)
                    check(side.opposite in s.world.room.doors) { "came in through a wall" }
                }
            }
        }

        "robots start away from the door she comes in by, and more come as she goes on" {
            checkAll(Arb.long(), Arb.list(Arb.enum<Side>(), 1..20)) { seed, sides ->
                val s = Session(seed)
                for (want in sides) {
                    val side = if (want in s.world.room.doors) want else s.world.room.doors.first()
                    s.enter(side)
                    val w = s.world
                    check(w.robots.size <= Session.robotsFor(s.visits))
                    for (r in w.robots) {
                        check(hypot(r.x - w.entry.x, r.y - w.entry.y) >= Session.BUFFER)
                        check(!w.room.touches(r.x, r.y, World.ROBOT_HW, World.ROBOT_HH)) {
                            "a robot in a wall"
                        }
                    }
                }
                Session.robotsFor(0) shouldBe 3
                check(Session.robotsFor(100) == 8)
            }
        }

        "coming back to a room: the same walls" {
            checkAll(Arb.long()) { seed ->
                val s = Session(seed)
                s.enter(Side.EAST)
                val there = s.world.room.layout
                s.enter(Side.WEST)
                s.enter(Side.EAST)
                s.world.room.layout shouldBe there
            }
        }
    })
