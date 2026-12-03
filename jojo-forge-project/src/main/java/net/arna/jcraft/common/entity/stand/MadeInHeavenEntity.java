package net.arna.jcraft.common.entity.stand;

import com.mojang.datafixers.util.Either;
import java.util.Set;
import java.util.UUID;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.actions.EffectAction;
import net.arna.jcraft.common.attack.moves.madeinheaven.CircleAttack;
import net.arna.jcraft.common.attack.moves.madeinheaven.FuryChopAttack;
import net.arna.jcraft.common.attack.moves.madeinheaven.JudgementAttack;
import net.arna.jcraft.common.attack.moves.madeinheaven.SpeedSliceAttack;
import net.arna.jcraft.common.attack.moves.madeinheaven.TimeAccelerationMove;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.network.s2c.TimeAccelStatePacket;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class MadeInHeavenEntity extends StandEntity<MadeInHeavenEntity, MadeInHeavenEntity.State> {
   public static final MoveSet<MadeInHeavenEntity, MadeInHeavenEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.MADE_IN_HEAVEN, MadeInHeavenEntity::registerMoves, MadeInHeavenEntity.class, MadeInHeavenEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(-45.0F)
      .evolution(true)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.mih"))
            .proCount(4)
            .conCount(2)
            .freeSpace(
               Component.literal(
                  "PASSIVE: Acceleration\n    moving forward ramps up to Speed 30 over 7s\n    backstepping cancels the buildup\n    faster movement drains more hunger\n    (backstep drains 2x); autostep is always on\n\nBNBs:\n    -the flashbang\n    (Donut>Light>)Speed Slice>Low Kick>Fury Chop>Light>Barrage>dash>Light~Light\n"
               )
            )
            .skinName(Component.literal("Cruel"))
            .skinName(Component.literal("Daft"))
            .skinName(Component.literal("Nightmare"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.MIH_SUMMON))
      .build();
   public static final SimpleAttack<MadeInHeavenEntity> SPEED_CHOP = ((SimpleAttack<MadeInHeavenEntity>)new SimpleAttack<>(15, 6, 11, 0.75F, 3.0F, 8, 1.5F, 0.5F, -0.1F)
         .withAnim(MadeInHeavenEntity.State.SPEED_CHOP))
      .withAction(EffectAction.inflict(JStatusRegistry.BLEEDING, 80, 1, true, false, true))
      .withImpactSound(SoundEvents.TRIDENT_HIT)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.HIGH)
      .withBlockStun(3)
      .withInfo(Component.literal("Speed Chop"), Component.literal("tiny stun, procs bleed"));
   public static final SimpleAttack<MadeInHeavenEntity> LIGHT_FOLLOWUP = (SimpleAttack<MadeInHeavenEntity>)((SimpleAttack<MadeInHeavenEntity>)((SimpleAttack<MadeInHeavenEntity>)((SimpleAttack<MadeInHeavenEntity>)((SimpleAttack<MadeInHeavenEntity>)((SimpleAttack<MadeInHeavenEntity>)new SimpleAttack<>(
                        0, 6, 12, 0.75F, 5.0F, 8, 1.5F, 1.0F, -0.1F
                     )
                     .withAnim(MadeInHeavenEntity.State.LIGHT_FOLLOWUP))
                  .withImpactSound(JSoundRegistry.IMPACT_1))
               .withLaunch())
            .withBlockStun(4))
         .withExtraHitBox(0.0, 0.25, 1.0))
      .withInfo(Component.literal("Kick"), Component.literal("quick combo finisher"));
   public static final SimpleAttack<MadeInHeavenEntity> SLICE = ((SimpleAttack<MadeInHeavenEntity>)new SimpleAttack<>(11, 5, 8, 0.75F, 4.0F, 10, 1.5F, 0.15F, -0.1F)
         .noLoopPrevention())
      .withFollowup(LIGHT_FOLLOWUP)
      .withCrouchingVariant(SPEED_CHOP)
      .withImpactSound(SoundEvents.TRIDENT_HIT)
      .withInfo(Component.literal("Slice"), Component.literal("quick combo starter"));
   public static final SimpleAttack<MadeInHeavenEntity> BARRAGE_FINISHER = (SimpleAttack<MadeInHeavenEntity>)((SimpleAttack<MadeInHeavenEntity>)((SimpleAttack<MadeInHeavenEntity>)new SimpleAttack<>(
               0, 6, 9, 0.85F, 1.0F, 10, 1.5F, 1.1F, 0.0F
            )
            .withHitSpark(JParticleType.HIT_SPARK_2))
         .withLaunch())
      .withInfo(Component.literal("Barrage (Final Hit)"), Component.empty());
   public static final MainBarrageAttack<MadeInHeavenEntity> BARRAGE = new MainBarrageAttack<MadeInHeavenEntity>(
         200, 0, 32, 0.85F, 1.0F, 10, 2.0F, 0.1F, 0.0F, 2, Blocks.OAK_PLANKS.defaultDestroyTime()
      )
      .withFinisher(23, BARRAGE_FINISHER)
      .withSound(JSoundRegistry.MIH_BARRAGE)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withInfo(Component.literal("Barrage"), Component.literal("short, knocks back"));
   public static final SpeedSliceAttack SPEED_SLICE = new SpeedSliceAttack(300, 10, 11, 1.25F, 6.0F, 1.5F, 1.0F)
      .withSound(JSoundRegistry.MIH_SPEEDSLICE)
      .withInfo(Component.literal("Speed Slice"), Component.literal("short windup, harming teleport with hitstun and light knockback"));
   public static final KnockdownAttack<MadeInHeavenEntity> LEG_CRUSHER = (KnockdownAttack<MadeInHeavenEntity>)((KnockdownAttack<MadeInHeavenEntity>)((KnockdownAttack<MadeInHeavenEntity>)((KnockdownAttack<MadeInHeavenEntity>)((KnockdownAttack<MadeInHeavenEntity>)((KnockdownAttack<MadeInHeavenEntity>)new KnockdownAttack<>(
                        19, 9, 19, 0.85F, 7.0F, 22, 1.5F, 0.35F, 0.2F, 45
                     )
                     .withSound(JSoundRegistry.MIH_LEGCRUSHER))
                  .withImpactSound(JSoundRegistry.TW_KICK_HIT))
               .withExtraHitBox(0.0, -0.5, 1.0))
            .withHitAnimation(CommonHitPropertyComponent.HitAnimation.LOW))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Leg Crusher"), Component.literal("knocks down (2s)"));
   public static final SimpleAttack<MadeInHeavenEntity> LOW_KICK = new SimpleAttack<MadeInHeavenEntity>(17, 8, 17, 0.85F, 6.0F, 26, 1.5F, 0.25F, 0.2F)
      .withCrouchingVariant(LEG_CRUSHER)
      .withSound(JSoundRegistry.MIH_LEGCRUSHER)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withExtraHitBox(0.0, -0.5, 1.0)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.LOW)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withInfo(Component.literal("Low Kick"), Component.literal("combo starter/extender, mih hoofs the enemies legs in a quick, stunning attack"));
   public static final FuryChopAttack<MadeInHeavenEntity> FURY_CHOP = (FuryChopAttack<MadeInHeavenEntity>)((FuryChopAttack<MadeInHeavenEntity>)((FuryChopAttack<MadeInHeavenEntity>)((FuryChopAttack<MadeInHeavenEntity>)((FuryChopAttack<MadeInHeavenEntity>)new FuryChopAttack<>(
                     24, 15, 24, 0.85F, 7.0F, 20, 1.6F, 0.25F, 0.2F
                  )
                  .withSound(JSoundRegistry.MIH_FURYCHOP))
               .withImpactSound(JSoundRegistry.IMPACT_2))
            .withHitAnimation(CommonHitPropertyComponent.HitAnimation.HIGH))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(
         Component.literal("Fury Chop"),
         Component.literal("combo extender, on hit gives haste(8s) to user and mining fatigue(8s) to victim, on whiff the fatigue goes to user")
      );
   public static final SimpleAttack<MadeInHeavenEntity> DONUT = (SimpleAttack<MadeInHeavenEntity>)((SimpleAttack<MadeInHeavenEntity>)((SimpleAttack<MadeInHeavenEntity>)((SimpleAttack<MadeInHeavenEntity>)((SimpleAttack<MadeInHeavenEntity>)((SimpleAttack<MadeInHeavenEntity>)((SimpleAttack<MadeInHeavenEntity>)new SimpleAttack<>(
                           200, 26, 32, 0.75F, 8.5F, 40, 2.0F, -0.2F, 0.2F
                        )
                        .withSound(JSoundRegistry.STAND_DESUMMON))
                     .withImpactSound(JSoundRegistry.IMPACT_7))
                  .withHyperArmor())
               .withBlockStun(4))
            .withHitSpark(JParticleType.HIT_SPARK_3))
         .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH))
      .withInfo(Component.literal("Roundabout Donut"), Component.literal("feigns stand desummon, uninterruptible combo starter"));
   public static final TimeAccelerationMove TIME_ACCELERATION = new TimeAccelerationMove(
         1400, 20, 40, 1.0F, Either.right(JServerConfig.MIH_TIME_ACCELERATION_DURATION)
      )
      .withSound(JSoundRegistry.MIH_TACCEL)
      .withInfo(
         Component.literal("Time Acceleration"),
         Component.literal(
            "allows charging the speedometer for 30s\nit is charged by landing hits\nthe speedometer impacts the level of speed and haste granted by Time Acceleration\nif the speedometer is full and the charging period finishes, enemies become standless for 15s"
         )
      );
   public static final CircleAttack CIRCLE = new CircleAttack(300, 13, 14, 1.25F)
      .withSound(JSoundRegistry.MIH_CIRCLE)
      .withInfo(Component.literal("Heaven's Judgement"), Component.literal("rapidly circles a looked-at target within 4m at a radius of 7m"));
   public static final JudgementAttack JUDGEMENT = new JudgementAttack(300, 20, 60, 1.25F, 2)
      .withCrouchingVariant(CIRCLE)
      .withSound(JSoundRegistry.MIH_JUDGEMENT)
      .withInfo(
         Component.literal("Divine Severance"),
         Component.literal("Made in Heaven rapidly speed slices an area, then finishes with a large, launching slice")
      );
   public static final TossMove<MadeInHeavenEntity> TOSS = (TossMove<MadeInHeavenEntity>)new TossMove<>(0, 1, 1, 0.75F, 0.5F, 2.0F)
      .withAnim(MadeInHeavenEntity.State.ITEM_TOSS);
   public static final TossChargeMove<MadeInHeavenEntity> TOSS_CHARGE = new TossChargeMove<MadeInHeavenEntity>(30, 21, 20, 1.0F, 0).withFollowup(TOSS);
   private static final EntityDataAccessor<Integer> ACCEL_TIME = SynchedEntityData.defineId(MadeInHeavenEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> SPEEDOMETER = SynchedEntityData.defineId(MadeInHeavenEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Boolean> AFTER_IMAGE = SynchedEntityData.defineId(MadeInHeavenEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Integer> CIRCLING_TARGET = SynchedEntityData.defineId(MadeInHeavenEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor<Integer> SPEED_RAMP = SynchedEntityData.defineId(MadeInHeavenEntity.class, EntityDataSerializers.INT);
   public static final int MAXIMUM_SPEEDOMETER = 30;
   public static final int EXHAUSTION_DURATION = 120;
   private static final int RAMP_TICKS = 140;
   private static final double MAX_SPEED_BONUS = 6.0;
   private static final UUID RAMP_SPEED_UUID = UUID.fromString("7a3b2c1d-0e9f-4a8b-9c7d-1e2f3a4b5c6d");
   private static final float AUTOSTEP_HEIGHT = 1.0F;
   private static final float DEFAULT_STEP_HEIGHT = 0.6F;
   private static final float SPRINT_EXHAUSTION = 0.1F;
   private static final double MOVE_EPSILON = 0.003;
   private static final double DIRECTION_THRESHOLD = 0.3;
   private static final int RAMP_GRACE_TICKS = 3;
   private int speedometer = 0;
   private int speedRamp = 0;
   private int rampIdleTicks = 0;
   private int lastAppliedRamp = 0;
   private double lastUserX = 0.0 / 0.0;
   private double lastUserZ = 0.0 / 0.0;

   public MadeInHeavenEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.MADE_IN_HEAVEN.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.9F, 0.8F, 0.8F), new Vector3f(1.0F, 0.0F, 0.0F), new Vector3f(0.0F, 0.0F, 0.0F), new Vector3f(0.5F, 0.0F, 1.0F)
      };
   }

   private static void registerMoves(MoveMap<MadeInHeavenEntity, MadeInHeavenEntity.State> moves) {
      moves.registerImmediate(MoveClass.LIGHT, SLICE, MadeInHeavenEntity.State.SLICE);
      moves.register(MoveClass.HEAVY, DONUT, MadeInHeavenEntity.State.DONUT);
      moves.register(MoveClass.BARRAGE, BARRAGE, MadeInHeavenEntity.State.BARRAGE);
      moves.register(MoveClass.SPECIAL1, LOW_KICK, MadeInHeavenEntity.State.LOW_KICK).withCrouchingVariant(MadeInHeavenEntity.State.LEG_CRUSHER);
      moves.register(MoveClass.SPECIAL2, FURY_CHOP, MadeInHeavenEntity.State.FURY_CHOP);
      moves.register(MoveClass.SPECIAL3, JUDGEMENT, MadeInHeavenEntity.State.JUDGEMENT).withCrouchingVariant(MadeInHeavenEntity.State.CIRCLE_STARTUP);
      moves.register(MoveClass.ULTIMATE, TIME_ACCELERATION, MadeInHeavenEntity.State.TIME_ACCELERATION);
      moves.register(MoveClass.UTILITY, SPEED_SLICE, MadeInHeavenEntity.State.SPEED_SLICE);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, MadeInHeavenEntity.State.ITEM_TOSS_CHARGE).withFollowup(MadeInHeavenEntity.State.ITEM_TOSS);
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      return !this.tryFollowUp(moveClass, MoveClass.LIGHT) ? super.initMove(moveClass) : true;
   }

   @Override
   public void onPerform(AbstractMove<?, ? super MadeInHeavenEntity> move, Set<LivingEntity> targets) {
      this.tryIncrementSpeedometer(targets);
   }

   public int getAccelTime() {
      return (Integer)this.entityData.get(ACCEL_TIME);
   }

   public void setAccelTime(int aTime) {
      this.entityData.set(ACCEL_TIME, aTime);
   }

   public int getSpeedometer() {
      return (Integer)this.entityData.get(SPEEDOMETER);
   }

   public void incrementSpeedometer() {
      if (this.speedometer < 30) {
         this.speedometer++;
      }
   }

   public void setSpeedometer(int speedometer) {
      this.entityData.set(SPEEDOMETER, this.speedometer = speedometer);
   }

   public float getRampIntensity() {
      return Mth.clamp((float)((Integer)this.entityData.get(SPEED_RAMP)).intValue() / 140.0F, 0.0F, 1.0F);
   }

   public boolean getAfterimage() {
      return (Boolean)this.entityData.get(AFTER_IMAGE);
   }

   public void setAfterimage(boolean a) {
      this.entityData.set(AFTER_IMAGE, a);
   }

   public LivingEntity getCircleTarget() {
      return this.level().getEntity((Integer)this.entityData.get(CIRCLING_TARGET)) instanceof LivingEntity entity ? entity : null;
   }

   public void setCirclingTarget(LivingEntity target) {
      this.entityData.set(CIRCLING_TARGET, target == null ? -1 : target.getId());
   }

   @Override
   protected void defineSynchedData() {
      super.defineSynchedData();
      this.getEntityData().define(ACCEL_TIME, 0);
      this.getEntityData().define(SPEEDOMETER, 0);
      this.getEntityData().define(AFTER_IMAGE, false);
      this.getEntityData().define(CIRCLING_TARGET, -1);
      this.getEntityData().define(SPEED_RAMP, 0);
   }

   public boolean handleMove(AbstractMove<?, ? super MadeInHeavenEntity> move, CooldownType cooldownType, MadeInHeavenEntity.State animState) {
      if (!move.canBeInitiated(this)) {
         return false;
      } else {
         LivingEntity player = this.getUserOrThrow();
         CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(player);
         int cooldown = cooldowns.getCooldown(cooldownType);
         if (cooldown > 0) {
            return false;
         } else {
            int cdDiv = this.getAccelTime() > 0 ? 2 : 1;
            cooldowns.setCooldown(cooldownType, move.getCooldown() / cdDiv);
            this.setMove(move, animState);
            return true;
         }
      }
   }

   private void tryIncrementSpeedometer(Set<LivingEntity> targets) {
      if (this.getAccelTime() > 0 && !targets.isEmpty()) {
         this.incrementSpeedometer();
      }
   }

   @Override
   public void desummon() {
      if (!this.level().isClientSide() && this.getAccelTime() > 0) {
         TimeAccelStatePacket.sendStop(this);
      }

      super.desummon();
   }

   public void remove(RemovalReason reason) {
      this.onStandRemoved();
      super.remove(reason);
   }

   public void onClientRemoval() {
      this.onStandRemoved();
      super.onClientRemoval();
   }

   private void onStandRemoved() {
      if (this.hasUser()) {
         LivingEntity user = this.getUserOrThrow();
         user.setMaxUpStep(0.6F);
         this.clearRampSpeed(user);
      }
   }

   @Override
   public void tick() {
      super.tick();
      if (this.hasUser()) {
         LivingEntity user = this.getUserOrThrow();
         int aTime = this.getAccelTime();
         if (user.isSprinting()) {
            user.setMaxUpStep(1.0F);
            this.setAfterimage(true);
            user.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 2, 10));
            user.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.WATER_WALKING.get(), 2));
         } else {
            user.setMaxUpStep(0.6F);
            if (this.getState() != MadeInHeavenEntity.State.TIME_ACCELERATION) {
               this.setAfterimage(false);
            }
         }

         if (aTime > 0 && !user.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
            int amplifier = this.speedometer / 3;
            user.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20, amplifier, true, false));
            user.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 20, amplifier, true, false));
         }

         if (this.level().isClientSide) {
            Entity clientCircleTarget = this.getCircleTarget();
            if (clientCircleTarget != null) {
               lookAtWithoutReset(user, Anchor.EYES, clientCircleTarget.getEyePosition());
            }

            if (this.getAccelTime() > 1) {
               CircleAttack.createSpeedParticles(this, this);

               for (Entity entity : this.level().getEntitiesOfClass(Entity.class, this.getBoundingBox().inflate(96.0), EntitySelector.NO_CREATIVE_OR_SPECTATOR)) {
                  if (!(entity instanceof LivingEntity)) {
                     if (entity.position().distanceToSqr(new Vec3(entity.xo, entity.yo, entity.zo)) > 0.0) {
                        CircleAttack.createSpeedParticles(this, entity);
                     }

                     entity.tick();
                  }
               }
            }
         } else {
            this.tickSpeedRamp(user);
            this.setSpeedometer(this.speedometer);
         }
      }
   }

   private void tickSpeedRamp(LivingEntity user) {
      double curX = user.getX();
      double curZ = user.getZ();
      boolean firstSample = Double.isNaN(this.lastUserX);
      double dx = firstSample ? 0.0 : curX - this.lastUserX;
      double dz = firstSample ? 0.0 : curZ - this.lastUserZ;
      this.lastUserX = curX;
      this.lastUserZ = curZ;
      if (!user.hasEffect((MobEffect)JStatusRegistry.DAZED.get()) && !isEatingFood(user)) {
         double dist = Math.sqrt(dx * dx + dz * dz);
         boolean forward = false;
         boolean backstep = false;
         if (dist >= 0.003) {
            float yaw = user.getYRot() * 0.017453292F;
            double dot = (dx * (double)(-Mth.sin(yaw)) + dz * (double)Mth.cos(yaw)) / dist;
            if (dot > 0.3 && user.isSprinting()) {
               forward = true;
            } else if (dot < -0.3) {
               backstep = true;
            }
         }

         if (forward) {
            this.speedRamp = Math.min(140, this.speedRamp + 1);
            this.rampIdleTicks = 0;
         } else if (backstep) {
            this.speedRamp = 0;
            this.rampIdleTicks = 0;
         } else if (++this.rampIdleTicks >= 3) {
            this.speedRamp = 0;
         }

         if (user instanceof Player player) {
            if (backstep) {
               player.causeFoodExhaustion((float)dist * 0.1F * 2.0F);
            } else if (forward && this.speedRamp > 0) {
               float frac = (float)this.speedRamp / 140.0F;
               float multiplier = JServerConfig.MIH_SPRINT_HUNGER_MULTIPLIER.getValue();
               player.causeFoodExhaustion((float)dist * 0.1F * multiplier * frac);

               for (int amplifier = 3; amplifier >= 0; amplifier--) {
                  if (this.speedRamp >= 20 * amplifier) {
                     player.addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.EXHAUSTION.get(), 120, amplifier));
                     break;
                  }
               }
            }
         }
      } else {
         this.speedRamp = 0;
      }

      this.applyRampSpeed(user);
      this.entityData.set(SPEED_RAMP, this.speedRamp);
   }

   private void applyRampSpeed(LivingEntity user) {
      if (this.speedRamp != this.lastAppliedRamp) {
         this.lastAppliedRamp = this.speedRamp;
         AttributeInstance speed = user.getAttribute(Attributes.MOVEMENT_SPEED);
         if (speed != null) {
            speed.removeModifier(RAMP_SPEED_UUID);
            if (this.speedRamp > 0) {
               double bonus = 6.0 * ((double)this.speedRamp / 140.0);
               speed.addTransientModifier(new AttributeModifier(RAMP_SPEED_UUID, "MiH acceleration", bonus, Operation.MULTIPLY_TOTAL));
            }
         }
      }
   }

   private static boolean isEatingFood(LivingEntity user) {
      return user.isUsingItem() && user.getUseItem().getUseAnimation() == UseAnim.EAT;
   }

   private void clearRampSpeed(LivingEntity user) {
      AttributeInstance speed = user.getAttribute(Attributes.MOVEMENT_SPEED);
      if (speed != null) {
         speed.removeModifier(RAMP_SPEED_UUID);
      }

      this.speedRamp = 0;
      this.lastAppliedRamp = 0;
   }

   private static void lookAtWithoutReset(LivingEntity entity, Anchor anchorPoint, Vec3 target) {
      entity.yRotO = entity.getYRot();
      entity.yBodyRotO = entity.getVisualRotationYInDegrees();
      entity.yHeadRotO = entity.getYHeadRot();
      entity.xRotO = entity.getXRot();
      Vec3 vec3d = anchorPoint.apply(entity);
      double d = target.x - vec3d.x;
      double e = target.y - vec3d.y;
      double f = target.z - vec3d.z;
      double g = Math.sqrt(d * d + f * f);
      entity.setXRot(Mth.wrapDegrees((float)(-(Mth.atan2(e, g) * 57.2957763671875))));
      entity.setYRot(Mth.wrapDegrees((float)(Mth.atan2(f, d) * 57.2957763671875) - 90.0F));
      entity.setYHeadRot(entity.getYRot());
   }

   @NonNull
   public MadeInHeavenEntity getThis() {
      return this;
   }

   protected MadeInHeavenEntity.State[] getStateValues() {
      return MadeInHeavenEntity.State.values();
   }

   public MadeInHeavenEntity.State getBlockState() {
      return MadeInHeavenEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<MadeInHeavenEntity> {
      IDLE(AzCommand.create("base_controller", "animation.mih.idle", AzPlayBehaviors.LOOP)),
      SLICE(Attacks.createAnimationCommand("base_controller", "animation.mih.slice", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.mih.block", AzPlayBehaviors.LOOP)),
      DONUT(Attacks.createAnimationCommand("base_controller", "animation.mih.donut", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.mih.barrage", AzPlayBehaviors.LOOP)),
      SPEED_SLICE(Attacks.createAnimationCommand("base_controller", "animation.mih.speedslice", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      JUDGEMENT(Attacks.createAnimationCommand("base_controller", "animation.mih.judgement", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LEG_CRUSHER(Attacks.createAnimationCommand("base_controller", "animation.mih.legcrusher", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      FURY_CHOP(Attacks.createAnimationCommand("base_controller", "animation.mih.furychop", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      TIME_ACCELERATION(Attacks.createAnimationCommand("base_controller", "animation.mih.taccel", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CIRCLE_STARTUP(Attacks.createAnimationCommand("base_controller", "animation.mih.circlestartup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      SPEED_CHOP(Attacks.createAnimationCommand("base_controller", "animation.mih.speedchop", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.mih.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LOW_KICK(Attacks.createAnimationCommand("base_controller", "animation.mih.lowkick", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(MadeInHeavenEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
