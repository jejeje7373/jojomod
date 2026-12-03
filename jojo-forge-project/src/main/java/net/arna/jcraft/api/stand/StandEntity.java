package net.arna.jcraft.api.stand;

import com.google.common.base.MoreObjects;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.MoveUsage;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.moves.AbstractCounterAttack;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.component.living.CommonStandComponent;
import net.arna.jcraft.api.itfs.ICustomDamageHandler;
import net.arna.jcraft.api.misc.BoundSoundPlayer;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.common.ai.AttackerBrainInfo;
import net.arna.jcraft.common.ai.CombatEntityContext;
import net.arna.jcraft.common.ai.CombatInstantContext;
import net.arna.jcraft.common.attack.core.MoveMapImpl;
import net.arna.jcraft.common.attack.core.itfs.AttackRotationOffsetOverride;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.common.marker.BlockMarkerMoves;
import net.arna.jcraft.common.network.c2s.PlayerInputPacket;
import net.arna.jcraft.common.tickable.MoveTickQueue;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.DashData;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.StandAnimationState;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.control.JumpControl;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public abstract class StandEntity<E extends StandEntity<E, S>, S extends Enum<S> & StandAnimationState<E>>
   extends Mob
   implements IAttacker<E, S>,
   ICustomDamageHandler,
   MoveSet.ReloadListener<E, S> {
   private MoveSet<E, S> moveSet;
   @NonNull
   private final MoveMap<E, S> moveMap = new MoveMapImpl<>();
   private static final EntityDataAccessor<String> MOVE_SET = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Boolean> SAMESTATE = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> RESET = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Integer> MOVESTUN = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> SKIN = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Float> ROTATIONOFFSET = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> DISTANCEOFFSET = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> YDISTANCEOFFSET = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> ALPHA_OVERRIDE = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> STANDGAUGE = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> FREEX = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> FREEY = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Float> FREEZ = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.FLOAT);
   private static final EntityDataAccessor<Boolean> FREE = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> REMOTE = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<String> USER_POSE = SynchedEntityData.defineId(StandEntity.class, EntityDataSerializers.STRING);
   protected int tsTime = 0;
   private float prevAlpha = 1.0F;
   @Nullable
   private LivingEntity user = null;
   public boolean wantToBlock = false;
   public boolean blocking = false;
   private boolean holding = false;
   protected boolean idleOverride = false;
   public static final float ATTACK_ROTATION = 90.0F;
   protected float maxStandGauge = 90.0F;
   protected MoveInputType queuedMove;
   private MoveInputType holdingType;
   private AbstractMove<?, ? super E> curMove;
   private MoveUsage moveUsage;
   public AbstractMove<?, ? super E> prevMove;
   public int armorPoints;
   private boolean performedThisTick;
   public int lastRemoteInputTime;
   public Vec3 remoteSpeed = Vec3.ZERO;
   private double remoteForwardInput = 0.0;
   private double remoteSideInput = 0.0;
   private boolean remoteJumpInput = false;
   private boolean remoteSneakInput = false;
   private boolean playSummonAnim = true;
   private boolean playSummonSound = true;
   private boolean playDesummonSound = true;
   public static final AzCommand SUMMON_ANIMATION = AzCommand.create("base_controller", "summon");
   private final StandType standType;
   protected Vector3f[] auraColors = new Vector3f[]{
      new Vector3f(), new Vector3f(1.0F, 0.0F, 0.0F), new Vector3f(0.0F, 1.0F, 0.0F), new Vector3f(0.0F, 0.0F, 1.0F)
   };

   protected StandEntity(StandType type, Level world) {
      super(type.getEntityType(), world);
      this.moveSet = MoveSetManager.get(type, "default");
      if (this.moveSet == null) {
         throw new NoSuchElementException("No 'default' move set found for stand" + type);
      } else {
         this.moveSet.registerListener(this);
         this.standType = type;
         this.noCulling = true;
         this.setStandGauge(this.getMaxStandGauge() * 0.6F);

         assert this.getThis() == this;
      }
   }

   public boolean forwardInputToSpec(MoveInputType type) {
      return false;
   }

   public boolean acceptsUserMoveInit(MoveInputType type) {
      return true;
   }

   public boolean allowMoveHandling() {
      return true;
   }

   @NonNull
   @Override
   public LivingEntity getUserOrThrow() {
      if (this.user == null) {
         throw new NullPointerException("No user set");
      } else {
         return this.user;
      }
   }

   public StandData getStandData() {
      return this.getStandType().getData();
   }

   @Override
   public boolean hasUser() {
      return this.user != null;
   }

   public int getModeOrdinal() {
      return 0;
   }

   @Override
   public S getState() {
      return this.boxState(this.getRawState());
   }

   public int getRawState() {
      return (Integer)this.entityData.get(STATE);
   }

   protected boolean isReset() {
      return (Boolean)this.entityData.get(RESET);
   }

   protected void setReset(boolean reset) {
      this.entityData.set(RESET, reset);
   }

   public final void playStateAnimation() {
      this.getState().playAnimation(this.getThis());
   }

   public void setStateNoReset(@Nullable S state) {
      if (state != null) {
         this.setRawStateNoReset(state.ordinal());
         state.playAnimation(this.getThis());
      }
   }

   public void setRawStateNoReset(int state) {
      this.entityData.set(STATE, state);
   }

   @Override
   public void setState(S state) {
      this.setRawState(state.ordinal());
      state.playAnimation(this.getThis());
   }

   public void setRawState(int state) {
      int oldState = this.getRawState();
      boolean sameState = oldState == state || oldState <= 1;
      this.entityData.set(STATE, state);
      this.entityData.set(SAMESTATE, sameState);
      this.setReset(!sameState && state == this.getIdleState().ordinal());
   }

   public boolean isSameState() {
      return (Boolean)this.entityData.get(SAMESTATE);
   }

   public void setSameState(boolean sameState) {
      this.entityData.set(SAMESTATE, sameState);
   }

   @Override
   public int getMoveStun() {
      return (Integer)this.entityData.get(MOVESTUN);
   }

   @Override
   public void setMoveStun(int moveStun) {
      this.entityData.set(MOVESTUN, moveStun);
   }

   public int getSkin() {
      return Mth.clamp((Integer)this.entityData.get(SKIN), 0, this.getStandData().getInfo().getSkinCount());
   }

   public void setSkin(int skin) {
      if (skin < 0 || skin >= this.getStandData().getInfo().getSkinCount()) {
         skin = 0;
      }

      this.entityData.set(SKIN, skin);
   }

   public float getRotationOffset() {
      return (Float)this.entityData.get(ROTATIONOFFSET);
   }

   public void setRotationOffset(float rotationOffset) {
      this.entityData.set(ROTATIONOFFSET, rotationOffset);
   }

   public float getDistanceOffset() {
      return (Float)this.entityData.get(DISTANCEOFFSET);
   }

   public void setDistanceOffset(float distanceOffset) {
      this.entityData.set(DISTANCEOFFSET, distanceOffset);
   }

   public float getYDistanceOffset() {
      return (Float)this.entityData.get(YDISTANCEOFFSET);
   }

   public void setYDistanceOffset(float yDistanceOffset) {
      this.entityData.set(YDISTANCEOFFSET, yDistanceOffset);
   }

   public boolean hasAlphaOverride() {
      return this.getAlphaOverride() >= 0.0F;
   }

   public float getAlphaOverride() {
      return (Float)this.entityData.get(ALPHA_OVERRIDE);
   }

   public void setAlphaOverride(float alpha) {
      this.entityData.set(ALPHA_OVERRIDE, alpha);
   }

   public void resetAlphaOverride() {
      this.setAlphaOverride(-1.0F);
   }

   public float getStandGauge() {
      return (Float)this.entityData.get(STANDGAUGE);
   }

   public void setStandGauge(float standGauge) {
      this.entityData.set(STANDGAUGE, standGauge);
   }

   public boolean isFree() {
      return (Boolean)this.entityData.get(FREE);
   }

   public void setFree(boolean free) {
      this.entityData.set(FREE, free);
   }

   @Override
   public void onMoveSetReload(MoveSet<E, S> moveSet) {
      if (this.moveSet.getName().equals(moveSet.getName())) {
         this.moveMap.copyFrom(moveSet.getMoveMap());
      }
   }

   protected void switchMoveSet(String name) {
      MoveSet<E, S> moveSet = MoveSetManager.get(this.getStandType(), name);
      if (moveSet == null) {
         JCraft.LOGGER.error("Move set '{}' not found for {}", name, this.getStandType());
      } else {
         this.switchMoveSet(moveSet);
         if (!this.level().isClientSide()) {
            this.entityData.set(MOVE_SET, name, true);
         }
      }
   }

   private void switchMoveSet(MoveSet<E, S> moveSet) {
      this.moveSet = moveSet;
      moveSet.registerListener(this);
      this.moveMap.copyFrom(moveSet.getMoveMap());
   }

   public void updateRemoteInputs(int f, int s, boolean j, boolean c) {
      Vec3 v = new Vec3((double)f, 0.0, (double)s).normalize();
      this.remoteForwardInput = v.x;
      this.remoteSideInput = v.z;
      this.remoteJumpInput = j;
      this.remoteSneakInput = c;
      this.lastRemoteInputTime = this.tickCount;
   }

   public boolean getRemoteJumpInput() {
      return this.remoteJumpInput;
   }

   public boolean getRemoteSneakInput() {
      return this.remoteSneakInput;
   }

   @Override
   public boolean isRemote() {
      return (Boolean)this.entityData.get(REMOTE);
   }

   public boolean remoteControllable() {
      return true;
   }

   public boolean isRemoteAndControllable() {
      return this.isRemote() && this.remoteControllable();
   }

   public void setRemote(boolean r) {
      this.entityData.set(REMOTE, r);
      if (r) {
         this.beginRemote();
      } else {
         this.endRemote();
      }
   }

   public void togglePilotMode() {
      this.setRemote(!this.isRemote());
   }

   protected void beginRemote() {
      if (this.user != null) {
         this.setFree(true);
         Vec3 fPos = this.user.position().add(this.user.getLookAngle());
         this.remoteSpeed = this.user.getDeltaMovement().scale(1.5);
         this.setDeltaMovement(this.remoteSpeed);
         this.setAlphaOverride(0.1F);
         this.unRide();
         this.noPhysics = false;
         this.hasImpulse = true;
         this.setPosRaw(fPos.x, this.user.getY() + 0.5, fPos.z);
      }
   }

   protected void endRemote() {
      this.setFree(false);
      this.resetAlphaOverride();
      if (this.user != null) {
         this.startRiding(this.user);
      }

      this.noPhysics = true;
   }

   public Vector3f getFreePos() {
      return new Vector3f((Float)this.entityData.get(FREEX), (Float)this.entityData.get(FREEY), (Float)this.entityData.get(FREEZ));
   }

   public void setFreePos(Vector3f freePos) {
      this.entityData.set(FREEX, freePos.x());
      this.entityData.set(FREEY, freePos.y());
      this.entityData.set(FREEZ, freePos.z());
   }

   public void setUserPose(@NonNull ResourceLocation poseId) {
      if (poseId == null) {
         throw new NullPointerException("poseId is marked non-null but is null");
      } else {
         this.entityData.set(USER_POSE, poseId.toString());
      }
   }

   @NotNull
   public ResourceLocation getUserPose() {
      String pose = (String)this.entityData.get(USER_POSE);
      return pose.isEmpty() ? this.standType.getId() : new ResourceLocation(pose);
   }

   @Override
   public LivingEntity getBaseEntity() {
      return this;
   }

   @Override
   public DamageSource getDamageSource() {
      return JDamageSources.stand(this);
   }

   @Nullable
   @Override
   public AbstractMove<?, ? super E> getCurrentMove() {
      return this.curMove;
   }

   public boolean tryFollowUp(MoveClass in, MoveClass followupType) {
      if (in == followupType && this.curMove != null && this.curMove.getMoveClass() == followupType && this.getMoveStun() < this.curMove.getWindupPoint()) {
         AbstractMove<?, ? super E> followup = this.curMove.getFollowup();
         if (followup != null) {
            this.setMove(followup, (S)followup.getAnimation());
            return true;
         }
      }

      return false;
   }

   @Override
   public void setCurrentMove(@Nullable AbstractMove<?, ? super E> move) {
      this.prevMove = this.curMove;
      this.curMove = move;
      if (this.prevMove != null) {
         this.prevMove.onDeactivate(this.getThis());
      }

      if (this.curMove != null) {
         this.moveUsage = new MoveUsage(this.tickCount, this.curMove);
      }
   }

   @Override
   public void queueMove(@Nullable MoveInputType type) {
      if (this.user != null) {
         if (type == null) {
            this.queuedMove = null;
         } else {
            MoveClass moveClass = type.getMoveClass();
            if (moveClass != null) {
               for (MoveMap.Entry<E, S> entry : this.moveMap.getEntries(moveClass)) {
                  if (!entry.getMove().canBeQueued(this.getThis())) {
                     return;
                  }
               }
            }

            if (type != MoveInputType.LIGHT || JComponentPlatformUtils.getCooldowns(this.user).getCooldown(CooldownType.STAND_LIGHT) <= 0) {
               this.queuedMove = type;
            }
         }
      }
   }

   @NotNull
   public Vec3 getLookAngle() {
      return this.calculateViewVector(0.0F, this.getYRot());
   }

   @NotNull
   public SoundSource getSoundSource() {
      return SoundSource.PLAYERS;
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(MOVE_SET, "default");
      this.entityData.define(STATE, 0);
      this.entityData.define(SAMESTATE, false);
      this.entityData.define(RESET, true);
      this.entityData.define(MOVESTUN, 0);
      this.entityData.define(SKIN, 0);
      this.entityData.define(ROTATIONOFFSET, -90.0F);
      this.entityData.define(DISTANCEOFFSET, 1.0F);
      this.entityData.define(YDISTANCEOFFSET, 0.0F);
      this.entityData.define(ALPHA_OVERRIDE, -1.0F);
      this.entityData.define(STANDGAUGE, 0.0F);
      this.entityData.define(FREE, false);
      this.entityData.define(REMOTE, false);
      this.entityData.define(FREEX, 0.0F);
      this.entityData.define(FREEY, 0.0F);
      this.entityData.define(FREEZ, 0.0F);
      this.entityData.define(USER_POSE, "");
   }

   public void onSyncedDataUpdated(@NotNull EntityDataAccessor<?> key) {
      super.onSyncedDataUpdated(key);
      if (MOVE_SET.equals(key) && this.level().isClientSide()) {
         this.switchMoveSet((String)this.entityData.get(MOVE_SET));
      }
   }

   @Override
   public boolean canAttack() {
      if (this.user == null || JUtils.isAffectedByTimeStop(this.user) || this.user.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
         return false;
      } else if (this.isRemote() && this.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
         return false;
      } else {
         return this.getCurrentMove() != null && !this.getCurrentMove().preventsMoves() ? true : this.getMoveStun() <= 0;
      }
   }

   public boolean shouldOffsetHeight() {
      return this.getState().ordinal() > 0;
   }

   public boolean handleMove(MoveClass moveClass) {
      MoveMap.Entry<E, S> entry = this.getFirstValidEntry(moveClass);
      if (entry == null) {
         return false;
      } else {
         AbstractMove<?, ? super E> move = entry.getMove();
         return this.handleMove(move.isCopyOnUse() ? move.copy() : move, entry.getCooldownType(), entry.getAnimState());
      }
   }

   public boolean handleMove(AbstractMove<?, ? super E> move, CooldownType cooldownType, @Nullable S animState) {
      if (!move.canBeInitiated(this.getThis())) {
         return false;
      } else {
         if (cooldownType != null && move.getCooldown() > 0) {
            CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(this.getUser());
            int cooldown = cooldowns.getCooldown(cooldownType);
            if (cooldown > 0) {
               return false;
            }

            if (!move.isManualCooldown()) {
               cooldowns.setCooldown(cooldownType, move.getCooldown());
            }
         }

         this.setMove(move, animState);
         return true;
      }
   }

   @Override
   public void setMove(AbstractMove<?, ? super E> move, @Nullable S animState) {
      this.setCurrentMove(move);
      move.onInitiate(this.getThis());
      if (move.getDuration() == 0) {
         move.doPerform(this.getThis());
         this.setCurrentMove(null);
      } else {
         this.setMoveStun(move.getDuration());
         if (animState != null) {
            this.setState(animState);
         }

         this.armorPoints = move.getArmor();
      }
   }

   public final void onUserMoveInput(MoveInputType type, boolean pressed, boolean moveInitiated) {
      this.onUserMoveInput(this.getCurrentMove(), type, pressed, moveInitiated);
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      if (this.getCurrentMove() != null) {
         if (this.getCurrentMove().onInitMove(this.getThis(), moveClass)) {
            return true;
         }

         if (this.getCurrentMove().getFollowup() != null
            && this.getCurrentMove().getFollowupFrame().isPresent()
            && this.getCurrentMove().getMoveClass() == moveClass
            && this.getMoveStun() <= this.getCurrentMove().getFollowupFrame().getAsInt()) {
            this.moveMap.initiateFollowup(this.getThis(), this.getCurrentMove(), false, 0);
         }
      }

      return this.handleMove(moveClass);
   }

   @Override
   public boolean canHoldMove(@Nullable MoveInputType type) {
      if (type != null && type.getMoveClass() != null) {
         MoveMap.Entry<E, S> entry = this.getFirstValidEntry(type.getMoveClass());
         return entry == null ? type.isHoldable() : (Boolean)MoreObjects.firstNonNull(entry.getMove().getIsHoldable(), type.isHoldable());
      } else {
         return false;
      }
   }

   public void standBlock() {
      if (this.user != null) {
         for (Projectile projectile : this.level().getEntitiesOfClass(Projectile.class, this.getBoundingBox().inflate(0.75), EntitySelector.ENTITY_STILL_ALIVE)) {
            if (projectile.getOwner() != this.user) {
               projectile.setDeltaMovement(projectile.getDeltaMovement().scale(-0.5).add(0.0, -0.1, 0.0));
               projectile.hurtMarked = true;
            }
         }

         JCraft.stun(this.user, 2, 2);
         this.user.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 5, 3, false, false, true));
      }
   }

   public void tryUnblock() {
      if (this.getMoveStun() < 1) {
         this.blocking = false;
      }
   }

   public void desummon() {
      this.desummon(true);
   }

   public void desummon(boolean playSound) {
      if (this.getCurrentMove() == null && this.getMoveStun() <= 0) {
         this.playDesummonSound = playSound;
         BlockMarkerMoves.remove(this);
         this.discard();
      }
   }

   public void idleOverride() {
      if (this.getCurrentMove() != null) {
         this.setCurrentMove(null);
      }

      this.setStandGauge(Mth.clamp(this.getStandGauge() + 0.5F, 0.0F, this.maxStandGauge));
      if (this.getRawState() != 0 || this.isReset()) {
         if (this.navigation.isDone() && this.getDeltaMovement().lengthSqr() < 0.001) {
            this.setRawState(0);
            this.boxState(0).playAnimation(this.getThis());
            this.setReset(false);
         }

         this.setDistanceOffset(this.getStandData().getIdleDistance());
         this.setRotationOffset(this.getStandData().getIdleRotation());
      }
   }

   @Override
   public void cancelMove() {
      this.cancelMove(false);
   }

   public void cancelMove(boolean offensiveCancel) {
      if (this.curMove != null) {
         if (offensiveCancel && !this.performedThisTick && this.curMove.shouldPerform(this.getThis(), this.getMoveStun() - 1)) {
            this.setPerformedThisTick(true);
            this.curMove.perform(this.getThis(), this.getUserOrThrow());
         }

         if (this.curMove != null) {
            this.curMove.onCancel(this.getThis());
         }
      }

      this.setCurrentMove(null);
      this.setMoveStun(0);
      this.setState(this.getIdleState());
      this.setReset(true);
   }

   public boolean defaultToNear() {
      return !this.isRemote();
   }

   public boolean isNoGravity() {
      return this.isFree() && !this.isRemote() ? true : super.isNoGravity();
   }

   public boolean isInvertedHealAndHarm() {
      return this.user != null ? this.user.isInvertedHealAndHarm() : super.isInvertedHealAndHarm();
   }

   public void tick() {
      if (this.user == null && this.getVehicle() instanceof LivingEntity vehicle) {
         this.user = vehicle;
      }

      super.tick();
      if (!this.isDeadOrDying()) {
         boolean client = this.level().isClientSide;
         if (this.tickCount == 1 && !client) {
            this.playSummonSound();
            if (this.getUser() instanceof Player player) {
               player.awardStat((ResourceLocation)JStatRegistry.STAND_SUMMONED.get());
            }
         }

         this.prevAlpha = this.getAlphaOverride();
         int moveStun = this.getMoveStun();
         if (moveStun > 0 && (!this.blocking || !this.wantToBlock || moveStun != 1)) {
            this.setMoveStun(--moveStun);
         }

         if (this.playSummonAnim
            && (moveStun > 0 || this.tickCount > this.getStandData().getSummonData().getAnimDuration() || this.getState() == this.getBlockState())) {
            this.playSummonAnim = false;
         }

         boolean isFree = this.isFree();
         boolean isRemote = this.isRemote();
         if (!this.hasUser()) {
            if (!client && !isFree && !isRemote) {
               this.discard();
            }
         } else {
            if (isRemote) {
               if (this.isPassenger()) {
                  this.unRide();
               }

               if (Objects.requireNonNull(this.user).isAlive()) {
                  if (this.remoteControllable()) {
                     this.user.setYBodyRot(this.user.getYHeadRot());
                     this.setYHeadRot(this.user.getYHeadRot());
                     this.setRot(this.user.getYRot(), this.user.getXRot());
                  }
               } else {
                  this.discard();
               }
            } else if (!this.isPassenger() && !this.isFree()) {
               this.startRiding(Objects.requireNonNull(this.user), true);
            }

            if (client) {
               JCraft.getClientEntityHandler().standEntityClientTick(this);
            } else {
               ServerPlayer userPlayer = null;
               if (this.user instanceof ServerPlayer serverPlayerEntity) {
                  userPlayer = serverPlayerEntity;
               }

               if (this.isSameState()) {
                  this.setSameState(false);
               }

               if (JUtils.getStand(this.user) != this) {
                  this.discard();
               }

               this.moveMap.tickMoves(this.getThis());
               moveStun = this.getMoveStun();
               if (this.getStandGauge() < 1.0F) {
                  this.user.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.DAZED.get(), 40, 2));
                  this.playSound(SoundEvents.TOTEM_USE, 1.0F, 0.5F);
                  this.blocking = false;
                  this.kill();
               }

               AbstractMove<?, ? super E> move = this.getCurrentMove();
               if (this.defaultToNear() && moveStun <= 0) {
                  if (move == null) {
                     if (this.queuedMove == null) {
                        this.setFree(false);
                     }
                  } else if (move.isCounter()) {
                     ((AbstractCounterAttack)move).whiff(this.getThis(), this.user);
                     moveStun = 1;
                  }
               }

               boolean isRemoteAndControllable = isRemote && this.remoteControllable();
               if (!isFree || isRemoteAndControllable) {
                  this.setYHeadRot(this.user.getYHeadRot());
                  this.setRot(this.user.getYRot(), this.user.getXRot());
               }

               if (isRemoteAndControllable) {
                  this.user.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, 9, true, false));
               }

               if (move != null) {
                  MoveTickQueue.queueTick(this.getThis(), move, this.getMoveStun());
                  MoveInputType curMoveInputType = MoveInputType.fromMoveClass(move.getMoveClass());
                  if (this.canHoldMove(curMoveInputType) && this.getHoldingType() != curMoveInputType) {
                     this.setHoldingType(curMoveInputType);
                  }

                  if (moveStun >= 0 && !this.blocking) {
                     float attackDist = move.getMoveDistance();
                     if (!move.isCharge()) {
                        this.setAttackRotationOffset();
                        this.setDistanceOffset(attackDist);
                     }
                  }
               }

               if (this.wantToBlock && this.canBlock()) {
                  if (this.isFree() && !this.isRemote()) {
                     this.setFree(false);
                  }

                  this.tryBlock();
               }

               if (moveStun <= 0 && !this.blocking) {
                  if (this.queuedMove != null) {
                     this.doQueuedMove(userPlayer);
                  } else if (!this.idleOverride) {
                     if (this.curMove != null) {
                        this.setCurrentMove(null);
                     }

                     this.setStandGauge(Mth.clamp(this.getStandGauge() + 0.5F, 0.0F, this.maxStandGauge));
                     if ((this.getRawState() != 0 || this.isReset()) && !this.getState().mayLinger()) {
                        if (!this.playSummonAnim) {
                           this.setState(this.getIdleState());
                           this.setReset(false);
                        }

                        this.setDistanceOffset(this.getStandData().getIdleDistance());
                        this.setRotationOffset(this.getStandData().getIdleRotation());
                     }
                  } else {
                     this.idleOverride();
                  }
               } else if (this.blocking) {
                  if (this.wantToBlock) {
                     if (this.curMove != null) {
                        this.setCurrentMove(null);
                     }

                     if (moveStun < 1) {
                        this.setMoveStun(1);
                     }

                     this.setDistanceOffset(this.getStandData().getBlockDistance());
                     this.setRotationOffset(90.0F);
                     this.standBlock();
                     this.setStateNoReset(this.getBlockState());
                  } else {
                     this.tryUnblock();
                  }
               }

               this.tsTime--;
               if (this.getCurrentMove() != this.prevMove && this.getCurrentMove() != null) {
                  this.prevMove = this.getCurrentMove();
               }
            }
         }
      }
   }

   public boolean canBlock() {
      return !this.blocking && (this.user == null || !DashData.isDashing(this.user)) && this.canAttack();
   }

   protected void doQueuedMove(@Nullable ServerPlayer userPlayer) {
      if (this.queuedMove == MoveInputType.STAND_SUMMON) {
         this.setCurrentMove(null);
         this.desummon();
      } else {
         if (userPlayer != null && this.canHoldMove(this.queuedMove)) {
            this.setHolding(PlayerInputPacket.getInputStateManager(userPlayer).heldInputs.containsKey(this.queuedMove));
            if (this.isHolding()) {
               this.setHoldingType(this.queuedMove);
            }
         }

         this.initMove(this.queuedMove.getMoveClass());
      }

      this.queuedMove = null;
   }

   public void tryBlock() {
      this.blocking = true;
   }

   private void setAttackRotationOffset() {
      float rotation = this.getCurrentMove() instanceof AttackRotationOffsetOverride override ? override.getAttackRotationOffset(this.getThis()) : 90.0F;
      this.setRotationOffset(rotation);
   }

   protected boolean shouldNotPlaySummonSound() {
      return this.user instanceof ArmorStand || !this.playSummonSound;
   }

   protected void playSummonSound() {
      if (!this.shouldNotPlaySummonSound()) {
         SummonData summonData = this.getStandData().getSummonData();
         SoundEvent summonSound = summonData.getSound();
         if (summonSound != null) {
            this.playBoundSound(summonSound, 1.0F, 1.0F);
         }

         if (summonSound == null || summonData.isPlayGenericSound()) {
            this.playBoundSound((SoundEvent)JSoundRegistry.STAND_SUMMON.get(), 1.0F, 1.0F);
         }
      }
   }

   public void stopRiding() {
      if (this.tickCount != 0 || this.getRemovalReason() != null) {
         if (this.getVehicle() != null) {
            super.stopRiding();
            if (!this.isRemote() && !this.level().isClientSide) {
               if (this.playDesummonSound) {
                  this.playSound((SoundEvent)JSoundRegistry.STAND_DESUMMON.get(), 1.0F, 1.0F);
               }

               this.discard();
            }
         }
      }
   }

   public void readAdditionalSaveData(@NonNull CompoundTag nbt) {
      if (nbt == null) {
         throw new NullPointerException("nbt is marked non-null but is null");
      } else {
         super.readAdditionalSaveData(nbt);
         this.setSkin(nbt.getInt("Skin"));
         if (this.getVehicle() instanceof LivingEntity livingEntity) {
            CommonStandComponent standComp = JComponentPlatformUtils.getStandComponent(livingEntity);
            if (standComp.getType() == this.standType) {
               standComp.setStand(this);
            }
         }
      }
   }

   public void addAdditionalSaveData(@NonNull CompoundTag nbt) {
      if (nbt == null) {
         throw new NullPointerException("nbt is marked non-null but is null");
      } else {
         super.addAdditionalSaveData(nbt);
         nbt.putInt("Skin", this.getSkin());
      }
   }

   public boolean fireImmune() {
      return true;
   }

   public boolean hurt(@NonNull DamageSource source, float amount) {
      if (source == null) {
         throw new NullPointerException("source is marked non-null but is null");
      } else if (this.user != null && source.getEntity() != this.user && !this.user.isInvulnerableTo(source) && !source.is(JTagRegistry.STAND_IMMUNE)) {
         if (!this.blocking || !source.is(DamageTypes.MOB_PROJECTILE) && !source.is(DamageTypes.ARROW)) {
            if (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.EXPLOSION)) {
               amount /= 2.0F;
            }

            return !(this.getStandGauge() <= 0.0F) && !source.is(DamageTypes.FELL_OUT_OF_WORLD) && !source.is(DamageTypes.GENERIC_KILL)
               ? this.user.hurt(source, amount)
               : super.hurt(source, amount);
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   @Nullable
   public <T extends AbstractMove<T, ?>> T getMove(@NonNull Class<? extends T> clazz) {
      if (clazz == null) {
         throw new NullPointerException("clazz is marked non-null but is null");
      } else {
         for (AbstractMove<?, ? super E> move : this.getMoveMap().asMovesList()) {
            if (clazz.isAssignableFrom(move.getClass())) {
               return (T)clazz.cast(move);
            }
         }

         return null;
      }
   }

   public boolean removeWhenFarAway(double distanceToClosestPlayerSquared) {
      return false;
   }

   @Override
   public boolean isHolding() {
      return this.holding;
   }

   @Override
   public void setHolding(boolean holding) {
      this.holding = holding;
   }

   @Override
   public MoveInputType getHoldingType() {
      return this.holdingType;
   }

   @Override
   public void setHoldingType(MoveInputType holdingType) {
      this.holdingType = holdingType;
   }

   @Override
   public void setPerformedThisTick(boolean b) {
      this.performedThisTick = b;
   }

   @Override
   public boolean performedThisTick() {
      return this.performedThisTick;
   }

   @NonNull
   public abstract E getThis();

   @Nullable
   public BoundSoundPlayer.EntitySoundHandle playBoundSound(SoundEvent sound, float volume, float pitch) {
      return this.isSilent() ? null : BoundSoundPlayer.playSoundFrom(this, sound, this.getSoundSource(), volume, pitch);
   }

   void randomlyDesireStandOff(
      int aiLevel,
      float baseChance,
      float subtraction,
      int maxAILevel,
      AttackerBrainInfo info,
      CombatEntityContext attackerCtx,
      AbstractMove<?, ?> selectedAttack
   ) {
      if (info.getDesiredStandOffTime() > 0) {
         if (this.random.nextBoolean()) {
            this.queueMove(null);
         }
      } else {
         float chanceToDesireStandOff = baseChance;
         if (aiLevel < maxAILevel) {
            chanceToDesireStandOff = baseChance - (float)(maxAILevel - aiLevel) * subtraction;
         }

         if (attackerCtx.spec() != null && (selectedAttack == null || this.random.nextFloat() <= chanceToDesireStandOff)) {
            int attackDuration = selectedAttack == null ? 0 : selectedAttack.getDuration();
            int maxStandOffDuration = aiLevel < 15 ? 20 : 10;
            if (this.random.nextFloat() <= 0.1F) {
               maxStandOffDuration *= 4;
            }

            info.setDesiredStandOffTime(attackDuration + this.random.nextInt(maxStandOffDuration));
         }
      }
   }

   @Override
   public void executePlan(int aiLevel, AttackerBrainInfo info, CombatInstantContext combatCtx) {
      CombatEntityContext attackerCtx = combatCtx.getAttackerCtx();
      CombatEntityContext targetCtx = combatCtx.getTargetCtx();
      Mob mob = (Mob)attackerCtx.entity();
      PathfinderMob pathfinder = mob instanceof PathfinderMob pathfinderMob ? pathfinderMob : null;
      LivingEntity target = targetCtx.entity();
      LookControl lookControl = mob.getLookControl();
      JumpControl jumpControl = mob.getJumpControl();
      boolean wantToBlock = this.doAutoBlocking(mob, info.getAiLevel(), info.getReactionTime(), targetCtx, combatCtx.getDistanceBetween());
      AttackerBrainInfo.State state = info.getState();
      switch (state) {
         case IDLE:
            break;
         case APPROACH:
            PathNavigation navigation = mob.getNavigation();
            if (!target.isAlive()) {
               navigation.stop();
            } else {
               navigation.moveTo(target, 1.0);
               lookControl.setLookAt(target);
               if (aiLevel >= 3 && this.random.nextFloat() > 0.2F) {
                  DashData.tryDash(this.random.nextBoolean() ? -1 : 1, this.random.nextBoolean() ? -1 : 1, (LivingEntity)(this.isRemote() ? this : this.user));
                  if (this.random.nextBoolean()) {
                     jumpControl.jump();
                  }
               }
            }
            break;
         case PRESSURE:
         case COMBOING:
            PathNavigation navigationx = mob.getNavigation();
            if (!target.isAlive()) {
               navigationx.stop();
            } else {
               Path path = navigationx.createPath(target, 2);
               if (path != null) {
                  navigationx.moveTo(path, 1.0);
               }

               lookControl.setLookAt(target);
               if ((!this.isFree() || this.isRemote()) && !info.desiresNoAttack()) {
                  AbstractMove<?, ? super E> selectedAttack = this.doMoveSelection(
                     info,
                     mob,
                     target,
                     mob.getJumpControl(),
                     targetCtx.stand(),
                     targetCtx.standAttack() != null ? targetCtx.standAttack() : targetCtx.specAttack(),
                     combatCtx.getDistanceBetween(),
                     targetCtx.moveStun(),
                     targetCtx.stun() != null ? targetCtx.stun().getDuration() : 0
                  );
                  this.randomlyDesireStandOff(aiLevel, 0.2F, 0.009F, 15, info, attackerCtx, selectedAttack);
                  if (aiLevel >= 3 && this.random.nextFloat() > 0.1F) {
                     DashData.tryDash(1, this.random.nextBoolean() ? -1 : 1, (LivingEntity)(this.isRemote() ? this : this.user));
                  }
               }
            }
            break;
         case DISENGAGE:
         case KEEPAWAY:
            if (pathfinder != null) {
               if (info.getAwayPos() == null || pathfinder.distanceToSqr(info.getAwayPos()) < 3.0) {
                  info.setAwayPos(DefaultRandomPos.getPosAway(pathfinder, state == AttackerBrainInfo.State.DISENGAGE ? 16 : 8, 7, target.position()));
               }

               Vec3 away = info.getAwayPos();
               if (away != null) {
                  mob.getNavigation().moveTo(away.x, away.y, away.z, 1.0);
               }

               lookControl.setLookAt(target);
               if ((!this.isFree() || this.isRemote()) && !info.desiresNoAttack()) {
                  AbstractMove<?, ? super E> selectedAttack = this.doMoveSelection(
                     info,
                     mob,
                     target,
                     mob.getJumpControl(),
                     targetCtx.stand(),
                     targetCtx.standAttack() != null ? targetCtx.standAttack() : targetCtx.specAttack(),
                     combatCtx.getDistanceBetween(),
                     targetCtx.moveStun(),
                     targetCtx.stun() != null ? targetCtx.stun().getDuration() : 0
                  );
                  this.randomlyDesireStandOff(aiLevel, 0.05F, 0.003F, 15, info, attackerCtx, selectedAttack);
                  if (aiLevel >= 3 && this.random.nextFloat() > 0.1F) {
                     DashData.tryDash(1, this.random.nextBoolean() ? -1 : 1, (LivingEntity)(this.isRemote() ? this : this.user));
                  }
               }
            }
            break;
         case DEFENSE:
            lookControl.setLookAt(target);
            if (aiLevel > 3) {
               float chanceToPushblock = 0.03F;
               if (aiLevel >= 10) {
                  chanceToPushblock += 0.01F * (float)aiLevel / 10.0F;
               }

               float chanceToStrikeBack = 0.1F;
               if (this.blocking) {
                  if (this.getMoveStun() > 1) {
                     if (this.random.nextFloat() <= chanceToPushblock) {
                        JCraft.tryPushBlock((ServerLevel)this.level(), this.user, this);
                     }
                  } else if (this.random.nextFloat() <= chanceToStrikeBack && targetCtx.noWindupsPassed()) {
                     wantToBlock = false;
                     this.tryUnblock();
                     if ((!this.isFree() || this.isRemote()) && !info.desiresNoAttack()) {
                        this.doMoveSelection(
                           info,
                           mob,
                           target,
                           mob.getJumpControl(),
                           targetCtx.stand(),
                           targetCtx.standAttack() != null ? targetCtx.standAttack() : targetCtx.specAttack(),
                           combatCtx.getDistanceBetween(),
                           targetCtx.moveStun(),
                           targetCtx.stun() != null ? targetCtx.stun().getDuration() : 0
                        );
                     }
                  } else if (aiLevel >= 15 && this.getStandGauge() < this.getMaxStandGauge() / 3.0F) {
                     info.setDesiredStandOffTime(1 + this.random.nextInt(5));
                  }
               }
            }
            break;
         case COMBOED:
            wantToBlock = true;
            this.decideComboBreak(aiLevel, combatCtx);
            break;
         default:
            throw new IllegalStateException("Unexpected value: " + info.getState());
      }

      this.wantToBlock = wantToBlock;
      if (wantToBlock) {
         if (!this.blocking && this.canAttack() && !DashData.isDashing(mob)) {
            this.tryBlock();
         }
      } else {
         this.tryUnblock();
      }
   }

   @Nullable
   public Mob standUserPassiveAI() {
      Mob user = (Mob)this.getUser();
      if (user == null) {
         JCraft.LOGGER.error("standUserPassiveAI() called with no Stand user for {}", this);
      } else {
         this.wantToBlock = user.fallDistance >= 3.0F;
         if (user.getNavigation().isInProgress() && this.random.nextFloat() < 0.01F) {
            DashData.tryDash(1, 0, user);
         }
      }

      return user;
   }

   protected boolean doAutoBlocking(Mob mob, int aiLevel, int reactionTime, CombatEntityContext enemyCtx, double distance) {
      if (this.tsTime > 0) {
         return false;
      } else {
         boolean wantToBlock = this.wantToBlock;
         wantToBlock = this.doCombatBlocking(mob, reactionTime, enemyCtx, distance, wantToBlock);
         return this.doEnvironmentalBlocking(mob, aiLevel, wantToBlock);
      }
   }

   protected boolean doEnvironmentalBlocking(Mob mob, int aiLevel, boolean wantToBlock) {
      if (mob.fallDistance > 3.0F) {
         return true;
      } else if (aiLevel <= 3) {
         return wantToBlock;
      } else {
         if (aiLevel > 10 || this.tickCount % 2 == 0) {
            List<Projectile> nearbyProjectiles = this.level().getEntitiesOfClass(Projectile.class, mob.getBoundingBox().inflate(3.0), EntitySelector.ENTITY_STILL_ALIVE);
            Vec3 pos = this.position();
            boolean anyInAir = false;

            for (Projectile projectile : nearbyProjectiles) {
               if (projectile.getOwner() != mob) {
                  if (projectile instanceof AbstractArrow) {
                     AbstractArrow abstractArrow = (AbstractArrow)projectile;
                     if (abstractArrow.inGround) {
                        continue;
                     }
                  }

                  if (projectile.distanceToSqr(pos) < new Vec3(projectile.xo, projectile.yo, projectile.zo).distanceToSqr(pos)) {
                     anyInAir = true;
                     break;
                  }
               }
            }

            if (anyInAir) {
               wantToBlock = true;
            }
         }

         return wantToBlock;
      }
   }

   public void playSummonAnimation() {
      SUMMON_ANIMATION.sendForEntity(this);
   }

   private StandEntity.DesiredBlocking doAttackBlocking(
      Mob mob, int reactionTime, CombatEntityContext enemyCtx, double distance, @Nullable AbstractMove<?, ?> move
   ) {
      if (move == null) {
         return StandEntity.DesiredBlocking.PASS;
      } else {
         if (move instanceof AbstractSimpleAttack<?, ?> simpleEnemyAttack) {
            if (enemyCtx.moveStun() <= move.getDuration() - reactionTime) {
               return StandEntity.DesiredBlocking.PASS;
            }

            if (simpleEnemyAttack.getBlockableType().isNonBlockableEffects()) {
               return StandEntity.DesiredBlocking.FORCE_DONT_BLOCK;
            }

            if ((double)move.getMoveDistance() * 1.5 + (double)simpleEnemyAttack.getHitboxSize() * 0.66 >= distance
               && simpleEnemyAttack.getDamage() * 2.0F < this.getStandGauge()
               && !simpleEnemyAttack.getBlockableType().isNonBlockable()) {
               if (enemyCtx.moveStun() >= move.getWindupPoint() + 5 && !(mob.getRandom().nextFloat() > 0.9F)) {
                  return StandEntity.DesiredBlocking.DONT_BLOCK;
               }

               return StandEntity.DesiredBlocking.BLOCK;
            }
         }

         if (move.isRanged()) {
            return enemyCtx.moveStun() >= move.getWindupPoint() + 5 && !(mob.getRandom().nextFloat() > 0.9F)
               ? StandEntity.DesiredBlocking.DONT_BLOCK
               : StandEntity.DesiredBlocking.BLOCK;
         } else {
            return StandEntity.DesiredBlocking.PASS;
         }
      }
   }

   protected boolean doCombatBlocking(Mob mob, int reactionTime, CombatEntityContext enemyCtx, double distance, boolean wantToBlock) {
      StandEntity<?, ?> enemyStand = enemyCtx.stand();
      JSpec<?, ?> enemySpec = enemyCtx.spec();
      AbstractMove<?, ?> enemyStandAttack = enemyCtx.standAttack();
      AbstractMove<?, ?> enemySpecAttack = enemyCtx.specAttack();
      if (enemyCtx.moveStun() > 0) {
         StandEntity.DesiredBlocking desiredBlocking = this.doAttackBlocking(mob, reactionTime, enemyCtx, distance, enemyStandAttack);
         if (desiredBlocking.modify) {
            wantToBlock = desiredBlocking.newValue;
         }

         if (desiredBlocking.force) {
            return desiredBlocking.newValue;
         }

         desiredBlocking = this.doAttackBlocking(mob, reactionTime, enemyCtx, distance, enemySpecAttack);
         if (desiredBlocking.modify) {
            wantToBlock = desiredBlocking.newValue;
         }

         if (desiredBlocking.force) {
            return desiredBlocking.newValue;
         }
      } else {
         wantToBlock = false;
      }

      if (enemyStand == null && enemySpec == null) {
         CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(mob);
         if (cooldowns.getCooldown(CooldownType.DASH) > 0) {
            wantToBlock = distance > 2.0 && distance < 5.0;
         } else {
            wantToBlock = false;
         }
      }

      return wantToBlock;
   }

   public void push(@NonNull Entity entity) {
      if (entity == null) {
         throw new NullPointerException("entity is marked non-null but is null");
      }
   }

   public boolean canCollideWith(@NonNull Entity other) {
      if (other == null) {
         throw new NullPointerException("other is marked non-null but is null");
      } else {
         return false;
      }
   }

   public boolean addEffect(@NotNull MobEffectInstance effect, @Nullable Entity source) {
      return !this.level().isClientSide && this.user != null ? this.user.addEffect(effect, source) : false;
   }

   public boolean isInvulnerableTo(DamageSource damageSource) {
      return damageSource.getEntity() == this
         ? true
         : !this.isRemote() && !damageSource.is(DamageTypes.FELL_OUT_OF_WORLD) && !damageSource.is(DamageTypes.GENERIC_KILL);
   }

   public Vector3f getAuraColor() {
      return this.auraColors[this.getSkin()];
   }

   public boolean isSilent() {
      return super.isSilent() || this.user != null && this.user.isSilent();
   }

   @Override
   public boolean reflectsDamage() {
      return false;
   }

   @Override
   public boolean handleDamage(
      Vec3 kbVec,
      int stunTicks,
      int stunLevel,
      boolean overrideStun,
      float damage,
      boolean lift,
      int blockstun,
      DamageSource source,
      Entity attacker,
      CommonHitPropertyComponent.HitAnimation hitAnimation,
      MoveUsage moveUsage,
      boolean canBackstab,
      boolean unblockable,
      boolean cancelAttacks
   ) {
      if (!this.hasUser()) {
         return false;
      } else {
         boolean hit = true;
         if (this.isRemote()) {
            if (this.blocking) {
               boolean backstabbed = false;
               if (attacker != null) {
                  double delta = (double)Math.abs((this.yHeadRot + 90.0F) % 360.0F - (attacker.getYHeadRot() + 90.0F) % 360.0F);
                  if (canBackstab && (360.0 - delta % 360.0 < 45.0 || delta % 360.0 < 45.0) && this.distanceToSqr(attacker.position()) >= 1.5625) {
                     JCraft.createParticle((ServerLevel)attacker.level(), this.getX(), attacker.getEyeY(), this.getZ(), JParticleType.BACK_STAB);
                     this.playSound((SoundEvent)JSoundRegistry.BACKSTAB.get(), 1.0F, 1.0F);
                     this.blocking = false;
                     overrideStun = true;
                     backstabbed = true;
                  }
               }

               if (!backstabbed && !unblockable) {
                  this.setMoveStun(blockstun);
                  this.setStandGauge(this.getStandGauge() - 2.0F * damage);
                  this.playSound((SoundEvent)JSoundRegistry.STAND_BLOCK.get(), 1.0F, 1.0F);
                  hit = false;
                  overrideStun = false;
               } else {
                  this.blocking = false;
               }

               if (!backstabbed) {
                  hit = false;
               }
            } else {
               this.setStandGauge(this.getStandGauge() - damage * 3.0F);
            }
         }

         if (hit) {
            AttackData attackData = new AttackData(
               kbVec,
               stunTicks,
               stunLevel,
               overrideStun,
               damage,
               lift,
               blockstun,
               source,
               attacker,
               hitAnimation,
               moveUsage,
               canBackstab,
               unblockable,
               cancelAttacks
            );
            this.onJCraftDamageReceived(attackData);
            Attacks.damageLogic(this.level(), this.user, attackData);
         }

         return false;
      }
   }

   protected void onJCraftDamageReceived(AttackData attackData) {
   }

   protected abstract S[] getStateValues();

   public S boxState(int rawState) {
      return this.getStateValues()[rawState];
   }

   public S getIdleState() {
      return this.boxState(0);
   }

   public abstract S getBlockState();

   public boolean isIdle() {
      return this.getRawState() == 0;
   }

   public boolean isBlocking() {
      return this.getState() == this.getBlockState();
   }

   public void freshKill(@Nullable LivingEntity entity) {
   }

   @NonNull
   @Override
   public MoveMap<E, S> getMoveMap() {
      return this.moveMap;
   }

   public void setTsTime(int tsTime) {
      this.tsTime = tsTime;
   }

   public float getPrevAlpha() {
      return this.prevAlpha;
   }

   @Nullable
   @Override
   public LivingEntity getUser() {
      return this.user;
   }

   public void setUser(@Nullable LivingEntity user) {
      this.user = user;
   }

   public float getMaxStandGauge() {
      return this.maxStandGauge;
   }

   public MoveInputType getQueuedMove() {
      return this.queuedMove;
   }

   public void setQueuedMove(MoveInputType queuedMove) {
      this.queuedMove = queuedMove;
   }

   @Override
   public MoveUsage getMoveUsage() {
      return this.moveUsage;
   }

   public double getRemoteForwardInput() {
      return this.remoteForwardInput;
   }

   public double getRemoteSideInput() {
      return this.remoteSideInput;
   }

   public void setRemoteJumpInput(boolean remoteJumpInput) {
      this.remoteJumpInput = remoteJumpInput;
   }

   public void setRemoteSneakInput(boolean remoteSneakInput) {
      this.remoteSneakInput = remoteSneakInput;
   }

   public boolean isPlaySummonAnim() {
      return this.playSummonAnim;
   }

   public void setPlaySummonSound(boolean playSummonSound) {
      this.playSummonSound = playSummonSound;
   }

   public void setPlayDesummonSound(boolean playDesummonSound) {
      this.playDesummonSound = playDesummonSound;
   }

   public StandType getStandType() {
      return this.standType;
   }

   public static enum DesiredBlocking {
      PASS(false, false, false),
      BLOCK(true, false, true),
      DONT_BLOCK(true, false, false),
      FORCE_DONT_BLOCK(true, true, false),
      FORCE_BLOCK(true, true, true);

      public final boolean force;
      public final boolean modify;
      public final boolean newValue;

      private DesiredBlocking(boolean modify, boolean force, boolean newValue) {
         this.modify = modify;
         this.force = force;
         this.newValue = newValue;
      }
   }
}
