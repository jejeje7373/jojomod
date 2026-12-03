package net.arna.jcraft.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.RisingParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;

public class BlocksparkParticle extends RisingParticle {
   protected final SpriteSet spriteProvider;

   BlocksparkParticle(ClientLevel world, double x, double y, double z, double velocityX, double velocityY, double velocityZ, SpriteSet spriteProvider) {
      super(world, x, y, z, velocityX, velocityY, velocityZ);
      this.spriteProvider = spriteProvider;
      this.setColor(0.3F, 0.9F, 1.0F);
      this.lifetime = 6;
      this.setSpriteFromAge(spriteProvider);
   }

   public void tick() {
      super.tick();
      if (this.age % 2 == 0) {
         this.setSprite(this.spriteProvider.get(this.random));
      }
   }

   public ParticleRenderType getRenderType() {
      return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
   }

   protected int getLightColor(float tint) {
      return 255;
   }

   public static class Factory implements ParticleProvider<SimpleParticleType> {
      private final SpriteSet spriteProvider;
      private final float scale;

      public Factory(SpriteSet spriteProvider, float scale) {
         this.spriteProvider = spriteProvider;
         this.scale = scale;
      }

      public Particle createParticle(
         SimpleParticleType defaultParticleType, ClientLevel clientWorld, double d, double e, double f, double g, double h, double i
      ) {
         BlocksparkParticle hitsparkParticle = new BlocksparkParticle(clientWorld, d, e, f, g, h, i, this.spriteProvider);
         hitsparkParticle.quadSize = this.scale;
         return hitsparkParticle;
      }
   }
}
