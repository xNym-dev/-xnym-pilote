package fr.xnym.pilote.core;

/** Ce que l'exécuteur a besoin de savoir sur le joueur et le monde (implémenté côté Minecraft). */
public interface Corps {
    double x();

    double y();

    double z();

    /** Orientation horizontale, en degrés, convention Minecraft (augmente en tournant à droite). */
    float yaw();

    void setYaw(float yaw);

    boolean auSol();

    boolean vole();

    /** Sur une échelle, des lianes… */
    boolean grimpe();

    boolean dansEau();

    /** Le joueur touche un mur horizontalement. */
    boolean collision();

    /** Le bloc a une forme de collision (on ne peut pas le traverser). */
    boolean solide(int x, int y, int z);
}
