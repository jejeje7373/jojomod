package net.arna.jcraft.common.entity.projectile;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import lombok.NonNull;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JStatRegistry;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class LaserProjectile extends AbstractArrow {
   private int lifetime = 60;
   private final IntOpenHashSet hit = new IntOpenHashSet(8);
   private boolean unblockable = false;

   public LaserProjectile(Level world) {
      super((EntityType)JEntityTypeRegistry.LASER_PROJECTILE.get(), world);
      this.pickup = Pickup.DISALLOWED;
   }

   public LaserProjectile(Level world, LivingEntity owner) {
      super((EntityType)JEntityTypeRegistry.LASER_PROJECTILE.get(), owner, world);
      if (owner instanceof Player player && !player.level().isClientSide()) {
         player.awardStat((ResourceLocation)JStatRegistry.VAMPIRE_LASER.get());
      }
   }

   protected void tickDespawn() {
      this.discard();
   }

   public void tick() {
      super.tick();
      if (this.level().isClientSide()) {
         double x = this.getX();
         double y = this.getY();
         double z = this.getZ();
         Vec3 vel = this.getDeltaMovement();
         if (this.tickCount == 1) {
            for (int i = 0; i < 20; i++) {
               this.level()
                  .addParticle(
                     ParticleTypes.FIREWORK,
                     x,
                     y,
                     z,
                     (vel.x + this.random.nextGaussian() * 0.5) * 0.2,
                     (vel.y + this.random.nextGaussian() * 0.5) * 0.2,
                     (vel.z + this.random.nextGaussian() * 0.5) * 0.2
                  );
            }

            for (int i = 0; i < 10; i++) {
               Vec3 frontVel = vel.scale(this.random.nextDouble());
               this.level().addParticle(ParticleTypes.FIREWORK, x, y, z, frontVel.x, frontVel.y, frontVel.z);
            }
         } else {
            this.level().addParticle(ParticleTypes.WITCH, x, y, z, vel.x / 2.0, vel.y / 2.0, vel.z / 2.0);
         }
      } else if (--this.lifetime < 1) {
         this.discard();
      }
   }

   protected void onHitEntity(@NonNull EntityHitResult entityHitResult) {
      if (entityHitResult == null) {
         throw new NullPointerException("entityHitResult is marked non-null but is null");
      } else if (!this.level().isClientSide) {
         Entity owner = this.getOwner();
         if (owner != null) {
            Entity entity = entityHitResult.getEntity();
            if (!owner.hasPassenger(entity) && entity != owner && !this.hit.contains(entity.getId())) {
               JUtils.projectileDamageLogic(
                  this, this.level(), entity, this.getDeltaMovement(), 20, 1, false, 5.0F, 0, CommonHitPropertyComponent.HitAnimation.CRUSH, false, this.unblockable
               );
               this.hit.add(entity.getId());
            }
         }
      }
   }

   protected float getWaterInertia() {
      return 1.0F;
   }

   @NonNull
   public ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }

   public boolean isNoGravity() {
      return true;
   }

   public void setUnblockable(boolean unblockable) {
      this.unblockable = unblockable;
   }
}
