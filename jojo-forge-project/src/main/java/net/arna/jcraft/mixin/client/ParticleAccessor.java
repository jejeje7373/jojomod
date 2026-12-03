package net.arna.jcraft.mixin.client;

import net.minecraft.client.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin({Particle.class})
public interface ParticleAccessor {
   @Accessor("xo")
   void setPrevX(double var1);

   @Accessor("yo")
   void setPrevY(double var1);

   @Accessor("zo")
   void setPrevZ(double var1);

   @Accessor("x")
   double getX();

   @Accessor("y")
   double getY();

   @Accessor("z")
   double getZ();
}
