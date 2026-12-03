package net.arna.jcraft.common.entity.projectile;

import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JItemRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class KnifeProjectile extends AbstractArrow {
   private static final EntityDataAccessor<Boolean> LIGHTNING = SynchedEntityData.defineId(KnifeProjectile.class, EntityDataSerializers.BOOLEAN);
   public boolean explosive = false;
   private int ticksInAir;
   private boolean delayed = false;
   private boolean delayFired = false;
   private int delayTime;

   public KnifeProjectile(Level world) {
      super((EntityType)JEntityTypeRegistry.KNIFE.get(), world);
   }

   public KnifeProjectile(Level world, LivingEntity owner) {
      super((EntityType)JEntityTypeRegistry.KNIFE.get(), owner, world);
   }

   public Boolean getLightning() {
      return (Boolean)this.entityData.get(LIGHTNING);
   }

   public void setLightning(Boolean li) {
      this.entityData.set(LIGHTNING, li);
   }

   public void setDelayedLightning(int dt) {
      this.setLightning(true);
      this.delayed = true;
      this.delayTime = dt;
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(LIGHTNING, false);
   }

   @NonNull
   public ItemStack getPickupItem() {
      return new ItemStack((ItemLike)JItemRegistry.KNIFE.get());
   }

   public void tick() {
      super.tick();
      if (!this.inGround) {
         this.ticksInAir++;
      }

      if (!this.getLightning()) {
         if (this.ticksInAir > 640 && !this.level().isClientSide) {
            this.discard();
         }
      } else if (this.level().isClientSide) {
         double x = this.getX();
         double y = this.getY();
         double z = this.getZ();
         this.level().addParticle(ParticleTypes.ELECTRIC_SPARK, x, y, z, 0.0, 0.0, 0.0);
         this.level().addParticle(ParticleTypes.ELECTRIC_SPARK, (x + this.xo) / 2.0, (y + this.yo) / 2.0, (z + this.zo) / 2.0, 0.0, 0.0, 0.0);
      } else {
         if (this.ticksInAir > 200 || this.inGround) {
            if (this.explosive) {
               this.explode();
            }

            this.discard();
         }

         if (this.delayed) {
            this.delayTime--;
            Entity owner = this.getOwner();
            if (owner != null) {
               if (this.delayTime >= 1) {
                  this.setDeltaMovement(this.getDeltaMovement().scale(0.5));
               } else if (!this.delayFired) {
                  Vec3 eP = owner.getEyePosition();
                  Vec3 rangeMod = owner.getLookAngle().scale(24.0);
                  EntityHitResult eHit = ProjectileUtil.getEntityHitResult(
                     owner, eP, eP.add(rangeMod), owner.getBoundingBox().inflate(24.0), EntitySelector.LIVING_ENTITY_STILL_ALIVE, 576.0
                  );
                  HitResult hitResult = this.level().clip(new ClipContext(eP, eP.add(rangeMod), Block.COLLIDER, Fluid.NONE, owner));
                  this.playSound((SoundEvent)JSoundRegistry.TWOH_SHOOT.get(), 1.0F, 1.0F);
                  Vec3 hitPos = hitResult.getLocation();
                  if (eHit != null) {
                     hitPos = eHit.getLocation();
                  }

                  this.setDeltaMovement(new Vec3(hitPos.x - this.getX(), hitPos.y - this.getY(), hitPos.z - this.getZ()).normalize());
                  this.hasImpulse = true;
                  this.delayFired = true;
               }
            }
         }
      }
   }

   private void explode() {
      double x = this.getX();
      double y = this.getY();
      double z = this.getZ();
      JCraft.createParticle((ServerLevel)this.level(), x, y, z, JParticleType.FLASH);
      if (!this.isSilent()) {
         this.level().playSound(null, x, y, z, (SoundEvent)JSoundRegistry.TWOH_SHOOT.get(), SoundSource.PLAYERS, 0.5F, 0.5F);
      }

      Entity owner = this.getOwner();
      Vec3 pos = this.position();

      for (LivingEntity living : JUtils.generateHitbox(this.level(), pos, 1.5, e -> !e.isPassengerOfSameVehicle(owner))) {
         LivingEntity target = JUtils.getUserIfStand(living);
         Vec3 kbVec = target.position().subtract(pos).normalize();
         Attacks.damageLogic(
            this.level(),
            target,
            kbVec,
            10,
            1,
            false,
            1.0F,
            true,
            9,
            this.level().damageSources().indirectMagic(owner, this),
            this.getOwner(),
            CommonHitPropertyComponent.HitAnimation.MID,
            false
         );
      }
   }

   public void thunderHit(@NonNull ServerLevel world, @NonNull LightningBolt lightning) {
      if (world == null) {
         throw new NullPointerException("world is marked non-null but is null");
      } else if (lightning == null) {
         throw new NullPointerException("lightning is marked non-null but is null");
      } else {
         this.setLightning(true);
      }
   }

   protected void onHitEntity(@NonNull EntityHitResult entityHitResult) {
      if (entityHitResult == null) {
         throw new NullPointerException("entityHitResult is marked non-null but is null");
      } else if (!this.level().isClientSide) {
         if (!this.delayed || this.delayTime <= 1) {
            Entity entity = entityHitResult.getEntity();
            Entity owner = this.getOwner();
            if ((owner == null || !owner.hasPassenger(entity)) && entity != owner) {
               if (this.isOnFire()) {
                  entity.setSecondsOnFire(5);
               }

               int blockstun = 4;
               int stunT = 0;
               if (this.getLightning()) {
                  stunT = 20;
                  blockstun = 6;
               } else {
                  this.spawnAtLocation(this.getPickupItem(), 0.1F);
               }

               if (this.explosive) {
                  this.explode();
               }

               JUtils.projectileDamageLogic(
                  this,
                  this.level(),
                  entity,
                  Vec3.ZERO,
                  stunT,
                  1,
                  false,
                  2.0F,
                  blockstun,
                  CommonHitPropertyComponent.HitAnimation.MID,
                  false,
                  false,
                  this.getLightning()
               );
               this.playSound(SoundEvents.TRIDENT_HIT, 1.0F, 1.0F);
               if (entity instanceof LivingEntity living) {
                  JComponentPlatformUtils.getMiscData(living).stab();
               }

               this.discard();
            }
         }
      }
   }

   public void addAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.addAdditionalSaveData(tag);
         tag.putShort("life", (short)this.ticksInAir);
         tag.putBoolean("lightning", this.getLightning());
      }
   }

   public void readAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.readAdditionalSaveData(tag);
         this.ticksInAir = tag.getShort("life");
         this.setLightning(tag.getBoolean("lightning"));
      }
   }
}
