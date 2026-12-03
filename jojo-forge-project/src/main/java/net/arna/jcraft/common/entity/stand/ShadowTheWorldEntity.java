package net.arna.jcraft.common.entity.stand;

import com.mojang.datafixers.util.Either;
import it.unimi.dsi.fastutil.ints.IntSet;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.moves.shadowtheworld.ImpalingThrustAttack;
import net.arna.jcraft.common.attack.moves.shadowtheworld.STWChargeAttack;
import net.arna.jcraft.common.attack.moves.shadowtheworld.STWCounterAttack;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleHoldableMove;
import net.arna.jcraft.common.attack.moves.shared.SimpleMultiHitAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleUppercutAttack;
import net.arna.jcraft.common.attack.moves.shared.TimeSkipMove;
import net.arna.jcraft.common.attack.moves.shared.TimeStopMove;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.attack.moves.theworld.overheaven.LungeAttack;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class ShadowTheWorldEntity extends AbstractTheWorldEntity<ShadowTheWorldEntity, ShadowTheWorldEntity.State> {
   public static final String DESUMMON_CONTROLLER = "desummon";
   public static final MoveSet<ShadowTheWorldEntity, ShadowTheWorldEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.SHADOW_THE_WORLD, ShadowTheWorldEntity::registerMoves, ShadowTheWorldEntity.class, ShadowTheWorldEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(-45.0F)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.shadow_the_world"))
            .proCount(5)
            .conCount(4)
            .freeSpace(
               Component.literal(
                  "The user is allowed to use spec moves as soon as Shadow The World is performing one.\nDesummons itself upon finishing a move.\n"
               )
            )
            .skinName(Component.literal("Contrast"))
            .skinName(Component.literal("Frost"))
            .skinName(Component.literal("Predator"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.STW_WARBLE))
      .build();
   public static final SimpleUppercutAttack<ShadowTheWorldEntity> UPPERCUT = (SimpleUppercutAttack<ShadowTheWorldEntity>)((SimpleUppercutAttack<ShadowTheWorldEntity>)((SimpleUppercutAttack<ShadowTheWorldEntity>)((SimpleUppercutAttack<ShadowTheWorldEntity>)((SimpleUppercutAttack<ShadowTheWorldEntity>)new SimpleUppercutAttack<>(
                     0, 10, 16, 0.75F, 6.0F, 20, 1.5F, 0.25F, -0.6F, 1.0F
                  )
                  .withAnim(ShadowTheWorldEntity.State.UPPERCUT))
               .withImpactSound(JSoundRegistry.IMPACT_1))
            .withExtraHitBox(0.0, 0.35, 1.25))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Uppercut"), Component.literal("slower combo starter, launches vertically"));
   public static final SimpleAttack<ShadowTheWorldEntity> LIGHT = ((SimpleAttack<ShadowTheWorldEntity>)SimpleAttack.lightAttack(5, 7, 0.75F, 5.0F, 10, 0.1F, -0.1F)
         .withImpactSound(JSoundRegistry.IMPACT_1))
      .withCrouchingVariant(UPPERCUT)
      .withInfo(Component.literal("Punch"), Component.literal("quick combo starter"));
   public static final KnockdownAttack<ShadowTheWorldEntity> GUARD_CANCEL = (KnockdownAttack<ShadowTheWorldEntity>)((KnockdownAttack<ShadowTheWorldEntity>)((KnockdownAttack<ShadowTheWorldEntity>)((KnockdownAttack<ShadowTheWorldEntity>)((KnockdownAttack<ShadowTheWorldEntity>)((KnockdownAttack<ShadowTheWorldEntity>)((KnockdownAttack<ShadowTheWorldEntity>)new KnockdownAttack<>(
                           0, 10, 16, 0.75F, 7.0F, 12, 1.75F, 2.0F, 0.0F, 25
                        )
                        .withAnim(ShadowTheWorldEntity.State.GUARD_CANCEL))
                     .withHyperArmor())
                  .withSound(JSoundRegistry.STW_WARBLE))
               .withImpactSound(JSoundRegistry.TW_KICK_HIT))
            .withHitSpark(JParticleType.HIT_SPARK_3))
         .withLaunch())
      .withInfo(Component.literal("Shoulder Bash"), Component.literal("uninterruptible get-off-me tool, brief knockdown"));
   public static final LungeAttack<ShadowTheWorldEntity> LUNGE = new LungeAttack<ShadowTheWorldEntity>(0, 14, 20, 0.75F, 8.0F, 19, 1.6F, 2.0F, 0.0F, 10, 6)
      .withCrouchingVariant(GUARD_CANCEL)
      .withSound(JSoundRegistry.STW_WARBLE)
      .withImpactSound(JSoundRegistry.TW_KICK_HIT)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withInfo(Component.literal("Lunge"), Component.literal("medium speed launcher"));
   public static final KnockdownAttack<ShadowTheWorldEntity> KNOCKDOWN = (KnockdownAttack<ShadowTheWorldEntity>)((KnockdownAttack<ShadowTheWorldEntity>)((KnockdownAttack<ShadowTheWorldEntity>)((KnockdownAttack<ShadowTheWorldEntity>)new KnockdownAttack<>(
                  0, 2, 4, 0.85F, 5.0F, 20, 1.75F, 2.0F, 0.0F, 35
               )
               .withImpactSound(JSoundRegistry.TW_KICK_HIT))
            .withHitSpark(JParticleType.HIT_SPARK_2))
         .withLaunch())
      .withInfo(Component.literal("3 Hit Combo (Finisher)"), Component.empty());
   public static final SimpleMultiHitAttack<ShadowTheWorldEntity> THREE_HIT = new SimpleMultiHitAttack<ShadowTheWorldEntity>(
         0, 24, 0.85F, 4.0F, 15, 1.5F, 0.35F, 0.2F, IntSet.of(6, 14)
      )
      .withFinisher(20, KNOCKDOWN)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withInfo(Component.literal("3 Hit Combo"), Component.literal("knocks down"));
   public static final ImpalingThrustAttack IMPALING_THRUST_HIT = new ImpalingThrustAttack(0, 1, 11, 0.8F);
   public static final SimpleHoldableMove<ShadowTheWorldEntity> IMPALING_THRUST = new SimpleHoldableMove<ShadowTheWorldEntity>(200, 61, 60, 0.75F, 10)
      .withFollowup(IMPALING_THRUST_HIT)
      .withInfo(
         Component.literal("Impaling Thrust"),
         Component.literal("chargeable attack, Shadow The World prepares an attack, then stops time and hits everything between the start and end")
      )
      .markRanged()
      .withMobilityType(MobilityType.TELEPORT);
   public static final STWChargeAttack CHARGE = new STWChargeAttack(100, 5, 19, 5.0F, 5.0F, 20, 1.5F, 0.25F, 0.0F)
      .withSound(JSoundRegistry.TW_CHARGE)
      .withSound(JSoundRegistry.STW_WARBLE)
      .withImpactSound(JSoundRegistry.TW_CHARGE_HIT)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withBlockStun(11)
      .withInfo(Component.literal("Forward Charge"), Component.literal("The World detaches from the user and lunges forward, combo starter"));
   public static final TimeSkipMove<ShadowTheWorldEntity> TIME_SKIP = (TimeSkipMove<ShadowTheWorldEntity>)new TimeSkipMove<>(200, 7.0)
      .withSound(JSoundRegistry.TIME_SKIP)
      .withSound(JSoundRegistry.STW_ZAP)
      .withInfo(Component.literal("Timeskip"), Component.literal("7m range"));
   public static final TimeStopMove<ShadowTheWorldEntity> TIME_STOP = (TimeStopMove<ShadowTheWorldEntity>)((TimeStopMove<ShadowTheWorldEntity>)new TimeStopMove<>(
            1400, 20, 30, Either.right(JServerConfig.STW_TIME_STOP_DURATION)
         )
         .withSound(JSoundRegistry.STW_TS))
      .withInfo(Component.literal("Timestop"), Component.literal("2.5 seconds"));
   public static final STWCounterAttack<ShadowTheWorldEntity> COUNTER = (STWCounterAttack<ShadowTheWorldEntity>)new STWCounterAttack<>(400, 5, 20, 0.75F)
      .withInfo(
         Component.literal("Counter"),
         Component.literal("if struck by an opponent, you will stun them and teleport behind them\nduring this, you may not use your spec or move\n")
      );
   public static final TossMove<ShadowTheWorldEntity> TOSS = (TossMove<ShadowTheWorldEntity>)new TossMove<>(0, 1, 1, 0.75F)
      .withAnim(ShadowTheWorldEntity.State.ITEM_TOSS);
   public static final TossChargeMove<ShadowTheWorldEntity> TOSS_CHARGE = new TossChargeMove<ShadowTheWorldEntity>(70, 61, 60, 1.0F, 10).withFollowup(TOSS);
   private int desummonTime = 6;
   private static final EntityDataAccessor<Boolean> DESUMMONING = SynchedEntityData.defineId(ShadowTheWorldEntity.class, EntityDataSerializers.BOOLEAN);
   private static final Vector3f INVIS_AURA = new Vector3f(0.0F, 0.0F, 0.0F);
   private final AzCommand DESUMMON = AzCommand.create("desummon", "animation.shadow_the_world.desummon");

   public ShadowTheWorldEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.SHADOW_THE_WORLD.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.5F, 0.1F, 0.7F), new Vector3f(0.8F, 0.2F, 0.4F), new Vector3f(0.2F, 0.6F, 8.0F), new Vector3f(0.7F, 0.3F, 1.0F)
      };
   }

   @Override
   public Vector3f getAuraColor() {
      return this.getState() == ShadowTheWorldEntity.State.COUNTER ? INVIS_AURA : super.getAuraColor();
   }

   @Override
   public void queueMove(MoveInputType type) {
   }

   @Override
   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(DESUMMONING, false);
   }

   private static void registerMoves(MoveMap<ShadowTheWorldEntity, ShadowTheWorldEntity.State> moves) {
      moves.registerImmediate(MoveClass.LIGHT, LIGHT, ShadowTheWorldEntity.State.LIGHT);
      moves.registerImmediate(MoveClass.HEAVY, LUNGE, ShadowTheWorldEntity.State.LUNGE);
      moves.register(MoveClass.BARRAGE, THREE_HIT, ShadowTheWorldEntity.State.THREE_HIT);
      moves.register(MoveClass.SPECIAL1, COUNTER, ShadowTheWorldEntity.State.COUNTER);
      moves.register(MoveClass.SPECIAL2, CHARGE, ShadowTheWorldEntity.State.CHARGE);
      moves.register(MoveClass.SPECIAL3, IMPALING_THRUST, ShadowTheWorldEntity.State.IMPALING_THRUST_CHARGE)
         .withFollowup(ShadowTheWorldEntity.State.IMPALING_THRUST_HIT);
      moves.register(MoveClass.ULTIMATE, TIME_STOP, ShadowTheWorldEntity.State.TIME_STOP);
      moves.register(MoveClass.UTILITY, TIME_SKIP, ShadowTheWorldEntity.State.IDLE);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, ShadowTheWorldEntity.State.ITEM_TOSS_CHARGE).withFollowup(ShadowTheWorldEntity.State.ITEM_TOSS);
   }

   public void startAnimatedDesummon() {
      this.entityData.set(DESUMMONING, true);
      if (!this.isFree()) {
         this.setFree(true);
         this.setFreePos(this.position().toVector3f());
         this.DESUMMON.sendForEntity(this);
      }
   }

   public boolean isAnimatedDesummoning() {
      return (Boolean)this.entityData.get(DESUMMONING);
   }

   @Override
   public boolean allowMoveHandling() {
      if (this.isAnimatedDesummoning()) {
         return false;
      } else if (this.getState() == ShadowTheWorldEntity.State.CHARGE_HIT) {
         return false;
      } else {
         boolean noMove = this.getCurrentMove() == null;
         return noMove || this.getCurrentMove().getMoveClass() == MoveClass.SPECIAL3;
      }
   }

   @Override
   public void cancelMove() {
      if (!this.isAnimatedDesummoning()) {
         super.cancelMove();
      }
   }

   @Override
   public void tick() {
      super.tick();
      if (this.isAnimatedDesummoning() && --this.desummonTime < 1) {
         this.discard();
      }

      if (this.level().isClientSide()) {
         if (this.getState() == ShadowTheWorldEntity.State.IMPALING_THRUST_CHARGE && this.getMoveStun() == IMPALING_THRUST.getDuration() - 30) {
            Vec3 offset = GravityChangerAPI.getEyeOffset(this);
            double x = this.getX() + offset.x;
            double y = this.getY() + offset.y;
            double z = this.getZ() + offset.z;
            double speedX = this.random.nextGaussian() * 1.5;
            double speedY = this.random.nextGaussian() * 1.5;
            double speedZ = this.random.nextGaussian() * 1.5;

            for (int i = 0; i < 12; i++) {
               this.level().addParticle(ParticleTypes.DRAGON_BREATH, x, y, z, speedX, speedY, speedZ);
            }
         }
      } else {
         if (this.tsTime < 1
            && (this.getCurrentMove() != null || this.getState() == ShadowTheWorldEntity.State.CHARGE_HIT)
            && this.getMoveStun() == 1
            && this.getState() != ShadowTheWorldEntity.State.COUNTER
            && this.getState() != ShadowTheWorldEntity.State.ITEM_TOSS_CHARGE) {
            this.setCurrentMove(null);
            this.setMoveStun(this.desummonTime);
            this.startAnimatedDesummon();
         }
      }
   }

   @Override
   public boolean defaultToNear() {
      return !this.isAnimatedDesummoning();
   }

   public boolean isInvulnerable() {
      return this.isAnimatedDesummoning() ? true : super.isInvulnerable();
   }

   @NonNull
   public ShadowTheWorldEntity getThis() {
      return this;
   }

   protected ShadowTheWorldEntity.State[] getStateValues() {
      return ShadowTheWorldEntity.State.values();
   }

   public ShadowTheWorldEntity.State getBlockState() {
      return ShadowTheWorldEntity.State.BLOCK;
   }

   public int getDesummonTime() {
      return this.desummonTime;
   }

   public AzCommand getDESUMMON() {
      return this.DESUMMON;
   }

   public static enum State implements StandAnimationState<ShadowTheWorldEntity> {
      IDLE(AzCommand.create("base_controller", "animation.shadow_the_world.idle", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.shadow_the_world.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.shadow_the_world.block", AzPlayBehaviors.LOOP)),
      LUNGE(Attacks.createAnimationCommand("base_controller", "animation.shadow_the_world.lunge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GUARD_CANCEL(Attacks.createAnimationCommand("base_controller", "animation.shadow_the_world.guard_cancel", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      THREE_HIT(Attacks.createAnimationCommand("base_controller", "animation.shadow_the_world.3hit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      IMPALING_THRUST_CHARGE(
         Attacks.createAnimationCommand("base_controller", "animation.shadow_the_world.impaling_thrust_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)
      ),
      IMPALING_THRUST_HIT(
         Attacks.createAnimationCommand("base_controller", "animation.shadow_the_world.impaling_thrust_hit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)
      ),
      CHARGE(Attacks.createAnimationCommand("base_controller", "animation.shadow_the_world.charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CHARGE_HIT(Attacks.createAnimationCommand("base_controller", "animation.shadow_the_world.charge_hit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      UPPERCUT(Attacks.createAnimationCommand("base_controller", "animation.shadow_the_world.uppercut", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      COUNTER(Attacks.createAnimationCommand("base_controller", "animation.shadow_the_world.counter", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      TIME_STOP(Attacks.createAnimationCommand("base_controller", "animation.shadow_the_world.timestop", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(ShadowTheWorldEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
