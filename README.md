# Nyx

Écran d'accueil pour autoradio Android, relié au réseau CAN de la voiture.

![Écran d'accueil de Nyx : voiture en 3D, météo, heure, vitesse, régime, dernier trajet et musique](docs/images/accueil.jpg)

Le dépôt contient le launcher Android, le programme d'un ESP32 qui lit le CAN confort, et un pont qui permet à [LIVI](https://github.com/f-io/LIVI) d'utiliser CarPlay sans fil sur certains postes. L'ensemble a été développé et testé sur une Mercedes W203 équipée d'un poste Android 13 de type QF001 / K706. Le launcher s'utilise seul sur d'autres postes ; les fonctions liées à la voiture demandent une adaptation.

> [!WARNING]
> Lire [docs/securite.md](docs/securite.md) avant toute intervention sur la voiture. Certaines fonctions exigent un accès root et peuvent bloquer le poste. Le programme `esp32/radio` émet sur le réseau de la voiture, et un câblage incorrect du CAN peut provoquer des messages de défaut, y compris pour l'airbag. L'aide à la conduite n'est pas un dispositif de sécurité. Le projet est fourni sans garantie.

## Fonctions

- Accueil composé de tuiles déplaçables, 39 thèmes en version sombre et claire.
- Voiture en 3D qui reproduit l'état réel : portes, feux, clignotants, essuie-glaces, volant, radars de stationnement.
- Musique, guidage et appels de CarPlay affichés dans Nyx, par l'intermédiaire de LIVI.
- Dashcam Wi-Fi en direct, caméra de recul avec lignes de guidage qui suivent le volant, détection des véhicules et des piétons.
- Diagnostic moteur par OBD : codes défaut expliqués, valeurs en direct, vue des organes concernés.
- Météo, carnet de pleins, journal des trajets et estimation de la consommation.
- Alertes de la voiture : ampoules, niveaux, plaquettes, vitres ouvertes, frein à main ou clignotant oublié, moteur froid.
- Lancement des scripts de CarPlay au démarrage du poste et relance de LIVI lorsque la puce Apple n'est pas détectée.
- Titre, guidage ou valeurs de la voiture affichés au compteur de la W203.
- Appels et messages de l'iPhone affichés au compteur, lus en Bluetooth par l'ESP32 (désactivé par défaut).
- Boutons du volant associés à une action de Nyx, de la dashcam ou de CarPlay.

### Thèmes

![Douze des trente-neuf thèmes](docs/images/themes.jpg)

### Voiture en 3D

![La voiture feux allumés, de l'arrière, ouvrants ouverts, et avec frein et clignotant](docs/images/voiture.jpg)

Le modèle livré est un break sans marque, généré par un script. La préparation d'un autre modèle est décrite dans [docs/modele-3d.md](docs/modele-3d.md).

### Diagnostic

![Vue aux rayons X : les organes associés aux codes défaut sont colorés selon leur gravité](docs/images/rayons-x.jpg)

### Lecture du CAN

![Page d'apprentissage des commandes et page des valeurs en direct](docs/images/can.jpg)

### Météo

![Page météo des thèmes Papier et Nyx](docs/images/meteo.jpg)

Ces images sont produites sur PC par les tests, avec des valeurs fictives.

## Architecture

```mermaid
flowchart LR
    CAN[CAN confort] --> ESP[ESP32-S3]
    ESP -- USB --> KOMBI[kombi.py]
    KOMBI -- "port 3160" --> NYX[Nyx]
    KOMBI -. "texte au compteur" .-> ESP
    TEL[iPhone] -- Bluetooth --> GOC[gocsdk]
    GOC -- "port 3152" --> ZBT[zbt.py]
    ZBT --> LIVI[LIVI]
    TEL -- Wi-Fi --> LIVI
    TEL -. "notifications (BLE)" .-> ESP
    LIVI -- "port 6443" --> NYX
    OBD[Boîtier OBD] -- Bluetooth --> NYX
    CAM[Dashcam] -- Wi-Fi --> NYX
```

| Dossier | Contenu |
| --- | --- |
| `nyx/` | launcher Android, outils de construction et tests |
| `esp32/` | programmes de l'ESP32 et `kombi.py`, qui décode le CAN sur le poste |
| `carplay/` | pont entre LIVI et les modules Bluetooth Goodocom |
| `docs/` | guides |

## Installation

L'application et les programmes de l'ESP32 compilés sont disponibles dans la page [Releases](https://github.com/Yuke77e/nyx-launcher/releases). L'APK s'installe avec `adb install -r` ou depuis une clé USB.

Pour construire l'application, sur un PC Linux disposant du SDK Android :

```sh
cd nyx && ./build.sh
adb install -r out/nyx.apk
```

Les dépendances et les autorisations sont détaillées dans [docs/installer.md](docs/installer.md). Les fonctions peuvent être essayées sans voiture depuis Réglages > Voiture > Banc d'essai.

## Documentation

| Guide | Sujet |
| --- | --- |
| [installer.md](docs/installer.md) | construction, installation, fonctions avec root |
| [adapter.md](docs/adapter.md) | adaptation de chaque fonction à une autre voiture ou un autre poste |
| [can.md](docs/can.md) | câblage, lecture et décodage du CAN, affichage au compteur |
| [modele-3d.md](docs/modele-3d.md) | format, préparation et rendu de la voiture en 3D |
| [carplay.md](docs/carplay.md) | CarPlay sans fil avec LIVI sur un module Goodocom |
| [securite.md](docs/securite.md) | risques, limites et données personnelles |

## Éléments non fournis

- Modèle 3D d'une voiture existante : les licences des modèles du commerce en interdisent la redistribution.
- Applications et images du fabricant du poste, logos de marques. Le script qui modifie l'application de volume à partir d'une copie extraite du poste est fourni.
- ONNX Runtime et les ressources d'Android 14, téléchargés depuis Maven Central par `nyx/tools/fetch.sh`.
- Clé de signature, créée par `build.sh` à la première construction.

## English summary

Nyx is an Android launcher for car head units, with the ESP32 firmware and scripts that connect it to the car's CAN bus. It provides a live 3D car, 39 themes, CarPlay integration through [LIVI](https://github.com/f-io/LIVI), dashcam and reversing camera views, OBD diagnostics steering wheel button actions, and instrument cluster text including iPhone call and message notifications. It was developed on a Mercedes W203 with a QF001/K706 head unit; `docs/adapter.md` lists what to change for other hardware. The interface and documentation are in French; most code comments are in English. Some features require root, and the ESP32 firmware transmits on the vehicle network: read `docs/securite.md` first. No warranty.

## Licence

Le code est publié sous [GPL-3.0](LICENSE). Les polices, le modèle de détection et les données de codes défaut conservent leur propre licence, indiquée dans [CREDITS.md](CREDITS.md).

Projet indépendant, sans lien avec Mercedes-Benz, Apple ou les fabricants de postes. Les marques sont citées uniquement pour indiquer la compatibilité.
