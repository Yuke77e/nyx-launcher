# Crédits et licences

Le code de ce dépôt est publié sous [GPL-3.0](LICENSE). Les éléments ci-dessous conservent leur licence d'origine.

## Éléments inclus

| Élément | Où | Origine | Licence |
| --- | --- | --- | --- |
| Codes défaut et explications en français | `nyx/assets/obd/dtc.txt` | [Caruspex](https://github.com/SenseiIssei/Caruspex) | MIT, `nyx/assets/obd/LICENSE-Caruspex.txt` |
| Positions des signaux CAN | `esp32/kombi.py`, fonction `table()` | [W203-canbus](https://github.com/rnd-ash/W203-canbus), Ashcon Mohseninia | MIT, `licenses/MIT-W203-canbus.txt` |
| Détection des véhicules et piétons | `nyx/assets/dash/yolox_nano.onnx` | [YOLOX](https://github.com/Megvii-BaseDetection/YOLOX), Megvii | Apache-2.0, `licenses/Apache-2.0.txt` |
| Image de la Terre | `nyx/assets/shaders/earth.map` | NASA Earth Observatory, Blue Marble | domaine public |
| Lumières des villes, même fichier | | [GeoNames](https://www.geonames.org) | CC BY 4.0, données transformées |
| Polices | `nyx/assets/fonts` | voir chaque `LICENSE-*.txt` à côté | SIL OFL 1.1 |

### Polices modifiées

Toutes les polices ont été réduites aux caractères utilisés et leur hauteur de ligne a été alignée sur celle d'Inter. La licence OFL impose de renommer une version modifiée lorsque le nom d'origine est réservé :

| Nom dans Nyx | Police d'origine | Licence |
| --- | --- | --- |
| Nyx Sans | IBM Plex Sans | `LICENSE-IBMPlex.txt` |
| Nyx Narrow | Saira Condensed | `LICENSE-SairaCondensed.txt` |
| Nyx Deco | Josefin Sans | `LICENSE-Josefin.txt` |
| Nyx Roman | Marcellus | `LICENSE-Marcellus.txt` |
| Nyx Tech | Share Tech | `LICENSE-ShareTech.txt` |
| Nyx Wide | Audiowide | `LICENSE-Audiowide.txt` |
| NyxMatrix, NyxPixel, NyxSegment | Oxanium, Pixelify Sans, Chakra Petch | `LICENSE-Oxanium.txt`, `LICENSE-PixelifySans.txt`, `LICENSE-ChakraPetch.txt` |

La voiture 3D, les fonds animés, les icônes et le logo ont été créés pour ce projet.

## Éléments téléchargés à la construction

- [ONNX Runtime](https://github.com/microsoft/onnxruntime) 1.19.2, Microsoft, MIT (`licenses/MIT-onnxruntime.txt`). Inclus dans l'APK.
- Ressources d'Android 14 (AOSP, Apache-2.0), publiées par Robolectric. Utilisées pour la compilation, absentes de l'APK.
- [NimBLE-Arduino](https://github.com/h2zero/NimBLE-Arduino) 2.5.0, Apache-2.0 (`licenses/Apache-2.0.txt`). Inclus dans le programme `radio` compilé.

## Projets utilisés ou étudiés

- [LIVI](https://github.com/f-io/LIVI) (GPL-3.0) assure la connexion CarPlay. Nyx et `zbt.py` communiquent avec lui par ses interfaces, sans reprendre son code.
- [MBUX-Port](https://github.com/rnd-ash/MBUX-Port), dont les tables et la description du dialogue avec le compteur ont servi de référence. Ce dépôt n'ayant pas de licence, le code de `esp32/radio` a été écrit séparément ; seuls les identifiants et l'enchaînement des messages en proviennent.
- [Open-Meteo](https://open-meteo.com) fournit les données météo.
- [Robolectric](https://robolectric.org), [Mesa](https://mesa3d.org) et [meshoptimizer](https://meshoptimizer.org) servent aux tests et au rendu sur PC.

## Marques

Mercedes-Benz, CarPlay, iPhone et les autres noms appartiennent à leurs propriétaires. Ils sont cités pour indiquer la compatibilité. Aucun logo de marque n'est inclus.

## Méthode de développement

Une grande partie du code et de la documentation a été écrite avec l'assistance de Claude (Anthropic). Les fonctions principales ont été testées sur la voiture ; certaines ne l'ont été que sur PC.
