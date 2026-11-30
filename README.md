# xNym Pilote

Mod **Fabric pour Minecraft 1.21.4** (client uniquement) qui programme et automatise les déplacements du joueur.
Il est distribué par le launcher **xNym's Client** (profil 1.21.4 Fabric, proposé désactivé).

## Utilisation
- **Flèche du haut (↑)** : ouvre / ferme le menu (modifiable dans Options › Commandes › Divers).
- À gauche : tes itinéraires (créer, copier, supprimer, renommer).
- Au milieu : les instructions. Clique une ligne pour la modifier à droite.
- À droite : type d'instruction (‹ ›), valeur, « + Après », « + Dedans » (boucles et « Si »), ↑ ↓, copier, supprimer,
  puis les réglages de l'itinéraire (répétitions, sprint, alignement, anti-vide, auto-saut, pause entre instructions).
- En bas : ▶ Lancer, ▶ Depuis la sélection, Pause / Reprendre, Arrêter, Passer l'étape.

Instructions : Avancer, Reculer, Gauche, Droite, Monter, Descendre (en blocs), Sauter, Tourner (degrés, + = droite),
Attendre (secondes + part aléatoire), Boucle (×N ou ∞, imbriquable), Si (bloc devant, rien devant, au sol, en l'air,
dans l'eau, Y ≥, Y ≤), Point de contrôle, Appeler un autre itinéraire.

Les itinéraires sont enregistrés dans `config/xnympilote/itineraires.json` de l'instance.

## Comment ça marche
- **Pas de simulation de touches** : un mixin sur `KeyboardInput.tick` remplace l'entrée du joueur après la lecture
  du clavier. Le personnage continue donc après un **Alt+Tab**, fenêtre réduite ou menu ouvert.
- En **solo**, Minecraft se met en pause quand la fenêtre perd le focus : le mod coupe ce réglage pendant
  l'automatisation et le remet ensuite. En **multijoueur**, le jeu ne se met jamais en pause.
- **Précision** : chaque déplacement vise une position absolue calculée depuis la position *attendue* précédente,
  pas depuis la position réelle : les erreurs ne s'accumulent pas. Avec « Aligner », le joueur se recentre sur le bloc
  et garde des directions à 90°. Une instruction n'est validée que quand la position est vérifiée (± 0,05 bloc, arrêté).
- **Sécurité** : obstacle infranchissable (aucun progrès pendant 3 s), trou de 2 blocs ou plus devant (anti-vide),
  marche trop haute… → état **Bloqué** avec la raison, au lieu de continuer à l'aveugle. « Reprendre » réessaie,
  « Passer l'étape » continue depuis la position réelle.
- **Monter / Descendre** : en vol (créatif), à l'échelle / aux lianes, dans l'eau, ou à pied par marches d'un bloc
  (le joueur avance d'un bloc par niveau).

## Limites connues
- Côté serveur, les déplacements sont des mouvements de joueur normaux (même physique que si tu appuyais sur les
  touches). Beaucoup de serveurs interdisent les déplacements automatisés et leurs anticheats peuvent les détecter :
  utilise-le sur ton serveur ou en solo.
- Si Windows suspend complètement le jeu (veille), rien ne peut continuer.

## Compilation
GitHub Actions compile à chaque push (`.github/workflows/build.yml`) et publie le jar dans la release « derniere ».
Les tests du cœur (sans Minecraft) : `sh outils/simulation/lancer.sh`.
