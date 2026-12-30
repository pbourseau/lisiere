# Lisière

[English](README.md)

Un launcher Android minimaliste, libre et sans publicité : une horloge, tes applis favorites et un
alphabet à parcourir du pouce.

<p>
  <img src="fastlane/metadata/android/fr-FR/images/phoneScreenshots/1.png" width="24%" alt="Accueil">
  <img src="fastlane/metadata/android/fr-FR/images/phoneScreenshots/2.png" width="24%" alt="Alphabet">
  <img src="fastlane/metadata/android/fr-FR/images/phoneScreenshots/3.png" width="24%" alt="Menu d’une appli">
  <img src="fastlane/metadata/android/fr-FR/images/phoneScreenshots/4.png" width="24%" alt="Apparence">
</p>

## Installer

Télécharge l'APK de la [dernière version](https://github.com/pbourseau/lisiere/releases/latest). Pour les mises
à jour, [Obtainium](https://obtainium.imranr.dev/) peut suivre ce dépôt. Android 10 au minimum.

## Ce qu'il fait

- **Alphabet latéral** : glisse le long du bord, les applis de chaque lettre s'affichent en direct.
- **Recherche** : balaie vers le haut. Dès deux lettres, l'appli se lance si elle est la seule possible. Elle
  trouve aussi tes contacts, fait les calculs et propose le web.
- **Favoris et dossiers** sur l'accueil : garde le doigt appuyé puis glisse pour les réordonner.
- **Gestes** : balaie vers le bas pour les notifications, de côté pour l'appli de ton choix.
- **Appui long sur une appli** : ses actions directes (« Nouveau message »…), puis de quoi la renommer,
  la masquer, la ranger, ou demander confirmation avant de l'ouvrir.
- **Messages** : le dernier reçu s'affiche sous l'appli, et tu peux y répondre sans l'ouvrir.
- **Agenda, musique, météo et prévisions du jour** sous l'horloge, chacun activable séparément.
- **Raccourcis** : touche l'heure, la date, la météo ou « Départ » pour ouvrir l'horloge, l'agenda, la
  météo ou la navigation ; appui long pour choisir une autre appli.
- **Départ** propose l'itinéraire vers tes rendez-vous des quatre prochaines heures qui ont une adresse,
  et vers la maison ou le travail si tu les as renseignés.
- **Widgets** empilés sous l'horloge : glisse de côté pour passer de l'un à l'autre, appui long pour les
  modifier.
- **Temps d'écran** des sept derniers jours, appli par appli.
- **Limites de temps** par jour, pour une appli ou tout un dossier, ou par ouverture. Lisière prévient une
  minute avant la fin, puis redemande confirmation ou revient à l'accueil, d'où que l'appli soit ouverte.
- **Confirmation** avant d'ouvrir les applis de ton choix, toujours ou à certaines heures.
- **Favoris selon l'heure** : d'autres favoris pour le soir ou le travail.
- **Concentration** : pendant un moment, l'accueil ne montre que les applis gardées et les autres demandent
  confirmation.
- **Notes rapides** sous l'horloge, **minuteurs** et **actions des applis** depuis la recherche.
- Panneaux et réglages **clairs, sombres ou aux couleurs du fond d'écran**.
- **Applis masquées** derrière ton empreinte et **sauvegarde automatique** chaque semaine, si tu le veux.
- **Raccourcis d'applis** parmi les favoris, et **prochain réveil** sous l'horloge.
- **Sauvegarde** des réglages dans un fichier, widgets exceptés.
- **Personnalisation** : icônes en couleur, discrètes ou absentes, packs d'icônes, police, taille du texte, fond,
  côté de l'alphabet, barre d'état.
- **Double tap** sur le fond pour éteindre l'écran, chercher ou ouvrir une appli.

Les réglages s'ouvrent par un appui long sur le fond, ou en touchant « Lisière » dans la liste.

## Vie privée

Aucun compte, aucune statistique, aucun serveur à nous. Chaque accès est facultatif :

- **Internet** : seulement pour la météo, désactivée au départ. L'appli contacte
  [Open-Meteo](https://open-meteo.com/) avec les coordonnées de la ville choisie, ou ta position
  approximative, arrondies au kilomètre.
- **Contacts** : cherchés sur le téléphone, si tu l'actives.
- **Recherche web** : confiée à l'appli de recherche du téléphone quand tu touches la ligne, jamais avant.
- **Notifications** : lues en mémoire pour montrer les messages et la musique, jamais enregistrées ni
  envoyées.
- **Agenda** : lu sur le téléphone, pour les rendez-vous d'aujourd'hui et de demain.
- **Adresses** : gardées sur le téléphone et dans tes sauvegardes, transmises seulement à ton appli de
  navigation quand tu choisis d'y aller.
- **Temps d'écran** : calculé sur le téléphone à partir du journal d'Android, jamais enregistré.
- **Accessibilité** : éteint l'écran, et déplie les notifications si Android refuse la voie habituelle. Si
  tu fixes une limite de temps, et seulement dans ce cas, il sait aussi quelle appli est à l'écran ; rien
  n'est enregistré. Il ne lit pas ce qui est affiché.

## Compiler

Il faut le SDK Android 37 et un JDK 17 ou 21. GraalVM ne convient pas : son `jlink` fait échouer la
compilation.

```sh
./gradlew :app:testDebugUnitTest   # tests
./gradlew :app:assembleRelease     # APK dans app/build/outputs/apk/release/
adb install -r app/build/outputs/apk/release/app-release.apk
```

L'APK est signé avec la clé décrite dans `~/.lisiere/signature.properties` (`storeFile`, `keyAlias`,
`password`), ou à défaut avec la clé de debug de la machine.

## Publier une version

Changer `versionCode` et `versionName`, décrire les nouveautés dans
`fastlane/metadata/android/*/changelogs/<versionCode>.txt`, puis pousser un tag `v<versionName>` : GitHub compile, signe
l'APK et le joint à la [publication](https://github.com/pbourseau/lisiere/releases).

## Licence

[GPL-3.0](LICENSE). Les icônes des menus sont des
[Material Icons](https://github.com/google/material-design-icons) (Apache 2.0). Les polices Figtree, Fraunces et Space Mono sont sous
[SIL Open Font License](licenses/). Les données météo viennent
d'[Open-Meteo.com](https://open-meteo.com/) (CC BY 4.0).
