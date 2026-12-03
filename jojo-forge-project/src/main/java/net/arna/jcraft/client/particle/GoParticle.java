package net.arna.jcraft.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.RisingParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;

public class GoParticle extends RisingParticle {
   protected final SpriteSet spriteProvider;
   private final float rotationPerTick;
   private static final float MAX_ROTATION = 0.2617994F;

   GoParticle(ClientLevel world, double x, double y, double z, double velocityX, double velocityY, double velocityZ, SpriteSet spriteProvider) {
      super(world, x, y, z, velocityX, velocityY, velocityZ);
      this.spriteProvider = spriteProvider;
      this.lifetime = 20 + this.random.nextInt(10);
      this.rotationPerTick = 0.2617994F / (float)this.lifetime * (float)(this.random.nextBoolean() ? 1 : -1);
      this.roll = 0.0F;
      this.oRoll = 0.0F;
      this.setSpriteFromAge(spriteProvider);
   }

   public void tick() {
      this.oRoll = this.roll;
      super.tick();
      this.roll = this.rotationPerTick * (float)this.age;
      this.alpha = Math.max(0.0F, 1.0F - (float)this.age / (float)this.lifetime);
      this.quadSize = ((float)this.age - 0.03F * (float)this.age * (float)this.age) * 0.033F;
      if (this.age % 5 == 0) {
         this.setSprite(this.spriteProvider.get(this.random));
      }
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
         return new GoParticle(clientWorld, d, e, f, g, h, i, this.spriteProvider);
      }
   }
}
