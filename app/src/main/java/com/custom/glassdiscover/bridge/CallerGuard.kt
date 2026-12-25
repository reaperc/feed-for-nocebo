package com.custom.glassdiscover.bridge

import android.content.Context
import android.os.Binder
import android.os.Process
import com.custom.glassdiscover.diagnostics.OverlayDiagnostics

/** Only Nocebo Launcher may drive the overlay; every other app on the phone is refused. */
object CallerGuard {
    private val ALLOWED_PACKAGES = setOf("boo.noce.launcher", "boo.noce.launcher.dev")

    fun enforce(context: Context) {
        val uid = Binder.getCallingUid()
        if (uid == Process.myUid()) return
        val packages = context.packageManager.getPackagesForUid(uid)
        if (packages != null && packages.any { it in ALLOWED_PACKAGES }) return
        OverlayDiagnostics.recordError(context, "Refused a connection from another app (uid $uid)")
        throw SecurityException("Caller is not allowed to use this feed")
    }
}
