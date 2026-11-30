package fr.xnym.pilote.mixin;

import com.mojang.blaze3d.platform.Window;
import fr.xnym.pilote.mc.PiloteScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Certains mods (OneConfig et ses HUD) avalent les clics situés au-dessus de leurs éléments HUD,
 * même quand un menu est ouvert. Quand le menu xNym Pilote est affiché, on lui transmet le clic
 * en premier (priorité haute) pour que tous ses boutons répondent.
 */
@Mixin(value = MouseHandler.class, priority = 100)
public abstract class MouseHandlerMixin {

    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    private double xpos;

    @Shadow
    private double ypos;

    @Inject(method = "onPress", at = @At("HEAD"), cancellable = true)
    private void xnympilote$clic(long fenetre, int bouton, int action, int mods, CallbackInfo ci) {
        if (!(minecraft.screen instanceof PiloteScreen ecran)) return;
        Window w = minecraft.getWindow();
        if (fenetre != w.getWindow() || action != GLFW.GLFW_PRESS) return;
        double x = xpos * w.getGuiScaledWidth() / Math.max(1, w.getScreenWidth());
        double y = ypos * w.getGuiScaledHeight() / Math.max(1, w.getScreenHeight());
        ecran.mouseClicked(x, y, bouton);
        ci.cancel();
    }
}
