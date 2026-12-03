package net.arna.jcraft.common.entity.stand;

import it.unimi.dsi.fastutil.ints.IntSet;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.attack.moves.purplehaze.BackhandAttack;
import net.arna.jcraft.common.attack.moves.purplehaze.FullReleaseAttack;
import net.arna.jcraft.common.attack.moves.purplehaze.LaunchCapsuleAttack;
import net.arna.jcraft.common.attack.moves.purplehaze.LaunchCapsulesAttack;
import net.arna.jcraft.common.attack.moves.purplehaze.PHGroundSlamAttack;
import net.arna.jcraft.common.attack.moves.purplehaze.PHRekkaAttack;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.effects.PurpleInfectionEffect;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public abstract sealed class AbstractPurpleHazeEntity<E extends AbstractPurpleHazeEntity<E, S>, S extends Enum<S> & StandAnimationState<E>>
   extends StandEntity<E, S>
   permits PurpleHazeDistortionEntity,
   PurpleHazeEntity {
   @NonNull
   protected AbstractPurpleHazeEntity.PoisonType poisonType = AbstractPurpleHazeEntity.PoisonType.HARMING;
   public static final EntityDataAccessor<Integer> POISON_TYPE = SynchedEntityData.defineId(AbstractPurpleHazeEntity.class, EntityDataSerializers.INT);
   public static final KnockdownAttack<AbstractPurpleHazeEntity<?, ?>> BACKHAND_FOLLOWUP = (KnockdownAttack<AbstractPurpleHazeEntity<?, ?>>)((KnockdownAttack)((KnockdownAttack)new KnockdownAttack(
               0, 13, 20, 0.75F, 6.0F, 13, 1.75F, 0.5F, 0.35F, 25
            )
            .withImpactSound(JSoundRegistry.IMPACT_2))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Hammerfist"), Component.literal("1s knockdown"));
   public static final BackhandAttack<AbstractPurpleHazeEntity<?, ?>> BACKHAND = new BackhandAttack<AbstractPurpleHazeEntity<?, ?>>(
         14, 6, 14, 0.75F, 6.0F, 20, 1.5F, 0.25F, -0.6F, 0.5F
      )
      .withFollowup(BACKHAND_FOLLOWUP)
      .withImpactSound(JSoundRegistry.IMPACT_4)
      .withExtraHitBox(0.0, 0.35, 1.25)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withInfo(Component.literal("Backhand"), Component.literal("launches vertically, infects (3s) on hit"));
   public static final SimpleAttack<AbstractPurpleHazeEntity<?, ?>> LIGHT_FOLLOWUP = (SimpleAttack<AbstractPurpleHazeEntity<?, ?>>)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                  0, 9, 20, 0.75F, 6.0F, 13, 1.6F, 1.25F, -0.1F
               )
               .withImpactSound(JSoundRegistry.IMPACT_1))
            .withHitSpark(JParticleType.HIT_SPARK_2))
         .withLaunch())
      .withInfo(Component.literal("Kick"), Component.literal("fast combo finisher"));
   public static final SimpleAttack<AbstractPurpleHazeEntity<?, ?>> LIGHT = ((SimpleAttack<AbstractPurpleHazeEntity<?, ?>>)new SimpleAttack<>(15, 6, 9, 0.75F, 5.0F, 11, 1.5F, 0.25F, 0.1F)
         .withImpactSound(JSoundRegistry.IMPACT_1))
      .withFollowup(LIGHT_FOLLOWUP)
      .withCrouchingVariant(BACKHAND)
      .noLoopPrevention()
      .withInfo(Component.literal("Punch"), Component.literal("fast combo starter"));
   public static final SimpleAttack<AbstractPurpleHazeEntity<?, ?>> HEAVY = (SimpleAttack<AbstractPurpleHazeEntity<?, ?>>)((SimpleAttack)((SimpleAttack)new SimpleAttack(
               20, 10, 20, 0.75F, 7.0F, 14, 2.0F, 1.25F, -0.1F
            )
            .withImpactSound(JSoundRegistry.IMPACT_1))
         .withLaunch())
      .withInfo(Component.literal("Uppercut"), Component.literal("launcher"));
   public static final MainBarrageAttack<AbstractPurpleHazeEntity<?, ?>> BARRAGE = (MainBarrageAttack<AbstractPurpleHazeEntity<?, ?>>)((MainBarrageAttack)new MainBarrageAttack(
            280, 0, 40, 0.75F, 1.0F, 30, 2.0F, 0.25F, 0.0F, 3, Blocks.DEEPSLATE.defaultDestroyTime()
         )
         .withSound(JSoundRegistry.PH_BARRAGE))
      .withInfo(Component.literal("Barrage"), Component.literal("fast reliable combo starter/extender, high stun"));
   public static final LaunchCapsulesAttack<AbstractPurpleHazeEntity<?, ?>> LAUNCH_CAPSULES = (LaunchCapsulesAttack<AbstractPurpleHazeEntity<?, ?>>)((LaunchCapsulesAttack)new LaunchCapsulesAttack(
            120, 9, 18, 0.75F
         )
         .withSound(JSoundRegistry.PH_CAPSULE2))
      .withInfo(Component.literal("Triple Capsule Launch"), Component.literal("launches 3 capsules close by"));
   public static final LaunchCapsuleAttack<AbstractPurpleHazeEntity<?, ?>> LAUNCH_CAPSULE = ((LaunchCapsuleAttack<AbstractPurpleHazeEntity<?, ?>>)new LaunchCapsuleAttack<>(120, 7, 14, 0.75F)
         .withSound(JSoundRegistry.PH_CAPSULE1))
      .withCrouchingVariant(LAUNCH_CAPSULES)
      .withInfo(Component.literal("Capsule Launch"), Component.literal("launches a single, fast capsule at the aimed location"));
   public static final FullReleaseAttack<AbstractPurpleHazeEntity<?, ?>> FULL_RELEASE = (FullReleaseAttack<AbstractPurpleHazeEntity<?, ?>>)((FullReleaseAttack)((FullReleaseAttack)((FullReleaseAttack)((FullReleaseAttack)new FullReleaseAttack(
                     600, 30, 0.75F, 3.0F, 11, 1.75F, 0.45F, 0.2F, IntSet.of(14, 24)
                  )
                  .withSound(JSoundRegistry.PH_ULTIMATE))
               .withHitSpark(JParticleType.HIT_SPARK_1))
            .withHitAnimation(CommonHitPropertyComponent.HitAnimation.LOW))
         .withHyperArmor())
      .withInfo(Component.literal("Full Release"), Component.literal("launches 2 sets of 3 capsules in a hexagonal pattern, uninterruptable"));
   public static final KnockdownAttack<AbstractPurpleHazeEntity<?, ?>> REKKA3 = (KnockdownAttack<AbstractPurpleHazeEntity<?, ?>>)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)new KnockdownAttack(
                     0, 10, 20, 1.0F, 5.0F, 15, 2.0F, 0.75F, 0.3F, 55
                  )
                  .withSound(JSoundRegistry.PH_REKKA3))
               .withLaunch())
            .withImpactSound(JSoundRegistry.IMPACT_1))
         .withBlockStun(8))
      .withInfo(Component.literal("Rekka (Final Hit)"), Component.literal("knockdown, low blockstun"));
   public static final SimpleAttack<AbstractPurpleHazeEntity<?, ?>> REKKA2 = (SimpleAttack<AbstractPurpleHazeEntity<?, ?>>)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                  0, 9, 18, 1.0F, 4.0F, 16, 1.75F, 0.5F, 0.0F
               )
               .withSound(JSoundRegistry.PH_REKKA2))
            .withImpactSound(JSoundRegistry.IMPACT_1))
         .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH))
      .withInfo(Component.literal("Rekka (2nd Hit)"), Component.literal("links into Light"));
   public static final PHRekkaAttack<AbstractPurpleHazeEntity<?, ?>> REKKA1 = (PHRekkaAttack<AbstractPurpleHazeEntity<?, ?>>)((PHRekkaAttack)((PHRekkaAttack)((PHRekkaAttack)((PHRekkaAttack)((PHRekkaAttack)new PHRekkaAttack(
                        100, 7, 14, 1.0F, 4.0F, 15, 1.5F, 0.5F, 0.0F
                     )
                     .withSound(JSoundRegistry.PH_REKKA1))
                  .withImpactSound(JSoundRegistry.IMPACT_1))
               .withExtraHitBox(1.5))
            .withHitAnimation(CommonHitPropertyComponent.HitAnimation.HIGH))
         .withMobilityType(MobilityType.DASH))
      .withInfo(
         Component.literal("Rekka Series"),
         Component.literal("A set of three attacks, which cancel into each other during recovery.\nLast hit knocks down for 2.5s")
      );
   public static final PHGroundSlamAttack<AbstractPurpleHazeEntity<?, ?>> GROUND_SLAM = (PHGroundSlamAttack<AbstractPurpleHazeEntity<?, ?>>)((PHGroundSlamAttack)((PHGroundSlamAttack)((PHGroundSlamAttack)((PHGroundSlamAttack)new PHGroundSlamAttack(
                     120, 10, 18, 0.75F, 6.0F, 10, 1.75F, 0.3F, 0.3F
                  )
                  .withSound(JSoundRegistry.PH_GROUNDSLAM))
               .withImpactSound(JSoundRegistry.IMPACT_1))
            .withHitSpark(JParticleType.HIT_SPARK_2))
         .withHitAnimation(CommonHitPropertyComponent.HitAnimation.LOW))
      .withInfo(Component.literal("Ground Slam"), Component.literal("places down a Purple Haze cloud"));

   protected AbstractPurpleHazeEntity(StandType type, Level worldIn) {
      super(type, worldIn);
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      if (this.tryFollowUp(moveClass, MoveClass.LIGHT)) {
         return true;
      } else if (moveClass == MoveClass.SPECIAL2) {
         LivingEntity user = this.getUserOrThrow();
         if (user.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
            return false;
         } else {
            AbstractMove<?, ? super E> move = this.getCurrentMove();
            boolean idling = this.getMoveStun() <= 0;
            if (move != null && move.getMoveClass() == MoveClass.SPECIAL2) {
               if (move.getFollowup() != null && move.hasWindupPassed(this)) {
                  this.setMove(move.getFollowup(), (S)move.getFollowup().getAnimation());
               }

               return true;
            } else {
               return idling ? this.handleMove(MoveClass.SPECIAL2) : false;
            }
         }
      } else {
         return super.handleMove(moveClass);
      }
   }

   @Override
   public void tick() {
      super.tick();
      this.idleOverride = this.isRemote();
      if (this.isRemoteAndControllable()) {
         if (this.level().isClientSide()) {
            JCraft.getClientEntityHandler().purpleHazeRemoteClientTick(this);
         } else {
            double f = this.getRemoteForwardInput();
            double s = this.getRemoteSideInput();
            boolean jump = this.getRemoteJumpInput();
            this.tickRemoteMovement(f, s, jump);
            this.tickRemoteState(f, s, this.onGround());
         }
      }
   }

   @Override
   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(POISON_TYPE, AbstractPurpleHazeEntity.PoisonType.HARMING.ordinal());
   }

   public int getSyncedPoisonType() {
      return (Integer)this.entityData.get(POISON_TYPE);
   }

   public void nextPoisonType() {
      int next = this.poisonType.ordinal() + 1;
      AbstractPurpleHazeEntity.PoisonType[] vals = AbstractPurpleHazeEntity.PoisonType.values();
      this.poisonType = vals[next % vals.length];
      this.entityData.set(POISON_TYPE, this.poisonType.ordinal());
   }

   protected abstract void tickRemoteState(double var1, double var3, boolean var5);

   public void tickRemoteMovement(double f, double s, boolean jump) {
      Vec3 pos = this.position();
      if (this.lastRemoteInputTime - this.tickCount > 2) {
         this.updateRemoteInputs(0, 0, false, false);
      }

      Vec3 rotVec = this.getLookAngle();
      double dragMult = this.getMoveStun() > 0 ? 0.2 : 0.4;
      double moveSpeed = 0.24;
      boolean onGround = this.onGround();
      boolean climbing = this.getFeetBlockState().getTags().anyMatch(tag -> tag == BlockTags.CLIMBABLE);
      boolean swimming = !this.level().getFluidState(this.blockPosition()).isEmpty();
      if (climbing || swimming) {
         dragMult *= 0.5;
      }

      if ((climbing || swimming) && jump) {
         this.push(0.0, 0.1, 0.0);
      } else if (onGround) {
         if (jump) {
            this.push(0.0, 0.75, 0.0);
            this.setRemoteJumpInput(false);
         }
      } else {
         moveSpeed = 0.024;
         dragMult = 0.4;
      }

      this.remoteSpeed = this.remoteSpeed.add(rotVec.scale(f * moveSpeed)).add(rotVec.yRot(1.5707963F).scale(s * moveSpeed));
      this.remoteSpeed = this.remoteSpeed.scale(dragMult);
      Vec3 userPos = this.getUserOrThrow().position();
      if (pos.add(this.remoteSpeed).distanceToSqr(userPos) > 25.0) {
         this.remoteSpeed = userPos.subtract(pos).scale(0.05);
      }

      if (f == 0.0 && s == 0.0 && !jump) {
         this.push(-this.getDeltaMovement().x * 0.4, -this.getDeltaMovement().y * 0.4, -this.getDeltaMovement().z * 0.4);
      }

      this.push(this.remoteSpeed.x, this.remoteSpeed.y, this.remoteSpeed.z);
      this.hurtMarked = true;
   }

   public static void infect(LivingEntity target, int ticks, @Nullable LivingEntity user) {
      PurpleInfectionEffect.trackInfector(target, user);
      infect(target, ticks, (MobEffect)JStatusRegistry.PHPOISON.get());
   }

   public static void infect(LivingEntity target, int ticks, MobEffect effect) {
      MobEffectInstance instance = target.getEffect(effect);
      if (instance != null) {
         target.addEffect(new MobEffectInstance(effect, instance.getDuration() + ticks, 2));
      } else {
         target.addEffect(new MobEffectInstance(effect, ticks, 2));
      }
   }

   @NonNull
   public AbstractPurpleHazeEntity.PoisonType getPoisonType() {
      return this.poisonType;
   }

   public static enum PoisonType {
      HARMING,
      NULLIFYING,
      DEBILITATING;
   }
}
