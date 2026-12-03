package net.arna.jcraft.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;

public class CooldownCancelParticle extends JGlowingParticle {
   CooldownCancelParticle(ClientLevel world, double x, double y, double z, double velocityX, double velocityY, double velocityZ, SpriteSet spriteProvider) {
      super(world, x, y, z, velocityX, velocityY, velocityZ, spriteProvider);
   }

   @Override
   protected void initialize() {
      this.alpha = 0.7F;
      this.lifetime = 8;
      this.setColor(0.9F, 0.3F, 0.3F);
      this.quadSize = 2.0F;
   }

   public static class Factory implements ParticleProvider<SimpleParticleType> {
      private final SpriteSet spriteProvider;

      public Factory(SpriteSet spriteProvider) {
         this.spriteProvider = spriteProvider;
      }

      public Particle createParticle(
         SimpleParticleType defaultParticleType, ClientLevel clientWorld, double d, double e, double f, double g, double h, double i
      ) {
         return new CooldownCancelParticle(clientWorld, d, e, f, g, h, i, this.spriteProvider);
      }
   }
}
