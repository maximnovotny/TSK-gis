package app.today.launcher.data

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.KeyEvent
import app.today.launcher.BuildConfig
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Počítá smazatelná oznámení. Text oznámení nikam neukládá ani neposílá. */
class NotificationListener : NotificationListenerService() {
    override fun onListenerConnected() = update()
    override fun onListenerDisconnected() { count.value = null }
    override fun onNotificationPosted(sbn: StatusBarNotification?) = update()
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = update()

    private fun update() {
        count.value = runCatching { activeNotifications }.getOrNull().orEmpty().count {
            it.isClearable && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
        }
    }

    companion object {
        /** null = služba neběží, chybí přístup k oznámením. */
        val count = MutableStateFlow<Int?>(null)
    }
}

class MediaMonitor(private val context: Context) {
    private var controller: MediaController? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: Flow<Media> = if (!BuildConfig.NOTIFICATION_ACCESS) playback() else NotificationListener.count
        .map { it != null }
        .distinctUntilChanged()
        .flatMapLatest { if (it) sessions() else flowOf(Media()) }

    /** Bez přístupu k oznámením systém prozradí jen to, jestli nějaká hudba hraje. */
    private fun playback(): Flow<Media> = callbackFlow {
        val audio = context.getSystemService(AudioManager::class.java)
        fun publish(active: List<AudioPlaybackConfiguration>) {
            val playing = active.any { it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA }
            trySend(Media(connected = true, active = true, playing = playing))
        }
        val callback = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) = publish(configs)
        }
        audio.registerAudioPlaybackCallback(callback, Handler(Looper.getMainLooper()))
        publish(audio.activePlaybackConfigurations)
        awaitClose { audio.unregisterAudioPlaybackCallback(callback) }
    }

    private fun sessions(): Flow<Media> = callbackFlow {
        val manager = context.getSystemService(MediaSessionManager::class.java)
        val listener = ComponentName(context, NotificationListener::class.java)
        val handler = Handler(Looper.getMainLooper())
        var controllers = emptyList<MediaController>()

        fun publish() {
            controller = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: controllers.firstOrNull()
            trySend(controller?.toMedia() ?: Media(connected = true))
        }
        val callback = object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
            override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        }
        fun attach(active: List<MediaController>) {
            controllers.forEach { it.unregisterCallback(callback) }
            controllers = active
            controllers.forEach { it.registerCallback(callback, handler) }
            publish()
        }
        val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { attach(it.orEmpty()) }
        try {
            manager.addOnActiveSessionsChangedListener(sessionsChanged, listener, handler)
            attach(manager.getActiveSessions(listener))
        } catch (_: SecurityException) {
            trySend(Media()) // přístup byl mezitím odebrán
        }
        awaitClose {
            manager.removeOnActiveSessionsChangedListener(sessionsChanged)
            controllers.forEach { it.unregisterCallback(callback) }
            controller = null
        }
    }

    private fun MediaController.toMedia(): Media {
        val meta = metadata
        val playback = playbackState
        return Media(
            connected = true,
            active = true,
            playing = playback?.state == PlaybackState.STATE_PLAYING,
            title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
            artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0,
            positionMs = playback?.position ?: 0,
            positionAt = playback?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime(),
            speed = playback?.playbackSpeed ?: 1f,
        )
    }

    val playerPackage: String? get() = controller?.packageName

    fun playPause() {
        val c = controller ?: return key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause() else c.transportControls.play()
    }

    fun next() = controller?.transportControls?.skipToNext() ?: key(KeyEvent.KEYCODE_MEDIA_NEXT)

    fun previous() = controller?.transportControls?.skipToPrevious() ?: key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    /** Bez přístupu k relacím fungují aspoň systémové mediální klávesy. */
    private fun key(code: Int) {
        val audio = context.getSystemService(AudioManager::class.java)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }
}
