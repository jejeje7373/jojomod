package net.arna.jcraft.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.RisingParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;

public class SpeedParticle extends RisingParticle {
   private final SpriteSet spriteProvider;

   SpeedParticle(ClientLevel world, double x, double y, double z, double velocityX, double velocityY, double velocityZ, SpriteSet spriteProvider) {
      super(world, x, y, z, velocityX, velocityY, velocityZ);
      this.spriteProvider = spriteProvider;
      this.quadSize = 0.2F + this.random.nextFloat() * 0.1F;
      this.lifetime = 3;
      this.setSpriteFromAge(spriteProvider);
   }

   public ParticleRenderType getRenderType() {
      return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
   }

   public void tick() {
      super.tick();
      float c = 1.0F - (float)this.age / (float)this.lifetime;
      this.setColor(c * 0.2F, c, c);
      if (!this.removed) {
         this.setSprite(this.spriteProvider.get(this.random));
      }
   }

   protected int getLightColor(float tint) {
      return 255;
   }

   public static class Factory implements ParticleProvider<SimpleParticleType> {
      private final SpriteSet spriteProvider;

      public Factory(SpriteSet spriteProvider) {
         this.spriteProvider = spriteProvider;
      }

      public Particle createParticle(
         SimpleParticleType defaultParticleType, ClientLevel clientWorld, double d, double e, double f, double g, double h, double i
      ) {
         return new SpeedParticle(clientWorld, d, e, f, g, h, i, this.spriteProvider);
      }
   }
}
