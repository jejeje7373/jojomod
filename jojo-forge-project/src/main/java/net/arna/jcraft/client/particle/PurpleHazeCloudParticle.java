package net.arna.jcraft.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.RisingParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;

public class PurpleHazeCloudParticle extends RisingParticle {
   private final SpriteSet spriteProvider;
   private final float decrement;

   protected PurpleHazeCloudParticle(ClientLevel clientWorld, double d, double e, double f, double g, double h, double i, SpriteSet spriteProvider) {
      super(clientWorld, d, e, f, g, h, i);
      this.spriteProvider = spriteProvider;
      this.lifetime = 16;
      this.decrement = 0.5F / (float)this.lifetime;
      this.quadSize = 1.0F;
      this.alpha = 1.0F;
      this.setSpriteFromAge(spriteProvider);
   }

   public void tick() {
      super.tick();
      this.setSpriteFromAge(this.spriteProvider);
      this.quadSize = this.quadSize - this.decrement;
      this.alpha = this.alpha - this.decrement;
   }

   public ParticleRenderType getRenderType() {
      return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
   }

   public static class Factory implements ParticleProvider<SimpleParticleType> {
      private final SpriteSet spriteProvider;

      public Factory(SpriteSet spriteProvider) {
         this.spriteProvider = spriteProvider;
      }

      public Particle createParticle(
         SimpleParticleType defaultParticleType, ClientLevel clientWorld, double d, double e, double f, double g, double h, double i
      ) {
         return new PurpleHazeCloudParticle(clientWorld, d, e, f, g, h, i, this.spriteProvider);
      }
   }
}
