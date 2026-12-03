package net.arna.jcraft.common.entity.stand;

import com.jojo.mod.mob.StandMobSupport;
import java.util.function.Supplier;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.pose.modifier.IPoseModifier;
import net.arna.jcraft.api.pose.modifier.LevitationPoseModifier;
import net.arna.jcraft.api.registry.JMarkerExtractorRegistry;
import net.arna.jcraft.api.registry.JMarkerInjectorRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.attack.moves.goldexperience.requiem.FlightMove;
import net.arna.jcraft.common.attack.moves.goldexperience.requiem.LifeBeamAttack;
import net.arna.jcraft.common.attack.moves.goldexperience.requiem.NullificationAttack;
import net.arna.jcraft.common.attack.moves.goldexperience.requiem.OverheadKickAttack;
import net.arna.jcraft.common.attack.moves.goldexperience.requiem.ReturnToZeroMove;
import net.arna.jcraft.common.attack.moves.mandom.CountdownMove;
import net.arna.jcraft.common.attack.moves.shared.BarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.HealMove;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleHoldableMove;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.attack.moves.shared.TossMove;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.arna.jcraft.common.util.TriConsumer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerAbilitiesPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class GEREntity extends StandEntity<GEREntity, GEREntity.State> {
   public static final MoveSet<GEREntity, GEREntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.GOLD_EXPERIENCE_REQUIEM, GEREntity::registerMoves, GEREntity.class, GEREntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(-30.0F)
      .evolution(true)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.ger"))
            .proCount(5)
            .conCount(2)
            .freeSpace(
               Component.literal(
                  "BNBs:\n-the scorpy patty (sets up stand off transition)\n(Light>)Barrage>jump>Overhead Kick>Life Beam>Light>Life Beam (second hit)\n-knockdown experience\nLight>Barrage>Life Beam>Light~Overhead Smash>Life Beam (second hit)"
               )
            )
            .skinName(Component.literal("Silver"))
            .skinName(Component.literal("Manga"))
            .skinName(Component.literal("Cherry Blossom"))
            .build()
      )
      .build();
   public static final Supplier<IPoseModifier> POSE = LevitationPoseModifier::new;
   public static final SimpleAttack<GEREntity> LIGHT_FOLLOWUP = (SimpleAttack<GEREntity>)((SimpleAttack<GEREntity>)((SimpleAttack<GEREntity>)((SimpleAttack<GEREntity>)((SimpleAttack<GEREntity>)((SimpleAttack<GEREntity>)((SimpleAttack<GEREntity>)new SimpleAttack<>(
                           0, 6, 13, 0.75F, 6.0F, 8, 1.5F, 1.0F, -0.1F
                        )
                        .withAnim(GEREntity.State.LIGHT_FOLLOWUP))
                     .withImpactSound(JSoundRegistry.IMPACT_1))
                  .withLaunch())
               .withBlockStun(4))
            .withExtraHitBox(0.0, 0.25, 1.0))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Punch"), Component.literal("quick combo finisher"));
   public static final SimpleAttack<GEREntity> DOWNWARD_KICK = ((SimpleAttack<GEREntity>)new SimpleAttack<>(20, 5, 12, 0.75F, 4.0F, 20, 1.25F, 0.4F, 0.33F)
         .withAnim(GEREntity.State.AIR_LIGHT))
      .withFollowup(LIGHT_FOLLOWUP)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withExtraHitBox(0.0, -1.0, 1.0)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.HIGH)
      .withInfo(Component.literal("Downward Kick"), Component.literal("medium stun combo starter, low hitbox, low blockstun"));
   public static final OverheadKickAttack<GEREntity> OVERHEAD_KICK = (OverheadKickAttack<GEREntity>)((OverheadKickAttack<GEREntity>)((OverheadKickAttack<GEREntity>)((OverheadKickAttack<GEREntity>)((OverheadKickAttack<GEREntity>)new OverheadKickAttack<>(
                     24, 14, 24, 1.0F, 9.0F, 40, 1.5F, 0.8F, 0.25F
                  )
                  .withSound(JSoundRegistry.GER_HEAVY))
               .withImpactSound(JSoundRegistry.IMPACT_1))
            .withExtraHitBox(0.0, -1.0, 1.0))
         .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH))
      .withInfo(Component.literal("Overhead Kick"), Component.literal("slow, high stun combo starter"));
   public static final SimpleAttack<GEREntity> KICK_BARRAGE_FINISHER = (SimpleAttack<GEREntity>)((SimpleAttack<GEREntity>)((SimpleAttack<GEREntity>)((SimpleAttack<GEREntity>)new SimpleAttack<>(
                  0, 6, 9, 1.0F, 1.0F, 10, 1.75F, 1.1F, 0.0F
               )
               .withImpactSound(JSoundRegistry.TW_KICK_HIT))
            .withHitSpark(JParticleType.HIT_SPARK_2))
         .withLaunchNoShockwave())
      .withInfo(Component.literal("Kick Barrage (Final Hit)"), Component.empty());
   public static final BarrageAttack<GEREntity> KICK_BARRAGE = new BarrageAttack<GEREntity>(140, 0, 48, 1.0F, 1.0F, 20, 1.5F, 0.3F, 0.0F, 3)
      .withFinisher(37, KICK_BARRAGE_FINISHER)
      .withSound(JSoundRegistry.GER_KICKBARRAGE)
      .withInfo(Component.literal("Kick Barrage"), Component.literal("fast combo finisher, knocks back"));
   public static final SimpleAttack<GEREntity> PUNCH = ((SimpleAttack<GEREntity>)new SimpleAttack<>(10, 5, 9, 0.75F, 5.0F, 8, 1.5F, 0.2F, -0.1F).noLoopPrevention())
      .withAerialVariant(DOWNWARD_KICK)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withBlockStun(4)
      .withInfo(Component.literal("Punch"), Component.literal("quick combo starter"));
   public static final KnockdownAttack<GEREntity> OVERHEAD_SMASH = new KnockdownAttack<GEREntity>(0, 10, 19, 1.0F, 9.0F, 10, 1.5F, 1.1F, 0.0F, 30)
      .withAerialVariant(OVERHEAD_KICK)
      .withSound(JSoundRegistry.GER_HEAVY)
      .withImpactSound(JSoundRegistry.IMPACT_2)
      .withHitSpark(JParticleType.HIT_SPARK_3)
      .withArmor(1)
      .withLaunch()
      .withExtraHitBox(1.5)
      .withInfo(Component.literal("Overhead Smash"), Component.literal("slow, uninterruptible knockdown"));
   public static final MainBarrageAttack<GEREntity> BARRAGE = new MainBarrageAttack<GEREntity>(
         280, 0, 30, 0.75F, 1.0F, 20, 2.0F, 0.25F, 0.0F, 3, Blocks.DEEPSLATE.defaultDestroyTime()
      )
      .withAerialVariant(KICK_BARRAGE)
      .withSound(JSoundRegistry.GE_BARRAGE)
      .withInfo(Component.literal("Barrage"), Component.literal("fast reliable combo starter/extender, high stun"));
   public static final HealMove<GEREntity> HEAL = (HealMove<GEREntity>)((HealMove<GEREntity>)new HealMove<>(
            520, 10, 16, 1.0F, 1.25F, 0.0F, 6.0F, HealMove.HealTarget.TARGETS, true
         )
         .withSound(JSoundRegistry.GE_HEAL))
      .withInfo(Component.literal("Healing Hand (Others)"), Component.empty());
   public static final HealMove<GEREntity> HEAL_SELF = new HealMove<GEREntity>(520, 10, 14, 1.0F, 0.0F, 0.0F, 4.0F, HealMove.HealTarget.USER, false)
      .withCrouchingVariant(HEAL)
      .withSound(JSoundRegistry.GE_HEAL)
      .withInfo(
         Component.literal("Healing Hand"),
         Component.literal("standing: heals user for 2 hearts, crouching: heals others for 3 hearts, pacifies angered mobs")
      );
   public static final LifeBeamAttack<GEREntity> LIFE_BEAM = (LifeBeamAttack<GEREntity>)((LifeBeamAttack<GEREntity>)new LifeBeamAttack<>(0, 1, 10, 1.1F)
         .withSound(JSoundRegistry.GER_LASER_FIRE))
      .withInfo(Component.literal("Life Beam"), Component.literal(""));
   public static final SimpleHoldableMove<GEREntity> LIFE_BEAM_CHARGE = new SimpleHoldableMove<GEREntity>(100, 0, 40, 1.1F, 9)
      .withFollowup(LIFE_BEAM)
      .withSound(JSoundRegistry.GER_LASER)
      .withInfo(
         Component.literal("Life Beam"),
         Component.literal(
            "Summons a fast rock projectile that turns into a homing scorpion a small time after landing.\nIf charged for a minimum of 0.9 seconds, the scorpion inflicts poison and deals more stun."
         )
      );
   public static final NullificationAttack NULLIFICATION = new NullificationAttack(480, 5, 35, 1.0F)
      .withSound(JSoundRegistry.GE_HEAL)
      .withInfo(Component.literal("Nullification"), Component.literal("0.25s windup, 1.5s counter, stuns on hit"));
   public static final ReturnToZeroMove<GEREntity> RETURN_TO_ZERO = (ReturnToZeroMove<GEREntity>)((ReturnToZeroMove<GEREntity>)new ReturnToZeroMove<>(
            1200,
            30,
            32,
            1.0F,
            64,
            200,
            CountdownMove.ENTITY_STUFF_TO_SAVE,
            (TriConsumer<ResourceLocation, Entity, CompoundTag>)JMarkerExtractorRegistry.ALL.get(),
            (TriConsumer<ResourceLocation, Entity, CompoundTag>)JMarkerInjectorRegistry.ALL.get()
         )
         .withSound(JSoundRegistry.GER_SETUP))
      .withInfo(
         Component.literal("Return to Zero"),
         Component.literal(
            "initial press: saves the state of every entity in a 4 chunk radius, second press: reverts all states except users\nDoesn't affect player inventories"
         )
      );
   public static final FlightMove FLIGHT = new FlightMove(320, 1, 0, 0.0F, 20)
      .withSound(JSoundRegistry.GER_FLY)
      .withInfo(Component.literal("Flight"), Component.literal("1 second of flight"));
   public static final TossMove<GEREntity> TOSS = (TossMove<GEREntity>)new TossMove<>(0, 1, 1, 0.75F, 0.13F).withAnim(GEREntity.State.ITEM_TOSS);
   public static final TossChargeMove<GEREntity> TOSS_CHARGE = new TossChargeMove<GEREntity>(70, 21, 40, 1.0F, 10).withFollowup(TOSS);
   private static final EntityDataAccessor<Integer> FLIGHT_TIME = SynchedEntityData.defineId(GEREntity.class, EntityDataSerializers.INT);

   public GEREntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.GOLD_EXPERIENCE_REQUIEM.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.7F, 0.8F, 1.0F), new Vector3f(0.8F, 0.7F, 1.0F), new Vector3f(1.0F, 0.3F, 0.7F), new Vector3f(1.0F, 0.0F, 1.0F)
      };
   }

   private static void registerMoves(MoveMap<GEREntity, GEREntity.State> moves) {
      moves.registerImmediate(MoveClass.LIGHT, PUNCH, GEREntity.State.LIGHT);
      moves.register(MoveClass.HEAVY, OVERHEAD_SMASH, GEREntity.State.HEAVY).withAerialVariant(GEREntity.State.AIR_HEAVY);
      moves.register(MoveClass.BARRAGE, BARRAGE, GEREntity.State.BARRAGE).withAerialVariant(GEREntity.State.AIR_BARRAGE);
      moves.register(MoveClass.SPECIAL1, HEAL_SELF, GEREntity.State.HEAL_SELF).withCrouchingVariant(GEREntity.State.HEAL);
      moves.register(MoveClass.SPECIAL2, LIFE_BEAM_CHARGE, GEREntity.State.LASER).withFollowup(GEREntity.State.LASER_FIRE);
      moves.register(MoveClass.SPECIAL3, NULLIFICATION, GEREntity.State.COUNTER);
      moves.register(MoveClass.ULTIMATE, RETURN_TO_ZERO, GEREntity.State.SETUP);
      moves.register(MoveClass.UTILITY, FLIGHT);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, GEREntity.State.ITEM_TOSS_CHARGE).withFollowup(GEREntity.State.ITEM_TOSS);
   }

   @Override
   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(FLIGHT_TIME, 0);
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      if (moveClass == MoveClass.ULTIMATE) {
         ReturnToZeroMove rtzMove = this.getMoveMap().findMoveByType(ReturnToZeroMove.class).orElse(null);
         if (rtzMove != null && rtzMove.returnToZero(this)) {
            return true;
         } else if (StandMobSupport.tryRtzCancelTimeStop(this, rtzMove)) {
            return true;
         } else {
            boolean var10000 = super.initMove(moveClass);
            if (var10000) {
               StandMobSupport.onReturnToZeroInitStarted(this);
            }

            return var10000;
         }
      } else {
         return this.tryFollowUp(moveClass, MoveClass.LIGHT) ? true : super.initMove(moveClass);
      }
   }

   public int getFlightTime() {
      return (Integer)this.entityData.get(FLIGHT_TIME);
   }

   public void setFlightTime(int i) {
      this.entityData.set(FLIGHT_TIME, i);
   }

   public void stopFlight() {
      this.setFlightTime(0);
      if (this.hasUser() && this.getUserOrThrow() instanceof Player player && !player.isCreative() && !player.isSpectator()) {
         player.getAbilities().flying = false;
      }
   }

   @Override
   public void desummon() {
      if (this.getFlightTime() > 0) {
         this.stopFlight();
      } else {
         super.desummon();
      }
   }

   public void remove(@NonNull RemovalReason reason) {
      if (reason == null) {
         throw new NullPointerException("reason is marked non-null but is null");
      } else {
         if (this.getUser() instanceof Player player && player.getAbilities().flying && !player.isCreative() && !player.isSpectator()) {
            Abilities abilities = player.getAbilities();
            abilities.flying = false;
            abilities.mayfly = false;
            if (player instanceof ServerPlayer serverPlayer) {
               serverPlayer.connection.send(new ClientboundPlayerAbilitiesPacket(abilities));
            }
         }

         super.remove(reason);
      }
   }

   @Override
   public void tick() {
      if (this.tickCount == 1) {
         this.playSound((SoundEvent)JSoundRegistry.GER_SUMMON.get(), 1.0F, 1.0F);
      }

      super.tick();
      if (this.level().isClientSide && this.getState() == GEREntity.State.LASER && this.getMoveStun() == LIFE_BEAM_CHARGE.getDuration() - 18) {
         Vec3 offset = GravityChangerAPI.getEyeOffset(this);
         double x = this.getX() + offset.x;
         double y = this.getY() + offset.y;
         double z = this.getZ() + offset.z;

         for (int i = 0; i < 12; i++) {
            this.level().addParticle(ParticleTypes.WITCH, x, y, z, this.random.nextGaussian(), this.random.nextGaussian(), this.random.nextGaussian());
         }
      }
   }

   @NonNull
   public GEREntity getThis() {
      return this;
   }

   protected GEREntity.State[] getStateValues() {
      return GEREntity.State.values();
   }

   public GEREntity.State getBlockState() {
      return GEREntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<GEREntity> {
      IDLE(AzCommand.create("base_controller", "animation.ger.idle", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.ger.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.ger.block", AzPlayBehaviors.LOOP)),
      HEAVY(Attacks.createAnimationCommand("base_controller", "animation.ger.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.ger.barrage", AzPlayBehaviors.LOOP)),
      HEAL_SELF(Attacks.createAnimationCommand("base_controller", "animation.ger.healself", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      HEAL(Attacks.createAnimationCommand("base_controller", "animation.ger.heal", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LASER(Attacks.createAnimationCommand("base_controller", "animation.ger.laser", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LASER_FIRE(Attacks.createAnimationCommand("base_controller", "animation.ger.laser_fire", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      COUNTER(Attacks.createAnimationCommand("base_controller", "animation.ger.counter", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      COUNTER_MISS(Attacks.createAnimationCommand("base_controller", "animation.ger.counter_miss", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      AIR_HEAVY(Attacks.createAnimationCommand("base_controller", "animation.ger.airheavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      AIR_LIGHT(Attacks.createAnimationCommand("base_controller", "animation.ger.airlight", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      AIR_BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.ger.airbarrage", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      SETUP(Attacks.createAnimationCommand("base_controller", "animation.ger.setup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.ger.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(GEREntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
