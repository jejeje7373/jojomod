package net.arna.jcraft.common.entity.projectile;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.entity.stand.MetallicaEntity;
import net.arna.jcraft.common.tickable.MagneticFields;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class ScalpelProjectile extends AbstractArrow {
   public static final float IRON_COST = 5.0F;
   private final IntOpenHashSet pierced = new IntOpenHashSet(4);
   private boolean tempNoGrav = false;

   public ScalpelProjectile(Level world) {
      super((EntityType)JEntityTypeRegistry.SCALPEL.get(), world);
   }

   public ScalpelProjectile(Level world, LivingEntity owner) {
      super((EntityType)JEntityTypeRegistry.SCALPEL.get(), owner, world);
   }

   public static ScalpelProjectile fromMetallica(MetallicaEntity metallica) {
      return metallica.drainIron(5.0F) ? new ScalpelProjectile(metallica.level(), metallica.getUserOrThrow()) : null;
   }

   public void setTempNoGrav() {
      this.tempNoGrav = true;
      this.setNoGravity(true);
   }

   public void tick() {
      super.tick();
      if (this.level().isClientSide()) {
         if (this.inGround && this.tickCount % 20 == 0) {
            JCraft.getClientEntityHandler().spawnGroundedMoshParticles(this);
         }
      } else {
         if (this.tempNoGrav) {
            if (this.tickCount > 3) {
               if (this.tickCount == 4) {
                  MagneticFields.MagneticField field = MagneticFields.nearestTo(this.position());
                  if (field != null && field.pos.distanceToSqr(this.position()) < field.getStrength() * field.getStrength()) {
                     this.setDeltaMovement(field.pos.subtract(this.position()).normalize().scale(2.0));
                  }
               }

               if (this.isNoGravity()) {
                  this.setNoGravity(false);
               }
            } else {
               this.setDeltaMovement(this.getDeltaMovement().scale(0.1));
            }
         }

         if (this.inGroundTime >= 300) {
            this.discard();
         }
      }
   }

   protected void onHitBlock(@NonNull BlockHitResult result) {
      if (result == null) {
         throw new NullPointerException("result is marked non-null but is null");
      } else {
         super.onHitBlock(result);
         if (!this.level().isClientSide()) {
            this.pierced.clear();
         }
      }
   }

   public void handleEntityEvent(byte id) {
      super.handleEntityEvent(id);
      if (id == 3) {
         this.remove(RemovalReason.KILLED);
      }
   }

   protected void onHitEntity(@NonNull EntityHitResult entityHitResult) {
      if (entityHitResult == null) {
         throw new NullPointerException("entityHitResult is marked non-null but is null");
      } else if (!this.level().isClientSide) {
         Entity entity = entityHitResult.getEntity();
         if (entity instanceof StandEntity<?, ?> stand) {
            entity = stand.getUser();
         }

         if (entity != null) {
            if (!this.pierced.contains(entity.getId())) {
               Entity owner = this.getOwner();
               if ((owner == null || !owner.hasPassenger(entity)) && entity != owner) {
                  if (this.isOnFire()) {
                     entity.setSecondsOnFire(5);
                  }

                  int blockstun = 4;
                  int stunT = 10;
                  JUtils.projectileDamageLogic(this, this.level(), entity, Vec3.ZERO, 10, 1, false, 2.0F, 4, CommonHitPropertyComponent.HitAnimation.MID);
                  this.playSound(SoundEvents.TRIDENT_HIT, 1.0F, 1.0F);
                  this.setDeltaMovement(this.getDeltaMovement().scale(0.5));
                  this.hurtMarked = true;
                  this.pierced.add(entity.getId());
               }
            }
         }
      }
   }

   protected boolean tryPickup(@NonNull Player player) {
      if (player == null) {
         throw new NullPointerException("player is marked non-null but is null");
      } else {
         return MetallicaEntity.ironProjectilePickup(player, 5.0F) ? true : super.tryPickup(player);
      }
   }

   @NonNull
   protected ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }
}
