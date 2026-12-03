package net.arna.jcraft.common.entity.stand;

import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.MoveSelectionResult;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.core.HitBoxData;
import net.arna.jcraft.api.attack.enums.BlockableType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.actions.HealAction;
import net.arna.jcraft.common.attack.actions.LaunchUpAction;
import net.arna.jcraft.common.attack.moves.goldexperience.BerryBushAttack;
import net.arna.jcraft.common.attack.moves.goldexperience.LifeGiverAttack;
import net.arna.jcraft.common.attack.moves.goldexperience.OverclockAttack;
import net.arna.jcraft.common.attack.moves.goldexperience.TreeAttack;
import net.arna.jcraft.common.attack.moves.goldexperience.VineAttack;
import net.arna.jcraft.common.attack.moves.shared.HealMove;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.MovementSlowingSimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;

public class GoldExperienceEntity extends StandEntity<GoldExperienceEntity, GoldExperienceEntity.State> {
   public static final MoveSet<GoldExperienceEntity, GoldExperienceEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.GOLD_EXPERIENCE, GoldExperienceEntity::registerMoves, GoldExperienceEntity.class, GoldExperienceEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(-30.0F)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.goldexperience"))
            .proCount(4)
            .conCount(3)
            .freeSpace(
               Component.literal(
                  "BNBs:\n    -the giogio\n    Light>Barrage>Light>Tree>Rekka 1~2~3\n\n    -the superprince of gaming\n    Rekka 1~2>Light>Barrage>Light>Tree>Heavy"
               )
            )
            .skinName(Component.literal("Anime"))
            .skinName(Component.literal("Spectre"))
            .skinName(Component.literal("Burning Passion"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.GE_SUMMON))
      .build();
   public static final BerryBushAttack<GoldExperienceEntity> BERRY_BUSH = (BerryBushAttack<GoldExperienceEntity>)((BerryBushAttack<GoldExperienceEntity>)((BerryBushAttack<GoldExperienceEntity>)new BerryBushAttack<>(
               40, 16, 20, 1.25F, 4.0F, 5, 1.5F, 0.75F, 0.2F
            )
            .withAnim(GoldExperienceEntity.State.LIFE_GIVER))
         .withImpactSound(JSoundRegistry.IMPACT_4))
      .withInfo(Component.literal("Place Berry Bush"), Component.literal("Places an almost-ripe berry bush on the ground."));
   public static final SimpleAttack<GoldExperienceEntity> LIGHT_FOLLOWUP = (SimpleAttack<GoldExperienceEntity>)((SimpleAttack<GoldExperienceEntity>)((SimpleAttack<GoldExperienceEntity>)((SimpleAttack<GoldExperienceEntity>)((SimpleAttack<GoldExperienceEntity>)((SimpleAttack<GoldExperienceEntity>)((SimpleAttack<GoldExperienceEntity>)new SimpleAttack<>(
                           0, 7, 12, 0.75F, 6.0F, 7, 1.5F, 1.0F, -0.1F
                        )
                        .withAnim(GoldExperienceEntity.State.LIGHT_FOLLOWUP))
                     .withImpactSound(JSoundRegistry.IMPACT_1))
                  .withLaunch())
               .withBlockStun(4))
            .withExtraHitBox(0.0, 0.25, 1.0))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Punch"), Component.literal("Quick combo finisher."));
   public static final SimpleAttack<GoldExperienceEntity> LIGHT = ((SimpleAttack<GoldExperienceEntity>)new SimpleAttack<>(15, 6, 9, 0.75F, 5.0F, 7, 1.5F, 0.2F, -0.1F)
         .noLoopPrevention())
      .withFollowup(LIGHT_FOLLOWUP)
      .withCrouchingVariant(BERRY_BUSH)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withInfo(Component.literal("Punch"), Component.literal("Quick combo starter, low stun."));
   public static final VineAttack<GoldExperienceEntity> UNDERHAND = (VineAttack<GoldExperienceEntity>)((VineAttack<GoldExperienceEntity>)((VineAttack<GoldExperienceEntity>)((VineAttack<GoldExperienceEntity>)((VineAttack<GoldExperienceEntity>)((VineAttack<GoldExperienceEntity>)new VineAttack<>(
                        100, 13, 22, 1.5F, 7.0F, 10, 1.5F, 1.1F, 0.0F
                     )
                     .withAnim(GoldExperienceEntity.State.UNDERHAND))
                  .withSound(JSoundRegistry.GE_TREE))
               .withImpactSound(JSoundRegistry.IMPACT_2))
            .withHitSpark(JParticleType.HIT_SPARK_3))
         .withLaunch())
      .withInfo(
         Component.literal("Underhand Carve"), Component.literal("An underhand launching strike, which creates aggressive vines if used near the ground.")
      );
   public static final MovementSlowingSimpleAttack<GoldExperienceEntity> HEAVY = ((MovementSlowingSimpleAttack<GoldExperienceEntity>)((MovementSlowingSimpleAttack<GoldExperienceEntity>)((MovementSlowingSimpleAttack<GoldExperienceEntity>)((MovementSlowingSimpleAttack<GoldExperienceEntity>)((MovementSlowingSimpleAttack<GoldExperienceEntity>)new MovementSlowingSimpleAttack<>(
                        0, 13, 22, 1.0F, 9.0F, 10, 1.5F, 1.5F, 0.0F
                     )
                     .withExtraHitBox(new HitBoxData(0.0, 0.0, 1.25)))
                  .withImpactSound(JSoundRegistry.IMPACT_2))
               .withHitSpark(JParticleType.HIT_SPARK_3))
            .withHyperArmor())
         .withLaunch())
      .withCrouchingVariant(UNDERHAND)
      .withInfo(Component.literal("Shoulder Smash"), Component.literal("Slow, uninterruptible combo finisher."));
   public static final MainBarrageAttack<GoldExperienceEntity> BARRAGE = (MainBarrageAttack<GoldExperienceEntity>)((MainBarrageAttack<GoldExperienceEntity>)new MainBarrageAttack<>(
            280, 0, 30, 0.75F, 1.0F, 20, 2.0F, 0.25F, 0.0F, 3, Blocks.OAK_PLANKS.defaultDestroyTime()
         )
         .withSound(JSoundRegistry.GE_BARRAGE))
      .withInfo(Component.literal("Barrage"), Component.literal("Fast reliable combo starter/extender, high stun."));
   public static final HealMove<GoldExperienceEntity> HEAL_OTHERS = (HealMove<GoldExperienceEntity>)((HealMove<GoldExperienceEntity>)new HealMove<>(
            500, 10, 16, 1.0F, 1.25F, 0.0F, 4.0F, HealMove.HealTarget.TARGETS, false
         )
         .withSound(JSoundRegistry.GE_HEAL))
      .withInfo(Component.literal("Healing Hand (others)"), Component.literal("Heals others for 2 hearts, pacifies angered mobs."));
   public static final HealMove<GoldExperienceEntity> HEAL_SELF = new HealMove<GoldExperienceEntity>(
         500, 10, 14, 1.0F, 0.0F, 0.0F, 4.0F, HealMove.HealTarget.USER, false
      )
      .withCrouchingVariant(HEAL_OTHERS)
      .withSound(JSoundRegistry.GE_HEAL)
      .withInfo(Component.literal("Healing Hand"), Component.literal("Heals user for 2 hearts."));
   public static final TreeAttack<GoldExperienceEntity> TREE = (TreeAttack<GoldExperienceEntity>)((TreeAttack<GoldExperienceEntity>)((TreeAttack<GoldExperienceEntity>)new TreeAttack<>(
               280, 10, 24, 1.0F, 5.0F, 15, 1.75F, 0.2F, -0.1F
            )
            .withImpactSound(JSoundRegistry.IMPACT_8))
         .withSound(JSoundRegistry.GE_TREE))
      .withInfo(
         Component.literal("Tree Summon"),
         Component.literal("Ground strike, which creates a tree that launches those it hits in the direction it was summoned in.")
      );
   public static final LifeGiverAttack<GoldExperienceEntity> LIFE_GIVER = (LifeGiverAttack<GoldExperienceEntity>)((LifeGiverAttack<GoldExperienceEntity>)new LifeGiverAttack<>(
            300, 16, 25, 1.0F
         )
         .withSound(JSoundRegistry.GE_HEAL))
      .withInfo(
         Component.literal("Life Giver"),
         Component.literal(
            "STANDING: Turns any stackable item into a snake, lasts for 25s and stuns for 0.5s on hit.\nCROUCHING: Turns any stackable item into a frog, lasts for 15s and reflects damage, follows user.\nAERIAL: Turns any item into a butterfly, lasts forever."
         )
      );
   public static final OverclockAttack<GoldExperienceEntity> OVERCLOCK = ((OverclockAttack<GoldExperienceEntity>)((OverclockAttack<GoldExperienceEntity>)((OverclockAttack<GoldExperienceEntity>)((OverclockAttack<GoldExperienceEntity>)((OverclockAttack<GoldExperienceEntity>)new OverclockAttack<>(
                        920, 22, 31, 1.0F, 9.0F, 60, 2.0F, 0.9F, 0.0F, 60
                     )
                     .withImpactSound(JSoundRegistry.TW_KICK_HIT))
                  .withImpactSound(JSoundRegistry.IMPACT_10))
               .withBlockableType(BlockableType.NON_BLOCKABLE))
            .withHitAnimation(CommonHitPropertyComponent.HitAnimation.LAUNCH))
         .withLaunch())
      .withAction(LaunchUpAction.launchUp(0.8F))
      .withHitSpark(JParticleType.HIT_SPARK_3)
      .withInfo(Component.literal("Overclock"), Component.literal("Slow, unblockable, devastating stun. Launches the opponent's soul out of their body."));
   public static final OverclockAttack<GoldExperienceEntity> SOUL_PUNCH = ((OverclockAttack<GoldExperienceEntity>)((OverclockAttack<GoldExperienceEntity>)((OverclockAttack<GoldExperienceEntity>)new OverclockAttack<>(
                  100, 14, 26, 1.0F, 0.0F, 80, 1.65F, 0.9F, 0.0F, 80
               )
               .withImpactSound(JSoundRegistry.IMPACT_1))
            .withImpactSound(JSoundRegistry.IMPACT_10))
         .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH))
      .withAction(HealAction.heal(6.0F))
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withInfo(
         Component.literal("Soul Punch"),
         Component.literal("Fills the target with life energy, healing them and knocking their soul out of their body for 3 seconds. Extreme stun.")
      );
   public static final KnockdownAttack<GoldExperienceEntity> REKKA3 = (KnockdownAttack<GoldExperienceEntity>)((KnockdownAttack<GoldExperienceEntity>)((KnockdownAttack<GoldExperienceEntity>)((KnockdownAttack<GoldExperienceEntity>)((KnockdownAttack<GoldExperienceEntity>)((KnockdownAttack<GoldExperienceEntity>)new KnockdownAttack<>(
                        0, 12, 24, 1.0F, 6.0F, 15, 2.0F, 0.75F, 0.0F, 50
                     )
                     .withAnim(GoldExperienceEntity.State.REKKA3))
                  .withSound(JSoundRegistry.GE_REKKA3))
               .withLaunch())
            .withImpactSound(JSoundRegistry.TW_KICK_HIT))
         .withBlockStun(8))
      .withInfo(Component.literal("Rekka (Final Hit)"), Component.literal("Knockdown, low blockstun."));
   public static final SimpleAttack<GoldExperienceEntity> REKKA2 = ((SimpleAttack<GoldExperienceEntity>)((SimpleAttack<GoldExperienceEntity>)((SimpleAttack<GoldExperienceEntity>)new SimpleAttack<>(
                  0, 9, 18, 1.0F, 5.0F, 16, 1.75F, 0.5F, 0.0F
               )
               .withAnim(GoldExperienceEntity.State.REKKA2))
            .withSound(JSoundRegistry.GE_REKKA2))
         .withImpactSound(JSoundRegistry.IMPACT_2))
      .withFollowup(REKKA3)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.HIGH)
      .withInfo(Component.literal("Rekka (2nd Hit)"), Component.literal("Links into Light."));
   public static final SimpleAttack<GoldExperienceEntity> REKKA1 = new SimpleAttack<GoldExperienceEntity>(0, 7, 14, 1.0F, 5.0F, 15, 1.5F, 0.5F, 0.0F)
      .withCrouchingVariant(SOUL_PUNCH)
      .withAnim(GoldExperienceEntity.State.REKKA1)
      .withSound(JSoundRegistry.GE_REKKA1)
      .withImpactSound(JSoundRegistry.IMPACT_2)
      .withFollowup(REKKA2)
      .withExtraHitBox(1.25)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withInfo(Component.literal("Rekka Series"), Component.literal("A set of three attacks, which cancel into each other during recovery."));
   public static final TossMove<GoldExperienceEntity> TOSS = (TossMove<GoldExperienceEntity>)new TossMove<>(0, 1, 1, 0.75F, 0.13F)
      .withAnim(GoldExperienceEntity.State.ITEM_TOSS);
   public static final TossChargeMove<GoldExperienceEntity> TOSS_CHARGE = new TossChargeMove<GoldExperienceEntity>(70, 21, 40, 1.0F, 10).withFollowup(TOSS);

   public GoldExperienceEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.GOLD_EXPERIENCE.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(1.0F, 0.7F, 0.2F), new Vector3f(0.3F, 0.6F, 1.0F), new Vector3f(1.0F, 0.3F, 0.7F), new Vector3f(1.0F, 0.0F, 0.0F)
      };
   }

   private static void registerMoves(MoveMap<GoldExperienceEntity, GoldExperienceEntity.State> moves) {
      moves.registerImmediate(MoveClass.LIGHT, LIGHT, GoldExperienceEntity.State.LIGHT);
      moves.registerImmediate(MoveClass.HEAVY, HEAVY, GoldExperienceEntity.State.HEAVY);
      moves.register(MoveClass.BARRAGE, BARRAGE, GoldExperienceEntity.State.BARRAGE);
      moves.register(MoveClass.SPECIAL1, HEAL_SELF, GoldExperienceEntity.State.HEAL_SELF).withCrouchingVariant(GoldExperienceEntity.State.HEAL);
      MoveMap.Entry<GoldExperienceEntity, GoldExperienceEntity.State> r1 = moves.register(MoveClass.SPECIAL2, REKKA1, GoldExperienceEntity.State.REKKA1);
      r1.withCrouchingVariant(GoldExperienceEntity.State.SOUL_PUNCH);
      r1.withFollowup(GoldExperienceEntity.State.REKKA2).withFollowup(GoldExperienceEntity.State.REKKA3);
      moves.register(MoveClass.SPECIAL3, LIFE_GIVER, GoldExperienceEntity.State.LIFE_GIVER);
      moves.register(MoveClass.ULTIMATE, OVERCLOCK, GoldExperienceEntity.State.OVERCLOCK);
      moves.register(MoveClass.UTILITY, TREE, GoldExperienceEntity.State.TREE);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, GoldExperienceEntity.State.ITEM_TOSS_CHARGE).withFollowup(GoldExperienceEntity.State.ITEM_TOSS);
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      switch (moveClass) {
         case SPECIAL2:
            LivingEntity user = this.getUserOrThrow();
            if (user.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
               return false;
            }

            boolean idling = this.getMoveStun() <= 0;
            if (this.getCurrentMove() != null && this.getCurrentMove().getMoveClass() == MoveClass.SPECIAL2) {
               if (this.getCurrentMove().getFollowup() != null && this.getCurrentMove().hasWindupPassed(this)) {
                  this.setMove(this.getCurrentMove().getFollowup(), (GoldExperienceEntity.State)this.getCurrentMove().getFollowup().getAnimation());
               }
               break;
            }

            if (idling) {
               return this.handleMove(MoveClass.SPECIAL2);
            }

            return false;
         case SPECIAL3:
            if (this.canAttack() && this.hasUser()) {
               LivingEntity geUser = this.getUserOrThrow();
               LifeGiverAttack.LifeGiverType toSummon = LifeGiverAttack.LifeGiverType.SNAKE;
               if (geUser.onGround()) {
                  if (geUser.isShiftKeyDown()) {
                     toSummon = LifeGiverAttack.LifeGiverType.FROG;
                  }
               } else {
                  toSummon = LifeGiverAttack.LifeGiverType.BUTTERFLY;
               }

               LifeGiverAttack.LifeGiverType finalToSummon = toSummon;
               this.getMoveMap().findMoveByType(LifeGiverAttack.class).ifPresent(move -> move.setTypeToSummon(finalToSummon));
               return this.handleMove(MoveClass.SPECIAL3);
            }

            return false;
         case LIGHT:
            if (!this.tryFollowUp(moveClass, MoveClass.LIGHT)) {
               return super.initMove(moveClass);
            }
      }

      return super.initMove(moveClass);
   }

   @Override
   public void queueMove(MoveInputType type) {
      if (this.getState() != GoldExperienceEntity.State.REKKA2 && this.getState() != GoldExperienceEntity.State.REKKA3 || type != MoveInputType.SPECIAL2) {
         super.queueMove(type);
      }
   }

   @Override
   public MoveSelectionResult specificMoveSelectionCriterion(
      AbstractMove<?, ? super GoldExperienceEntity> attack,
      LivingEntity mob,
      LivingEntity target,
      int stunTicks,
      int enemyMoveStun,
      double distance,
      StandEntity<?, ?> enemyStand,
      AbstractMove<?, ?> enemyAttack
   ) {
      if (attack == GoldExperienceEntity.LIFE_GIVER) {
         return mob.getMainHandItem().isEmpty() && mob.getOffhandItem().isEmpty()
            ? MoveSelectionResult.STOP
            : MoveSelectionResult.USE;
      }
      return super.specificMoveSelectionCriterion(attack, mob, target, stunTicks, enemyMoveStun, distance, enemyStand, enemyAttack);
   }

   @Override
   public boolean shouldOffsetHeight() {
      return this.getState() == GoldExperienceEntity.State.LIFE_GIVER ? false : super.shouldOffsetHeight();
   }

   @Override
   public void tick() {
      super.tick();
   }

   @NonNull
   public GoldExperienceEntity getThis() {
      return this;
   }

   protected GoldExperienceEntity.State[] getStateValues() {
      return GoldExperienceEntity.State.values();
   }

   public GoldExperienceEntity.State getBlockState() {
      return GoldExperienceEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<GoldExperienceEntity> {
      IDLE(AzCommand.create("base_controller", "animation.ge.idle", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.ge.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.ge.block", AzPlayBehaviors.LOOP)),
      HEAVY(Attacks.createAnimationCommand("base_controller", "animation.ge.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      UNDERHAND(Attacks.createAnimationCommand("base_controller", "animation.ge.underhand", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.ge.barrage", AzPlayBehaviors.LOOP)),
      HEAL_SELF(Attacks.createAnimationCommand("base_controller", "animation.ge.healself", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      HEAL(Attacks.createAnimationCommand("base_controller", "animation.ge.heal", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      TREE(Attacks.createAnimationCommand("base_controller", "animation.ge.tree", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIFE_GIVER(Attacks.createAnimationCommand("base_controller", "animation.ge.lifegiver", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      REKKA1(Attacks.createAnimationCommand("base_controller", "animation.ge.rekka1", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      REKKA2(Attacks.createAnimationCommand("base_controller", "animation.ge.rekka2", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      REKKA3(Attacks.createAnimationCommand("base_controller", "animation.ge.rekka3", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      SOUL_PUNCH(Attacks.createAnimationCommand("base_controller", "animation.ge.soul_punch", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      OVERCLOCK(Attacks.createAnimationCommand("base_controller", "animation.ge.overclock", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.ge.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(GoldExperienceEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
