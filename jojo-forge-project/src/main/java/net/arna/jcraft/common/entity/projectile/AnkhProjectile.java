package net.arna.jcraft.common.entity.projectile;

import lombok.NonNull;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.splatter.JSplatterManager;
import net.arna.jcraft.common.entity.stand.MagiciansRedEntity;
import net.arna.jcraft.common.splatter.GasolineSplatter;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

public class AnkhProjectile extends AbstractArrow {
   private int ticksInAir;
   private boolean variation = false;
   private double orbitRange = 3.0;
   private double orbitOffset = 0.0;

   public AnkhProjectile(Level world) {
      super((EntityType)JEntityTypeRegistry.ANKH.get(), world);
   }

   public AnkhProjectile(Level world, LivingEntity owner) {
      super((EntityType)JEntityTypeRegistry.ANKH.get(), owner, world);
      this.pickup = Pickup.DISALLOWED;
   }

   public void setOrbitRange(double range) {
      this.orbitRange = range;
   }

   public void setOrbitOffset(double offset) {
      this.orbitOffset = offset;
   }

   public void setVariation(boolean variation) {
      this.variation = variation;
   }

   @NonNull
   public ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }

   public boolean isNoGravity() {
      return true;
   }

   protected boolean updateInWaterStateAndDoFluidPushing() {
      return false;
   }

   public boolean isNoPhysics() {
      return this.variation;
   }

   @NonNull
   protected SoundEvent getDefaultHitGroundSoundEvent() {
      return SoundEvents.FIRECHARGE_USE;
   }

   protected void onHitEntity(@NonNull EntityHitResult entityHitResult) {
      if (entityHitResult == null) {
         throw new NullPointerException("entityHitResult is marked non-null but is null");
      } else if (!this.level().isClientSide) {
         Entity owner = this.getOwner();
         if (owner != null) {
            Entity entity = entityHitResult.getEntity();
            if (!owner.hasPassenger(entity) && entity != owner) {
               entity.setSecondsOnFire(3);
               JUtils.projectileDamageLogic(this, this.level(), entity, Vec3.ZERO, 5, 1, false, 3.5F, 8, CommonHitPropertyComponent.HitAnimation.MID);
               this.igniteGasoline(entityHitResult.getLocation());
               this.discard();
            }
         }
      }
   }

   protected void onHitBlock(BlockHitResult blockHitResult) {
      MagiciansRedEntity.ignite(this.level(), blockHitResult.getBlockPos());
      if (!this.level().isClientSide()) {
         this.igniteGasoline(blockHitResult.getLocation());
      }

      super.onHitBlock(blockHitResult);
   }

   private void igniteGasoline(Vec3 pos) {
      JSplatterManager.get(this.level()).getHit(pos, s -> s instanceof GasolineSplatter).forEach(s -> ((GasolineSplatter)s).lightOnFire());
   }

   public void addAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.addAdditionalSaveData(tag);
         tag.putBoolean("variation", this.variation);
         tag.putShort("life", (short)this.ticksInAir);
      }
   }

   public void readAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.readAdditionalSaveData(tag);
         this.ticksInAir = tag.getShort("life");
         this.variation = tag.getBoolean("variation");
      }
   }

   public void tick() {
      super.tick();
      if (this.level().isClientSide()) {
         Vec3 vel = this.getDeltaMovement();
         this.level()
            .addParticle(
               ParticleTypes.FLAME,
               this.getX() + (double)(this.random.nextFloat() * 0.5F) - 0.25,
               this.getY() + (double)(this.random.nextFloat() * 0.5F) - 0.25,
               this.getZ() + (double)(this.random.nextFloat() * 0.5F) - 0.25,
               vel.x / 2.0,
               vel.y / 2.0,
               vel.z / 2.0
            );
      } else {
         if (this.inGround) {
            this.discard();
         } else {
            this.ticksInAir++;
            if (this.ticksInAir >= 600) {
               this.discard();
            }
         }

         if (this.getOwner() instanceof LivingEntity owner) {
            if (owner.isAlive()) {
               if (this.variation) {
                  this.inGround = false;
                  this.inGroundTime = 0;
                  double orbitProg = Math.toRadians((double)(this.tickCount * 3) + this.orbitOffset);
                  Vec3 orbitPos = owner.getEyePosition().add(Math.sin(orbitProg) * this.orbitRange, 0.0, Math.cos(orbitProg) * this.orbitRange);
                  Vec3 pos = this.position();
                  Vec3 towardsVel = orbitPos.subtract(pos).normalize().scale(0.2);
                  double stabilization = Math.min(pos.distanceTo(orbitPos), 0.8);
                  this.setDeltaMovement(this.getDeltaMovement().scale(stabilization).add(towardsVel));
                  this.hurtMarked = true;
                  Vec3 nextPos = pos.add(this.getDeltaMovement());
                  EntityHitResult entityHitResult = this.findHitEntity(pos, nextPos);
                  if (entityHitResult != null) {
                     this.onHitEntity(entityHitResult);
                  }

                  this.igniteGasoline(pos);
               }
            } else {
               this.variation = false;
            }
         } else {
            this.discard();
         }
      }
   }
}
