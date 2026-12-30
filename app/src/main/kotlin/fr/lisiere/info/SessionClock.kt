package fr.lisiere.info

/** Quitter une appli moins longtemps que cela, c'est encore la même ouverture. */
const val SAME_OPENING = 60_000L

/** Le temps passé dans chaque appli depuis son ouverture. Les heures sont en millisecondes, d'une horloge qui ne recule pas. */
class SessionClock {
    private class Left(val spent: Long, val at: Long)

    private val left = mutableMapOf<String, Left>()
    private val granted = mutableSetOf<String>()
    private var since = 0L

    /** L'appli à l'écran, ou `null`. */
    var front: String? = null
        private set

    fun show(app: String?, now: Long) {
        if (app == front) return
        front?.let { left[it] = Left(spent(it, now), now) }
        front = app
        since = now
        // L'appli qui revient trop tard repart de zéro.
        left.values.removeAll { now - it.at >= SAME_OPENING }
        granted.retainAll(left.keys)
    }

    fun spent(app: String, now: Long): Long {
        val before = left[app]
        return if (app == front) (before?.spent ?: 0) + now - since else before?.takeIf { now - it.at < SAME_OPENING }?.spent ?: 0
    }

    fun restart(app: String, now: Long) {
        left -= app
        if (app == front) since = now
    }

    /** L'utilisateur a confirmé malgré la limite par jour : elle ne joue plus jusqu'à la fin de cette ouverture. */
    fun grant(app: String, now: Long) {
        if (app != front) left[app] = Left(spent(app, now), now)
        granted += app
    }

    fun isGranted(app: String): Boolean = app in granted
}
