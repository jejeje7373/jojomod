package net.arna.jcraft.common.entity.stand;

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
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.actions.EffectAction;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.PilotModeMove;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleUppercutAttack;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.attack.moves.whitesnake.ChargedSpewAttack;
import net.arna.jcraft.common.attack.moves.whitesnake.GiveStandAttack;
import net.arna.jcraft.common.attack.moves.whitesnake.MeltYourHeartAttack;
import net.arna.jcraft.common.attack.moves.whitesnake.PoisonSpewAttack;
import net.arna.jcraft.common.attack.moves.whitesnake.StealStandAttack;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class WhiteSnakeEntity extends StandEntity<WhiteSnakeEntity, WhiteSnakeEntity.State> {
   public static final MoveSet<WhiteSnakeEntity, WhiteSnakeEntity.State> DEFAULT_MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.WHITE_SNAKE, WhiteSnakeEntity::registerDefaultMoves, WhiteSnakeEntity.class, WhiteSnakeEntity.State.class
   );
   public static final MoveSet<WhiteSnakeEntity, WhiteSnakeEntity.State> REMOTE_MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.WHITE_SNAKE, "remote", WhiteSnakeEntity::registerRemoteMoves, WhiteSnakeEntity.class, WhiteSnakeEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(220.0F)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.whitesnake"))
            .proCount(3)
            .conCount(3)
            .freeSpace(
               Component.literal(
                  "BNBs:\n    -the gimp\n    Light>Gut Punch>Poison Spew\n\n    -the el mayo (optimal damage with disk moves)\n    Memory Disk>Light>Barrage>Leg Crusher>Stand Disk>Light~Light\n\n    -the gazebo (optimal damage without disk)\n    Light>Barrage>Leg Crusher>Gut Punch>Light~Light\n\n    -the protein shake (sets up mixups)\n    Light>Barrage>Leg Crusher>Charged Spew"
               )
            )
            .skinName(Component.literal("Mamba"))
            .skinName(Component.literal("Peppermint"))
            .skinName(Component.literal("Radioactive"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.WS_SUMMON))
      .build();
   public static final SimpleUppercutAttack<WhiteSnakeEntity> UPPERCUT = (SimpleUppercutAttack<WhiteSnakeEntity>)((SimpleUppercutAttack<WhiteSnakeEntity>)((SimpleUppercutAttack<WhiteSnakeEntity>)((SimpleUppercutAttack<WhiteSnakeEntity>)new SimpleUppercutAttack<>(
                  0, 8, 14, 1.0F, 6.0F, 16, 1.25F, 0.5F, -0.5F, 0.5F
               )
               .withAnim(WhiteSnakeEntity.State.UPPERCUT))
            .withImpactSound(JSoundRegistry.IMPACT_3))
         .withExtraHitBox(1.0))
      .withInfo(Component.literal("Uppercut"), Component.literal("Good stun, launches up."));
   public static final SimpleAttack<WhiteSnakeEntity> LIGHT_FOLLOWUP = (SimpleAttack<WhiteSnakeEntity>)((SimpleAttack<WhiteSnakeEntity>)((SimpleAttack<WhiteSnakeEntity>)((SimpleAttack<WhiteSnakeEntity>)((SimpleAttack<WhiteSnakeEntity>)((SimpleAttack<WhiteSnakeEntity>)new SimpleAttack<>(
                        0, 7, 13, 0.75F, 6.0F, 10, 1.5F, 1.0F, 0.2F
                     )
                     .withAnim(WhiteSnakeEntity.State.LIGHT_FOLLOWUP))
                  .withImpactSound(JSoundRegistry.IMPACT_3))
               .withLaunch())
            .withBlockStun(4))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Finisher"), Component.literal("Quick combo finisher."));
   public static final SimpleAttack<WhiteSnakeEntity> LIGHT = SimpleAttack.<WhiteSnakeEntity>lightAttack(7, 11, 0.75F, 5.0F, 13, 0.2F, 0.2F)
      .withFollowup(LIGHT_FOLLOWUP)
      .withCrouchingVariant(UPPERCUT)
      .withImpactSound(JSoundRegistry.IMPACT_3)
      .withInfo(Component.literal("Punch"), Component.literal("Quick combo starter."));
   public static final SimpleAttack<WhiteSnakeEntity> MEDIUM = (SimpleAttack<WhiteSnakeEntity>)((SimpleAttack<WhiteSnakeEntity>)((SimpleAttack<WhiteSnakeEntity>)((SimpleAttack<WhiteSnakeEntity>)((SimpleAttack<WhiteSnakeEntity>)new SimpleAttack<>(
                     0, 8, 13, 1.0F, 7.0F, 16, 1.75F, 0.4F, 0.0F
                  )
                  .withSound(JSoundRegistry.WS_DONUT))
               .withImpactSound(JSoundRegistry.IMPACT_1))
            .withHitSpark(JParticleType.HIT_SPARK_2))
         .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH))
      .withInfo(Component.literal("Gut Punch"), Component.literal("Combo starter/extender. Fast, with good range."));
   public static final MainBarrageAttack<WhiteSnakeEntity> BARRAGE = (MainBarrageAttack<WhiteSnakeEntity>)((MainBarrageAttack<WhiteSnakeEntity>)((MainBarrageAttack<WhiteSnakeEntity>)new MainBarrageAttack<>(
               240, 0, 40, 0.75F, 1.0F, 20, 2.0F, 0.25F, 0.0F, 3, Blocks.OAK_PLANKS.defaultDestroyTime()
            )
            .withSound(JSoundRegistry.WS_BARRAGE))
         .withImpactSound(JSoundRegistry.IMPACT_3))
      .withInfo(Component.literal("Barrage"), Component.literal("fast reliable combo starter/extender, medium stun"));
   public static final GiveStandAttack<WhiteSnakeEntity> GIVE_STAND = (GiveStandAttack<WhiteSnakeEntity>)((GiveStandAttack<WhiteSnakeEntity>)((GiveStandAttack<WhiteSnakeEntity>)((GiveStandAttack<WhiteSnakeEntity>)((GiveStandAttack<WhiteSnakeEntity>)((GiveStandAttack<WhiteSnakeEntity>)new GiveStandAttack<>(
                        400, 22, 34, 1.0F, 1, 2.0F, 0.0F, 0.0F
                     )
                     .withSound(JSoundRegistry.WS_STAND_DISC))
                  .withImpactSound(JSoundRegistry.IMPACT_2))
               .withHitSpark(null))
            .withHyperArmor())
         .withBlockableType(BlockableType.NON_BLOCKABLE))
      .withInfo(
         Component.literal("Give Stand Disk"),
         Component.literal("Gives a single hit target a stand, provided they do not have one already, from a disk in the user's off hand.")
      );
   public static final StealStandAttack<WhiteSnakeEntity> STAND_DISC = ((StealStandAttack<WhiteSnakeEntity>)((StealStandAttack<WhiteSnakeEntity>)new StealStandAttack<>(
               480, 22, 34, 1.0F, 8.0F, 20, 2.0F, 1.1F, 0.0F
            )
            .withSound(JSoundRegistry.WS_STAND_DISC))
         .withImpactSound(JSoundRegistry.IMPACT_2))
      .withAction(
         EffectAction.inflict(
            new MobEffectInstance((MobEffect)JStatusRegistry.STANDLESS.get(), 160, 0), new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), 20, 0)
         )
      )
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withHyperArmor()
      .withLaunch()
      .withBlockableType(BlockableType.NON_BLOCKABLE_EFFECTS_ONLY)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.HIGH)
      .withCrouchingVariant(GIVE_STAND)
      .withInfo(
         Component.literal("Take Stand Disk"), Component.literal("Uninterruptible & unblockable, removes enemy stand for 8s. Knocks down for 0.75s.")
      );
   public static final SimpleAttack<WhiteSnakeEntity> LEG_CRUSHER = (SimpleAttack<WhiteSnakeEntity>)((SimpleAttack<WhiteSnakeEntity>)((SimpleAttack<WhiteSnakeEntity>)((SimpleAttack<WhiteSnakeEntity>)((SimpleAttack<WhiteSnakeEntity>)new SimpleAttack<>(
                     0, 16, 22, 0.75F, 7.0F, 32, 1.75F, 0.35F, 0.4F
                  )
                  .withSound(JSoundRegistry.WS_LEGCRUSH))
               .withImpactSound(JSoundRegistry.TW_KICK_HIT))
            .withHitSpark(JParticleType.HIT_SPARK_3))
         .withHitAnimation(CommonHitPropertyComponent.HitAnimation.LOW))
      .withInfo(Component.literal("Leg Crusher"), Component.literal("High stun, medium windup."));
   public static final SimpleAttack<WhiteSnakeEntity> MEMORY_DISC = ((SimpleAttack<WhiteSnakeEntity>)((SimpleAttack<WhiteSnakeEntity>)new SimpleAttack<>(
               140, 22, 34, 1.0F, 7.0F, 20, 2.0F, 0.5F, 0.0F
            )
            .withSound(JSoundRegistry.WS_MEMORY_DISC))
         .withImpactSound(JSoundRegistry.IMPACT_2))
      .withAction(
         EffectAction.inflict(
            new MobEffectInstance((MobEffect)JStatusRegistry.SPECLESS.get(), 160, 0),
            new MobEffectInstance(MobEffects.WEAKNESS, 600, 0),
            new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 600, 0),
            new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), 20, 0)
         )
      )
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withHyperArmor()
      .withBlockableType(BlockableType.NON_BLOCKABLE_EFFECTS_ONLY)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.HIGH)
      .withInfo(
         Component.literal("Take Memory Disk"),
         Component.literal("Uninterruptible & unblockable, gives mining fatigue & weakness for 30s. Disables enemy spec for 8s. Knocks down for 0.75s.")
      );
   public static final ChargedSpewAttack<WhiteSnakeEntity> CHARGED_SPEW = (ChargedSpewAttack<WhiteSnakeEntity>)((ChargedSpewAttack<WhiteSnakeEntity>)new ChargedSpewAttack<>(
            160, 20, 26, 0.75F, 0.0F, 0, 2.0F, 0.0F, 0.0F
         )
         .withBlockableType(BlockableType.NON_BLOCKABLE_EFFECTS_ONLY))
      .withInfo(
         Component.literal("Poison Spew"),
         Component.literal("Fires a spread of 5 acid projectiles that slow enemies and persist on the surface they hits for 5s.")
      );
   public static final PoisonSpewAttack<WhiteSnakeEntity> POISON_SPEW = ((PoisonSpewAttack<WhiteSnakeEntity>)new PoisonSpewAttack<>(100, 10, 14, 0.75F, 0.0F, 0, 2.0F, 0.0F, 0.0F)
         .withBlockableType(BlockableType.NON_BLOCKABLE_EFFECTS_ONLY))
      .withCrouchingVariant(CHARGED_SPEW)
      .withInfo(
         Component.literal("Poison Spew"), Component.literal("Fires an acid projectile that slows enemies and persists on the surface it hits for 5s.")
      );
   public static final MeltYourHeartAttack<WhiteSnakeEntity> MELT_YOUR_HEART = (MeltYourHeartAttack<WhiteSnakeEntity>)((MeltYourHeartAttack<WhiteSnakeEntity>)((MeltYourHeartAttack<WhiteSnakeEntity>)((MeltYourHeartAttack<WhiteSnakeEntity>)((MeltYourHeartAttack<WhiteSnakeEntity>)((MeltYourHeartAttack<WhiteSnakeEntity>)new MeltYourHeartAttack<>(
                        800, 40, 50, 1.0F, 3.0F, 20, 2.0F, 1.0F, 0.0F
                     )
                     .withSound(JSoundRegistry.WS_MYH))
                  .withImpactSound(JSoundRegistry.IMPACT_2))
               .withHyperArmor())
            .withBlockableType(BlockableType.NON_BLOCKABLE_EFFECTS_ONLY))
         .withLaunch())
      .withInfo(Component.literal("Melt your Heart"), Component.literal("Remote-only and armored, expels a sphere of poison."));
   public static final PilotModeMove<WhiteSnakeEntity> PILOT_MODE = (PilotModeMove<WhiteSnakeEntity>)new PilotModeMove<>(20)
      .withInfo(Component.literal("Pilot Mode"), Component.empty());
   public static final TossMove<WhiteSnakeEntity> TOSS = (TossMove<WhiteSnakeEntity>)new TossMove<>(0, 1, 1, 0.75F, 0.13F, 1.0F)
      .withAnim(WhiteSnakeEntity.State.ITEM_TOSS);
   public static final TossChargeMove<WhiteSnakeEntity> TOSS_CHARGE = new TossChargeMove<WhiteSnakeEntity>(70, 21, 40, 1.0F, 10).withFollowup(TOSS);

   public WhiteSnakeEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.WHITE_SNAKE.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(1.0F, 1.0F, 1.0F), new Vector3f(1.0F, 1.0F, 1.0F), new Vector3f(0.4F, 0.4F, 0.5F), new Vector3f(1.0F, 0.0F, 0.0F)
      };
   }

   private static void registerDefaultMoves(MoveMap<WhiteSnakeEntity, WhiteSnakeEntity.State> moves) {
      registerMoves(moves, false);
   }

   private static void registerRemoteMoves(MoveMap<WhiteSnakeEntity, WhiteSnakeEntity.State> moves) {
      registerMoves(moves, true);
   }

   private static void registerMoves(MoveMap<WhiteSnakeEntity, WhiteSnakeEntity.State> moves, boolean remote) {
      moves.registerImmediate(MoveClass.LIGHT, LIGHT, WhiteSnakeEntity.State.LIGHT);
      moves.register(MoveClass.HEAVY, MEDIUM, WhiteSnakeEntity.State.MEDIUM);
      moves.register(MoveClass.BARRAGE, BARRAGE, WhiteSnakeEntity.State.BARRAGE);
      moves.register(MoveClass.SPECIAL1, MEMORY_DISC, WhiteSnakeEntity.State.DISC_TAKE);
      moves.register(MoveClass.SPECIAL2, LEG_CRUSHER, WhiteSnakeEntity.State.LEG_CRUSHER);
      moves.register(MoveClass.SPECIAL3, POISON_SPEW, WhiteSnakeEntity.State.ACID_SPEW).withCrouchingVariant(WhiteSnakeEntity.State.ACID_SPEW_CHARGED);
      if (remote) {
         moves.register(MoveClass.ULTIMATE, MELT_YOUR_HEART, WhiteSnakeEntity.State.MELT_YOUR_HEART);
      } else {
         moves.register(MoveClass.ULTIMATE, STAND_DISC, WhiteSnakeEntity.State.DISC_TAKE).withCrouchingVariant(WhiteSnakeEntity.State.DISC_GIVE);
      }

      moves.register(MoveClass.UTILITY, PILOT_MODE);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, WhiteSnakeEntity.State.ITEM_TOSS_CHARGE).withFollowup(WhiteSnakeEntity.State.ITEM_TOSS);
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      return this.tryFollowUp(moveClass, MoveClass.LIGHT) ? true : super.initMove(moveClass);
   }

   @Override
   public void tick() {
      super.tick();
      this.idleOverride = this.isRemote();
      if (this.isRemoteAndControllable()) {
         if (this.level().isClientSide) {
            JCraft.getClientEntityHandler().whiteSnakeRemoteClientTick(this);
         } else {
            double f = this.getRemoteForwardInput();
            double s = this.getRemoteSideInput();
            boolean jump = this.getRemoteJumpInput();
            this.tickRemoteMovement(f, s, jump);
            if (this.getMoveStun() <= 0) {
               if (f == 0.0) {
                  if (s > 0.0) {
                     this.setStateNoReset(this.onGround() ? WhiteSnakeEntity.State.RIGHT : WhiteSnakeEntity.State.RIGHT_DASH);
                  }

                  if (s < 0.0) {
                     this.setStateNoReset(this.onGround() ? WhiteSnakeEntity.State.LEFT : WhiteSnakeEntity.State.LEFT_DASH);
                  }
               } else {
                  if (f < 0.0) {
                     this.setStateNoReset(this.onGround() ? WhiteSnakeEntity.State.BACKWARD : WhiteSnakeEntity.State.BACKWARD_DASH);
                  }

                  if (f > 0.0) {
                     this.setStateNoReset(this.onGround() ? WhiteSnakeEntity.State.FORWARD : WhiteSnakeEntity.State.FORWARD_DASH);
                  }
               }
            }
         }
      }
   }

   public void tickRemoteMovement(double f, double s, boolean jump) {
      if (this.lastRemoteInputTime - this.tickCount > 2) {
         this.updateRemoteInputs(0, 0, false, false);
      }

      Vec3 pos = this.position();
      Vec3 rotVec = new Vec3(this.getLookAngle().x, 0.0, this.getLookAngle().z).normalize();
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
      if (pos.add(this.remoteSpeed).distanceToSqr(userPos) > 400.0) {
         this.remoteSpeed = userPos.subtract(pos).scale(0.025);
      }

      if (f == 0.0 && s == 0.0 && !jump) {
         this.push(-this.getDeltaMovement().x * 0.4, -this.getDeltaMovement().y * 0.4, -this.getDeltaMovement().z * 0.4);
      }

      this.push(this.remoteSpeed.x, this.remoteSpeed.y, this.remoteSpeed.z);
      this.hurtMarked = true;
   }

   @Override
   protected void beginRemote() {
      super.beginRemote();
      this.switchMoveSet(REMOTE_MOVE_SET.getName());
   }

   @Override
   protected void endRemote() {
      super.endRemote();
      this.switchMoveSet(DEFAULT_MOVE_SET.getName());
   }

   @NonNull
   public WhiteSnakeEntity getThis() {
      return this;
   }

   protected WhiteSnakeEntity.State[] getStateValues() {
      return WhiteSnakeEntity.State.values();
   }

   public WhiteSnakeEntity.State getBlockState() {
      return WhiteSnakeEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<WhiteSnakeEntity> {
      IDLE(AzCommand.create("base_controller", "animation.whitesnake.idle", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.whitesnake.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.whitesnake.block", AzPlayBehaviors.LOOP)),
      MEDIUM(Attacks.createAnimationCommand("base_controller", "animation.whitesnake.medium", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.whitesnake.barrage", AzPlayBehaviors.LOOP)),
      LEG_CRUSHER(Attacks.createAnimationCommand("base_controller", "animation.whitesnake.legcrusher", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ACID_SPEW(Attacks.createAnimationCommand("base_controller", "animation.whitesnake.acidspew", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ACID_SPEW_CHARGED(Attacks.createAnimationCommand("base_controller", "animation.whitesnake.acidspew_charged", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      DISC_TAKE(Attacks.createAnimationCommand("base_controller", "animation.whitesnake.disc_take", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      DISC_GIVE(Attacks.createAnimationCommand("base_controller", "animation.whitesnake.disc_give", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      UPPERCUT(Attacks.createAnimationCommand("base_controller", "animation.whitesnake.uppercut", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      FORWARD(AzCommand.create("base_controller", "animation.whitesnake.forw", AzPlayBehaviors.LOOP)),
      BACKWARD(AzCommand.create("base_controller", "animation.whitesnake.back", AzPlayBehaviors.LOOP)),
      LEFT(AzCommand.create("base_controller", "animation.whitesnake.left", AzPlayBehaviors.LOOP)),
      RIGHT(AzCommand.create("base_controller", "animation.whitesnake.right", AzPlayBehaviors.LOOP)),
      FORWARD_DASH(AzCommand.create("base_controller", "animation.whitesnake.fdash", AzPlayBehaviors.LOOP)),
      BACKWARD_DASH(AzCommand.create("base_controller", "animation.whitesnake.bdash", AzPlayBehaviors.LOOP)),
      LEFT_DASH(AzCommand.create("base_controller", "animation.whitesnake.ldash", AzPlayBehaviors.LOOP)),
      RIGHT_DASH(AzCommand.create("base_controller", "animation.whitesnake.rdash", AzPlayBehaviors.LOOP)),
      MELT_YOUR_HEART(Attacks.createAnimationCommand("base_controller", "animation.whitesnake.meltyourheart", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.whitesnake.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(WhiteSnakeEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
