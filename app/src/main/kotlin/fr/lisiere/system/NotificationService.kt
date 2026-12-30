package fr.lisiere.system

import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import fr.lisiere.info.Message
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Le morceau en cours. [since] est la dernière activité du lecteur, sur l'horloge `elapsedRealtime`. */
data class Track(val title: String, val artist: String, val playing: Boolean, val packageName: String, val since: Long)

/**
 * Lit les notifications, et la musique en cours qu'Android réserve au même accès. Rien n'est enregistré ni
 * envoyé : tout vit en mémoire, le temps que la notification existe.
 */
class NotificationService : NotificationListenerService() {
    private val posted = LinkedHashMap<String, StatusBarNotification>()

    private var controllers: List<MediaController> = emptyList()
    private val onSessions = MediaSessionManager.OnActiveSessionsChangedListener { follow(it.orEmpty()) }
    private val onMedia = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publishTrack()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publishTrack()
    }

    override fun onListenerConnected() {
        instance = this
        posted.clear()
        runCatching { activeNotifications }.getOrNull().orEmpty().forEach { posted[it.key] = it }
        publishMessages()
        val sessions = getSystemService(MediaSessionManager::class.java)
        runCatching {
            sessions.addOnActiveSessionsChangedListener(onSessions, component(this))
            follow(sessions.getActiveSessions(component(this)))
        }
    }

    override fun onListenerDisconnected() = clear()

    override fun onDestroy() {
        clear()
        super.onDestroy()
    }

    private fun clear() {
        getSystemService(MediaSessionManager::class.java).removeOnActiveSessionsChangedListener(onSessions)
        follow(emptyList())
        posted.clear()
        _messages.value = emptyList()
        if (instance === this) instance = null
    }

    override fun onNotificationPosted(notification: StatusBarNotification) {
        posted[notification.key] = notification
        publishMessages()
    }

    override fun onNotificationRemoved(notification: StatusBarNotification) {
        posted.remove(notification.key)
        publishMessages()
    }

    private fun publishMessages() {
        _messages.value = posted.values.mapNotNull(::read)
    }

    private fun read(posted: StatusBarNotification): Message? {
        val notification = posted.notification
        // Ni les tâches en cours (musique, navigation…), ni le résumé d'un groupe dont on a déjà le détail.
        val ignored = Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE or Notification.FLAG_GROUP_SUMMARY
        if (notification.flags and ignored != 0 || notification.category == Notification.CATEGORY_TRANSPORT) return null
        val ranking = Ranking()
        if (currentRanking?.getRanking(posted.key, ranking) == true && ranking.importance <= NotificationManager.IMPORTANCE_MIN) return null
        val title = notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return null
        return Message(posted.key, posted.packageName, posted.user != Process.myUserHandle(), title, text, posted.postTime, replyAction(notification) != null)
    }

    private fun replyAction(notification: Notification): Notification.Action? =
        notification.actions?.firstOrNull { action -> action.remoteInputs?.any { it.allowFreeFormInput } == true }

    private fun follow(active: List<MediaController>) {
        controllers.forEach { it.unregisterCallback(onMedia) }
        controllers = active
        controllers.forEach { it.registerCallback(onMedia) }
        publishTrack()
    }

    /** Le lecteur qui joue ; à défaut, le dernier utilisé, qu'Android place en tête. */
    private fun current(): MediaController? = controllers.firstOrNull { it.playing() } ?: controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED }

    private fun publishTrack() {
        _track.value = current()?.let { player ->
            val title = player.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
            val artist = player.metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
            if (title.isBlank()) null else Track(title, artist, player.playing(), player.packageName, player.playbackState?.lastPositionUpdateTime ?: 0)
        }
    }

    companion object {
        private var instance: NotificationService? = null
        private val _messages = MutableStateFlow<List<Message>>(emptyList())
        private val _track = MutableStateFlow<Track?>(null)
        val messages: StateFlow<List<Message>> = _messages.asStateFlow()
        val track: StateFlow<Track?> = _track.asStateFlow()

        fun component(context: Context) = ComponentName(context, NotificationService::class.java)

        fun allowed(context: Context): Boolean = context.getSystemService(NotificationManager::class.java).isNotificationListenerAccessGranted(component(context))

        /** Répond sans ouvrir l'appli ; `false` si la notification n'est plus là. */
        fun reply(key: String, text: String): Boolean = withNotification(key) { service, notification ->
            val action = checkNotNull(service.replyAction(notification))
            val results = Bundle().apply { action.remoteInputs.filter { it.allowFreeFormInput }.forEach { putCharSequence(it.resultKey, text) } }
            val answer = Intent()
            RemoteInput.addResultsToIntent(action.remoteInputs, answer, results)
            action.actionIntent.send(service, 0, answer)
        }

        fun open(key: String): Boolean = withNotification(key) { service, notification ->
            send(checkNotNull(notification.contentIntent))
            if (notification.flags and Notification.FLAG_AUTO_CANCEL != 0) service.cancelNotification(key)
        }

        fun dismiss(key: String): Boolean = withNotification(key) { service, _ -> service.cancelNotification(key) }

        fun playPause() {
            val player = instance?.current() ?: return
            with(player) { if (playing()) transportControls.pause() else transportControls.play() }
        }

        fun next() {
            instance?.current()?.transportControls?.skipToNext()
        }

        private fun MediaController.playing() = playbackState?.state in setOf(PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING)

        private fun withNotification(key: String, action: (NotificationService, Notification) -> Unit): Boolean {
            val service = instance ?: return false
            val notification = service.posted[key]?.notification ?: return false
            return runCatching { action(service, notification) }.isSuccess
        }

        /** Depuis Android 14, qui envoie l'intention doit permettre explicitement l'ouverture d'un écran. */
        private fun send(intent: PendingIntent) {
            if (Build.VERSION.SDK_INT < 34) return intent.send()
            val options = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            intent.send(options.toBundle())
        }
    }
}
