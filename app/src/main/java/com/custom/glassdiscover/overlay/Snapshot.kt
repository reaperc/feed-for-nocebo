package com.custom.glassdiscover.overlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View

/** A picture of the feed as it is on the screen. It stays in memory, and only until the person is back. */
object Snapshot {
    /** Always answers, within about a fifth of a second. Null when no picture could be made. */
    fun of(view: View, then: (Bitmap?) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        var done = false
        fun answer(picture: Bitmap?) {
            if (done) return
            done = true
            then(picture ?: drawn(view))
        }
        // One more frame first, so that a menu that just closed isn't in the picture
        Doorway.whenDrawn(view, 60) {
            if (Build.VERSION.SDK_INT < 34 || !view.isAttachedToWindow) return@whenDrawn answer(null)
            main.postDelayed({ answer(null) }, 140)
            val asked = runCatching {
                PixelCopy.request(PixelCopy.Request.Builder.ofWindow(view).build(), { main.post(it) }) { result ->
                    answer(if (result.status == PixelCopy.SUCCESS) result.bitmap else null)
                }
            }.isSuccess
            if (!asked) answer(null)
        }
    }

    private fun drawn(view: View): Bitmap? = runCatching {
        if (view.width <= 0 || view.height <= 0) return null
        Bitmap.createBitmap(view.width, view.height, Bitmap.Config.RGB_565).also { view.draw(Canvas(it)) }
    }.getOrNull()
}
