package com.custom.glassdiscover.listen

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.custom.glassdiscover.R
import com.custom.glassdiscover.mine.Net

/**
 * Lets an episode go on while the feed is closed or the screen is off, which Android only allows with a notice that
 * shows what plays. The buttons there and on headphones come in here.
 */
class PodcastService : Service() {
    private var session: MediaSession? = null
    private var inFront = false
    private var art: Pair<String, Bitmap?>? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = this
        // After the app was stopped, a press on the notice goes on with the same episode
        Podcast.remember(this)
        session = MediaSession(this, com.custom.glassdiscover.bridge.Launcher.APP).apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { if (!Playing.sounds) Playing.toggle() }
                override fun onPause() = Playing.pause()
                override fun onStop() = Playing.pause()
                override fun onSeekTo(pos: Long) { if (!Playing.inParts) Playing.goTo(pos.toInt()) }
                override fun onRewind() = Playing.back()
                override fun onFastForward() = Playing.on()
                override fun onSkipToNext() = Playing.next()
                override fun onCustomAction(action: String, extras: Bundle?) = handle(action, null)
            }, Handler(Looper.getMainLooper()))
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handle(intent?.action, intent)
        // Android waits for this after every start, also when there is nothing left to play
        if (!inFront) toFront()
        show()
        return START_NOT_STICKY
    }

    private fun handle(action: String?, intent: Intent?) {
        when (action) {
            PLAY -> Podcast.Episode.from(intent?.getStringExtra(EPISODE))?.let { Podcast.play(this, it) }
            TOGGLE -> Playing.toggle()
            BACK -> Playing.back()
            ON -> Playing.on()
            NEXT -> Playing.next()
            CLOSE -> Playing.close()
            BRIEF -> Radio.brief(this)
        }
    }

    private fun toFront() {
        runCatching { startForeground(NOTICE, notice(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) }.onSuccess { inFront = true }
    }

    private fun show() {
        describe()
        when (Playing.state) {
            Podcast.State.OFF -> {
                inFront = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                getSystemService(NotificationManager::class.java)!!.cancel(NOTICE)
                stopSelf()
            }
            Podcast.State.PLAYING, Podcast.State.LOADING -> if (inFront) post() else toFront()
            else -> {
                // Paused: the notice stays, and can be swiped away
                if (inFront) stopForeground(STOP_FOREGROUND_DETACH)
                inFront = false
                post()
            }
        }
    }

    private fun post() = getSystemService(NotificationManager::class.java)!!.notify(NOTICE, notice())

    private fun describe() {
        val now = session ?: return
        val what = Playing.what ?: return
        now.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, what.title).putString(MediaMetadata.METADATA_KEY_ARTIST, what.show)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, Playing.length().toLong().takeIf { it > 0 && !Playing.inParts } ?: -1L)
            .apply { picture(what.picture)?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) } }.build())
        val playing = Playing.state == Podcast.State.PLAYING
        // An article has no length in time, so there's no line to show for it
        val at = if (Playing.inParts) PlaybackState.PLAYBACK_POSITION_UNKNOWN else Playing.position().toLong()
        now.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_REWIND or PlaybackState.ACTION_FAST_FORWARD or PlaybackState.ACTION_STOP or
                (if (Playing.inParts) 0L else PlaybackState.ACTION_SEEK_TO) or (if (Playing.isRadio && !Playing.isBriefing) PlaybackState.ACTION_SKIP_TO_NEXT else 0L))
            .setState(if (playing) PlaybackState.STATE_PLAYING else if (Playing.state == Podcast.State.LOADING) PlaybackState.STATE_BUFFERING else PlaybackState.STATE_PAUSED, at, if (playing) Playing.speed() / 100f else 0f)
            .addCustomAction(BACK, getString(if (Playing.isRadio) R.string.radio_back else R.string.podcast_back), R.drawable.ic_back)
            .addCustomAction(ON, getString(if (Playing.isRadio) R.string.radio_on_a_bit else R.string.podcast_on), R.drawable.ic_on)
            .apply { if (Playing.isRadio) addCustomAction(CLOSE, getString(if (Playing.isBriefing) R.string.brief_stop else R.string.radio_stop), R.drawable.ic_close) }
            .build())
    }

    private fun notice(): Notification {
        val manager = getSystemService(NotificationManager::class.java)!!
        manager.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.podcast_channel), NotificationManager.IMPORTANCE_LOW))
        val what = Playing.what
        val playing = Playing.sounds
        val radio = Playing.isRadio
        fun action(icon: Int, name: Int, does: String) = Notification.Action.Builder(Icon.createWithResource(this, icon), getString(name), press(this, does)).build()
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_podcast)
            .setContentTitle(what?.title ?: getString(R.string.app_name)).setContentText(what?.show.orEmpty()).apply { if (radio && !Playing.isBriefing) setSubText(getString(R.string.radio)) }
            .setLargeIcon(what?.let { picture(it.picture) })
            .setVisibility(Notification.VISIBILITY_PUBLIC).setShowWhen(false).setOngoing(playing)
            .setDeleteIntent(press(this, CLOSE))
            .addAction(action(R.drawable.ic_back, if (radio) R.string.radio_back else R.string.podcast_back, BACK))
            .addAction(if (playing) action(R.drawable.ic_pause, R.string.listen_pause, TOGGLE) else action(R.drawable.ic_play, R.string.listen_play, TOGGLE))
            .addAction(if (Playing.isBriefing) action(R.drawable.ic_on, R.string.radio_on_a_bit, ON) else if (radio) action(R.drawable.ic_next, R.string.radio_next, NEXT) else action(R.drawable.ic_on, R.string.podcast_on, ON))
            .apply { if (radio) addAction(action(R.drawable.ic_close, if (Playing.isBriefing) R.string.brief_stop else R.string.radio_stop, CLOSE)) }
            .setStyle(Notification.MediaStyle().setMediaSession(session?.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    /** The show's picture, once it is here. */
    private fun picture(from: String): Bitmap? {
        art?.let { if (it.first == from) return it.second }
        art = from to null
        if (!Net.allowed(from)) return null
        val main = Handler(Looper.getMainLooper())
        Thread {
            val found = runCatching { small(Net.get(from).takeIf { it.code == 200 }!!.body) }.getOrNull() ?: return@Thread
            main.post {
                if (running !== this || art?.first != from) return@post
                art = from to found
                if (Playing.state != Podcast.State.OFF) show()
            }
        }.start()
        return null
    }

    private fun small(bytes: ByteArray): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        var by = 1
        while (maxOf(size.outWidth, size.outHeight) / by > 640) by *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = by })
    }

    override fun onDestroy() {
        running = null
        session?.release()
        session = null
        super.onDestroy()
    }

    companion object {
        private const val NOTICE = 21
        private const val CHANNEL = "podcast"
        const val PLAY = "play"
        const val TOGGLE = "toggle"
        const val BACK = "back"
        const val ON = "on"
        const val NEXT = "next"
        const val CLOSE = "close"
        const val BRIEF = "brief"
        const val EPISODE = "episode"
        private var running: PodcastService? = null

        fun press(context: Context, action: String, episode: String? = null): PendingIntent {
            val intent = Intent(context, PodcastService::class.java).setAction(action).apply { episode?.let { putExtra(EPISODE, it) } }
            return PendingIntent.getForegroundService(context, (action + episode).hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        /** After every change of the player. */
        fun follow(context: Context) {
            val now = running
            val sounds = Playing.sounds
            if (now != null && (now.inFront || !sounds)) return now.show()
            // Without it the episode still plays, only not for long once the feed is closed
            if (sounds) runCatching { context.startForegroundService(Intent(context, PodcastService::class.java)) }
        }
    }
}
