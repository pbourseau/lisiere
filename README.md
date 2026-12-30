# Lisière

[Français](README.fr.md)

A minimalist, free and ad-free Android launcher: a clock, your favorite apps and an alphabet to run your
thumb along. The name is French for the edge of a forest.

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="24%" alt="Home">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="24%" alt="Alphabet">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="24%" alt="App menu">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="24%" alt="Appearance">
</p>

## Install

Download the APK from the [latest release](https://github.com/pbourseau/lisiere/releases/latest). For updates,
[Obtainium](https://obtainium.imranr.dev/) can follow this repository. Requires Android 10.

## What it does

- **Side alphabet**: slide along the edge, the apps for each letter show up live.
- **Search**: swipe up. From two letters on, the app opens if it is the only match. It also finds your
  contacts, does sums and offers the web.
- **Favorites and folders** on home: hold, then drag to reorder them.
- **Gestures**: swipe down for notifications, sideways for an app of your choice.
- **Long-press an app** for its shortcuts, then to rename it, hide it, file it, or ask for confirmation
  before opening it.
- **Messages**: the latest one shows under its app, and you can reply without opening it.
- **Events, music, weather and today's forecast** under the clock, each one optional.
- **Quick access**: tap the time, the date or the weather to open the matching app; long-press to pick another.
- **Go** suggests directions to events with an address in the next four hours, and to home or work.
- **Widgets** stacked under the clock: swipe sideways to switch, long-press to edit.
- **Screen time** over the last seven days, app by app.
- **Time limits** per day, for an app or a whole folder, or per opening. Lisière warns you a minute before the
  end, then asks again or goes back to home, wherever the app was opened from.
- **Confirmation** before opening the apps you choose, all the time or only at certain hours.
- **Favorites by time of day**: another set for the evening or for work.
- **Focus**: for a while, home shows only the apps you keep, and the others ask for confirmation.
- **Quick notes** under the clock, **timers** and **app actions** from the search.
- **Light, dark or wallpaper-colored** panels and settings.
- **Hidden apps** behind your fingerprint, and a weekly **automatic backup**, both optional.
- **App shortcuts** among the favorites, and the **next alarm** under the clock.
- **Backup** of the settings to a file, except widgets.
- **Appearance**: color, subtle or no icons, icon packs, font, text size, background, side of the alphabet.
- **Double-tap** the background to turn off the screen, search or open an app.

Long-press the background for settings, or tap “Lisière” in the list.

## Privacy

No account, no statistics, no server of ours. Every access is optional:

- **Internet**: only for the weather, off by default. The app sends [Open-Meteo](https://open-meteo.com/) the
  coordinates of the chosen city, or your approximate location, rounded to the kilometer.
- **Contacts**: searched on the phone, if you turn it on.
- **Web search**: handed to the phone's search app when you tap the row, never before.
- **Notifications**: read in memory to show messages and music, never stored or sent.
- **Calendar**: read on the phone, for today's and tomorrow's events.
- **Addresses**: kept on the phone and in your backups, passed only to your navigation app when you choose to go.
- **Screen time**: worked out on the phone from Android's own log, never stored.
- **Accessibility**: turns off the screen, and opens notifications if Android refuses the usual way. If
  you set a time limit, and only then, it is also told which app is on screen; nothing is stored. It
  reads nothing of what is displayed.

## Build

You need the Android 37 SDK and a JDK 17 or 21. GraalVM won't do: its `jlink` breaks the build.

```sh
./gradlew :app:testDebugUnitTest   # tests
./gradlew :app:assembleRelease     # APK in app/build/outputs/apk/release/
adb install -r app/build/outputs/apk/release/app-release.apk
```

The APK is signed with the key described in `~/.lisiere/signature.properties` (`storeFile`, `keyAlias`,
`password`), or else with the machine's debug key. Code comments are in French.

## License

[GPL-3.0](LICENSE). Menu icons are [Material Icons](https://github.com/google/material-design-icons)
(Apache 2.0). The Figtree, Fraunces and Space Mono fonts are under the
[SIL Open Font License](licenses/). Weather data by [Open-Meteo.com](https://open-meteo.com/) (CC BY 4.0).
