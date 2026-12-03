package net.arna.jcraft.common.entity.stand;

import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.List;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.StateContainer;
import net.arna.jcraft.api.attack.enums.BlockableType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent.HitAnimation;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.actions.EffectAction;
import net.arna.jcraft.common.attack.moves.cream.AbstractSurpriseMove;
import net.arna.jcraft.common.attack.moves.cream.BallChargeAttack;
import net.arna.jcraft.common.attack.moves.cream.BallModeEnterMove;
import net.arna.jcraft.common.attack.moves.cream.BallModeExitMove;
import net.arna.jcraft.common.attack.moves.cream.ConsumeAttack;
import net.arna.jcraft.common.attack.moves.cream.CreamComboAttack;
import net.arna.jcraft.common.attack.moves.cream.DestroyAttack;
import net.arna.jcraft.common.attack.moves.cream.DetachChargeMove;
import net.arna.jcraft.common.attack.moves.cream.SurpriseMove;
import net.arna.jcraft.common.attack.moves.shared.ChargeBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.GrabAttack;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleMultiHitAttack;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.CombatEntry;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class CreamEntity extends StandEntity<CreamEntity, CreamEntity.State> {
   public static final MoveSet DEFAULT_MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.CREAM, CreamEntity::registerDefaultMoves, CreamEntity.class, CreamEntity.State.class
   );
   public static final MoveSet HALF_BALL_MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.CREAM, "half_ball", CreamEntity::registerHalfBallMoves, CreamEntity.class, CreamEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(220.0F)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.cream"))
            .proCount(4)
            .conCount(3)
            .freeSpace(
               Component.literal(
                  "BNBs (i. - in Cream):\n    Light>Assault>Light>Grab\n    i.Light>land+s.OFF>s.ON+Assault>Light>Charge>Grab\n    Chop>Destroy>Surprise\n    Chop>Void"
               )
            )
            .skinName(Component.literal("Menace"))
            .skinName(Component.literal("Eraser"))
            .skinName(Component.literal("White Void"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.CREAM_SUMMON))
      .build();
   public static final SimpleAttack BITE = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                        0, 7, 13, 0.75F, 6.0F, 20, 1.75F, 0.75F, 0.3F
                     )
                     .withAction(EffectAction.inflict(MobEffects.MOVEMENT_SLOWDOWN, 40, 1)))
                  .withAnim(CreamEntity.State.BITE))
               .withHitAnimation(HitAnimation.LOW))
            .withSound(SoundEvents.EVOKER_FANGS_ATTACK))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Bite"), Component.literal("applies Slowness II (2s) on hit"));
   public static final SimpleAttack LIGHT_FOLLOWUP = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                           0, 7, 14, 0.75F, 6.0F, 8, 1.75F, 1.1F, -0.1F
                        )
                        .withAnim(CreamEntity.State.LIGHT_FOLLOWUP))
                     .withImpactSound(JSoundRegistry.IMPACT_3))
                  .withLaunch())
               .withBlockStun(4))
            .withExtraHitBox(0.0, 0.25, 1.0))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Chop"), Component.literal("quick combo finisher"));
   public static final SimpleAttack PUNCH = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)SimpleAttack.lightAttack(
                  6, 14, 0.75F, 5.0F, 20, 0.3F, -0.1F
               )
               .withFollowup(LIGHT_FOLLOWUP))
            .withCrouchingVariant(BITE))
         .withImpactSound(JSoundRegistry.IMPACT_4))
      .withInfo(Component.literal("Backhand"), Component.literal("quick combo starter"));
   public static final SimpleAttack VERTICAL_CHOP = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                        30, 20, 30, 1.0F, 8.0F, 40, 1.5F, 0.8F, 0.0F
                     )
                     .withSound(JSoundRegistry.CREAM_HEAVY))
                  .withImpactSound(JSoundRegistry.IMPACT_3))
               .withHitSpark(JParticleType.HIT_SPARK_3))
            .withHyperArmor())
         .withHitAnimation(HitAnimation.HIGH))
      .withInfo(Component.literal("Vertical Chop"), Component.literal("slow, uninterruptible combo starter"));
   public static final CreamComboAttack COMBO = (CreamComboAttack)((CreamComboAttack)((CreamComboAttack)((CreamComboAttack)new CreamComboAttack(
                  0, 36, 0.75F, 5.0F, 20, 2.0F, 0.2F, 0.0F, IntSet.of(10, 17, 25)
               )
               .withSound(JSoundRegistry.CREAM_COMBO))
            .withImpactSound(JSoundRegistry.IMPACT_3))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Assault"), Component.literal("medium windup, good stun"));
   public static final SimpleAttack GRAB_HIT = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                  0, 13, 20, 1.0F, 6.0F, 5, 2.0F, 1.5F, 0.0F
               )
               .withImpactSound(JSoundRegistry.IMPACT_1))
            .withLaunch())
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Grab (Hit)"), Component.empty());
   public static final GrabAttack GRAB = (GrabAttack)((GrabAttack)new GrabAttack(
            280, 8, 20, 1.0F, 3.0F, 30, 1.5F, 0.0F, 0.0F, GRAB_HIT, StateContainer.of(CreamEntity.State.GRAB_HIT)
         )
         .withSound(JSoundRegistry.CREAM_GRAB))
      .withInfo(Component.literal("Grab"), Component.literal("unblockable, knocks back"));
   public static final SurpriseMove SURPRISE = (SurpriseMove)((SurpriseMove)new SurpriseMove(100, 14, 24, 1.0F).withSound(JSoundRegistry.CREAM_SUMMON))
      .withInfo(
         Component.literal("Surprise"),
         Component.literal(
            "Cream disappears into the ground, then pops out in a nearby looked location.\nIf used while crouching, Cream appears in front of the user.\n"
         )
      );
   public static final ChargeBarrageAttack CHARGE = (ChargeBarrageAttack)((ChargeBarrageAttack)((ChargeBarrageAttack)((ChargeBarrageAttack)((ChargeBarrageAttack)new ChargeBarrageAttack(
                     100, 15, 30, 4.0F, 2.0F, 10, 1.5F, 0.5F, 0.0F, 3, false
                  )
                  .withAction(EffectAction.inflict(JStatusRegistry.KNOCKDOWN, 25, 0, true, false)))
               .withLaunchNoShockwave())
            .withImpactSound(JSoundRegistry.IMPACT_5))
         .withBlockableType(BlockableType.NON_BLOCKABLE))
      .withInfo(Component.literal("Charge"), Component.literal("4 block range, unblockable knockdown"));
   public static final DestroyAttack DESTROY = (DestroyAttack)((DestroyAttack)((DestroyAttack)((DestroyAttack)((DestroyAttack)((DestroyAttack)((DestroyAttack)new DestroyAttack(
                           100, 21, 30, 1.0F, 8.0F, 5, 2.0F, 1.25F, 0.0F, 35
                        )
                        .withCrouchingVariant(CHARGE))
                     .withSound(JSoundRegistry.CREAM_OVERHEAD))
                  .withImpactSound(JSoundRegistry.IMPACT_5))
               .withLaunch())
            .withHyperArmor())
         .withBlockableType(BlockableType.NON_BLOCKABLE))
      .withInfo(Component.literal("Destroy"), Component.literal("slow, uninterruptible, unblockable knockdown"));
   public static final ConsumeAttack CONSUME = (ConsumeAttack)((ConsumeAttack)new ConsumeAttack(640, 35, 40, 1.0F, 2.0F, 0, 2.0F, 0.0F, 0.0F)
         .withSound(JSoundRegistry.CREAM_CONSUME))
      .withInfo(Component.literal("Void"), Component.literal("high windup, 6 seconds"));
   public static final BallModeEnterMove ENTER = (BallModeEnterMove)((BallModeEnterMove)new BallModeEnterMove(40, 10, 15, 0.0F)
         .withSound(JSoundRegistry.CREAM_ENTER))
      .withInfo(
         Component.literal("Enter Cream"), Component.literal("Cream consumes itself and the user halfway, increasing mobility and decreasing defense")
      );
   public static final BallModeExitMove EXIT = (BallModeExitMove)((BallModeExitMove)new BallModeExitMove(40, 5, 15, 0.0F).withSound(JSoundRegistry.CREAM_EXIT))
      .withInfo(Component.literal("Exit Cream"), Component.literal("Cream and its user return from the void"));
   public static final SimpleAttack SWIPE = (SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(0, 7, 14, 0.5F, 5.0F, 20, 2.0F, 0.75F, 0.2F)
            .withImpactSound(JSoundRegistry.IMPACT_3))
         .withHitAnimation(HitAnimation.HIGH))
      .withInfo(Component.literal("Swipe"), Component.literal("quick air-to-ground poke"));
   public static final KnockdownAttack OVERHEAD_SMASH = (KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)new KnockdownAttack(
                        0, 14, 20, 0.5F, 9.0F, 15, 2.0F, 1.25F, 0.3F, 35
                     )
                     .withSound(JSoundRegistry.CREAM_SMASH))
                  .withImpactSound(JSoundRegistry.TW_KICK_HIT))
               .withHitSpark(JParticleType.HIT_SPARK_3))
            .withHyperArmor())
         .withLaunch())
      .withInfo(Component.literal("Overhead Smash"), Component.literal("slow, uninterruptible launcher"));
   public static final SimpleMultiHitAttack BALL_COMBO = (SimpleMultiHitAttack)((SimpleMultiHitAttack)((SimpleMultiHitAttack)((SimpleMultiHitAttack)new SimpleMultiHitAttack(
                  0, 36, 0.5F, 7.0F, 15, 2.0F, 0.1F, 0.3F, IntSet.of(10, 17, 25)
               )
               .withSound(JSoundRegistry.CREAM_COMBO))
            .withImpactSound(JSoundRegistry.IMPACT_3))
         .withHitAnimation(HitAnimation.HIGH))
      .withInfo(Component.literal("Aerial Assault"), Component.literal("less stun than grounded version"));
   public static final BallChargeAttack BALL_CHARGE = (BallChargeAttack)((BallChargeAttack)new BallChargeAttack(200, 13, 28, 1.0F, false)
         .withSound(JSoundRegistry.CREAM_BALLDASH))
      .withInfo(Component.literal("Void Charge"), Component.literal("Cream quickly transforms into a black hole and charges in the pointed direction"));
   public static final DetachChargeMove DETACH_CHARGE = (DetachChargeMove)((DetachChargeMove)new DetachChargeMove(200, 13, 28, 1.0F)
         .withSound(JSoundRegistry.CREAM_BALLDASH))
      .withInfo(
         Component.literal("Detaching Void Charge"),
         Component.literal(
            "Cream quickly transforms into a black hole and charges in the pointed direction.\nThe user exits cream upon performing this move."
         )
      );
   public static final BallChargeAttack BALL_DESTROY = (BallChargeAttack)((BallChargeAttack)new BallChargeAttack(200, 13, 28, 1.0F, true)
         .withSound(JSoundRegistry.CREAM_BALLDASH))
      .withInfo(Component.literal("Destroy"), Component.literal("Cream quickly transforms into a black hole and charges in a downward curve"));
   public static final TossMove TOSS = (TossMove)new TossMove(0, 1, 1, 0.75F).withAnim(CreamEntity.State.ITEM_TOSS);
   public static final TossChargeMove TOSS_CHARGE = (TossChargeMove)new TossChargeMove(70, 61, 60, 1.0F, 10).withFollowup(TOSS);
   public static final float VOIDING_FLIGHT_SPEED = 0.05F;
   private static final EntityDataAccessor VOID_TIME = SynchedEntityData.defineId(CreamEntity.class, EntityDataSerializers.INT);
   private static final EntityDataAccessor HALF_BALL = SynchedEntityData.defineId(CreamEntity.class, EntityDataSerializers.BOOLEAN);
   private Vec3 chargeDir;
   private boolean charging = false;

   public CreamEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.CREAM.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.5F, 0.1F, 0.3F), new Vector3f(0.5F, 0.6F, 0.8F), new Vector3f(1.0F, 0.5F, 0.7F), new Vector3f(1.0F, 0.5F, 0.5F)
      };
   }

   public Vector3f getAuraColor() {
      return this.getVoidTime() > 0 ? new Vector3f() : super.getAuraColor();
   }

   public void beginHalfBall() {
      this.entityData.set(HALF_BALL, true);
      this.maxStandGauge = 45.0F;
      this.switchMoveSet(HALF_BALL_MOVE_SET.getName());
   }

   public void endHalfBall() {
      this.entityData.set(HALF_BALL, false);
      this.maxStandGauge = 90.0F;
      this.switchMoveSet(DEFAULT_MOVE_SET.getName());
   }

   public StandData getStandData() {
      StandData data = super.getStandData();
      return this.isHalfBall() ? data.withIdleDistance(0.0F).withBlockDistance(0.0F) : data;
   }

   public boolean isHalfBall() {
      return (Boolean)this.entityData.get(HALF_BALL);
   }

   public int getVoidTime() {
      return (Integer)this.entityData.get(VOID_TIME);
   }

   public void setVoidTime(int vTime) {
      this.entityData.set(VOID_TIME, vTime);
      if (vTime == 0) {
         this.setReset(true);
      }
   }

   private static void registerHalfBallMoves(MoveMap moves) {
      moves.register(MoveClass.LIGHT, SWIPE, CreamEntity.State.BALL_LIGHT);
      moves.register(MoveClass.HEAVY, OVERHEAD_SMASH, CreamEntity.State.BALL_HEAVY);
      moves.register(MoveClass.BARRAGE, BALL_COMBO, CreamEntity.State.BALL_COMBO);
      moves.register(MoveClass.SPECIAL1, BALL_CHARGE, CreamEntity.State.BALL_CONSUME);
      moves.register(MoveClass.SPECIAL2, DETACH_CHARGE, CreamEntity.State.BALL_CONSUME);
      moves.register(MoveClass.SPECIAL3, BALL_DESTROY, CreamEntity.State.BALL_CONSUME);
      moves.register(MoveClass.UTILITY, EXIT, CreamEntity.State.EXIT);
      moves.register(MoveClass.ULTIMATE, CONSUME, CreamEntity.State.CONSUME);
   }

   private static void registerDefaultMoves(MoveMap moves) {
      moves.registerImmediate(MoveClass.LIGHT, PUNCH, CreamEntity.State.LIGHT);
      moves.register(MoveClass.HEAVY, VERTICAL_CHOP, CreamEntity.State.HEAVY);
      moves.register(MoveClass.BARRAGE, COMBO, CreamEntity.State.COMBO);
      moves.register(MoveClass.SPECIAL1, GRAB, CreamEntity.State.GRAB);
      moves.register(MoveClass.SPECIAL2, SURPRISE, CreamEntity.State.SURPRISE);
      moves.register(MoveClass.SPECIAL3, DESTROY, CreamEntity.State.DESTROY).withCrouchingVariant(CreamEntity.State.CHARGE);
      moves.register(MoveClass.UTILITY, ENTER, CreamEntity.State.ENTER);
      moves.register(MoveClass.ULTIMATE, CONSUME, CreamEntity.State.CONSUME);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, CreamEntity.State.ITEM_TOSS_CHARGE).withFollowup(CreamEntity.State.ITEM_TOSS);
   }

   public boolean initMove(MoveClass moveClass) {
      return this.tryFollowUp(moveClass, MoveClass.LIGHT) ? true : super.initMove(moveClass);
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.getEntityData().define(VOID_TIME, 0);
      this.getEntityData().define(HALF_BALL, false);
   }

   public boolean canAttack() {
      return this.hasUser() && !(this.getUser() instanceof Player) && this.getVoidTime() > 0 ? false : super.canAttack();
   }

   public boolean shouldOffsetHeight() {
      return this.isHalfBall() ? false : super.shouldOffsetHeight();
   }

   @NonNull
   protected AABB makeBoundingBox() {
      double x = this.getX();
      double y = this.getY();
      double z = this.getZ();
      if (this.isHalfBall()) {
         return new AABB(x - 0.6, y + 0.0, z - 0.6, x + 0.6, y + 1.4, z + 0.6);
      } else {
         return this.getState() == CreamEntity.State.SURPRISE ? new AABB(x - 0.6, y + 0.0, z - 0.6, x + 0.6, y + 0.3, z + 0.6) : super.makeBoundingBox();
      }
   }

   public void desummon() {
      if (this.getVoidTime() > 0) {
         this.setVoidTime(0);
      } else {
         super.desummon();
      }
   }

   public void remove(@NonNull RemovalReason reason) {
      if (reason == null) {
         throw new NullPointerException("reason is marked non-null but is null");
      } else {
         if (this.getUser() instanceof Player player && !player.isCreative() && !player.isSpectator()) {
            Abilities abilities = player.getAbilities();
            abilities.flying = false;
            abilities.mayfly = false;
            if (player instanceof ServerPlayer serverPlayer) {
               serverPlayer.connection.send(new ClientboundPlayerAbilitiesPacket(abilities));
            }
         }

         super.remove(reason);
      }
   }

   public boolean defaultToNear() {
      return this.charging ? false : super.defaultToNear();
   }

   public void tick() {
      super.tick();
      boolean server = !this.level().isClientSide();
      if (this.hasUser()) {
         LivingEntity user = this.getUserOrThrow();
         boolean notCreativeOrSpectator = false;
         Vec3 pos = this.getEyePosition();
         int voidTime = this.getVoidTime();
         boolean voiding = voidTime > 0;
         boolean userIsPlayer;
         if (user instanceof Player playerEntity) {
            notCreativeOrSpectator = !playerEntity.isCreative() && !playerEntity.isSpectator();
            if (!this.charging && !this.isFree()) {
               if (voiding) {
                  playerEntity.getAbilities().flying = true;
               } else if (notCreativeOrSpectator) {
                  playerEntity.getAbilities().flying = false;
               }
            }

            userIsPlayer = true;
         } else {
            userIsPlayer = false;
         }

         if (server && !this.charging) {
            if (this.getCurrentMove() != null) {
               this.setVoidTime(0);
               this.resetAlphaOverride();
               voiding = false;
            }

            this.idleOverride = this.getVoidTime() > 0;
         }

         if (voiding) {
            this.tickVoiding(server, notCreativeOrSpectator, user, userIsPlayer, voidTime, pos);
         } else {
            this.tickNotVoiding(user, pos);
         }
      }
   }

   private void tickNotVoiding(LivingEntity user, Vec3 pos) {
      if (this.isIdle() && this.charging) {
         this.charging = false;
         this.setFree(false);
      }

      if (this.isHalfBall()) {
         this.setAlphaOverride(0.1F);
         user.resetFallDistance();
         user.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 5, 9, true, false));
         if (user instanceof ServerPlayer serverPlayer) {
            if (serverPlayer.isFallFlying()) {
               serverPlayer.stopFallFlying();
            }

            if (this.lastRemoteInputTime - this.tickCount > 4) {
               this.updateRemoteInputs(0, 0, false, false);
            }

            Vec3 finalSpeed = Vec3.ZERO;
            if (!this.blocking && !user.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
               Vec3 gravityVec = new Vec3(GravityChangerAPI.getGravityDirection(this).step());
               Vec3 userVel = JUtils.deltaPos(user);
               Vec3 userPos = user.position();
               Vec3 groundPos = this.level()
                  .clip(new ClipContext(userPos, userPos.add(gravityVec.scale(24.0)), Block.COLLIDER, Fluid.SOURCE_ONLY, user))
                  .getLocation();
               double groundDist = groundPos.distanceTo(pos);
               if (groundDist < 2.0) {
                  groundDist = 2.0;
               }

               Vec3 stabilization = userVel.multiply(gravityVec).scale(10.0 / groundDist);
               if (this.getRemoteJumpInput()) {
                  user.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 10, 2, true, false));
                  if (groundDist < 5.0) {
                     GravityChangerAPI.addWorldVelocity(user, stabilization.subtract(gravityVec.scale(0.25 / groundDist)));
                  }
               }

               Vec3 rotVec = Vec3.directionFromRotation(this.getXRot(), this.getYRot());
               Vec3 moveRotVec = Vec3.ZERO;
               float forward = (float)this.getRemoteForwardInput();
               if (forward != 0.0F) {
                  moveRotVec = moveRotVec.add(rotVec.scale((double)forward));
               }

               float side = (float)this.getRemoteSideInput();
               if (side != 0.0F) {
                  moveRotVec = moveRotVec.add(rotVec.yRot(1.5707964F * side));
               }

               finalSpeed = finalSpeed.add(moveRotVec.normalize().scale(0.034));
               user.push(finalSpeed.x, finalSpeed.y, finalSpeed.z);
               user.hurtMarked = true;
            }
         } else {
            this.resetAlphaOverride();
         }
      }
   }

   private void tickVoiding(boolean server, boolean notCreativeOrSpectator, LivingEntity user, boolean userIsPlayer, int voidTime, Vec3 pos) {
      if (server) {
         if (this.level().getGameRules().getBoolean(JCraft.STAND_GRIEFING)) {
            BlockPos blockPos = this.blockPosition();
            BlockPos from = blockPos.offset(-1, -1, -1);
            BlockPos to = blockPos.offset(1, 2, 1);
            BlockPos.betweenClosed(from, to).forEach(p -> {
               if (AbstractMove.mayBreak(user, p, b -> b.getBlock().getExplosionResistance() <= 100.0F)) {
                  if (!JServerConfig.CREAM_ITEM_ERASE.getValue()) {
                     net.minecraft.world.level.block.Block.dropResources(this.level().getBlockState(p), this.level(), p);
                  }

                  this.level().setBlockAndUpdate(p, net.minecraft.world.level.block.Block.stateById(0));
               }
            });
         }

         if (notCreativeOrSpectator && !this.isFree()) {
            user.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 25, 0, false, false));
         }

         if (this.charging) {
            if (this.isFree()) {
               Vector3f newPos = this.getFreePos();
               Vector3f outDir = this.getCurrentMove() instanceof AbstractSurpriseMove<?> surpriseMove ? surpriseMove.getOutDir() : new Vector3f();
               newPos.add(outDir);
               this.setFreePos(newPos);
               if (this.getMoveStun() == 1) {
                  this.setFree(false);
               }
            } else if (this.chargeDir != null) {
               user.setDeltaMovement(this.chargeDir);
               user.hurtMarked = true;
               if (user instanceof ServerPlayer player) {
                  player.connection.send(new ClientboundSetEntityMotionPacket(user));
               }
            }
         } else {
            this.setStateNoReset(CreamEntity.State.IDLE);
            if (!userIsPlayer) {
               this.handleAIVoid(user, voidTime);
            }
         }

         AABB damageBox = new AABB(pos.add(1.5, 1.5, 1.5), pos.subtract(1.5, 1.5, 1.5));
         List<Entity> toDamage = this.level().getEntitiesOfClass(Entity.class, damageBox, EntitySelector.ENTITY_STILL_ALIVE.and(EntitySelector.NO_CREATIVE_OR_SPECTATOR));
         JUtils.displayHitbox(this.level(), damageBox);
         toDamage.remove(user);
         toDamage.remove(this);
         int stun = 2;
         float damage = 1.5F;
         boolean hurt;
         if (this.charging) {
            hurt = this.getMoveStun() % 2 == 0;
            stun = 4;
            damage = 5.0F;
         } else {
            hurt = this.tickCount % 4 == 0;
            this.setAlphaOverride(0.0F);
         }

         for (Entity ent : toDamage) {
            if (ent instanceof ItemEntity) {
               if (JServerConfig.CREAM_ITEM_ERASE.getValue()) {
                  ent.discard();
               }
            } else if (ent instanceof LivingEntity) {
               LivingEntity livingEntity = (LivingEntity)ent;
               if (hurt) {
                  JCraft.stun(livingEntity, stun, 0, user);
                  JUtils.cancelMoves(livingEntity);
               }

               livingEntity.hurt(this.level().damageSources().fellOutOfWorld(), damage);
            }
         }

         if (--voidTime < 1) {
            this.resetAlphaOverride();
         }

         this.setVoidTime(voidTime);
         this.setDistanceOffset(0.0F);
      } else {
         for (int i = 0; i < 16; i++) {
            this.level()
               .addParticle(
                  ParticleTypes.MYCELIUM,
                  pos.x + (double)((this.random.nextFloat() - 0.5F) * 2.0F),
                  pos.y + (double)((this.random.nextFloat() - 0.5F) * 2.0F),
                  pos.z + (double)((this.random.nextFloat() - 0.5F) * 2.0F),
                  0.0,
                  0.0,
                  0.0
               );
         }
      }
   }

   private void handleAIVoid(LivingEntity user, int voidTime) {
      double y = user.getY();
      Vec3 vel = new Vec3(user.getDeltaMovement().x, 0.0, user.getDeltaMovement().z);
      CombatEntry damageRecord = user.getCombatTracker().getMostSignificantFall();
      Entity targetEntity = null;
      if (damageRecord != null) {
         targetEntity = damageRecord.source().getEntity();
      }

      if (targetEntity == null && user instanceof Mob mob) {
         targetEntity = mob.getTarget();
      }

      if (targetEntity == null) {
         targetEntity = user.getLastHurtByMob();
      }

      Vec3 target = targetEntity != null
         ? targetEntity.position()
         : this.position()
            .add(Math.sin((double)this.tickCount * 0.2) * 2.0, Math.sin((double)this.tickCount * 0.2) / 4.0, Math.cos((double)this.tickCount * 0.2) * 2.0);
      double dY = Mth.clamp(target.y() - y, -1.0, 1.0);
      y += dY;
      vel = vel.add(
            target.subtract(user.position().add(this.random.nextDouble() * 2.0, this.random.nextDouble() * 3.0, this.random.nextDouble() * 3.0))
               .normalize()
         )
         .scale(0.3);
      user.setDeltaMovement(vel);
      user.setPosRaw(user.getX(), y, user.getZ());
      if (voidTime < 10) {
         user.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 5, 1, true, false));
      }
   }

   public static boolean isCreaming(Entity entity) {
      if (entity instanceof LivingEntity le && JUtils.getStand(le) instanceof CreamEntity cream && cream.getVoidTime() > 0 && !cream.isFree()) {
         return true;
      }

      return false;
   }

   @NonNull
   public CreamEntity getThis() {
      return this;
   }

   protected CreamEntity.State[] getStateValues() {
      return CreamEntity.State.values();
   }

   public CreamEntity.State getIdleState() {
      return CreamEntity.State.IDLE;
   }

   public CreamEntity.State getBlockState() {
      return this.isHalfBall() ? CreamEntity.State.BALL_BLOCK : CreamEntity.State.BLOCK;
   }

   public Vec3 getChargeDir() {
      return this.chargeDir;
   }

   public boolean isCharging() {
      return this.charging;
   }

   public void setChargeDir(Vec3 chargeDir) {
      this.chargeDir = chargeDir;
   }

   public void setCharging(boolean charging) {
      this.charging = charging;
   }

   public static enum State implements StandAnimationState<CreamEntity> {
      IDLE(AzCommand.create("base_controller", "animation.cream.idle", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.cream.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.cream.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BALL_LIGHT(Attacks.createAnimationCommand("base_controller", "animation.cream.balllight", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.cream.block", AzPlayBehaviors.LOOP)),
      BALL_BLOCK(Attacks.createAnimationCommand("base_controller", "animation.cream.ballblock", AzPlayBehaviors.LOOP)),
      HEAVY(Attacks.createAnimationCommand("base_controller", "animation.cream.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BALL_HEAVY(Attacks.createAnimationCommand("base_controller", "animation.cream.ballheavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      COMBO(Attacks.createAnimationCommand("base_controller", "animation.cream.combo", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BALL_COMBO(Attacks.createAnimationCommand("base_controller", "animation.cream.ballcombo", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CONSUME(Attacks.createAnimationCommand("base_controller", "animation.cream.consume", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BALL_CONSUME(Attacks.createAnimationCommand("base_controller", "animation.cream.ballconsume", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      SURPRISE(Attacks.createAnimationCommand("base_controller", "animation.cream.surprise", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CHARGE(Attacks.createAnimationCommand("base_controller", "animation.cream.charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB(Attacks.createAnimationCommand("base_controller", "animation.cream.grab", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB_HIT(Attacks.createAnimationCommand("base_controller", "animation.cream.grab_hit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ENTER(Attacks.createAnimationCommand("base_controller", "animation.cream.enter", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      EXIT(Attacks.createAnimationCommand("base_controller", "animation.cream.exit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      DESTROY(Attacks.createAnimationCommand("base_controller", "animation.cream.destroy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BITE(Attacks.createAnimationCommand("base_controller", "animation.cream.bite", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      VOID_IDLE(AzCommand.create("base_controller", "animation.cream.voididle", AzPlayBehaviors.LOOP)),
      HALF_BALL_IDLE(AzCommand.create("base_controller", "animation.cream.ballidle", AzPlayBehaviors.LOOP)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(CreamEntity attacker) {
         if (this.animator == IDLE.animator) {
            if (attacker.getVoidTime() > 0) {
               VOID_IDLE.animator.sendForEntity(attacker);
               return;
            }

            if (attacker.isHalfBall()) {
               HALF_BALL_IDLE.animator.sendForEntity(attacker);
               return;
            }
         }

         this.animator.sendForEntity(attacker);
      }
   }
}
