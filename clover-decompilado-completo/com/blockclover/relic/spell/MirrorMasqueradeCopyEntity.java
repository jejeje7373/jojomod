package com.blockclover.relic.spell;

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

public final class MirrorMasqueradeCopyEntity extends Entity {
   private static final float WIDTH = 0.6F;
   private static final float HEIGHT = 1.8F;
   private static final EntityDataAccessor<Integer> CASTER = SynchedEntityData.defineId(MirrorMasqueradeCopyEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> INDEX = SynchedEntityData.defineId(MirrorMasqueradeCopyEntity.class, EntityDataSerializers.INT);
   public static volatile Predicate<MirrorMasqueradeCopyEntity> clientPickable = copy -> true;

   public MirrorMasqueradeCopyEntity(EntityType<? extends MirrorMasqueradeCopyEntity> type, Level level) {
      super(type, level);
      this.noPhysics = true;
      this.setNoGravity(true);
   }

   void configure(LivingEntity caster, int index) {
      this.entityData.set(CASTER, caster.getId());
      this.entityData.set(INDEX, index);
      this.refreshDimensions();
   }

   @Nullable
   public LivingEntity caster() {
      return this.level().getEntity((Integer)this.entityData.get(CASTER)) instanceof LivingEntity c ? c : null;
   }

   public int copyIndex() {
      return (Integer)this.entityData.get(INDEX);
   }

   protected void defineSynchedData(Builder builder) {
      builder.define(CASTER, -1);
      builder.define(INDEX, 0);
   }

   public EntityDimensions getDimensions(Pose pose) {
      return EntityDimensions.fixed(0.6F, 1.8F);
   }

   public boolean canBeCollidedWith(@Nullable Entity other) {
      return false;
   }

   public boolean isPushable() {
      return false;
   }

   public boolean isPickable() {
      return this.isAlive() && (!this.level().isClientSide() || clientPickable.test(this));
   }

   public boolean canBeHitByProjectile() {
      return this.isAlive();
   }

   public boolean hurtClient(DamageSource source) {
      return true;
   }

   public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
      return MirrorMasqueradeSpell.onEntityHurt(this, source);
   }

   public void tick() {
      if (!this.level().isClientSide() && !MirrorMasqueradeSpell.owns(this)) {
         this.discard();
      }
   }

   protected void readAdditionalSaveData(ValueInput input) {
   }

   protected void addAdditionalSaveData(ValueOutput output) {
   }
}
