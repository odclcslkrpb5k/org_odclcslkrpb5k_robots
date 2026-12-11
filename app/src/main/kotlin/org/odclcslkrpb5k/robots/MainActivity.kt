package org.odclcslkrpb5k.robots

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.WindowInsets
import android.view.WindowInsetsController
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.random.Random
import org.odclcslkrpb5k.robots.adapters.BestStore
import org.odclcslkrpb5k.robots.core.Outcome
import org.odclcslkrpb5k.robots.core.Session

/**
 * The game, full screen. Each launch is a new game: new rooms, a score of 0, in the first room. The
 * best score is read on the disk thread before play begins, and saved there whenever she enters a
 * room or the game leaves the screen with a new best.
 */
class MainActivity : Activity() {
    private val view by lazy { GameView(this) }
    private val store by lazy { BestStore(filesDir) }
    private var loaded = false
    private var saved = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(view)
        // All the items in the first room, for trying them out: only a launch with this extra
        // (adb) sets it; the launcher never does.
        view.session = Session(Random.nextLong(), intent.getBooleanExtra(ITEMS_FIRST, false))
        view.onRoom = { save() }
        disk.execute {
            val best = store.load()
            main.post {
                if (!isDestroyed) {
                    saved = best
                    view.best = maxOf(view.best, best)
                    view.loadedBest = true
                    loaded = true
                    if (hasWindowFocus()) view.resume()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (loaded) view.resume()
    }

    override fun onPause() {
        super.onPause()
        view.pause()
        save()
    }

    override fun onDestroy() {
        super.onDestroy()
        view.release()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        window.insetsController?.let {
            it.hide(WindowInsets.Type.systemBars())
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        if (loaded) view.resume()
    }

    /** A best score higher than the one on disk is written there. */
    private fun save() {
        val best = view.best
        if (!loaded || best <= saved) return
        saved = best
        disk.execute {
            val done = store.save(best)
            if (done is Outcome.Err) Log.w(TAG, "best not saved: ${done.error}")
        }
    }

    private companion object {
        const val TAG = "MainActivity"

        /** `adb shell am start -n org.odclcslkrpb5k.robots/.MainActivity --ez items_first true` */
        const val ITEMS_FIRST = "items_first"
        /** The one thread that reads and writes the best score, in the order asked. */
        val disk: ExecutorService = Executors.newSingleThreadExecutor()
        val main = Handler(Looper.getMainLooper())
    }
}
