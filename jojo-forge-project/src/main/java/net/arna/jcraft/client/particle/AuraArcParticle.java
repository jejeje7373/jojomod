package net.arna.jcraft.client.particle;

import net.arna.jcraft.common.util.JUtils;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.RisingParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class AuraArcParticle extends RisingParticle {
   protected final SpriteSet spriteProvider;
   private final Entity parent;

   AuraArcParticle(
      ClientLevel world,
      double x,
      double y,
      double z,
      double velocityX,
      double velocityY,
      double velocityZ,
      SpriteSet spriteProvider,
      Vector3f color,
      Entity parent
   ) {
      super(world, x, y, z, velocityX, velocityY, velocityZ);
      this.spriteProvider = spriteProvider;
      this.setColor(color.x(), color.y(), color.z());
      this.alpha = 0.4F;
      this.quadSize = 0.5F;
      this.lifetime = 7;
      this.parent = parent;
      this.setSpriteFromAge(spriteProvider);
   }

   private void tryMatchParent() {
      if (this.parent != null) {
         Vec3 deltaPos = JUtils.deltaPos(this.parent);
         if (deltaPos.lengthSqr() > 10000.0) {
            return;
         }

         this.setParticleSpeed(deltaPos.x, deltaPos.y, deltaPos.z);
      }
   }

   public void tick() {
      this.tryMatchParent();
      super.tick();
      this.setSpriteFromAge(this.spriteProvider);
   }

   public ParticleRenderType getRenderType() {
      return JParticleTextureSheet.PARTICLE_SHEET_AURA;
   }

   protected int getLightColor(float tint) {
      return 255;
   }

   public static class Factory implements ParticleProvider<SimpleParticleType> {
      private final SpriteSet spriteProvider;
      public static Vector3f color = new Vector3f(1.0F, 0.0F, 0.0F);
      public static Entity parent = null;

      public Factory(SpriteSet spriteProvider) {
         this.spriteProvider = spriteProvider;
      }

      public Particle createParticle(
         SimpleParticleType defaultParticleType, ClientLevel clientWorld, double d, double e, double f, double g, double h, double i
      ) {
         AuraArcParticle out = new AuraArcParticle(clientWorld, d, e, f, g, h, i, this.spriteProvider, color, parent);
         out.tryMatchParent();
         return out;
      }
   }
}
