package fr.xnym.pilote.mixin;

import fr.xnym.pilote.mc.PiloteClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {

    @Inject(method = "tick", at = @At("TAIL"))
    private void xnympilote$tick(CallbackInfo ci) {
        PiloteClient.tickClient((Minecraft) (Object) this);
    }
}
