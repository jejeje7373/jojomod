package net.arna.jcraft.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.RisingParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import org.jetbrains.annotations.Nullable;

public class InversionParticle extends RisingParticle {
   protected InversionParticle(ClientLevel clientWorld, double d, double e, double f, double g, double h, double i, SpriteSet spriteProvider) {
      super(clientWorld, d, e, f, g, h, i);
      this.quadSize *= 1.0F;
      this.pickSprite(spriteProvider);
   }

   public ParticleRenderType getRenderType() {
      return JParticleTextureSheet.INVERSION_SHEET;
   }

   public static class Factory implements ParticleProvider<SimpleParticleType> {
      private final SpriteSet spriteProvider;

      public Factory(SpriteSet spriteProvider) {
         this.spriteProvider = spriteProvider;
      }

      @Nullable
      public Particle createParticle(
         SimpleParticleType parameters, ClientLevel world, double x, double y, double z, double velocityX, double velocityY, double velocityZ
      ) {
         return new InversionParticle(world, x, y, z, velocityX, velocityY, velocityZ, this.spriteProvider);
      }
   }
}
