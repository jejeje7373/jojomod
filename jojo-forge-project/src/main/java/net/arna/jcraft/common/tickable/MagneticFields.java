package net.arna.jcraft.common.tickable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import lombok.NonNull;
import net.arna.jcraft.common.entity.projectile.RazorProjectile;
import net.arna.jcraft.common.network.s2c.MagneticFieldParticlePacket;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class MagneticFields {
   private static final List<MagneticFields.MagneticField> fields = new ArrayList<>();

   public static void tick() {
      for (MagneticFields.MagneticField field : fields) {
         field.tick();
         if (field.time % 2 != 0 && field.owner instanceof ServerPlayer serverPlayer) {
            MagneticFieldParticlePacket.send(serverPlayer, field.getStrength(), field.pos);
         }
      }

      fields.removeIf(fieldx -> fieldx.time <= 0);
   }

   public static void forAllOfOwner(@NonNull Entity owner, Consumer<MagneticFields.MagneticField> consumer) {
      if (owner == null) {
         throw new NullPointerException("owner is marked non-null but is null");
      } else {
         for (MagneticFields.MagneticField field : fields) {
            if (field.owner == owner && field.level == owner.level()) {
               consumer.accept(field);
            }
         }
      }
   }

   public static void forAllOfOwner(@NonNull Entity owner, Function<MagneticFields.MagneticField, Boolean> consumer) {
      if (owner == null) {
         throw new NullPointerException("owner is marked non-null but is null");
      } else {
         for (MagneticFields.MagneticField field : fields) {
            if (field.owner == owner && field.level == owner.level() && !consumer.apply(field)) {
               break;
            }
         }
      }
   }

   @Nullable
   public static MagneticFields.MagneticField nearestOfOwnerTo(@NonNull Entity owner, @NonNull Vec3 pos) {
      if (owner == null) {
         throw new NullPointerException("owner is marked non-null but is null");
      } else if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else {
         return fields.isEmpty() ? null : fields.stream().filter(field -> field.owner == owner).min((a, b) -> {
            double aDist = pos.distanceToSqr(a.pos);
            double bDist = pos.distanceToSqr(b.pos);
            return Double.compare(aDist, bDist);
         }).orElse(null);
      }
   }

   @Nullable
   public static MagneticFields.MagneticField nearestTo(@NonNull Vec3 pos) {
      if (pos == null) {
         throw new NullPointerException("pos is marked non-null but is null");
      } else {
         return fields.isEmpty() ? null : fields.stream().min((a, b) -> {
            double aDist = pos.distanceToSqr(a.pos);
            double bDist = pos.distanceToSqr(b.pos);
            return Double.compare(aDist, bDist);
         }).get();
      }
   }

   public static MagneticFields.MagneticField createField(ServerLevel level, Entity owner, Vec3 pos) {
      return createField(level, owner, pos, 5.0F, 10.0F);
   }

   public static MagneticFields.MagneticField createField(ServerLevel level, Entity owner, Vec3 pos, float baseStrength, float peakStrength) {
      MagneticFields.MagneticField field = new MagneticFields.MagneticField(level, owner, (double)baseStrength, (double)peakStrength, pos);
      fields.add(field);
      return field;
   }

   public static class MagneticField {
      public static final int TICKS_TO_LIVE = 1200;
      public static final int EXPLOSION_TICKS = 12;
      public int time = 1200;
      private int explodeTime = 0;
      public Vec3 pos;
      private double baseStrength;
      private final double additiveStrength;
      private final ServerLevel level;
      private final Entity owner;

      MagneticField(ServerLevel level, Entity owner, double baseStrength, double peakStrength, Vec3 pos) {
         this.level = level;
         this.owner = owner;
         this.baseStrength = baseStrength;
         this.additiveStrength = peakStrength - baseStrength;
         this.pos = pos;
      }

      public double getStrength() {
         return this.explodeTime > 0 ? this.baseStrength : this.baseStrength + this.additiveStrength * (double)this.time / 1200.0;
      }

      private void tick() {
         if (this.explodeTime == 6) {
            this.baseStrength *= -1.0;
         }

         boolean firstTick = this.time == 1200;

         for (Entity entity : this.level.getAllEntities()) {
            if (JUtils.isFerrous(entity) && entity != this.owner) {
               double strength = this.getStrength();
               double distanceSqr = entity.distanceToSqr(this.pos);
               double attraction = (strength - Math.cbrt(distanceSqr)) / 35.0;
               if (entity instanceof RazorProjectile) {
                  attraction /= 2.0;
               }

               if (distanceSqr > strength * strength) {
                  attraction -= Math.sqrt(distanceSqr) / strength;
               }

               if (firstTick && distanceSqr < strength * strength + 25.0 && entity instanceof AbstractArrow) {
                  AbstractArrow abstractArrow = (AbstractArrow)entity;
                  if (abstractArrow.inGround) {
                     attraction += 0.07;
                     abstractArrow.inGround = false;
                     JUtils.setVelocity(entity, Vec3.ZERO);
                  }
               }

               if (this.explodeTime > 0 || !(attraction <= 1.0E-4)) {
                  JUtils.addVelocity(entity, this.pos.subtract(entity.position()).normalize().scale(attraction));
               }
            }
         }

         if (this.explodeTime > 0) {
            this.explodeTime--;
         }

         this.time--;
      }

      public void explode() {
         this.time = this.explodeTime = 12;
         this.baseStrength = -this.baseStrength;

         for (Entity entity : this.level.getAllEntities()) {
            if (JUtils.isFerrous(entity) && entity != this.owner) {
               double strength = this.getStrength();
               double distanceSqr = entity.distanceToSqr(this.pos);
               double attraction = (strength - Math.cbrt(distanceSqr)) / 35.0;
               if (entity instanceof RazorProjectile) {
                  attraction /= 2.0;
               }

               if (distanceSqr > strength * strength) {
                  attraction -= Math.sqrt(distanceSqr) / strength;
               }

               if (!(distanceSqr > strength * strength + 25.0)) {
                  if (JUtils.isFerrous(entity) && entity instanceof AbstractArrow) {
                     AbstractArrow abstractArrow = (AbstractArrow)entity;
                     if (abstractArrow.inGround) {
                        abstractArrow.inGround = false;
                     }
                  }

                  JUtils.addVelocity(entity, this.pos.subtract(entity.position()).normalize().scale(attraction));
               }
            }
         }
      }
   }
}
