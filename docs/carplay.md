# CarPlay sans fil avec LIVI sur un module Goodocom

[LIVI](https://github.com/f-io/LIVI) prend en charge CarPlay sur Android lorsque le poste dispose d'une puce d'authentification Apple et d'une liaison Bluetooth compatible. De nombreux postes possèdent cette puce, mais utilisent un module Bluetooth séparé (Goodocom, service `gocsdk`) que LIVI ne prenait pas en charge au moment du développement. `carplay/zbt.py` assure la conversion entre les deux.

Avant l'installation, vérifier dans les notes de version de LIVI si cette prise en charge a été ajoutée. L'accès root est nécessaire.

## Compatibilité

Commandes à exécuter en root sur le poste :

```sh
ps -A | grep gocsdk                 # service du module Bluetooth
ls -l /dev/i2c-0 /dev/goc_serial    # puce Apple, souvent sur i2c-0 à l'adresse 0x10
pm list packages | grep zjinnova    # ZLINK, application CarPlay d'origine
```

Un poste sur lequel ZLINK assure déjà CarPlay sans fil possède la puce nécessaire.

## Installation

1. Installer LIVI, Termux et Termux:Boot. Les deux dernières applications doivent provenir de la même source. Dans Termux : `pkg install python android-tools`.
2. Désactiver ZLINK, qui occupe la puce : `pm disable-user --user 0 com.zjinnova.zlink`.
3. Copier `zbt.py`, `diag.sh` et `boot.sh` dans `/data/local/tmp`. Relire `boot.sh` et supprimer les parties propres au poste de test : les lignes `com.android.launcher.undercurrent` et `noir-theme.sh`.
4. Indiquer à LIVI l'adresse du module Bluetooth du poste, sous la forme de douze caractères hexadécimaux sans deux-points : `setprop persist.blinkbt.addr <adresse>`. Elle figure dans les réglages Bluetooth du poste, ou dans `zbt.log` après un premier lancement avec l'option `-v`.
5. Copier `start.sh` dans `~/.termux/boot/` et ouvrir une fois Termux:Boot. Ce script obtient le root par l'adb du poste, sur le port 9876 ; adapter le port si nécessaire.
6. Autoriser le lancement automatique si le poste le bloque. Sur le poste de test (Unisoc), `autolaunch` et `secondarylaunch` doivent valoir 2 pour Termux, Termux:Boot et LIVI dans `/data/system/appPowerSaveConfig.xml`. Sauvegarder ce fichier avant de le modifier.
7. Redémarrer, puis associer l'iPhone au module du poste.

`collect.sh` rassemble les journaux. Ils contiennent l'adresse et le nom du téléphone et doivent être relus avant tout partage.

## Protocole

LIVI communique avec un module « blink » par un port série, au moyen de commandes `AT`. Sur le poste de test, l'application d'origine dialogue avec le module Goodocom en TCP sur `127.0.0.1:3152`. Ce protocole a été identifié en suivant les appels système de ZLINK avec `strace` pendant la connexion d'un téléphone.

```
en-tête de 16 octets : 0000ffff 00000101 <type, 4 octets> <longueur, 4 octets>, suivi du contenu
0x101  message initial du client
0x10C  téléphone connecté (protobuf : 3 = état, 7 = adresse, 8 = nom)
0x104  canal iAP2 ouvert ou fermé
0x105  octets iAP2, dans les deux sens
0x106  fermeture du canal après le passage au Wi-Fi
```

`zbt.py` crée un port série virtuel `/dev/rf_serial`, simule le module attendu par LIVI et transmet les octets iAP2. Il ne contient ni code ni clé d'Apple : l'authentification est effectuée par la puce du poste.

LIVI ouvre ce port par `su`. Le poste de test n'en possédant pas, `boot.sh` monte une version minimale dans `/sbin`. Celle-ci accorde le root à toute application qui l'appelle. Elle doit être retirée si le poste dispose déjà d'un `su`, et aucune application non fiable ne doit être installée.

## Relance automatique

Le module redémarre après une mise en veille et LIVI peut alors rester bloqué. La classe `Watch` de `zbt.py` relance LIVI au démarrage de la voiture, puis en l'absence de trafic Wi-Fi. Nyx règle ce comportement par le port 3161 (Réglages > LIVI).

## Adaptation à un autre module

Les parties à remplacer sont la connexion au port 3152 (fonction `run`) et l'en-tête `MAGIC`. La démarche consiste à identifier le programme d'origine et son interlocuteur, à repérer les octets iAP2, qui commencent par `FF 55 02 00 EE 10`, puis à les transmettre à LIVI.
