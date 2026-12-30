package fr.lisiere.apps

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.LocaleList
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Telephony
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toUri
import fr.lisiere.config.HomeShortcut
import fr.lisiere.config.QuickApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Les applis du téléphone, profil professionnel compris ; la liste suit les installations et les suppressions. */
class AppRepository(private val context: Context, scope: CoroutineScope) {
    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)

    @Volatile
    private var infos: Map<String, LauncherActivityInfo> = emptyMap()
    private val icons = LruCache<String, ImageBitmap>(300)
    private var language = context.resources.configuration.locales
    private val reloads = Channel<Unit>(Channel.CONFLATED)

    private val _apps = MutableStateFlow<List<AppEntry>?>(null)

    /** `null` tant que la première lecture n'est pas finie. */
    val apps: StateFlow<List<AppEntry>?> = _apps.asStateFlow()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = reload()
        override fun onPackageAdded(packageName: String, user: UserHandle) = reload()
        override fun onPackageChanged(packageName: String, user: UserHandle) = reload()
        override fun onPackagesAvailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) = reload()
        override fun onPackagesUnavailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) = reload()
    }

    init {
        launcherApps.registerCallback(callback, Handler(Looper.getMainLooper()))
        scope.launch(Dispatchers.IO) {
            for (request in reloads) load()
        }
        reload()
    }

    fun close() = launcherApps.unregisterCallback(callback)

    /** Les noms des applis suivent la langue, dont Android ne prévient pas autrement. */
    fun onLanguage(locales: LocaleList) {
        if (locales == language) return
        language = locales
        reload()
    }

    private fun reload() {
        reloads.trySend(Unit)
    }

    private fun load() {
        val found = launcherApps.profiles.flatMap { user ->
            val serial = users.getSerialNumberForUser(user)
            launcherApps.getActivityList(null, user).map { "${it.componentName.flattenToString()}@$serial" to it }
        }
        infos = found.toMap()
        _apps.value = found.map { (id, info) ->
            AppEntry(
                id = id,
                label = info.label.toString(),
                packageName = info.componentName.packageName,
                work = info.user != Process.myUserHandle(),
                updatedAt = runCatching { context.packageManager.getPackageInfo(info.componentName.packageName, 0).lastUpdateTime }.getOrDefault(0),
                system = info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM != 0,
            )
        }
    }

    /** Lance l'appli ; `false` si le système refuse (appli supprimée entre-temps, profil en pause…). */
    fun launch(id: String): Boolean = withInfo(id) { launcherApps.startMainActivity(it.componentName, it.user, null, null) }

    /** Les actions que l'appli propose, les siennes d'abord puis celles du moment ; vide si Lisière n'est pas l'écran d'accueil. */
    suspend fun shortcuts(id: String): List<AppShortcut> = withContext(Dispatchers.IO) {
        val info = infos[id] ?: return@withContext emptyList()
        val query = LauncherApps.ShortcutQuery()
            .setActivity(info.componentName)
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
        // Refusé aussi quand le profil professionnel est en pause.
        val found = runCatching { if (launcherApps.hasShortcutHostPermission()) launcherApps.getShortcuts(query, info.user) else null }.getOrNull().orEmpty()
        found.filter { it.isEnabled }.sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank })).take(MAX_SHORTCUTS).map { shortcut ->
            val icon = runCatching { launcherApps.getShortcutIconDrawable(shortcut, 0) }.getOrNull()
            AppShortcut(shortcut.id, (shortcut.shortLabel ?: shortcut.longLabel ?: "").toString(), icon?.toBitmap(ICON_SIZE, ICON_SIZE)?.asImageBitmap())
        }
    }

    suspend fun shortcutIcon(id: String, shortcut: String): ImageBitmap? = icons["$id#$shortcut"] ?: withContext(Dispatchers.IO) {
        val info = infos[id] ?: return@withContext null
        val query = LauncherApps.ShortcutQuery()
            .setPackage(info.componentName.packageName)
            .setShortcutIds(listOf(shortcut))
            .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
        runCatching { launcherApps.getShortcuts(query, info.user)?.firstOrNull()?.let { launcherApps.getShortcutIconDrawable(it, 0) } }.getOrNull()
            ?.toBitmap(ICON_SIZE, ICON_SIZE)?.asImageBitmap()?.also { icons.put("$id#$shortcut", it) }
    }

    /** Les actions de toutes les applis, pour la recherche. */
    suspend fun allShortcuts(): List<HomeShortcut> = withContext(Dispatchers.IO) {
        if (runCatching { launcherApps.hasShortcutHostPermission() }.getOrDefault(false).not()) return@withContext emptyList()
        val query = LauncherApps.ShortcutQuery().setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
        launcherApps.profiles.flatMap { user ->
            val serial = users.getSerialNumberForUser(user)
            runCatching { launcherApps.getShortcuts(query, user) }.getOrNull().orEmpty().filter { it.isEnabled }.mapNotNull { shortcut ->
                val app = "${shortcut.activity?.flattenToString()}@$serial"
                val label = (shortcut.shortLabel ?: shortcut.longLabel ?: return@mapNotNull null).toString()
                if (app in infos) HomeShortcut("shortcut:$app#${shortcut.id}", app, shortcut.id, label) else null
            }
        }
    }

    /** Demande à Android de garder ces raccourcis de l'appli, même quand elle ne les propose plus. */
    fun keepShortcuts(id: String, shortcuts: List<String>): Boolean = withInfo(id) { launcherApps.pinShortcuts(it.componentName.packageName, shortcuts, it.user) }

    fun launchShortcut(id: String, shortcut: String): Boolean = withInfo(id) { launcherApps.startShortcut(it.componentName.packageName, shortcut, null, null, it.user) }

    /** Ouvre l'itinéraire vers [address] ; `false` si l'appli ne sait pas le faire. */
    fun navigate(id: String, address: String): Boolean = withInfo(id) {
        // Un lien ne s'adresse qu'aux applis du profil personnel.
        check(it.user == Process.myUserHandle())
        val packageName = it.componentName.packageName
        context.startActivity(Intent(Intent.ACTION_VIEW, directionsTo(address, packageName)).setPackage(packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun directionsTo(address: String, packageName: String): Uri {
        val place = Uri.encode(address)
        return when (packageName) {
            "com.google.android.apps.maps" -> "https://www.google.com/maps/dir/?api=1&destination=$place"
            "com.waze" -> "https://waze.com/ul?q=$place&navigate=yes"
            else -> "geo:0,0?q=$place"
        }.toUri()
    }

    fun showInfo(id: String): Boolean = withInfo(id) { launcherApps.startAppDetailsActivity(it.componentName, it.user, null, null) }

    fun uninstall(id: String): Boolean = withInfo(id) {
        context.startActivity(
            Intent(Intent.ACTION_DELETE, Uri.fromParts("package", it.componentName.packageName, null))
                .putExtra(Intent.EXTRA_USER, it.user)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private fun withInfo(id: String, action: (LauncherActivityInfo) -> Unit): Boolean {
        val info = infos[id] ?: return false
        return runCatching { action(info) }.isSuccess
    }

    /** Les applis par défaut du téléphone (appels, messages, web, photo), pour un premier accueil utile. */
    fun suggestedFavorites(entries: List<AppEntry>): List<String> {
        fun handler(intent: Intent) = context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName
        return listOf(
            handler(Intent(Intent.ACTION_DIAL)),
            Telephony.Sms.getDefaultSmsPackage(context),
            handler(Intent(Intent.ACTION_VIEW, "https://example.org".toUri()).addCategory(Intent.CATEGORY_BROWSABLE)),
            handler(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
        ).mapNotNull { name -> entries.firstOrNull { it.packageName == name && !it.work }?.id }.distinct()
    }

    /** L'appli que le téléphone ouvre d'office pour cet usage ; `null` s'il demanderait laquelle choisir. */
    fun defaultFor(use: QuickApp, entries: List<AppEntry>): String? {
        val name = context.packageManager.resolveActivity(intentOf(use), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        return entries.firstOrNull { it.packageName == name && !it.work }?.id
    }

    /** Les applis qui conviennent à cet usage. */
    fun candidatesFor(use: QuickApp, entries: List<AppEntry>): List<String> {
        val names = context.packageManager.queryIntentActivities(intentOf(use), PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo.packageName }.toSet()

        // Peu d'applis météo s'annoncent comme telles : leur nom les trahit.
        fun named(app: AppEntry) = use == QuickApp.WEATHER && listOf("weather", "meteo").any { it in app.packageName || it in Catalog.simplify(app.label) }
        return entries.filter { it.packageName in names || named(it) }.map { it.id }
    }

    private fun intentOf(use: QuickApp) = when (use) {
        QuickApp.CLOCK -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
        QuickApp.CALENDAR -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR)
        QuickApp.WEATHER -> Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.APP_WEATHER")
        QuickApp.NAVIGATION -> Intent(Intent.ACTION_VIEW, "geo:0,0".toUri())
    }

    private val _pack = MutableStateFlow<IconPack?>(null)

    /** Le pack d'icônes choisi ; `null` tant qu'on ne sait pas encore lequel, pour ne pas montrer les mauvaises. */
    val pack: StateFlow<IconPack?> = _pack.asStateFlow()

    /** Relit le pack s'il a changé ; à appeler aussi quand la liste des applis bouge, car lui aussi s'installe. */
    suspend fun usePack(packageName: String?) = withContext(Dispatchers.IO) {
        if (_pack.value?.key != IconPack.keyOf(context, packageName)) _pack.value = IconPack.load(context, packageName)
    }

    fun cachedIcon(app: AppEntry, mono: Boolean): ImageBitmap? = icons[iconKey(app, mono)]

    suspend fun icon(app: AppEntry, mono: Boolean): ImageBitmap? = cachedIcon(app, mono) ?: withContext(Dispatchers.IO) {
        val info = infos[app.id] ?: return@withContext null
        val key = iconKey(app, mono)
        val drawable = runCatching { if (mono) info.getIcon(0) else info.getBadgedIcon(0) }.getOrNull() ?: return@withContext null
        val themed = if (mono) null else _pack.value?.icon("${info.componentName.packageName}/${info.componentName.className}")
        if (themed != null) return@withContext themed.toBitmap(ICON_SIZE, ICON_SIZE).asImageBitmap().also { icons.put(key, it) }
        val bitmap = if (mono) monochrome(drawable) else drawable.toBitmap(ICON_SIZE, ICON_SIZE)
        bitmap.asImageBitmap().also { icons.put(key, it) }
    }

    private fun iconKey(app: AppEntry, mono: Boolean) = "${app.id}|${app.updatedAt}|$mono|${_pack.value?.key}"

    /** La version à une couleur fournie par l'appli ; à défaut, son icône en gris. */
    private fun monochrome(icon: Drawable): Bitmap {
        val layer = if (Build.VERSION.SDK_INT >= 33) (icon as? AdaptiveIconDrawable)?.monochrome else null
        if (layer == null) {
            val grey = icon.mutate()
            grey.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            return grey.toBitmap(ICON_SIZE, ICON_SIZE)
        }
        val bitmap = createBitmap(ICON_SIZE, ICON_SIZE)
        // Un calque d'icône adaptative dépasse d'un quart de chaque côté de la partie visible.
        val margin = ICON_SIZE / 4
        layer.mutate().apply {
            setTint(android.graphics.Color.WHITE)
            setBounds(-margin, -margin, ICON_SIZE + margin, ICON_SIZE + margin)
        }.draw(android.graphics.Canvas(bitmap))
        return bitmap
    }

    private companion object {
        const val ICON_SIZE = 144
        const val MAX_SHORTCUTS = 4
    }
}
