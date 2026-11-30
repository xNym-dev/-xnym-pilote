package fr.xnym.pilote.mixin;

import fr.xnym.pilote.core.Commande;
import fr.xnym.pilote.mc.CorpsJoueur;
import fr.xnym.pilote.mc.PiloteClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Cœur de l'automatisation : après la lecture du clavier, on remplace l'entrée du joueur par celle
 * de l'exécuteur. Aucune touche n'est simulée, donc ça marche même quand la fenêtre n'a pas le focus
 * (Alt+Tab) ou quand un menu est ouvert.
 */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void xnympilote$piloter(CallbackInfo ci) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || p.input != (Object) this) return;
        Commande c = PiloteClient.EXEC.tick(new CorpsJoueur(p));
        if (c == null) return;
        ClientInput in = (ClientInput) (Object) this;
        in.keyPresses = new Input(c.avant > 0.01f, c.avant < -0.01f, c.gauche > 0.01f, c.gauche < -0.01f,
                c.saut, c.accroupi, c.sprint);
        in.forwardImpulse = c.avant;
        in.leftImpulse = c.gauche;
        if (c.sprint && !p.isSprinting()) p.setSprinting(true);
        else if (!c.sprint && p.isSprinting()) p.setSprinting(false);
    }
}
