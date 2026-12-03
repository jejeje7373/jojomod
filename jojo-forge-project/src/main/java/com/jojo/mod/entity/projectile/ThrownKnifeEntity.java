package com.jojo.mod.entity.projectile;

import com.jojo.mod.combat.CombatTargetRules;
import com.jojo.mod.registry.ModEntities;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.stand.theworld.TheWorldCombatHandler;
import com.jojo.mod.stand.theworld.TheWorldTimeStopManager;
import com.jojo.mod.stand.theworld.TheWorldTimeStopOwnerRelation;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class ThrownKnifeEntity extends ThrowableItemProjectile {
   private static final int EMBEDDED_LIFETIME_TICKS = 600;
   private static final int FLYING_LIFETIME_TICKS = 600;
   private static final double EMBEDDED_CENTER_OFFSET = 0.34;
   private static final int CHECKMATE_APPROACH_TICKS = 12;
   private static final double CHECKMATE_APPROACH_START_SPEED = 0.16;
   private static final double CHECKMATE_APPROACH_DISTANCE = calculateCheckmateApproachDistance();
   private static final EntityDataAccessor<Float> DAMAGE = SynchedEntityData.defineId(ThrownKnifeEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Integer> STUN_TICKS = SynchedEntityData.defineId(ThrownKnifeEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Boolean> IGNORE_IFRAMES = SynchedEntityData.defineId(ThrownKnifeEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> EMBEDDED = SynchedEntityData.defineId(ThrownKnifeEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Float> EMBEDDED_DIRECTION_X = SynchedEntityData.defineId(ThrownKnifeEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> EMBEDDED_DIRECTION_Y = SynchedEntityData.defineId(ThrownKnifeEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> EMBEDDED_DIRECTION_Z = SynchedEntityData.defineId(ThrownKnifeEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Boolean> CHECKMATE_MOTION = SynchedEntityData.defineId(ThrownKnifeEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Integer> CHECKMATE_APPROACH_AGE = SynchedEntityData.defineId(
      ThrownKnifeEntity.class, EntityDataSerializers.INT
   );
   private static final EntityDataAccessor<Float> CHECKMATE_RELEASE_X = SynchedEntityData.defineId(ThrownKnifeEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> CHECKMATE_RELEASE_Y = SynchedEntityData.defineId(ThrownKnifeEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> CHECKMATE_RELEASE_Z = SynchedEntityData.defineId(ThrownKnifeEntity.class, EntityDataSerializers.FLOAT);
   private int embeddedTicks;
   private double embeddedX;
   private double embeddedY;
   private double embeddedZ;
   private boolean hasEmbeddedPosition;
   private final Set<UUID> piercedEntityUuids = new HashSet<>();

   public ThrownKnifeEntity(EntityType<? extends ThrownKnifeEntity> type, Level level) {
      super(type, level);
   }

   public ThrownKnifeEntity(Level level, LivingEntity owner) {
      super((EntityType)ModEntities.THROWN_KNIFE.get(), owner, level);
   }

   public ThrownKnifeEntity(Level level, double x, double y, double z) {
      super((EntityType)ModEntities.THROWN_KNIFE.get(), x, y, z, level);
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(DAMAGE, 2.25F);
      this.entityData.define(STUN_TICKS, 8);
      this.entityData.define(IGNORE_IFRAMES, true);
      this.entityData.define(EMBEDDED, false);
      this.entityData.define(EMBEDDED_DIRECTION_X, 0.0F);
      this.entityData.define(EMBEDDED_DIRECTION_Y, 0.0F);
      this.entityData.define(EMBEDDED_DIRECTION_Z, 1.0F);
      this.entityData.define(CHECKMATE_MOTION, false);
      this.entityData.define(CHECKMATE_APPROACH_AGE, 0);
      this.entityData.define(CHECKMATE_RELEASE_X, 0.0F);
      this.entityData.define(CHECKMATE_RELEASE_Y, 0.0F);
      this.entityData.define(CHECKMATE_RELEASE_Z, 0.0F);
   }

   public void setCombatValues(float damage, int stunTicks, boolean ignoreIFrames) {
      this.entityData.set(DAMAGE, Math.max(0.0F, damage));
      this.entityData.set(STUN_TICKS, Math.max(0, stunTicks));
      this.entityData.set(IGNORE_IFRAMES, ignoreIFrames);
   }

   public void configureCheckmateTimeStopMotion(Vec3 releaseVelocity) {
      Vec3 safeRelease = releaseVelocity == null ? Vec3.ZERO : releaseVelocity;
      Vec3 direction = safeRelease.lengthSqr() > 1.0E-7 ? safeRelease.normalize() : new Vec3(0.0, 0.0, 1.0);
      this.entityData.set(CHECKMATE_RELEASE_X, (float)safeRelease.x);
      this.entityData.set(CHECKMATE_RELEASE_Y, (float)safeRelease.y);
      this.entityData.set(CHECKMATE_RELEASE_Z, (float)safeRelease.z);
      this.entityData.set(CHECKMATE_APPROACH_AGE, 0);
      this.entityData.set(CHECKMATE_MOTION, true);
      this.setNoGravity(true);
      this.noPhysics = false;
      this.setDeltaMovement(direction.scale(0.16));
   }

   public static double getCheckmateApproachDistance() {
      return CHECKMATE_APPROACH_DISTANCE;
   }

   private static double calculateCheckmateApproachDistance() {
      double distance = 0.0;

      for (int age = 0; age < 12; age++) {
         double progress = ((double)age + 1.0) / 12.0;
         double smooth = progress * progress * (3.0 - 2.0 * progress);
         distance += 0.16 * (1.0 - smooth);
      }

      return distance;
   }

   protected Item getDefaultItem() {
      return (Item)ModItems.THROWING_KNIFE.get();
   }

   protected boolean canHitEntity(Entity target) {
      if (!CombatTargetRules.canReceiveJojoAttack(this.getOwner(), target)) {
         return false;
      } else {
         Entity owner = this.getOwner();
         if (owner != null && TheWorldTimeStopOwnerRelation.isOwnerActorOrVehicle(owner.getUUID(), target)) {
            return false;
         } else {
            return !this.level().isClientSide() && this.piercedEntityUuids.contains(target.getUUID()) ? false : super.canHitEntity(target);
         }
      }
   }

   protected void onHitEntity(EntityHitResult result) {
      if (!this.level().isClientSide()) {
         Entity hit = result.getEntity();
         Entity owner = this.getOwner();
         if (this.piercedEntityUuids.add(hit.getUUID())) {
            if (hit instanceof LivingEntity target && owner instanceof LivingEntity attacker) {
               TheWorldCombatHandler.applyDirectHit(
                  attacker,
                  target,
                  (Float)this.entityData.get(DAMAGE),
                  (Integer)this.entityData.get(STUN_TICKS),
                  0.05,
                  (Boolean)this.entityData.get(IGNORE_IFRAMES)
               );
            }
         }
      }
   }

   protected void onHit(HitResult result) {
      Vec3 impactVelocity = this.getDeltaMovement();
      super.onHit(result);
      if (result instanceof BlockHitResult blockHit && !this.isRemoved()) {
         this.embedInBlock(blockHit, impactVelocity);
      }
   }

   public void tick() {
      if (this.isEmbedded()) {
         this.tickEmbedded();
      } else {
         this.startOwnedTimeStopMotionIfNeeded();
         if (!this.tickCheckmateTimeStopMotion()) {
            super.tick();
            if (this.isEmbedded()) {
               this.freezeAtEmbeddedPosition();
            } else {
               if (!this.level().isClientSide() && (this.tickCount > 600 || this.getY() < (double)(this.level().getMinBuildHeight() - 16))) {
                  this.discard();
               }
            }
         }
      }
   }

   public boolean isEmbedded() {
      return (Boolean)this.entityData.get(EMBEDDED);
   }

   public Vec3 getEmbeddedDirection() {
      Vec3 direction = new Vec3(
         (double)((Float)this.entityData.get(EMBEDDED_DIRECTION_X)).floatValue(),
         (double)((Float)this.entityData.get(EMBEDDED_DIRECTION_Y)).floatValue(),
         (double)((Float)this.entityData.get(EMBEDDED_DIRECTION_Z)).floatValue()
      );
      return direction.lengthSqr() > 1.0E-7 ? direction.normalize() : new Vec3(0.0, 0.0, 1.0);
   }

   public Vec3 getCheckmateReleaseDirection() {
      Vec3 releaseVelocity = this.getCheckmateReleaseVelocity();
      return releaseVelocity.lengthSqr() > 1.0E-7 ? releaseVelocity.normalize() : new Vec3(0.0, 0.0, 1.0);
   }

   public boolean isHoldingForCheckmate() {
      return (Boolean)this.entityData.get(CHECKMATE_MOTION) && (Integer)this.entityData.get(CHECKMATE_APPROACH_AGE) >= 12;
   }

   private void startOwnedTimeStopMotionIfNeeded() {
      if (!this.level().isClientSide()
         && !(Boolean)this.entityData.get(CHECKMATE_MOTION)
         && this.level() instanceof ServerLevel serverLevel
         && this.isOwningTimeStopActive(serverLevel)) {
         Vec3 releaseVelocity = this.getDeltaMovement();
         if (!(releaseVelocity.lengthSqr() <= 1.0E-7)) {
            this.configureCheckmateTimeStopMotion(releaseVelocity);
         }
      }
   }

   private boolean tickCheckmateTimeStopMotion() {
      if (!(Boolean)this.entityData.get(CHECKMATE_MOTION)) {
         return false;
      } else if (!this.level().isClientSide() && this.level() instanceof ServerLevel serverLevel && !this.isOwningTimeStopActive(serverLevel)) {
         this.releaseFromCheckmateTimeStop();
         return false;
      } else {
         int age = (Integer)this.entityData.get(CHECKMATE_APPROACH_AGE);
         if (age >= 12) {
            this.setDeltaMovement(Vec3.ZERO);
            this.setNoGravity(true);
            this.noPhysics = true;
            this.hasImpulse = false;
            return true;
         } else {
            float progress = Mth.clamp(((float)age + 1.0F) / 12.0F, 0.0F, 1.0F);
            float smooth = progress * progress * (3.0F - 2.0F * progress);
            double speed = 0.16 * (1.0 - (double)smooth);
            this.setNoGravity(true);
            this.noPhysics = false;
            this.setDeltaMovement(this.getCheckmateReleaseDirection().scale(speed));
            if (!this.level().isClientSide()) {
               this.entityData.set(CHECKMATE_APPROACH_AGE, age + 1);
            }

            return false;
         }
      }
   }

   private boolean isOwningTimeStopActive(ServerLevel level) {
      if (!TheWorldTimeStopManager.isActive(level)) {
         return false;
      } else {
         UUID stopOwner = TheWorldTimeStopManager.getOwner(level);
         Entity projectileOwner = this.getOwner();
         return stopOwner != null && projectileOwner != null && stopOwner.equals(projectileOwner.getUUID());
      }
   }

   private void releaseFromCheckmateTimeStop() {
      Vec3 releaseVelocity = this.getCheckmateReleaseVelocity();
      this.entityData.set(CHECKMATE_MOTION, false);
      this.entityData.set(CHECKMATE_APPROACH_AGE, 0);
      this.noPhysics = false;
      this.setNoGravity(false);
      this.setDeltaMovement(releaseVelocity);
      this.hasImpulse = true;
   }

   private Vec3 getCheckmateReleaseVelocity() {
      return new Vec3(
         (double)((Float)this.entityData.get(CHECKMATE_RELEASE_X)).floatValue(),
         (double)((Float)this.entityData.get(CHECKMATE_RELEASE_Y)).floatValue(),
         (double)((Float)this.entityData.get(CHECKMATE_RELEASE_Z)).floatValue()
      );
   }

   private void embedInBlock(BlockHitResult hit, Vec3 impactVelocity) {
      Vec3 surfaceNormal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
      Vec3 anchor = hit.getLocation().add(surfaceNormal.scale(0.34));
      Vec3 impactDirection = impactVelocity.lengthSqr() > 1.0E-7 ? impactVelocity.normalize() : this.getEmbeddedDirection();
      this.embeddedX = anchor.x;
      this.embeddedY = anchor.y;
      this.embeddedZ = anchor.z;
      this.hasEmbeddedPosition = true;
      this.embeddedTicks = 0;
      this.entityData.set(EMBEDDED_DIRECTION_X, (float)impactDirection.x);
      this.entityData.set(EMBEDDED_DIRECTION_Y, (float)impactDirection.y);
      this.entityData.set(EMBEDDED_DIRECTION_Z, (float)impactDirection.z);
      this.entityData.set(EMBEDDED, true);
      this.freezeAtEmbeddedPosition();
      if (!this.level().isClientSide()) {
         this.level().playSound(null, anchor.x, anchor.y, anchor.z, SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 0.6F, 1.45F);
      }
   }

   private void tickEmbedded() {
      if (!this.hasEmbeddedPosition) {
         this.embeddedX = this.getX();
         this.embeddedY = this.getY();
         this.embeddedZ = this.getZ();
         this.hasEmbeddedPosition = true;
      }

      this.freezeAtEmbeddedPosition();
      if (!this.level().isClientSide() && ++this.embeddedTicks >= 600) {
         this.discard();
      }
   }

   private void freezeAtEmbeddedPosition() {
      if (this.hasEmbeddedPosition) {
         this.setPos(this.embeddedX, this.embeddedY, this.embeddedZ);
      }

      this.setDeltaMovement(Vec3.ZERO);
      this.setNoGravity(true);
      this.noPhysics = true;
      this.hasImpulse = false;
   }

   protected float getGravity() {
      return 0.018F;
   }

   public void addAdditionalSaveData(CompoundTag tag) {
      super.addAdditionalSaveData(tag);
      tag.putFloat("KnifeDamage", (Float)this.entityData.get(DAMAGE));
      tag.putInt("KnifeStun", (Integer)this.entityData.get(STUN_TICKS));
      tag.putBoolean("KnifeIgnoreIFrames", (Boolean)this.entityData.get(IGNORE_IFRAMES));
      tag.putBoolean("KnifeEmbedded", this.isEmbedded());
      tag.putInt("KnifeEmbeddedTicks", this.embeddedTicks);
      Vec3 embeddedDirection = this.getEmbeddedDirection();
      tag.putFloat("KnifeEmbeddedDirectionX", (float)embeddedDirection.x);
      tag.putFloat("KnifeEmbeddedDirectionY", (float)embeddedDirection.y);
      tag.putFloat("KnifeEmbeddedDirectionZ", (float)embeddedDirection.z);
      tag.putBoolean("KnifeCheckmateMotion", (Boolean)this.entityData.get(CHECKMATE_MOTION));
      tag.putInt("KnifeCheckmateApproachAge", (Integer)this.entityData.get(CHECKMATE_APPROACH_AGE));
      tag.putFloat("KnifeCheckmateReleaseX", (Float)this.entityData.get(CHECKMATE_RELEASE_X));
      tag.putFloat("KnifeCheckmateReleaseY", (Float)this.entityData.get(CHECKMATE_RELEASE_Y));
      tag.putFloat("KnifeCheckmateReleaseZ", (Float)this.entityData.get(CHECKMATE_RELEASE_Z));
   }

   public void readAdditionalSaveData(CompoundTag tag) {
      super.readAdditionalSaveData(tag);
      if (tag.contains("KnifeDamage")) {
         this.entityData.set(DAMAGE, tag.getFloat("KnifeDamage"));
      }

      if (tag.contains("KnifeStun")) {
         this.entityData.set(STUN_TICKS, tag.getInt("KnifeStun"));
      }

      if (tag.contains("KnifeIgnoreIFrames")) {
         this.entityData.set(IGNORE_IFRAMES, tag.getBoolean("KnifeIgnoreIFrames"));
      }

      if (tag.getBoolean("KnifeEmbedded")) {
         this.entityData.set(EMBEDDED, true);
         this.embeddedTicks = Math.max(0, tag.getInt("KnifeEmbeddedTicks"));
         this.entityData.set(EMBEDDED_DIRECTION_X, tag.getFloat("KnifeEmbeddedDirectionX"));
         this.entityData.set(EMBEDDED_DIRECTION_Y, tag.getFloat("KnifeEmbeddedDirectionY"));
         this.entityData.set(EMBEDDED_DIRECTION_Z, tag.getFloat("KnifeEmbeddedDirectionZ"));
         this.embeddedX = this.getX();
         this.embeddedY = this.getY();
         this.embeddedZ = this.getZ();
         this.hasEmbeddedPosition = true;
         this.freezeAtEmbeddedPosition();
      }

      if (tag.getBoolean("KnifeCheckmateMotion") && !this.isEmbedded()) {
         this.entityData.set(CHECKMATE_MOTION, true);
         this.entityData.set(CHECKMATE_APPROACH_AGE, Math.max(0, tag.getInt("KnifeCheckmateApproachAge")));
         this.entityData.set(CHECKMATE_RELEASE_X, tag.getFloat("KnifeCheckmateReleaseX"));
         this.entityData.set(CHECKMATE_RELEASE_Y, tag.getFloat("KnifeCheckmateReleaseY"));
         this.entityData.set(CHECKMATE_RELEASE_Z, tag.getFloat("KnifeCheckmateReleaseZ"));
      }
   }
}
