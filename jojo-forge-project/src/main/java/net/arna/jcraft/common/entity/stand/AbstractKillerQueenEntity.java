package net.arna.jcraft.common.entity.stand;

import java.util.function.Supplier;
import net.arna.jcraft.api.MoveSelectionResult;
import net.arna.jcraft.api.attack.enums.BlockableType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.pose.ModifierCondition;
import net.arna.jcraft.api.pose.PoseModifiers;
import net.arna.jcraft.api.pose.modifier.IPoseModifier;
import net.arna.jcraft.api.pose.modifier.PoseModifierGroup;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.attack.moves.killerqueen.BombPlantAttack;
import net.arna.jcraft.common.attack.moves.killerqueen.ExplosiveDashAttack;
import net.arna.jcraft.common.attack.moves.killerqueen.KQDetonateAttack;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public abstract sealed class AbstractKillerQueenEntity<E extends AbstractKillerQueenEntity<E, S>, S extends Enum<S> & StandAnimationState<E>>
   extends StandEntity<E, S>
   permits KillerQueenEntity,
   KQBTDEntity {
   public static final Supplier<IPoseModifier> POSE = () -> PoseModifierGroup.builder()
         .modifier(
            PoseModifierGroup.builder()
               .condition(ModifierCondition.USER_NOT_MOVING)
               .modifier(PoseModifiers.parse("leftArm.yRot += 15deg;\nleftArm.xRot -= 15deg;\nleftArm.zRot += 45deg;\n", ModifierCondition.LEFT_ARM_EMPTY))
               .modifier(PoseModifiers.parse("rightArm.yRot -= 15deg;\nrightArm.xRot -= 15deg;\nrightArm.zRot -= 45deg;\n", ModifierCondition.RIGHT_ARM_EMPTY))
               .build()
         )
         .modifier(PoseModifiers.parse("body.xRot -= 5deg;\nleftLeg.z -= 1;\nrightLeg.z -= 1;\n"))
         .build();
   public static final SimpleAttack<AbstractKillerQueenEntity<?, ?>> LOW = (SimpleAttack<AbstractKillerQueenEntity<?, ?>>)((SimpleAttack)new SimpleAttack(
            0, 8, 13, 0.85F, 4.0F, 10, 1.5F, 0.25F, 0.1F
         )
         .withImpactSound(JSoundRegistry.IMPACT_1))
      .withInfo(Component.literal("Low Punch"), Component.literal("frametrap tool, low stun"));
   public static final SimpleAttack<AbstractKillerQueenEntity<?, ?>> LIGHT_FOLLOWUP = (SimpleAttack<AbstractKillerQueenEntity<?, ?>>)((SimpleAttack)((SimpleAttack)new SimpleAttack(
               0, 6, 13, 0.8F, 3.0F, 20, 1.5F, 0.5F, 0.1F
            )
            .withImpactSound(JSoundRegistry.IMPACT_1))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Second Punch"), Component.literal("frametrap tool"));
   public static final KQDetonateAttack<AbstractKillerQueenEntity<?, ?>> DETONATE = (KQDetonateAttack<AbstractKillerQueenEntity<?, ?>>)new KQDetonateAttack(
         20, 5, 6, 1.0F
      )
      .withInfo(Component.literal("Detonate"), Component.literal("tiny windup, move queueing is disabled while Detonate is active"));
   public static final SimpleAttack<AbstractKillerQueenEntity<?, ?>> LIGHT = ((SimpleAttack<AbstractKillerQueenEntity<?, ?>>)((SimpleAttack<AbstractKillerQueenEntity<?, ?>>)new SimpleAttack<>(
               25, 6, 10, 0.75F, 3.0F, 10, 1.5F, 0.25F, 0.1F
            )
            .noLoopPrevention())
         .withImpactSound(JSoundRegistry.IMPACT_6))
      .withCrouchingVariant(DETONATE)
      .withInfo(Component.literal("Punch"), Component.literal("combo starter, decent speed, has two followups"));
   public static final MainBarrageAttack<AbstractKillerQueenEntity<?, ?>> BARRAGE = (MainBarrageAttack<AbstractKillerQueenEntity<?, ?>>)((MainBarrageAttack)((MainBarrageAttack)new MainBarrageAttack(
               240, 0, 40, 0.75F, 1.0F, 20, 2.0F, 0.1F, 0.0F, 3, Blocks.DEEPSLATE.defaultDestroyTime()
            )
            .withSound(JSoundRegistry.KQ_BARRAGE))
         .withImpactSound(JSoundRegistry.IMPACT_4))
      .withInfo(Component.literal("Barrage"), Component.literal("fast reliable combo starter/extender, medium stun"));
   public static final BombPlantAttack<AbstractKillerQueenEntity<?, ?>> BOMB_PLANT = (BombPlantAttack<AbstractKillerQueenEntity<?, ?>>)((BombPlantAttack)((BombPlantAttack)new BombPlantAttack(
               140, 12, 20, 1.0F, 9, 1.5F, 0.0F
            )
            .withBlockableType(BlockableType.NON_BLOCKABLE_EFFECTS_ONLY))
         .withBlockStun(8))
      .withInfo(Component.literal("Bomb Plant"), Component.literal("crouch to plant on the ground below you, stealthily"));
   public static final ExplosiveDashAttack<AbstractKillerQueenEntity<?, ?>> EXPLOSIVE_DASH = (ExplosiveDashAttack<AbstractKillerQueenEntity<?, ?>>)new ExplosiveDashAttack(
         240
      )
      .withInfo(Component.literal("Explosive Dash"), Component.literal("instantly boosts the user in the aimed direction"));
   protected ItemEntity coin;

   protected AbstractKillerQueenEntity(StandType type, Level worldIn) {
      super(type, worldIn);
   }

   protected void detonate() {
      if (this.canAttack()) {
         this.setMove(DETONATE, this.getDetonateState());
         this.playSound((SoundEvent)JSoundRegistry.KQ_DETONATE.get(), 1.0F, 1.0F);
      }
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      LivingEntity user = this.getUserOrThrow();
      switch (moveClass) {
         case LIGHT:
            boolean idling = this.getMoveStun() <= 0;
            if (this.getCurrentMove() != null && this.getCurrentMove().getFollowup() != null) {
               if (this.getMoveStun() < this.getCurrentMove().getWindupPoint()) {
                  if (user.isShiftKeyDown()) {
                     this.detonate();
                  } else {
                     AbstractMove<?, ? super E> followup = this.getCurrentMove().getFollowup();
                     this.setMove(followup, (S)followup.getAnimation());
                  }
               }
            } else if (idling) {
               if (!user.isShiftKeyDown()) {
                  return super.initMove(MoveClass.LIGHT);
               }

               this.detonate();
            }

            return true;
         case SPECIAL1:
            CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(user);
            if (user.isCrouching() && cooldowns.getCooldown(CooldownType.STAND_SP1) <= 0) {
               BlockPos standingOn = user.blockPosition().relative(GravityChangerAPI.getGravityDirection(user));
               if (!this.level().getBlockState(standingOn).isAir()) {
                  JComponentPlatformUtils.getBombTracker(user).getMainBomb().setBomb(standingOn);
                  cooldowns.setCooldown(CooldownType.STAND_SP1, BOMB_PLANT.getCooldown());
               }

               return true;
            }

            return this.handleMove(MoveClass.SPECIAL1);
         default:
            return super.initMove(moveClass);
      }
   }

   @Override
   public void desummon() {
      if (this.coin != null) {
         this.coin.discard();
      }

      super.desummon();
   }

   @Override
   public MoveSelectionResult specificMoveSelectionCriterion(
      AbstractMove<?, ? super E> attack,
      LivingEntity mob,
      LivingEntity target,
      int stunTicks,
      int enemyMoveStun,
      double distance,
      StandEntity<?, ?> enemyStand,
      AbstractMove<?, ?> enemyAttack
   ) {
      return enemyStand != null && enemyStand.blocking
         ? MoveSelectionResult.STOP
         : super.specificMoveSelectionCriterion(attack, mob, target, stunTicks, enemyMoveStun, distance, enemyStand, enemyAttack);
   }

   @Override
   public void tick() {
      super.tick();
      if (this.hasUser() && this.getCurrentMove() instanceof KQDetonateAttack) {
         this.queuedMove = null;
      }
   }

   protected abstract S getDetonateState();
}
