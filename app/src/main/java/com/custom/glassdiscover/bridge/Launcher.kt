package com.custom.glassdiscover.bridge

/**
 * What differs between launchers. This one is for Nocebo Launcher. The Nova version has another file in this place,
 * at app/src/nova, and shares everything that isn't there.
 */
object Launcher {
    /** Only these apps may drive the overlay. */
    val PACKAGES = setOf("boo.noce.launcher", "boo.noce.launcher.dev")
    const val PACKAGE = "boo.noce.launcher"
    const val NAME = "Nocebo Launcher"

    const val APP = "Feed for Nocebo"
    /** What this app calls itself when it asks a site for its feed. */
    const val AGENT = "FeedForNocebo"
    /** How the files that the app offers to save begin. */
    const val FILES = "feed-for-nocebo"
    /** YouTube's player wants to know which app it plays in. */
    const val ORIGIN = "https://boo.noce.companion/"

    /** Nocebo gets the overlay through a bridge. Other launchers take it right from the service. */
    const val HAS_BRIDGE = true
    /** This app's own releases on GitHub. The repository goes by its number, so that it is still found under another name. */
    const val LATEST = "https://api.github.com/repositories/1510766613/releases/latest"
    const val HOME = "https://github.com/reaperc/feed-for-nocebo"
    /** What a release's app file is called, for its number or for its name like 4.1. */
    fun fileOf(version: Int, name: String) = "feed-for-nocebo-unofficial-$version.apk"
    /** Whether Android lets a computer with USB debugging into this app's data. Then a sign-in needs a warning first. */
    const val OPEN_TO_DEBUGGING = false
}
