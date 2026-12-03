package net.arna.jcraft.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.RisingParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;

public class PixelParticle extends RisingParticle {
   PixelParticle(ClientLevel world, double x, double y, double z, double velocityX, double velocityY, double velocityZ, SpriteSet spriteProvider) {
      super(world, x, y, z, velocityX, velocityY, velocityZ);
      this.setSpriteFromAge(spriteProvider);
      this.setColor(1.0F, 0.7F, 0.4F);
      this.quadSize = 0.03F;
      this.lifetime = 7 + this.random.nextIntBetweenInclusive(-3, 3);
      this.gravity = 4.9F;
      this.hasPhysics = true;
   }

   public ParticleRenderType getRenderType() {
      return ParticleRenderType.PARTICLE_SHEET_LIT;
   }

   public void tick() {
      super.tick();
      float c = (float)(this.lifetime - this.age) / (float)this.lifetime;
      this.setColor(1.0F, 0.5F + c * 0.5F, 0.2F + c * 0.8F);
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
         return new PixelParticle(clientWorld, d, e, f, g, h, i, this.spriteProvider);
      }
   }
}
