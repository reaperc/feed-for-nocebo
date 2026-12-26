package com.custom.glassdiscover.overlay

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.ImageView
import com.custom.glassdiscover.theme.Palette

/**
 * Stands between the feed and whatever opens from it, showing a picture of the feed. The feed itself is a window that
 * lies over the launcher, and it has to go before another app can be seen. Without this, the home screen would show
 * until that app is ready, and again on the way back.
 */
class Doorway : Activity() {
    class Trip(
        val picture: Bitmap?, val look: Palette,
        /** Opens the other app from here. False when that failed. */
        val go: (Context) -> Boolean,
        /** Whether Back leads to the feed again. */
        val returns: Boolean,
        /** This is on the screen now, so the feed's own window can go. */
        val onShown: () -> Unit,
        /** The person is back. The feed calls the function it is given once it can be seen again. */
        val onReturn: (() -> Unit) -> Unit
    )

    private val main = Handler(Looper.getMainLooper())
    private var trip: Trip? = null
    private var image: ImageView? = null
    private var shown = false
    private var gone = false
    private var away = false
    private var ending = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        still()
        val now = next
        next = null
        if (now == null) return finish()
        trip = now
        here?.takeIf { it !== this }?.end()
        here = this
        window.apply {
            setBackgroundDrawable(ColorDrawable(now.look.page))
            setDecorFitsSystemWindows(false)
            @Suppress("DEPRECATION")
            statusBarColor = Color.TRANSPARENT
            @Suppress("DEPRECATION")
            navigationBarColor = Color.TRANSPARENT
            isNavigationBarContrastEnforced = false
            isStatusBarContrastEnforced = false
            attributes = attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
        }
        val view = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_XY
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setImageBitmap(now.picture)
        }
        image = view
        setContentView(view)
        val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (now.look.dark) 0 else mask, mask)
        whenDrawn(view, 160) { arrived() }
    }

    private fun arrived() {
        val now = trip ?: return
        if (shown || isFinishing) return
        shown = true
        now.onShown()
        gone = true
        if (!now.go(this)) comeBack()
    }

    override fun onPause() {
        super.onPause()
        if (gone) away = true
    }

    override fun onResume() {
        super.onResume()
        // Something that opens from a menu can come right after it, so this waits a moment to be sure
        if (away) main.postDelayed(back, 60)
    }

    private val back = Runnable { comeBack() }

    override fun onStop() {
        super.onStop()
        main.removeCallbacks(back)
        if (gone && trip?.returns == false) end()
    }

    override fun onWindowFocusChanged(has: Boolean) {
        super.onWindowFocusChanged(has)
        if (!has) main.removeCallbacks(back)
        else if (away) main.postDelayed(back, 60)
    }

    private fun comeBack() {
        main.removeCallbacks(back)
        val now = trip ?: return end()
        if (ending || isFinishing) return
        ending = true
        if (now.returns) now.onReturn { end() } else end()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (gone) comeBack()
    }

    /** The picture would be stretched in a turned screen. The plain color of the feed fits any. */
    override fun onConfigurationChanged(now: android.content.res.Configuration) {
        super.onConfigurationChanged(now)
        image?.setImageDrawable(null)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) image?.setImageDrawable(null)
    }

    fun end() {
        if (here === this) here = null
        trip = null
        main.removeCallbacksAndMessages(null)
        if (!isFinishing) finish()
        still()
    }

    override fun onDestroy() {
        if (here === this) here = null
        image?.setImageDrawable(null)
        super.onDestroy()
    }

    /** No animation of its own, coming or going. */
    private fun still() {
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        /** Handed over in memory: the picture is too large for an intent, and nobody else can start this. */
        var next: Trip? = null

        @Volatile
        var here: Doorway? = null
            private set

        /** Runs [then] once, when what [view]'s window shows now is on the screen, or after [atMost] milliseconds. */
        fun whenDrawn(view: View, atMost: Long, then: () -> Unit) {
            val main = Handler(Looper.getMainLooper())
            var done = false
            val once = Runnable {
                if (!done) {
                    done = true
                    then()
                }
            }
            main.postDelayed(once, atMost)
            runCatching {
                view.viewTreeObserver.registerFrameCommitCallback { main.post(once) }
                view.invalidate()
            }
        }
    }
}
