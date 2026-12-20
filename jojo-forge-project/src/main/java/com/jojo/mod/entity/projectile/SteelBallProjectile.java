package com.jojo.mod.entity.projectile;

import com.jojo.mod.mob.DioBossEntity;
import com.jojo.mod.mob.FukoEntity;
import com.jojo.mod.mob.HabitantEntity;
import com.jojo.mod.mob.HumanStandUserEntity;
import com.jojo.mod.mob.SbrRegistrarEntity;
import com.jojo.mod.mob.SbrStableMasterEntity;
import com.jojo.mod.mob.StevenSteelEntity;
import com.jojo.mod.registry.ModEntities;
import com.jojo.mod.registry.ModItems;
import com.jojo.mod.spin.SpinBalance;
import com.jojo.mod.spin.SpinDamageSources;
import com.jojo.mod.spin.SpinManager;
import com.jojo.mod.spin.SpinRuntime;
import com.jojo.mod.vampire.VampireStunHandler;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class SteelBallProjectile extends ThrowableItemProjectile {
   private static final EntityDataAccessor<Float> DAMAGE = SynchedEntityData.defineId(SteelBallProjectile.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Boolean> PRECISION = SynchedEntityData.defineId(SteelBallProjectile.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> RETURNING = SynchedEntityData.defineId(SteelBallProjectile.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> GOLDEN_RECTANGLE = SynchedEntityData.defineId(SteelBallProjectile.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> COMPLETE_GOLDEN_ROTATION = SynchedEntityData.defineId(
      SteelBallProjectile.class, EntityDataSerializers.BOOLEAN
   );
   private static final EntityDataAccessor<Boolean> INFINITE_IMPACT_SPIN = SynchedEntityData.defineId(
      SteelBallProjectile.class, EntityDataSerializers.BOOLEAN
   );
   private static final EntityDataAccessor<Boolean> IMPACT_HOLDING = SynchedEntityData.defineId(SteelBallProjectile.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Integer> ATTACHED_ENTITY_ID = SynchedEntityData.defineId(SteelBallProjectile.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Float> ATTACHED_LOCAL_X = SynchedEntityData.defineId(SteelBallProjectile.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> ATTACHED_LOCAL_Y = SynchedEntityData.defineId(SteelBallProjectile.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> ATTACHED_LOCAL_Z = SynchedEntityData.defineId(SteelBallProjectile.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Integer> TRAJECTORY_BAND = SynchedEntityData.defineId(SteelBallProjectile.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> TRAJECTORY_SEED = SynchedEntityData.defineId(SteelBallProjectile.class, EntityDataSerializers.INT);
   private boolean hitSomething;
   private int returnAfterTicks = 18;
   private int precisionAttachmentTicks = 100;
   private int impactSpinDurationTicks;
   private int impactReleaseTick = -1;
   private int nextEmbeddedDamageTick;
   private UUID spinOwnerUuid;
   private UUID attachedEntityUuid;
   private UUID intendedTargetUuid;
   private double intendedLocalX;
   private double intendedLocalY;
   private double intendedLocalZ;
   private boolean curveKickApplied;
   private Vec3 fallbackAimPoint;
   private boolean directCrosshairTarget;

   public SteelBallProjectile(EntityType<? extends SteelBallProjectile> type, Level level) {
      super(type, level);
   }

   public SteelBallProjectile(Level level, LivingEntity owner) {
      super((EntityType)ModEntities.STEEL_BALL_PROJECTILE.get(), owner, level);
      this.spinOwnerUuid = owner == null ? null : owner.getUUID();
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(DAMAGE, 2.0F);
      this.entityData.define(PRECISION, false);
      this.entityData.define(RETURNING, false);
      this.entityData.define(GOLDEN_RECTANGLE, false);
      this.entityData.define(COMPLETE_GOLDEN_ROTATION, false);
      this.entityData.define(INFINITE_IMPACT_SPIN, false);
      this.entityData.define(IMPACT_HOLDING, false);
      this.entityData.define(ATTACHED_ENTITY_ID, -1);
      this.entityData.define(ATTACHED_LOCAL_X, 0.0F);
      this.entityData.define(ATTACHED_LOCAL_Y, 0.0F);
      this.entityData.define(ATTACHED_LOCAL_Z, 0.0F);
      this.entityData.define(TRAJECTORY_BAND, SpinBalance.ChargeBand.WEAK.ordinal());
      this.entityData.define(TRAJECTORY_SEED, 0);
   }

   public void configure(
      float damage,
      boolean precision,
      boolean goldenRectangle,
      boolean completeGoldenRotation,
      int returnAfterTicks,
      SpinBalance.ChargeBand trajectoryBand,
      int precisionAttachmentTicks,
      int impactSpinDurationTicks,
      boolean infiniteImpactSpin
   ) {
      Entity owner = this.getOwner();
      if (owner != null) {
         this.spinOwnerUuid = owner.getUUID();
      }

      this.entityData.set(DAMAGE, Math.max(0.0F, damage));
      this.entityData.set(PRECISION, precision);
      this.entityData.set(GOLDEN_RECTANGLE, goldenRectangle);
      this.entityData.set(COMPLETE_GOLDEN_ROTATION, completeGoldenRotation);
      this.entityData.set(INFINITE_IMPACT_SPIN, infiniteImpactSpin);
      SpinBalance.ChargeBand safeBand = trajectoryBand == null ? SpinBalance.ChargeBand.WEAK : trajectoryBand;
      this.entityData.set(TRAJECTORY_BAND, safeBand.ordinal());
      this.entityData.set(TRAJECTORY_SEED, this.random.nextInt());
      this.returnAfterTicks = Math.max(1, returnAfterTicks);
      this.precisionAttachmentTicks = Mth.clamp(precisionAttachmentTicks, 100, 200);
      this.impactSpinDurationTicks = Math.max(0, impactSpinDurationTicks);
      this.impactReleaseTick = -1;
   }

   protected Item getDefaultItem() {
      return (Item)ModItems.STEEL_BALL.get();
   }

   protected void onHitEntity(EntityHitResult result) {
      if (!this.level().isClientSide() && !this.hitSomething) {
         this.hitSomething = true;
         Entity ownerEntity = this.getOwner();
         Entity hit = result.getEntity();
         if (ownerEntity instanceof ServerPlayer owner && hit instanceof LivingEntity target) {
            Vec3 impact = this.resolveBodyImpact(result, target);
            boolean harmlessOwnedHorseHit = !(Boolean)this.entityData.get(PRECISION) && SpinManager.isOwnedHorse(owner, target);
            if ((Boolean)this.entityData.get(PRECISION)) {
               this.applyPrecisionEffect(owner, target, true);
            } else if (!harmlessOwnedHorseHit) {
               target.hurt(this.spinDamageSource(owner), (Float)this.entityData.get(DAMAGE));
            }

            this.level().playSound(null, impact.x, impact.y, impact.z, SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.55F, 1.65F);
            this.enterImpactHold(impact, target);
            return;
         }

         this.enterImpactHold(result.getLocation(), null);
      }
   }

   private void applyHorseKnockbackProtection(LivingEntity horse, boolean clearCurrentMotion) {
      AttributeInstance resistance = horse.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
      if (resistance != null && resistance.getModifier(this.getUUID()) == null) {
         resistance.addTransientModifier(new AttributeModifier(this.getUUID(), "jojo_spin_precision_horse_knockback_immunity", 1.0, Operation.ADDITION));
      }

      if (clearCurrentMotion) {
         horse.setDeltaMovement(Vec3.ZERO);
         horse.hasImpulse = true;
         horse.hurtMarked = true;
      }
   }

   protected void onHitBlock(BlockHitResult result) {
      if (!this.level().isClientSide() && !this.hitSomething) {
         this.hitSomething = true;
         Vec3 normal = Vec3.atLowerCornerOf(result.getDirection().getNormal()).scale(0.035);
         Vec3 impact = result.getLocation().add(normal);
         this.level().playSound(null, impact.x, impact.y, impact.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.25F, 1.75F);
         this.enterImpactHold(impact, null);
      }
   }

   private void enterImpactHold(Vec3 impact, LivingEntity attachedTarget) {
      this.entityData.set(RETURNING, false);
      this.entityData.set(IMPACT_HOLDING, true);
      this.setNoGravity(true);
      this.noPhysics = true;
      this.setDeltaMovement(Vec3.ZERO);
      this.setPos(impact.x, impact.y, impact.z);
      this.setOldPosAndRot();
      this.nextEmbeddedDamageTick = this.tickCount + 4;
      int requestedImpactTicks = this.impactSpinDurationTicks;
      if (attachedTarget != null && (Boolean)this.entityData.get(PRECISION)) {
         requestedImpactTicks = Math.max(requestedImpactTicks, this.precisionAttachmentTicks);
      }

      this.impactReleaseTick = this.entityData.get(INFINITE_IMPACT_SPIN)
         ? 2147483647
         : Math.max(this.returnAfterTicks, this.tickCount + requestedImpactTicks);
      if (attachedTarget == null) {
         this.clearAttachment();
      } else {
         this.attachedEntityUuid = attachedTarget.getUUID();
         this.entityData.set(ATTACHED_ENTITY_ID, attachedTarget.getId());
         Vec3 worldOffset = impact.subtract(attachedTarget.position());
         double yaw = (double)(attachedTarget.yBodyRot * 0.017453292F);
         double cosine = Math.cos(yaw);
         double sine = Math.sin(yaw);
         this.entityData.set(ATTACHED_LOCAL_X, (float)(worldOffset.x * cosine + worldOffset.z * sine));
         this.entityData.set(ATTACHED_LOCAL_Y, (float)worldOffset.y);
         this.entityData.set(ATTACHED_LOCAL_Z, (float)(-worldOffset.x * sine + worldOffset.z * cosine));
      }
   }

   private void beginReturn() {
      if (!(Boolean)this.entityData.get(RETURNING)) {
         this.removeHorseKnockbackProtection();
         this.entityData.set(RETURNING, true);
         this.entityData.set(IMPACT_HOLDING, false);
         this.impactReleaseTick = -1;
         this.clearAttachment();
         this.setNoGravity(true);
         this.noPhysics = true;
         this.setDeltaMovement(Vec3.ZERO);
      }
   }

   private Vec3 resolveBodyImpact(EntityHitResult result, LivingEntity target) {
      if (this.intendedTargetUuid != null && this.intendedTargetUuid.equals(target.getUUID())) {
         return localToWorld(target, this.intendedLocalX, this.intendedLocalY, this.intendedLocalZ);
      } else {
         Vec3 start = this.position();
         Vec3 end = start.add(this.getDeltaMovement());
         AABB contactBox = target.getBoundingBox().inflate((double)this.getBbWidth() * 0.5);
         Optional<Vec3> travelContact = contactBox.clip(start, end);
         if (travelContact.isPresent()) {
            return travelContact.get();
         } else {
            Vec3 reported = result.getLocation();
            return reported != null
                  && Double.isFinite(reported.x)
                  && Double.isFinite(reported.y)
                  && Double.isFinite(reported.z)
                  && reported.y > target.getBoundingBox().minY + 0.02
               ? reported
               : target.getBoundingBox().getCenter();
         }
      }
   }

   private static Vec3 localToWorld(LivingEntity target, double localX, double localY, double localZ) {
      double yaw = (double)(target.yBodyRot * 0.017453292F);
      double cosine = Math.cos(yaw);
      double sine = Math.sin(yaw);
      return target.position().add(localX * cosine - localZ * sine, localY, localX * sine + localZ * cosine);
   }

   public boolean requestImmediateReturn() {
      if (!this.level().isClientSide() && !(Boolean)this.entityData.get(RETURNING) && !this.isRemoved()) {
         this.beginReturn();
         this.hasImpulse = true;
         return true;
      } else {
         return false;
      }
   }

   public void tick() {
      if (!(Boolean)this.entityData.get(RETURNING) && !(Boolean)this.entityData.get(IMPACT_HOLDING) && !this.hitSomething) {
         if (!this.level().isClientSide()) {
            this.applyOutboundTrajectory();
         }
      }

      super.tick();
      if (this.isImpactHolding()) {
         this.setNoGravity(true);
         this.noPhysics = true;
         this.setDeltaMovement(Vec3.ZERO);
         this.updateAttachedPosition();
      } else if ((Boolean)this.entityData.get(RETURNING)) {
         this.setNoGravity(true);
         this.noPhysics = true;
      }

      if (!this.level().isClientSide()) {
         this.maintainOwnerRuntime();
         if (this.isImpactHolding() && (Boolean)this.entityData.get(INFINITE_IMPACT_SPIN) && !this.hasLiveOwnerInThisLevel()) {
            this.removeHorseKnockbackProtection();
            this.clearOwnerRuntime();
            this.discard();
         } else {
            boolean protectedInfiniteImpact = this.isImpactHolding() && (Boolean)this.entityData.get(INFINITE_IMPACT_SPIN);
            if (this.tickCount >= 300 && !protectedInfiniteImpact) {
               this.removeHorseKnockbackProtection();
               this.clearOwnerRuntime();
               this.discard();
            } else {
               if (!(Boolean)this.entityData.get(RETURNING)) {
                  if (this.isImpactHolding()) {
                     if (!(Boolean)this.entityData.get(INFINITE_IMPACT_SPIN) && this.impactReleaseTick >= 0 && this.tickCount >= this.impactReleaseTick) {
                        this.beginReturn();
                     }
                  } else if (this.tickCount >= this.returnAfterTicks) {
                     this.beginReturn();
                  }
               }

               if (this.isImpactHolding()) {
                  this.applyEmbeddedSpinEffect();
               } else if ((Boolean)this.entityData.get(RETURNING)) {
                  if (this.getOwner() instanceof ServerPlayer player && player.isAlive()) {
                     Vec3 target = rightHandPosition(player);
                     Vec3 delta = target.subtract(this.position());
                     if (delta.lengthSqr() <= 1.44) {
                        this.clearOwnerRuntime();
                        this.discard();
                        return;
                     }

                     this.setDeltaMovement(delta.normalize().scale(Math.min(2.1, 0.8 + delta.length() * 0.08)));
                     this.hasImpulse = true;
                     return;
                  }

                  this.clearOwnerRuntime();
                  this.discard();
               }
            }
         }
      }
   }

   private void applyOutboundTrajectory() {
      this.homeTowardTarget();
   }

   private SpinBalance.ChargeBand getTrajectoryBand() {
      int ordinal = Mth.clamp((Integer)this.entityData.get(TRAJECTORY_BAND), 0, SpinBalance.ChargeBand.values().length - 1);
      return SpinBalance.ChargeBand.values()[ordinal];
   }

   protected float getGravity() {
      return 0.025F;
   }

   private static Vec3 rightHandPosition(LivingEntity owner) {
      Vec3 look = owner.getViewVector(1.0F);
      Vec3 horizontal = new Vec3(look.x, 0.0, look.z);
      if (horizontal.lengthSqr() < 1.0E-6) {
         horizontal = new Vec3(0.0, 0.0, 1.0);
      } else {
         horizontal = horizontal.normalize();
      }

      Vec3 right = new Vec3(-horizontal.z, 0.0, horizontal.x);
      Vec3 handPos = owner.getEyePosition().add(0.0, -0.48, 0.0).add(right.scale(0.36)).add(horizontal.scale(0.18));
      double safeY = Math.max(owner.getY() + 0.55, handPos.y);
      return new Vec3(handPos.x, safeY, handPos.z);
   }

   private void updateAttachedPosition() {
      if ((Integer)this.entityData.get(ATTACHED_ENTITY_ID) >= 0 || this.attachedEntityUuid != null) {
         if (this.resolveAttachedEntity() instanceof LivingEntity living && living.isAlive() && !living.isRemoved()) {
            Vec3 attachedPosition = localToWorld(
               living,
               (double)((Float)this.entityData.get(ATTACHED_LOCAL_X)).floatValue(),
               (double)((Float)this.entityData.get(ATTACHED_LOCAL_Y)).floatValue(),
               (double)((Float)this.entityData.get(ATTACHED_LOCAL_Z)).floatValue()
            );
            this.setPos(attachedPosition.x, attachedPosition.y, attachedPosition.z);
            return;
         }

         if (!this.level().isClientSide()) {
            this.beginReturn();
         }
      }
   }

   public Entity resolveAttachedEntity() {
      int entityId = (Integer)this.entityData.get(ATTACHED_ENTITY_ID);
      Entity attached = entityId >= 0 ? this.level().getEntity(entityId) : null;
      if (attached == null && !this.level().isClientSide() && this.attachedEntityUuid != null) {
         if (this.level() instanceof ServerLevel serverLevel) {
            attached = serverLevel.getEntity(this.attachedEntityUuid);
            if (attached != null) {
               this.entityData.set(ATTACHED_ENTITY_ID, attached.getId());
            }
         }

         return attached;
      } else {
         return attached;
      }
   }

   private void applyEmbeddedSpinEffect() {
      if (this.tickCount >= this.nextEmbeddedDamageTick) {
         int interval = this.entityData.get(PRECISION) ? 4 : 4;
         this.nextEmbeddedDamageTick = this.tickCount + interval;
         Entity attached = this.resolveAttachedEntity();
         Entity ownerEntity = this.getOwner();
         if (!(attached instanceof LivingEntity target) || !target.isAlive() || !(ownerEntity instanceof ServerPlayer owner)) {
            return;
         }

         if ((Boolean)this.entityData.get(PRECISION)) {
            this.applyPrecisionEffect(owner, target, false);
         } else if (!SpinManager.isOwnedHorse(owner, target)) {
            float damage = Math.max(0.5F, (Float)this.entityData.get(DAMAGE) * 0.15F);
            target.invulnerableTime = 0;
            target.hurt(this.spinDamageSource(owner), damage);
         }
      }
   }

   private DamageSource spinDamageSource(ServerPlayer owner) {
      if ((Boolean)this.entityData.get(COMPLETE_GOLDEN_ROTATION)) {
         return SpinDamageSources.completeGoldenRotation(this.level(), owner);
      } else {
         return this.entityData.get(GOLDEN_RECTANGLE) ? SpinDamageSources.goldenRectangle(this.level(), owner) : owner.damageSources().thrown(this, owner);
      }
   }

   private boolean hasLiveOwnerInThisLevel() {
      ServerPlayer player = this.resolveOwnerPlayer();
      return player != null && player.isAlive() && !player.isRemoved() && player.level() == this.level();
   }

   private void maintainOwnerRuntime() {
      ServerPlayer player = this.resolveOwnerPlayer();
      if (player != null && player.level() == this.level()) {
         SpinRuntime.State state = SpinRuntime.state(player);
         UUID activeUuid = state.getActiveBallUuid();
         if (activeUuid != null && !activeUuid.equals(this.getUUID())) {
            boolean var10000;
            label29: {
               if (player.serverLevel().getEntity(activeUuid) instanceof SteelBallProjectile ball && ball.isAlive() && !ball.isRemoved() && ball.isOwnedBy(player)) {
                  var10000 = true;
                  break label29;
               }

               var10000 = false;
            }

            boolean trackedBallAlive = var10000;
            if (!trackedBallAlive) {
               state.setActiveBallUuid(this.getUUID());
            } else if (!(Boolean)this.entityData.get(RETURNING)) {
               this.beginReturn();
            }
         } else {
            state.setActiveBallUuid(this.getUUID());
         }
      }
   }

   private ServerPlayer resolveOwnerPlayer() {
      if (this.getOwner() instanceof ServerPlayer player) {
         this.spinOwnerUuid = player.getUUID();
         return player;
      } else {
         return this.spinOwnerUuid != null && this.level() instanceof ServerLevel serverLevel
            ? serverLevel.getServer().getPlayerList().getPlayer(this.spinOwnerUuid)
            : null;
      }
   }

   public boolean isOwnedBy(ServerPlayer player) {
      if (player == null) {
         return false;
      } else {
         Entity owner = this.getOwner();
         return owner != null && player.getUUID().equals(owner.getUUID()) || player.getUUID().equals(this.spinOwnerUuid);
      }
   }

   private void clearAttachment() {
      this.attachedEntityUuid = null;
      this.entityData.set(ATTACHED_ENTITY_ID, -1);
      this.entityData.set(ATTACHED_LOCAL_X, 0.0F);
      this.entityData.set(ATTACHED_LOCAL_Y, 0.0F);
      this.entityData.set(ATTACHED_LOCAL_Z, 0.0F);
   }

   private void removeHorseKnockbackProtection() {
      if (this.resolveAttachedEntity() instanceof LivingEntity living) {
         AttributeInstance resistance = living.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
         if (resistance != null) {
            resistance.removeModifier(this.getUUID());
         }
      }
   }

   private void clearIntendedImpact() {
      this.intendedTargetUuid = null;
      this.intendedLocalX = 0.0;
      this.intendedLocalY = 0.0;
      this.intendedLocalZ = 0.0;
      this.directCrosshairTarget = false;
   }

   public boolean isGoldenRectangleShot() {
      return (Boolean)this.entityData.get(GOLDEN_RECTANGLE);
   }

   public boolean isCompleteGoldenRotationShot() {
      return (Boolean)this.entityData.get(COMPLETE_GOLDEN_ROTATION);
   }

   public boolean isInfiniteImpactSpin() {
      return (Boolean)this.entityData.get(INFINITE_IMPACT_SPIN);
   }

   public boolean isImpactHolding() {
      return (Boolean)this.entityData.get(IMPACT_HOLDING) && !(Boolean)this.entityData.get(RETURNING);
   }

   public boolean isReturningToOwner() {
      return (Boolean)this.entityData.get(RETURNING);
   }

   private void clearOwnerRuntime() {
      ServerPlayer player = this.resolveOwnerPlayer();
      if (player != null) {
         SpinRuntime.State state = SpinRuntime.state(player);
         if (this.getUUID().equals(state.getActiveBallUuid())) {
            state.setActiveBallUuid(null);
         }
      }
   }

   public void addAdditionalSaveData(CompoundTag tag) {
      super.addAdditionalSaveData(tag);
      tag.putFloat("SpinDamage", (Float)this.entityData.get(DAMAGE));
      tag.putBoolean("Precision", (Boolean)this.entityData.get(PRECISION));
      tag.putBoolean("Returning", (Boolean)this.entityData.get(RETURNING));
      tag.putBoolean("ImpactHolding", (Boolean)this.entityData.get(IMPACT_HOLDING));
      tag.putBoolean("HitSomething", this.hitSomething);
      tag.putBoolean("GoldenRectangle", (Boolean)this.entityData.get(GOLDEN_RECTANGLE));
      tag.putBoolean("CompleteGoldenRotation", (Boolean)this.entityData.get(COMPLETE_GOLDEN_ROTATION));
      tag.putBoolean("InfiniteImpactSpin", (Boolean)this.entityData.get(INFINITE_IMPACT_SPIN));
      tag.putInt("ReturnAfterTicks", this.returnAfterTicks);
      tag.putInt("PrecisionAttachmentTicks", this.precisionAttachmentTicks);
      tag.putInt("ImpactSpinDurationTicks", this.impactSpinDurationTicks);
      tag.putInt("ImpactReleaseTick", this.impactReleaseTick);
      tag.putInt("NextEmbeddedDamageTick", this.nextEmbeddedDamageTick);
      tag.putFloat("AttachedLocalX", (Float)this.entityData.get(ATTACHED_LOCAL_X));
      tag.putFloat("AttachedLocalY", (Float)this.entityData.get(ATTACHED_LOCAL_Y));
      tag.putFloat("AttachedLocalZ", (Float)this.entityData.get(ATTACHED_LOCAL_Z));
      tag.putInt("TrajectoryBand", (Integer)this.entityData.get(TRAJECTORY_BAND));
      tag.putInt("TrajectorySeed", (Integer)this.entityData.get(TRAJECTORY_SEED));
      if (this.spinOwnerUuid != null) {
         tag.putUUID("SpinOwner", this.spinOwnerUuid);
      }

      if (this.attachedEntityUuid != null) {
         tag.putUUID("AttachedEntity", this.attachedEntityUuid);
      }

      if (this.intendedTargetUuid != null) {
         tag.putUUID("IntendedTarget", this.intendedTargetUuid);
         tag.putDouble("IntendedLocalX", this.intendedLocalX);
         tag.putDouble("IntendedLocalY", this.intendedLocalY);
         tag.putDouble("IntendedLocalZ", this.intendedLocalZ);
         tag.putBoolean("DirectCrosshairTarget", this.directCrosshairTarget);
      }
   }

   public void readAdditionalSaveData(CompoundTag tag) {
      super.readAdditionalSaveData(tag);
      this.entityData.set(DAMAGE, Math.max(0.0F, tag.getFloat("SpinDamage")));
      this.entityData.set(PRECISION, tag.getBoolean("Precision"));
      this.entityData.set(RETURNING, tag.getBoolean("Returning"));
      this.entityData.set(IMPACT_HOLDING, tag.getBoolean("ImpactHolding"));
      this.hitSomething = tag.getBoolean("HitSomething");
      this.entityData.set(GOLDEN_RECTANGLE, tag.getBoolean("GoldenRectangle"));
      this.entityData.set(COMPLETE_GOLDEN_ROTATION, tag.getBoolean("CompleteGoldenRotation"));
      this.entityData.set(INFINITE_IMPACT_SPIN, tag.getBoolean("InfiniteImpactSpin"));
      if (tag.contains("ReturnAfterTicks")) {
         this.returnAfterTicks = Math.max(1, tag.getInt("ReturnAfterTicks"));
      }

      this.precisionAttachmentTicks = tag.contains("PrecisionAttachmentTicks") ? Mth.clamp(tag.getInt("PrecisionAttachmentTicks"), 100, 200) : 100;
      this.impactSpinDurationTicks = tag.contains("ImpactSpinDurationTicks") ? Math.max(0, tag.getInt("ImpactSpinDurationTicks")) : 0;
      this.impactReleaseTick = tag.contains("ImpactReleaseTick")
         ? tag.getInt("ImpactReleaseTick")
         : (this.entityData.get(IMPACT_HOLDING) ? this.returnAfterTicks : -1);
      this.nextEmbeddedDamageTick = tag.contains("NextEmbeddedDamageTick") ? tag.getInt("NextEmbeddedDamageTick") : this.tickCount + 4;
      this.entityData.set(ATTACHED_ENTITY_ID, -1);
      this.entityData.set(ATTACHED_LOCAL_X, tag.getFloat("AttachedLocalX"));
      this.entityData.set(ATTACHED_LOCAL_Y, tag.getFloat("AttachedLocalY"));
      this.entityData.set(ATTACHED_LOCAL_Z, tag.getFloat("AttachedLocalZ"));
      this.entityData.set(TRAJECTORY_BAND, Mth.clamp(tag.getInt("TrajectoryBand"), 0, SpinBalance.ChargeBand.values().length - 1));
      this.entityData.set(TRAJECTORY_SEED, tag.getInt("TrajectorySeed"));
      this.spinOwnerUuid = tag.hasUUID("SpinOwner") ? tag.getUUID("SpinOwner") : null;
      this.attachedEntityUuid = tag.hasUUID("AttachedEntity") ? tag.getUUID("AttachedEntity") : null;
      if (tag.hasUUID("IntendedTarget")) {
         this.intendedTargetUuid = tag.getUUID("IntendedTarget");
         this.intendedLocalX = tag.getDouble("IntendedLocalX");
         this.intendedLocalY = tag.getDouble("IntendedLocalY");
         this.intendedLocalZ = tag.getDouble("IntendedLocalZ");
         this.directCrosshairTarget = tag.getBoolean("DirectCrosshairTarget");
      } else {
         this.clearIntendedImpact();
      }
   }

   public void setFallbackAimPoint(Vec3 var1) {
      this.fallbackAimPoint = var1;
   }

   public void setIntendedImpact(LivingEntity var1, Vec3 var2) {
      if (var1 != null && var2 != null) {
         boolean var3 = (Boolean)this.entityData.get(PRECISION);
         if (!var3 && var1 instanceof AbstractHorse) {
            this.clearIntendedImpact();
         } else {
            if (var3 && !(var1 instanceof AbstractHorse)) {
               Level var4 = this.level();
               if (var4 != null && !var4.getEntitiesOfClass(AbstractHorse.class, this.getBoundingBox().inflate(48.0)).isEmpty()) {
                  this.clearIntendedImpact();
                  return;
               }
            }

            this.intendedTargetUuid = var1.getUUID();
            this.directCrosshairTarget = true;
            Vec3 var11 = var2.subtract(var1.position());
            double var5 = (double)(var1.yBodyRot * 0.017453292F);
            double var7 = Math.cos(var5);
            double var9 = Math.sin(var5);
            this.intendedLocalX = var11.x * var7 + var11.z * var9;
            this.intendedLocalY = var11.y;
            this.intendedLocalZ = -var11.x * var9 + var11.z * var7;
         }
      } else {
         this.clearIntendedImpact();
      }
   }

   protected boolean canHitEntity(Entity var1) {
      if (!(Boolean)this.entityData.get(RETURNING)
         && !(Boolean)this.entityData.get(IMPACT_HOLDING)
         && var1 != this.getOwner()
         && var1 instanceof LivingEntity) {
         boolean var2 = (Boolean)this.entityData.get(PRECISION);
         if (var2) {
            if (var1 instanceof AbstractHorse) {
               return var1.canBeHitByProjectile();
            }

            if (this.getOwner() instanceof ServerPlayer var4 && SpinManager.isOwnedHorse(var4, var1)) {
               return var1.canBeHitByProjectile();
            }
         } else {
            if (var1 instanceof AbstractHorse) {
               return false;
            }

            if (this.getOwner() instanceof ServerPlayer var6 && SpinManager.isOwnedHorse(var6, var1)) {
               return false;
            }
         }

         return !(Boolean)this.entityData.get(RETURNING) && !(Boolean)this.entityData.get(IMPACT_HOLDING) && super.canHitEntity(var1);
      } else {
         return false;
      }
   }

   private void applyPrecisionEffect(ServerPlayer var1, LivingEntity var2, boolean var3) {
      boolean var4 = SpinManager.isOwnedHorse(var1, var2) || var2 instanceof AbstractHorse;
      boolean var5 = SpinManager.isCompanionHorse(var1, var2);
      if (!var4 && !var1.isAlliedTo(var2)) {
         var2.stopUsingItem();
         VampireStunHandler.hardStun(var2, 8);
      } else {
         var2.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 8, 0, false, true));
         VampireStunHandler.clear(var2);
         if (var4) {
            this.applyHorseKnockbackProtection(var2, var3);
         }

         if (var3 && (var5 || var2 instanceof AbstractHorse)) {
            SpinManager.completeLesson(var1, 2);
         }
      }
   }

   private void homeTowardTarget() {
      Vec3 var1 = this.getDeltaMovement();
      double var2 = var1.length();
      if (!(var2 < 0.1)) {
         Vec3 var4 = var1.normalize();
         Entity var5 = this.getOwner();
         LivingEntity var6 = this.findHomingTarget(var1, var5);
         Vec3 var7 = var6 != null ? var6.getBoundingBox().getCenter() : this.fallbackAimPoint;
         if (var7 != null) {
            Vec3 var8 = var7.subtract(this.position());
            double var9 = var8.length();
            if (var9 > 0.35) {
               Vec3 var11 = var8.scale(1.0 / var9);
               double var12;
               if (var6 != null) {
                  boolean var14 = (Boolean)this.entityData.get(PRECISION);
                  if (var14 && var6 instanceof AbstractHorse) {
                     var12 = this.tickCount > 2 && !(var9 < 6.0) ? Mth.clamp(0.45 + (double)this.tickCount * 0.04, 0.45, 0.72) : 0.82;
                  } else {
                     var12 = this.tickCount > 2 && !(var9 < 5.0) ? Mth.clamp(0.32 + (double)this.tickCount * 0.03, 0.32, 0.58) : 0.65;
                  }
               } else {
                  var12 = var9 < 4.0 ? 0.62 : Mth.clamp(0.32 + (double)this.tickCount * 0.03, 0.32, 0.58);
               }

               Vec3 var15 = var4.add(var11.subtract(var4).scale(var12)).normalize();
               Vec3 guidedVelocity = var15.scale(var2 * 0.996);
               if (var9 > 0.5) {
                  guidedVelocity = guidedVelocity.add(0.0, (double)this.getGravity(), 0.0);
               }

               this.setDeltaMovement(guidedVelocity);
               this.hasImpulse = true;
               return;
            }
         }

         this.setDeltaMovement(var1.scale(0.996));
      }
   }

   private boolean hasClearBallLineOfSight(Level level, Vec3 from, Vec3 to) {
      return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
   }

   private LivingEntity findHomingTarget(Vec3 var1, Entity var2) {
      boolean var3 = (Boolean)this.entityData.get(PRECISION);
      Level var4 = this.level();
      if (var4 == null) {
         return null;
      } else {
         Vec3 var5 = this.position();
         Vec3 var6 = var1.normalize();
         Vec3 var7 = var2 != null ? var2.getEyePosition() : var5;
         Vec3 var8 = var2 != null && var2.getViewVector(1.0F).lengthSqr() > 1.0E-4 ? var2.getViewVector(1.0F).normalize() : var6;
         if (this.intendedTargetUuid != null && var4 instanceof ServerLevel serverLevel) {
            Entity existing = serverLevel.getEntity(this.intendedTargetUuid);
            if (existing instanceof LivingEntity living && living.isAlive() && this.canHitEntity(living)) {
               if (this.directCrosshairTarget) {
                  if ((var2 != null && living == var2.getVehicle()) || this.hasClearBallLineOfSight(var4, var5, living.getBoundingBox().getCenter())) {
                     return living;
                  }
               } else if (((!var3 && isHostileEnemy(living, var2)) || (var3 && living instanceof AbstractHorse))
                  && this.hasClearBallLineOfSight(var4, var5, living.getBoundingBox().getCenter())) {
                  return living;
               }
            }

            this.intendedTargetUuid = null;
            this.directCrosshairTarget = false;
         }

         if (!var3) {
            List var32 = var4.getEntitiesOfClass(LivingEntity.class, this.getBoundingBox().inflate(40.0));
            LivingEntity var35 = null;
            double var37 = 1.7976931348623157E308;

            for (int var13 = 0; var13 < var32.size(); var13++) {
               LivingEntity var38 = (LivingEntity)var32.get(var13);
               if (isHostileEnemy(var38, var2)) {
                  Vec3 var40 = var38.getBoundingBox().getCenter();
                  Vec3 var42 = var40.subtract(var5);
                  double var43 = var42.lengthSqr();
                  if (var43 > 1.0E-4) {
                     Vec3 var44 = var42.normalize();
                     Vec3 var20 = var40.subtract(var7);
                     Vec3 var45 = var20.lengthSqr() > 1.0E-4 ? var20.normalize() : var44;
                     double var22 = var6.dot(var44);
                     double var24 = var8.dot(var45);
                     if (var24 > 0.86 && var22 > 0.55 && this.hasClearBallLineOfSight(var4, var5, var40) && this.hasClearBallLineOfSight(var4, var7, var40)) {
                        double var26 = Math.max(var24, var22 * 0.92);
                        double var28 = var43 * (1.15 - var26);
                        if (var28 < var37) {
                           var37 = var28;
                           var35 = var38;
                        }
                     }
                  }
               }
            }

            if (var35 != null) {
               this.intendedTargetUuid = var35.getUUID();
               this.directCrosshairTarget = false;
            }

            return var35;
         } else {
            List var30 = var4.getEntitiesOfClass(AbstractHorse.class, this.getBoundingBox().inflate(48.0));
            AbstractHorse var33 = null;
            byte var11 = -1;
            double var12 = 1.7976931348623157E308;
            ServerPlayer var14 = var2 instanceof ServerPlayer ? (ServerPlayer)var2 : null;

            for (int var15 = 0; var15 < var30.size(); var15++) {
               AbstractHorse var16 = (AbstractHorse)var30.get(var15);
               if (var16 != null && var16.isAlive()) {
                  Vec3 horseCenter = var16.getBoundingBox().getCenter();
                  Vec3 var18 = horseCenter.subtract(var5);
                  double var19 = var18.lengthSqr();
                  double var21 = var19 > 1.0E-4 ? Math.max(var6.dot(var18.normalize()), var8.dot(var18.normalize())) : 1.0;
                  boolean ridingThisHorse = var2 != null && var16 == var2.getVehicle();
                  if (ridingThisHorse
                     || var21 > 0.78 && this.hasClearBallLineOfSight(var4, var5, horseCenter) && this.hasClearBallLineOfSight(var4, var7, horseCenter)) {
                     byte var17 = 1;
                     if (var14 != null) {
                        if (SpinManager.isCompanionHorse(var14, var16)) {
                           var17 = 3;
                        } else if (SpinManager.isOwnedHorse(var14, var16)) {
                           var17 = 2;
                        }
                     }

                     double var23 = var19 * (1.25 - 0.45 * var21);
                     if (var17 > var11 || var17 == var11 && var23 < var12) {
                        var11 = var17;
                        var12 = var23;
                        var33 = var16;
                     }
                  }
               }
            }

            if (var33 != null) {
               this.intendedTargetUuid = var33.getUUID();
               this.directCrosshairTarget = false;
               return var33;
            } else {
               return null;
            }
         }
      }
   }

   private void lockCrosshairTargetIfMissing() {
      if (this.intendedTargetUuid == null) {
         Entity var1 = this.getOwner();
         LivingEntity var2 = this.findHomingTarget(this.getDeltaMovement(), var1);
         if (var2 != null) {
            this.intendedTargetUuid = var2.getUUID();
         }
      }
   }

   private static boolean isHostileEnemy(LivingEntity var0, Entity var1) {
      if (var0 != null && var0.isAlive() && var0 != var1 && !(var0 instanceof AbstractHorse)) {
         if (var1 == null || !var0.isPassengerOfSameVehicle(var1) && !var1.isAlliedTo(var0)) {
            if (var0 instanceof FukoEntity
               || var0 instanceof StevenSteelEntity
               || var0 instanceof SbrRegistrarEntity
               || var0 instanceof SbrStableMasterEntity
               || (var0 instanceof HabitantEntity hab && !hab.isBetrayed())
               || var0 instanceof AbstractVillager
               || var0 instanceof IronGolem) {
               return false;
            } else if (!(var0 instanceof Enemy) && !(var0 instanceof DioBossEntity) && !(var0 instanceof HumanStandUserEntity)) {
               if (var0 instanceof Mob var2 && var2.getTarget() != null) {
                  return true;
               }

               return false;
            } else {
               return true;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }
}
