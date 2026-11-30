package fr.xnym.pilote.mc;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWMouseButtonCallback;

/**
 * Certains mods (OneConfig et ses HUD) interceptent les clics souris avant Minecraft, et les clics
 * tombant sur l'emplacement de leurs HUD n'arrivaient jamais au menu xNym Pilote.
 * On se place donc tout en amont, sur le rappel GLFW : quand le menu xNym Pilote est ouvert, un clic
 * (appui) lui est transmis directement ; tout le reste (relâchements, autres menus, jeu) est renvoyé
 * tel quel au rappel d'origine.
 */
final class ClicsDirects {
    private static boolean installe;
    private static GLFWMouseButtonCallback precedent;

    private ClicsDirects() {}

    static void installer() {
        if (installe) return;
        installe = true;
        long fenetre = Minecraft.getInstance().getWindow().getWindow();
        precedent = GLFW.glfwSetMouseButtonCallback(fenetre, null);
        GLFW.glfwSetMouseButtonCallback(fenetre, (fen, bouton, action, mods) -> {
            Minecraft mc = Minecraft.getInstance();
            if (action == GLFW.GLFW_PRESS && mc.screen instanceof PiloteScreen ecran && fen == mc.getWindow().getWindow()) {
                try {
                    Window w = mc.getWindow();
                    double[] cx = new double[1], cy = new double[1];
                    GLFW.glfwGetCursorPos(fen, cx, cy);
                    double x = cx[0] * w.getGuiScaledWidth() / Math.max(1, w.getScreenWidth());
                    double y = cy[0] * w.getGuiScaledHeight() / Math.max(1, w.getScreenHeight());
                    ecran.mouseClicked(x, y, bouton);
                } catch (RuntimeException e) {
                    PiloteClient.LOG.error("[xNym Pilote] erreur pendant un clic", e);
                }
                return;
            }
            if (precedent != null) precedent.invoke(fen, bouton, action, mods);
        });
    }
}
