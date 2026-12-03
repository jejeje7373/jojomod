package com.jojo.mod.stand.entity;

import com.jojo.mod.stand.StandActionState;
import com.jojo.mod.stand.mining.StandBarrageMiningProfile;
import com.jojo.mod.stand.tusk.TuskAct4BasicAttackSupport;
import com.jojo.mod.stand.tusk.TuskCombatHandler;
import com.jojo.mod.stand.tusk.TuskData;
import com.jojo.mod.stand.tusk.TuskRuntime;
import com.jojo.mod.stand.tusk.TuskSoundManager;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.animation.AnimatableManager.ControllerRegistrar;
import software.bernie.geckolib.core.object.PlayState;

public final class TuskStandEntity extends AbstractStandEntity {
   public static final float BASE_SUMMON_PRESENTATION_DURATION_TICKS = 23.0F;
   public static final float ACT3_SUMMON_PRESENTATION_DURATION_TICKS = 56.0F;
   public static final float ACT4_SUMMON_PRESENTATION_DURATION_TICKS = 56.0F;
   public static final float SUMMON_PRESENTATION_DURATION_TICKS = 56.0F;
   private static final float MAX_SUMMON_PRESENTATION_CLOCK_TICKS = 160.0F;
   private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(TuskStandEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Boolean> REMOTE_RUSH_POSITION = SynchedEntityData.defineId(TuskStandEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> ACT4_V_READY_POSITION = SynchedEntityData.defineId(TuskStandEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Integer> SUMMON_PRESENTATION_SEQUENCE = SynchedEntityData.defineId(
      TuskStandEntity.class, EntityDataSerializers.INT
   );
   private static final EntityDataAccessor<Boolean> SUMMON_PRESENTATION_ACT4_V_ANCHOR = SynchedEntityData.defineId(
      TuskStandEntity.class, EntityDataSerializers.BOOLEAN
   );
   private static final RawAnimation ACT_4_IDLE = RawAnimation.begin().thenLoop("tusk_act_4_idle");
   private static final RawAnimation ACT_4_BARRAGE = RawAnimation.begin().thenLoop("tusk_act_4_barrage");
   private static final RawAnimation ACT_4_BLOCK = RawAnimation.begin().thenLoop("tusk_act_4_block");
   private static final RawAnimation ACT_4_V_READY = RawAnimation.begin().thenLoop("tusk_act_4_v_ready");
   private static final RawAnimation ACT_4_V_BARRAGE = RawAnimation.begin().thenPlay("tusk_act_4_v_barrage");
   public static double ACT4_V_STAND_RIGHT_OFFSET = 0.45;
   public static double ACT4_V_STAND_UP_OFFSET = 1.4;
   public static double ACT4_V_STAND_FORWARD_OFFSET = -1.45;
   public static float ACT4_V_STAND_YAW_DEGREES = -18.0F;
   public static float ACT4_V_STAND_PITCH_DEGREES = -20.0F;
   public static float ACT4_V_STAND_ROLL_DEGREES = -20.0F;
   private int clientSummonPresentationSequence = -2147483648;
   private float serverSummonPresentationTicks;
   private float previousSummonPresentationTicks;
   private float summonPresentationTicks;
   private static final RawAnimation ACT_4_LIGHT_1 = RawAnimation.begin().thenPlay("tusk_act_4_stab");
   private static final RawAnimation ACT_4_LIGHT_2 = RawAnimation.begin().thenPlay("tusk_act_4_light_followup");

   public TuskStandEntity(EntityType<? extends PathfinderMob> entityType, Level level) {
      super(entityType, level);
   }

   @Override
   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(ACT, 1);
      this.entityData.define(REMOTE_RUSH_POSITION, false);
      this.entityData.define(ACT4_V_READY_POSITION, false);
      this.entityData.define(SUMMON_PRESENTATION_SEQUENCE, 0);
      this.entityData.define(SUMMON_PRESENTATION_ACT4_V_ANCHOR, false);
   }

   public int getAct() {
      return Math.max(1, Math.min(4, (Integer)this.entityData.get(ACT)));
   }

   public void setAct(int act) {
      this.setAct(act, false);
   }

   public void setActImmediately(int act) {
      int clampedAct = Math.max(1, Math.min(4, act));
      this.entityData.set(ACT, clampedAct);
      this.finishSummonPresentation();
   }

   public void finishSummonPresentation() {
      if (!this.level().isClientSide()) {
         this.serverSummonPresentationTicks = 160.0F;
         this.entityData.set(SUMMON_PRESENTATION_ACT4_V_ANCHOR, false);
      }
   }

   public void setActForEvolution(int act) {
      this.setAct(act, true);
   }

   private void setAct(int act, boolean evolutionPresentation) {
      int clampedAct = Math.max(1, Math.min(4, act));
      if ((Integer)this.entityData.get(ACT) != clampedAct) {
         this.entityData.set(ACT, clampedAct);
         if (!this.level().isClientSide()) {
            this.restartSummonPresentation(false, evolutionPresentation);
         }
      }
   }

   public void restartSummonPresentation() {
      this.restartSummonPresentation(false, false);
   }

   public void restartSummonPresentationForAct4V() {
      this.restartSummonPresentation(true, true);
   }

   private void restartSummonPresentation(boolean useAct4VAnchor, boolean summonSoundOnly) {
      if (!this.level().isClientSide()) {
         this.serverSummonPresentationTicks = 0.0F;
         this.entityData.set(SUMMON_PRESENTATION_ACT4_V_ANCHOR, useAct4VAnchor);
         int next = (Integer)this.entityData.get(SUMMON_PRESENTATION_SEQUENCE) + 1;
         this.entityData.set(SUMMON_PRESENTATION_SEQUENCE, next);
         if (this.level() instanceof ServerLevel serverLevel
            && serverLevel.getEntity(this.getId()) == this
            && this.getOwnerPlayer() instanceof ServerPlayer owner) {
            if (summonSoundOnly) {
               TuskSoundManager.playSummonOnly(owner, this.getAct());
            } else {
               TuskSoundManager.playSummon(owner, this.getAct());
            }
         }
      }
   }

   public boolean usesAct4VSummonPresentationAnchor() {
      return (Boolean)this.entityData.get(SUMMON_PRESENTATION_ACT4_V_ANCHOR);
   }

   public float getSummonPresentationAge(float partialTick) {
      if (!this.level().isClientSide()) {
         return this.serverSummonPresentationTicks;
      } else {
         this.synchronizeClientSummonPresentationSequence();
         return Mth.lerp(Mth.clamp(partialTick, 0.0F, 1.0F), this.previousSummonPresentationTicks, this.summonPresentationTicks);
      }
   }

   public int getSummonPresentationSequence() {
      return (Integer)this.entityData.get(SUMMON_PRESENTATION_SEQUENCE);
   }

   public float getSummonPresentationDurationTicks() {
      return switch (this.getAct()) {
         case 3 -> 56.0F;
         case 4 -> 56.0F;
         default -> 23.0F;
      };
   }

   public boolean isSummonPresentationActive() {
      return this.isSummonPresentationActive(this.getSummonPresentationDurationTicks());
   }

   public boolean isSummonPresentationActive(float durationTicks) {
      return this.getSummonPresentationAge(1.0F) < Math.max(0.0F, durationTicks);
   }

   private void synchronizeClientSummonPresentationSequence() {
      if (this.level().isClientSide()) {
         int synchronizedSequence = (Integer)this.entityData.get(SUMMON_PRESENTATION_SEQUENCE);
         if (this.clientSummonPresentationSequence != synchronizedSequence) {
            this.clientSummonPresentationSequence = synchronizedSequence;
            this.previousSummonPresentationTicks = 0.0F;
            this.summonPresentationTicks = 0.0F;
         }
      }
   }

   private void tickSummonPresentation() {
      this.synchronizeClientSummonPresentationSequence();
      this.previousSummonPresentationTicks = this.summonPresentationTicks;
      this.summonPresentationTicks = Math.min(160.0F, this.summonPresentationTicks + 1.0F);
   }

   public boolean isRemoteRushPositioned() {
      return (Boolean)this.entityData.get(REMOTE_RUSH_POSITION);
   }

   public void setRemoteRushPositioned(boolean remote) {
      this.entityData.set(REMOTE_RUSH_POSITION, remote);
   }

   public boolean isAct4VReadyPositioned() {
      return (Boolean)this.entityData.get(ACT4_V_READY_POSITION);
   }

   public void setAct4VReadyPositioned(boolean ready) {
      this.entityData.set(ACT4_V_READY_POSITION, ready);
   }

   public boolean usesActionOwnedPosition() {
      return this.isRemoteRushPositioned() || this.isAct4VReadyPositioned();
   }

   public void lockAct4VReadyTransform(Player owner) {
      if (owner != null) {
         Vec3 position = getAct4VReadyAnchor(owner, 1.0F);
         this.setPos(position.x, position.y, position.z);
         this.setDeltaMovement(Vec3.ZERO);
         float yaw = getAct4VReadyYaw(owner, 1.0F);
         this.setYRot(yaw);
         this.yRotO = yaw;
         this.yBodyRot = yaw;
         this.yBodyRotO = yaw;
         this.setYHeadRot(yaw);
         this.yHeadRotO = yaw;
         this.setXRot(ACT4_V_STAND_PITCH_DEGREES);
         this.xRotO = ACT4_V_STAND_PITCH_DEGREES;
      }
   }

   public static Vec3 getAct4VReadyAnchor(Player owner, float partialTick) {
      if (owner == null) {
         return Vec3.ZERO;
      } else {
         float partial = Mth.clamp(partialTick, 0.0F, 1.0F);
         Vec3 ownerPosition = new Vec3(
            Mth.lerp((double)partial, owner.xOld, owner.getX()),
            Mth.lerp((double)partial, owner.yOld, owner.getY()),
            Mth.lerp((double)partial, owner.zOld, owner.getZ())
         );
         float ownerYaw = Mth.rotLerp(partial, owner.yRotO, owner.getYRot());
         float yawRadians = ownerYaw * 0.017453292F;
         Vec3 forward = new Vec3((double)(-Mth.sin(yawRadians)), 0.0, (double)Mth.cos(yawRadians));
         Vec3 right = new Vec3(forward.z, 0.0, -forward.x);
         return ownerPosition.add(right.scale(ACT4_V_STAND_RIGHT_OFFSET))
            .add(0.0, ACT4_V_STAND_UP_OFFSET, 0.0)
            .add(forward.scale(ACT4_V_STAND_FORWARD_OFFSET));
      }
   }

   public static float getAct4VReadyYaw(Player owner, float partialTick) {
      if (owner == null) {
         return ACT4_V_STAND_YAW_DEGREES;
      } else {
         float partial = Mth.clamp(partialTick, 0.0F, 1.0F);
         return Mth.rotLerp(partial, owner.yRotO, owner.getYRot()) + ACT4_V_STAND_YAW_DEGREES;
      }
   }

   @Override
   protected void followOwnerView(Player owner) {
      if (this.isAct4VReadyPositioned()) {
         this.lockAct4VReadyTransform(owner);
      } else if (!this.isRemoteRushPositioned()) {
         super.followOwnerView(owner);
      }
   }

   @Override
   protected boolean shouldFaceOwnerViewOnClient() {
      return !this.usesActionOwnedPosition();
   }

   @Override
   protected boolean usesStationarySummonAnchor() {
      return this.getAct() == 1;
   }

   @Override
   public Vec3 getRenderAnchor(Player owner, float partialTick) {
      if (this.isAct4VReadyPositioned() && owner != null) {
         return getAct4VReadyAnchor(owner, partialTick);
      } else if (!this.isRemoteRushPositioned()) {
         return super.getRenderAnchor(owner, partialTick);
      } else {
         float partial = Mth.clamp(partialTick, 0.0F, 1.0F);
         return new Vec3(
            Mth.lerp((double)partial, this.xOld, this.getX()),
            Mth.lerp((double)partial, this.yOld, this.getY()),
            Mth.lerp((double)partial, this.zOld, this.getZ())
         );
      }
   }

   @Override
   public StandBarrageMiningProfile getBarrageMiningProfile() {
      return this.getAct() == 4 ? StandBarrageMiningProfile.IRON : StandBarrageMiningProfile.DISABLED;
   }

   @Override
   public void registerControllers(ControllerRegistrar controllers) {
      controllers.add(new AnimationController[]{new AnimationController(this, "tusk_act4_main", 2, var1x -> {
         if (this.getAct() != 4) {
            return PlayState.STOP;
         } else {
            StandActionState var2 = this.getActionState();
            AnimationState var10000;
            RawAnimation var10001;
            if (var2 != null && var2.isBlocking()) {
               var10000 = var1x;
               var10001 = ACT_4_BLOCK;
            } else if (var2 == StandActionState.TUSK_ACT4_V_READY) {
               var10000 = var1x;
               var10001 = ACT_4_V_READY;
            } else if (var2 == StandActionState.TUSK_ACT4_V_BARRAGE) {
               var10000 = var1x;
               var10001 = ACT_4_V_BARRAGE;
            } else if (var2 != null && var2.isComboAttack()) {
               if (var2 != StandActionState.ATTACK_2 && var2 != StandActionState.ATTACK_4) {
                  var10000 = var1x;
                  var10001 = ACT_4_LIGHT_1;
               } else {
                  var10000 = var1x;
                  var10001 = ACT_4_LIGHT_2;
               }
            } else if (TuskAct4BasicAttackSupport.shouldPlayAct4PunchAnimation(var2)) {
               var10000 = var1x;
               var10001 = ACT_4_BARRAGE;
            } else {
               var10000 = var1x;
               var10001 = ACT_4_IDLE;
            }

            var10000.setAnimation(var10001);
            return PlayState.CONTINUE;
         }
      })});
   }

   @Override
   public void tick() {
      this.guardAct4VTick();
      TuskAct4BasicAttackSupport.tickAct4BasicAttack(this);
      super.tick();
      if (this.level().isClientSide()) {
         this.tickSummonPresentation();
      } else {
         this.serverSummonPresentationTicks = Math.min(160.0F, this.serverSummonPresentationTicks + 1.0F);
         if (this.getOwnerPlayer() != null) {
            int currentAct = TuskData.getCurrentAct(this.getOwnerPlayer());
            this.setAct(currentAct);
            if (currentAct != 4 && this.isBlockHeld()) {
               this.endBlock();
            }
         }
      }
   }

   private boolean isAct4VProtectedOnStand() {
      Player var1 = this.getOwnerPlayer();
      if (var1 != null && var1.isAlive() && !var1.isRemoved()) {
         return true;
      } else {
         return !(var1 instanceof ServerPlayer var2) ? false : TuskRuntime.state(var2).act4VHitSequenceActive || TuskCombatHandler.isAct4VInvulnerable(var2);
      }
   }

   private void keepAliveDuringAct4V() {
      float var1 = Math.max(1.0F, this.getMaxHealth());
      if (this.getHealth() < var1) {
         super.setHealth(var1);
      }

      this.deathTime = 0;
   }

   private void guardAct4VTick() {
      if (!this.level().isClientSide()) {
         if (this.isAct4VProtectedOnStand()) {
            this.keepAliveDuringAct4V();
         }
      }
   }

   @Override
   public void kill() {
      if (this.isAct4VProtectedOnStand()) {
         this.keepAliveDuringAct4V();
      } else {
         super.kill();
      }
   }

   @Override
   public void die(DamageSource var1) {
      if (this.isAct4VProtectedOnStand()) {
         this.keepAliveDuringAct4V();
      } else {
         super.die(var1);
      }
   }

   @Override
   public void setHealth(float var1) {
      if (this.isAct4VProtectedOnStand()) {
         float var2 = Math.max(1.0F, this.getMaxHealth());
         super.setHealth(Math.max(var1, var2));
         this.deathTime = 0;
      } else {
         super.setHealth(var1);
      }
   }
}
