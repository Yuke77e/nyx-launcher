# ESP32 et CAN

| Élément | Rôle |
| --- | --- |
| `ecoute/` | programme en écoute seule, et page web `enregistreur.html` pour enregistrer des essais guidés |
| `radio/` | programme complet : écoute du bus, envoi de texte au compteur de la W203 et lecture des notifications de l'iPhone. `affichage.html` permet de l'essayer depuis un PC |
| `kombi.py` | service exécuté sur le poste : décode le CAN pour Nyx, apprend les commandes, transmet titre et guidage au compteur |
| `kombi.sh` | installation du service |
| `flash.sh` | mise à jour de l'ESP32 depuis le poste |
| `essai.sh` | lancement d'un essai |
| `tests/` | voiture simulée et tests, sans matériel |

## Compilation

Cœur Arduino `esp32` 2.0.9, carte « ESP32S3 Dev Module », option « USB CDC On Boot » activée. Le programme `radio` utilise la bibliothèque NimBLE-Arduino 2.5.0 ; les versions antérieures à 2.3.7 perdent les notifications de l'iPhone :

```sh
arduino-cli lib install NimBLE-Arduino@2.5.0
arduino-cli compile -b esp32:esp32:esp32s3:CDCOnBoot=cdc --output-dir sortie radio
```

Sur une autre voiture que la W203, utiliser uniquement `ecoute/`. La procédure complète est décrite dans [docs/can.md](../docs/can.md) et les précautions dans [docs/securite.md](../docs/securite.md).
