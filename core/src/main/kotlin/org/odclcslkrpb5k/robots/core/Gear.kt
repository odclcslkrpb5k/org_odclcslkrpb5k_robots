package org.odclcslkrpb5k.robots.core

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** What she fires with. She starts with [PLAIN]; the others are found. Append only. */
enum class Weapon(
    /** Ticks between one trigger and the next. */
    val reload: Long,
    /** The angles, in degrees either side of where she aims, of the shots one trigger fires. */
    val spread: List<Float>,
) {
    /** One shot at a time, two a second. */
    PLAIN(World.RATE / 2L, listOf(0f)),

    /** Four pellets in a slight fan, two a second. */
    SHOTGUN(World.RATE / 2L, listOf(-FAN_WIDE, -FAN_NARROW, FAN_NARROW, FAN_WIDE)),

    /** One shot at a time, about seven a second, each sprayed a little to one side or the other. */
    MACHINE_GUN(World.RATE / MACHINE_GUN_RATE, listOf(0f)),
}

private const val FAN_WIDE = 12f
private const val FAN_NARROW = 4f
private const val MACHINE_GUN_RATE = 7L

/** What can be found lying in a room: one of each in the whole game. Append only. */
enum class Item(val weapon: Weapon?) {
    SHOTGUN(Weapon.SHOTGUN),
    MACHINE_GUN(Weapon.MACHINE_GUN),
    SHIELD(null),
}

/** An item lying on the floor at [at]. */
data class Placed(val item: Item, val at: Point)

/** How many hits a shield takes before it is spent. */
const val SHIELD_HITS: Int = 4

/** After the shield takes a hit, nothing can hurt her this long (time to get clear). */
const val GUARD_TICKS: Long = World.RATE.toLong()

/** How close her middle comes to an item's to pick it up, in tiles. */
const val REACH: Float = 0.9f

/** The machine gun's spray, in degrees either side, and how it is chosen for each shot. */
private const val SPRAY = 18
private const val SPRAY_A = 2_654_435_761L
private const val DEGREES = 180.0

/**
 * The shots one trigger of [weapon] fires, hers, from [from] towards [to]; the machine gun's spray
 * changes with [tick], the same way every game. None when [to] is where they start.
 */
internal fun volley(from: Point, to: Point, weapon: Weapon, tick: Long): List<Shot> {
    val dx = to.x - from.x
    val dy = to.y - from.y
    if (dx * dx + dy * dy < MIN_AIM) return emptyList()
    val aim = atan2(dy, dx).toDouble()
    val angles =
        if (weapon == Weapon.MACHINE_GUN) {
            listOf(Math.floorMod((tick * SPRAY_A).toInt(), 2 * SPRAY + 1) - SPRAY.toFloat())
        } else {
            weapon.spread
        }
    val speed = World.SHOT * World.DT
    return angles.map { a ->
        val t = aim + a * Math.PI / DEGREES
        Shot(from.x, from.y, (cos(t) * speed).toFloat(), (sin(t) * speed).toFloat(), PLAYER)
    }
}

/** An item within her reach is hers: a weapon to fire with, or a shield. */
internal fun World.pickUp(): World {
    if (zapped) return this
    val found =
        items.firstOrNull { kotlin.math.hypot(it.at.x - x, it.at.y - y) < REACH } ?: return this
    val weaponNow = found.item.weapon ?: weapon
    val shieldNow = if (found.item == Item.SHIELD) SHIELD_HITS else shield
    return copy(items = items - found, weapon = weaponNow, shield = shieldNow, picked = found.item)
}

private const val MIN_AIM = 0.0025f
