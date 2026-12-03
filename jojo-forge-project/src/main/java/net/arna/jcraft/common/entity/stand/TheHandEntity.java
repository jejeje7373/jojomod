package net.arna.jcraft.common.entity.stand;

import it.unimi.dsi.fastutil.ints.IntSet;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.StateContainer;
import net.arna.jcraft.api.attack.MoveMap.Entry;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent.HitAnimation;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.moves.shared.GrabAttack;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleMultiHitAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleUppercutAttack;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.attack.moves.thehand.EraseGroundAttack;
import net.arna.jcraft.common.attack.moves.thehand.EraseSpaceAttack;
import net.arna.jcraft.common.attack.moves.thehand.RageAttack;
import net.arna.jcraft.common.attack.moves.thehand.SimpleEraseAttack;
import net.arna.jcraft.common.attack.moves.thehand.Stomp2Attack;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;

public class TheHandEntity extends StandEntity<TheHandEntity, TheHandEntity.State> {
   public static final MoveSet MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.THE_HAND, TheHandEntity::registerMoves, TheHandEntity.class, TheHandEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.the_hand"))
            .proCount(4)
            .conCount(2)
            .freeSpace(
               Component.literal(
                  "BNBs:\n    -the stand up comedian\n    Light>Barrage>Sweep>cr.M1~M1>Stomp Barrage\n\n    -the st. louis devastator\n    (Sweep>)cr.M1~M1>Barrage>Rage"
               )
            )
            .skinName(Component.literal("Shift"))
            .skinName(Component.literal("Inversion"))
            .skinName(Component.literal("Deletion"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.THE_HAND_SUMMON))
      .build();
   public static final Stomp2Attack CROUCHING_LIGHT_FOLLOWUP = (Stomp2Attack)((Stomp2Attack)((Stomp2Attack)((Stomp2Attack)((Stomp2Attack)((Stomp2Attack)((Stomp2Attack)new Stomp2Attack(
                           0, 13, 20, 0.6F, 6.0F, 15, 1.75F, 0.3F, 0.4F, -0.3F
                        )
                        .withAnim(TheHandEntity.State.CROUCHING_LIGHT_FOLLOWUP))
                     .withImpactSound(JSoundRegistry.IMPACT_1))
                  .withImpactSound(JSoundRegistry.IMPACT_2))
               .withExtraHitBox(0.0, 0.0, 1.0))
            .withHitAnimation(HitAnimation.CRUSH))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Stomp (Second Hit)"), Component.literal("Lifts knocked down enemies off the ground."));
   public static final SimpleAttack CROUCHING_LIGHT = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                     20, 9, 14, 0.5F, 5.0F, 15, 1.5F, 0.25F, 0.4F
                  )
                  .withFollowup(CROUCHING_LIGHT_FOLLOWUP))
               .withImpactSound(JSoundRegistry.IMPACT_1))
            .withHitAnimation(HitAnimation.LOW))
         .withBlockStun(12))
      .withInfo(Component.literal("Stomp"), Component.literal("Relatively quick combo starter.\nShorter range.\nHigh blockstun."));
   public static final SimpleUppercutAttack LIGHT_FOLLOWUP = (SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)new SimpleUppercutAttack(
                        0, 9, 14, 0.75F, 6.0F, 8, 1.6F, 0.3F, -0.1F, 0.3F
                     )
                     .withAnim(TheHandEntity.State.LIGHT_FOLLOWUP))
                  .withImpactSound(JSoundRegistry.IMPACT_1))
               .withBlockStun(4))
            .withExtraHitBox(0.0, 0.0, 1.0))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Gut Punch"), Component.empty());
   public static final SimpleAttack LIGHT = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                        20, 5, 10, 0.75F, 4.0F, 12, 1.5F, 0.25F, -0.1F
                     )
                     .withFollowup(LIGHT_FOLLOWUP))
                  .withCrouchingVariant(CROUCHING_LIGHT))
               .withImpactSound(JSoundRegistry.IMPACT_6))
            .withHitAnimation(HitAnimation.HIGH))
         .noLoopPrevention())
      .withInfo(Component.literal("Punch"), Component.literal("Relatively quick combo starter."));
   public static final KnockdownAttack STOMP_BARRAGE_FINISHER = (KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)new KnockdownAttack(
                     0, 6, 10, 1.0F, 6.0F, 6, 1.75F, 0.5F, 0.3F, 35
                  )
                  .withImpactSound(JSoundRegistry.IMPACT_1))
               .withImpactSound(JSoundRegistry.IMPACT_2))
            .withExtraHitBox(0.0, 0.0, 1.0))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Stomp Barrage (Last Hit)"), Component.literal("Lifts knocked down enemies off the ground."));
   public static final SimpleMultiHitAttack STOMP_BARRAGE = (SimpleMultiHitAttack)((SimpleMultiHitAttack)((SimpleMultiHitAttack)((SimpleMultiHitAttack)new SimpleMultiHitAttack(
                  100, 33, 1.0F, 1.0F, 10, 1.5F, 0.3F, 0.2F, IntSet.of(new int[]{6, 9, 13, 16, 19, 22})
               )
               .withSound(JSoundRegistry.THE_HAND_KICK_BARRAGE))
            .withImpactSound(JSoundRegistry.IMPACT_1))
         .withFinisher(23, STOMP_BARRAGE_FINISHER))
      .withInfo(
         Component.literal("Stomp Barrage"),
         Component.literal("Fast startup, and good advantage on block.\nLast hit knocks down, and cannot be comboed out of with cr.M1")
      );
   public static final MainBarrageAttack BARRAGE = (MainBarrageAttack)((MainBarrageAttack)((MainBarrageAttack)new MainBarrageAttack(
               240, 0, 40, 0.75F, 0.8F, 30, 2.0F, 0.25F, 0.0F, 3, Blocks.DEEPSLATE.defaultDestroyTime()
            )
            .withSound(JSoundRegistry.D4C_BARRAGE))
         .withImpactSound(JSoundRegistry.IMPACT_2))
      .withInfo(Component.literal("Barrage"), Component.literal("fast reliable combo starter/extender, high stun"));
   public static final KnockdownAttack SWEEP = (KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)new KnockdownAttack(
                     0, 13, 18, 1.0F, 9.0F, 15, 1.6F, 0.4F, 0.3F, 35
                  )
                  .withSound(JSoundRegistry.D4C_LIGHT))
               .withAnim(TheHandEntity.State.SWEEP))
            .withImpactSound(JSoundRegistry.IMPACT_1))
         .withHitSpark(JParticleType.HIT_SPARK_3))
      .withInfo(Component.literal("Sweep"), Component.literal("Can be comboed out of with cr.M1~M1>..."));
   public static final SimpleUppercutAttack KICK = (SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)new SimpleUppercutAttack(
                           0, 13, 24, 0.75F, 9.0F, 12, 2.0F, 1.1F, 0.1F, 0.3F
                        )
                        .withSound(JSoundRegistry.D4C_LIGHT))
                     .withCrouchingVariant(SWEEP))
                  .withImpactSound(JSoundRegistry.IMPACT_1))
               .withHitSpark(JParticleType.HIT_SPARK_3))
            .withHyperArmor())
         .withLaunch())
      .withInfo(Component.literal("Home Run!"), Component.literal("Uninterruptible launcher."));
   public static final EraseGroundAttack ERASE_GROUND = (EraseGroundAttack)((EraseGroundAttack)((EraseGroundAttack)((EraseGroundAttack)((EraseGroundAttack)((EraseGroundAttack)new EraseGroundAttack(
                        120, 18, 29, 0.75F, 8.0F, 14, 2.0F, 0.0F, 0.35F
                     )
                     .withSound(JSoundRegistry.THE_HAND_SWIPE))
                  .withAnim(TheHandEntity.State.ERASE_GROUND))
               .withImpactSound(JSoundRegistry.IMPACT_12))
            .withInfo(
               Component.literal("Erase"),
               Component.literal(
                  "§eCan be cancelled back into itself.§r\nTwo points of armor granted by the initial attack.\nErases the ground in front of the user.\nWorks on any non-indestructible block."
               )
            ))
         .withStaticY())
      .withArmor(2);
   public static final SimpleEraseAttack ERASE = (SimpleEraseAttack)((SimpleEraseAttack)((SimpleEraseAttack)((SimpleEraseAttack)((SimpleEraseAttack)((SimpleEraseAttack)new SimpleEraseAttack(
                        120, 18, 29, 0.75F, 8.0F, 14, 2.0F, 0.0F, 0.0F
                     )
                     .withSound(JSoundRegistry.THE_HAND_SWIPE))
                  .withAnim(TheHandEntity.State.ERASE))
               .withCrouchingVariant(ERASE_GROUND))
            .withImpactSound(JSoundRegistry.IMPACT_12))
         .withArmor(2))
      .withInfo(
         Component.literal("Erase"),
         Component.literal("§eCan be cancelled back into itself.§r\nTwo points of armor granted by the initial attack.\nSlow, unblockable attack.")
      );
   public static final SimpleAttack GRAB_HIT = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                  0, 14, 16, 0.75F, 8.0F, 5, 1.75F, 1.5F, 0.0F
               )
               .withImpactSound(JSoundRegistry.IMPACT_1))
            .withLaunch())
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Grab (Hit)"), Component.empty());
   public static final GrabAttack GRAB = (GrabAttack)((GrabAttack)new GrabAttack(
            300, 10, 20, 0.75F, 0.0F, 16, 1.5F, 0.0F, 0.0F, GRAB_HIT, StateContainer.of(TheHandEntity.State.GRAB_HIT)
         )
         .withSound(JSoundRegistry.THE_HAND_GRAB))
      .withInfo(Component.literal("Grab"), Component.literal("unblockable, knocks back"));
   public static final EraseSpaceAttack ERASE_SPACE = (EraseSpaceAttack)((EraseSpaceAttack)((EraseSpaceAttack)((EraseSpaceAttack)new EraseSpaceAttack(
                  300, 12, 20, 0.75F, 4.0F, 6, 2.0F, -0.5F, 0.0F
               )
               .withSound(JSoundRegistry.THE_HAND_SWIPE_QUICK))
            .withAnim(TheHandEntity.State.ERASE_GROUND))
         .withImpactSound(JSoundRegistry.IMPACT_12))
      .withInfo(Component.literal("Erase Space"), Component.literal("Brings any looked at entity.\nIf not looking at anything, will bring you forward."));
   public static final RageAttack RAGE = (RageAttack)((RageAttack)((RageAttack)((RageAttack)new RageAttack(
                  600, 57, 0.75F, 6.0F, 20, 2.0F, 0.2F, 0.0F, IntSet.of(26, 40)
               )
               .withSound(JSoundRegistry.THE_HAND_RAGE))
            .withImpactSound(JSoundRegistry.IMPACT_12))
         .withHyperArmor())
      .withInfo(
         Component.literal("Rage"),
         Component.literal("First two hits are uninterruptible.\nIf the second hit makes contact, The Hand will beat the opponent down.\n")
      );
   public static final TossMove TOSS = (TossMove)new TossMove(0, 1, 1, 0.75F, 0.13F).withAnim(TheHandEntity.State.ITEM_TOSS);
   public static final TossChargeMove TOSS_CHARGE = (TossChargeMove)new TossChargeMove(70, 21, 40, 1.0F, 10).withFollowup(TOSS);

   public TheHandEntity(Level world) {
      super((StandType)JStandTypeRegistry.THE_HAND.get(), world);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.0F, 0.0F, 1.0F), new Vector3f(0.6F, 0.2F, 0.0F), new Vector3f(0.8F, 0.2F, 0.8F), new Vector3f(0.2F, 0.0F, 0.5F)
      };
   }

   private static void registerMoves(MoveMap moves) {
      Entry light = moves.register(MoveClass.LIGHT, LIGHT, TheHandEntity.State.LIGHT);
      light.withFollowup(TheHandEntity.State.LIGHT_FOLLOWUP);
      light.withCrouchingVariant(TheHandEntity.State.CROUCHING_LIGHT).withFollowup(TheHandEntity.State.CROUCHING_LIGHT_FOLLOWUP);
      moves.registerImmediate(MoveClass.HEAVY, KICK, TheHandEntity.State.KICK);
      moves.register(MoveClass.BARRAGE, BARRAGE, TheHandEntity.State.BARRAGE);
      moves.registerImmediate(MoveClass.SPECIAL1, ERASE, TheHandEntity.State.ERASE);
      moves.register(MoveClass.SPECIAL2, STOMP_BARRAGE, TheHandEntity.State.STOMP_BARRAGE);
      moves.registerImmediate(MoveClass.SPECIAL3, GRAB, TheHandEntity.State.GRAB);
      moves.register(MoveClass.ULTIMATE, RAGE, TheHandEntity.State.RAGE);
      moves.register(MoveClass.UTILITY, ERASE_SPACE, TheHandEntity.State.ERASE_SPACE);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, TheHandEntity.State.ITEM_TOSS_CHARGE).withFollowup(TheHandEntity.State.ITEM_TOSS);
   }

   public boolean initMove(MoveClass moveClass) {
      if (this.tryFollowUp(moveClass, MoveClass.LIGHT)) {
         return true;
      } else {
         if (moveClass == MoveClass.SPECIAL1
            && this.getCurrentMove() != null
            && this.getCurrentMove().getMoveClass() == MoveClass.SPECIAL1
            && this.getMoveStun() < 4) {
            AbstractMove repeat = this.getCurrentMove();
            if (repeat != null) {
               this.setMove(repeat, (TheHandEntity.State)repeat.getAnimation());
               return true;
            }
         }

         return super.initMove(moveClass);
      }
   }

   public void queueMove(MoveInputType type) {
      if (type != MoveInputType.SPECIAL1 || this.getCurrentMove() == null || this.getCurrentMove().getMoveClass() != MoveClass.SPECIAL1) {
         super.queueMove(type);
      }
   }

   public boolean shouldOffsetHeight() {
      return this.getState() == TheHandEntity.State.ERASE_GROUND ? false : super.shouldOffsetHeight();
   }

   @NonNull
   public TheHandEntity getThis() {
      return this;
   }

   protected TheHandEntity.State[] getStateValues() {
      return TheHandEntity.State.values();
   }

   public TheHandEntity.State getBlockState() {
      return TheHandEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<TheHandEntity> {
      IDLE(AzCommand.create("base_controller", "animation.the_hand.idle", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.the_hand.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.the_hand.light2", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CROUCHING_LIGHT(Attacks.createAnimationCommand("base_controller", "animation.the_hand.crouching_light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CROUCHING_LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.the_hand.crouching_light2", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.the_hand.block", AzPlayBehaviors.LOOP)),
      KICK(Attacks.createAnimationCommand("base_controller", "animation.the_hand.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.the_hand.barrage", AzPlayBehaviors.LOOP)),
      ERASE(Attacks.createAnimationCommand("base_controller", "animation.the_hand.erase", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ERASE_GROUND(Attacks.createAnimationCommand("base_controller", "animation.the_hand.erase_ground", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ERASE_SPACE(Attacks.createAnimationCommand("base_controller", "animation.the_hand.erase_space", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      SWEEP(Attacks.createAnimationCommand("base_controller", "animation.the_hand.sweep", AzPlayBehaviors.LOOP)),
      GRAB(Attacks.createAnimationCommand("base_controller", "animation.the_hand.grab", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB_HIT(Attacks.createAnimationCommand("base_controller", "animation.the_hand.grab_hit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      STOMP_BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.the_hand.stomp_barrage", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      RAGE(Attacks.createAnimationCommand("base_controller", "animation.the_hand.rage", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      RAGE_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.the_hand.rage_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(TheHandEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
