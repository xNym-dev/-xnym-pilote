package fr.xnym.pilote.mixin;

import fr.xnym.pilote.mc.PiloteHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public abstract class GuiMixin {

    @Inject(method = "render", at = @At("TAIL"))
    private void xnympilote$hud(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
        PiloteHud.dessiner(g);
    }
}
