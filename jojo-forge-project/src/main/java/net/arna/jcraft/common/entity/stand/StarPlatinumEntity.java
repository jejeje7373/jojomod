package net.arna.jcraft.common.entity.stand;

import java.util.function.Supplier;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.StateContainer;
import net.arna.jcraft.api.attack.enums.BlockableType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent.HitAnimation;
import net.arna.jcraft.api.pose.ModifierCondition;
import net.arna.jcraft.api.pose.PoseModifiers;
import net.arna.jcraft.api.pose.modifier.PoseModifierGroup;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.moves.shared.ChargeBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.GrabAttack;
import net.arna.jcraft.common.attack.moves.shared.JumpMove;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleUppercutAttack;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.attack.moves.starplatinum.InhaleAttack;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;

public final class StarPlatinumEntity extends AbstractStarPlatinumEntity<StarPlatinumEntity, StarPlatinumEntity.State> {
   public static final MoveSet MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.STAR_PLATINUM, StarPlatinumEntity::registerMoves, StarPlatinumEntity.class, StarPlatinumEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(225.0F)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.starplatinum"))
            .proCount(3)
            .conCount(3)
            .freeSpace(
               Component.literal(
                  "BNBs:\n~ represents a queued attack\n\n    -the classic\n    Punch>Barrage>Punch>Knee>Advancing Barrage~Star Finger~Star Breaker\n\n    -the rushdown\n    Punch~Punch>dash Barrage>cr.Punch>Star Finger>Knee>Punch>Advancing Barrage>Punch~Punch\n\n    -the blowback\n    Inhale>...>Star Finger>Star Breaker>Barrage>...\n\n    -the poke\n    Star Finger>Knee>Punch>Advancing Barrage~Punch>Barrage>Punch>Star Breaker"
               )
            )
            .skinName(Component.literal("Manga"))
            .skinName(Component.literal("Arcade"))
            .skinName(Component.literal("OVA"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.STAR_PLATINUM_SUMMON))
      .build();
   public static final Supplier POSE = () -> PoseModifierGroup.builder()
         .modifier(
            PoseModifiers.parse("leftArm.xRot = 0;\nleftArm.yRot = -15deg;\nleftArm.zRot = 5deg;\n", new ModifierCondition[]{ModifierCondition.LEFT_ARM_EMPTY})
         )
         .modifier(PoseModifiers.parse("rightArm.zRot = 15deg;\nrightArm.xRot *= 0.5;\n", new ModifierCondition[]{ModifierCondition.RIGHT_ARM_EMPTY}))
         .build();
   public static final SimpleUppercutAttack UPPERCUT = (SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)new SimpleUppercutAttack(
                     20, 8, 14, 0.75F, 6.0F, 20, 1.5F, 0.25F, -0.6F, 0.75F
                  )
                  .withAnim(StarPlatinumEntity.State.UPPERCUT))
               .withImpactSound(JSoundRegistry.IMPACT_1))
            .withExtraHitBox(0.0, 0.35, 1.25))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.translatable("jcraft.starplatinum.crm1"), Component.literal("Slower combo starter, launches vertically, good anti-air."));
   public static final SimpleAttack LIGHT_FOLLOWUP = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                           0, 6, 10, 0.75F, 6.0F, 8, 1.5F, 1.0F, -0.25F
                        )
                        .withAnim(StarPlatinumEntity.State.LIGHT_FOLLOWUP))
                     .withImpactSound(JSoundRegistry.IMPACT_1))
                  .withLaunch())
               .withBlockStun(4))
            .withExtraHitBox(0.0, 0.0, 1.0))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.translatable("jcraft.starplatinum.m1m1"), Component.literal("Quick combo finisher."));
   public static final SimpleAttack LIGHT = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)SimpleAttack.lightAttack(
                  5, 7, 0.75F, 5.0F, 10, 0.2F, -0.1F
               )
               .withFollowup(LIGHT_FOLLOWUP))
            .withCrouchingVariant(UPPERCUT))
         .withImpactSound(JSoundRegistry.IMPACT_1))
      .withInfo(Component.translatable("jcraft.starplatinum.m1"), Component.literal("Quick combo starter."));
   public static final MainBarrageAttack BARRAGE = (MainBarrageAttack)((MainBarrageAttack)new MainBarrageAttack(
            280, 0, 40, 0.75F, 1.0F, 30, 2.0F, 0.25F, 0.0F, 3, Blocks.OBSIDIAN.defaultDestroyTime()
         )
         .withSound(JSoundRegistry.STAR_PLATINUM_BARRAGE))
      .withInfo(Component.translatable("jcraft.generic.barrage"), Component.literal("Fast, reliable combo starter/extender, high stun."));
   public static final KnockdownAttack GRAB_HIT = (KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)new KnockdownAttack(
                     0, 10, 20, 1.0F, 6.0F, 15, 1.75F, 0.4F, 0.0F, 35
                  )
                  .withSound(JSoundRegistry.SPTW_UPPERCUT))
               .withImpactSound(JSoundRegistry.IMPACT_6))
            .withHyperArmor())
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.translatable("jcraft.starplatinum.crsp1hit"), Component.empty());
   public static final GrabAttack GRAB = (GrabAttack)((GrabAttack)((GrabAttack)((GrabAttack)((GrabAttack)new GrabAttack(
                     0, 8, 20, 1.0F, 2.0F, 20, 1.5F, 0.1F, 0.0F, GRAB_HIT, StateContainer.of(StarPlatinumEntity.State.GRAB_HIT), 11, 0.8
                  )
                  .withSound(JSoundRegistry.SPTW_GRAB))
               .withImpactSound(JSoundRegistry.SPTW_GRABHIT))
            .withHitAnimation(null))
         .withBlockableType(BlockableType.BLOCKABLE))
      .withInfo(Component.translatable("jcraft.starplatinum.crsp1"), Component.literal("Blockable grab, knocks down."));
   public static final SimpleAttack STAR_FINGER = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                     0, 12, 20, 0.75F, 5.0F, 30, 1.75F, -0.4F, -0.25F
                  )
                  .withCrouchingVariant(GRAB))
               .withSound(JSoundRegistry.STAR_FINGER))
            .withBlockStun(5))
         .withExtraHitBox(2.0, 0.1, 1.0))
      .withInfo(Component.translatable("jcraft.starplatinum.sp1"), Component.literal("Medium windup combo starter/extender, vacuums on hit, unsafe on block."));
   public static final SimpleUppercutAttack KNEE_UP = (SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)new SimpleUppercutAttack(
                  0, 8, 14, 0.75F, 4.0F, 13, 1.6F, 0.2F, -0.4F, 0.5F
               )
               .withSound(JSoundRegistry.STAR_PLATINUM_KNEE))
            .withImpactSound(JSoundRegistry.IMPACT_6))
         .withHitAnimation(HitAnimation.HIGH))
      .withInfo(Component.translatable("jcraft.starplatinum.airsp2"), Component.literal("Launches upward, larger and higher hitbox, higher stun, less damage."));
   public static final SimpleAttack KNEE = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                     0, 7, 12, 0.9F, 6.0F, 9, 1.5F, 0.3F, 0.0F
                  )
                  .withAerialVariant(KNEE_UP))
               .withSound(JSoundRegistry.STAR_PLATINUM_KNEE))
            .withImpactSound(JSoundRegistry.IMPACT_6))
         .withHitAnimation(HitAnimation.CRUSH))
      .withInfo(Component.translatable("jcraft.starplatinum.sp2"), Component.literal("Fast poke, low stun."));
   public static final ChargeBarrageAttack SHORT_CHARGE_BARRAGE = (ChargeBarrageAttack)((ChargeBarrageAttack)((ChargeBarrageAttack)((ChargeBarrageAttack)new ChargeBarrageAttack(
                  140, 5, 25, 6.0F, 0.6F, 15, 1.5F, 0.1F, 0.0F, 3, true
               )
               .withSound(JSoundRegistry.STAR_PLATINUM_LUNGING_BARRAGE))
            .withShockwaves())
         .withBackstab(false))
      .withInfo(Component.translatable("jcraft.starplatinum.crsp3"), Component.literal("Lasts shorter. Less punishable on whiff."));
   public static final ChargeBarrageAttack CHARGE_BARRAGE = (ChargeBarrageAttack)((ChargeBarrageAttack)((ChargeBarrageAttack)((ChargeBarrageAttack)((ChargeBarrageAttack)new ChargeBarrageAttack(
                     140, 5, 55, 7.0F, 0.6F, 15, 1.5F, 0.1F, 0.0F, 3, false
                  )
                  .withSound(JSoundRegistry.STAR_PLATINUM_ADVANCING_BARRAGE))
               .withShockwaves())
            .withBackstab(false))
         .withCrouchingVariant(SHORT_CHARGE_BARRAGE))
      .withInfo(Component.translatable("jcraft.starplatinum.sp3"), Component.literal("Fast combo starter/extender, medium stun, extremely punishable on whiff."));
   public static final JumpMove JUMP = (JumpMove)new JumpMove(300, 5, 14, 1.0F, 1.5F)
      .withInfo(
         Component.translatable("jcraft.starplatinum.util"),
         Component.literal("Jumps in looked direction with slight upward bias, you must stay on the ground until Star Platinum jumps.")
      );
   public static final TossMove TOSS = (TossMove)new TossMove(0, 1, 1, 0.75F, 0.2F, 0.5F).withAnim(StarPlatinumEntity.State.ITEM_TOSS);
   public static final TossChargeMove TOSS_CHARGE = (TossChargeMove)((TossChargeMove)new TossChargeMove(70, 21, 35, 1.0F, 15).withFollowup(TOSS))
      .withInfo(
         Component.translatable("jcraft.starplatinum.toss"),
         Component.literal("Best throw in the mod. Long minimum windup, high velocity and decent max charge time.")
      );
   public static final InhaleAttack INHALE = (InhaleAttack)new InhaleAttack(800, 5, 5, 1.0F, 80)
      .withInfo(Component.translatable("jcraft.starplatinum.ult"), Component.literal("Vacuums looked entities for 4 seconds."));
   private static final EntityDataAccessor INHALE_TIME = SynchedEntityData.defineId(StarPlatinumEntity.class, EntityDataSerializers.INT);

   public StarPlatinumEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.STAR_PLATINUM.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.8F, 0.5F, 1.0F), new Vector3f(0.6F, 0.2F, 1.0F), new Vector3f(0.2F, 0.8F, 0.6F), new Vector3f(0.1F, 0.3F, 1.0F)
      };
   }

   private static void registerMoves(MoveMap moves) {
      moves.registerImmediate(MoveClass.LIGHT, LIGHT, StarPlatinumEntity.State.PUNCH);
      moves.register(MoveClass.HEAVY, STAR_BREAKER, StarPlatinumEntity.State.HEAVY).withCrouchingVariant(StarPlatinumEntity.State.GROUND_BREAKER);
      moves.register(MoveClass.BARRAGE, BARRAGE, StarPlatinumEntity.State.BARRAGE);
      moves.register(MoveClass.SPECIAL1, STAR_FINGER, StarPlatinumEntity.State.STAR_FINGER).withCrouchingVariant(StarPlatinumEntity.State.GRAB);
      moves.register(MoveClass.SPECIAL2, KNEE, StarPlatinumEntity.State.KNEE).withAerialVariant(StarPlatinumEntity.State.KNEE_UP);
      moves.register(MoveClass.SPECIAL3, CHARGE_BARRAGE, StarPlatinumEntity.State.BARRAGE).withCrouchingVariant(StarPlatinumEntity.State.BARRAGE);
      moves.register(MoveClass.ULTIMATE, INHALE, StarPlatinumEntity.State.INHALE);
      moves.register(MoveClass.UTILITY, JUMP, StarPlatinumEntity.State.JUMP);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, StarPlatinumEntity.State.ITEM_TOSS_CHARGE).withFollowup(StarPlatinumEntity.State.ITEM_TOSS);
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(INHALE_TIME, 0);
   }

   public void setInhaleTime(int time) {
      this.entityData.set(INHALE_TIME, time);
   }

   public int getInhaleTime() {
      return (Integer)this.entityData.get(INHALE_TIME);
   }

   public void tick() {
      super.tick();
      if (this.level().isClientSide) {
         INHALE.tick(this);
      }
   }

   public boolean initMove(MoveClass moveClass) {
      return this.tryFollowUp(moveClass, MoveClass.LIGHT) ? true : super.initMove(moveClass);
   }

   @NonNull
   public StarPlatinumEntity getThis() {
      return this;
   }

   protected StarPlatinumEntity.State[] getStateValues() {
      return StarPlatinumEntity.State.values();
   }

   public StarPlatinumEntity.State getBlockState() {
      return StarPlatinumEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<StarPlatinumEntity> {
      IDLE(AzCommand.create("base_controller", "animation.star_platinum.idle", AzPlayBehaviors.LOOP)),
      INHALE_IDLE(AzCommand.create("base_controller", "animation.star_platinum.inhaleidle", AzPlayBehaviors.LOOP)),
      PUNCH(Attacks.createAnimationCommand("base_controller", "animation.star_platinum.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.star_platinum.block", AzPlayBehaviors.LOOP)),
      HEAVY(Attacks.createAnimationCommand("base_controller", "animation.star_platinum.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GROUND_BREAKER(Attacks.createAnimationCommand("base_controller", "animation.star_platinum.ground_slam", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.star_platinum.barrage", AzPlayBehaviors.LOOP)),
      STAR_FINGER(Attacks.createAnimationCommand("base_controller", "animation.star_platinum.star_finger", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      INHALE(Attacks.createAnimationCommand("base_controller", "animation.star_platinum.inhale", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      KNEE(Attacks.createAnimationCommand("base_controller", "animation.star_platinum.knee", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      KNEE_UP(Attacks.createAnimationCommand("base_controller", "animation.star_platinum.knee_up", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      JUMP(Attacks.createAnimationCommand("base_controller", "animation.star_platinum.jump", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB(Attacks.createAnimationCommand("base_controller", "animation.star_platinum.grab", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB_HIT(Attacks.createAnimationCommand("base_controller", "animation.star_platinum.grabhit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      UPPERCUT(Attacks.createAnimationCommand("base_controller", "animation.star_platinum.uppercut", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.star_platinum.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(StarPlatinumEntity attacker) {
         if (this == IDLE && attacker.getInhaleTime() > 0) {
            INHALE_IDLE.animator.sendForEntity(attacker);
         } else {
            this.animator.sendForEntity(attacker);
         }
      }
   }
}
