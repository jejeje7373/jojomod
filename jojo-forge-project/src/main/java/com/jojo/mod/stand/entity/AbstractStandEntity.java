package com.jojo.mod.stand.entity;

import com.jojo.mod.mob.StandMobSupport;
import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.mining.StandBarrageMiningProfile;
import com.jojo.mod.stand.theworld.TheWorldCombatRuntime;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.animation.AnimatableManager.ControllerRegistrar;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

public abstract class AbstractStandEntity extends PathfinderMob implements GeoEntity {
   private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID = SynchedEntityData.defineId(AbstractStandEntity.class, EntityDataSerializers.OPTIONAL_UUID);
   private static final EntityDataAccessor<Integer> ACTION_STATE = SynchedEntityData.defineId(AbstractStandEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> ACTION_TICK = SynchedEntityData.defineId(AbstractStandEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Boolean> VISUALLY_HIDDEN = SynchedEntityData.defineId(AbstractStandEntity.class, EntityDataSerializers.BOOLEAN);
   private static final Map<StandActionState, RawAnimation> ANIMATIONS = createAnimations();
   public static double ANCHOR_LEFT = 0.62;
   public static double ANCHOR_BACK = 0.92;
   public static double ANCHOR_UP = 0.08;
   public static double FOLLOW_SMOOTHING = 1.0;
   public static int COMBO_RESET_TICKS = 18;
   public static double WALL_PADDING = 0.08;
   public static double ACTION_FORWARD = 1.18;
   public static double ACTION_UP = 0.1;
   public static float ACTION_MOVE_IN_PER_TICK = 0.24F;
   public static float ACTION_MOVE_OUT_PER_TICK = 0.16F;
   public static float COUNTER_ORBIT_RADIANS = 3.1415927F;
   public static float COUNTER_SELF_SPIN_DEGREES = 360.0F;
   private static final int WALL_RESOLVE_STEPS = 10;
   private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
   private int comboIndex;
   private int comboWindowTicks;
   private boolean bufferedAttack;
   private boolean blockHeld;
   private int basicAttackLockTicks;
   private float actionAnchorBlend;
   private float previousActionAnchorBlend;
   private float counterApproachProgress;
   private float previousCounterApproachProgress;
   private StandActionState bodyTransitionState = StandActionState.IDLE;
   private float bodyTransitionProgress;
   private float previousBodyTransitionProgress;
   private float bodyTransitionStartActionBlend;

   protected AbstractStandEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
      super(entityType, level);
      this.setNoGravity(true);
      this.setNoAi(true);
      this.noPhysics = true;
      this.noCulling = true;
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(OWNER_UUID, Optional.empty());
      this.entityData.define(ACTION_STATE, StandActionState.IDLE.id());
      this.entityData.define(ACTION_TICK, 0);
      this.entityData.define(VISUALLY_HIDDEN, false);
      StandMobSupport.defineSynchedData(this.entityData);
   }

   public void setOwner(Player owner) {
      this.entityData.set(OWNER_UUID, owner == null ? Optional.empty() : Optional.of(owner.getUUID()));
   }

   public Optional<UUID> getOwnerUuid() {
      return (Optional<UUID>)this.entityData.get(OWNER_UUID);
   }

   public Player getOwnerPlayer() {
      Optional<UUID> ownerUuid = this.getOwnerUuid();
      if (ownerUuid.isEmpty()) {
         return null;
      } else if (this.level() instanceof ServerLevel serverLevel) {
         return serverLevel.getPlayerByUUID(ownerUuid.get());
      } else {
         for (Player player : this.level().players()) {
            if (player.getUUID().equals(ownerUuid.get())) {
               return player;
            }
         }

         return null;
      }
   }

   public StandActionState getActionState() {
      return StandActionState.byId((Integer)this.entityData.get(ACTION_STATE));
   }

   public int getActionTick() {
      return (Integer)this.entityData.get(ACTION_TICK);
   }

   public int getComboIndex() {
      return this.comboIndex;
   }

   public boolean isBlockHeld() {
      return this.blockHeld;
   }

   public boolean isVisuallyHidden() {
      return (Boolean)this.entityData.get(VISUALLY_HIDDEN);
   }

   public StandBarrageMiningProfile getBarrageMiningProfile() {
      return StandBarrageMiningProfile.DISABLED;
   }

   public void setVisuallyHidden(boolean hidden) {
      this.entityData.set(VISUALLY_HIDDEN, hidden);
   }

   public float getActionAnchorBlend() {
      return this.actionAnchorBlend;
   }

   public float getActionAnchorBlend(float partialTick) {
      return Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), this.previousActionAnchorBlend, this.actionAnchorBlend);
   }

   public void setActionState(StandActionState state) {
      StandActionState safeState = state == null ? StandActionState.IDLE : state;
      this.entityData.set(ACTION_STATE, safeState.id());
      this.entityData.set(ACTION_TICK, 0);
      if (!this.level().isClientSide() && this.getOwnerPlayer() instanceof ServerPlayer owner) {
         TheWorldCombatRuntime.onStandActionStateChanged(owner);
      }
   }

   public boolean requestBasicAttack() {
      if (this.basicAttackLockTicks > 0) {
         return false;
      } else {
         StandActionState state = this.getActionState();
         if (state == StandActionState.DESUMMONING || state.isBlocking()) {
            return false;
         } else if (state.isComboAttack()) {
            this.bufferedAttack = true;
            return true;
         } else if (state.isAttack()) {
            return false;
         } else {
            this.startNextComboAttack();
            return true;
         }
      }
   }

   public boolean beginBlock() {
      StandActionState state = this.getActionState();
      if (state != StandActionState.SUMMONING && state != StandActionState.DESUMMONING && !state.isAttack()) {
         this.blockHeld = true;
         this.bufferedAttack = false;
         this.setActionState(StandActionState.BLOCK_START);
         return true;
      } else {
         return false;
      }
   }

   public boolean endBlock() {
      this.blockHeld = false;
      if (this.getActionState() != StandActionState.BLOCK_START && this.getActionState() != StandActionState.BLOCK_HOLD) {
         return false;
      } else {
         this.setActionState(StandActionState.BLOCK_END);
         return true;
      }
   }

   public boolean beginBarrage() {
      StandActionState state = this.getActionState();
      if (state == StandActionState.SUMMONING || state == StandActionState.DESUMMONING || state.isBlocking()) {
         return false;
      } else if (state == StandActionState.BARRAGE) {
         return true;
      } else {
         this.blockHeld = false;
         this.bufferedAttack = false;
         this.comboIndex = 0;
         this.comboWindowTicks = 0;
         this.setActionState(StandActionState.BARRAGE);
         return true;
      }
   }

   public boolean endBarrage() {
      if (this.getActionState() != StandActionState.BARRAGE) {
         return false;
      } else {
         this.setActionState(StandActionState.IDLE);
         return true;
      }
   }

   public void cancelCombatActions() {
      this.blockHeld = false;
      this.bufferedAttack = false;
      this.comboIndex = 0;
      this.comboWindowTicks = 0;
      StandActionState state = this.getActionState();
      if (state != StandActionState.SUMMONING && state != StandActionState.DESUMMONING) {
         this.setActionState(StandActionState.IDLE);
      }
   }

   private void startNextComboAttack() {
      this.comboIndex = this.comboIndex >= 5 ? 1 : this.comboIndex + 1;
      this.comboWindowTicks = COMBO_RESET_TICKS;
      this.bufferedAttack = false;
      if (this.comboIndex >= 5) {
         this.basicAttackLockTicks = Math.max(this.basicAttackLockTicks, 60);
      }

      this.setActionState(StandActionState.attack(this.comboIndex));
   }

   public void tick() {
      this.guardOwnerAct4VTick();
      this.noPhysics = true;
      this.setNoGravity(true);
      this.setNoAi(true);
      this.setDeltaMovement(Vec3.ZERO);
      super.tick();
      Player owner = this.getOwnerPlayer();
      this.updateActionAnchorBlend();
      this.updateCounterApproachProgress();
      this.updateBodyTransitionProgress();
      if (owner != null && owner.isAlive() && !owner.isRemoved()) {
         if (this.level().isClientSide()) {
            if (this.shouldFaceOwnerViewOnClient()) {
               this.faceWithOwnerView(owner, owner.getYRot());
            }
         } else {
            this.followOwnerView(owner);
         }
      }

      if (this.level().isClientSide()) {
         StandMobSupport.tickClientMobOwner(this);
      } else {
         label52: {
            label45: {
               if (owner != null) {
                  if (!owner.isAlive()) {
                     break label52;
                  }

                  if (!owner.isRemoved()) {
                     break label45;
                  }
               }

               if (!StandMobSupport.tickServerMobOwner(this)) {
                  break label52;
               }
            }

            if (this.basicAttackLockTicks > 0) {
               this.basicAttackLockTicks--;
            }

            int nextActionTick = this.getActionTick() + 1;
            this.entityData.set(ACTION_TICK, nextActionTick);
            this.updateTimedState(nextActionTick);
            if (!this.getActionState().isAttack() && this.comboWindowTicks > 0) {
               this.comboWindowTicks--;
               if (this.comboWindowTicks <= 0) {
                  this.comboIndex = 0;
                  this.bufferedAttack = false;
               }
            }

            return;
         }

         this.discard();
      }
   }

   public boolean hurt(DamageSource source, float amount) {
      if (this.level().isClientSide()) {
         return false;
      } else if (source == null) {
         return false;
      } else {
         Player owner = this.getOwnerPlayer();
         if (!this.isOwnerProtectedOrCreative()) {
            if (owner == null) {
               return StandMobSupport.hurtMobOwner(this, source, amount);
            }

            if (owner.isAlive()) {
               if (!owner.isRemoved()) {
                  Entity attacker = source == null ? null : source.getEntity();
                  if (attacker == owner) {
                     return false;
                  }

                  if (attacker instanceof AbstractStandEntity attackingStand && attackingStand.getOwnerUuid().map(owner.getUUID()::equals).orElse(false)) {
                     return false;
                  }

                  return owner.hurt(source, Math.max(0.0F, amount));
               }

               return StandMobSupport.hurtMobOwner(this, source, amount);
            }
         }

         return false;
      }
   }

   protected void followOwnerView(Player owner) {
      float yaw = owner.getYRot();
      Vec3 desired = this.computeCollisionSafeAnchor(owner, owner.position(), yaw, this.actionAnchorBlend, 0.0F);
      this.setPos(desired.x, desired.y, desired.z);
      this.faceWithOwnerView(owner, yaw);
   }

   protected boolean shouldFaceOwnerViewOnClient() {
      return true;
   }

   protected boolean usesStationarySummonAnchor() {
      return false;
   }

   public Vec3 getRenderAnchor(Player owner, float partialTick) {
      if (owner == null) {
         return this.position();
      } else {
         float clampedPartial = Mth.clamp(partialTick, 0.0F, 1.0F);
         Vec3 ownerPosition = new Vec3(
            Mth.lerp((double)clampedPartial, owner.xOld, owner.getX()),
            Mth.lerp((double)clampedPartial, owner.yOld, owner.getY()),
            Mth.lerp((double)clampedPartial, owner.zOld, owner.getZ())
         );
         float yaw = Mth.rotLerp(clampedPartial, owner.yRotO, owner.getYRot());
         return this.computeCollisionSafeAnchor(owner, ownerPosition, yaw, this.getActionAnchorBlend(clampedPartial), clampedPartial);
      }
   }

   public Vec3 getCombatAnchor(Player owner) {
      return owner == null ? this.position() : this.computeCollisionSafeAnchor(owner, owner.position(), owner.getYRot(), this.actionAnchorBlend, 0.0F);
   }

   private Vec3 computeCollisionSafeAnchor(Player owner, Vec3 ownerPosition, float yaw, float actionBlend, float partialTick) {
      float yawRadians = yaw * 0.017453292F;
      Vec3 forward = new Vec3((double)(-Mth.sin(yawRadians)), 0.0, (double)Mth.cos(yawRadians));
      Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
      Vec3 origin = ownerPosition.add(0.0, ANCHOR_UP, 0.0);
      Vec3 idleAnchor = origin.subtract(forward.scale(ANCHOR_BACK)).subtract(right.scale(ANCHOR_LEFT));
      Vec3 actionAnchor = origin.add(forward.scale(ACTION_FORWARD)).add(0.0, ACTION_UP, 0.0);
      StandActionState actionState = this.getActionState();
      Vec3 desired;
      if (actionState == StandActionState.SUMMONING) {
         if (this.usesStationarySummonAnchor()) {
            desired = idleAnchor;
         } else {
            float progress = this.getBodyTransitionProgress(partialTick);
            desired = origin.lerp(idleAnchor, (double)progress);
         }
      } else if (actionState == StandActionState.DESUMMONING) {
         float progress = this.getBodyTransitionProgress(partialTick);
         Vec3 transitionStart = idleAnchor.lerp(actionAnchor, (double)Mth.clamp(this.bodyTransitionStartActionBlend, 0.0F, 1.0F));
         desired = transitionStart.lerp(origin, (double)progress);
      } else if (actionState != StandActionState.COUNTER_READY && actionState != StandActionState.COUNTER_ATTACK) {
         desired = idleAnchor.lerp(actionAnchor, (double)Mth.clamp(actionBlend, 0.0F, 1.0F));
      } else {
         float progress = this.getCounterApproachProgress(partialTick);
         double startRadius = Math.sqrt(ANCHOR_LEFT * ANCHOR_LEFT + ANCHOR_BACK * ANCHOR_BACK);
         double startAngle = Math.atan2(-ANCHOR_LEFT, -ANCHOR_BACK);
         double angle = startAngle + (double)(COUNTER_ORBIT_RADIANS * progress);
         double radius = Mth.lerp((double)progress, startRadius, ACTION_FORWARD);
         Vec3 orbitPoint = origin.add(right.scale(Math.sin(angle) * radius))
            .add(forward.scale(Math.cos(angle) * radius))
            .add(0.0, ACTION_UP * (double)progress, 0.0);
         float finalCorrection = smoothStep(0.72F, 1.0F, progress);
         desired = orbitPoint.lerp(actionAnchor, (double)finalCorrection);
      }

      if (this.isBlockCollisionFree(owner, desired)) {
         return desired;
      } else {
         double low = 0.0;
         double high = 1.0;

         for (int i = 0; i < 10; i++) {
            double mid = (low + high) * 0.5;
            Vec3 candidate = origin.lerp(desired, mid);
            if (this.isBlockCollisionFree(owner, candidate)) {
               low = mid;
            } else {
               high = mid;
            }
         }

         double distance = origin.distanceTo(desired);
         double paddedProgress = distance <= 1.0E-5 ? 0.0 : Math.max(0.0, low - WALL_PADDING / distance);
         return origin.lerp(desired, paddedProgress);
      }
   }

   private boolean isBlockCollisionFree(Player owner, Vec3 position) {
      AABB box = owner.getBoundingBox()
         .move(position.x - owner.getX(), position.y - owner.getY(), position.z - owner.getZ())
         .deflate(0.025, 0.01, 0.025);
      return !this.level().getBlockCollisions(this, box).iterator().hasNext();
   }

   private void updateActionAnchorBlend() {
      this.previousActionAnchorBlend = this.actionAnchorBlend;
      float target = usesForwardActionAnchor(this.getActionState()) ? 1.0F : 0.0F;
      float speed = target > this.actionAnchorBlend ? ACTION_MOVE_IN_PER_TICK : ACTION_MOVE_OUT_PER_TICK;
      this.actionAnchorBlend = Mth.approach(this.actionAnchorBlend, target, speed);
   }

   private static boolean usesForwardActionAnchor(StandActionState state) {
      return state != StandActionState.IDLE
         && state != StandActionState.FOLLOWING
         && state != StandActionState.SUMMONING
         && state != StandActionState.DESUMMONING
         && state != StandActionState.TIME_STOP_CAST
         && state != StandActionState.TELEPORT
         && !state.isKnifeThrow();
   }

   public float getCounterBodyYawOffset(float partialTick) {
      StandActionState state = this.getActionState();
      return state != StandActionState.COUNTER_READY && state != StandActionState.COUNTER_ATTACK
         ? 0.0F
         : COUNTER_SELF_SPIN_DEGREES * this.getCounterApproachProgress(partialTick);
   }

   private void updateCounterApproachProgress() {
      this.previousCounterApproachProgress = this.counterApproachProgress;
      StandActionState state = this.getActionState();
      if (state != StandActionState.COUNTER_READY && state != StandActionState.COUNTER_ATTACK) {
         this.counterApproachProgress = 0.0F;
         this.previousCounterApproachProgress = 0.0F;
      } else {
         float step = 1.0F / (float)Math.max(1, 20);
         this.counterApproachProgress = Mth.approach(this.counterApproachProgress, 1.0F, step);
      }
   }

   private void updateBodyTransitionProgress() {
      StandActionState state = this.getActionState();
      if (state != this.bodyTransitionState) {
         this.bodyTransitionState = state;
         this.bodyTransitionStartActionBlend = this.actionAnchorBlend;
         float initial = state != StandActionState.SUMMONING && state != StandActionState.DESUMMONING
            ? 0.0F
            : Mth.clamp((float)this.getActionTick() / (float)bodyTransitionMovementTicks(state), 0.0F, 1.0F);
         this.bodyTransitionProgress = initial;
         this.previousBodyTransitionProgress = initial;
      }

      this.previousBodyTransitionProgress = this.bodyTransitionProgress;
      if (state != StandActionState.SUMMONING && state != StandActionState.DESUMMONING) {
         this.bodyTransitionProgress = 0.0F;
         this.previousBodyTransitionProgress = 0.0F;
      } else {
         this.bodyTransitionProgress = Mth.approach(this.bodyTransitionProgress, 1.0F, 1.0F / (float)bodyTransitionMovementTicks(state));
      }
   }

   private float getBodyTransitionProgress(float partialTick) {
      float linear = Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), this.previousBodyTransitionProgress, this.bodyTransitionProgress);
      linear = Mth.clamp(linear, 0.0F, 1.0F);
      return linear * linear * (3.0F - 2.0F * linear);
   }

   private static int bodyTransitionMovementTicks(StandActionState state) {
      return state == StandActionState.SUMMONING ? Math.max(1, 6) : Math.max(1, state.durationTicks());
   }

   public float getPresentationAlpha(float partialTick) {
      float progress = this.getBodyTransitionProgress(partialTick);

      return switch (this.getActionState()) {
         case DESUMMONING -> 1.0F - smoothStep(0.08F, 0.95F, progress);
         default -> 1.0F;
      };
   }

   private float getCounterApproachProgress(float partialTick) {
      float linear = Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), this.previousCounterApproachProgress, this.counterApproachProgress);
      linear = Mth.clamp(linear, 0.0F, 1.0F);
      return linear * linear * (3.0F - 2.0F * linear);
   }

   private static float smoothStep(float edge0, float edge1, float value) {
      if (edge0 == edge1) {
         return value < edge0 ? 0.0F : 1.0F;
      } else {
         float t = Mth.clamp((value - edge0) / (edge1 - edge0), 0.0F, 1.0F);
         return t * t * (3.0F - 2.0F * t);
      }
   }

   protected void faceWithOwnerView(Player owner, float yaw) {
      float standYaw = yaw + this.getCounterBodyYawOffset(0.0F);
      this.setYRot(standYaw);
      this.yRotO = standYaw;
      this.yBodyRot = standYaw;
      this.yBodyRotO = standYaw;
      this.setYHeadRot(standYaw);
      this.yHeadRotO = standYaw;
      float pitch = Mth.clamp(owner.getXRot() * 0.2F, -12.0F, 12.0F);
      this.setXRot(pitch);
      this.xRotO = pitch;
   }

   protected void updateTimedState(int actionTick) {
      StandActionState state = this.getActionState();
      if (state == StandActionState.BLOCK_START && actionTick >= state.durationTicks()) {
         this.setActionState(this.blockHeld ? StandActionState.BLOCK_HOLD : StandActionState.BLOCK_END);
      } else if (state == StandActionState.BLOCK_END && actionTick >= state.durationTicks()) {
         this.setActionState(StandActionState.IDLE);
      } else if (state == StandActionState.SUMMONING && actionTick >= state.durationTicks()) {
         this.setActionState(StandActionState.IDLE);
      } else if (state == StandActionState.DESUMMONING && actionTick >= state.durationTicks()) {
         this.discard();
      } else {
         if (state.isComboAttack() && actionTick >= state.durationTicks()) {
            if (this.bufferedAttack && state != StandActionState.ATTACK_5) {
               this.startNextComboAttack();
            } else {
               if (state == StandActionState.ATTACK_5) {
                  this.comboIndex = 0;
                  this.comboWindowTicks = 0;
               } else {
                  this.comboWindowTicks = COMBO_RESET_TICKS;
               }

               this.bufferedAttack = false;
               this.setActionState(StandActionState.IDLE);
            }
         }

         if (!state.isComboAttack()
            && state.durationTicks() > 0
            && state != StandActionState.SUMMONING
            && state != StandActionState.DESUMMONING
            && state != StandActionState.BLOCK_START
            && state != StandActionState.BLOCK_END
            && actionTick >= state.durationTicks()) {
            this.setActionState(StandActionState.IDLE);
         }
      }
   }

   private static Map<StandActionState, RawAnimation> createAnimations() {
      Map<StandActionState, RawAnimation> animations = new EnumMap<>(StandActionState.class);

      for (StandActionState state : StandActionState.values()) {
         RawAnimation animation = RawAnimation.begin();
         animations.put(state, state.looping() ? animation.thenLoop(state.animationName()) : animation.thenPlay(state.animationName()));
      }

      return animations;
   }

   public void registerControllers(ControllerRegistrar controllers) {
      controllers.add(new AnimationController[]{new AnimationController(this, "stand_main", 1, animationState -> {
         animationState.setAnimation(ANIMATIONS.get(this.getActionState()));
         return PlayState.CONTINUE;
      })});
   }

   public AnimatableInstanceCache getAnimatableInstanceCache() {
      return this.animationCache;
   }

   public void addAdditionalSaveData(CompoundTag tag) {
      super.addAdditionalSaveData(tag);
      this.getOwnerUuid().ifPresent(uuid -> tag.putUUID("StandOwner", uuid));
      tag.putInt("StandAction", this.getActionState().id());
      tag.putInt("StandActionTick", this.getActionTick());
      tag.putInt("StandComboIndex", this.comboIndex);
      tag.putInt("StandComboWindow", this.comboWindowTicks);
      tag.putBoolean("StandBlockHeld", this.blockHeld);
      tag.putInt("StandBasicAttackLock", this.basicAttackLockTicks);
      tag.putBoolean("StandVisuallyHidden", this.isVisuallyHidden());
      tag.putFloat("StandActionAnchorBlend", this.actionAnchorBlend);
   }

   public void readAdditionalSaveData(CompoundTag tag) {
      super.readAdditionalSaveData(tag);
      if (tag.hasUUID("StandOwner")) {
         this.entityData.set(OWNER_UUID, Optional.of(tag.getUUID("StandOwner")));
      }

      this.entityData.set(ACTION_STATE, StandActionState.byId(tag.getInt("StandAction")).id());
      this.entityData.set(ACTION_TICK, Math.max(0, tag.getInt("StandActionTick")));
      this.comboIndex = Mth.clamp(tag.getInt("StandComboIndex"), 0, 5);
      this.comboWindowTicks = Math.max(0, tag.getInt("StandComboWindow"));
      this.blockHeld = tag.getBoolean("StandBlockHeld");
      this.basicAttackLockTicks = Math.max(0, tag.getInt("StandBasicAttackLock"));
      this.entityData.set(VISUALLY_HIDDEN, tag.getBoolean("StandVisuallyHidden"));
      this.actionAnchorBlend = Mth.clamp(tag.getFloat("StandActionAnchorBlend"), 0.0F, 1.0F);
      this.previousActionAnchorBlend = this.actionAnchorBlend;
      StandActionState loadedState = this.getActionState();
      if (loadedState != StandActionState.COUNTER_READY && loadedState != StandActionState.COUNTER_ATTACK) {
         this.counterApproachProgress = 0.0F;
      } else {
         this.counterApproachProgress = Mth.clamp((float)this.getActionTick() / (float)Math.max(1, 20), 0.0F, 1.0F);
      }

      this.previousCounterApproachProgress = this.counterApproachProgress;
      this.bodyTransitionState = loadedState;
      this.bodyTransitionStartActionBlend = this.actionAnchorBlend;
      if (loadedState != StandActionState.SUMMONING && loadedState != StandActionState.DESUMMONING) {
         this.bodyTransitionProgress = 0.0F;
      } else {
         this.bodyTransitionProgress = Mth.clamp((float)this.getActionTick() / (float)Math.max(1, loadedState.durationTicks()), 0.0F, 1.0F);
      }

      this.previousBodyTransitionProgress = this.bodyTransitionProgress;
   }

   public boolean isPushable() {
      return false;
   }

   protected void doPush(Entity entity) {
   }

   public boolean canBeCollidedWith() {
      return false;
   }

   public boolean shouldShowName() {
      return false;
   }

   public boolean removeWhenFarAway(double distanceToClosestPlayer) {
      return false;
   }

   protected final boolean isOwnerAct4VInvulnerable() {
      if (this.getOwnerPlayer() instanceof ServerPlayer var1 && TuskCombatHandler.isAct4VInvulnerable(var1)) {
         return true;
      }

      return false;
   }

   protected final boolean isOwnerProtectedOrCreative() {
      Player var1 = this.getOwnerPlayer();
      if (var1 == null) {
         return false;
      } else {
         Abilities var2 = var1.getAbilities();
         if (!var1.isCreative() && (var2 == null || !var2.invulnerable)) {
            if (var1 instanceof ServerPlayer var3 && TuskCombatHandler.isAct4VInvulnerable(var3)) {
               return true;
            }

            return false;
         } else {
            return true;
         }
      }
   }

   protected final boolean isOwnerAliveForStand() {
      Player var1 = this.getOwnerPlayer();
      return var1 != null && var1.isAlive() && !var1.isRemoved();
   }

   protected final void guardOwnerAct4VTick() {
      if (!this.level().isClientSide()) {
         Player var1 = this.getOwnerPlayer();
         if (var1 != null && var1.isAlive() && !var1.isRemoved()) {
            float var2 = Math.max(1.0F, this.getMaxHealth());
            if (this.getHealth() < var2) {
               super.setHealth(var2);
            }

            this.deathTime = 0;
         }

         if (var1 instanceof ServerPlayer var3 && !var3.isRemoved() && TuskCombatHandler.isAct4VInvulnerable(var3)) {
            if (var3.getHealth() <= 0.0F) {
               var3.setHealth(1.0F);
            }

            var3.deathTime = 0;
         }
      }
   }

   public boolean isInvulnerableTo(DamageSource var1) {
      if (this.isOwnerProtectedOrCreative()) {
         return true;
      } else {
         Player var2 = this.getOwnerPlayer();
         return var2 != null && var2.isInvulnerableTo(var1);
      }
   }

   protected void actuallyHurt(DamageSource var1, float var2) {
   }

   public void setHealth(float var1) {
      if (!this.isOwnerAliveForStand() && !this.isOwnerAct4VInvulnerable()) {
         super.setHealth(var1);
      } else {
         float var2 = Math.max(1.0F, this.getMaxHealth());
         super.setHealth(Math.max(var1, var2));
         this.deathTime = 0;
      }
   }

   public void die(DamageSource var1) {
      if (!this.isOwnerAliveForStand() && !this.isOwnerAct4VInvulnerable()) {
         super.die(var1);
      } else {
         super.setHealth(Math.max(1.0F, this.getMaxHealth()));
         this.deathTime = 0;
      }
   }

   public void kill() {
      if (!this.isOwnerAliveForStand() && !this.isOwnerAct4VInvulnerable()) {
         super.kill();
      } else {
         super.setHealth(Math.max(1.0F, this.getMaxHealth()));
         this.deathTime = 0;
      }
   }
}
