package fr.lisiere.system

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Éteint l'écran, ce qu'Android ne permet qu'à un service d'accessibilité, et peut déplier les notifications. N'écoute et ne lit rien. */
class LockService : AccessibilityService() {
    override fun onServiceConnected() {
        instance = this
        _active.value = true
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        _active.value = false
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    companion object {
        private var instance: LockService? = null
        private val _active = MutableStateFlow(false)
        val active: StateFlow<Boolean> = _active.asStateFlow()

        fun openNotifications(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) == true

        fun lock() {
            instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        }
    }
}
