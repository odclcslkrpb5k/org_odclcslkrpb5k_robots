package org.odclcslkrpb5k.robots.adapters

import android.util.AtomicFile
import android.util.Log
import androidx.core.util.tryWrite
import java.io.File
import java.io.IOException
import org.odclcslkrpb5k.robots.core.BestCodec
import org.odclcslkrpb5k.robots.core.Outcome

/**
 * The best score on disk (ER-3: the only code that touches the file), in `progress/`, which Auto
 * Backup carries. Written atomically: a write finishes or leaves the old file. A missing or
 * unreadable file is no best score yet: a lost number beats a game that will not open. Disk thread
 * only.
 */
class BestStore(filesDir: File) {
    private val file = AtomicFile(File(File(filesDir, "progress"), "best.bin"))

    fun load(): Int {
        if (!file.baseFile.exists()) return 0
        val bytes =
            try {
                file.readFully()
            } catch (e: IOException) {
                Log.w(TAG, "best unreadable: ${e.javaClass.simpleName}")
                return 0
            }
        return when (val best = BestCodec.decode(bytes)) {
            is Outcome.Ok -> best.value
            is Outcome.Err -> 0.also { Log.w(TAG, "best does not decode: ${best.error}") }
        }
    }

    fun save(best: Int): Outcome<Unit, String> =
        try {
            val dir = file.baseFile.parentFile
            if (dir != null && !dir.isDirectory && !dir.mkdirs()) throw IOException("mkdirs")
            file.tryWrite { it.write(BestCodec.encode(best.coerceIn(0, BestCodec.MAX))) }
            Outcome.Ok(Unit)
        } catch (e: IOException) {
            Log.w(TAG, "best not saved: ${e.javaClass.simpleName}")
            Outcome.Err(e.javaClass.simpleName)
        }

    private companion object {
        const val TAG = "BestStore"
    }
}
