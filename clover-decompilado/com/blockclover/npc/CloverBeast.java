package com.blockclover.npc;

import com.blockclover.combat.Combat;
import com.blockclover.combat.FighterPhase;
import com.blockclover.combat.HitStun;
import com.blockclover.combat.ai.McBrain;
import com.blockclover.encounter.FightCueOrigin;
import com.blockclover.encounter.FightGroups;
import com.blockclover.registry.CloverSounds;
import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager.ControllerRegistrar;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import com.geckolib.animation.state.AnimationTest;
import com.geckolib.util.GeckoLibUtil;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier.Builder;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public class CloverBeast extends PathfinderMob implements CloverFighter, GeoEntity {
   private static final EntityDataAccessor<String> ACTION = SynchedEntityData.defineId(CloverBeast.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<Long> ACTION_START = SynchedEntityData.defineId(CloverBeast.class, EntityDataSerializers.LONG);
   private static final EntityDataAccessor<String> NPC = SynchedEntityData.defineId(CloverBeast.class, EntityDataSerializers.STRING);
   private static final EntityDataAccessor<Integer> CARRIER = SynchedEntityData.defineId(CloverBeast.class, EntityDataSerializers.INT);
   private static final int BLEND_TICKS = 3;
   private static final double CATCH_UP = 9.0;
   private final CreatureData data;
   private final boolean boar;
   @Nullable
   private final BoarSoundScore boarSounds;
   private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
   @Nullable
   private FighterBrain fighter;
   private boolean transientSpawn;
   @Nullable
   private UUID storyOwner;
   private boolean rootMotion;
   private double groundSpeed;
   private long shownAction = -1L;

   @Override
   public void setStoryOwner(@Nullable UUID owner) {
      this.storyOwner = owner;
   }

   @Nullable
   @Override
   public UUID storyOwner() {
      return this.storyOwner;
   }

   public boolean broadcastToPlayer(ServerPlayer player) {
      return (this.storyOwner == null || this.storyOwner.equals(player.getUUID()) || !FightGroups.isPublic(this) && FightGroups.canTrack(player, this))
         && super.broadcastToPlayer(player);
   }

   protected void doPush(Entity other) {
      if (this.sharesSpace(other)) {
         super.doPush(other);
      }
   }

   public void push(Entity other) {
      if (this.sharesSpace(other)) {
         super.push(other);
      }
   }

   public CloverBeast(EntityType<? extends CloverBeast> type, Level level) {
      super(type, level);
      String kind = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
      this.data = CreatureData.get(kind);
      this.boar = kind.equals("boar");
      this.boarSounds = this.boar && level instanceof ServerLevel
         ? new BoarSoundScore(
            (key, gain, rate) -> this.playBoarAt(this, key, gain, rate),
            this.getUUID().hashCode(),
            this.data.length().get("walk"),
            this.data.length().get("run")
         )
         : null;
   }

   public static Builder attributes() {
      return PathfinderMob.createMobAttributes()
         .add(Attributes.MAX_HEALTH, 20.0)
         .add(Attributes.MOVEMENT_SPEED, 0.3)
         .add(Attributes.ATTACK_DAMAGE, 2.0)
         .add(Attributes.FOLLOW_RANGE, 32.0);
   }

   protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
      super.defineSynchedData(builder);
      builder.define(ACTION, "");
      builder.define(ACTION_START, 0L);
      builder.define(NPC, "");
      builder.define(CARRIER, 0);
   }

   protected void registerGoals() {
      this.goalSelector.addGoal(1, new WaterAvoidingRandomStrollGoal(this, 0.5) {
         {
            Objects.requireNonNull(CloverBeast.this);
         }

         public boolean canUse() {
            return CloverBeast.this.brain() == null && super.canUse();
         }

         public boolean canContinueToUse() {
            return CloverBeast.this.brain() == null && super.canContinueToUse();
         }
      });
   }

   public CreatureData data() {
      return this.data;
   }

   public String npcId() {
      return (String)this.entityData.get(NPC);
   }

   public static Vec3 carryPosition(LivingEntity carrier) {
      return carrier.position().add(new Vec3(0.35, 0.85, 0.0).yRot((float)Math.toRadians(-carrier.yBodyRot)));
   }

   public void carryBy(LivingEntity carrier) {
      this.entityData.set(CARRIER, carrier.getId());
      this.setNoGravity(true);
      this.setNoAi(true);
      this.followCarrier(carrier);
   }

   public int carrierId() {
      return (Integer)this.entityData.get(CARRIER);
   }

   private void followCarrier(LivingEntity carrier) {
      this.noPhysics = true;
      this.setDeltaMovement(Vec3.ZERO);
      this.setPos(carryPosition(carrier));
      this.setYRot(carrier.yBodyRot);
      this.setYBodyRot(carrier.yBodyRot);
      this.setYHeadRot(carrier.yBodyRot);
   }

   public boolean isPickable() {
      return this.carrierId() == 0 && super.isPickable();
   }

   public boolean isPushable() {
      return this.carrierId() == 0 && super.isPushable();
   }

   public void setNpc(String npcId) {
      this.entityData.set(NPC, npcId);
   }

   protected Component getTypeName() {
      return CloverFighter.name(this.npcId(), super.getTypeName());
   }

   public void playAction(String clip) {
      this.playAction(clip, true);
   }

   public void playAction(String clip, boolean rootMotion) {
      if (this.data.length().containsKey(clip)) {
         this.rootMotion = rootMotion;
         this.entityData.set(ACTION_START, this.level().getGameTime());
         this.entityData.set(ACTION, clip);
      }
   }

   public void stopAction() {
      this.entityData.set(ACTION, "");
   }

   public String action() {
      return (String)this.entityData.get(ACTION);
   }

   public int actionTick() {
      return this.action().isEmpty() ? -1 : (int)Math.max(0L, this.level().getGameTime() - (Long)this.entityData.get(ACTION_START));
   }

   public void tick() {
      double fromX = this.getX();
      double fromZ = this.getZ();
      super.tick();
      if (this.carrierId() != 0 && this.level().getEntity(this.carrierId()) instanceof LivingEntity carrier) {
         this.followCarrier(carrier);
         this.groundSpeed = 0.0;
      } else if (this.level().isClientSide()) {
         double moved = Math.hypot(this.getX() - this.xo, this.getZ() - this.zo) * 20.0;
         this.groundSpeed = this.groundSpeed + (moved - this.groundSpeed) * 0.5;
      } else {
         int tick = this.actionTick();
         if (this.boarSounds != null && this.isAlive()) {
            double speed = Math.hypot(this.getX() - fromX, this.getZ() - fromZ) * 20.0;
            this.boarSounds
               .movement(this.tickCount, this.action(), tick, this.onGround() && !this.isPassenger() && !this.isInWater(), HitStun.isStunned(this), speed);
         }

         if (tick >= 0) {
            if (this.rootMotion && this.isAlive()) {
               double forward = this.data.travelled(this.action(), tick - 1, tick) * this.getScale();
               if (forward != 0.0) {
                  this.move(MoverType.SELF, Vec3.directionFromRotation(0.0F, this.getYRot()).scale(forward));
               }
            }

            if (tick >= this.data.ticks(this.action())) {
               this.stopAction();
            } else if (!this.rootMotion
               && tick >= 6
               && Math.hypot(this.getX() - fromX, this.getZ() - fromZ) > 0.06
               && !(this.fighter instanceof McBrain brain && brain.kit().attacking())) {
               this.stopAction();
            }
         }
      }
   }

   public void registerControllers(ControllerRegistrar controllers) {
      controllers.add(new AnimationController("body", 3, this::animate));
   }

   private PlayState animate(AnimationTest<CloverBeast> test) {
      AnimationController<CloverBeast> controller = test.controller();
      String action = this.action();
      if (!action.isEmpty() && this.isAlive()) {
         String resolved = this.phaseActionClip(action);
         long start = (Long)this.entityData.get(ACTION_START);
         if (start != this.shownAction) {
            this.shownAction = start;
            if (test.isCurrentAnimation(RawAnimation.begin().thenPlayAndHold(resolved))) {
               controller.reset();
            }
         }

         controller.setAnimationSpeed(1.0);
         PlayState state = test.setAndContinue(RawAnimation.begin().thenPlayAndHold(resolved));
         double age = (float)(this.level().getGameTime() - start) + test.renderState().getPartialTick();
         if (age > 3.0 && controller.getCurrentTimelineTime() > 0.0) {
            double clip = Math.min(age, (age - 3.0) * 9.0 / 6.0);
            controller.setAnimationTime(clip / 20.0);
         }

         return state;
      } else {
         double speed = this.groundSpeed / this.getScale();
         String gait = this.data.gait(speed);
         controller.setAnimationSpeed(this.data.rate(gait, speed));
         return test.setAndContinue(RawAnimation.begin().thenLoop(this.phaseGaitClip(gait)));
      }
   }

   private String phaseActionClip(String clip) {
      FighterPhase fp = FighterPhase.of(this);
      if (fp == null || fp.index() < 1) {
         return clip;
      } else if (this.data.length().containsKey(clip + "_stoked")) {
         return clip + "_stoked";
      } else {
         return this.data.length().containsKey(clip + "_unwound") ? clip + "_unwound" : clip;
      }
   }

   private String phaseGaitClip(String gait) {
      FighterPhase fp = FighterPhase.of(this);
      if (fp != null && fp.index() >= 1) {
         if ("idle".equals(gait)) {
            if (this.data.length().containsKey("stoked_idle")) {
               return "stoked_idle";
            }

            if (this.data.length().containsKey("unwound_idle")) {
               return "unwound_idle";
            }
         }

         if (this.data.length().containsKey(gait + "_stoked")) {
            return gait + "_stoked";
         } else {
            return this.data.length().containsKey(gait + "_unwound") ? gait + "_unwound" : gait;
         }
      } else {
         return gait;
      }
   }

   public AnimatableInstanceCache getAnimatableInstanceCache() {
      return this.cache;
   }

   @Nullable
   public BoarSoundScore boarSounds() {
      return this.boarSounds;
   }

   private void playBoarAt(LivingEntity source, String key, float gain, float rate) {
      if (!this.isSilent() && this.level() instanceof ServerLevel server) {
         String kit = Combat.kitOf(this);
         boolean matriarch = "boar_matriarch".equals(kit)
            || "hage_rush_matriarch".equals(kit)
            || this.npcId().equals("boar_matriarch")
            || this.npcId().equals("hage_rush_matriarch");
         FightCueOrigin.sound(server, this, source.position(), CloverSounds.boar(key), SoundSource.HOSTILE, gain, rate * (matriarch ? 0.87F : 1.0F));
      }
   }

   public void boarImpact(LivingEntity victim, boolean guarded) {
      if (this.boarSounds != null) {
         this.boarSounds.impact(guarded, (key, gain, rate) -> this.playBoarAt(victim, key, gain, rate));
      }
   }

   protected void playStepSound(BlockPos pos, BlockState state) {
      if (!this.boar) {
         super.playStepSound(pos, state);
      }
   }

   @Nullable
   protected SoundEvent getHurtSound(DamageSource source) {
      return this.boar ? null : super.getHurtSound(source);
   }

   @Nullable
   protected SoundEvent getDeathSound() {
      return this.boar ? null : super.getDeathSound();
   }

   public void die(DamageSource source) {
      super.die(source);
      if (this.dead && this.boarSounds != null) {
         this.boarSounds.death();
      }
   }

   @Nullable
   @Override
   public FighterBrain brain() {
      return this.fighter;
   }

   @Override
   public void setBrain(@Nullable FighterBrain brain) {
      if (this.fighter != null) {
         this.fighter.stop();
      }

      this.fighter = brain;
      this.getNavigation().stop();
   }

   protected void customServerAiStep(ServerLevel level) {
      if (this.fighter != null) {
         this.fighter.tick();
      }
   }

   public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
      return !Combat.storyAllows(source.getEntity(), this)
         ? false
         : !this.isInvulnerableTo(level, source) && (this.fighter == null || this.fighter.onHurt(source, damage)) && super.hurtServer(level, source, damage);
   }

   public boolean transientSpawn() {
      return this.transientSpawn;
   }

   public void setTransientSpawn(boolean transientSpawn) {
      this.transientSpawn = transientSpawn;
   }

   public boolean shouldBeSaved() {
      return !this.transientSpawn && super.shouldBeSaved();
   }

   protected void addAdditionalSaveData(ValueOutput output) {
      super.addAdditionalSaveData(output);
      output.putString("npc", this.npcId());
   }

   protected void readAdditionalSaveData(ValueInput input) {
      super.readAdditionalSaveData(input);
      this.setNpc(input.getStringOr("npc", ""));
   }

   public boolean removeWhenFarAway(double distanceSquared) {
      return false;
   }

   public boolean canBeLeashed() {
      return false;
   }

   protected boolean shouldDropLoot(ServerLevel level) {
      return false;
   }

   public boolean shouldDropExperience() {
      return false;
   }

   public boolean shouldShowName() {
      return false;
   }
}
