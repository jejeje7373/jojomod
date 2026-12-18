package com.blockclover.combat;

import java.util.Comparator;
import java.util.List;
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
import net.minecraft.world.entity.TraceableEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class MimosaPlantTarget extends Entity implements TraceableEntity {
   private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(MimosaPlantTarget.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Integer> CASTER = SynchedEntityData.defineId(MimosaPlantTarget.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> PATIENT = SynchedEntityData.defineId(MimosaPlantTarget.class, EntityDataSerializers.INT);

   public MimosaPlantTarget(EntityType<? extends MimosaPlantTarget> type, Level level) {
      super(type, level);
      this.noPhysics = true;
      this.setNoGravity(true);
   }

   protected void defineSynchedData(Builder builder) {
      builder.define(WIDTH, 1.0F);
      builder.define(CASTER, -1);
      builder.define(PATIENT, -1);
   }

   void configure(float width, LivingEntity caster, @Nullable LivingEntity patient) {
      this.entityData.set(WIDTH, width);
      this.entityData.set(CASTER, caster.getId());
      this.entityData.set(PATIENT, patient == null ? -1 : patient.getId());
   }

   private boolean sprout() {
      return (Integer)this.entityData.get(PATIENT) >= 0;
   }

   @Nullable
   public Entity getOwner() {
      return this.level().getEntity((Integer)this.entityData.get(CASTER));
   }

   private boolean accepts(@Nullable Entity owner) {
      if (!this.level().isClientSide()) {
         return CloverMimosaCombat.acceptsProjectile(this, owner);
      } else {
         return owner instanceof LivingEntity attacker
               && this.level().getEntity((Integer)this.entityData.get(CASTER)) instanceof LivingEntity caster
               && !CloverLotusCombat.ally(caster, attacker)
            ? !this.sprout()
               || this.level().getEntity((Integer)this.entityData.get(PATIENT)) instanceof LivingEntity patient
                  && patient != attacker
                  && CloverLotusCombat.ally(patient, attacker)
            : false;
      }
   }

   public static Comparator<? super EntityHitResult> arrowOrder(
      AbstractArrow arrow, List<EntityHitResult> contacts, Comparator<? super EntityHitResult> vanilla
   ) {
      boolean crossesSprout = false;

      for (int i = contacts.size() - 1; i >= 0; i--) {
         if (contacts.get(i).getEntity() instanceof MimosaPlantTarget plant) {
            if (!plant.accepts(arrow.getOwner())) {
               contacts.remove(i);
            } else if (plant.sprout()) {
               crossesSprout = true;
            }
         }
      }

      if (crossesSprout && contacts.size() >= 2) {
         Vec3 from = arrow.position();
         return Comparator.<EntityHitResult>comparingDouble(hit -> from.distanceToSqr(hit.getLocation()))
            .thenComparing(hit -> !(hit.getEntity() instanceof MimosaPlantTarget plantx && plantx.sprout()))
            .thenComparing(vanilla);
      } else {
         return vanilla;
      }
   }

   public void onSyncedDataUpdated(EntityDataAccessor<?> field) {
      super.onSyncedDataUpdated(field);
      if (field.equals(WIDTH)) {
         this.refreshDimensions();
      }
   }

   public EntityDimensions getDimensions(Pose pose) {
      return EntityDimensions.scalable((Float)this.entityData.get(WIDTH), 1.8F);
   }

   public boolean canBeHitByProjectile() {
      return true;
   }

   public boolean hurtClient(DamageSource source) {
      return this.accepts(source.getEntity());
   }

   public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
      return CloverMimosaCombat.projectileHit(this, source, amount);
   }

   public void tick() {
   }

   protected void readAdditionalSaveData(ValueInput input) {
   }

   protected void addAdditionalSaveData(ValueOutput output) {
   }
}
