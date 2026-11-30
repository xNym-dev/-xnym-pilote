package fr.xnym.pilote.mc;

import fr.xnym.pilote.core.Corps;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Relie l'exécuteur au vrai joueur Minecraft. */
public final class CorpsJoueur implements Corps {
    private final LocalPlayer p;

    public CorpsJoueur(LocalPlayer p) {
        this.p = p;
    }

    @Override public double x() { return p.getX(); }
    @Override public double y() { return p.getY(); }
    @Override public double z() { return p.getZ(); }
    @Override public float yaw() { return p.getYRot(); }

    @Override
    public void setYaw(float yaw) {
        p.setYRot(yaw);
        p.setYHeadRot(yaw);
    }

    @Override public boolean auSol() { return p.onGround(); }
    @Override public boolean vole() { return p.getAbilities().flying; }
    @Override public boolean grimpe() { return p.onClimbable(); }
    @Override public boolean dansEau() { return p.isInWater(); }
    @Override public boolean collision() { return p.horizontalCollision; }

    @Override
    public boolean solide(int x, int y, int z) {
        Level level = p.level();
        BlockPos pos = new BlockPos(x, y, z);
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
