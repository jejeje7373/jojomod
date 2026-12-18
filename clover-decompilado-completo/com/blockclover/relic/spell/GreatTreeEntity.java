package com.blockclover.relic.spell;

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

public final class GreatTreeEntity extends Entity {
   private static final EntityDataAccessor<Integer> CASTER = SynchedEntityData.defineId(GreatTreeEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(GreatTreeEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> HEADROOM = SynchedEntityData.defineId(GreatTreeEntity.class, EntityDataSerializers.FLOAT);

   public GreatTreeEntity(EntityType<? extends GreatTreeEntity> type, Level level) {
      super(type, level);
      this.noPhysics = true;
      this.setNoGravity(true);
   }

   void configure(LivingEntity caster, double radius, double headroom) {
      this.entityData.set(CASTER, caster.getId());
      this.entityData.set(RADIUS, (float)radius);
      this.entityData.set(HEADROOM, (float)headroom);
   }

   public int casterId() {
      return (Integer)this.entityData.get(CASTER);
   }

   @Nullable
   public LivingEntity caster() {
      return this.level().getEntity((Integer)this.entityData.get(CASTER)) instanceof LivingEntity c ? c : null;
   }

   public float radius() {
      return (Float)this.entityData.get(RADIUS);
   }

   public float headroom() {
      return (Float)this.entityData.get(HEADROOM);
   }

   protected void defineSynchedData(Builder builder) {
      builder.define(CASTER, -1);
      builder.define(RADIUS, 6.0F);
      builder.define(HEADROOM, 5.5F);
   }

   public EntityDimensions getDimensions(Pose pose) {
      return EntityDimensions.fixed(1.0F, 1.0F);
   }

   public boolean canBeCollidedWith(@Nullable Entity other) {
      return false;
   }

   public boolean isPickable() {
      return false;
   }

   public boolean canBeHitByProjectile() {
      return false;
   }

   public boolean isPushable() {
      return false;
   }

   public boolean isAttackable() {
      return false;
   }

   public boolean hurtClient(DamageSource source) {
      return false;
   }

   public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
      return false;
   }

   public void tick() {
      if (!this.level().isClientSide() && !GreatTreeSanctuarySpell.owns(this)) {
         this.discard();
      }
   }

   protected void readAdditionalSaveData(ValueInput input) {
   }

   protected void addAdditionalSaveData(ValueOutput output) {
   }
}
