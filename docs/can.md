# Lecture du CAN et affichage au compteur

Ce guide décrit la lecture du CAN confort (« CAN B ») d'une Mercedes W203, à 83,3 kbit/s. La méthode s'applique à d'autres voitures ; les numéros de trames sont propres à celle-ci.

![Page d'apprentissage des commandes et page des valeurs en direct](images/can.jpg)

## Matériel

| Pièce | Rôle |
| --- | --- |
| ESP32-S3 (carte N16R8, USB) | contrôleur CAN intégré (TWAI), relié au poste en USB |
| Module SN65HVD230 | adaptation des niveaux du bus |
| Deux connecteurs « Posi-Tap » ou équivalents | dérivation des fils sans les couper |
| Multimètre | contrôles avant branchement |

| Module | ESP32-S3 |
| --- | --- |
| 3.3V | 3V3 (ne pas utiliser le 5V) |
| GND | GND |
| RX | GPIO 6 |
| TX | GPIO 5 |

### Résistance de terminaison

Les modules vendus pour l'ESP32 comportent une résistance de 120 Ω entre CANH et CANL, prévue pour l'extrémité d'un CAN rapide. Un CAN confort est souvent tolérant aux pannes (ISO 11898-3) : au repos, CAN-H est proche de 0 V et CAN-L de 4 à 5 V. Une résistance de 120 Ω court-circuite presque les deux fils et perturbe l'ensemble du réseau.

1. Module débranché, mesurer la résistance entre CANH et CANL. La valeur doit atteindre plusieurs kilo-ohms, ou « OL ».
2. Si la mesure reste proche de 120 Ω une fois le cavalier retiré, dessouder la résistance marquée `121` ou `120`.
3. Répéter la mesure pour chaque nouveau module.

Le SN65HVD230 est conçu pour le CAN rapide. Sans sa résistance et avec une masse commune, il reçoit et émet correctement sur le bus de la voiture de test. Le TJA1055 est le composant prévu pour un bus tolérant aux pannes et constitue une alternative.

### Identification des fils

1. Contact coupé, sortir le poste sans rien débrancher. Repérer les paires torsadées reliées au boîtier CAN ou au connecteur du poste.
2. Contact mis, mesurer la tension de chaque fil par rapport à la masse. Environ 2,5 V sur les deux fils indique un CAN rapide. Environ 0,5 V et 4 V indiquent un CAN tolérant aux pannes ; le premier fil est CAN-H, le second CAN-L.
3. Ne pas toucher à la fibre optique (gaines orange) ni aux fils jaunes de l'airbag.
4. Contact coupé, raccorder les deux fils. Contact remis, mesurer entre CANH et CANL : la valeur attendue est d'environ -3,4 V sur un CAN tolérant aux pannes. Si elle est proche de 0 V, débrancher immédiatement.

## Écoute

1. Utiliser `ecoute-esp32s3.bin` de la page [Releases](https://github.com/Yuke77e/nyx-launcher/releases), à écrire à l'adresse `0x0`, ou compiler `esp32/ecoute/ecoute.ino` avec l'IDE Arduino ou `arduino-cli` : cœur `esp32` 2.0.9, carte « ESP32S3 Dev Module », option « USB CDC On Boot » activée. Le débit se règle dans `startCan()` selon la formule `80 MHz / brp / (1 + tseg_1 + tseg_2)`.
2. Téléverser le programme par le port UART. Certaines cartes exigent de maintenir BOOT et d'appuyer sur RST.
3. Ouvrir `esp32/ecoute/enregistreur.html` dans Chrome ou Edge et établir la connexion. Avec un PC portable, relier la masse de l'ESP32 à la caisse de la voiture.

La ligne `S:` indique l'état du bus :

| Valeurs | Interprétation |
| --- | --- |
| `can=1`, au moins 100 trames/s | réception correcte |
| `fronts=0`, `haut=100` | aucun signal : mauvais fil, connecteur mal serré ou contact coupé |
| plusieurs milliers de fronts, `haut` inférieur à 50 | CANH et CANL inversés |
| `bit=12`, trames illisibles | débit correct, défaut de masse ou de branchement |
| `bit=2` ou `bit=8` | débit différent : 500 ou 125 kbit/s |

## Décodage

### Enregistrer une action à la fois

L'enregistreur guide chaque essai et écrit les marqueurs `# DEBUT` et `# FIN` autour de l'action. L'essai « Repos » est à effectuer en premier : les bits qui varient sans action sont ensuite exclus de l'analyse.

### Comparer

Pour chaque essai, retenir les bits qui changent pendant l'action, reviennent à leur valeur après elle et restent stables au repos. Une seconde répétition élimine les coïncidences.

### Reconnaître les valeurs numériques

| Grandeur | Forme habituelle |
| --- | --- |
| Vitesse | un octet qui suit le compteur |
| Régime | deux octets, environ 800 au ralenti |
| Température | un octet avec décalage, souvent `x - 40` ou `x / 2 - 40` |
| Kilométrage | trois octets, en kilomètres ou en dixièmes |
| Angle du volant | une dizaine de bits et un bit de signe séparé |

Une valeur composée uniquement de `FF` signifie généralement que la donnée n'est pas disponible.

Les positions sont comptées à partir du bit de poids fort du premier octet, convention appliquée par `field(d, off, n)` dans `kombi.py`. D'autres outils utilisent la convention inverse.

### Utiliser des tables existantes

Des tables sont disponibles pour certaines voitures. Pour la W203, [W203-canbus](https://github.com/rnd-ash/W203-canbus) et [MBUX-Port](https://github.com/rnd-ash/MBUX-Port) documentent la plupart des signaux. Chaque signal reste à vérifier, car l'équipement et l'année du véhicule entraînent des différences.

### Décoder depuis le poste

Une fois `kombi.py` installé, trois pages de Nyx remplacent le PC :

- Apprentissage : Nyx affiche une consigne, relève les trames 20 fois par seconde et retient le bit qui lui correspond. La fonction `score()` évalue uniquement la fin de chaque consigne, pour tenir compte du temps de réaction, et écarte les bits qui varient sans action. Les clignotants font l'objet d'un traitement séparé, car leur état alterne.
- Chercher : une phase de repos de 6 secondes identifie les variations spontanées, puis la page affiche les signaux modifiés par une action. Chaque signal peut être nommé.
- Valeurs en direct : affichage de toutes les valeurs connues, à marquer comme justes ou fausses.

## Signaux de la W203

Signaux vérifiés sur la voiture de test, sauf mention contraire. La notation `octet.masque` numérote les octets à partir de 0.

| Signal | Trame | Position |
| --- | --- | --- |
| Contact (KL15) | `0x000` | 0.04 |
| Régime, eau | `0x002` | octets 2-3 ; octet 4 - 40 °C |
| Levier | `0x003` | 4 bits à partir du bit 12 : 5 D, 6 N, 7 R, 8 P |
| Frein | `0x003` | 0.01 |
| Portes | `0x004` | premier octet, un bit par porte |
| Volant | `0x006` | signe au bit 28, valeur sur 11 bits au bit 29 |
| Veilleuses, croisement, pleins phares | `0x00A` | 1.10, 1.20, 0.04 |
| Antibrouillards avant, arrière | `0x00A` | 0.02, 1.80 |
| Frein à main | `0x00A` | 2.20 |
| Vitesse | `0x00C` | octet 1, en km/h |
| Clignotants gauche, droit | `0x00E` | 0.40, 0.80 |
| Température intérieure | `0x014` | octet 1 / 4 |
| Batterie | `0x016` | octet 0 / 10 |
| Température extérieure | `0x017` | octet 0 / 2 - 40 |
| Essuie-glaces en mouvement | `0x070` | 0.02 |
| Carburant | `0x090` | octet 0 / 2, en % |
| Boutons du volant | `0x1A8` | octet 0, un bit par bouton : 04, 08, 10 et 20 observés, les autres d'après les tables |
| Kilométrage, autonomie | `0x0D4` | octets 2 à 4 / 10 ; octets 5-6 |
| Capteur de pluie (à vérifier) | `0x270` | 4 derniers bits de l'octet 1 |

La table complète se trouve dans la fonction `table()` de `esp32/kombi.py`.

## Installation du service sur le poste

Le service nécessite un accès root et Python, disponible par exemple dans Termux (`pkg install python`). Copier `kombi.py` et `kombi.sh` dans un même dossier, puis exécuter en root :

```sh
sh kombi.sh
```

`kombi.sh` appelle `kombi.py --install`, qui ajoute une ligne à `/data/local/tmp/boot.sh`. Ce fichier doit exister au préalable ; `carplay/boot.sh` en fournit un exemple. Le journal est écrit dans `/data/local/tmp/kombi.log`.

L'ESP32 se met à jour depuis le poste avec `sh flash.sh radio.bin`. `kombi.py` vérifie auparavant que le programme contient la chaîne « CAN B W203 ». Si le nom du programme change, cette vérification doit être modifiée aussi.

## Affichage au compteur

Cette fonction est réservée à la W203 dont le compteur possède une page AUDIO. Lire [securite.md](securite.md) avant de l'activer.

L'autoradio d'origine envoie du texte au compteur sur `0x1A4` et le compteur répond sur `0x1D0`. Les messages sont segmentés selon un principe proche d'ISO-TP : première trame, autorisation du destinataire (`30`), trames suivantes.

1. Le poste ouvre la page (message 24) et le compteur accepte (message 25).
2. Le poste envoie le texte (message 26) et le compteur en accuse réception avec le numéro de page suivi de `06`.
3. Chaque message se termine par une somme de contrôle : `0xFF` moins la somme de chaque octet et de sa position.

Trois contraintes ont été relevées pendant les essais :

- Le boîtier CAN du poste de remplacement envoie déjà « AUDIO OFF » chaque seconde, et son débranchement éteint le poste. Le programme transmet donc son texte juste avant ce message, que le compteur ignore alors (`envoi.h`).
- Deux appareils qui émettent simultanément le même identifiant entrent en collision, puis répètent leur envoi au même instant. Les envois sont effectués sans répétition automatique et avec un léger décalage.
- Certains caractères, dont `0x7E`, bloquent le compteur. `radio.h` limite l'envoi à une liste de caractères autorisés, qui doit être conservée.

La page NAV suit le même principe et reçoit la route, la distance et la forme de la flèche (`nav()` et `guide()` dans `kombi.py`). En l'absence de guidage, elle affiche le titre et l'artiste (classe `Song`), remplacés quelques secondes par un appel ou un message. La commande `tel regle musique 0` rétablit le texte « PAS DE GUIDAGE ».

Seul le premier texte de cette page est dessiné par le compteur de test. Les séquences commençant par `~`, utilisables sur la page AUDIO, figent la page NAV et ne doivent pas y être envoyées. Les essais `bas` et `rue` de `essai.sh` servent à rechercher une autre mise en page ; `bas` demande la version 20 du programme `radio`.

La page TEL utilise le même échange avec quatre lignes de texte (`tel()` dans `kombi.py`). Sur le compteur de test, seules les deux premières apparaissent, chacune répartie sur deux rangées. L'essai `sh essai.sh tel`, voiture à l'arrêt, permet de vérifier ce comportement.

## Notifications de l'iPhone

À partir de la version 19, le programme `radio` peut lire les notifications d'un iPhone par le service Bluetooth ANCS (`bt.h` et `ancs.h`). La fonction est désactivée par défaut.

1. Dans Nyx, ouvrir Réglages > iPhone et activer l'affichage. L'ESP32 devient visible pendant 2 minutes.
2. Sur l'iPhone, ouvrir Réglages > Bluetooth, choisir « Nyx » dans Autres appareils, puis accepter le jumelage et le partage des notifications.
3. Dans Nyx, choisir les applications, la page du compteur (AUDIO, TEL ou les deux) et le contenu affiché à l'arrêt et en roulant.

Le réglage « Page Navigation, à la place de la rue », désactivé par défaut, remplace un moment le nom de la rue par celui de l'expéditeur. La rue reste affichée à moins de 300 m, ou de 10 secondes, d'une manœuvre.

Par défaut, seul le nom de l'expéditeur apparaît en roulant ; le texte s'affiche à l'arrêt. En dehors des 2 minutes de jumelage, un iPhone inconnu est refusé.

L'affichage sur la page TEL a été vérifié sur la voiture avec des textes d'essai. La liaison Bluetooth a été testée sur PC avec des données simulées, sans iPhone réel.

## Interrogation des radars de stationnement

La distance mesurée par les radars n'est pas diffusée sur le bus, mais un outil de diagnostic peut la demander. L'écoute d'un tel outil (`essai ecoute`) montre l'échange suivant :

```
0x01C  02 10 92                 ouverture d'une session de lecture
0x01C  02 3E 02                 maintien de la session
0x733  02 21 02                 lecture du bloc 02
0x4F3  ... 61 02 + 10 octets    un capteur par octet, en cm ; 255 = aucun obstacle
```

`kombi.py` reproduit cet échange en marche arrière, jusqu'à 15 km/h, et l'interrompt dès qu'un outil de diagnostic communique. Cette méthode doit rester limitée à la lecture : certains services de diagnostic modifient les calculateurs et ne doivent pas être essayés au hasard.
