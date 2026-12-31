# Sécurité et limites

## Voiture

### Programmes de l'ESP32

`esp32/ecoute` configure le contrôleur CAN en écoute seule : il n'émet rien, pas même un accusé de réception. Il convient d'utiliser ce programme en premier.

`esp32/radio` émet après réception de la commande `R1`. Les identifiants utilisés sont les suivants :

| Trame | Usage |
| --- | --- |
| `0x1A4` | texte au compteur, à la place de l'autoradio d'origine |
| `0x339`, `0x33A` | heure, si elle est fournie par le poste |
| `0x01C`, `0x733` | ouverture d'une session de lecture et interrogation des radars de stationnement |

Toute autre requête de diagnostic est refusée par la fonction `allowed` de `diag.h`. Le programme n'efface aucun défaut, ne modifie aucun codage et ne commande aucun organe. Une version modifiée devrait conserver cette restriction.

Ces identifiants sont propres à la W203. Sur une autre voiture, un même numéro peut correspondre à une commande différente. L'émission ne doit pas être activée avant d'avoir vérifié le rôle de chaque trame.

Le programme comprend aussi une liaison Bluetooth avec l'iPhone, désactivée par défaut. Elle sert uniquement à lire les notifications et le niveau de batterie.

### Branchement

- Retirer la résistance de 120 Ω du module CAN et contrôler la mesure avant de brancher. Sur un CAN confort tolérant aux pannes, cette résistance perturbe tout le réseau. Lors des essais, elle a laissé un voyant allumé contact coupé et provoqué un message de défaut airbag, disparus après débranchement. Voir [can.md](can.md).
- Ne pas se raccorder au CAN moteur, aux fils de l'airbag ni à la fibre optique.
- En cas de voyant ou de message anormal, couper le contact, débrancher et identifier la cause avant de rebrancher.
- Effectuer les essais à l'arrêt, frein à main serré. Ne faire tourner le moteur qu'en extérieur.

## Poste

- Le launcher seul fonctionne sans root et se désinstalle comme toute autre application.
- Le root est nécessaire pour CarPlay par LIVI, le pont ESP32, la barre de volume, l'accueil permanent et le logo de démarrage.
- Le launcher d'origine doit rester activé. Sa désactivation a provoqué des plantages en boucle de SystemUI et des réglages sur le poste de test. `leger.sh secours` le rétablit comme accueil.
- Ne pas redémarrer Android à chaud (`stop; start`) lorsque `noir-theme.sh` est actif : les mêmes plantages se produisent. Un redémarrage complet annule les effets de ce script.
- Nyx utilise l'adb local du poste, s'il est ouvert, pour exécuter `boot.sh` et `puce.sh` en root. Un adb accessible sans clé l'est aussi pour les autres applications.
- Sauvegarder `/great` avant de changer le logo ou l'animation de démarrage.

## Conduite

- L'aide à la conduite (distance, piétons, ligne) analyse l'image d'une dashcam. Elle produit des oublis et de fausses détections, et ne remplace ni l'attention du conducteur ni les systèmes de la voiture.
- Les radars, l'angle du volant et la caméra de recul dépendent du Wi-Fi, de l'USB et de plusieurs programmes. L'affichage peut être en retard ou figé.
- La consommation est estimée par calcul et ne doit pas servir à évaluer l'autonomie restante.
- Les réglages doivent être effectués à l'arrêt.
- L'affichage du texte des messages en roulant est désactivé par défaut. Il est déconseillé de l'activer.
- Les lignes de recul qui suivent le volant reposent sur des dimensions estimées. Elles ne remplacent pas le contrôle visuel.

## Données personnelles

Les fichiers suivants contiennent des informations personnelles et ne doivent pas être publiés sans vérification :

| Fichier | Contenu |
| --- | --- |
| Enregistrements du CAN | numéro de série (trame `0x0B2` sur la W203), kilométrage, identifiant de clé. `kombi.py` masque le numéro de série dans ses fichiers, `enregistreur.html` ne le masque pas |
| `zbt.log`, `diag.tgz` | adresse Bluetooth et nom du téléphone, adresse du réseau |
| Sauvegarde de Nyx | réglages, plaque d'immatriculation, carnet de pleins |

Les notifications de l'iPhone ne sont pas enregistrées : elles restent en mémoire, 30 minutes au maximum, et le journal de `kombi.py` ne contient ni nom ni texte. Elles circulent toutefois sur le bus de la voiture et apparaissent au compteur, visibles par les passagers. Un enregistrement du CAN réalisé avec un autre outil peut donc en contenir.

Nyx utilise deux services en ligne (`Weather.java`) : `api.open-meteo.com` pour la météo, qui reçoit la position, et `ip-api.com`, qui détermine la ville à partir de l'adresse IP en l'absence de GPS.
