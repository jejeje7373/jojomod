package net.arna.jcraft.common.entity.stand;

import com.mojang.datafixers.util.Either;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.StateContainer;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent.HitAnimation;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.actions.EffectAction;
import net.arna.jcraft.common.attack.moves.shared.GrabAttack;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.TimeSkipMove;
import net.arna.jcraft.common.attack.moves.shared.TimeStopMove;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.attack.moves.starplatinum.theworld.SPTWGroundSlamAttack;
import net.arna.jcraft.common.attack.moves.starplatinum.theworld.TimeStrikeAttack;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;

public final class SPTWEntity extends AbstractStarPlatinumEntity<SPTWEntity, SPTWEntity.State> {
   public static final MoveSet MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.STAR_PLATINUM_THE_WORLD, SPTWEntity::registerMoves, SPTWEntity.class, SPTWEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(315.0F)
      .evolution(true)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.sptw"))
            .proCount(4)
            .conCount(2)
            .freeSpace(
               Component.literal(
                  "BNBs:\n    -the superman\n    Punch>cr.Time Strike>Backhand>What an Ugly Watch>delay Punch>Timestop~Star Breaker>dash/Timeskip>Barrage>Light"
               )
            )
            .skinName(Component.literal("Judge, Jury, Executioner"))
            .skinName(Component.literal("Diamond"))
            .skinName(Component.literal("Over Heaven"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.STAR_PLATINUM_SUMMON))
      .build();
   public static final SPTWGroundSlamAttack GROUND_SLAM = (SPTWGroundSlamAttack)((SPTWGroundSlamAttack)((SPTWGroundSlamAttack)((SPTWGroundSlamAttack)((SPTWGroundSlamAttack)new SPTWGroundSlamAttack(
                     0, 12, 19, 0.75F, 7.0F, 11, 1.8F, 0.0F, 0.8F
                  )
                  .withAnim(SPTWEntity.State.GROUND_SLAM))
               .withImpactSound(JSoundRegistry.IMPACT_8))
            .withLaunchNoShockwave())
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.translatable("jcraft.sptw.crm1"), Component.literal("low hitbox, decent damage, launches"));
   public static final SimpleAttack LIGHT_FOLLOWUP = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                           0, 5, 14, 0.75F, 6.0F, 12, 1.5F, 1.0F, -0.1F
                        )
                        .withAnim(SPTWEntity.State.LIGHT_FOLLOWUP))
                     .withImpactSound(JSoundRegistry.IMPACT_1))
                  .withLaunch())
               .withBlockStun(4))
            .withExtraHitBox(0.0, 0.25, 1.0))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.translatable("jcraft.starplatinum.m1m1"), Component.literal("quick combo finisher"));
   public static final SimpleAttack PUNCH = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)SimpleAttack.lightAttack(
                  5, 7, 0.75F, 5.0F, 10, 0.2F, -0.1F
               )
               .withFollowup(LIGHT_FOLLOWUP))
            .withCrouchingVariant(GROUND_SLAM))
         .withImpactSound(JSoundRegistry.IMPACT_1))
      .withInfo(Component.translatable("jcraft.starplatinum.m1"), Component.literal("quick combo starter, low knockback"));
   public static final MainBarrageAttack BARRAGE = (MainBarrageAttack)((MainBarrageAttack)new MainBarrageAttack(
            280, 0, 40, 0.75F, 1.0F, 30, 2.0F, 0.25F, 0.0F, 3, Blocks.OBSIDIAN.defaultDestroyTime()
         )
         .withSound(JSoundRegistry.STAR_PLATINUM_BARRAGE))
      .withInfo(Component.translatable("jcraft.generic.barrage"), Component.literal("fast reliable combo starter/extender, high stun"));
   public static final TimeStrikeAttack TIME_STRIKE = (TimeStrikeAttack)((TimeStrikeAttack)((TimeStrikeAttack)new TimeStrikeAttack(
               300, 7, 11, 0.75F, 5.0F, 12, 1.5F, 0.6F, -0.25F
            )
            .withImpactSound(JSoundRegistry.IMPACT_1))
         .withExtraHitBox(1.0))
      .withInfo(
         Component.translatable("jcraft.sptw.sp1"),
         Component.literal("Teleports forward 2.5m after a short windup, then delivers a fast, low stun hit.\nCrouch to turn around after teleport.")
      );
   public static final SimpleAttack BACKHAND = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                        0, 7, 12, 0.75F, 6.0F, 20, 1.5F, 0.25F, 0.0F
                     )
                     .withSound(JSoundRegistry.SPTW_BACKHAND))
                  .withImpactSound(JSoundRegistry.IMPACT_1))
               .withExtraHitBox(1.0))
            .withHitAnimation(HitAnimation.HIGH))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.translatable("jcraft.sptw.sp2"), Component.literal("fast poke, great stun"));
   public static final KnockdownAttack GRAB_SLAM = (KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)new KnockdownAttack(
                        0, 16, 24, 1.0F, 9.0F, 10, 1.75F, 0.4F, 0.0F, 25
                     )
                     .withSound(JSoundRegistry.SPTW_UPPERCUT))
                  .withImpactSound(JSoundRegistry.IMPACT_1))
               .withHyperArmor())
            .withHitAnimation(HitAnimation.CRUSH))
         .withHitSpark(JParticleType.HIT_SPARK_3))
      .withInfo(Component.translatable("jcraft.sptw.crsp3hit"), Component.empty());
   public static final GrabAttack GRAB2 = (GrabAttack)((GrabAttack)((GrabAttack)((GrabAttack)new GrabAttack(
                  280, 8, 20, 1.0F, 2.0F, 20, 1.5F, 0.1F, 0.0F, GRAB_SLAM, StateContainer.of(SPTWEntity.State.GRAB_HIT2)
               )
               .withSound(JSoundRegistry.SPTW_GRAB))
            .withImpactSound(JSoundRegistry.SPTW_GRABHIT))
         .withHitAnimation(null))
      .withInfo(Component.translatable("jcraft.sptw.sp3"), Component.literal("grab, high damage combo-finishing knockdown"));
   public static final SimpleAttack GRAB_HIT = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                              0, 16, 24, 1.0F, 6.0F, 20, 1.75F, 0.4F, 0.0F
                           )
                           .withSound(JSoundRegistry.SPTW_UPPERCUT))
                        .withImpactSound(JSoundRegistry.IMPACT_6))
                     .withAction(EffectAction.inflict(MobEffects.LEVITATION, 5, 10, true, false)))
                  .withLaunch())
               .withHyperArmor())
            .withHitAnimation(HitAnimation.CRUSH))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.translatable("jcraft.sptw.sp3hit"), Component.empty());
   public static final GrabAttack GRAB = (GrabAttack)((GrabAttack)((GrabAttack)((GrabAttack)((GrabAttack)new GrabAttack(
                     280, 8, 20, 1.0F, 2.0F, 20, 1.5F, 0.1F, 0.0F, GRAB_HIT, StateContainer.of(SPTWEntity.State.GRAB_HIT)
                  )
                  .withCrouchingVariant(GRAB2))
               .withSound(JSoundRegistry.SPTW_GRAB))
            .withImpactSound(JSoundRegistry.SPTW_GRABHIT))
         .withHitAnimation(null))
      .withInfo(Component.translatable("jcraft.sptw.sp3"), Component.literal("grab, combo-starting uppercut"));
   public static final TimeStopMove TIME_STOP = (TimeStopMove)((TimeStopMove)new TimeStopMove(600, 5, 10, Either.right(JServerConfig.SPTW_TIME_STOP_DURATION))
         .withSound(JSoundRegistry.STAR_PLATINUM_THE_WORLD))
      .withInfo(Component.translatable("jcraft.generic.ts"), Component.literal("1.75 seconds, extremely low windup"));
   public static final TimeSkipMove TIME_SKIP = (TimeSkipMove)new TimeSkipMove(300, 14.0, 2, 2, 1.0F)
      .withSound(JSoundRegistry.STAR_PLATINUM_TIMESKIP)
      .withInfo(Component.translatable("jcraft.generic.tp"), Component.literal("14m range"));
   public static final TossMove TOSS = (TossMove)new TossMove(0, 1, 1, 0.75F, 0.15F).withAnim(SPTWEntity.State.ITEM_TOSS);
   public static final TossChargeMove TOSS_CHARGE = (TossChargeMove)new TossChargeMove(70, 21, 60, 1.0F, 10).withFollowup(TOSS);

   public SPTWEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.STAR_PLATINUM_THE_WORLD.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.8F, 0.6F, 1.0F), new Vector3f(1.0F, 0.4F, 0.8F), new Vector3f(0.7F, 0.7F, 1.0F), new Vector3f(0.8F, 1.0F, 1.0F)
      };
   }

   private static void registerMoves(MoveMap moves) {
      moves.registerImmediate(MoveClass.LIGHT, PUNCH, SPTWEntity.State.PUNCH);
      moves.register(MoveClass.HEAVY, STAR_BREAKER, SPTWEntity.State.HEAVY).withCrouchingVariant(SPTWEntity.State.GROUND_BREAKER);
      moves.register(MoveClass.BARRAGE, BARRAGE, SPTWEntity.State.BARRAGE);
      moves.register(MoveClass.SPECIAL1, TIME_STRIKE, SPTWEntity.State.TIME_STRIKE);
      moves.register(MoveClass.SPECIAL2, BACKHAND, SPTWEntity.State.BACKHAND);
      moves.register(MoveClass.SPECIAL3, GRAB, SPTWEntity.State.GRAB).withCrouchingVariant(SPTWEntity.State.GRAB);
      moves.register(MoveClass.ULTIMATE, TIME_STOP, SPTWEntity.State.TIME_STOP);
      moves.register(MoveClass.UTILITY, TIME_SKIP, SPTWEntity.State.TIME_SKIP);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, SPTWEntity.State.ITEM_TOSS_CHARGE).withFollowup(SPTWEntity.State.ITEM_TOSS);
   }

   public boolean initMove(MoveClass moveClass) {
      return this.tryFollowUp(moveClass, MoveClass.LIGHT) ? true : super.initMove(moveClass);
   }

   public void desummon() {
      if (this.tsTime <= 0) {
         super.desummon();
      }
   }

   @NonNull
   public SPTWEntity getThis() {
      return this;
   }

   protected SPTWEntity.State[] getStateValues() {
      return SPTWEntity.State.values();
   }

   public SPTWEntity.State getBlockState() {
      return SPTWEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<SPTWEntity> {
      IDLE(AzCommand.create("base_controller", "animation.sptw.idle", AzPlayBehaviors.LOOP)),
      PUNCH(Attacks.createAnimationCommand("base_controller", "animation.sptw.punch", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.sptw.block", AzPlayBehaviors.LOOP)),
      HEAVY(Attacks.createAnimationCommand("base_controller", "animation.sptw.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GROUND_BREAKER(Attacks.createAnimationCommand("base_controller", "animation.sptw.ground_break", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.sptw.barrage", AzPlayBehaviors.LOOP)),
      TIME_STRIKE(Attacks.createAnimationCommand("base_controller", "animation.sptw.timestrike", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      TIME_STOP(Attacks.createAnimationCommand("base_controller", "animation.sptw.timestop", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BACKHAND(Attacks.createAnimationCommand("base_controller", "animation.sptw.backhand", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB(Attacks.createAnimationCommand("base_controller", "animation.sptw.grab", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB_HIT(Attacks.createAnimationCommand("base_controller", "animation.sptw.grabhit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB_HIT2(Attacks.createAnimationCommand("base_controller", "animation.sptw.grabhit2", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      TIME_SKIP(Attacks.createAnimationCommand("base_controller", "animation.sptw.idle", AzPlayBehaviors.LOOP)),
      GROUND_SLAM(Attacks.createAnimationCommand("base_controller", "animation.sptw.ground_slam", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.sptw.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(SPTWEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
