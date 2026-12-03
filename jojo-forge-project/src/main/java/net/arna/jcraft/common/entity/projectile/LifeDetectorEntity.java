package net.arna.jcraft.common.entity.projectile;

import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.common.util.IOwnable;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public class LifeDetectorEntity extends JAttackEntity {
   private static final EntityDataAccessor<Boolean> EXPLODED = SynchedEntityData.defineId(LifeDetectorEntity.class, EntityDataSerializers.BOOLEAN);
   private LivingEntity target;
   public static final AzCommand EXPLODE = AzCommand.create("base_controller", "animation.detector.explode");

   public boolean hasExploded() {
      return (Boolean)this.entityData.get(EXPLODED);
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(EXPLODED, false);
   }

   public LifeDetectorEntity(Level world) {
      super((EntityType<? extends LivingEntity>)JEntityTypeRegistry.LIFE_DETECTOR.get(), world);
   }

   public boolean canAttack(@Nullable LivingEntity target) {
      if (target == null || this.master == null) {
         return false;
      } else if (target == this || target == this.master) {
         return false;
      } else if (target.isPassengerOfSameVehicle(this.master)) {
         return false;
      } else {
         if (target instanceof IOwnable ownable && ownable.getMaster() == this.master) {
            return false;
         }

         return target.canBeSeenAsEnemy() && target.isAlive() && JUtils.canDamage(this.level().damageSources().mobAttack(this.master), target);
      }
   }

   private void explode() {
      this.setDeltaMovement(0.0, 0.0, 0.0);
      this.hurtMarked = true;
      Vec3 pos = this.position();

      for (LivingEntity living : JUtils.generateHitbox(this.level(), pos, 2.25, e -> true)) {
         if (this.canAttack(living)) {
            LivingEntity target = JUtils.getUserIfStand(living);
            Vec3 kbVec = target.position().subtract(pos).normalize();
            Attacks.damageLogic(
               this.level(),
               target,
               kbVec,
               10,
               1,
               false,
               5.0F,
               true,
               9,
               this.level().damageSources().mobAttack(this.master),
               this.master,
               CommonHitPropertyComponent.HitAnimation.MID,
               false
            );
         }
      }

      this.entityData.set(EXPLODED, true);
      this.playSound(SoundEvents.FIRECHARGE_USE, 1.0F, 1.0F);
      EXPLODE.sendForEntity(this);
      this.kill();
   }

   public void tick() {
      super.tick();
      if (this.master == null) {
         this.kill();
      }

      if (!this.hasExploded()) {
         if (this.level().isClientSide) {
            this.level()
               .addParticle(
                  ParticleTypes.FLAME,
                  this.getX() + (double)this.random.nextFloat() - 0.5,
                  this.getY() + (double)this.random.nextFloat() - 0.5,
                  this.getZ() + (double)this.random.nextFloat() - 0.5,
                  0.0,
                  0.0,
                  0.0
               );
         } else {
            if (this.target != null) {
               if (this.target.isAlive()) {
                  Vec3 eyePos = this.target.getEyePosition();
                  this.lookAt(Anchor.EYES, eyePos);
                  if (this.distanceToSqr(eyePos) < 2.5) {
                     this.explode();
                  }
               } else {
                  this.target = null;
               }
            } else if (this.tickCount % 2 == 0) {
               LivingEntity finalTarget = null;

               for (LivingEntity t : this.level().getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(32.0), EntitySelector.ENTITY_STILL_ALIVE)) {
                  if (this.canAttack(t)) {
                     if (finalTarget == null) {
                        finalTarget = t;
                     } else if (t.position().distanceToSqr(this.position()) < finalTarget.position().distanceToSqr(this.position())) {
                        finalTarget = t;
                     }
                  }
               }

               this.target = finalTarget;
            }

            if (!this.hasExploded() && (this.tickCount >= 300 || this.getHealth() <= 0.0F)) {
               this.explode();
            }

            this.setDeltaMovement(this.getDeltaMovement().add(this.getLookAngle().scale(0.5)).scale(0.25));
            this.hurtMarked = true;
         }
      }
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

   public boolean startRiding(@NonNull Entity entity, boolean force) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      } else {
         return false;
      }
   }

   public static Builder createDetectorAttributes() {
      return createLivingAttributes()
         .add(Attributes.MAX_HEALTH, 10.0)
         .add(Attributes.KNOCKBACK_RESISTANCE)
         .add(Attributes.MOVEMENT_SPEED)
         .add(Attributes.ARMOR)
         .add(Attributes.ARMOR_TOUGHNESS);
   }

   @NonNull
   protected AABB makeBoundingBox() {
      double x = this.getX();
      double y = this.getY();
      double z = this.getZ();
      double s = this.hasExploded() ? 0.1 : 0.5;
      return new AABB(x + s, y + s, z + s, x - s, y - s, z - s);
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
