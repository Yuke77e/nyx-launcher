# Adaptation à une autre voiture ou un autre poste

L'adaptation se fait de préférence dans cet ordre : réglages à l'écran, apprentissage du CAN, puis modification du code. Une fonction dont la source de données est absente reste inactive sans affecter les autres, ce qui permet de procéder par étapes.

Les fichiers Java se trouvent dans `nyx/src/dev/noir/launcher/`. Le paquet `dev.noir.launcher` conserve l'ancien nom du projet. Pour publier une version dérivée, il convient de le remplacer dans le manifeste, les sources, les scripts et `test_config.properties`.

## Sources de données

Nyx utilise la source la plus précise parmi celles disponibles :

| Source | Données | Matériel |
| --- | --- | --- |
| CAN confort, par l'ESP32 | la plupart des fonctions | ESP32-S3, module CAN, root |
| Boîtier CAN du poste | portes, et d'autres données selon le modèle | fourni avec les postes « QF » |
| OBD Bluetooth | vitesse, régime, eau, défauts moteur | ELM327 |
| GPS du poste | vitesse | aucun |

### Protocole texte

`kombi.py` transmet les données à Nyx sous forme de lignes de texte sur `127.0.0.1:3160`. Un autre programme peut le remplacer en ouvrant un serveur TCP sur ce port et en envoyant les mêmes lignes.

| Ligne | Signification |
| --- | --- |
| `L:hb=1,lb=1,pk=1,ff=0,rf=0,br=0,tl=0,tr=0` | pleins phares, croisement, veilleuses, antibrouillards avant et arrière, frein, clignotants ; à répéter chaque seconde |
| `M:v=52,rpm=1800,eau=84,volt=14.2,g=3,hand=0,range=520` | vitesse, régime, eau, batterie, levier (0 P, 1 R, 2 N, 3 D), frein à main, autonomie |
| `F:fuel=42` | carburant, en % |
| `E:ext=7.5,int=21` | températures |
| `O:km=123456` | kilométrage |
| `R:rev=1` | marche arrière |
| `V:deg=-120` | angle du volant, positif à gauche |
| `W:mv=1` `W:ri=1` `W:rw=1` `W:hr=1` `W:rs=2` | essuie-glaces en mouvement, essuie-glace arrière, lave-glace arrière, lunette chauffante, niveau du capteur de pluie |
| `U:nt=1,dk=0,tu=0` | capteur de lumière : nuit, pénombre, tunnel |
| `P:fl=,fml=,fmr=,fr=,rl=,rml=,rmr=,rr=` | radars de stationnement, en cm ; zone absente si aucun obstacle |
| `T:fl=2.2,fr=2.2,rl=2.4,rr=2.4` | pression des pneus, en bar |
| `G:key=1,fl=0,fr=1,rl=0,rr=0` | contact, puis vitres ouvertes |
| `D:bsl=1,washlow=1` | défauts signalés par la voiture (ampoules, niveaux, plaquettes), ou `D:none=0` |
| `C:id=1700000000,avant=12.4,min=10.6,sec=1.2,eau=60` | dernier démarrage : tension avant, tension minimale, durée en secondes, température d'eau |
| `B:08=1` | bouton du volant (bit de `0x1A8`) : 1 appui court, 2 appui long |
| `S:can=1` | réception du CAN |

La lecture de ces lignes est assurée par `Esp.java`, à compléter pour toute donnée supplémentaire.

Les lignes `J:` transportent les réponses aux commandes envoyées par Nyx : `learn`, `live`, `rec` et `tel`.

## Affichage et réglages

### Nom, plaque et unités

Réglages > Voiture. La plaque est dessinée au format français ; pour un autre pays, modifier la méthode `draw` de `Plate.java`.

### Thèmes

Chaque thème se personnalise à l'écran. Pour en créer un, copier une méthode de `Theme.java` et l'ajouter à `ALL` et à `BY_KIND`. Un fond animé est un fichier GLSL placé dans `assets/shaders` ; une illustration météo est une classe `Vista…`. Une police ajoutée doit autoriser la redistribution et respecter la hauteur de ligne des autres, faute de quoi les textes sont décalés.

### Taille de l'écran

`Ui.u()` applique une échelle calculée à partir de 1280 x 720. Les écrans 16:9 ne demandent pas d'adaptation. Pour un autre format, `tests/java/Audit.java` signale les textes coupés sur chaque page.

### Langue

Les textes sont en français dans le code source. Une traduction nécessite d'abord leur extraction dans un fichier de ressources.

### Voiture en 3D

Voir [modele-3d.md](modele-3d.md). Les proportions du modèle livré se modifient avec les constantes placées au début de `tools/car3d/generic.py`.

## Signaux de la voiture

### Feux, clignotants, frein, essuie-glaces, marche arrière et volant

Réglages > Voiture > Apprentissage. Nyx affiche une consigne, `kombi.py` identifie le bit correspondant et l'enregistre dans `kombi-map.json`. Aucune modification du code n'est nécessaire si le signal circule sur le bus écouté. L'option « Signal suivant » propose un autre candidat en cas d'erreur.

Les valeurs initiales se trouvent dans `DEFAULT` de `esp32/kombi.py`. La position du levier est lue par `Car.gear()` et l'angle du volant par `Car.wheel()` ; ces deux méthodes dépendent du format des trames.

### Vitesse, régime, eau, batterie, carburant, autonomie, températures et kilométrage

L'apprentissage ne traite pas les valeurs numériques. Elles se recherchent avec la page Valeurs en direct > Chercher, selon la méthode décrite dans [can.md](can.md), puis se déclarent dans `esp32/kombi.py` :

- `Car.lines()` : températures et kilométrage ;
- `Car.engine()` : données du moteur. Cette méthode dépend de la trame du contact (`0x000`, bit KL15), à corriger en premier ;
- `Live.fuel()` : niveau de carburant ;
- `table()` : page Valeurs en direct, avec une ligne par valeur (trame, bit de départ, longueur, échelle).

Sans CAN, un boîtier OBD fournit la vitesse, le régime et la température d'eau (Réglages > Voiture > Boîtier OBD).

### Portes, coffre et capot

Ces données proviennent du boîtier CAN du poste, par la diffusion `com.qf.vehicle.action.DATA_SHARE` (`Car.java`). Sur un autre poste, la page de diagnostic de Nyx affiche les diffusions reçues ; `ACTION_SHARE` et le décodage sont à modifier en conséquence. `kombi.py` décode également les portes (groupe « Portes » de `table()`), mais ne les transmet pas encore à Nyx.

### Ampoules, niveaux, plaquettes et vitres

`kombi.py` lit ces signaux dans `table()` ; les listes `FAULTS` et `GLASS` de la classe `Live` indiquent ceux qui sont transmis à Nyx. Les textes et les délais des alertes sont définis dans `CarWatch.java`. Sur la W203, les positions proviennent des tables publiées et aucun de ces défauts n'a été observé sur la voiture de test. Une valeur marquée comme fausse dans Valeurs en direct ne déclenche plus d'alerte.

### Boutons du volant

Réglages > Voiture > Boutons du volant. Appuyer sur un bouton, brièvement ou plus de 0,7 seconde, puis choisir l'action. La fonction d'origine du bouton reste active. La classe `Keys` de `kombi.py` lit un bit par bouton dans la trame `0x1A8` ; sur une autre voiture, modifier cette trame, ainsi que les noms `PLACES` de `Wheel.java`.

### Radars de stationnement

Sur la W203, `kombi.py` interroge le module des radars (classe `Radar`), ce qui implique d'émettre sur le bus. Cette fonction est propre à cette voiture et se désactive avec `radar auto 0`. Sur un autre véhicule, rechercher d'abord une trame qui varie en présence d'un obstacle, puis transmettre les distances par la ligne `P:`.

### Affichage au compteur

Fonction propre au compteur de la W203 (`esp32/radio/radio.h`). Sur une autre voiture, conserver l'ESP32 en écoute seule ; Nyx ne dépend pas de l'émission. Sans musique ni guidage, le compteur affiche une ou deux valeurs au choix : eau, batterie, température extérieure, autonomie ou consommation du trajet (classe `Idle` de `kombi.py`).

### Appels et messages de l'iPhone

Réglages > iPhone. L'ESP32 lit les notifications par le service Bluetooth ANCS d'Apple et `kombi.py` choisit ce qui est affiché (classe `Phone`). La liste `APPS` associe l'identifiant de chaque application à un nom court ; une application absente de la liste apparaît dans les réglages après sa première notification. L'affichage est propre au compteur de la W203. Android ne propose pas ce service. Le fonctionnement est décrit dans [can.md](can.md).

## Calculs

### Réservoir

`Tank.LITRES` définit la capacité (62 L) et `Tank.LOW` le seuil d'alerte (13 %).

### Consommation

De nombreux moteurs diesel ne communiquent pas leur débit de carburant. Nyx estime la consommation à partir de l'énergie nécessaire au déplacement. Les paramètres se trouvent dans `Burn.java` :

| Constante | Signification |
| --- | --- |
| `MASS` | masse avec conducteur |
| `DRAG` | Cx multiplié par la surface frontale |
| `ROLL` | résistance au roulement |
| `SWEPT` | cylindrée en m³ (`2.148e-3` pour 2,148 L) |
| `PUSH` | rendement : 0,385 pour un diesel, environ 0,33 pour une essence |
| `LITRE` | énergie d'un litre : 35,8e6 J pour le gazole, environ 32e6 J pour l'essence |
| `SHIFT` | vitesses de passage des rapports |

`tests/unit/B.java` compare le résultat aux valeurs du constructeur sur le cycle NEDC, à remplacer par celles du véhicule. Le carnet de pleins corrige ensuite l'estimation à partir de deux pleins complets.

### Moteur froid

`Cold.java` calcule le début de la zone orange du compte-tours selon la température d'eau. Les seuils sont des valeurs prudentes choisies pour ce projet, et non des données du constructeur.

### Pleins repérés et démarrages

`Refuel.java` propose un plein lorsque le niveau de carburant augmente d'au moins 8 % entre deux trajets. `Starts.java` conserve la tension minimale de chaque démarrage ; le seuil d'alerte de 9,5 V se règle à l'écran.

### Rapport engagé

`Car.GEARS` contient les rapports de la boîte. `Car.gearK` est le régime par km/h en prise directe, soit `pont x 1000 / (60 x circonférence du pneu en m)`. Nyx affine cette valeur pendant les trajets sur autoroute.

### Rayons X et diagnostic

`XrayParts.java` définit en mètres la position du moteur, de la boîte, de l'échappement, du réservoir et des calculateurs. Elle doit être modifiée pour une architecture différente. Les codes défaut suivent la norme OBD-II. Un ELM327 n'accède généralement qu'au calculateur moteur.

## Caméras

### Caméra de recul

La vue s'ouvre à la réception de la ligne `R:rev=1`, de la diffusion `BACKCAR_START` du poste ou de la propriété `debug.nyx.reverse`. Pour un poste qui ne signale la marche arrière que dans son journal, `carplay/nyx-recul.sh` fournit un exemple. Les lignes de guidage se règlent à l'écran.

Les lignes suivent le volant lorsque son angle a été appris. `DashMarks.java` contient les dimensions utilisées : empattement (`BASE`, 2,715 m), distance de l'essieu arrière au pare-chocs (`REAR`) et rapport de direction (`RATIO`). Les deux dernières sont des estimations, à corriger avec le réglage « Courbure ».

### Dashcam

Réglages > Dashcam. Nyx reconnaît plusieurs familles de caméras Wi-Fi (`DashCam.java`) et recherche les flux RTSP et MJPEG. Si la caméra n'est pas détectée, la page « Diagnostic » détaille la recherche et l'adresse du flux peut être saisie manuellement. La méthode `ait` sert de modèle pour ajouter une famille ; aucune commande arrêtant l'enregistrement ou formatant la carte ne doit être envoyée.

La page « Gabarit et calibrage » se renseigne à l'arrêt : horizon, hauteur de la caméra, angle de l'objectif, distance au pare-chocs et largeur de la voiture.

## Poste

### CarPlay

La musique, le guidage et les pages de LIVI utilisent son API locale (`Livi*.java`, port 6443) et ne dépendent pas de la voiture. La liaison Bluetooth dépend du poste ; voir [carplay.md](carplay.md).

### Volume, réveil et rétroéclairage

Les noms commençant par `com.qf.` ou `persist.sys.qf` sont propres aux postes « QF ». Ils sont utilisés dans `OverVolume.java`, `StartVolume.java`, `Backcar.java`, `Car.java` et, pour la compensation du volume, dans `MainActivity.java`. Ces fonctions sont sans effet sur un autre poste. Les noms équivalents s'obtiennent en comparant la sortie de `adb shell dumpsys activity broadcasts` et de `adb shell getprop` avant et après l'appui sur une commande.
