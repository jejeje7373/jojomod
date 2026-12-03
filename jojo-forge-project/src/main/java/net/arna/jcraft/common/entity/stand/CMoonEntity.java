package net.arna.jcraft.common.entity.stand;

import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.BlockableType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.component.living.CommonGravityShiftComponent;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.actions.CMoonInversionAction;
import net.arna.jcraft.common.attack.moves.cmoon.CDivekickAttack;
import net.arna.jcraft.common.attack.moves.cmoon.CGroundSlamAttack;
import net.arna.jcraft.common.attack.moves.cmoon.CMoonTossMove;
import net.arna.jcraft.common.attack.moves.cmoon.GravPunchAttack;
import net.arna.jcraft.common.attack.moves.cmoon.GravitationalHopMove;
import net.arna.jcraft.common.attack.moves.cmoon.GravityShiftMove;
import net.arna.jcraft.common.attack.moves.cmoon.GravityShiftPulseMove;
import net.arna.jcraft.common.attack.moves.cmoon.LaunchAttack;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.entity.projectile.BlockProjectile;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;

public class CMoonEntity extends StandEntity<CMoonEntity, CMoonEntity.State> {
   public static final MoveSet<CMoonEntity, CMoonEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.C_MOON, CMoonEntity::registerMoves, CMoonEntity.class, CMoonEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(220.0F)
      .evolution(true)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.cmoon"))
            .proCount(4)
            .conCount(2)
            .freeSpace(
               Component.literal(
                  "Passive: Inversion, all physical hits deal an extra half heart after 2s\n\n    BNBs:\n    -going up?\n    Light>Barrage>jump>Block Launch>Light>Only One Punch>Block Launch (Projectile Hit)>...\n        ...Grav. Hop>Ground Slam\n        ...Gut Punch"
               )
            )
            .skinName(Component.literal("Inversion"))
            .skinName(Component.literal("Gravity"))
            .skinName(Component.literal("Rose"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.CMOON_SUMMON))
      .build();
   public static final int GRAVITY_CHANGE_DURATION = 600;
   public static final SimpleAttack<CMoonEntity> INVERSION_PUNCH = ((SimpleAttack<CMoonEntity>)((SimpleAttack<CMoonEntity>)SimpleAttack.lightAttack(6, 12, 0.75F, 5.0F, 9, 0.5F, -0.1F)
            .withAnim(CMoonEntity.State.INVERSION_PUNCH))
         .withImpactSound(JSoundRegistry.IMPACT_1))
      .withAction(CMoonInversionAction.addInversion(70, 0.5F, true))
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withInfo(Component.literal("Inversion Punch"), Component.literal("Very low stun, inflicts Slowness with a delayed inversion hit."));
   public static final SimpleAttack<CMoonEntity> LIGHT_FOLLOWUP = ((SimpleAttack<CMoonEntity>)((SimpleAttack<CMoonEntity>)((SimpleAttack<CMoonEntity>)((SimpleAttack<CMoonEntity>)((SimpleAttack<CMoonEntity>)new SimpleAttack<>(
                        0, 6, 12, 0.75F, 6.0F, 7, 1.5F, 1.0F, -0.1F
                     )
                     .withAnim(CMoonEntity.State.LIGHT_FOLLOWUP))
                  .withImpactSound(JSoundRegistry.IMPACT_1))
               .withLaunch())
            .withBlockStun(4))
         .withExtraHitBox(0.0, 0.25, 1.0))
      .withAction(CMoonInversionAction.addInversion(40, 0.5F, false))
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withInfo(Component.literal("Punch"), Component.literal("Quick combo finisher."));
   public static final SimpleAttack<CMoonEntity> PUNCH = SimpleAttack.<CMoonEntity>lightAttack(5, 7, 0.75F, 5.0F, 10, 0.2F, -0.1F)
      .withFollowup(LIGHT_FOLLOWUP)
      .withCrouchingVariant(INVERSION_PUNCH)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withAction(CMoonInversionAction.addInversion(40, 0.5F, false))
      .withInfo(Component.literal("Punch"), Component.literal("Quick combo starter."));
   public static final MainBarrageAttack<CMoonEntity> BARRAGE = ((MainBarrageAttack<CMoonEntity>)((MainBarrageAttack<CMoonEntity>)new MainBarrageAttack<>(
               280, 0, 40, 0.75F, 0.75F, 20, 2.0F, 0.25F, 0.0F, 4, Blocks.OBSIDIAN.defaultDestroyTime()
            )
            .withSound(JSoundRegistry.CMOON_BARRAGE))
         .withImpactSound(JSoundRegistry.IMPACT_3))
      .withAction(CMoonInversionAction.addInversion(40, 0.25F, false))
      .withInfo(Component.literal("Barrage"), Component.literal("Fast reliable combo starter/extender, medium stun."));
   public static final CDivekickAttack DIVEKICK = new CDivekickAttack(100, 9, 18, 7.0F, 8.0F, 20, 2.0F, 0.3F, 0.3F)
      .withSound(JSoundRegistry.CMOON_BLOCKHALT)
      .withImpactSound(JSoundRegistry.TW_KICK_HIT)
      .withAction(CMoonInversionAction.addInversion(40, 0.5F, false))
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withStaticY()
      .withInfo(Component.literal("Diving Strike"), Component.literal("User hovers, and C-Moon crashes downwards. Use when above the enemy."));
   public static final SimpleAttack<CMoonEntity> GUT_PUNCH = ((SimpleAttack<CMoonEntity>)((SimpleAttack<CMoonEntity>)new SimpleAttack<>(0, 19, 30, 1.0F, 8.0F, 10, 2.0F, 1.5F, 0.0F)
            .withSound(JSoundRegistry.CMOON_DONUT))
         .withImpactSound(JSoundRegistry.TW_KICK_HIT))
      .withAction(CMoonInversionAction.addInversion(40, 0.5F, false))
      .withHitSpark(JParticleType.HIT_SPARK_3)
      .withHyperArmor()
      .withLaunch()
      .withExtraHitBox(0.0, 0.25, 1.25)
      .withCrouchingVariant(DIVEKICK)
      .withInfo(Component.literal("Gut Punch"), Component.literal("Slow, uninterruptible combo finisher."));
   public static final LaunchAttack<CMoonEntity> LAUNCH_3 = ((LaunchAttack<CMoonEntity>)((LaunchAttack<CMoonEntity>)new LaunchAttack<>(100, 14, 24, 0.75F, 6.0F, 19, 1.85F, 1.3F, 0.3F, 3)
            .withSound(JSoundRegistry.CMOON_GROUNDSHOOT))
         .withImpactSound(JSoundRegistry.IMPACT_5))
      .withAction(CMoonInversionAction.addInversion(40, 0.5F, false))
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withLaunch()
      .withInfo(Component.literal("Triplet Block Launch"), Component.literal("Lifts a 3 blocks from the ground and launches them at a delay.\n"));
   public static final LaunchAttack<CMoonEntity> LAUNCH = ((LaunchAttack<CMoonEntity>)((LaunchAttack<CMoonEntity>)new LaunchAttack<>(60, 14, 21, 0.75F, 5.0F, 19, 1.75F, 0.9F, 0.3F, 1)
            .withSound(JSoundRegistry.CMOON_GROUNDSHOOT))
         .withImpactSound(JSoundRegistry.IMPACT_5))
      .withAction(CMoonInversionAction.addInversion(40, 0.5F, false))
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.LOW)
      .withCrouchingVariant(LAUNCH_3)
      .withInfo(
         Component.literal("Block Launch"),
         Component.literal("Lifts a block from the ground and launches it at a delay.\nUse crouching Utility to reset this delay.\n")
      );
   public static final GravPunchAttack<CMoonEntity> GRAV_PUNCH = ((GravPunchAttack<CMoonEntity>)((GravPunchAttack<CMoonEntity>)new GravPunchAttack<>(
               300, 20, 32, 1.0F, 8.0F, 45, 1.75F, 0.35F, -0.3F
            )
            .withSound(JSoundRegistry.CMOON_GRAV_PUNCH))
         .withImpactSound(JSoundRegistry.CMOON_GRAV_PUNCH_HIT))
      .withAction(CMoonInversionAction.addInversion(40, 0.5F, false))
      .withHyperArmor()
      .withBlockableType(BlockableType.NON_BLOCKABLE_EFFECTS_ONLY)
      .withExtraHitBox(1.0)
      .withInfo(Component.literal("Only One Punch"), Component.literal("inverts enemy gravity and floats on hit (3s), high stun"));
   public static final CGroundSlamAttack<CMoonEntity> GROUND_SLAM = ((CGroundSlamAttack<CMoonEntity>)((CGroundSlamAttack<CMoonEntity>)new CGroundSlamAttack<>(
               18, 10, 18, 1.0F, 7.0F, 17, 2.0F, 0.2F, 0.7F
            )
            .withSound(JSoundRegistry.CMOON_GROUNDSLAM))
         .withImpactSound(JSoundRegistry.IMPACT_10))
      .withAction(CMoonInversionAction.addInversion(40, 0.5F, false))
      .withBlockableType(BlockableType.NON_BLOCKABLE_EFFECTS_ONLY)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withStaticY()
      .withInfo(
         Component.literal("Ground Slam"),
         Component.literal("Launches downwards, combo starter/extender, launches upwards if it hits while user is crouching.")
      );
   public static final GravityShiftMove<CMoonEntity> GRAV_SHIFT = (GravityShiftMove<CMoonEntity>)((GravityShiftMove<CMoonEntity>)new GravityShiftMove<>(1400, 20, 32, 1.0F)
         .withSound(JSoundRegistry.CMOON_GRAVSHIFT))
      .withInfo(
         Component.literal("Gravity Shift Radial"),
         Component.literal(
            "Repulses or attracts entities within 64 meters.\nLasts 10 seconds.\nSwap between attraction/repulsion by pressing ultimate again."
         )
      );
   public static final GravityShiftPulseMove<CMoonEntity> GRAV_SHIFT_PULSE = new GravityShiftPulseMove<CMoonEntity>(1400, 20, 32, 1.0F, 16)
      .withCrouchingVariant(GRAV_SHIFT)
      .withSound(JSoundRegistry.CMOON_GRAVSHIFT_DIRECTIONAL)
      .withInfo(
         Component.literal("Gravity Shift Directional"),
         Component.literal(
            "Changes the gravitational direction of entities within 16m to the direction the user is looking in.\nLasts 30 seconds.\nAll affected entities cannot take fall damage.\nAffected entities lose the gravity shift if they move 100m away from the user.\n"
         )
      );
   public static final GravitationalHopMove<CMoonEntity> GRAVITATIONAL_HOP = (GravitationalHopMove<CMoonEntity>)new GravitationalHopMove<>(280, 200, 60)
      .withInfo(
         Component.literal("Gravitational Hop/Local Gravity Change"),
         Component.literal("If used mid air, jumps up and grants 2s slow falling, otherwise changes your gravitational direction.")
      );
   public static final CMoonTossMove<CMoonEntity> TOSS = (CMoonTossMove<CMoonEntity>)new CMoonTossMove<>(0, 1, 1, 0.75F).withAnim(CMoonEntity.State.ITEM_TOSS);
   public static final TossChargeMove<CMoonEntity> TOSS_CHARGE = new TossChargeMove<CMoonEntity>(70, 61, 60, 1.0F, 10).withFollowup(TOSS);
   private final List<CMoonEntity.Inversion> inversions = new ArrayList<>();

   public CMoonEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.C_MOON.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.4F, 1.0F, 0.6F), new Vector3f(1.0F, 0.4F, 0.6F), new Vector3f(0.4F, 0.8F, 1.0F), new Vector3f(1.0F, 0.2F, 0.6F)
      };
   }

   public void addInversion(LivingEntity target, int time, float damage, boolean slow) {
      this.inversions.add(new CMoonEntity.Inversion(time, damage, target, slow));
   }

   private static void registerMoves(MoveMap<CMoonEntity, CMoonEntity.State> moves) {
      moves.registerImmediate(MoveClass.LIGHT, PUNCH, CMoonEntity.State.LIGHT);
      moves.register(MoveClass.HEAVY, GUT_PUNCH, CMoonEntity.State.DONUT).withCrouchingVariant(CMoonEntity.State.DIVEKICK);
      moves.register(MoveClass.BARRAGE, BARRAGE, CMoonEntity.State.BARRAGE);
      moves.register(MoveClass.SPECIAL1, GRAV_PUNCH, CMoonEntity.State.GRAV_PUNCH);
      moves.register(MoveClass.SPECIAL2, LAUNCH, CMoonEntity.State.GROUND_SHOOT).withCrouchingVariant(CMoonEntity.State.GROUND_SHOOT_HEAVY);
      moves.register(MoveClass.SPECIAL3, GROUND_SLAM, CMoonEntity.State.GROUND_SLAM);
      moves.register(MoveClass.ULTIMATE, GRAV_SHIFT_PULSE, CMoonEntity.State.DIRECTIONAL_SHIFT).withCrouchingVariant(CMoonEntity.State.GRAV_SHIFT);
      moves.register(MoveClass.UTILITY, GRAVITATIONAL_HOP);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, CMoonEntity.State.ITEM_TOSS_CHARGE).withFollowup(CMoonEntity.State.ITEM_TOSS);
   }

   @Override
   public boolean shouldOffsetHeight() {
      CMoonEntity.State state = this.getState();
      return state != CMoonEntity.State.GROUND_SLAM
            && state != CMoonEntity.State.GROUND_SHOOT
            && state != CMoonEntity.State.DIVEKICK
            && state != CMoonEntity.State.DIVEKICK_HIT
         ? super.shouldOffsetHeight()
         : false;
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      switch (moveClass) {
         case ULTIMATE:
            CommonGravityShiftComponent shiftComponent = JComponentPlatformUtils.getGravityShift(this.getUserOrThrow());
            if (shiftComponent.isActive()) {
               shiftComponent.swapRadialType();
               return true;
            }

            return super.initMove(moveClass);
         case LIGHT:
            if (!this.tryFollowUp(moveClass, MoveClass.LIGHT)) {
               return super.initMove(moveClass);
            }

            return true;
         case UTILITY:
            if (this.hasUser() && this.getUserOrThrow().isShiftKeyDown()) {
               for (BlockProjectile blockProjectile : this.level()
                  .getEntitiesOfClass(BlockProjectile.class, this.getBoundingBox().inflate(16.0), p -> p.isAlive() && p.getMaster() == this.getUser())) {
                  blockProjectile.markRefresh();
               }

               return true;
            } else {
               return super.initMove(moveClass);
            }
         default:
            return super.initMove(moveClass);
      }
   }

   @Override
   public void standBlock() {
      LivingEntity user = this.getUser();
      if (user != null) {
         for (Projectile projectile : this.level().getEntitiesOfClass(Projectile.class, this.getBoundingBox().inflate(0.75), EntitySelector.ENTITY_STILL_ALIVE)) {
            if (projectile.getOwner() != user) {
               projectile.setDeltaMovement(projectile.position().subtract(this.position()).normalize());
               projectile.hurtMarked = true;
            }
         }

         JCraft.stun(user, 2, 2);
         user.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 10, 2, false, false));
      }
   }

   @Override
   public void tick() {
      super.tick();
      if (!this.level().isClientSide()) {
         LivingEntity user = this.getUserOrThrow();

         for (int i = 0; i < this.inversions.size(); i++) {
            CMoonEntity.Inversion inversion = this.inversions.get(i);
            int time = inversion.getTime();
            inversion.setTime(time - 1);
            if (time < 1) {
               LivingEntity entity = inversion.getEntity();
               Attacks.damage(this, inversion.getDamage(), this.level().damageSources().mobAttack(user), entity);
               this.inversions.remove(i);
               if (inversion.doSlow) {
                  entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1, true, false));
               }

               i--;
            }
         }
      }
   }

   @NonNull
   public CMoonEntity getThis() {
      return this;
   }

   protected CMoonEntity.State[] getStateValues() {
      return CMoonEntity.State.values();
   }

   public CMoonEntity.State getBlockState() {
      return CMoonEntity.State.BLOCK;
   }

   private static class Inversion {
      private int time;
      private float damage;
      private LivingEntity entity;
      private boolean doSlow = false;

      private Inversion(int time, float damage, LivingEntity entity) {
         this.time = time;
         this.damage = damage;
         this.entity = entity;
      }

      private Inversion(int time, float damage, LivingEntity entity, boolean doSlow) {
         this.time = time;
         this.damage = damage;
         this.entity = entity;
         this.doSlow = doSlow;
      }

      public int getTime() {
         return this.time;
      }

      public float getDamage() {
         return this.damage;
      }

      public LivingEntity getEntity() {
         return this.entity;
      }

      public boolean isDoSlow() {
         return this.doSlow;
      }

      public void setTime(int time) {
         this.time = time;
      }

      public void setDamage(float damage) {
         this.damage = damage;
      }

      public void setEntity(LivingEntity entity) {
         this.entity = entity;
      }

      public void setDoSlow(boolean doSlow) {
         this.doSlow = doSlow;
      }

      @Override
      public boolean equals(Object o) {
         if (o == this) {
            return true;
         } else if (!(o instanceof CMoonEntity.Inversion other)) {
            return false;
         } else if (!other.canEqual(this)) {
            return false;
         } else if (this.getTime() != other.getTime()) {
            return false;
         } else if (Float.compare(this.getDamage(), other.getDamage()) != 0) {
            return false;
         } else if (this.isDoSlow() != other.isDoSlow()) {
            return false;
         } else {
            Object this$entity = this.getEntity();
            Object other$entity = other.getEntity();
            return this$entity == null ? other$entity == null : this$entity.equals(other$entity);
         }
      }

      protected boolean canEqual(Object other) {
         return other instanceof CMoonEntity.Inversion;
      }

      @Override
      public int hashCode() {
         int PRIME = 59;
         int result = 1;
         result = result * 59 + this.getTime();
         result = result * 59 + Float.floatToIntBits(this.getDamage());
         result = result * 59 + (this.isDoSlow() ? 79 : 97);
         Object $entity = this.getEntity();
         return result * 59 + ($entity == null ? 43 : $entity.hashCode());
      }

      @Override
      public String toString() {
         return "CMoonEntity.Inversion(time="
            + this.getTime()
            + ", damage="
            + this.getDamage()
            + ", entity="
            + this.getEntity()
            + ", doSlow="
            + this.isDoSlow()
            + ")";
      }
   }

   public static enum State implements StandAnimationState<CMoonEntity> {
      IDLE(AzCommand.create("base_controller", "animation.cmoon.idle", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.cmoon.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.cmoon.block", AzPlayBehaviors.LOOP)),
      DONUT(Attacks.createAnimationCommand("base_controller", "animation.cmoon.donut", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.cmoon.barrage", AzPlayBehaviors.LOOP)),
      GRAV_PUNCH(Attacks.createAnimationCommand("base_controller", "animation.cmoon.gravpunch", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GROUND_SLAM(Attacks.createAnimationCommand("base_controller", "animation.cmoon.groundslam", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GROUND_SHOOT(Attacks.createAnimationCommand("base_controller", "animation.cmoon.groundshoot", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GROUND_SHOOT_HEAVY(Attacks.createAnimationCommand("base_controller", "animation.cmoon.groundshoot_heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAV_SHIFT(Attacks.createAnimationCommand("base_controller", "animation.cmoon.gravshift", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      DIRECTIONAL_SHIFT(Attacks.createAnimationCommand("base_controller", "animation.cmoon.directionalshift", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      INVERSION_PUNCH(Attacks.createAnimationCommand("base_controller", "animation.cmoon.inversionpunch", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.cmoon.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      DIVEKICK(Attacks.createAnimationCommand("base_controller", "animation.cmoon.divekick", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      DIVEKICK_HIT(Attacks.createAnimationCommand("base_controller", "animation.cmoon.divekick_hit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(CMoonEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
