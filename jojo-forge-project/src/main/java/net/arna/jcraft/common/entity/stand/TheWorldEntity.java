package net.arna.jcraft.common.entity.stand;

import com.mojang.datafixers.util.Either;
import java.util.function.Supplier;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.pose.ModifierCondition;
import net.arna.jcraft.api.pose.PoseModifiers;
import net.arna.jcraft.api.pose.modifier.IPoseModifier;
import net.arna.jcraft.api.pose.modifier.PoseModifierGroup;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.actions.LungeAction;
import net.arna.jcraft.common.attack.actions.PlaySoundAction;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleUppercutAttack;
import net.arna.jcraft.common.attack.moves.shared.TimeSkipMove;
import net.arna.jcraft.common.attack.moves.shared.TimeStopMove;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.attack.moves.theworld.FeignBarrageCounterAttack;
import net.arna.jcraft.common.attack.moves.theworld.TWChargeAttack;
import net.arna.jcraft.common.attack.moves.theworld.TWDonutAttack;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;

public final class TheWorldEntity extends AbstractTheWorldEntity<TheWorldEntity, TheWorldEntity.State> {
   public static final MoveSet<TheWorldEntity, TheWorldEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.THE_WORLD, TheWorldEntity::registerMoves, TheWorldEntity.class, TheWorldEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .evolution(true)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.theworld"))
            .proCount(4)
            .conCount(2)
            .freeSpace(
               Component.literal(
                  "BNBs:\n    -the sauce boss\n    (Light>)Charge>cr.Light>Roundhouse>Barrage>Light>Donut>Sweep>Light~Light\n\n    -the afternoon coffee\n    Donut>Sweep>Charge>Light>Barrage>Roundhouse>Light~Light"
               )
            )
            .skinName(Component.literal("OVA"))
            .skinName(Component.literal("Black"))
            .skinName(Component.literal("Greatest High"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.TW_SUMMON))
      .build();
   public static final Supplier<IPoseModifier> POSE = () -> PoseModifierGroup.builder()
         .modifier(PoseModifiers.parse("leftArm.yRot = 15deg;\nleftArm.zRot = 2deg;\n", ModifierCondition.LEFT_ARM_EMPTY))
         .modifier(PoseModifiers.parse("rightArm.yRot = -15deg;\nrightArm.zRot = -2deg;\n", ModifierCondition.RIGHT_ARM_EMPTY))
         .modifier(
            PoseModifiers.parse(
               "leftArm.xRot -= 10deg;\nrightArm.xRot -= 10deg;\nbody.xRot -= 10deg;\n\nleftLeg.z -= 2;\nrightLeg.z -= 2;\n\nleftArm.z += 0.25;\nrightArm.z += 0.25;\nleftArm.x += 0.5;\nrightArm.x -= 0.5;\n",
               ModifierCondition.USER_NOT_SPRINTING
            )
         )
         .build();
   public static final SimpleAttack<TheWorldEntity> LOW_KICK = (SimpleAttack<TheWorldEntity>)((SimpleAttack<TheWorldEntity>)((SimpleAttack<TheWorldEntity>)((SimpleAttack<TheWorldEntity>)((SimpleAttack<TheWorldEntity>)((SimpleAttack<TheWorldEntity>)new SimpleAttack<>(
                        0, 8, 14, 0.75F, 6.0F, 17, 1.5F, 0.2F, 0.65F
                     )
                     .withAnim(TheWorldEntity.State.LOW))
                  .withImpactSound(JSoundRegistry.IMPACT_1))
               .withExtraHitBox(0.0, 0.0, 1.0))
            .withHitSpark(JParticleType.HIT_SPARK_2))
         .withHitAnimation(CommonHitPropertyComponent.HitAnimation.LOW))
      .withInfo(Component.literal("Low Kick"), Component.literal("Slower, higher stun, low hitbox."));
   public static final SimpleAttack<TheWorldEntity> LIGHT_FOLLOWUP = (SimpleAttack<TheWorldEntity>)((SimpleAttack<TheWorldEntity>)((SimpleAttack<TheWorldEntity>)((SimpleAttack<TheWorldEntity>)((SimpleAttack<TheWorldEntity>)((SimpleAttack<TheWorldEntity>)((SimpleAttack<TheWorldEntity>)new SimpleAttack<>(
                           0, 7, 11, 0.75F, 6.0F, 8, 1.5F, 1.0F, 0.0F
                        )
                        .withAnim(TheWorldEntity.State.LIGHT_FOLLOWUP))
                     .withImpactSound(JSoundRegistry.IMPACT_1))
                  .withHitSpark(JParticleType.HIT_SPARK_2))
               .withLaunch())
            .withBlockStun(4))
         .withExtraHitBox(0.0, 0.0, 1.0))
      .withInfo(Component.literal("Punch"), Component.literal("Quick combo finisher."));
   public static final SimpleAttack<TheWorldEntity> LIGHT = ((SimpleAttack<TheWorldEntity>)SimpleAttack.lightAttack(5, 7, 0.75F, 5.0F, 10, 0.1F, -0.1F)
         .withImpactSound(JSoundRegistry.IMPACT_1))
      .withFollowup(LIGHT_FOLLOWUP)
      .withCrouchingVariant(LOW_KICK)
      .withInfo(Component.literal("Punch"), Component.literal("Quick combo starter."));
   public static final MainBarrageAttack<TheWorldEntity> BARRAGE = (MainBarrageAttack<TheWorldEntity>)((MainBarrageAttack<TheWorldEntity>)new MainBarrageAttack<>(
            280, 0, 40, 0.75F, 1.0F, 30, 2.0F, 0.25F, 0.0F, 3, Blocks.OBSIDIAN.defaultDestroyTime()
         )
         .withSound(JSoundRegistry.TW_BARRAGE))
      .withInfo(Component.literal("Barrage"), Component.literal("Fast reliable combo starter/extender, high stun."));
   public static final SimpleAttack<TheWorldEntity> SWEEP = (SimpleAttack<TheWorldEntity>)((SimpleAttack<TheWorldEntity>)((SimpleAttack<TheWorldEntity>)((SimpleAttack<TheWorldEntity>)((SimpleAttack<TheWorldEntity>)new SimpleAttack<>(
                     16, 6, 16, 0.75F, 5.0F, 16, 1.85F, 0.5F, 0.4F
                  )
                  .withSound(JSoundRegistry.TW_KICK))
               .withImpactSound(JSoundRegistry.TW_KICK_HIT))
            .withHitAnimation(CommonHitPropertyComponent.HitAnimation.LOW))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Sweep"), Component.literal("Fast, decent stun."));
   public static final SimpleUppercutAttack<TheWorldEntity> ROUNDHOUSE = new SimpleUppercutAttack<TheWorldEntity>(
         13, 7, 13, 0.75F, 5.0F, 10, 1.75F, 0.5F, -0.2F, 0.4F
      )
      .withCrouchingVariant(SWEEP)
      .withSound(JSoundRegistry.TW_KICK)
      .withImpactSound(JSoundRegistry.TW_KICK_HIT)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.HIGH)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withInfo(Component.literal("Roundhouse"), Component.literal("Low stun. Great speed."));
   public static final KnockdownAttack<TheWorldEntity> COUNTER_FOLLOWUP = (KnockdownAttack<TheWorldEntity>)((KnockdownAttack<TheWorldEntity>)((KnockdownAttack<TheWorldEntity>)((KnockdownAttack<TheWorldEntity>)((KnockdownAttack<TheWorldEntity>)((KnockdownAttack<TheWorldEntity>)new KnockdownAttack<>(
                        0, 5, 9, 0.75F, 9.0F, 16, 1.75F, 0.7F, 0.1F, 35
                     )
                     .withSound(JSoundRegistry.TW_COUNTER))
                  .withImpactSound(JSoundRegistry.IMPACT_4))
               .withExtraHitBox(1.25))
            .withLaunch())
         .withHyperArmor())
      .withInfo(Component.literal("Counter (Hit)"), Component.literal("Quick, armored knockdown."));
   public static final FeignBarrageCounterAttack FEIGN_BARRAGE = new FeignBarrageCounterAttack(400, 5, 50, 0.75F, COUNTER_FOLLOWUP)
      .withSound(JSoundRegistry.TW_BARRAGE)
      .withInfo(Component.literal("Feign Barrage"), Component.literal("Counter, 0.25s windup, 2.25s duration, teleports and knocks down on hit."));
   public static final TWDonutAttack<TheWorldEntity> DONUT = (TWDonutAttack<TheWorldEntity>)((TWDonutAttack<TheWorldEntity>)((TWDonutAttack<TheWorldEntity>)((TWDonutAttack<TheWorldEntity>)((TWDonutAttack<TheWorldEntity>)((TWDonutAttack<TheWorldEntity>)new TWDonutAttack<>(
                        42, 20, 42, 1.0F, 9.0F, 52, 2.0F, 1.0F, 0.0F
                     )
                     .withSound(JSoundRegistry.TW_DONUT))
                  .withImpactSound(JSoundRegistry.TW_DONUT_HIT))
               .withExtraHitBox(1.5))
            .withArmor(3))
         .withLaunch())
      .withInfo(Component.literal("Donut"), Component.literal("Slow, uninterruptible combo starter/extender, 1.5s stun on whiff. 3 points of armor."));
   public static final TimeSkipMove<TheWorldEntity> TIME_SKIP = (TimeSkipMove<TheWorldEntity>)new TimeSkipMove<>(300, 14.0, 2, 2, 1.0F)
      .withSound(JSoundRegistry.TIME_SKIP)
      .withInfo(Component.literal("Timeskip"), Component.literal("14m range"));
   public static final SimpleAttack<TheWorldEntity> LUNGE = ((SimpleAttack<TheWorldEntity>)new SimpleAttack<>(100, 9, 14, 1.0F, 5.0F, 12, 1.5F, 0.6F, 0.2F).withExtraHitBox(1.0))
      .withInitAction(LungeAction.lunge(0.75F, 0.0F).isNotFree())
      .withSound(JSoundRegistry.TW_KICK)
      .withImpactSound(JSoundRegistry.TW_KICK_HIT)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withLaunch()
      .withInfo(Component.literal("Lunge"), Component.literal("User & stand charge forward, launches."));
   public static final TWChargeAttack CHARGE = new TWChargeAttack(100, 7, 19, 7.5F, 5.0F, 20, 1.5F, 0.25F, 0.0F)
      .withCrouchingVariant(LUNGE)
      .withInitAction(PlaySoundAction.playSound(JSoundRegistry.TW_CHARGE).linger())
      .withImpactSound(JSoundRegistry.TW_CHARGE_HIT)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withBlockStun(8)
      .withInfo(Component.literal("Forward Charge"), Component.literal("The World detaches from the user and lunges forward, combo starter."));
   public static final TimeStopMove<TheWorldEntity> TIME_STOP = (TimeStopMove<TheWorldEntity>)((TimeStopMove<TheWorldEntity>)new TimeStopMove<>(
            1400, 45, 52, Either.right(JServerConfig.TW_TIME_STOP_DURATION)
         )
         .withSound(JSoundRegistry.TW_TS))
      .withInfo(Component.literal("Timestop"), Component.literal("4 seconds"));
   public static final TossMove<TheWorldEntity> TOSS = (TossMove<TheWorldEntity>)new TossMove<>(0, 1, 1, 0.75F, 0.15F).withAnim(TheWorldEntity.State.ITEM_TOSS);
   public static final TossChargeMove<TheWorldEntity> TOSS_CHARGE = new TossChargeMove<TheWorldEntity>(70, 21, 60, 1.0F, 10).withFollowup(TOSS);

   public TheWorldEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.THE_WORLD.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(1.0F, 0.7F, 0.3F), new Vector3f(1.0F, 0.0F, 0.0F), new Vector3f(1.0F, 0.6F, 0.0F), new Vector3f(0.7F, 0.3F, 1.0F)
      };
   }

   private static void registerMoves(MoveMap<TheWorldEntity, TheWorldEntity.State> moves) {
      moves.registerImmediate(MoveClass.LIGHT, LIGHT, TheWorldEntity.State.LIGHT);
      moves.register(MoveClass.HEAVY, DONUT, TheWorldEntity.State.DONUT);
      moves.register(MoveClass.BARRAGE, BARRAGE, TheWorldEntity.State.BARRAGE);
      moves.register(MoveClass.SPECIAL1, ROUNDHOUSE, TheWorldEntity.State.ROUNDHOUSE).withCrouchingVariant(TheWorldEntity.State.SWEEP);
      moves.register(MoveClass.SPECIAL2, CHARGE, TheWorldEntity.State.CHARGE).withCrouchingVariant(TheWorldEntity.State.LUNGE);
      moves.register(MoveClass.SPECIAL3, FEIGN_BARRAGE, TheWorldEntity.State.BARRAGE);
      moves.register(MoveClass.ULTIMATE, TIME_STOP, TheWorldEntity.State.TIME_STOP);
      moves.register(MoveClass.UTILITY, TIME_SKIP, TheWorldEntity.State.TIMESKIP);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, TheWorldEntity.State.ITEM_TOSS_CHARGE).withFollowup(TheWorldEntity.State.ITEM_TOSS);
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      return this.tryFollowUp(moveClass, MoveClass.LIGHT) ? true : super.initMove(moveClass);
   }

   @Override
   protected void playSummonSound() {
      if (!this.shouldNotPlaySummonSound()) {
         this.playBoundSound((SoundEvent)JSoundRegistry.TW_SUMMON.get(), 1.0F, 1.0F);
         this.playBoundSound((SoundEvent)JSoundRegistry.MUDA_DA.get(), 1.0F, 1.0F);
      }
   }

   @NonNull
   public TheWorldEntity getThis() {
      return this;
   }

   protected TheWorldEntity.State[] getStateValues() {
      return TheWorldEntity.State.values();
   }

   public TheWorldEntity.State getBlockState() {
      return TheWorldEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<TheWorldEntity> {
      IDLE(AzCommand.create("base_controller", "animation.theworld.idle", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.theworld.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.theworld.block", AzPlayBehaviors.LOOP)),
      DONUT(Attacks.createAnimationCommand("base_controller", "animation.theworld.donut", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.theworld.barrage", AzPlayBehaviors.LOOP)),
      TIME_STOP(Attacks.createAnimationCommand("base_controller", "animation.theworld.timestop", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CHARGE(Attacks.createAnimationCommand("base_controller", "animation.theworld.charge", AzPlayBehaviors.LOOP)),
      CHARGE_HIT(Attacks.createAnimationCommand("base_controller", "animation.theworld.charge_hit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CHARGE_MISS(Attacks.createAnimationCommand("base_controller", "animation.theworld.charge_miss", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ROUNDHOUSE(Attacks.createAnimationCommand("base_controller", "animation.theworld.roundhouse", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      SWEEP(Attacks.createAnimationCommand("base_controller", "animation.theworld.sweep", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      COUNTER_HIT(Attacks.createAnimationCommand("base_controller", "animation.theworld.counter_hit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      COUNTER_MISS(Attacks.createAnimationCommand("base_controller", "animation.theworld.counter_miss", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LOW(Attacks.createAnimationCommand("base_controller", "animation.theworld.low", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      TIMESKIP(Attacks.createAnimationCommand("base_controller", "animation.theworld.idle", AzPlayBehaviors.LOOP)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.theworld.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LUNGE(Attacks.createAnimationCommand("base_controller", "animation.theworld.lunge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(TheWorldEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
