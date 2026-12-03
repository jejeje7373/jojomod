package net.arna.jcraft.common.entity.stand;

import com.mojang.datafixers.util.Either;
import java.util.function.Supplier;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import mod.azure.azurelib.core.object.Color;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.BlockableType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.pose.modifier.IPoseModifier;
import net.arna.jcraft.api.pose.modifier.LevitationPoseModifier;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleUppercutAttack;
import net.arna.jcraft.common.attack.moves.shared.TimeSkipMove;
import net.arna.jcraft.common.attack.moves.shared.TimeStopMove;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.attack.moves.theworld.overheaven.AerialDivineFinisherAttack;
import net.arna.jcraft.common.attack.moves.theworld.overheaven.ChargeOverwriteMove;
import net.arna.jcraft.common.attack.moves.theworld.overheaven.DivineFinisherAttack;
import net.arna.jcraft.common.attack.moves.theworld.overheaven.LungeAttack;
import net.arna.jcraft.common.attack.moves.theworld.overheaven.OverwriteAttack;
import net.arna.jcraft.common.attack.moves.theworld.overheaven.SingularityAttack;
import net.arna.jcraft.common.attack.moves.theworld.overheaven.SmiteAttack;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.joml.Vector3f;

public class TheWorldOverHeavenEntity extends StandEntity<TheWorldOverHeavenEntity, TheWorldOverHeavenEntity.State> {
   public static final MoveSet<TheWorldOverHeavenEntity, TheWorldOverHeavenEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.THE_WORLD_OVER_HEAVEN, TheWorldOverHeavenEntity::registerMoves, TheWorldOverHeavenEntity.class, TheWorldOverHeavenEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(-45.0F)
      .evolution(true)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.twoh"))
            .proCount(4)
            .conCount(4)
            .freeSpace(
               Component.literal(
                  "BNBs:\n    -the ultrakill\n    Light>Barrage>Light>Knives>Overwrite~S1/S2>dash>Singularity>Smite>Light~Light\n\n    -JUDGE MENT\n    crouching Light~Light>dash>Barrage>..."
               )
            )
            .skinName(Component.literal("Shooting Star"))
            .skinName(Component.literal("Above the Clouds"))
            .skinName(Component.literal("Dirt to Divinity"))
            .build()
      )
      .summonData(SummonData.builder().sound(JSoundRegistry.TWOH_SUMMON).animDuration(29).build())
      .build();
   public static final Supplier<IPoseModifier> POSE = LevitationPoseModifier::new;
   public static final LungeAttack<TheWorldOverHeavenEntity> LUNGE = (LungeAttack<TheWorldOverHeavenEntity>)((LungeAttack<TheWorldOverHeavenEntity>)((LungeAttack<TheWorldOverHeavenEntity>)((LungeAttack<TheWorldOverHeavenEntity>)((LungeAttack<TheWorldOverHeavenEntity>)((LungeAttack<TheWorldOverHeavenEntity>)new LungeAttack<>(
                        0, 10, 16, 0.75F, 8.0F, 10, 1.75F, 1.0F, 0.0F, 11, 5
                     )
                     .withAnim(TheWorldOverHeavenEntity.State.LUNGE))
                  .withSound(JSoundRegistry.MUDA_DA))
               .withImpactSound(JSoundRegistry.TW_KICK_HIT))
            .withHitSpark(JParticleType.HIT_SPARK_2))
         .withLaunch())
      .withInfo(Component.literal("Lunge"), Component.literal("Medium speed, high range launcher."));
   public static final SimpleAttack<TheWorldOverHeavenEntity> LOW_KICK = ((SimpleAttack<TheWorldOverHeavenEntity>)SimpleAttack.lightAttack(6, 12, 0.75F, 6.0F, 14, 0.25F, 0.25F)
         .withAnim(TheWorldOverHeavenEntity.State.LOW_KICK))
      .withFollowup(LUNGE)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withBlockStun(7)
      .withInfo(Component.literal("Low Kick"), Component.literal("Quick combo starter."));
   public static final SimpleAttack<TheWorldOverHeavenEntity> LIGHT_FOLLOWUP = (SimpleAttack<TheWorldOverHeavenEntity>)((SimpleAttack<TheWorldOverHeavenEntity>)((SimpleAttack<TheWorldOverHeavenEntity>)((SimpleAttack<TheWorldOverHeavenEntity>)((SimpleAttack<TheWorldOverHeavenEntity>)((SimpleAttack<TheWorldOverHeavenEntity>)((SimpleAttack<TheWorldOverHeavenEntity>)new SimpleAttack<>(
                           0, 9, 13, 0.75F, 6.0F, 8, 1.75F, 1.25F, -0.1F
                        )
                        .withAnim(TheWorldOverHeavenEntity.State.LIGHT_FOLLOWUP))
                     .withImpactSound(JSoundRegistry.IMPACT_1))
                  .withLaunch())
               .withBlockStun(4))
            .withExtraHitBox(0.0, 0.25, 1.0))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Roundhouse"), Component.literal("Combo finisher."));
   public static final SimpleAttack<TheWorldOverHeavenEntity> PUNCH = SimpleAttack.<TheWorldOverHeavenEntity>lightAttack(4, 7, 0.75F, 5.0F, 11, 0.2F, -0.1F)
      .withFollowup(LIGHT_FOLLOWUP)
      .withCrouchingVariant(LOW_KICK)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withInfo(Component.literal("Punch"), Component.literal("Extremely quick combo starter."));
   public static final MainBarrageAttack<TheWorldOverHeavenEntity> BARRAGE = (MainBarrageAttack<TheWorldOverHeavenEntity>)((MainBarrageAttack<TheWorldOverHeavenEntity>)((MainBarrageAttack<TheWorldOverHeavenEntity>)new MainBarrageAttack<>(
               280, 0, 40, 0.75F, 1.0F, 30, 2.0F, 0.1F, 0.0F, 3, Blocks.OBSIDIAN.defaultDestroyTime()
            )
            .withSound(JSoundRegistry.TWOH_BARRAGE))
         .withImpactSound(JSoundRegistry.IMPACT_1))
      .withInfo(Component.literal("Barrage"), Component.literal("Fast reliable combo starter/extender, high stun."));
   public static final SingularityAttack<TheWorldOverHeavenEntity> SINGULARITY = (SingularityAttack<TheWorldOverHeavenEntity>)((SingularityAttack<TheWorldOverHeavenEntity>)((SingularityAttack<TheWorldOverHeavenEntity>)((SingularityAttack<TheWorldOverHeavenEntity>)((SingularityAttack<TheWorldOverHeavenEntity>)((SingularityAttack<TheWorldOverHeavenEntity>)((SingularityAttack<TheWorldOverHeavenEntity>)new SingularityAttack<>(
                           140, 11, 23, 1.0F, 6.0F, 25, 2.0F, 0.4F, 0.2F, true
                        )
                        .withSound(JSoundRegistry.TWOH_SINGULARITY))
                     .withAnim(TheWorldOverHeavenEntity.State.SINGULARITY))
                  .withImpactSound(JSoundRegistry.IMPACT_12))
               .withBlockableType(BlockableType.NON_BLOCKABLE_EFFECTS_ONLY))
            .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH))
         .withHitSpark(JParticleType.HIT_SPARK_3))
      .withInfo(Component.literal("Singularity"), Component.literal("Block bypass (stun will always hit, but the opponent can stay blocking)"));
   public static final SimpleUppercutAttack<TheWorldOverHeavenEntity> OVERHEAD_KICK = (SimpleUppercutAttack<TheWorldOverHeavenEntity>)((SimpleUppercutAttack<TheWorldOverHeavenEntity>)((SimpleUppercutAttack<TheWorldOverHeavenEntity>)((SimpleUppercutAttack<TheWorldOverHeavenEntity>)((SimpleUppercutAttack<TheWorldOverHeavenEntity>)((SimpleUppercutAttack<TheWorldOverHeavenEntity>)((SimpleUppercutAttack<TheWorldOverHeavenEntity>)new SimpleUppercutAttack<>(
                           0, 10, 20, 1.25F, 8.0F, 20, 1.5F, 0.3F, 0.0F, -1.0F
                        )
                        .withAnim(TheWorldOverHeavenEntity.State.AIR_HEAVY))
                     .withImpactSound(JSoundRegistry.IMPACT_1))
                  .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH))
               .withHitSpark(JParticleType.HIT_SPARK_3))
            .withExtraHitBox(1.0, 0.75, 1.0))
         .withExtraHitBox(1.0, -0.5, 1.0))
      .withInfo(Component.literal("Overhead Kick"), Component.literal("High damage, good reach, launches down."));
   public static final SingularityAttack<TheWorldOverHeavenEntity> TRUE_STRIKE = ((SingularityAttack<TheWorldOverHeavenEntity>)new SingularityAttack<>(
            0, 10, 22, 1.0F, 6.0F, 20, 2.0F, 0.3F, 0.0F, false
         )
         .withBlockStun(20))
      .withAerialVariant(OVERHEAD_KICK)
      .withCrouchingVariant(SINGULARITY)
      .withSound(JSoundRegistry.TWOH_HEAVY)
      .withImpactSound(JSoundRegistry.IMPACT_12)
      .withBlockableType(BlockableType.NON_BLOCKABLE_EFFECTS_ONLY)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withInfo(Component.literal("True Strike"), Component.literal("Good stun, high blockstun, medium windup."));
   public static final SmiteAttack<TheWorldOverHeavenEntity> AIR_SMITE = (SmiteAttack<TheWorldOverHeavenEntity>)((SmiteAttack<TheWorldOverHeavenEntity>)((SmiteAttack<TheWorldOverHeavenEntity>)((SmiteAttack<TheWorldOverHeavenEntity>)new SmiteAttack<>(
                  200, 10, 20, 1.0F, 6.0F, 21, 3.0F, 0.0F, 0.0F, true, 7, 9
               )
               .withSound(JSoundRegistry.TWOH_SMITE))
            .withBlockStun(13))
         .withHitAnimation(CommonHitPropertyComponent.HitAnimation.HIGH))
      .withInfo(Component.literal("You won't run away!"), Component.literal("Summons a weaker lightning bolt at the aimed position."));
   public static final SmiteAttack<TheWorldOverHeavenEntity> SMITE = new SmiteAttack<TheWorldOverHeavenEntity>(
         200, 10, 20, 1.0F, 8.0F, 21, 3.0F, 0.0F, 0.0F, false, 7, 9
      )
      .withAerialVariant(AIR_SMITE)
      .withSound(JSoundRegistry.TWOH_SMITE)
      .withBlockStun(13)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.HIGH)
      .withInfo(
         Component.literal("Evaporate"), Component.literal("Summons a powerful lightning bolt that deals high damage and stun, and lifts up on hit.")
      );
   public static final OverwriteAttack OVERWRITE = new OverwriteAttack(0, 7, 23, 1.0F, 0.0F, 40, 2.0F, 1.0F, 0.0F)
      .withSound(JSoundRegistry.TWOH_OVERWRITE)
      .withImpactSound(JSoundRegistry.IMPACT_5)
      .withLaunch()
      .withHyperArmor()
      .withBlockableType(BlockableType.NON_BLOCKABLE)
      .withHitSpark(JParticleType.HIT_SPARK_3)
      .withInfo(Component.literal("Overwrite (Hit)"), Component.empty());
   public static final ChargeOverwriteMove CHARGE_OVERWRITE = new ChargeOverwriteMove(360, 71, 70, 1.0F, 20)
      .withFollowup(OVERWRITE)
      .withSound(JSoundRegistry.TWOH_CHARGE_OVERWRITE)
      .withInfo(
         Component.literal("Reality Overwrite"),
         Component.literal(
            "Charges (for a minimum of 1s) an unblockable punch that changes the reality of the hit victims.\nWhile charging, finish overwrite by pressing:\nSPECIAL 1 - makes victims unable to look at you (stops if TW:OH is desummoned)\nSPECIAL 2 - applies every damage over time effect to victims\nSPECIAL 3 - heals and enslaves mobs"
         )
      );
   public static final AerialDivineFinisherAttack<TheWorldOverHeavenEntity> AERIAL_DIVINE_FINISHER = (AerialDivineFinisherAttack<TheWorldOverHeavenEntity>)((AerialDivineFinisherAttack<TheWorldOverHeavenEntity>)((AerialDivineFinisherAttack<TheWorldOverHeavenEntity>)new AerialDivineFinisherAttack<>(
               200, 16, 22, 0.75F, 0.0F, 20, 1.5F, 0.0F, 0.0F
            )
            .withSound(JSoundRegistry.TWOH_KNIFETHROW))
         .withBlockStun(6))
      .withInfo(Component.literal("Aerial Divine Finisher"), Component.literal("Briefly stalls mid-air. Knives explode on contact."));
   public static final DivineFinisherAttack<TheWorldOverHeavenEntity> DIVINE_FINISHER = new DivineFinisherAttack<TheWorldOverHeavenEntity>(
         280, 16, 22, 0.75F, 0.0F, 20, 1.5F, 0.0F, 0.0F
      )
      .withAerialVariant(AERIAL_DIVINE_FINISHER)
      .withSound(JSoundRegistry.TWOH_KNIFESUMMON)
      .withBlockStun(6)
      .withInfo(Component.literal("Divine Finisher"), Component.literal("Fires 4 stunning knives that launch at a delay."));
   public static final TimeStopMove<TheWorldOverHeavenEntity> TIME_STOP = (TimeStopMove<TheWorldOverHeavenEntity>)((TimeStopMove<TheWorldOverHeavenEntity>)new TimeStopMove<>(
            1400, 45, 50, Either.right(JServerConfig.TWOH_TIME_STOP_DURATION)
         )
         .withSound(JSoundRegistry.TWOH_TS))
      .withInfo(Component.literal("Timestop"), Component.literal("5 seconds"));
   public static final TimeSkipMove<TheWorldOverHeavenEntity> TIME_SKIP = (TimeSkipMove<TheWorldOverHeavenEntity>)new TimeSkipMove<>(300, 14.0, 2, 2, 1.0F)
      .withSound(JSoundRegistry.TWOH_TIMESKIP)
      .withInfo(Component.literal("Timeskip"), Component.literal("14m range"));
   public static final TossMove<TheWorldOverHeavenEntity> TOSS = (TossMove<TheWorldOverHeavenEntity>)new TossMove<>(0, 1, 1, 0.75F)
      .withAnim(TheWorldOverHeavenEntity.State.ITEM_TOSS);
   public static final TossChargeMove<TheWorldOverHeavenEntity> TOSS_CHARGE = new TossChargeMove<TheWorldOverHeavenEntity>(70, 61, 60, 1.0F, 10)
      .withFollowup(TOSS);
   private static final EntityDataAccessor<Integer> OVERWRITE_TYPE = SynchedEntityData.defineId(
      TheWorldOverHeavenEntity.class, EntityDataSerializers.INT
   );

   public TheWorldOverHeavenEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.THE_WORLD_OVER_HEAVEN.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.1F, 0.1F, 0.1F), new Vector3f(1.0F, 0.6F, 0.8F), new Vector3f(0.9F, 0.9F, 1.0F), new Vector3f(1.0F, 0.0F, 0.2F)
      };
   }

   @Override
   public Vector3f getAuraColor() {
      if (this.getSkin() > 0) {
         return super.getAuraColor();
      } else {
         Color auraColor = Color.ofHSB((float)this.tickCount % 360.0F / 360.0F, 0.5F, 0.5F);
         return new Vector3f((float)auraColor.getRed(), (float)auraColor.getGreen(), (float)auraColor.getBlue());
      }
   }

   public int getOverwriteType() {
      return (Integer)this.entityData.get(OVERWRITE_TYPE);
   }

   public void setOverwriteType(int type) {
      this.entityData.set(OVERWRITE_TYPE, type);
   }

   @Override
   public void desummon() {
      if (this.tsTime <= 0) {
         super.desummon();
      }
   }

   private static void registerMoves(MoveMap<TheWorldOverHeavenEntity, TheWorldOverHeavenEntity.State> moves) {
      moves.registerImmediate(MoveClass.LIGHT, PUNCH, TheWorldOverHeavenEntity.State.LIGHT);
      moves.registerImmediate(MoveClass.HEAVY, TRUE_STRIKE, TheWorldOverHeavenEntity.State.HEAVY);
      moves.register(MoveClass.BARRAGE, BARRAGE, TheWorldOverHeavenEntity.State.BARRAGE);
      moves.register(MoveClass.SPECIAL1, SMITE, TheWorldOverHeavenEntity.State.SMITE);
      moves.register(MoveClass.SPECIAL2, DIVINE_FINISHER, TheWorldOverHeavenEntity.State.AIR_KNIVES).withAerialVariant(TheWorldOverHeavenEntity.State.THROW);
      moves.register(MoveClass.SPECIAL3, CHARGE_OVERWRITE, TheWorldOverHeavenEntity.State.CHARGE_OVERWRITE)
         .withFollowup(TheWorldOverHeavenEntity.State.OVERWRITE);
      moves.register(MoveClass.ULTIMATE, TIME_STOP, TheWorldOverHeavenEntity.State.TIME_STOP);
      moves.register(MoveClass.UTILITY, TIME_SKIP, TheWorldOverHeavenEntity.State.TIME_SKIP);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, TheWorldOverHeavenEntity.State.ITEM_TOSS_CHARGE).withFollowup(TheWorldOverHeavenEntity.State.ITEM_TOSS);
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      switch (moveClass) {
         case ULTIMATE:
            if (this.tsTime <= 0) {
               return super.initMove(moveClass);
            }

            if (this.hasUser()) {
               JCraft.stopTimestop(this.getUserOrThrow());
               this.tsTime = 0;
            }
            break;
         case LIGHT:
            if (!this.tryFollowUp(moveClass, MoveClass.LIGHT)) {
               return super.initMove(moveClass);
            }
            break;
         default:
            return super.initMove(moveClass);
      }

      return true;
   }

   @Override
   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(OVERWRITE_TYPE, 0);
   }

   @Override
   protected void playSummonSound() {
      if (!this.shouldNotPlaySummonSound()) {
         this.playBoundSound((SoundEvent)JSoundRegistry.TWOH_SUMMON.get(), 1.0F, 1.0F);
         this.playBoundSound((SoundEvent)JSoundRegistry.TW_SUMMON.get(), 1.0F, 1.0F);
      }
   }

   @NonNull
   public TheWorldOverHeavenEntity getThis() {
      return this;
   }

   protected TheWorldOverHeavenEntity.State[] getStateValues() {
      return TheWorldOverHeavenEntity.State.values();
   }

   public TheWorldOverHeavenEntity.State getBlockState() {
      return TheWorldOverHeavenEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<TheWorldOverHeavenEntity> {
      IDLE(AzCommand.create("base_controller", "animation.twoh.idle", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.twoh.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.twoh.block", AzPlayBehaviors.LOOP)),
      HEAVY(Attacks.createAnimationCommand("base_controller", "animation.twoh.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.twoh.barrage", AzPlayBehaviors.LOOP)),
      SMITE(Attacks.createAnimationCommand("base_controller", "animation.twoh.smite", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      TIME_STOP(Attacks.createAnimationCommand("base_controller", "animation.twoh.timestop", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CHARGE_OVERWRITE(Attacks.createAnimationCommand("base_controller", "animation.twoh.chargeoverwrite", AzPlayBehaviors.LOOP)),
      OVERWRITE(Attacks.createAnimationCommand("base_controller", "animation.twoh.overwrite", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      THROW(Attacks.createAnimationCommand("base_controller", "animation.twoh.throw", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      AIR_KNIVES(Attacks.createAnimationCommand("base_controller", "animation.twoh.airknives", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      TIME_SKIP(Attacks.createAnimationCommand("base_controller", "animation.twoh.idle", AzPlayBehaviors.LOOP)),
      LUNGE(Attacks.createAnimationCommand("base_controller", "animation.twoh.lunge", AzPlayBehaviors.LOOP)),
      LOW_KICK(Attacks.createAnimationCommand("base_controller", "animation.twoh.low_kick", AzPlayBehaviors.LOOP)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.twoh.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      SINGULARITY(Attacks.createAnimationCommand("base_controller", "animation.twoh.singularity", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      AIR_HEAVY(Attacks.createAnimationCommand("base_controller", "animation.twoh.air_heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(TheWorldOverHeavenEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
