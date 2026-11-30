package fr.xnym.pilote.mc;

import fr.xnym.pilote.core.Executeur;
import fr.xnym.pilote.core.Instruction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/** Petit encadré en haut à droite pendant une automatisation (en haut à gauche il y a souvent une minimap). */
public final class PiloteHud {
    private PiloteHud() {}

    public static void dessiner(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        Executeur e = PiloteClient.EXEC;
        if (mc.options.hideGui || mc.screen instanceof PiloteScreen) return;
        Executeur.Etat etat = e.etat();
        if (etat == Executeur.Etat.ATTENTE) return;
        if (!e.enCours() && System.currentTimeMillis() - e.depuis() > 5000) return;

        List<String> lignes = new ArrayList<>();
        lignes.add("xNym Pilote · " + etat.nom + (e.itineraire() != null ? " · " + e.itineraire().nom : ""));
        if (!e.message().isEmpty()) lignes.add(e.message());
        else {
            Instruction c = e.courante();
            lignes.add(c != null ? "▶ " + c.decrire() : "▶ …");
        }
        if (e.enCours()) lignes.add(e.texteProgression());
        if (e.enCours()) lignes.add("Flèche ↑ : ouvrir le menu");

        Font f = mc.font;
        int w = 0;
        for (String l : lignes) w = Math.max(w, f.width(l));
        int x = g.guiWidth() - w - 6, y = 4;
        g.fill(x - 2, y - 2, x + w + 4, y + lignes.size() * 10 + 1, 0x90000000);
        int couleur = switch (etat) {
            case ACTIF -> PiloteScreen.VERT;
            case PAUSE -> PiloteScreen.JAUNE;
            case BLOQUE, ARRETE -> PiloteScreen.ROUGE;
            default -> PiloteScreen.GRIS;
        };
        for (int i = 0; i < lignes.size(); i++) {
            g.drawString(f, lignes.get(i), x + 1, y + i * 10, i == 0 ? couleur : PiloteScreen.BLANC);
        }
    }
}
