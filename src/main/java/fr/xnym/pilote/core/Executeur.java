package fr.xnym.pilote.core;

import fr.xnym.pilote.core.Instruction.Type;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.function.Function;

/**
 * Exécute un itinéraire, un tick à la fois (20 fois par seconde).
 *
 * <p>Chaque déplacement vise une position ABSOLUE calculée à partir de la position attendue
 * précédente (et non de la position réelle) : les petites erreurs ne s'accumulent donc pas
 * d'une instruction à l'autre. Une instruction n'est terminée que lorsque la position réelle
 * est vérifiée ; sinon l'exécuteur se met en état « Bloqué » au lieu de continuer à l'aveugle.
 */
public final class Executeur {

    public enum Etat {
        ATTENTE("En attente"), ACTIF("Actif"), PAUSE("En pause"), BLOQUE("Bloqué"), ARRETE("Arrêté"), TERMINE("Terminé");

        public final String nom;

        Etat(String nom) { this.nom = nom; }
    }

    /** Distance (en blocs) sous laquelle une position est considérée comme atteinte. */
    public static final double TOLERANCE = 0.05;
    /** Vitesse (blocs/tick) sous laquelle le joueur est considéré comme arrêté. */
    private static final double ARRET = 0.008;
    private static final int PROFONDEUR_MAX = 64;

    private static final class Cadre {
        final List<Instruction> liste;
        /** -1 = infini. */
        final int tours;
        int index;
        int toursFaits;

        Cadre(List<Instruction> liste, int tours) {
            this.liste = liste;
            this.tours = tours;
        }
    }

    private interface Action {
        /** @return true quand l'instruction est terminée et vérifiée. */
        boolean tick(Corps c, Commande cmd);

        default void reprise() {}
    }

    private final Deque<Cadre> pile = new ArrayDeque<>();
    private final Random alea = new Random();
    private Etat etat = Etat.ATTENTE;
    private String message = "";
    private long depuis = System.currentTimeMillis();
    private Itineraire itin;
    private Function<String, Itineraire> resolveur = n -> null;
    private Instruction courante;
    private Action action;
    private int delaiRestant;
    private boolean realigner;
    private boolean capInitialise;
    /** Position attendue (où le joueur doit être une fois l'instruction précédente terminée). */
    private double ex, ey, ez;
    /** Direction de référence (degrés). */
    private float cap;
    private long faites;
    private double total;
    private String dernierPoint = "";
    private int repetitionsFaites;

    // ───────────────────────── état public ─────────────────────────

    public Etat etat() { return etat; }

    public String message() { return message; }

    /** Moment (ms) du dernier changement d'état. */
    public long depuis() { return depuis; }

    public Itineraire itineraire() { return itin; }

    public Instruction courante() { return courante; }

    public long faites() { return faites; }

    /** Nombre total d'actions prévues ; infini si une répétition est infinie. */
    public double total() { return total; }

    public String dernierPoint() { return dernierPoint; }

    /** Passages complets de l'itinéraire déjà effectués. */
    public int repetitionsFaites() {
        return repetitionsFaites;
    }

    public boolean enCours() {
        return etat == Etat.ACTIF || etat == Etat.PAUSE || etat == Etat.BLOQUE;
    }

    private void changer(Etat e, String m) {
        etat = e;
        message = m == null ? "" : m;
        depuis = System.currentTimeMillis();
    }

    // ───────────────────────── commandes ─────────────────────────

    /**
     * @param chemin indices menant à l'instruction de départ (null = depuis le début).
     *               Ex. [2, 0] = 1re instruction dans la 3e (qui est une boucle).
     */
    public void demarrer(Itineraire it, Function<String, Itineraire> res, List<Integer> chemin) {
        pile.clear();
        itin = it;
        resolveur = res != null ? res : n -> null;
        action = null;
        courante = null;
        delaiRestant = 0;
        faites = 0;
        dernierPoint = "";
        repetitionsFaites = 0;
        realigner = true;
        capInitialise = false;
        pile.push(new Cadre(it.instructions, it.repetitions <= 0 ? -1 : it.repetitions));
        double sautees = 0;
        if (chemin != null) {
            Cadre c = pile.peek();
            for (int k = 0; k < chemin.size(); k++) {
                int idx = chemin.get(k);
                if (idx < 0 || idx >= c.liste.size()) break;
                c.index = idx;
                sautees += compter(c.liste.subList(0, idx), 0);
                if (k == chemin.size() - 1) break;
                Instruction ins = c.liste.get(idx);
                if (!ins.type.conteneur) break;
                Cadre n = new Cadre(ins.enfants, ins.type == Type.BOUCLE ? toursBoucle(ins) : 1);
                pile.push(n);
                c = n;
            }
        }
        double base = compter(it.instructions, 0);
        total = base == 0 ? 0 : (it.repetitions <= 0 ? Double.POSITIVE_INFINITY : base * it.repetitions);
        faites = (long) Math.min(sautees, Long.MAX_VALUE / 2);
        changer(Etat.ACTIF, "");
    }

    public void pause() {
        if (etat == Etat.ACTIF) changer(Etat.PAUSE, "");
    }

    public void reprendre() {
        if (etat == Etat.PAUSE || etat == Etat.BLOQUE) {
            changer(Etat.ACTIF, "");
            if (action != null) action.reprise();
        }
    }

    public void arreter(String raison) {
        if (!enCours()) return;
        action = null;
        courante = null;
        pile.clear();
        changer(Etat.ARRETE, raison);
    }

    /** Abandonne l'instruction en cours et passe à la suivante, en repartant de la position réelle. */
    public void passer() {
        if (!enCours()) return;
        action = null;
        courante = null;
        Cadre c = pile.peek();
        if (c != null) c.index++;
        realigner = true;
        if (etat == Etat.BLOQUE) changer(Etat.ACTIF, "");
    }

    /**
     * À appeler à chaque tick du joueur.
     *
     * @return les touches à appliquer, ou null si le mod ne pilote pas (le joueur garde le contrôle).
     */
    public Commande tick(Corps c) {
        if (etat != Etat.ACTIF) return null;
        if (realigner) {
            if (itin.aligner) {
                ex = Math.floor(c.x()) + 0.5;
                ez = Math.floor(c.z()) + 0.5;
            } else {
                ex = c.x();
                ez = c.z();
            }
            ey = c.y();
            if (!capInitialise) {
                cap = itin.aligner ? Math.round(c.yaw() / 90f) * 90f : c.yaw();
                c.setYaw(cap);
                capInitialise = true;
            }
            realigner = false;
        }
        Commande cmd = new Commande();
        if (delaiRestant > 0) {
            delaiRestant--;
            return cmd;
        }
        if (action == null && !prochaine(c)) {
            courante = null;
            if (etat == Etat.ACTIF) changer(Etat.TERMINE, "Itinéraire terminé");
            return null;
        }
        boolean fini = action.tick(c, cmd);
        if (etat != Etat.ACTIF) return null;
        if (fini) {
            action = null;
            courante = null;
            faites++;
            Cadre top = pile.peek();
            if (top != null) top.index++;
            delaiRestant = (int) Math.round(Math.max(0, itin.delai) * 20);
            return new Commande();
        }
        return cmd;
    }

    // ───────────────────────── parcours de l'arbre ─────────────────────────

    private static int toursBoucle(Instruction ins) {
        long v = Math.round(ins.valeur);
        return v <= 0 ? -1 : (int) Math.min(v, Integer.MAX_VALUE);
    }

    /** Avance le curseur jusqu'à la prochaine action ; false = itinéraire fini (ou bloqué). */
    private boolean prochaine(Corps c) {
        for (int garde = 0; garde < 10000; garde++) {
            Cadre top = pile.peek();
            if (top == null) return false;
            if (top.index >= top.liste.size()) {
                top.toursFaits++;
                if (pile.size() == 1) repetitionsFaites++;
                if (!top.liste.isEmpty() && (top.tours < 0 || top.toursFaits < top.tours)) {
                    top.index = 0;
                    continue;
                }
                pile.pop();
                Cadre parent = pile.peek();
                if (parent == null) return false;
                parent.index++;
                continue;
            }
            Instruction ins = top.liste.get(top.index);
            switch (ins.type) {
                case BOUCLE -> {
                    if (pile.size() > PROFONDEUR_MAX) { bloquer("Trop de boucles imbriquées"); return false; }
                    pile.push(new Cadre(ins.enfants, toursBoucle(ins)));
                }
                case SI -> {
                    if (evaluer(ins, c)) pile.push(new Cadre(ins.enfants, 1));
                    else top.index++;
                }
                case APPELER -> {
                    Itineraire cible = resolveur.apply(ins.texte);
                    if (cible == null) { bloquer("Itinéraire « " + ins.texte + " » introuvable"); return false; }
                    if (pile.size() > PROFONDEUR_MAX) { bloquer("Appels imbriqués trop profonds (appel en boucle ?)"); return false; }
                    pile.push(new Cadre(cible.instructions, 1));
                }
                case POINT -> {
                    dernierPoint = ins.texte.isBlank() ? "Point de contrôle" : ins.texte;
                    top.index++;
                }
                default -> {
                    courante = ins;
                    action = creerAction(ins, c);
                    return true;
                }
            }
        }
        bloquer("Boucle sans aucune action : arrêt de sécurité");
        return false;
    }

    private double compter(List<Instruction> l, int prof) {
        if (prof > 16) return 0;
        double n = 0;
        for (Instruction i : l) {
            switch (i.type) {
                case BOUCLE -> {
                    double e = compter(i.enfants, prof + 1);
                    int t = toursBoucle(i);
                    n += e == 0 ? 0 : (t < 0 ? Double.POSITIVE_INFINITY : e * t);
                }
                case SI -> n += compter(i.enfants, prof + 1);
                case APPELER -> {
                    Itineraire cible = resolveur.apply(i.texte);
                    if (cible != null) n += compter(cible.instructions, prof + 1);
                }
                case POINT -> { }
                default -> n += 1;
            }
        }
        return n;
    }

    private boolean evaluer(Instruction ins, Corps c) {
        double[] u = dir(cap);
        int bx = (int) Math.floor(c.x() + u[0]);
        int bz = (int) Math.floor(c.z() + u[1]);
        int by = (int) Math.floor(c.y() + 0.001);
        boolean devant = c.solide(bx, by, bz) || c.solide(bx, by + 1, bz);
        return switch (ins.condition) {
            case BLOC_DEVANT -> devant;
            case RIEN_DEVANT -> !devant;
            case AU_SOL -> c.auSol();
            case EN_AIR -> !c.auSol();
            case DANS_EAU -> c.dansEau();
            case Y_SUP -> c.y() >= ins.valeur;
            case Y_INF -> c.y() <= ins.valeur;
        };
    }

    private void bloquer(String m) {
        changer(Etat.BLOQUE, m);
    }

    // ───────────────────────── actions ─────────────────────────

    private Action creerAction(Instruction ins, Corps c) {
        double n = Math.max(0, ins.valeur);
        return switch (ins.type) {
            case AVANCER -> ligne(0, n);
            case RECULER -> ligne(180, n);
            case GAUCHE -> ligne(-90, n);
            case DROITE -> ligne(90, n);
            case MONTER -> new Vertical(true, (int) Math.round(n), c);
            case DESCENDRE -> new Vertical(false, (int) Math.round(n), c);
            case SAUTER -> new Saut();
            case TOURNER -> new Rotation(ins.valeur);
            case ATTENDRE -> new Attente((int) Math.round((n + alea.nextDouble() * Math.max(0, ins.valeur2)) * 20));
            default -> new Attente(0);
        };
    }

    /** Vecteur unitaire (x, z) pour un angle Minecraft ; exact quand l'angle est un multiple de 90°. */
    private double[] dir(float angle) {
        double r = Math.toRadians(angle);
        double x = -Math.sin(r), z = Math.cos(r);
        float q = angle / 90f;
        if (itin != null && itin.aligner && Math.abs(q - Math.round(q)) < 1e-4) {
            x = Math.round(x);
            z = Math.round(z);
        }
        return new double[] {x, z};
    }

    private Action ligne(float decalage, double n) {
        double[] u = dir(cap + decalage);
        return new Ligne(ex + u[0] * n, ez + u[1] * n, n);
    }

    /** Remplit les impulsions pour aller vers (tx, tz) ; renvoie la distance horizontale restante. */
    private double piloter(Corps c, Commande cmd, double tx, double tz, boolean sprintPermis) {
        double rx = tx - c.x(), rz = tz - c.z();
        double d = Math.hypot(rx, rz);
        if (d < 1e-6) return d;
        double y = Math.toRadians(c.yaw());
        double fx = -Math.sin(y), fz = Math.cos(y);
        double lx = Math.cos(y), lz = Math.sin(y);
        double f = (rx * fx + rz * fz) / d;
        double l = (rx * lx + rz * lz) / d;
        double m = Math.min(1.0, d * 2.5); // ralentit en approchant : pas de dépassement
        cmd.avant = (float) (f * m);
        cmd.gauche = (float) (l * m);
        cmd.sprint = sprintPermis && itin.sprint && d > 2.5 && f > 0.9;
        return d;
    }

    private static String pos(Corps c) {
        return (int) Math.floor(c.x()) + " " + (int) Math.floor(c.y()) + " " + (int) Math.floor(c.z());
    }

    /** Déplacement horizontal vers une cible absolue. */
    private final class Ligne implements Action {
        final double tx, tz;
        final int limite;
        int t;
        int fenetresSansProgres;
        double px = Double.NaN, pz;
        double distFenetre = Double.MAX_VALUE;

        Ligne(double tx, double tz, double n) {
            this.tx = tx;
            this.tz = tz;
            this.limite = (int) (n * 40) + 200;
        }

        @Override
        public void reprise() {
            t = 0;
            fenetresSansProgres = 0;
            distFenetre = Double.MAX_VALUE;
            px = Double.NaN;
        }

        @Override
        public boolean tick(Corps c, Commande cmd) {
            double vitesse = Double.isNaN(px) ? 1 : Math.hypot(c.x() - px, c.z() - pz);
            px = c.x();
            pz = c.z();
            double d = Math.hypot(tx - c.x(), tz - c.z());
            if (d < TOLERANCE && vitesse < ARRET) {
                ex = tx;
                ez = tz;
                ey = c.y();
                return true;
            }
            if (itin.eviterVide && !c.vole() && !c.dansEau() && c.auSol() && d > 0.8) {
                double ax = c.x() + (tx - c.x()) / d * 0.8, az = c.z() + (tz - c.z()) / d * 0.8;
                int bx = (int) Math.floor(ax), bz = (int) Math.floor(az), by = (int) Math.floor(c.y() + 0.001);
                if (!c.solide(bx, by, bz) && !c.solide(bx, by - 1, bz) && !c.solide(bx, by - 2, bz)) {
                    bloquer("Vide devant (x " + bx + ", z " + bz + ") : arrêt pour éviter une chute");
                    return false;
                }
            }
            piloter(c, cmd, tx, tz, true);
            if (itin.sauterObstacles && c.collision() && c.auSol() && d > 0.3) cmd.saut = true;
            t++;
            if (t % 20 == 0) {
                if (distFenetre - d < 0.2 && d > 0.3) {
                    if (++fenetresSansProgres >= 3) {
                        bloquer("Obstacle : bloqué en " + pos(c) + ", encore " + Instruction.fmt(Math.round(d * 10) / 10.0) + " bloc(s)");
                        return false;
                    }
                } else {
                    fenetresSansProgres = 0;
                }
                distFenetre = d;
            }
            if (t > limite) {
                bloquer("Déplacement anormalement long : arrêt en " + pos(c));
                return false;
            }
            return false;
        }
    }

    /** Un pas d'escalier : un bloc devant et un niveau plus haut / plus bas. */
    private final class Marche implements Action {
        final double tx, tz, ty;
        int t;
        double px = Double.NaN, pz;

        Marche(double tx, double tz, double ty) {
            this.tx = tx;
            this.tz = tz;
            this.ty = ty;
        }

        @Override
        public void reprise() { t = 0; px = Double.NaN; }

        @Override
        public boolean tick(Corps c, Commande cmd) {
            if (++t > 140) {
                bloquer("Marche impossible à franchir en " + pos(c));
                return false;
            }
            double vitesse = Double.isNaN(px) ? 1 : Math.hypot(c.x() - px, c.z() - pz);
            px = c.x();
            pz = c.z();
            double d = piloter(c, cmd, tx, tz, false);
            if (ty > c.y() + 0.5 && c.auSol()) cmd.saut = true;
            if (d < TOLERANCE && vitesse < ARRET && c.auSol() && Math.abs(c.y() - ty) < 0.1) {
                ex = tx;
                ez = tz;
                ey = c.y();
                return true;
            }
            return false;
        }
    }

    /** Monter / descendre de N blocs : en vol, à l'échelle, dans l'eau, ou par marches d'escalier. */
    private final class Vertical implements Action {
        final boolean haut;
        final double ty;
        final int limite;
        int t;
        Marche marche;

        Vertical(boolean haut, int n, Corps c) {
            this.haut = haut;
            double base = Math.floor(c.y() + 0.001);
            this.ty = haut ? base + n : base - n;
            this.limite = n * 80 + 200;
        }

        @Override
        public void reprise() {
            t = 0;
            if (marche != null) marche.reprise();
        }

        boolean atteint(Corps c) {
            return haut ? c.y() >= ty - 0.02 : c.y() <= ty + 0.02;
        }

        @Override
        public boolean tick(Corps c, Commande cmd) {
            if (++t > limite) {
                bloquer((haut ? "Montée" : "Descente") + " impossible à terminer en " + pos(c));
                return false;
            }
            if (marche != null) {
                if (!marche.tick(c, cmd)) return false;
                marche = null;
                return false; // le prochain tick vérifie si la hauteur est atteinte
            }
            if (atteint(c)) {
                if (c.vole() || c.grimpe() || c.dansEau() || c.auSol()) {
                    ey = c.y();
                    if (!itin.aligner) { ex = c.x(); ez = c.z(); }
                    return true;
                }
                return false; // encore en l'air : on attend d'atterrir
            }
            if (c.vole()) {
                if (haut) cmd.saut = true; else cmd.accroupi = true;
                if (Math.hypot(ex - c.x(), ez - c.z()) > 0.05) piloter(c, cmd, ex, ez, false);
                return false;
            }
            if (c.grimpe()) {
                if (haut) cmd.saut = true; // à la descente on se laisse glisser
                return false;
            }
            if (c.dansEau()) {
                if (haut) cmd.saut = true; else cmd.accroupi = true;
                return false;
            }
            if (!c.auSol()) return false;
            double[] u = dir(cap);
            double nx = ex + u[0], nz = ez + u[1];
            int bx = (int) Math.floor(nx), bz = (int) Math.floor(nz), by = (int) Math.floor(c.y() + 0.001);
            if (haut) {
                if (!c.solide(bx, by, bz)) {
                    bloquer("Impossible de monter ici : il faut une marche d'un bloc devant, une échelle, de l'eau ou voler");
                    return false;
                }
                if (c.solide(bx, by + 1, bz) || c.solide(bx, by + 2, bz)
                        || c.solide((int) Math.floor(c.x()), by + 2, (int) Math.floor(c.z()))) {
                    bloquer("Impossible de monter : marche trop haute ou pas assez de place au-dessus");
                    return false;
                }
                marche = new Marche(nx, nz, by + 1);
            } else {
                if (c.solide(bx, by, bz) || c.solide(bx, by + 1, bz)) {
                    bloquer("Impossible de descendre : passage bloqué devant");
                    return false;
                }
                if (c.solide(bx, by - 1, bz)) {
                    bloquer("Impossible de descendre ici : pas de marche vers le bas devant");
                    return false;
                }
                if (!c.solide(bx, by - 2, bz) && itin.eviterVide) {
                    bloquer("Descente de plus d'un bloc devant : arrêt pour éviter une chute");
                    return false;
                }
                marche = new Marche(nx, nz, by - 1);
            }
            return false;
        }
    }

    private static final class Saut implements Action {
        int phase, t;

        @Override
        public boolean tick(Corps c, Commande cmd) {
            if (++t > 80) return true;
            switch (phase) {
                case 0:
                    if (c.auSol()) { cmd.saut = true; phase = 1; t = 0; }
                    return false;
                case 1:
                    if (!c.auSol()) phase = 2;
                    else if (t > 4) return true; // plafond : saut impossible, on continue
                    return false;
                default:
                    return c.auSol();
            }
        }
    }

    private final class Rotation implements Action {
        final float cible;

        Rotation(double degres) {
            this.cible = cap + (float) degres;
        }

        @Override
        public boolean tick(Corps c, Commande cmd) {
            float diff = (cible - c.yaw()) % 360f;
            if (diff >= 180f) diff -= 360f;
            if (diff < -180f) diff += 360f;
            if (Math.abs(diff) < 0.5f) {
                c.setYaw(cible);
                cap = cible;
                return true;
            }
            c.setYaw(c.yaw() + Math.max(-15f, Math.min(15f, diff)));
            return false;
        }
    }

    private static final class Attente implements Action {
        int restant;

        Attente(int ticks) { this.restant = ticks; }

        @Override
        public boolean tick(Corps c, Commande cmd) {
            return restant-- <= 0;
        }
    }

    // ───────────────────────── texte pour l'interface ─────────────────────────

    public String texteProgression() {
        String tot = Double.isInfinite(total) ? "∞" : String.valueOf((long) total);
        String reps = itin == null ? "" : (itin.repetitions <= 0 ? "∞" : String.valueOf(itin.repetitions));
        String rest = Double.isInfinite(total) ? "∞" : String.valueOf(Math.max(0, (long) total - faites));
        return "Étape " + faites + " / " + tot + "  ·  Répétitions " + repetitionsFaites() + " / " + reps + "  ·  Restantes " + rest;
    }
}
