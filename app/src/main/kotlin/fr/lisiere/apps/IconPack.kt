package fr.lisiere.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Xml
import androidx.core.content.res.ResourcesCompat
import org.xmlpull.v1.XmlPullParser

data class IconPackInfo(val packageName: String, val name: String)

/** Un pack d'icônes installé : pour chaque appli qu'il connaît, le nom de l'image à prendre dans ses ressources. */
class IconPack private constructor(val key: String, private val packageName: String, private val resources: Resources?, private val images: Map<String, String>) {

    /** L'icône du pack, ou `null` si l'appli n'y est pas : elle garde alors la sienne. */
    fun icon(component: String): Drawable? {
        val source = resources ?: return null
        val name = images[component] ?: return null
        val id = source.getIdentifier(name, "drawable", packageName)
        return if (id == 0) null else runCatching { ResourcesCompat.getDrawable(source, id, null) }.getOrNull()
    }

    companion object {
        /** Aucun pack : les icônes d'origine. */
        val None = IconPack("", "", null, emptyMap())

        // Les annonces que font les packs, héritées des launchers qui ont lancé le format.
        private val announcements = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.gau.go.launcherex.theme")

        fun installed(context: Context): List<IconPackInfo> {
            val packages = context.packageManager
            return announcements.flatMap { packages.queryIntentActivities(Intent(it), 0) }
                .distinctBy { it.activityInfo.packageName }
                .map { IconPackInfo(it.activityInfo.packageName, it.activityInfo.applicationInfo.loadLabel(packages).toString()) }
                .sortedBy { it.name.lowercase() }
        }

        /** Change quand le pack est mis à jour ; vide s'il n'est pas installé. */
        fun keyOf(context: Context, packageName: String?): String {
            if (packageName == null) return ""
            return runCatching { "$packageName:${context.packageManager.getPackageInfo(packageName, 0).lastUpdateTime}" }.getOrDefault("")
        }

        fun load(context: Context, packageName: String?): IconPack {
            val key = keyOf(context, packageName)
            if (packageName == null || key.isEmpty()) return None
            return try {
                val resources = context.packageManager.getResourcesForApplication(packageName)
                IconPack(key, packageName, resources, read(resources, packageName))
            } catch (_: PackageManager.NameNotFoundException) {
                None
            }
        }

        private fun read(resources: Resources, packageName: String): Map<String, String> = runCatching {
            val id = resources.getIdentifier("appfilter", "xml", packageName)
            if (id != 0) {
                resources.getXml(id).use(::parse)
            } else {
                resources.assets.open("appfilter.xml").use { file -> parse(Xml.newPullParser().apply { setInput(file, null) }) }
            }
        }.getOrDefault(emptyMap())

        private fun parse(xml: XmlPullParser): Map<String, String> = buildMap {
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType != XmlPullParser.START_TAG || xml.name != "item") continue
                val component = componentOf(xml.getAttributeValue(null, "component")) ?: continue
                val image = xml.getAttributeValue(null, "drawable") ?: continue
                putIfAbsent(component, image)
            }
        }

        /** « ComponentInfo{appli/écran} » donne « appli/écran », avec le nom complet de l'écran. */
        fun componentOf(text: String?): String? {
            val inside = text?.substringAfter('{', "")?.substringBefore('}').orEmpty()
            val app = inside.substringBefore('/', "")
            val screen = inside.substringAfter('/', "")
            if (app.isEmpty() || screen.isEmpty()) return null
            return "$app/${if (screen.startsWith('.')) app + screen else screen}"
        }
    }
}
