package net.arna.jcraft.common.entity.projectile;

import lombok.NonNull;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class BloodProjectile extends AbstractArrow {
   public BloodProjectile(Level world) {
      super((EntityType)JEntityTypeRegistry.BLOOD_PROJECTILE.get(), world);
      this.pickup = Pickup.DISALLOWED;
   }

   public BloodProjectile(Level world, LivingEntity owner) {
      super((EntityType)JEntityTypeRegistry.BLOOD_PROJECTILE.get(), owner, world);
      this.setSoundEvent(SoundEvents.SLIME_BLOCK_FALL);
   }

   protected void tickDespawn() {
      this.discard();
   }

   protected void onHitEntity(@NonNull EntityHitResult entityHitResult) {
      if (entityHitResult == null) {
         throw new NullPointerException("entityHitResult is marked non-null but is null");
      } else if (!this.level().isClientSide) {
         Entity owner = this.getOwner();
         if (owner != null) {
            Entity entity = entityHitResult.getEntity();
            if (!owner.hasPassenger(entity) && entity != owner) {
               if (entity instanceof LivingEntity living) {
                  LivingEntity target = JUtils.getUserIfStand(living);
                  Attacks.damageLogic(
                     this.level(),
                     target,
                     Vec3.ZERO,
                     10,
                     1,
                     false,
                     2.0F,
                     false,
                     6,
                     this.level().damageSources().thrown(this, owner),
                     owner,
                     CommonHitPropertyComponent.HitAnimation.MID
                  );
                  target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0, false, true));
                  this.discard();
               }

               if (entity instanceof EndCrystal endCrystal) {
                  endCrystal.hurt(this.level().damageSources().thrown(this, owner), 2.0F);
               }

               this.playSound(SoundEvents.SLIME_BLOCK_FALL, 1.0F, 0.5F);
            }
         }
      }
   }

   @NonNull
   public ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }

   public boolean isNoGravity() {
      return false;
   }
}
