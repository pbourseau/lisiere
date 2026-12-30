# Lisière

Un launcher Android minimaliste, libre et sans publicité : une horloge, tes applis favorites et un
alphabet à parcourir du pouce.

## Ce qu'il fait

- **Alphabet latéral** : glisse le long du bord, les applis de chaque lettre s'affichent en direct.
- **Recherche** : balaie vers le haut. Dès deux lettres, l'appli se lance si elle est la seule possible.
- **Favoris et dossiers** sur l'accueil, dans l'ordre de ton choix.
- **Appui long sur une appli** : ses actions directes (« Nouveau message »…), puis de quoi la renommer,
  la masquer, la ranger, ou demander confirmation avant de l'ouvrir.
- **Messages** : le dernier reçu s'affiche sous l'appli, et tu peux y répondre sans l'ouvrir.
- **Agenda, musique et météo** sous l'horloge, chacun activable séparément.
- **Raccourcis** : touche l'heure, la date, la météo ou « Départ » pour ouvrir l'horloge, l'agenda, la
  météo ou la navigation ; appui long pour choisir une autre appli.
- **Départ** propose l'itinéraire vers tes rendez-vous des quatre prochaines heures qui ont une adresse,
  et vers la maison ou le travail si tu les as renseignés.
- **Widgets** empilés sous l'horloge : glisse de côté pour passer de l'un à l'autre, appui long pour les
  modifier.
- **Temps d'écran** du jour, appli par appli, et une limite au-delà de laquelle Lisière demande
  confirmation. Elle ne joue que pour les applis ouvertes depuis l'accueil.
- **Sauvegarde** des réglages dans un fichier, widgets exceptés.
- **Personnalisation** : icônes en couleur, discrètes ou absentes, packs d'icônes, police, taille du texte, fond,
  côté de l'alphabet, barre d'état.
- **Double tap** sur le fond pour éteindre l'écran (facultatif).

Les réglages s'ouvrent par un appui long sur le fond, ou en touchant « Lisière » dans la liste.

## Vie privée

Aucun compte, aucune statistique, aucun serveur à nous. Chaque accès est facultatif :

- **Internet** : seulement pour la météo, désactivée au départ. L'appli contacte
  [Open-Meteo](https://open-meteo.com/) avec les coordonnées de la ville choisie, ou ta position
  approximative, arrondies au kilomètre.
- **Notifications** : lues en mémoire pour montrer les messages et la musique, jamais enregistrées ni
  envoyées.
- **Agenda** : lu sur le téléphone, pour les rendez-vous d'aujourd'hui et de demain.
- **Adresses** : gardées sur le téléphone et dans tes sauvegardes, transmises seulement à ton appli de
  navigation quand tu choisis d'y aller.
- **Temps d'écran** : calculé sur le téléphone à partir du journal d'Android, jamais enregistré.
- **Accessibilité** : ne sert qu'à éteindre l'écran. Le service n'écoute aucun événement et ne lit pas
  ce qui est affiché.

## Compiler

Il faut le SDK Android 37 et un JDK 17 ou 21. GraalVM ne convient pas : son `jlink` fait échouer la
compilation.

```sh
./gradlew :app:testDebugUnitTest   # tests
./gradlew :app:assembleRelease     # APK dans app/build/outputs/apk/release/
adb install -r app/build/outputs/apk/release/app-release.apk
```

Fonctionne à partir d'Android 10.

L'APK est signé avec la clé décrite dans `~/.lisiere/signature.properties` (`storeFile`, `keyAlias`,
`password`), ou à défaut avec la clé de debug de la machine.

## Publier une version

Changer `versionCode` et `versionName`, puis pousser un tag `v<versionName>` : GitHub compile, signe
l'APK et le joint à la [publication](https://github.com/pbourseau/lisiere/releases).

## Licence

[GPL-3.0](LICENSE). Les icônes des menus sont des
[Material Icons](https://github.com/google/material-design-icons) (Apache 2.0). Les polices Figtree, Fraunces et Space Mono sont sous
[SIL Open Font License](licenses/). Les données météo viennent
d'[Open-Meteo.com](https://open-meteo.com/) (CC BY 4.0).
