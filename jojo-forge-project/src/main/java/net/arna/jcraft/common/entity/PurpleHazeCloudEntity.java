package net.arna.jcraft.common.entity;

import java.util.Stack;
import lombok.NonNull;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.common.entity.stand.AbstractPurpleHazeEntity;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

public class PurpleHazeCloudEntity extends Entity {
   public static int MAX_AGE = 100;
   private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(PurpleHazeCloudEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Integer> POISON_TYPE = SynchedEntityData.defineId(PurpleHazeCloudEntity.class, EntityDataSerializers.INT);
   @Nullable
   private LivingEntity owner;

   public PurpleHazeCloudEntity(Level world, float radius, AbstractPurpleHazeEntity.PoisonType poisonType) {
      this(world);
      this.setRadius(radius);
      if (poisonType != null) {
         this.entityData.set(POISON_TYPE, poisonType.ordinal());
      }
   }

   public float getRadius() {
      return (Float)this.entityData.get(RADIUS);
   }

   public AbstractPurpleHazeEntity.PoisonType getPoisonType() {
      return AbstractPurpleHazeEntity.PoisonType.values()[this.entityData.get(POISON_TYPE)];
   }

   public void setRadius(float radius) {
      this.entityData.set(RADIUS, radius);
   }

   public PurpleHazeCloudEntity(Level world) {
      super((EntityType)JEntityTypeRegistry.PURPLE_HAZE_CLOUD.get(), world);
   }

   protected void defineSynchedData() {
      this.entityData.define(RADIUS, 1.0F);
      this.entityData.define(POISON_TYPE, 0);
   }

   protected void readAdditionalSaveData(CompoundTag nbt) {
      this.tickCount = nbt.getInt("Age");
      this.setRadius(nbt.getFloat("Radius"));
      this.entityData.set(POISON_TYPE, nbt.getInt("PoisonType"));
   }

   protected void addAdditionalSaveData(CompoundTag nbt) {
      nbt.putInt("Age", this.tickCount);
      nbt.putFloat("Radius", this.getRadius());
      nbt.putInt("PoisonType", (Integer)this.entityData.get(POISON_TYPE));
   }

   public void tick() {
      super.tick();
      float radius = this.getRadius();
      AbstractPurpleHazeEntity.PoisonType poisonType = this.getPoisonType();
      if (this.level().isClientSide()) {
         double x = this.getX();
         double y = this.getY();
         double z = this.getZ();

         for (int i = 0; (float)i < radius; i++) {
            this.level()
               .addParticle(
                  (ParticleOptions)JParticleTypeRegistry.PURPLE_HAZE_CLOUD.get(),
                  false,
                  x + this.random.nextGaussian() * (double)radius / 2.0,
                  y + this.random.nextGaussian() * (double)radius / 2.0,
                  z + this.random.nextGaussian() * (double)radius / 2.0,
                  0.0,
                  0.0,
                  0.0
               );

            this.level()
               .addParticle(
                  switch (poisonType) {
                     case HARMING -> (SimpleParticleType)JParticleTypeRegistry.PURPLE_HAZE_PARTICLE.get();
                     case NULLIFYING -> ParticleTypes.POOF;
                     case DEBILITATING -> ParticleTypes.SQUID_INK;
                  },
                  false,
                  x + this.random.nextGaussian() * (double)radius / 2.0,
                  y + this.random.nextGaussian() * (double)radius / 2.0,
                  z + this.random.nextGaussian() * (double)radius / 2.0,
                  0.0,
                  0.0,
                  0.0
               );
         }
      } else {
         this.setRadius(radius - 0.025F);
         if (this.getRadius() <= 0.0F || this.tickCount >= MAX_AGE) {
            this.discard();
            return;
         }

         this.level().getEntities(this, this.getBoundingBox(), EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(EntitySelector.ENTITY_STILL_ALIVE)).forEach(entity -> {
            if (entity instanceof LivingEntity living) {
               switch (poisonType) {
                  case HARMING:
                     AbstractPurpleHazeEntity.infect(living, 4, this.owner);
                     break;
                  case NULLIFYING:
                     Stack<MobEffect> toRemove = new Stack<>();
                     living.getActiveEffects().forEach(statusEffectInstance -> {
                        MobEffect effectType = statusEffectInstance.getEffect();
                        if (effectType != JStatusRegistry.DAZED.get() && effectType != JStatusRegistry.KNOCKDOWN.get()) {
                           toRemove.add(effectType);
                        }
                     });
                     toRemove.forEach(living::removeEffect);
                     break;
                  case DEBILITATING:
                     AbstractPurpleHazeEntity.infect(living, 3, MobEffects.BLINDNESS);
                     AbstractPurpleHazeEntity.infect(living, 3, MobEffects.MOVEMENT_SLOWDOWN);
                     AbstractPurpleHazeEntity.infect(living, 3, MobEffects.WEAKNESS);
               }
            }
         });
      }
   }

   public void onSyncedDataUpdated(@NonNull EntityDataAccessor<?> data) {
      if (data == null) {
         throw new NullPointerException("data is marked non-null but is null");
      } else {
         if (RADIUS.equals(data)) {
            this.refreshDimensions();
         }

         super.onSyncedDataUpdated(data);
      }
   }

   @NonNull
   protected AABB makeBoundingBox() {
      float radius = this.getRadius();
      double x = this.getX();
      double y = this.getY();
      double z = this.getZ();
      return new AABB(x - (double)radius, y - (double)radius, z - (double)radius, x + (double)radius, y + (double)radius, z + (double)radius);
   }

   @Nullable
   public LivingEntity getOwner() {
      return this.owner;
   }

   public void setOwner(@Nullable LivingEntity owner) {
      this.owner = owner;
   }
}
