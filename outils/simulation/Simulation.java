import fr.xnym.pilote.core.*;
import fr.xnym.pilote.core.Instruction.Type;

import java.util.*;

/**
 * Banc d'essai hors Minecraft : un monde de blocs simplifié avec une physique proche de celle du jeu
 * (accélération au sol, friction 0.546, gravité 0.08, saut 0.42, collisions par axe).
 * Lancer : voir outils/simulation/lancer.sh
 */
public class Simulation {

    static final class Monde implements Corps {
        final Set<Long> blocs = new HashSet<>();
        double x, y, z, vx, vy, vz;
        float yaw;
        boolean sol, vol, collisionH;
        boolean saut, accroupi;
        float avant, gauche;
        boolean sprint;
        boolean solParDefaut = true;
        final Set<Long> trous = new HashSet<>();

        static long cle(int x, int y, int z) { return ((long) x & 0xFFFFF) << 40 | ((long) y & 0xFFFFF) << 20 | ((long) z & 0xFFFFF); }

        void poser(int x, int y, int z) { blocs.add(cle(x, y, z)); }
        void trou(int x, int z) { trous.add(cle(x, -1, z)); }

        public boolean solide(int x, int y, int z) {
            if (blocs.contains(cle(x, y, z))) return true;
            return solParDefaut && y == -1 && !trous.contains(cle(x, -1, z));
        }
        public double x() { return x; }
        public double y() { return y; }
        public double z() { return z; }
        public float yaw() { return yaw; }
        public void setYaw(float v) { yaw = v; }
        public boolean auSol() { return sol; }
        public boolean vole() { return vol; }
        public boolean grimpe() { return false; }
        public boolean dansEau() { return false; }
        public boolean collision() { return collisionH; }

        boolean chevauche(double x, double y, double z) {
            double r = 0.3;
            for (int bx = (int) Math.floor(x - r); bx <= (int) Math.floor(x + r - 1e-9); bx++)
                for (int by = (int) Math.floor(y); by <= (int) Math.floor(y + 1.8 - 1e-9); by++)
                    for (int bz = (int) Math.floor(z - r); bz <= (int) Math.floor(z + r - 1e-9); bz++)
                        if (solide(bx, by, bz)) return true;
            return false;
        }

        void tick(Commande c) {
            avant = c == null ? 0 : c.avant;
            gauche = c == null ? 0 : c.gauche;
            saut = c != null && c.saut;
            accroupi = c != null && c.accroupi;
            sprint = c != null && c.sprint;
            double r = Math.toRadians(yaw);
            double l = gauche, f = avant;
            double n = Math.hypot(l, f);
            if (n > 1) { l /= n; f /= n; }
            double acc = sol ? 0.1 * (sprint ? 1.3 : 1) : 0.02;
            if (vol) acc = 0.05;
            vx += (l * Math.cos(r) - f * Math.sin(r)) * acc;
            vz += (f * Math.cos(r) + l * Math.sin(r)) * acc;
            if (vol) {
                vy = saut ? 0.375 : accroupi ? -0.375 : vy * 0.6;
            } else if (saut && sol) {
                vy = 0.42;
            }
            // déplacement par axe avec collisions
            collisionH = false;
            double ny = y + vy;
            if (chevauche(x, ny, z)) {
                if (vy < 0) { ny = Math.floor(y + vy) + 1; if (chevauche(x, ny, z)) ny = y; }
                else ny = y;
                sol = vy < 0;
                vy = 0;
            } else {
                sol = false;
            }
            y = ny;
            double nx = x + vx;
            if (chevauche(x, y, z) || chevauche(nx, y, z)) {
                // marche automatique de 0.6 comme en jeu
                if (sol && !chevauche(nx, y + 0.6, z) && trouverSol(nx, z)) { x = nx; y = Math.floor(y + 0.6); }
                else { vx = 0; collisionH = true; }
            } else x = nx;
            double nz = z + vz;
            if (chevauche(x, y, nz)) {
                if (sol && !chevauche(x, y + 0.6, nz) && trouverSol(x, nz)) { z = nz; y = Math.floor(y + 0.6); }
                else { vz = 0; collisionH = true; }
            } else z = nz;
            double fr = sol ? 0.546 : 0.91;
            vx *= fr;
            vz *= fr;
            if (!vol) vy = (vy - 0.08) * 0.98;
            if (y < -40) throw new IllegalStateException("tombé dans le vide");
        }

        boolean trouverSol(double nx, double nz) {
            return solide((int) Math.floor(nx), (int) Math.floor(y + 0.6) - 1, (int) Math.floor(nz)) || true;
        }
    }

    static int echecs = 0;

    static void verifier(boolean ok, String quoi) {
        System.out.println((ok ? "  OK   " : "  ÉCHEC ") + quoi);
        if (!ok) echecs++;
    }

    static int lancer(Monde m, Executeur e, int maxTicks) {
        int t = 0;
        while (t < maxTicks && e.etat() == Executeur.Etat.ACTIF) {
            m.tick(e.tick(m));
            t++;
        }
        // laisser le joueur s'arrêter
        for (int k = 0; k < 20; k++) m.tick(null);
        return t;
    }

    static Monde monde(double x, double z, float yaw) {
        Monde m = new Monde();
        m.x = x; m.y = 0; m.z = z; m.yaw = yaw; m.sol = true;
        return m;
    }

    static Instruction ins(Type t, double v) { return new Instruction(t, v); }

    public static void main(String[] a) {
        // 1. Exemple du cahier des charges, sans le « monter » (terrain plat), 5 répétitions
        {
            System.out.println("Test 1 : séquence + 5 répétitions, terrain plat, regard vers le sud (yaw 0 = +z)");
            Itineraire it = new Itineraire("t1");
            it.repetitions = 5;
            it.instructions.add(ins(Type.AVANCER, 15));
            it.instructions.add(ins(Type.DROITE, 4));
            it.instructions.add(ins(Type.AVANCER, 8));
            it.instructions.add(ins(Type.GAUCHE, 6));
            it.instructions.add(ins(Type.RECULER, 2));
            Monde m = monde(0.5, 0.5, 3f); // légèrement de travers : doit être réaligné à 0°
            Executeur e = new Executeur();
            e.demarrer(it, null, null);
            int t = lancer(m, e, 200000);
            // par passage : z += 15+8-2 = 21 ; droite (yaw 0) = -x : x += -4 + 6 = +2
            double ax = 0.5 + 5 * 2, az = 0.5 + 5 * 21;
            verifier(e.etat() == Executeur.Etat.TERMINE, "terminé (" + e.etat().nom + " " + e.message() + ") en " + t + " ticks");
            verifier(Math.abs(m.x - ax) < 0.15 && Math.abs(m.z - az) < 0.15,
                    String.format("position finale %.3f, %.3f (attendue %.1f, %.1f)", m.x, m.z, ax, az));
            verifier(e.repetitionsFaites() == 5, "5 répétitions comptées (" + e.repetitionsFaites() + ")");
            verifier(e.faites() == 25 && e.total() == 25, "25 étapes / 25 (" + e.faites() + " / " + e.total() + ")");
        }
        // 2. Boucles imbriquées + rotation + attente
        {
            System.out.println("Test 2 : boucle ×4 { avancer 3 ; tourner 90° } (un carré) dans une boucle ×2, avec attente");
            Itineraire it = new Itineraire("t2");
            Instruction ext = ins(Type.BOUCLE, 2);
            Instruction carre = ins(Type.BOUCLE, 4);
            carre.enfants.add(ins(Type.AVANCER, 3));
            carre.enfants.add(ins(Type.TOURNER, 90));
            ext.enfants.add(carre);
            ext.enfants.add(ins(Type.ATTENDRE, 0.5));
            it.instructions.add(ext);
            Monde m = monde(10.5, 10.5, 0f);
            Executeur e = new Executeur();
            e.demarrer(it, null, null);
            int t = lancer(m, e, 100000);
            verifier(e.etat() == Executeur.Etat.TERMINE, "terminé en " + t + " ticks");
            verifier(Math.abs(m.x - 10.5) < 0.15 && Math.abs(m.z - 10.5) < 0.15, String.format("revenu au départ : %.3f, %.3f", m.x, m.z));
            float yawNorm = ((m.yaw % 360) + 360) % 360;
            verifier(Math.abs(yawNorm) < 0.01 || Math.abs(yawNorm - 360) < 0.01, "orientation revenue à 0° (" + m.yaw + ")");
            verifier(e.faites() == 18 && e.total() == 18, "18 étapes (" + e.faites() + " / " + e.total() + ")");
        }
        // 3. Obstacle infranchissable : doit se bloquer, pas continuer
        {
            System.out.println("Test 3 : mur de 2 blocs sur le chemin");
            Itineraire it = new Itineraire("t3");
            it.instructions.add(ins(Type.AVANCER, 10));
            it.instructions.add(ins(Type.DROITE, 3));
            Monde m = monde(0.5, 0.5, 0f);
            for (int x = -3; x <= 3; x++) { m.poser(x, 0, 5); m.poser(x, 1, 5); }
            Executeur e = new Executeur();
            e.demarrer(it, null, null);
            lancer(m, e, 5000);
            verifier(e.etat() == Executeur.Etat.BLOQUE, "état Bloqué : " + e.message());
            verifier(m.z < 5 && e.courante() == null || m.z < 5, String.format("arrêté devant le mur (z=%.2f)", m.z));
            System.out.println("  … on enlève le mur et on reprend");
            m.blocs.clear();
            e.reprendre();
            lancer(m, e, 5000);
            verifier(e.etat() == Executeur.Etat.TERMINE, "reprise puis terminé");
            verifier(Math.abs(m.x - (0.5 - 3)) < 0.15 && Math.abs(m.z - 10.5) < 0.15, String.format("position %.3f, %.3f", m.x, m.z));
        }
        // 4. Obstacle d'un bloc : sauté automatiquement
        {
            System.out.println("Test 4 : obstacle d'un bloc (sauté) puis précision");
            Itineraire it = new Itineraire("t4");
            it.instructions.add(ins(Type.AVANCER, 8));
            Monde m = monde(0.5, 0.5, 0f);
            m.poser(0, 0, 4);
            Executeur e = new Executeur();
            e.demarrer(it, null, null);
            lancer(m, e, 5000);
            verifier(e.etat() == Executeur.Etat.TERMINE, "terminé : " + e.etat().nom + " " + e.message());
            verifier(Math.abs(m.z - 8.5) < 0.15, String.format("z final %.3f (8.5 attendu)", m.z));
        }
        // 5. Vide devant
        {
            System.out.println("Test 5 : trou devant");
            Itineraire it = new Itineraire("t5");
            it.instructions.add(ins(Type.AVANCER, 6));
            Monde m = monde(0.5, 0.5, 0f);
            m.trou(0, 3);
            Executeur e = new Executeur();
            e.demarrer(it, null, null);
            lancer(m, e, 5000);
            verifier(e.etat() == Executeur.Etat.BLOQUE && e.message().startsWith("Vide"), "bloqué : " + e.message());
            verifier(m.y > -0.01, "pas tombé (y=" + m.y + ")");
        }
        // 6. Monter par marches d'escalier, puis descendre
        {
            System.out.println("Test 6 : monter 3 marches puis descendre 2");
            Itineraire it = new Itineraire("t6");
            it.instructions.add(ins(Type.MONTER, 3));
            it.instructions.add(ins(Type.AVANCER, 2));
            it.instructions.add(ins(Type.DESCENDRE, 2));
            Monde m = monde(0.5, 0.5, 0f);
            // escalier montant vers +z : z=1 hauteur 1, z=2 hauteur 2, z=3..5 hauteur 3, puis z=6 hauteur 2, z=7 hauteur 1
            int[] h = {0, 1, 2, 3, 3, 3, 2, 1, 0, 0};
            for (int z = 0; z < h.length; z++) for (int y = 0; y < h[z]; y++) for (int x = -1; x <= 1; x++) m.poser(x, y, z);
            Executeur e = new Executeur();
            e.demarrer(it, null, null);
            lancer(m, e, 5000);
            verifier(e.etat() == Executeur.Etat.TERMINE, "terminé : " + e.etat().nom + " " + e.message());
            verifier(Math.abs(m.z - 7.5) < 0.15 && Math.abs(m.y - 1) < 0.05, String.format("arrivé en z=%.3f y=%.3f (7.5 / 1 attendus)", m.z, m.y));
        }
        // 7. Vol : monter 5 en volant
        {
            System.out.println("Test 7 : en vol, monter 5 puis avancer 3");
            Itineraire it = new Itineraire("t7");
            it.instructions.add(ins(Type.MONTER, 5));
            it.instructions.add(ins(Type.AVANCER, 3));
            Monde m = monde(0.5, 0.5, 0f);
            m.vol = true;
            Executeur e = new Executeur();
            e.demarrer(it, null, null);
            lancer(m, e, 5000);
            verifier(e.etat() == Executeur.Etat.TERMINE, "terminé");
            verifier(m.y >= 4.95 && Math.abs(m.z - 3.5) < 0.15, String.format("y=%.2f z=%.3f", m.y, m.z));
        }
        // 8. Pause / reprise au milieu d'un déplacement
        {
            System.out.println("Test 8 : pause au milieu, le joueur est poussé, puis reprise");
            Itineraire it = new Itineraire("t8");
            it.instructions.add(ins(Type.AVANCER, 12));
            Monde m = monde(0.5, 0.5, 0f);
            Executeur e = new Executeur();
            e.demarrer(it, null, null);
            for (int t = 0; t < 30; t++) m.tick(e.tick(m));
            e.pause();
            verifier(e.tick(m) == null, "en pause : le mod ne pilote plus");
            m.x += 1.3; // le joueur se fait pousser pendant la pause
            for (int t = 0; t < 20; t++) m.tick(e.tick(m));
            e.reprendre();
            lancer(m, e, 5000);
            verifier(e.etat() == Executeur.Etat.TERMINE && Math.abs(m.x - 0.5) < 0.15 && Math.abs(m.z - 12.5) < 0.15,
                    String.format("revenu sur la trajectoire prévue : %.3f, %.3f", m.x, m.z));
        }
        // 9. Si + appel d'itinéraire + boucle infinie arrêtée à la main + départ depuis une instruction
        {
            System.out.println("Test 9 : Si, Appeler, boucle infinie, départ depuis la 2e instruction");
            Bibliotheque b = new Bibliotheque();
            Itineraire sous = new Itineraire("Petit pas");
            sous.instructions.add(ins(Type.AVANCER, 1));
            b.itineraires.add(sous);
            Itineraire it = new Itineraire("t9");
            it.instructions.add(ins(Type.RECULER, 50)); // sautée car on part de la 2e
            Instruction infini = ins(Type.BOUCLE, 0);
            Instruction si = ins(Type.SI, 0);
            si.condition = Instruction.Condition.RIEN_DEVANT;
            Instruction app = ins(Type.APPELER, 0);
            app.texte = "petit pas";
            si.enfants.add(app);
            infini.enfants.add(si);
            infini.enfants.add(ins(Type.ATTENDRE, 0.1));
            it.instructions.add(infini);
            Monde m = monde(0.5, 0.5, 0f);
            for (int x = -2; x <= 2; x++) { m.poser(x, 0, 6); m.poser(x, 1, 6); }
            b.itineraires.add(it);
            Executeur e = new Executeur();
            e.demarrer(it, b::trouver, List.of(1));
            for (int t = 0; t < 1500; t++) m.tick(e.tick(m));
            verifier(e.etat() == Executeur.Etat.ACTIF, "boucle infinie toujours active");
            verifier(Math.abs(m.z - 5.5) < 0.15, String.format("avance pas à pas jusqu'au mur puis s'arrête d'avancer (z=%.3f)", m.z));
            verifier(Double.isInfinite(e.total()), "total infini");
            e.arreter("Arrêté par le joueur");
            verifier(e.etat() == Executeur.Etat.ARRETE && e.tick(m) == null, "arrêt manuel");
        }
        // 10. Sauvegarde JSON aller-retour
        {
            System.out.println("Test 10 : sauvegarde / rechargement");
            Bibliotheque b = new Bibliotheque();
            b.itineraires.add(Bibliotheque.exemple());
            Itineraire it = new Itineraire("Spécial \"guillemets\" é");
            Instruction bo = ins(Type.BOUCLE, 0);
            Instruction at = ins(Type.ATTENDRE, 1.5);
            at.valeur2 = 2;
            bo.enfants.add(at);
            Instruction si = ins(Type.SI, 64);
            si.condition = Instruction.Condition.Y_SUP;
            bo.enfants.add(si);
            it.instructions.add(bo);
            it.sprint = true;
            it.delai = 0.25;
            b.itineraires.add(it);
            String j = b.versJson();
            Bibliotheque r = Bibliotheque.depuisJson(j);
            verifier(r.versJson().equals(j), "identique après rechargement");
            verifier(r.itineraires.get(1).instructions.get(0).enfants.get(1).condition == Instruction.Condition.Y_SUP, "condition conservée");
        }
        System.out.println(echecs == 0 ? "\nTOUS LES TESTS PASSENT" : "\n" + echecs + " ÉCHEC(S)");
        System.exit(echecs == 0 ? 0 : 1);
    }
}
