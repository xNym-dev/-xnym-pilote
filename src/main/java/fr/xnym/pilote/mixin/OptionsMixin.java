package fr.xnym.pilote.mixin;

import fr.xnym.pilote.mc.PiloteClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;
import java.util.Arrays;

/**
 * Ajoute la touche du mod à la liste des commandes du jeu (sans Fabric API), juste avant la lecture
 * d'options.txt : la touche est donc modifiable dans Options > Commandes et retenue par le jeu.
 */
@Mixin(Options.class)
public abstract class OptionsMixin {

    @Mutable
    @Final
    @Shadow
    public KeyMapping[] keyMappings;

    @Inject(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;load()V"))
    private void xnympilote$ajouterTouche(Minecraft mc, File dossier, CallbackInfo ci) {
        KeyMapping t = PiloteClient.touche();
        for (KeyMapping k : this.keyMappings) if (k == t) return;
        KeyMapping[] l = Arrays.copyOf(this.keyMappings, this.keyMappings.length + 1);
        l[l.length - 1] = t;
        this.keyMappings = l;
    }
}
