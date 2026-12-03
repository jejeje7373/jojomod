package net.arna.jcraft.common.entity.projectile;

import lombok.NonNull;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.common.entity.PurpleHazeCloudEntity;
import net.arna.jcraft.common.entity.stand.AbstractPurpleHazeEntity;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.HitResult.Type;

public class PHCapsuleProjectile extends AbstractArrow {
   private final AbstractPurpleHazeEntity.PoisonType poisonType;

   public PHCapsuleProjectile(Level world) {
      super((EntityType)JEntityTypeRegistry.PH_CAPSULE.get(), world);
      this.poisonType = AbstractPurpleHazeEntity.PoisonType.HARMING;
   }

   public PHCapsuleProjectile(LivingEntity owner, Level world, AbstractPurpleHazeEntity.PoisonType poisonType) {
      super((EntityType)JEntityTypeRegistry.PH_CAPSULE.get(), owner, world);
      this.poisonType = poisonType;
   }

   @NonNull
   protected ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }

   protected void onHit(@NonNull HitResult hitResult) {
      if (hitResult == null) {
         throw new NullPointerException("hitResult is marked non-null but is null");
      } else if (!this.level().isClientSide()) {
         if (hitResult.getType() != Type.MISS) {
            if (hitResult instanceof EntityHitResult entityHitResult) {
               if (this.getOwner() != null && entityHitResult.getEntity().isPassengerOfSameVehicle(this.getOwner())) {
                  return;
               }

               JUtils.projectileDamageLogic(
                  this,
                  this.level(),
                  entityHitResult.getEntity(),
                  this.getDeltaMovement().scale(0.1),
                  2,
                  1,
                  false,
                  2.0F,
                  2,
                  CommonHitPropertyComponent.HitAnimation.MID
               );
            }

            PurpleHazeCloudEntity cloud = new PurpleHazeCloudEntity(this.level(), 2.0F, this.poisonType);
            cloud.copyPosition(this);
            if (this.getOwner() instanceof LivingEntity owner) {
               cloud.setOwner(owner);
            }

            this.level().addFreshEntity(cloud);
            this.discard();
         }
      }
   }
}
