package net.arna.jcraft.common.entity.projectile;

import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class RedBindEntity extends JAttackEntity {
   private LivingEntity boundEntity;
   private float boundHealth;
   private boolean hasExploded = false;
   public static final int LIFE_TIME = 60;
   private int timeLeft = 60;
   private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(RedBindEntity.class, EntityDataSerializers.FLOAT);
   private static final AzCommand IDLE = AzCommand.create("base_controller", "animation.red_bind.idle", AzPlayBehaviors.LOOP);
   private static final AzCommand EXPLODE = AzCommand.create("base_controller", "animation.red_bind.explode");

   public float getBoundWidth() {
      return (Float)this.entityData.get(WIDTH);
   }

   public void setBoundEntity(@NonNull LivingEntity boundEntity) {
      if (boundEntity == null) {
         throw new NullPointerException("boundEntity is marked non-null but is null");
      } else {
         this.boundEntity = boundEntity;
         this.boundHealth = boundEntity.getHealth();
         this.entityData.set(WIDTH, (float)boundEntity.getBoundingBox().getSize());
         this.startRiding(boundEntity, true);
         boundEntity.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.STANDLESS.get(), this.timeLeft, 0, true, false));
      }
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(WIDTH, 1.0F);
   }

   public RedBindEntity(Level world) {
      super((EntityType<? extends LivingEntity>)JEntityTypeRegistry.RED_BIND.get(), world);
   }

   public double getPassengersRidingOffset() {
      return -1.0;
   }

   public void tick() {
      if (this.level().isClientSide) {
         if (this.isAlive()) {
            IDLE.sendForEntity(this);
         }
      } else {
         if (this.boundEntity == null) {
            if (this.getVehicle() instanceof LivingEntity living) {
               this.setBoundEntity(living);
            }
         } else if (!this.isPassenger() && !this.hasExploded) {
            this.detonate();
         }

         if (this.boundEntity == null) {
            this.discard();
         } else if (!this.hasExploded && (--this.timeLeft <= 0 || this.boundEntity.getHealth() < this.boundHealth)) {
            this.detonate();
         }

         if (this.boundEntity != null && this.boundEntity.getEffect((MobEffect)JStatusRegistry.STANDLESS.get()) == null) {
            this.boundEntity.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.STANDLESS.get(), 2, 0, true, false));
         }
      }

      super.tick();
   }

   private void detonate() {
      if (this.master != null) {
         Vec3 vel = this.boundEntity.position().add(0.0, 0.5, 0.0).subtract(this.master.position());
         Vec3 launch = vel.normalize().scale(1.25);
         Attacks.damageLogic(
            this.boundEntity.level(),
            this.boundEntity,
            launch,
            20,
            3,
            true,
            6.0F,
            false,
            4,
            this.level().damageSources().mobAttack(this.master),
            this.master,
            CommonHitPropertyComponent.HitAnimation.MID,
            false,
            true
         );
      }

      EXPLODE.sendForEntity(this);
      this.hasExploded = true;
      this.kill();
   }

   public boolean fireImmune() {
      return true;
   }

   @Nullable
   protected SoundEvent getHurtSound(@NonNull DamageSource source) {
      if (source == null) {
         throw new NullPointerException("source is marked non-null but is null");
      } else {
         return SoundEvents.LAVA_EXTINGUISH;
      }
   }

   @Nullable
   protected SoundEvent getDeathSound() {
      return SoundEvents.LAVA_EXTINGUISH;
   }

   public boolean isNoGravity() {
      return true;
   }

   public void addAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.addAdditionalSaveData(tag);
         this.writeMasterNbt(tag);
      }
   }

   public void readAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.readAdditionalSaveData(tag);
         this.readMasterNbt(tag);
      }
   }
}
