package net.arna.jcraft.client.particle;

import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.RisingParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.world.phys.Vec3;

public class PurpleHazeErraticParticle extends RisingParticle {
   protected PurpleHazeErraticParticle(ClientLevel clientWorld, double d, double e, double f, double g, double h, double i, SpriteSet spriteProvider) {
      super(clientWorld, d, e, f, g, h, i);
      this.lifetime = 16;
      this.quadSize = 0.05F;
      this.setColor(0.6F, 0.3F, 0.8F);
      this.setSpriteFromAge(spriteProvider);
   }

   public void tick() {
      super.tick();
      Vec3 velocity = new Vec3(this.xd, this.yd, this.zd);
      velocity = velocity.add(JUtils.randUnitVec(this.random)).scale(0.5);
      this.setParticleSpeed(velocity.x, velocity.y, velocity.z);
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
         return new PurpleHazeErraticParticle(clientWorld, d, e, f, g, h, i, this.spriteProvider);
      }
   }
}
