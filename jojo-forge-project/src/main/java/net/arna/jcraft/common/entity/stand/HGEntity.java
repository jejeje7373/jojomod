package net.arna.jcraft.common.entity.stand;

import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.List;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.moves.hierophantgreen.EmeraldSplashAttack;
import net.arna.jcraft.common.attack.moves.hierophantgreen.NetSetMove;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.PilotModeMove;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleHoldableMove;
import net.arna.jcraft.common.attack.moves.shared.SimpleMultiHitAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleUppercutAttack;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.entity.projectile.HGNetEntity;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.IOwnable;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class HGEntity extends StandEntity<HGEntity, HGEntity.State> {
   public static final MoveSet<HGEntity, HGEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.HIEROPHANT_GREEN, HGEntity::registerMoves, HGEntity.class, HGEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(220.0F)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.hierophant_green"))
            .proCount(3)
            .conCount(2)
            .freeSpace(
               Component.literal(
                  "BNBs:\n    -the calamari\n    Light>Barrage>Net Set>delay.Emerald Splash>crouch.Emerald Splash>\n    ...Extend>crouch.Light~Light\n    ...Sendoff"
               )
            )
            .skinName(Component.literal("Cold"))
            .skinName(Component.literal("Burning"))
            .skinName(Component.literal("Seaside"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.HG_SUMMON))
      .build();
   public static final SimpleUppercutAttack<HGEntity> AIR_LIGHT = (SimpleUppercutAttack<HGEntity>)((SimpleUppercutAttack<HGEntity>)((SimpleUppercutAttack<HGEntity>)new SimpleUppercutAttack<>(
               0, 7, 14, 0.75F, 5.0F, 15, 1.5F, 0.4F, -0.3F, 0.4F
            )
            .withAnim(HGEntity.State.AIR_LIGHT))
         .withImpactSound(JSoundRegistry.IMPACT_3))
      .withInfo(Component.literal("Backward Flip Kick"), Component.literal("launches up"));
   public static final KnockdownAttack<HGEntity> CROUCHING_LIGHT_FOLLOWUP = (KnockdownAttack<HGEntity>)((KnockdownAttack<HGEntity>)((KnockdownAttack<HGEntity>)((KnockdownAttack<HGEntity>)((KnockdownAttack<HGEntity>)new KnockdownAttack<>(
                     0, 9, 16, 0.75F, 6.0F, 13, 1.75F, 0.75F, 0.4F, 35
                  )
                  .withSound(JSoundRegistry.HG_CROUCH_LIGHT))
               .withAnim(HGEntity.State.CROUCHING_LIGHT_FOLLOWUP))
            .withImpactSound(JSoundRegistry.IMPACT_1))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Sweep"), Component.literal("1.5s knockdown"));
   public static final SimpleAttack<HGEntity> CROUCHING_LIGHT = ((SimpleAttack<HGEntity>)SimpleAttack.lightAttack(7, 11, 0.75F, 5.0F, 12, 0.15F, 0.3F)
         .withAnim(HGEntity.State.CROUCHING_LIGHT))
      .withFollowup(CROUCHING_LIGHT_FOLLOWUP)
      .withImpactSound(JSoundRegistry.IMPACT_4)
      .withInfo(Component.literal("Low Punch"), Component.literal("quick combo starter"));
   public static final SimpleUppercutAttack<HGEntity> LIGHT_FOLLOWUP = (SimpleUppercutAttack<HGEntity>)((SimpleUppercutAttack<HGEntity>)((SimpleUppercutAttack<HGEntity>)((SimpleUppercutAttack<HGEntity>)((SimpleUppercutAttack<HGEntity>)((SimpleUppercutAttack<HGEntity>)new SimpleUppercutAttack<>(
                        0, 10, 15, 0.75F, 6.0F, 13, 1.75F, 0.5F, -0.2F, 0.4F
                     )
                     .withSound(JSoundRegistry.HG_LIGHT_FOLLOWUP))
                  .withAnim(HGEntity.State.LIGHT_FOLLOWUP))
               .withImpactSound(JSoundRegistry.IMPACT_3))
            .withBlockStun(4))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Uppercut"), Component.literal("reset tool, combos back into light"));
   public static final SimpleAttack<HGEntity> LIGHT = SimpleAttack.<HGEntity>lightAttack(7, 9, 0.75F, 5.0F, 10, 0.15F, 0.2F)
      .withFollowup(LIGHT_FOLLOWUP)
      .withCrouchingVariant(CROUCHING_LIGHT)
      .withAerialVariant(AIR_LIGHT)
      .withImpactSound(JSoundRegistry.IMPACT_4)
      .withInfo(Component.literal("Punch"), Component.literal("quick combo starter"));
   public static final SimpleAttack<HGEntity> SENDOFF = (SimpleAttack<HGEntity>)((SimpleAttack<HGEntity>)((SimpleAttack<HGEntity>)((SimpleAttack<HGEntity>)((SimpleAttack<HGEntity>)((SimpleAttack<HGEntity>)((SimpleAttack<HGEntity>)((SimpleAttack<HGEntity>)new SimpleAttack<>(
                              0, 11, 20, 1.0F, 8.0F, 16, 2.0F, 1.5F, 0.0F
                           )
                           .withSound(JSoundRegistry.WS_DONUT))
                        .withImpactSound(JSoundRegistry.IMPACT_1))
                     .withHitSpark(JParticleType.HIT_SPARK_3))
                  .withLaunch())
               .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH))
            .withArmor(1))
         .withBlockStun(8))
      .withInfo(Component.literal("Sendoff"), Component.literal("uninterruptible launcher"));
   public static final SimpleMultiHitAttack<HGEntity> BARRAGE = (SimpleMultiHitAttack<HGEntity>)((SimpleMultiHitAttack<HGEntity>)((SimpleMultiHitAttack<HGEntity>)new SimpleMultiHitAttack<>(
               200, 28, 1.0F, 2.0F, 20, 2.0F, 0.3F, 0.25F, IntSet.of(new int[]{3, 9, 15, 17, 25})
            )
            .withSound(JSoundRegistry.HG_BARRAGE))
         .withImpactSound(JSoundRegistry.IMPACT_3))
      .withInfo(Component.literal("Barrage"), Component.literal("fast reliable combo starter/extender, medium stun"));
   public static final SimpleAttack<HGEntity> EXTEND_FORWARD_SECOND = (SimpleAttack<HGEntity>)((SimpleAttack<HGEntity>)((SimpleAttack<HGEntity>)((SimpleAttack<HGEntity>)new SimpleAttack<>(
                  0, 13, 21, 1.0F, 5.0F, 16, 0.0F, 0.4F, 0.0F
               )
               .withHitAnimation(CommonHitPropertyComponent.HitAnimation.LOW))
            .withExtraHitBox(2.5, -0.5, 1.5))
         .withExtraHitBox(3.5, -0.6, 1.5))
      .withInfo(Component.literal("Extend (Forward, Second Hit)"), Component.empty());
   public static final SimpleAttack<HGEntity> EXTEND_FORWARD = ((SimpleAttack<HGEntity>)((SimpleAttack<HGEntity>)((SimpleAttack<HGEntity>)new SimpleAttack<>(
                  0, 10, 21, 1.0F, 5.0F, 15, 1.5F, 0.7F, 0.2F
               )
               .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH))
            .withSound(JSoundRegistry.HG_EXTEND))
         .withExtraHitBox(2.0, -0.1, 1.5))
      .withFinisher(12, EXTEND_FORWARD_SECOND)
      .withInfo(Component.literal("Extend (Forward)"), Component.literal("Hierophant extends its arm forward in a far-reaching attack"));
   public static final SimpleAttack<HGEntity> EXTEND_UP_SECOND = (SimpleAttack<HGEntity>)((SimpleAttack<HGEntity>)((SimpleAttack<HGEntity>)((SimpleAttack<HGEntity>)new SimpleAttack<>(
                  0, 13, 21, 1.0F, 5.0F, 16, 0.0F, 0.4F, 0.0F
               )
               .withHitAnimation(CommonHitPropertyComponent.HitAnimation.HIGH))
            .withExtraHitBox(2.0, 0.5, 1.5))
         .withExtraHitBox(3.0, 0.75, 1.5))
      .withInfo(Component.literal("Extend (Upward, Second Hit)"), Component.empty());
   public static final SimpleAttack<HGEntity> EXTEND_UP = new SimpleAttack<HGEntity>(0, 10, 21, 1.0F, 5.0F, 15, 1.5F, 0.7F, -0.2F)
      .withCrouchingVariant(EXTEND_FORWARD)
      .withSound(JSoundRegistry.HG_EXTEND)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withExtraHitBox(2.0, 0.1, 1.5)
      .withFinisher(12, EXTEND_UP_SECOND)
      .withInfo(Component.literal("Extend (Upward)"), Component.literal("Hierophant extends its arm upward in a far-reaching attack"));
   public static final EmeraldSplashAttack<HGEntity> EMERALD_SPLASH = (EmeraldSplashAttack<HGEntity>)((EmeraldSplashAttack<HGEntity>)new EmeraldSplashAttack<>(
            0, 12, 1.0F, 0.0F, 0, 0.0F, 0.0F, IntSet.of(1, 3, 5), 1.5F, false
         )
         .withSound(JSoundRegistry.HG_SPLASH))
      .withInfo(Component.literal("Emerald Splash (Fire)"), Component.empty());
   public static final SimpleHoldableMove<HGEntity> EMERALD_CHARGE = new SimpleHoldableMove<HGEntity>(100, 0, 40, 1.0F, 7)
      .withFollowup(EMERALD_SPLASH)
      .withInfo(
         Component.literal("Emerald Splash"),
         Component.literal("Fires 3 bursts of emeralds at the opponent.\nBursts contain 3-6 emeralds depending on how long you hold.")
      );
   public static final NetSetMove<HGEntity> NET_SET = (NetSetMove<HGEntity>)((NetSetMove<HGEntity>)new NetSetMove<>(200, 9, 15, 1.0F).withSound(JSoundRegistry.HG_NET_SET))
      .withInfo(
         Component.literal("Tentacle Place"),
         Component.literal(
            "Places a Hierophant Tentacle at Hierophant's feet.\nTentacles automatically grasp anything that touches them that isn't the user (10s cooldown).\nUse crouching Emerald Splash to fire from the Tentacles remotely.\nTentacles cannot fire if grabbing.\n"
         )
      );
   public static final PilotModeMove<HGEntity> PILOT_MODE = (PilotModeMove<HGEntity>)new PilotModeMove<>(20)
      .withInfo(Component.literal("Pilot Mode"), Component.empty());
   public static final EmeraldSplashAttack<HGEntity> EMERALD_SUPER = (EmeraldSplashAttack<HGEntity>)((EmeraldSplashAttack<HGEntity>)new EmeraldSplashAttack<>(
            500, 40, 1.0F, 0.0F, 0, 0.0F, 0.0F, IntSet.of(new int[]{12, 14, 16, 18, 20, 22, 24, 26, 28, 30, 32}), 2.0F, true
         )
         .withReflect()
         .withSound(JSoundRegistry.HG_SPLASH))
      .withInfo(
         Component.literal("All-Consuming Emerald Splash"),
         Component.literal(
            "Fires a long, oppressive stream of emeralds at the opponent.\nThese emeralds may bounce off walls up to 5 times.\nNearby Tentacles will do the same, but immediately start wilting after use.\n"
         )
      );
   public static final TossMove<HGEntity> TOSS = (TossMove<HGEntity>)new TossMove<>(0, 1, 1, 0.75F).withAnim(HGEntity.State.ITEM_TOSS);
   public static final TossChargeMove<HGEntity> TOSS_CHARGE = new TossChargeMove<HGEntity>(70, 61, 60, 1.0F, 10).withFollowup(TOSS);

   public HGEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.HIEROPHANT_GREEN.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.2F, 0.9F, 0.2F), new Vector3f(0.2F, 0.2F, 0.9F), new Vector3f(0.4F, 0.4F, 0.5F), new Vector3f(1.0F, 0.65F, 0.44F)
      };
   }

   private static void registerMoves(MoveMap<HGEntity, HGEntity.State> moves) {
      MoveMap.Entry<HGEntity, HGEntity.State> light = moves.register(MoveClass.LIGHT, LIGHT, HGEntity.State.LIGHT);
      light.withFollowup(HGEntity.State.LIGHT_FOLLOWUP);
      MoveMap.Entry<HGEntity, HGEntity.State> crouchingLight = light.withCrouchingVariant(HGEntity.State.CROUCHING_LIGHT);
      crouchingLight.withFollowup(HGEntity.State.CROUCHING_LIGHT_FOLLOWUP);
      light.withAerialVariant(HGEntity.State.AIR_LIGHT);
      moves.register(MoveClass.HEAVY, SENDOFF, HGEntity.State.SENDOFF);
      moves.register(MoveClass.BARRAGE, BARRAGE, HGEntity.State.BARRAGE);
      moves.register(MoveClass.SPECIAL1, EMERALD_CHARGE, HGEntity.State.EMERALD_CHARGE).withFollowup(HGEntity.State.EMERALD_SPLASH);
      moves.register(MoveClass.SPECIAL2, EXTEND_UP, HGEntity.State.EXTEND_UP).withCrouchingVariant(HGEntity.State.EXTEND_FORWARD);
      moves.register(MoveClass.SPECIAL3, NET_SET, HGEntity.State.NET_SET);
      moves.register(MoveClass.ULTIMATE, EMERALD_SUPER, HGEntity.State.EMERALD_SUPER);
      moves.register(MoveClass.UTILITY, PILOT_MODE);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, HGEntity.State.ITEM_TOSS_CHARGE).withFollowup(HGEntity.State.ITEM_TOSS);
   }

   private void fireNearbyNets(@NonNull LivingEntity user, boolean isSuper) {
      if (user == null) {
         throw new NullPointerException("user is marked non-null but is null");
      } else {
         List<HGNetEntity> nets = this.level().getEntitiesOfClass(HGNetEntity.class, this.getBoundingBox().inflate(64.0), EntitySelector.NO_CREATIVE_OR_SPECTATOR);
         LivingEntity shooter = (LivingEntity)(this.isRemote() ? this : user);
         Vec3 heightOffset = GravityChangerAPI.getEyeOffset(shooter).scale(0.5);
         Vec3 eyePos = shooter.position().add(heightOffset);
         if (!nets.isEmpty()) {
            Vec3 pos = JUtils.raycastAll(shooter, eyePos, eyePos.add(user.getLookAngle().scale(96.0)), Fluid.NONE, entity -> {
               if (entity instanceof IOwnable ownable && ownable.getMaster() == user) {
                  return false;
               }

               return true;
            }).getLocation();

            for (HGNetEntity net : nets) {
               if (net.getMaster() == user) {
                  net.tryFireAt(pos, isSuper);
               }
            }
         }
      }
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      LivingEntity user = this.getUserOrThrow();
      if (this.tryFollowUp(moveClass, MoveClass.LIGHT)) {
         return true;
      } else if (moveClass == MoveClass.SPECIAL1 && user.isShiftKeyDown()) {
         if (!JUtils.canAct(user)) {
            return false;
         } else {
            this.fireNearbyNets(user, false);
            return true;
         }
      } else if (moveClass == MoveClass.ULTIMATE) {
         if (super.initMove(MoveClass.ULTIMATE)) {
            this.fireNearbyNets(user, true);
            return true;
         } else {
            return false;
         }
      } else {
         return super.initMove(moveClass);
      }
   }

   @Override
   public void togglePilotMode() {
      this.setRemote(!this.isRemote());
      this.switchMoveSet(MOVE_SET.getName());
   }

   @Override
   public double getEngagementDistance() {
      return 64.0;
   }

   @Override
   public void tick() {
      super.tick();
      boolean isRemote = this.isRemote();
      this.idleOverride = isRemote;
      this.setNoGravity(isRemote);
      if (isRemote) {
         if (this.level().isClientSide) {
            JCraft.getClientEntityHandler().hierophantGreenRemoteClientTick(this);
         } else {
            double f = this.getRemoteForwardInput();
            double s = this.getRemoteSideInput();
            this.tickRemoteMovement(f, s, this.getRemoteJumpInput(), this.getRemoteSneakInput());
            if (this.getMoveStun() <= 0) {
               if (f == 0.0) {
                  if (s > 0.0) {
                     this.setStateNoReset(HGEntity.State.RIGHT);
                  } else if (s < 0.0) {
                     this.setStateNoReset(HGEntity.State.LEFT);
                  } else {
                     this.setStateNoReset(HGEntity.State.IDLE);
                  }
               } else {
                  if (f < 0.0) {
                     this.setStateNoReset(HGEntity.State.BACKWARD);
                  }

                  if (f > 0.0) {
                     this.setStateNoReset(HGEntity.State.FORWARD);
                  }
               }
            }
         }
      }
   }

   public void tickRemoteMovement(double f, double s, boolean jump, boolean sneak) {
      this.resetFallDistance();
      Vec3 pos = this.position();
      if (this.lastRemoteInputTime - this.tickCount > 2) {
         this.updateRemoteInputs(0, 0, false, false);
      }

      Vec3 rotVec = new Vec3(this.getLookAngle().x, 0.0, this.getLookAngle().z).normalize();
      double dragMult = this.getMoveStun() > 0 ? 0.1 : 0.2;
      double moveSpeed = 0.5;
      Vec3 upVec = GravityChangerAPI.getEyeOffset(this);
      if (jump) {
         this.remoteSpeed = this.remoteSpeed.add(upVec.scale(0.5));
      }

      if (sneak) {
         this.remoteSpeed = this.remoteSpeed.subtract(upVec.scale(0.5));
      }

      this.remoteSpeed = this.remoteSpeed.add(rotVec.scale(f * 0.5)).add(rotVec.yRot(1.5707963F).scale(s * 0.5));
      this.remoteSpeed = this.remoteSpeed.scale(dragMult);
      double stabilization = f == 0.0 && s == 0.0 && !jump && !sneak ? 0.7 : 0.2;
      Vec3 userPos = this.getUserOrThrow().position();
      if (pos.add(this.remoteSpeed).distanceToSqr(userPos) > 900.0) {
         this.remoteSpeed = userPos.subtract(pos).scale(0.025);
      }

      this.push(-this.getDeltaMovement().x * stabilization, -this.getDeltaMovement().y * stabilization, -this.getDeltaMovement().z * stabilization);
      this.push(this.remoteSpeed.x, this.remoteSpeed.y, this.remoteSpeed.z);
      this.hasImpulse = true;
      this.hurtMarked = true;
   }

   @NonNull
   public HGEntity getThis() {
      return this;
   }

   protected HGEntity.State[] getStateValues() {
      return HGEntity.State.values();
   }

   public HGEntity.State getBlockState() {
      return HGEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<HGEntity> {
      IDLE(AzCommand.create("base_controller", "animation.hg.idle", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.hg.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.hg.block", AzPlayBehaviors.LOOP)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.hg.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CROUCHING_LIGHT(Attacks.createAnimationCommand("base_controller", "animation.hg.crouching_light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CROUCHING_LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.hg.crouching_light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      AIR_LIGHT(Attacks.createAnimationCommand("base_controller", "animation.hg.air_light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      SENDOFF(Attacks.createAnimationCommand("base_controller", "animation.hg.sendoff", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.hg.barrage", AzPlayBehaviors.LOOP)),
      NET_SET(Attacks.createAnimationCommand("base_controller", "animation.hg.net_place", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      EMERALD_CHARGE(Attacks.createAnimationCommand("base_controller", "animation.hg.emerald_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      EMERALD_SPLASH(Attacks.createAnimationCommand("base_controller", "animation.hg.emerald_splash", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      EMERALD_SUPER(Attacks.createAnimationCommand("base_controller", "animation.hg.emerald_super", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      EXTEND_UP(Attacks.createAnimationCommand("base_controller", "animation.hg.extend_up", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      EXTEND_FORWARD(Attacks.createAnimationCommand("base_controller", "animation.hg.extend_forward", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      UPPERCUT(Attacks.createAnimationCommand("base_controller", "animation.hg.uppercut", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      FORWARD(AzCommand.create("base_controller", "animation.hg.forw", AzPlayBehaviors.LOOP)),
      BACKWARD(AzCommand.create("base_controller", "animation.hg.back", AzPlayBehaviors.LOOP)),
      LEFT(AzCommand.create("base_controller", "animation.hg.left", AzPlayBehaviors.LOOP)),
      RIGHT(AzCommand.create("base_controller", "animation.hg.right", AzPlayBehaviors.LOOP)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(HGEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
