package org.odclcslkrpb5k.robots.core

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.property.Arb
import io.kotest.property.arbitrary.byte
import io.kotest.property.arbitrary.byteArray
import io.kotest.property.arbitrary.int
import io.kotest.property.checkAll
import kotlin.math.abs

class AssetsTest :
    StringSpec({
        "every sprite is a rectangle of known colors, with something to see" {
            for (s in Sprites.ALL) {
                check(s.height > 0 && s.width > 0) { "${s.name} is empty" }
                check(s.rows.all { it.length == s.width }) {
                    "${s.name} has rows of different widths"
                }
                val unknown = s.rows.joinToString("").toSet() - Sprites.BASE.keys
                check(unknown.isEmpty()) { "${s.name} uses $unknown" }
                check(s.pixels(Sprites.BASE).any { it != 0 }) { "${s.name} is all clear" }
            }
            // The player is solid white; a robot's eye row is its visor.
            check(
                Sprites.PLAYER.all { s -> s.rows.joinToString("").all { it == '.' || it == 'W' } }
            )
            check(
                Sprites.ROBOT.all { s ->
                    s.rows[Sprites.EYE_ROW].substring(Sprites.EYE_FROM, Sprites.EYE_TO + 1).all {
                        it == 'E'
                    }
                }
            )
        }

        "every sound is short, gentle, audible, and starts and ends at silence" {
            val peak = (Tones.PEAK * Short.MAX_VALUE).toInt() + 1
            for (t in Tones.ALL) {
                val s = t.samples
                check(s.size in Tones.RATE / 50..Tones.RATE) { "${t.name}: ${s.size} samples" }
                check(s.all { abs(it.toInt()) <= peak }) { "${t.name} is louder than its peak" }
                check(s.any { abs(it.toInt()) > peak / 3 }) { "${t.name} is nearly silent" }
                check(abs(s.first().toInt()) < peak / 20 && abs(s.last().toInt()) < peak / 20) {
                    "${t.name} would click"
                }
            }
        }

        "no sound jumps between samples, even where its notes meet" {
            val peak = Tones.PEAK * Short.MAX_VALUE
            for (t in Tones.ALL) {
                val worst = t.samples.toList().zipWithNext { a, b -> abs(a - b) }.max()
                check(worst < peak * 0.6) { "${t.name} jumps by $worst" }
            }
        }

        "a best score reads back as written; anything else is an error, never an exception" {
            checkAll(Arb.int(0, BestCodec.MAX)) { best ->
                BestCodec.decode(BestCodec.encode(best)) shouldBe Outcome.Ok(best)
            }
            checkAll(Arb.byteArray(Arb.int(0, 14), Arb.byte())) { bytes ->
                val r = BestCodec.decode(bytes)
                if (r is Outcome.Ok) BestCodec.encode(r.value).toList() shouldBe bytes.toList()
            }
            val good = BestCodec.encode(5)
            BestCodec.decode(good.copyOf().also { it[0] = 0 }) shouldBe
                Outcome.Err(BestError.NOT_BEST)
            BestCodec.decode(good.copyOf().also { it[4] = 2 }) shouldBe
                Outcome.Err(BestError.UNKNOWN_VERSION)
            BestCodec.decode(good.copyOf().also { it[9] = -1 }) shouldBe
                Outcome.Err(BestError.OUT_OF_RANGE)
        }
    })
