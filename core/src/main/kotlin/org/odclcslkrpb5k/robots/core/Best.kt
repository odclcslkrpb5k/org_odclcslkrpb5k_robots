package org.odclcslkrpb5k.robots.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Why a saved best score could not be read. */
enum class BestError {
    WRONG_SIZE,
    NOT_BEST,
    UNKNOWN_VERSION,
    OUT_OF_RANGE,
}

/**
 * The one thing the game keeps between games: the best score. Little-endian:
 *
 *     magic "RBOT" | version u16 | best u32
 *
 * Anything else read back is an error value, never an exception (BD-1): the game then starts with
 * no best score rather than crash.
 */
object BestCodec {
    const val VERSION: Int = 1
    const val MAX: Int = 999_999
    private const val MAGIC = 0x544F4252 // "RBOT" read little-endian
    private const val SIZE = 4 + 2 + 4
    private const val U16 = 0xFFFF

    fun encode(best: Int): ByteArray {
        require(best in 0..MAX) { "best" }
        return ByteBuffer.allocate(SIZE)
            .order(ByteOrder.LITTLE_ENDIAN)
            .putInt(MAGIC)
            .putShort(VERSION.toShort())
            .putInt(best)
            .array()
    }

    fun decode(bytes: ByteArray): Outcome<Int, BestError> {
        if (bytes.size != SIZE) return Outcome.Err(BestError.WRONG_SIZE)
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (b.int != MAGIC) return Outcome.Err(BestError.NOT_BEST)
        if ((b.short.toInt() and U16) != VERSION) return Outcome.Err(BestError.UNKNOWN_VERSION)
        val best = b.int
        return if (best in 0..MAX) Outcome.Ok(best) else Outcome.Err(BestError.OUT_OF_RANGE)
    }
}
