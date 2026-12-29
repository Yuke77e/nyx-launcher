# Voiture en 3D

Nyx dessine la voiture avec OpenGL ES 2, sans moteur 3D. `Car3DView.java` contient les programmes de rendu et l'animation des pièces mobiles ; la géométrie est lue dans un fichier binaire.

![La voiture livrée, sous plusieurs angles et ouvrants ouverts](images/voiture.jpg)

## Modèle livré

`nyx/tools/car3d/generic.py` génère un break sans marque de 38 600 triangles à partir de quelques cotes : contour latéral, largeur, toit, portes, vitres et roues. Aucun modèle externe n'est utilisé.

```sh
pip install numpy scipy pillow pyopengl meshoptimizer shapely
cd nyx
python3 tools/car3d/generic.py assets/car
```

Les proportions se règlent avec les constantes placées au début du script (`TOP`, `BELT`, `WIDTH`, `WHEEL_R`, empattement, portes, montants), relevées sur un plan de côté. Une modification des roues doit être reportée dans `WHEEL_Y`, `WHEEL_ZF` et `WHEEL_ZR` de `Car3DView.java`.

Pour représenter une voiture existante, un modèle 3D est nécessaire. La plupart des licences, y compris celles de modèles gratuits, interdisent la redistribution du fichier. L'APK contenant ce fichier, il ne peut alors pas être publié.

## Format `car3d.bin`

Données en petit-boutiste, dimensions en mètres. L'axe x est orienté vers la droite, y vers le haut et z vers l'arrière. L'origine est au milieu de la voiture, au niveau du sol.

```
"NCAR"  int version (3)  int groupes
6 charnières : 7 float (point xyz, axe xyz, angle ouvert en degrés)
               avant gauche, avant droite, arrière gauche, arrière droite, capot, hayon
puis chaque groupe :
  int matière, int pièce, int sommets, int indices
  sommets : 3 float position, 3 int16 normale (x 32767), 1 int16 ombre (0 à 32767)     20 octets
  indices : uint16, puis 2 octets de remplissage si leur nombre est impair
```

| Pièce | Élément | Pièce | Élément |
| --- | --- | --- | --- |
| 0 | caisse | 9 | compartiment moteur, dessiné capot ouvert |
| 1 à 4 | portes | 10, 11, 14 | essuie-glaces avant |
| 5 | capot | 12 | étriers avant, qui braquent sans tourner |
| 6 | hayon | 13 | volant |
| 7, 8 | roues avant, arrière | 15 | essuie-glace arrière |

Matières 0 à 15, dans l'ordre : peinture, vitres, noir, chrome, jante, pneu, verre clair, rouge, orange, miroir, habitacle, plaque, moteur, cuir, ciel de toit, garniture. La matière 20 est la jante en alliage. Un groupe contient au plus 65 535 sommets.

| Fichier | Usage |
| --- | --- |
| `car3d.bin` | image fixe, géométrie complète |
| `car3d-motion.bin` | mouvement |
| `car3d-far.bin` | vue éloignée |
| `car3d-mirror.bin` | reflet au sol |

## Préparation d'un modèle existant

`tools/car3d/w203/` contient la chaîne utilisée pour un modèle de W203 break. Le modèle lui-même n'est pas fourni. Les coordonnées sont propres à ce fichier et doivent être relevées à nouveau pour un autre modèle ; les scripts servent d'exemple.

1. Lecture. `load.py modele.obj car.npz` extrait les positions, les normales, les faces et les matières d'un fichier OBJ. L'échelle et l'axe vertical se corrigent dans la fonction `C` d'`export.py`.
2. Séparation des pièces. Une découpe selon un contour latéral (`parts.py`) produit des bords irréguliers. La plupart des modèles étant composés de morceaux non reliés, `owners.py` recherche les composantes connexes et attribue chacune à une porte, au hayon ou à la caisse. La découpe est réservée aux morceaux restants, dont les triangles sont affinés le long de la coupe.
3. Conservation des normales. Un recalcul des normales altère les reflets. Les normales des sommets créés par la découpe sont donc interpolées. `seam.py` atténue les cassures visibles entre deux panneaux en lissant les normales, sans modifier la forme.
4. Charnières. Chaque ouvrant est défini par un point et un axe relevés sur le modèle fermé : axe vertical au montant avant pour les portes, horizontal pour le capot et le hayon. Un contrôle à l'ouverture maximale permet de repérer les intersections.
5. Intérieur. Les scripts `cabin_*.py` créent les embrasures, les joints, les seuils et les garnitures visibles portes ouvertes. Des rayons lancés contre le modèle ajustent ces éléments aux surfaces existantes.
6. Ombre ambiante. `rastlib.py` dessine la voiture depuis de nombreuses directions et compte, pour chaque sommet, celles d'où il est visible. Le résultat est enregistré dans la quatrième composante de la normale, sans coût supplémentaire à l'affichage.
7. Allègement. `lod.py` réordonne les triangles pour le processeur graphique et produit les versions simplifiées avec meshoptimizer, selon une erreur maximale en millimètres : 0,4 pour `motion`, 0,8 pour `far` et 2,5 pour `mirror`.

```sh
export CAR_WORK=~/voiture
python3 tools/car3d/w203/load.py modele.obj $CAR_WORK/car.npz
python3 tools/car3d/w203/export.py $CAR_WORK/brut.bin       # environ 1 min 30
python3 tools/car3d/lod.py $CAR_WORK/brut.bin assets/car/car3d.bin assets/car/car3d-motion.bin 0.4
```

Le modèle d'origine comptait 1,2 million de triangles. Le poste de test les affiche en image fixe et utilise la version simplifiée pendant les mouvements.

## Images dérivées

Plusieurs images dépendent de la géométrie et doivent être régénérées après un changement de voiture :

```sh
python3 tools/car3d/layers.py assets/car/doors    # fenêtre des portes et vue de dessus, en calques
python3 tools/car3d/plan.py                       # fond du thème Atelier
python3 tools/car3d/show.py                       # voiture du thème Showroom (body.map)
python3 tools/grounds.py                          # aperçus des fonds
```

`gl.py` extrait les programmes de rendu de `Car3DView.java` et les exécute sur PC avec Mesa, sans écran. L'image correspond à celle du poste, ce qui permet de contrôler une modification sans l'installer. `tools/images.py` indique les commandes qui produisent les images de cette documentation.

## Rendu

| Élément | Méthode |
| --- | --- |
| Peinture | couleur, reflet d'un studio ou du ciel calculé dans le programme, vernis dont la réflexion augmente en incidence rasante (Fresnel) |
| Sol mouillé | seconde image de la voiture, inversée, assombrie et déformée par les flaques |
| Vitres | gouttes, givre et passage des essuie-glaces calculés dans une texture (`Glass.java`) |
| Feux | allumage par matière, selon les lignes `L:` reçues |
| Direction | angle reçu appliqué au volant et aux roues avant |
| Rafraîchissement | nouvelle image uniquement en cas de changement |
