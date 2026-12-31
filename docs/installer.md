# Installation

## 1. Construire l'application

Cette étape est inutile avec l'APK fourni dans la page [Releases](https://github.com/Yuke77e/nyx-launcher/releases). Une version construite localement est signée avec une autre clé : pour passer de l'une à l'autre, il faut désinstaller la première.

La construction n'utilise pas Gradle : `build.sh` appelle directement les outils du SDK. Sur Debian ou Ubuntu :

```sh
sudo apt install android-sdk android-sdk-platform-23 aapt apksigner dalvik-exchange zipalign openjdk-21-jdk zip curl
cd nyx && ./build.sh
```

L'application est produite dans `nyx/out/nyx.apk`.

Avec un SDK installé ailleurs, deux variables indiquent les chemins :

- `ANDROID_BT` : dossier contenant `aapt2`, `dx`, `zipalign` et `apksigner` ;
- `ANDROID_JAR` : fichier `android.jar` de la plateforme 23.

`dx` a été retiré des build-tools récents ; la version 30.0.3 ou une version antérieure convient.

La première construction télécharge ONNX Runtime et les ressources d'Android 14, puis crée la clé de signature `nyx.keystore`. Cette clé doit être conservée, car Android refuse de mettre à jour une application signée avec une autre. Son mot de passe se définit avec `NYX_KEYSTORE_PASS`. Elle est exclue du dépôt par `.gitignore` et ne doit pas être publiée.

## 2. Installer sur le poste

Android 8 ou plus récent et un écran en paysage sont nécessaires. L'interface est conçue pour une définition de 1280 x 720.

```sh
adb install -r nyx/out/nyx.apk
```

Sans adb, l'APK peut être installé depuis une clé USB. Nyx se choisit ensuite comme écran d'accueil dans les réglages d'Android. Les autorisations suivantes sont facultatives et accessibles depuis les réglages de Nyx :

| Fonction | Autorisation |
| --- | --- |
| Affichage et commande de la musique | accès aux notifications |
| Alertes, volume et portes au-dessus des autres applications | superposition |
| Météo, vitesse GPS, Wi-Fi de la dashcam | position |
| Boîtier OBD | Bluetooth, après association dans Android |
| Portes lues par le boîtier CAN du poste (postes « QF ») | `adb shell pm grant dev.noir.launcher android.permission.WRITE_SECURE_SETTINGS` |

Ces fonctions ne nécessitent pas de root.

## 3. Fonctions avec root

Les fonctions ci-dessous sont indépendantes les unes des autres. Sur le poste de test, l'accès root est disponible par l'adb interne ; la méthode varie selon les postes.

### Accueil permanent, logo et animation de démarrage

Exécuter `sh leger.sh`. Nyx dépose ce script dans `Android/data/dev.noir.launcher/files`. Le poste de test rétablit son propre launcher à chaque démarrage ; le script remet Nyx en place.

### Barre de volume

Cette fonction concerne uniquement les postes « QF ». La barre du poste est rendue invisible par une copie modifiée de son application, à fabriquer à partir de l'original :

```sh
adb pull /system/priv-app/QF_Framework/QF_Framework.apk
cd nyx/tools/popups
aapt2 compile --dir res -o res.zip && aapt2 link -o res.apk -I ../framework-34.apk --manifest AndroidManifest.xml res.zip
python3 -I clear.py ../../../QF_Framework.apk res.apk volume-brut.apk && zipalign -f 4 volume-brut.apk ../../assets/popups/volume.apk
md5sum ../../../QF_Framework.apk        # valeur de FW_MD5 dans assets/popups/noir-theme.sh
```

Après reconstruction de Nyx, l'activation se fait dans Réglages > Volume et portes. La copie est montée au-dessus de l'original, sans écriture dans `/system`, et disparaît au redémarrage. Ce fichier appartient au fabricant du poste et ne doit pas être redistribué.

### CarPlay et CAN

Voir [carplay.md](carplay.md) et [can.md](can.md).

## 4. Vérifier

```sh
nyx/tests/run.sh unit                      # tests unitaires, quelques secondes
nyx/tests/run.sh ecrans CanTest,DiagTest   # écrans sur PC (Maven, Robolectric), images dans tests/target/shots
python3 esp32/tests/apprentissage_test.py  # kombi.py avec une voiture simulée
python3 esp32/tests/page_nav_test.py  # page NAV du compteur
python3 carplay/tests/puce_test.py  # relance de LIVI
python3 esp32/tests/telephone_test.py  # appels et messages, avec un ESP32 simulé
```

`python3 esp32/tests/fausse_voiture.py` exécute `kombi.py` avec une voiture simulée et permet d'essayer les pages sans matériel.

## Dépannage

| Problème | Solution |
| --- | --- |
| L'écran d'accueil n'apparaît plus | `sh leger.sh secours`, ou `adb shell am start -n com.android.launcher.undercurrent/com.android.launcher3.Launcher` sur le poste de test |
| Affichage lent | Réglages > Voiture > « 3D : fond » sur Plein, puis Apparence > Fluidité du fond |
| Désinstallation | `adb uninstall dev.noir.launcher` ; les fichiers créés par les scripts root dans `/data/local/tmp` sont à supprimer séparément |
