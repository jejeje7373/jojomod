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
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.moves.purplehaze.BackhandAttack;
import net.arna.jcraft.common.attack.moves.purplehaze.PHRekkaAttack;
import net.arna.jcraft.common.attack.moves.purplehaze.distortion.DistortionMove;
import net.arna.jcraft.common.attack.moves.shared.GrabAttack;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.PilotModeMove;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleMultiHitAttack;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

public final class PurpleHazeDistortionEntity extends AbstractPurpleHazeEntity<PurpleHazeDistortionEntity, PurpleHazeDistortionEntity.State> {
   public static final MoveSet MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.PURPLE_HAZE_DISTORTION,
      PurpleHazeDistortionEntity::registerMoves,
      PurpleHazeDistortionEntity.class,
      PurpleHazeDistortionEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(225.0F)
      .evolution(true)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.purple_haze_distortion"))
            .proCount(3)
            .conCount(3)
            .freeSpace(
               Component.literal(
                  "PASSIVE: 66% resistance to Purple Haze effect\n\nBNBs:\nLight > Rekka1~Rekka2 > crouching Light > Barrage >...\n    ...crouching Light~Light\n    ...Ground Slam\n    ...Light > Grab"
               )
            )
            .skinName(Component.literal("Black Knight"))
            .skinName(Component.literal("Vintage"))
            .skinName(Component.literal("Reversal"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.PH_SUMMON))
      .build();
   @NonNull
   private static final KnockdownAttack CROUCHING_LIGHT_FOLLOWUP_ATTACK = (KnockdownAttack)BACKHAND_FOLLOWUP.copy()
      .withAnim(PurpleHazeDistortionEntity.State.BACKHAND_FOLLOWUP);
   @NonNull
   private static final BackhandAttack CROUCHING_LIGHT_ATTACK = (BackhandAttack)BACKHAND.copy().withFollowup(CROUCHING_LIGHT_FOLLOWUP_ATTACK);
   @NonNull
   private static final SimpleAttack LIGHT_FOLLOWUP_ATTACK = (SimpleAttack)LIGHT_FOLLOWUP.copy().withAnim(PurpleHazeDistortionEntity.State.LIGHT_FOLLOWUP);
   @NonNull
   private static final SimpleAttack LIGHT_ATTACK = (SimpleAttack)((SimpleAttack)LIGHT.copy().withFollowup(LIGHT_FOLLOWUP_ATTACK))
      .withCrouchingVariant(CROUCHING_LIGHT_ATTACK);
   @NonNull
   private static final KnockdownAttack REKKA_3 = (KnockdownAttack)REKKA3.copy().withAnim(PurpleHazeDistortionEntity.State.REKKA3);
   @NonNull
   private static final SimpleAttack REKKA_2 = (SimpleAttack)((SimpleAttack)REKKA2.copy().withAnim(PurpleHazeDistortionEntity.State.REKKA2))
      .withFollowup(REKKA_3);
   @NonNull
   private static final PHRekkaAttack REKKA_1 = (PHRekkaAttack)((PHRekkaAttack)REKKA1.copy().withAnim(PurpleHazeDistortionEntity.State.REKKA1))
      .withFollowup(REKKA_2);
   public static final PilotModeMove PILOT_MODE = (PilotModeMove)new PilotModeMove(20)
      .withInfo(Component.literal("Pilot Mode"), Component.literal("5m range"));
   public static final DistortionMove DISTORTION = (DistortionMove)((DistortionMove)new DistortionMove(20).withCrouchingVariant(PILOT_MODE))
      .withInfo(
         Component.literal("Distortion"),
         Component.literal(
            "Toggles virus effects between:\nHarming - standard effect, deals damage over time\nNullifying - removes status effects\nDebilitating - gives blindness and slowness"
         )
      );
   public static final SimpleAttack GRAB_HIT_FINAL = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                  0, 27, 34, 0.75F, 4.0F, 8, 2.0F, 1.25F, 0.0F
               )
               .withImpactSound(JSoundRegistry.IMPACT_1))
            .withHitSpark(JParticleType.HIT_SPARK_2))
         .withLaunch())
      .withInfo(Component.literal("Grab (Final Hit)"), Component.empty());
   public static final SimpleMultiHitAttack GRAB_HIT = (SimpleMultiHitAttack)((SimpleMultiHitAttack)((SimpleMultiHitAttack)((SimpleMultiHitAttack)new SimpleMultiHitAttack(
                  0, 34, 0.75F, 1.0F, 10, 2.0F, 0.0F, 0.0F, IntSet.of(new int[]{6, 8, 10, 12, 14, 16, 18})
               )
               .withImpactSound(JSoundRegistry.IMPACT_1))
            .withStunType(StunType.UNBURSTABLE))
         .withFinisher(19, GRAB_HIT_FINAL))
      .withInfo(Component.literal("Grab (Final Hit)"), Component.empty());
   public static final GrabAttack GRAB = (GrabAttack)((GrabAttack)((GrabAttack)((GrabAttack)new GrabAttack(
                  280, 12, 24, 0.75F, 0.0F, 45, 1.5F, 0.0F, 0.0F, GRAB_HIT, StateContainer.of(PurpleHazeDistortionEntity.State.GRAB_HIT), 25, 1.0
               )
               .withCrouchingVariant(GROUND_SLAM))
            .withSound(JSoundRegistry.D4C_THROW))
         .withImpactSound(JSoundRegistry.PH_GRAB_HIT))
      .withInfo(Component.literal("Grab"), Component.literal("unblockable, combo finisher"));
   public static final TossMove TOSS = (TossMove)new TossMove(0, 1, 1, 0.75F).withAnim(PurpleHazeDistortionEntity.State.ITEM_TOSS);
   public static final TossChargeMove TOSS_CHARGE = (TossChargeMove)new TossChargeMove(70, 61, 60, 1.0F, 10).withFollowup(TOSS);

   public PurpleHazeDistortionEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.PURPLE_HAZE_DISTORTION.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.8F, 0.2F, 1.0F), new Vector3f(1.0F, 0.2F, 0.6F), new Vector3f(0.2F, 0.8F, 0.6F), new Vector3f(1.0F, 0.3F, 0.5F)
      };
   }

   private static void registerMoves(MoveMap moves) {
      Entry light = moves.register(MoveClass.LIGHT, LIGHT_ATTACK, PurpleHazeDistortionEntity.State.PUNCH);
      light.withFollowup(PurpleHazeDistortionEntity.State.LIGHT_FOLLOWUP);
      light.withCrouchingVariant(PurpleHazeDistortionEntity.State.BACKHAND).withFollowup(PurpleHazeDistortionEntity.State.BACKHAND_FOLLOWUP);
      moves.register(MoveClass.BARRAGE, BARRAGE, PurpleHazeDistortionEntity.State.BARRAGE);
      moves.register(MoveClass.HEAVY, HEAVY, PurpleHazeDistortionEntity.State.HEAVY);
      moves.register(MoveClass.SPECIAL1, LAUNCH_CAPSULE, PurpleHazeDistortionEntity.State.LAUNCH)
         .withCrouchingVariant(PurpleHazeDistortionEntity.State.LAUNCH2);
      moves.register(MoveClass.SPECIAL2, REKKA_1, PurpleHazeDistortionEntity.State.REKKA1)
         .withFollowup(PurpleHazeDistortionEntity.State.REKKA2)
         .withFollowup(PurpleHazeDistortionEntity.State.REKKA3);
      moves.register(MoveClass.SPECIAL3, GRAB, PurpleHazeDistortionEntity.State.GRAB).withCrouchingVariant(PurpleHazeDistortionEntity.State.GROUND_SLAM);
      moves.register(MoveClass.ULTIMATE, FULL_RELEASE, PurpleHazeDistortionEntity.State.FULL_RELEASE);
      moves.register(MoveClass.UTILITY, DISTORTION).withCrouchingVariant(CooldownType.UTILITY, null);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, PurpleHazeDistortionEntity.State.ITEM_TOSS_CHARGE).withFollowup(PurpleHazeDistortionEntity.State.ITEM_TOSS);
   }

   protected void tickRemoteState(double f, double s, boolean dashing) {
      LivingEntity user = this.getUserOrThrow();
      if (this.getMoveStun() <= 0 && JUtils.canAct(user)) {
         if (f == 0.0) {
            if (s > 0.0) {
               this.setStateNoReset(this.onGround() ? PurpleHazeDistortionEntity.State.RIGHT : PurpleHazeDistortionEntity.State.RIGHT_DASH);
            } else if (s < 0.0) {
               this.setStateNoReset(this.onGround() ? PurpleHazeDistortionEntity.State.LEFT : PurpleHazeDistortionEntity.State.LEFT_DASH);
            } else {
               this.setStateNoReset(PurpleHazeDistortionEntity.State.IDLE);
            }
         } else {
            if (f < 0.0) {
               this.setStateNoReset(this.onGround() ? PurpleHazeDistortionEntity.State.BACKWARD : PurpleHazeDistortionEntity.State.BACKWARD_DASH);
            }

            if (f > 0.0) {
               this.setStateNoReset(this.onGround() ? PurpleHazeDistortionEntity.State.FORWARD : PurpleHazeDistortionEntity.State.FORWARD_DASH);
            }
         }
      }
   }

   @NonNull
   public PurpleHazeDistortionEntity getThis() {
      return this;
   }

   protected PurpleHazeDistortionEntity.State[] getStateValues() {
      return PurpleHazeDistortionEntity.State.values();
   }

   public PurpleHazeDistortionEntity.State getBlockState() {
      return PurpleHazeDistortionEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<PurpleHazeDistortionEntity> {
      IDLE(AzCommand.create("base_controller", "animation.purple_haze.idle", AzPlayBehaviors.LOOP)),
      PUNCH(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.purple_haze.block", AzPlayBehaviors.LOOP)),
      HEAVY(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      FULL_RELEASE(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.full_release", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GROUND_SLAM(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.ground_slam", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.barrage", AzPlayBehaviors.LOOP)),
      LAUNCH(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.launch", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LAUNCH2(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.launch2", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      REKKA1(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.rekka1", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      REKKA2(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.rekka2", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      REKKA3(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.rekka3", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.grab", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB_HIT(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.grab_hit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BACKHAND(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.backhand", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BACKHAND_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.backhand_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      FORWARD(AzCommand.create("base_controller", "animation.purple_haze.forw", AzPlayBehaviors.LOOP)),
      BACKWARD(AzCommand.create("base_controller", "animation.purple_haze.back", AzPlayBehaviors.LOOP)),
      LEFT(AzCommand.create("base_controller", "animation.purple_haze.left", AzPlayBehaviors.LOOP)),
      RIGHT(AzCommand.create("base_controller", "animation.purple_haze.right", AzPlayBehaviors.LOOP)),
      FORWARD_DASH(AzCommand.create("base_controller", "animation.purple_haze.fdash", AzPlayBehaviors.LOOP)),
      BACKWARD_DASH(AzCommand.create("base_controller", "animation.purple_haze.bdash", AzPlayBehaviors.LOOP)),
      LEFT_DASH(AzCommand.create("base_controller", "animation.purple_haze.ldash", AzPlayBehaviors.LOOP)),
      RIGHT_DASH(AzCommand.create("base_controller", "animation.purple_haze.rdash", AzPlayBehaviors.LOOP)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(PurpleHazeDistortionEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
