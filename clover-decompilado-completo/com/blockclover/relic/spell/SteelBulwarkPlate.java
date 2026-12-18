package com.blockclover.relic.spell;

import java.util.function.BiPredicate;
import java.util.function.Predicate;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.syncher.SynchedEntityData.Builder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

public final class SteelBulwarkPlate extends Entity {
   private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(SteelBulwarkPlate.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(SteelBulwarkPlate.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Integer> CASTER = SynchedEntityData.defineId(SteelBulwarkPlate.class, EntityDataSerializers.INT);
   public static volatile BiPredicate<SteelBulwarkPlate, Entity> clientPasses = (plate, player) -> false;
   public static volatile Predicate<SteelBulwarkPlate> clientPickable = plate -> true;

   public SteelBulwarkPlate(EntityType<? extends SteelBulwarkPlate> type, Level level) {
      super(type, level);
      this.noPhysics = true;
      this.setNoGravity(true);
   }

   void configure(LivingEntity caster, double width, double height) {
      this.entityData.set(CASTER, caster.getId());
      this.entityData.set(WIDTH, (float)width);
      this.entityData.set(HEIGHT, (float)height);
      this.refreshDimensions();
   }

   @Nullable
   public LivingEntity caster() {
      return this.level().getEntity((Integer)this.entityData.get(CASTER)) instanceof LivingEntity c ? c : null;
   }

   protected void defineSynchedData(Builder builder) {
      builder.define(WIDTH, 1.0F);
      builder.define(HEIGHT, 1.0F);
      builder.define(CASTER, -1);
   }

   public void onSyncedDataUpdated(EntityDataAccessor<?> field) {
      super.onSyncedDataUpdated(field);
      if (field.equals(WIDTH) || field.equals(HEIGHT)) {
         this.refreshDimensions();
      }
   }

   public EntityDimensions getDimensions(Pose pose) {
      return EntityDimensions.fixed((Float)this.entityData.get(WIDTH), (Float)this.entityData.get(HEIGHT));
   }

   public boolean canBeCollidedWith(@Nullable Entity other) {
      if (other == null || other.getBoundingBox().intersects(this.getBoundingBox())) {
         return false;
      } else if (this.level().isClientSide()) {
         return !clientPasses.test(this, other);
      } else {
         LivingEntity caster = this.caster();
         return caster != null && other instanceof LivingEntity body && SteelBulwarkSpell.foe(caster, body);
      }
   }

   public boolean isPickable() {
      return !this.level().isClientSide() || clientPickable.test(this);
   }

   public boolean canBeHitByProjectile() {
      return this.isAlive();
   }

   public boolean isPushable() {
      return false;
   }

   public boolean hurtClient(DamageSource source) {
      return true;
   }

   public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
      return SteelBulwarkSpell.blow(this, source, amount);
   }

   public void tick() {
      if (!this.level().isClientSide() && !SteelBulwarkSpell.owns(this)) {
         this.discard();
      }
   }

   protected void readAdditionalSaveData(ValueInput input) {
   }

   protected void addAdditionalSaveData(ValueOutput output) {
   }
}
