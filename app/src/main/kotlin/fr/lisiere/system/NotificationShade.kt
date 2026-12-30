package fr.lisiere.system

import android.annotation.SuppressLint
import android.content.Context

/** Déplie le volet des notifications ; `false` si Android le refuse. */
@SuppressLint("WrongConstant", "PrivateApi")
fun openNotificationShade(context: Context): Boolean {
    // Aucune méthode publique pour cela : tous les launchers passent par celle-ci.
    val opened = runCatching { Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(context.getSystemService("statusbar")) }.isSuccess
    return opened || LockService.openNotifications()
}
