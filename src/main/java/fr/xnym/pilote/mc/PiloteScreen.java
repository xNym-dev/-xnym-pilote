package fr.xnym.pilote.mc;

import fr.xnym.pilote.core.Bibliotheque;
import fr.xnym.pilote.core.Executeur;
import fr.xnym.pilote.core.Instruction;
import fr.xnym.pilote.core.Instruction.Type;
import fr.xnym.pilote.core.Itineraire;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import org.lwjgl.glfw.GLFW;

/** Le menu du mod (flèche du haut). Ne met pas le jeu en pause : l'automatisation continue derrière. */
public final class PiloteScreen extends Screen {
    static final int VIOLET = 0xFF9B59FF, FOND = 0xC0101018, BORD = 0xFF3A2A5A, SURVOL = 0x40FFFFFF;
    static final int BLANC = 0xFFFFFFFF, GRIS = 0xFFAAAAAA, VERT = 0xFF55FF55, ROUGE = 0xFFFF5555, JAUNE = 0xFFFFDD55;
    private static final int LIGNE = 12;

    // gardés entre deux ouvertures
    private static int selItin;
    private static Instruction selection;
    private static int defil;

    private record Rangee(Instruction ins, int prof, List<Integer> chemin) {}

    private record Position(List<Instruction> liste, int index, Instruction parent, List<Instruction> listeParent, int indexParent) {}

    private record Etiquette(String texte, int x, int y, int couleur) {}

    private final List<Rangee> rangees = new ArrayList<>();
    private final List<Etiquette> etiquettes = new ArrayList<>();
    private int xG, wG, xM, wM, xD, wD, haut, bas, finListeG;
    private boolean sale;
    /** Reconstruire l'interface au prochain tick (jamais pendant un clic : la liste des widgets est en cours de parcours). */
    private boolean aReconstruire;
    private int attenteSauvegarde;
    private Button bPause, bDepuis;
    /** Détection directe des clics : certains mods (OneConfig) interceptent ceux qui tombent sur leurs HUD. */
    private boolean clicRecu;
    private boolean appuiPrecedent = true;

    public PiloteScreen() {
        super(Component.literal("xNym Pilote"));
    }

    private static Bibliotheque biblio() {
        return PiloteClient.biblio();
    }

    private static Itineraire itin() {
        List<Itineraire> l = biblio().itineraires;
        if (l.isEmpty()) l.add(new Itineraire("Itinéraire 1"));
        selItin = Math.max(0, Math.min(selItin, l.size() - 1));
        return l.get(selItin);
    }

    private static Executeur exec() {
        return PiloteClient.EXEC;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ───────────────────────── construction ─────────────────────────

    @Override
    protected void init() {
        etiquettes.clear();
        xG = 6;
        wG = Math.max(92, Math.min(130, width / 5));
        wD = Math.max(152, Math.min(190, width / 4));
        xD = width - wD - 6;
        xM = xG + wG + 6;
        wM = xD - 6 - xM;
        haut = 38;
        bas = height - 24;
        reconstruireRangees();
        if (selection != null && trouver(selection) == null) selection = null;

        // ── colonne gauche : itinéraires ──
        int yb = bas - 4 - 18 * 2;
        finListeG = yb - 4;
        EditBox nom = new EditBox(font, xG, yb, wG, 16, Component.literal("Nom"));
        nom.setMaxLength(40);
        nom.setValue(itin().nom);
        nom.setResponder(s -> {
            if (!s.isBlank()) {
                itin().nom = s.trim();
                sale = true;
            }
        });
        addRenderableWidget(nom);
        int bw = (wG - 4) / 3;
        addRenderableWidget(bouton("+", xG, yb + 18, bw, () -> {
            biblio().itineraires.add(new Itineraire(nomLibre("Itinéraire")));
            selItin = biblio().itineraires.size() - 1;
            selection = null;
            defil = 0;
            changement(false);
        }));
        addRenderableWidget(bouton("Copier", xG + bw + 2, yb + 18, bw, () -> {
            Itineraire c = itin().copie();
            c.nom = nomLibre(c.nom);
            biblio().itineraires.add(selItin + 1, c);
            selItin++;
            selection = null;
            changement(false);
        }));
        addRenderableWidget(bouton("Suppr.", xG + 2 * (bw + 2), yb + 18, wG - 2 * (bw + 2), () -> {
            if (exec().enCours() && exec().itineraire() == itin()) exec().arreter("Itinéraire supprimé");
            biblio().itineraires.remove(selItin);
            if (selItin > 0) selItin--;
            selection = null;
            defil = 0;
            changement(false);
        }));

        // ── colonne droite : instruction sélectionnée ──
        int x = xD, y = haut + 12, w = wD;
        Instruction s = selection;
        if (s != null) {
            addRenderableWidget(bouton("<", x, y, 16, () -> changerType(-1)));
            addRenderableWidget(bouton(s.type.nom, x + 18, y, w - 36, () -> changerType(1)));
            addRenderableWidget(bouton(">", x + w - 16, y, 16, () -> changerType(1)));
            y += 18;
            if (s.type.unite != null || (s.type == Type.SI && s.condition.avecValeur())) {
                String lab = s.type == Type.SI ? "Valeur de Y" : s.type.unite;
                etiquettes.add(new Etiquette(lab + " :", x, y + 4, GRIS));
                addRenderableWidget(nombre(x + w - 60, y, 60, s.valeur, v -> s.valeur = v));
            }
            y += 18;
            switch (s.type) {
                case ATTENDRE -> {
                    etiquettes.add(new Etiquette("Aléatoire + (s) :", x, y + 4, GRIS));
                    addRenderableWidget(nombre(x + w - 60, y, 60, s.valeur2, v -> s.valeur2 = Math.max(0, v)));
                }
                case SI -> addRenderableWidget(bouton("Condition : " + s.condition.nom, x, y, w, () -> {
                    Instruction.Condition[] cs = Instruction.Condition.values();
                    s.condition = cs[(s.condition.ordinal() + 1) % cs.length];
                    sale = true;
                    aReconstruire = true;
                }));
                case APPELER, POINT -> {
                    etiquettes.add(new Etiquette(s.type == Type.APPELER ? "Nom :" : "Repère :", x, y + 4, GRIS));
                    EditBox t = new EditBox(font, x + 46, y, w - 46, 16, Component.literal("Texte"));
                    t.setMaxLength(40);
                    t.setValue(s.texte);
                    t.setResponder(v -> {
                        s.texte = v;
                        sale = true;
                    });
                    addRenderableWidget(t);
                }
                default -> { }
            }
            y += 18;
            int hw = (w - 2) / 2;
            addRenderableWidget(bouton("+ Après", x, y, hw, () -> ajouter(false)));
            Button dedans = bouton("+ Dedans", x + hw + 2, y, w - hw - 2, () -> ajouter(true));
            dedans.active = s.type.conteneur;
            addRenderableWidget(dedans);
            y += 18;
            int qw = (w - 6) / 4;
            addRenderableWidget(bouton("↑", x, y, qw, () -> deplacer(-1)));
            addRenderableWidget(bouton("↓", x + qw + 2, y, qw, () -> deplacer(1)));
            addRenderableWidget(bouton("Copier", x + 2 * (qw + 2), y, qw, this::copier));
            addRenderableWidget(bouton("Suppr.", x + 3 * (qw + 2), y, w - 3 * (qw + 2), this::supprimer));
        } else {
            etiquettes.add(new Etiquette("Clique une instruction", x, y + 4, GRIS));
            etiquettes.add(new Etiquette("pour la modifier.", x, y + 16, GRIS));
            addRenderableWidget(bouton("+ Ajouter une instruction", x, y + 36, w, () -> ajouter(false)));
        }

        // ── colonne droite : réglages de l'itinéraire ──
        Itineraire it = itin();
        y = haut + 12 + 18 * 5 + 14;
        etiquettes.add(new Etiquette("Réglages de l'itinéraire", x, y - 11, VIOLET));
        etiquettes.add(new Etiquette("Répétitions (0 = ∞) :", x, y + 4, GRIS));
        addRenderableWidget(nombre(x + w - 44, y, 44, it.repetitions, v -> it.repetitions = (int) Math.max(0, Math.round(v))));
        y += 18;
        int hw = (w - 2) / 2;
        addRenderableWidget(interrupteur("Sprint", x, y, hw, () -> it.sprint, v -> it.sprint = v));
        addRenderableWidget(interrupteur("Aligner", x + hw + 2, y, w - hw - 2, () -> it.aligner, v -> it.aligner = v));
        y += 18;
        addRenderableWidget(interrupteur("Anti-vide", x, y, hw, () -> it.eviterVide, v -> it.eviterVide = v));
        addRenderableWidget(interrupteur("Auto-saut", x + hw + 2, y, w - hw - 2, () -> it.sauterObstacles, v -> it.sauterObstacles = v));
        y += 18;
        etiquettes.add(new Etiquette("Pause entre instr. (s) :", x, y + 4, GRIS));
        addRenderableWidget(nombre(x + w - 44, y, 44, it.delai, v -> it.delai = Math.max(0, v)));

        // ── barre du bas ──
        int n = 6, by = bas + 3, bwb = (width - 12 - (n - 1) * 3) / n;
        int bx = 6;
        addRenderableWidget(bouton("▶ Lancer", bx, by, bwb, () -> lancer(null)));
        bx += bwb + 3;
        bDepuis = bouton("▶ Depuis la sélection", bx, by, bwb, () -> {
            Rangee r = rangeeDe(selection);
            if (r != null) lancer(r.chemin());
        });
        addRenderableWidget(bDepuis);
        bx += bwb + 3;
        bPause = bouton("Pause", bx, by, bwb, () -> {
            if (exec().etat() == Executeur.Etat.ACTIF) exec().pause();
            else exec().reprendre();
        });
        addRenderableWidget(bPause);
        bx += bwb + 3;
        addRenderableWidget(bouton("■ Arrêter", bx, by, bwb, () -> exec().arreter("Arrêté par le joueur")));
        bx += bwb + 3;
        addRenderableWidget(bouton("Passer l'étape", bx, by, bwb, () -> exec().passer()));
        bx += bwb + 3;
        addRenderableWidget(bouton("Fermer", bx, by, width - 6 - bx, this::onClose));
        majBoutons();
    }

    private Button bouton(String texte, int x, int y, int w, Runnable action) {
        return Button.builder(Component.literal(texte), b -> {
            PiloteClient.LOG.info("[xNym Pilote] DEBUG bouton « {} » sélection={}", texte, selection == null ? "aucune" : selection.decrire());
            try {
                action.run();
            } catch (RuntimeException e) {
                PiloteClient.LOG.error("[xNym Pilote] erreur sur le bouton « {} »", texte, e);
            }
        }).bounds(x, y, w, 16).build();
    }

    private interface Lecture {
        boolean get();
    }

    private Button interrupteur(String nom, int x, int y, int w, Lecture lire, Consumer<Boolean> ecrire) {
        Button[] ref = new Button[1];
        ref[0] = Button.builder(Component.literal(nom + " : " + (lire.get() ? "oui" : "non")), b -> {
            ecrire.accept(!lire.get());
            b.setMessage(Component.literal(nom + " : " + (lire.get() ? "oui" : "non")));
            sale = true;
        }).bounds(x, y, w, 16).build();
        return ref[0];
    }

    private EditBox nombre(int x, int y, int w, double valeur, Consumer<Double> ecrire) {
        EditBox e = new EditBox(font, x, y, w, 16, Component.literal("Nombre"));
        e.setMaxLength(8);
        e.setValue(Instruction.fmt(valeur));
        e.setFilter(t -> t.matches("-?[0-9]*([.,][0-9]*)?"));
        e.setResponder(t -> {
            try {
                if (!t.isEmpty() && !t.equals("-")) {
                    ecrire.accept(Double.parseDouble(t.replace(',', '.')));
                    sale = true;
                }
            } catch (NumberFormatException ignore) {
                // saisie incomplète
            }
        });
        return e;
    }

    private String nomLibre(String base) {
        String b = base.replaceAll(" \\d+$", "");
        for (int i = 1; ; i++) {
            String n = b + " " + i;
            if (biblio().trouver(n) == null) return n;
        }
    }

    // ───────────────────────── arbre d'instructions ─────────────────────────

    private void reconstruireRangees() {
        rangees.clear();
        ajouterRangees(itin().instructions, 0, new ArrayList<>());
        int max = Math.max(0, rangees.size() - lignesVisibles());
        defil = Math.max(0, Math.min(defil, max));
    }

    private void ajouterRangees(List<Instruction> l, int prof, List<Integer> chemin) {
        for (int i = 0; i < l.size(); i++) {
            List<Integer> c = new ArrayList<>(chemin);
            c.add(i);
            Instruction ins = l.get(i);
            rangees.add(new Rangee(ins, prof, c));
            if (ins.type.conteneur && prof < 12) ajouterRangees(ins.enfants, prof + 1, c);
        }
    }

    private int lignesVisibles() {
        return Math.max(1, (bas - 4 - (haut + 14)) / LIGNE);
    }

    private Rangee rangeeDe(Instruction ins) {
        for (Rangee r : rangees) if (r.ins() == ins) return r;
        return null;
    }

    private Position trouver(Instruction cible) {
        return trouver(itin().instructions, cible, null, null, -1);
    }

    private Position trouver(List<Instruction> l, Instruction cible, Instruction parent, List<Instruction> lp, int ip) {
        for (int i = 0; i < l.size(); i++) {
            Instruction x = l.get(i);
            if (x == cible) return new Position(l, i, parent, lp, ip);
            Position p = trouver(x.enfants, cible, x, l, i);
            if (p != null) return p;
        }
        return null;
    }

    /** Une modification de structure arrête l'itinéraire s'il est en cours (les valeurs, elles, changent en direct). */
    private void changement(boolean structure) {
        if (structure && exec().enCours() && exec().itineraire() == itin()) {
            exec().arreter("Itinéraire modifié : arrêté (relance-le)");
        }
        sale = true;
        aReconstruire = true;
    }

    private void ajouter(boolean dedans) {
        Instruction n = new Instruction(Type.AVANCER, 1);
        if (selection == null) {
            itin().instructions.add(n);
        } else if (dedans && selection.type.conteneur) {
            selection.enfants.add(n);
        } else {
            Position p = trouver(selection);
            if (p == null) itin().instructions.add(n);
            else p.liste().add(p.index() + 1, n);
        }
        selection = n;
        changement(true);
        reconstruireRangees();
        Rangee r = rangeeDe(n);
        if (r != null) {
            int i = rangees.indexOf(r);
            if (i >= defil + lignesVisibles()) defil = i - lignesVisibles() + 1;
        }
    }

    private void deplacer(int sens) {
        Position p = trouver(selection);
        if (p == null) return;
        int j = p.index() + sens;
        if (j >= 0 && j < p.liste().size()) {
            Collections.swap(p.liste(), p.index(), j);
        } else if (p.parent() != null) {
            // sort de la boucle / du « Si »
            p.liste().remove(p.index());
            p.listeParent().add(sens < 0 ? p.indexParent() : p.indexParent() + 1, selection);
        } else {
            return;
        }
        changement(true);
    }

    private void copier() {
        Position p = trouver(selection);
        if (p == null) return;
        Instruction c = selection.copie();
        p.liste().add(p.index() + 1, c);
        selection = c;
        changement(true);
    }

    private void supprimer() {
        Position p = trouver(selection);
        PiloteClient.LOG.info("[xNym Pilote] DEBUG supprimer : trouvée={}", p != null);
        if (p == null) return;
        p.liste().remove(p.index());
        if (p.liste().isEmpty()) selection = p.parent();
        else selection = p.liste().get(Math.min(p.index(), p.liste().size() - 1));
        changement(true);
    }

    private void changerType(int sens) {
        Instruction s = selection;
        if (s == null) return;
        Type[] t = Type.values();
        Type nt = t[Math.floorMod(s.type.ordinal() + sens, t.length)];
        boolean structure = false;
        if (!nt.conteneur && !s.enfants.isEmpty()) {
            // les instructions contenues remontent juste après, rien n'est perdu
            Position p = trouver(s);
            if (p != null) p.liste().addAll(p.index() + 1, s.enfants);
            s.enfants.clear();
            structure = true;
        }
        s.type = nt;
        s.valeur = nt.defaut;
        if (nt == Type.APPELER && s.texte.isBlank()) {
            for (Itineraire i : biblio().itineraires) {
                if (i != itin()) { s.texte = i.nom; break; }
            }
        }
        changement(structure);
    }

    private void lancer(List<Integer> chemin) {
        if (itin().instructions.isEmpty()) return;
        sauvegarderSiBesoin();
        exec().demarrer(itin(), PiloteClient::trouver, chemin);
    }

    // ───────────────────────── interactions ─────────────────────────

    @Override
    public boolean mouseClicked(double mx, double my, int bouton) {
        clicRecu = true;
        PiloteClient.LOG.info("[xNym Pilote] DEBUG clic {} {} -> {}", (int) mx, (int) my,
                getChildAt(mx, my).map(c -> c instanceof net.minecraft.client.gui.components.AbstractWidget w
                        ? w.getMessage().getString() + " @" + w.getX() + "," + w.getY() + " " + w.getWidth() + "x" + w.getHeight() + " actif=" + w.active
                        : c.getClass().getSimpleName()).orElse("rien"));
        if (super.mouseClicked(mx, my, bouton)) return true;
        // liste des itinéraires
        if (mx >= xG && mx < xG + wG && my >= haut + 12 && my < finListeG) {
            int i = (int) ((my - (haut + 12)) / LIGNE);
            if (i >= 0 && i < biblio().itineraires.size()) {
                if (i != selItin) {
                    selItin = i;
                    selection = null;
                    defil = 0;
                    aReconstruire = true;
                }
                return true;
            }
        }
        // liste des instructions
        if (mx >= xM && mx < xM + wM && my >= haut + 14 && my < bas - 4) {
            int i = (int) ((my - (haut + 14)) / LIGNE) + defil;
            selection = i >= 0 && i < rangees.size() ? rangees.get(i).ins() : null;
            aReconstruire = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (mx >= xM && mx < xM + wM) {
            int max = Math.max(0, rangees.size() - lignesVisibles());
            defil = Math.max(0, Math.min(max, defil - (int) Math.signum(sy)));
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (PiloteClient.touche().matches(key, scan) && !(getFocused() instanceof EditBox)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    private void majBoutons() {
        if (bPause != null) {
            Executeur.Etat e = exec().etat();
            bPause.setMessage(Component.literal(e == Executeur.Etat.PAUSE || e == Executeur.Etat.BLOQUE ? "▶ Reprendre" : "Pause"));
            bPause.active = exec().enCours();
        }
        if (bDepuis != null) bDepuis.active = selection != null;
    }

    @Override
    public void tick() {
        super.tick();
        if (aReconstruire) {
            aReconstruire = false;
            rebuildWidgets();
        }
        majBoutons();
        if (sale && ++attenteSauvegarde >= 20) sauvegarderSiBesoin();
    }

    private void sauvegarderSiBesoin() {
        if (sale) {
            PiloteClient.sauvegarder();
            sale = false;
        }
        attenteSauvegarde = 0;
    }

    @Override
    public void removed() {
        sauvegarderSiBesoin();
        super.removed();
    }

    // ───────────────────────── dessin ─────────────────────────

    private static void cadre(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, BORD);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, FOND);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        g.fill(0, 0, width, haut - 4, FOND);
        g.fill(0, haut - 4, width, haut - 3, VIOLET);
        cadre(g, xG, haut, wG, bas - 4 - haut);
        cadre(g, xM, haut, wM, bas - 4 - haut);
        cadre(g, xD, haut, wD, bas - 4 - haut);
    }

    /**
     * Si un appui du bouton gauche n'est pas arrivé jusqu'au menu par la voie normale (intercepté par
     * un autre mod), on le traite ici en lisant directement l'état de la souris.
     */
    private void sonderClic() {
        long fenetre = minecraft.getWindow().getWindow();
        boolean appui = GLFW.glfwGetMouseButton(fenetre, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (appui && !appuiPrecedent) PiloteClient.LOG.info("[xNym Pilote] DEBUG appui détecté, déjà reçu={}", clicRecu);
        if (appui && !appuiPrecedent && !clicRecu) {
            double[] cx = new double[1], cy = new double[1];
            GLFW.glfwGetCursorPos(fenetre, cx, cy);
            var w = minecraft.getWindow();
            mouseClicked(cx[0] * w.getGuiScaledWidth() / Math.max(1, w.getScreenWidth()),
                    cy[0] * w.getGuiScaledHeight() / Math.max(1, w.getScreenHeight()), 0);
        }
        if (!appui) clicRecu = false;
        appuiPrecedent = appui;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        sonderClic();
        super.render(g, mx, my, pt);
        reconstruireRangees(); // l'exécution peut avancer pendant que le menu est ouvert
        Executeur e = exec();

        // ── en-tête : état ──
        Executeur.Etat etat = e.etat();
        int couleur = switch (etat) {
            case ACTIF -> VERT;
            case PAUSE -> JAUNE;
            case BLOQUE, ARRETE -> ROUGE;
            default -> GRIS;
        };
        int x = g.drawString(font, "xNym Pilote", 8, 5, VIOLET);
        x = g.drawString(font, "   État : ", x, 5, GRIS);
        x = g.drawString(font, etat.nom, x, 5, couleur);
        if (e.itineraire() != null && etat != Executeur.Etat.ATTENTE) g.drawString(font, "  ·  " + e.itineraire().nom, x, 5, BLANC);
        String l2;
        int c2 = BLANC;
        if (!e.message().isEmpty()) {
            l2 = e.message();
            c2 = etat == Executeur.Etat.TERMINE ? VERT : ROUGE;
        } else if (e.courante() != null) {
            l2 = "En cours : " + e.courante().decrire();
        } else {
            l2 = "Choisis un itinéraire puis ▶ Lancer. Tu peux faire Alt+Tab : le personnage continue.";
            c2 = GRIS;
        }
        g.drawString(font, font.plainSubstrByWidth(l2, width - 16), 8, 15, c2);
        if (e.enCours() || etat == Executeur.Etat.TERMINE) {
            String l3 = e.texteProgression() + (e.dernierPoint().isEmpty() ? "" : "  ·  Repère : " + e.dernierPoint());
            g.drawString(font, font.plainSubstrByWidth(l3, width - 16), 8, 25, GRIS);
        }

        // ── colonne gauche ──
        g.drawString(font, "Itinéraires", xG, haut + 1, VIOLET);
        List<Itineraire> its = biblio().itineraires;
        for (int i = 0; i < its.size(); i++) {
            int y = haut + 12 + i * LIGNE;
            if (y + LIGNE > finListeG) break;
            Itineraire it = its.get(i);
            boolean survol = mx >= xG && mx < xG + wG && my >= y && my < y + LIGNE;
            if (i == selItin) g.fill(xG, y, xG + wG, y + LIGNE, 0x809B59FF);
            else if (survol) g.fill(xG, y, xG + wG, y + LIGNE, SURVOL);
            boolean tourne = e.enCours() && e.itineraire() == it;
            String t = (tourne ? "▶ " : "") + it.nom;
            g.drawString(font, font.plainSubstrByWidth(t, wG - 4), xG + 2, y + 2, tourne ? VERT : BLANC);
        }

        // ── colonne du milieu ──
        g.drawString(font, font.plainSubstrByWidth("Instructions de « " + itin().nom + " »", wM), xM, haut + 1, VIOLET);
        int y0 = haut + 14;
        int vis = lignesVisibles();
        if (rangees.isEmpty()) {
            g.drawString(font, "Aucune instruction : « + Ajouter » à droite.", xM + 2, y0 + 2, GRIS);
        }
        boolean tourneIci = e.enCours() && e.itineraire() == itin();
        for (int i = 0; i < vis && i + defil < rangees.size(); i++) {
            Rangee r = rangees.get(i + defil);
            int y = y0 + i * LIGNE;
            boolean survol = mx >= xM && mx < xM + wM && my >= y && my < y + LIGNE;
            boolean actuelle = tourneIci && r.ins() == e.courante();
            if (r.ins() == selection) g.fill(xM, y, xM + wM, y + LIGNE, 0x809B59FF);
            else if (survol) g.fill(xM, y, xM + wM, y + LIGNE, SURVOL);
            if (actuelle) g.fill(xM, y, xM + 2, y + LIGNE, VERT);
            int ix = xM + 4 + r.prof() * 10;
            for (int p = 0; p < r.prof(); p++) g.fill(xM + 7 + p * 10, y, xM + 8 + p * 10, y + LIGNE, BORD);
            String num = (r.chemin().get(r.chemin().size() - 1) + 1) + ". ";
            int coul = actuelle ? VERT : r.ins().type.conteneur ? JAUNE : BLANC;
            g.drawString(font, font.plainSubstrByWidth(num + r.ins().decrire(), xM + wM - ix - 2), ix, y + 2, coul);
        }
        if (rangees.size() > vis) {
            int h = bas - 4 - y0;
            int barre = Math.max(10, h * vis / rangees.size());
            int pos = (h - barre) * defil / Math.max(1, rangees.size() - vis);
            g.fill(xM + wM - 2, y0 + pos, xM + wM, y0 + pos + barre, VIOLET);
        }

        // ── colonne droite ──
        g.drawString(font, "Instruction", xD, haut + 1, VIOLET);
        for (Etiquette et : etiquettes) g.drawString(font, et.texte(), et.x(), et.y(), et.couleur());
    }
}
