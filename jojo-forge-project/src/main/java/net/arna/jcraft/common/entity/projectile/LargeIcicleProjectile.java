package net.arna.jcraft.common.entity.projectile;

import java.util.Set;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractArrow.Pickup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public class LargeIcicleProjectile extends AbstractArrow {
   public static final BlockParticleOption ICE_PARTICLE = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ICE.defaultBlockState());
   private int ticksInAir;
   private LivingEntity livingOwner;
   private boolean projectile = false;
   private boolean instant = false;
   private boolean lockVelocity = false;
   private static final EntityDataAccessor<Float> SCALE = SynchedEntityData.defineId(LargeIcicleProjectile.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Boolean> IS_INSTANT = SynchedEntityData.defineId(LargeIcicleProjectile.class, EntityDataSerializers.BOOLEAN);
   public static final AzCommand FIRE = AzCommand.create("base_controller", "animation.large_icicle.spawn", AzPlayBehaviors.HOLD_ON_LAST_FRAME);
   public static final AzCommand FIRE_INSTANT = AzCommand.create("base_controller", "animation.large_icicle.spawn_instant", AzPlayBehaviors.HOLD_ON_LAST_FRAME);

   public void lock() {
      this.lockVelocity = true;
   }

   public LargeIcicleProjectile(Level world) {
      super((EntityType)JEntityTypeRegistry.LARGE_ICICLE.get(), world);
   }

   public LargeIcicleProjectile(Level world, @NonNull LivingEntity owner) {
      super((EntityType)JEntityTypeRegistry.LARGE_ICICLE.get(), owner, world);
      if (owner == null) {
         throw new NullPointerException("owner is marked non-null but is null");
      } else {
         this.setNoPhysics(true);
         this.setOwner(owner);
         this.pickup = Pickup.DISALLOWED;
         this.livingOwner = owner;
         this.setSoundEvent(SoundEvents.GLASS_BREAK);
      }
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(SCALE, 1.0F);
      this.entityData.define(IS_INSTANT, false);
   }

   public void setScale(float scale) {
      this.entityData.set(SCALE, scale);
   }

   public float getScale() {
      return (Float)this.entityData.get(SCALE);
   }

   public void setInstant(boolean instant) {
      this.instant = instant;
      this.entityData.set(IS_INSTANT, instant);
   }

   public boolean isInstant() {
      return (Boolean)this.entityData.get(IS_INSTANT);
   }

   public void markProjectile() {
      this.projectile = true;
   }

   public void setDeltaMovement(@NonNull Vec3 deltaMovement) {
      if (deltaMovement == null) {
         throw new NullPointerException("deltaMovement is marked non-null but is null");
      } else if (!this.lockVelocity) {
         super.setDeltaMovement(deltaMovement);
      }
   }

   public void tick() {
      super.tick();
      if (this.livingOwner == null) {
         if (!(this.getOwner() instanceof LivingEntity living)) {
            this.discard();
            return;
         }

         this.livingOwner = living;
      }

      this.ticksInAir++;
      if (this.level().isClientSide) {
         if (this.ticksInAir == 1) {
            double x = this.getX();
            double y = this.getY();
            double z = this.getZ();
            Vec3 velocity = this.getDeltaMovement().normalize();

            for (int i = 0; i < 24; i++) {
               this.level()
                  .addParticle(
                     (ParticleOptions)(this.random.nextBoolean() ? ICE_PARTICLE : ParticleTypes.SNOWFLAKE),
                     x,
                     y,
                     z,
                     (velocity.x + this.random.nextGaussian()) * 0.25,
                     (velocity.y + this.random.nextGaussian()) * 0.25,
                     (velocity.z + this.random.nextGaussian()) * 0.25
                  );
            }
         }
      } else {
         if (this.projectile) {
            Vec3 velocity = this.getDeltaMovement();
            BlockPos blockPos = this.blockPosition();
            BlockPos forward = this.blockPosition().offset((int)velocity.x, (int)velocity.y, (int)velocity.z);
            if (this.ticksInAir <= 30 && !this.level().getBlockState(blockPos).canOcclude() && !this.level().getBlockState(forward).canOcclude()) {
               Vec3 gravity = Vec3.atLowerCornerOf(GravityChangerAPI.getGravityDirection(this).getNormal());
               this.lockVelocity = false;
               this.setDeltaMovement(velocity.scale(0.99));
               this.push(gravity.x * 9.81 / 400.0, gravity.y * 9.81 / 400.0, gravity.z * 9.81 / 400.0);
               this.lockVelocity = true;
               Vec3 pos = this.position();
               Vec3 direction = velocity.normalize();
               Set<LivingEntity> hurt = JUtils.generateHitbox(this.level(), pos.add(direction), 1.75, e -> true);
               boolean hit = false;

               for (LivingEntity living : hurt) {
                  if (!this.cantAttack(living)) {
                     hit = !JUtils.isBlocking(living);
                     LivingEntity target = JUtils.getUserIfStand(living);
                     Vec3 kbVec = direction.scale(0.75);
                     int stun = 15;
                     Attacks.damageLogic(
                        this.level(),
                        target,
                        kbVec,
                        stun,
                        3,
                        false,
                        3.0F,
                        true,
                        4,
                        this.level().damageSources().mobAttack(this.livingOwner),
                        this.livingOwner,
                        CommonHitPropertyComponent.HitAnimation.CRUSH,
                        false,
                        false
                     );
                  }
               }

               if (hit) {
                  Vec3 frontPos = pos.add(direction);
                  JCraft.createParticle(
                     (ServerLevel)this.level(),
                     frontPos.x + this.random.nextGaussian() * 0.25,
                     frontPos.y + this.random.nextGaussian() * 0.25,
                     frontPos.z + this.random.nextGaussian() * 0.25,
                     JParticleType.HIT_SPARK_2
                  );
               }
            } else {
               this.detonate();
            }
         } else if (this.instant) {
            if (this.ticksInAir == 1) {
               this.attack();
            } else if (this.ticksInAir > 10) {
               this.discard();
            }
         } else if (this.ticksInAir < 10) {
            this.setDeltaMovement(this.getDeltaMovement().scale(0.9));
         } else if (this.ticksInAir == 10) {
            this.attack();
         } else if (this.ticksInAir > 50) {
            this.discard();
         }
      }
   }

   private void attack() {
      float scale = (Float)this.entityData.get(SCALE);
      boolean perfect = scale == 1.0F && this.instant;
      Vec3 pos = this.position();
      Vec3 direction = this.getDeltaMovement().normalize();
      Set<LivingEntity> hurt = JUtils.generateHitbox(this.level(), pos.add(direction.scale(1.25 * (double)scale)), 1.75 * (double)scale, e -> true);
      hurt.addAll(JUtils.generateHitbox(this.level(), pos.add(direction.scale(2.25 * (double)scale)), 1.25 * (double)scale, e -> true));
      boolean hit = false;

      for (LivingEntity living : hurt) {
         if (!this.cantAttack(living)) {
            hit = !JUtils.isBlocking(living);
            LivingEntity target = JUtils.getUserIfStand(living);
            Vec3 kbVec = direction.scale(0.75 * (double)scale + (double)(perfect ? 1 : 0));
            int stun = (int)(15.0F * scale);
            if (this.instant) {
               stun += 9;
            }

            Attacks.damageLogic(
               this.level(),
               target,
               kbVec,
               stun,
               3,
               false,
               7.0F * scale + (perfect ? 3.0F : 0.0F),
               true,
               (int)(13.0F * scale),
               this.level().damageSources().mobAttack(this.livingOwner),
               this.livingOwner,
               CommonHitPropertyComponent.HitAnimation.CRUSH,
               false,
               perfect
            );
         }
      }

      if (hit) {
         Vec3 frontPos = pos.add(direction.scale(2.5));
         JCraft.createParticle(
            (ServerLevel)this.level(),
            frontPos.x + this.random.nextGaussian() * 0.25 * (double)scale,
            frontPos.y + this.random.nextGaussian() * 0.25 * (double)scale,
            frontPos.z + this.random.nextGaussian() * 0.25 * (double)scale,
            JParticleType.HIT_SPARK_2
         );
         if (perfect) {
            JComponentPlatformUtils.getShockwaveHandler(this.level()).addShockwave(frontPos, direction, 2.0F);
         }
      }

      this.playSound(SoundEvents.TRIDENT_THROW, 1.0F, 1.0F);
   }

   public void detonate() {
      Vec3 direction = this.getDeltaMovement().normalize();
      double x = this.getX();
      double y = this.getY();
      double z = this.getZ();
      float pitch = -this.getXRot();
      float yaw = -this.getYRot() + 180.0F;

      for (int set = 0; set < 3; set++) {
         for (int i = 0; i < 3; i++) {
            IcicleProjectile icicle = new IcicleProjectile(this.level(), this.livingOwner);
            float yawOffset = 10.0F * (float)(i - 1);
            float pitchOffset = i == 1 ? 10.0F : -10.0F;
            if (set % 2 == 0) {
               pitchOffset = -pitchOffset;
            }

            icicle.moveTo(x, y, z, yaw, pitch);
            JUtils.shoot(icicle, null, pitch + pitchOffset, yaw + yawOffset, 0.0F, 0.5F + 0.5F / (float)(set + 1), 0.0F);
            this.level().addFreshEntity(icicle);
         }

         x += direction.x;
         y += direction.y;
         z += direction.z;
      }

      this.kill();
      this.level().playSound(null, x, y, z, SoundEvents.GLASS_BREAK, SoundSource.NEUTRAL, 1.0F, 0.8F);
   }

   public void onClientRemoval() {
      super.onClientRemoval();
      if (!(Boolean)this.entityData.get(IS_INSTANT)) {
         double x = this.getX();
         double y = this.getY();
         double z = this.getZ();
         Vec3 velocity = this.getDeltaMovement().normalize();

         for (int i = 0; i < 32; i++) {
            this.level()
               .addParticle(
                  (ParticleOptions)(this.random.nextBoolean() ? ICE_PARTICLE : ParticleTypes.SNOWFLAKE),
                  x,
                  y,
                  z,
                  (velocity.x + this.random.nextGaussian()) * 0.5,
                  (velocity.y + this.random.nextGaussian()) * 0.5,
                  (velocity.z + this.random.nextGaussian()) * 0.5
               );
         }
      }
   }

   @NonNull
   public ItemStack getPickupItem() {
      return ItemStack.EMPTY;
   }

   private boolean cantAttack(LivingEntity living) {
      return living == this.livingOwner ? true : this.livingOwner != null && JComponentPlatformUtils.getStandComponent(this.livingOwner).getStand() == living;
   }

   protected void onHit(@NonNull HitResult hitResult) {
      if (hitResult == null) {
         throw new NullPointerException("hitResult is marked non-null but is null");
      } else if (!this.level().isClientSide() && this.projectile) {
         this.detonate();
      }
   }

   protected float getWaterInertia() {
      return 1.0F;
   }

   public void addAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.addAdditionalSaveData(tag);
         tag.putShort("life", (short)this.ticksInAir);
      }
   }

   public void readAdditionalSaveData(@NonNull CompoundTag tag) {
      if (tag == null) {
         throw new NullPointerException("tag is marked non-null but is null");
      } else {
         super.readAdditionalSaveData(tag);
         this.ticksInAir = tag.getShort("life");
      }
   }
}
