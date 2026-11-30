package fr.xnym.pilote.core;

/** Les « touches » que l'exécuteur appuie pendant un tick (injectées directement dans l'entrée du joueur). */
public final class Commande {
    /** -1 (reculer) à 1 (avancer). */
    public float avant;
    /** -1 (droite) à 1 (gauche), convention Minecraft. */
    public float gauche;
    public boolean saut;
    public boolean accroupi;
    public boolean sprint;
}
