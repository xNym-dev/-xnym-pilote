package fr.xnym.pilote.mc;

import com.mojang.blaze3d.platform.InputConstants;
import fr.xnym.pilote.core.Bibliotheque;
import fr.xnym.pilote.core.Executeur;
import fr.xnym.pilote.core.Itineraire;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;

public final class PiloteClient implements ClientModInitializer {
    public static final String ID = "xnympilote";
    public static final Logger LOG = LoggerFactory.getLogger("xNym Pilote");
    public static final Executeur EXEC = new Executeur();

    private static KeyMapping touche;
    private static Bibliotheque biblio;
    private static Path fichier;
    /** Valeur d'origine de « pause quand la fenêtre perd le focus », rendue à l'arrêt. */
    private static Boolean pauseFocusAvant;

    @Override
    public void onInitializeClient() {
        biblio();
        LOG.info("xNym Pilote prêt : {} itinéraire(s) dans {}", biblio.itineraires.size(), fichier);
    }

    /** Touche d'ouverture (flèche du haut par défaut), modifiable dans Options > Commandes. */
    public static KeyMapping touche() {
        if (touche == null) {
            touche = new KeyMapping("key.xnympilote.ouvrir", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UP, "key.categories.misc");
        }
        return touche;
    }

    public static Bibliotheque biblio() {
        if (biblio == null) {
            fichier = FabricLoader.getInstance().getConfigDir().resolve(ID).resolve("itineraires.json");
            biblio = Bibliotheque.charger(fichier);
        }
        return biblio;
    }

    public static Itineraire trouver(String nom) {
        return biblio().trouver(nom);
    }

    public static void sauvegarder() {
        try {
            biblio().sauvegarder(fichier);
        } catch (IOException e) {
            LOG.error("Impossible d'enregistrer les itinéraires", e);
        }
    }

    /** Appelé à la fin de chaque tick client. */
    public static void tickClient(Minecraft mc) {
        KeyMapping k = touche();
        if (mc.player == null) {
            if (EXEC.enCours()) EXEC.arreter("Monde quitté");
        } else {
            while (k.consumeClick()) {
                if (mc.screen == null) mc.setScreen(new PiloteScreen());
            }
        }
        // Alt+Tab : en solo, Minecraft se met en pause quand la fenêtre perd le focus.
        // Pendant une automatisation on désactive ce réglage, puis on remet la valeur du joueur.
        boolean actif = EXEC.etat() == Executeur.Etat.ACTIF;
        if (actif && pauseFocusAvant == null) {
            pauseFocusAvant = mc.options.pauseOnLostFocus;
            mc.options.pauseOnLostFocus = false;
        } else if (!actif && pauseFocusAvant != null) {
            mc.options.pauseOnLostFocus = pauseFocusAvant;
            pauseFocusAvant = null;
        }
    }
}
