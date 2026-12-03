package net.arna.jcraft.common.entity.stand;

import dev.architectury.networking.NetworkManager;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.function.Supplier;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.pose.ModifierCondition;
import net.arna.jcraft.api.pose.PoseModifiers;
import net.arna.jcraft.api.pose.modifier.IPoseModifier;
import net.arna.jcraft.api.pose.modifier.PoseModifierGroup;
import net.arna.jcraft.api.registry.JPacketRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.actions.EffectAction;
import net.arna.jcraft.common.attack.moves.kingcrimson.BloodThrowAttack;
import net.arna.jcraft.common.attack.moves.kingcrimson.EpitaphAttack;
import net.arna.jcraft.common.attack.moves.kingcrimson.KCDonutAttack;
import net.arna.jcraft.common.attack.moves.kingcrimson.KingCrimsonTossMove;
import net.arna.jcraft.common.attack.moves.kingcrimson.PredictionMove;
import net.arna.jcraft.common.attack.moves.kingcrimson.TimeEraseMove;
import net.arna.jcraft.common.attack.moves.shared.BarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleMultiHitAttack;
import net.arna.jcraft.common.attack.moves.shared.TimeSkipMove;
import net.arna.jcraft.common.attack.moves.shared.TossChargeMove;
import net.arna.jcraft.common.network.s2c.ServerChannelFeedbackPacket;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.StandAnimationState;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class KingCrimsonEntity extends StandEntity<KingCrimsonEntity, KingCrimsonEntity.State> {
   public static final MoveSet<KingCrimsonEntity, KingCrimsonEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.KING_CRIMSON, KingCrimsonEntity::registerMoves, KingCrimsonEntity.class, KingCrimsonEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleDistance(1.0F)
      .idleRotation(-65.0F)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.kingcrimson"))
            .proCount(4)
            .conCount(4)
            .freeSpace(
               Component.literal(
                  "BNBs:\n    -the gamer (THE bnb)\n    Light>Barrage>delay.Move Cancel>Light>Heavy~Overhead\n\n    -the loop zoopler (sub optimal damage for a setup that kills them if you guess right)\n    Eye Chop>Donut>Light>Heavy~Overhead>Time Erase\n\n    -hits like a firetruck (death)\n    Donut>Move Cancel>Timeskip>Barrage>Move Cancel>Light>Heavy>Move Cancel>Eye Chop>Sweep\n"
               )
            )
            .skinName(Component.literal("Royal"))
            .skinName(Component.literal("Manga"))
            .skinName(Component.literal("Nightshade"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.KC_SUMMON))
      .build();
   public static final Supplier<IPoseModifier> POSE = () -> PoseModifierGroup.builder()
         .condition(ModifierCondition.USER_NOT_MOVING)
         .modifier(PoseModifiers.parse("body.yRot += 30deg"))
         .modifier(PoseModifiers.parse("leftArm.yRot += 30deg;\nleftArm.z -= 2.1;\n", ModifierCondition.LEFT_ARM_EMPTY))
         .modifier(PoseModifiers.parse("rightArm.yRot += 30deg;\nrightArm.z += 2.1;\n", ModifierCondition.RIGHT_ARM_EMPTY_OR_ITEM))
         .modifier(PoseModifiers.parse("leftLeg.z -= 1;\nrightLeg.z += 1.5;\n\nrightLeg.yRot += 45deg;\n"))
         .build();
   public static final KnockdownAttack<KingCrimsonEntity> SWEEP = (KnockdownAttack<KingCrimsonEntity>)((KnockdownAttack<KingCrimsonEntity>)((KnockdownAttack<KingCrimsonEntity>)((KnockdownAttack<KingCrimsonEntity>)((KnockdownAttack<KingCrimsonEntity>)new KnockdownAttack<>(
                     0, 10, 20, 0.85F, 5.0F, 20, 1.5F, 0.4F, 0.3F, 35
                  )
                  .withAnim(KingCrimsonEntity.State.SWEEP))
               .withImpactSound(JSoundRegistry.IMPACT_4))
            .withBlockStun(6))
         .withExtraHitBox(1.0))
      .withInfo(Component.literal("Sweep"), Component.literal("quick combo finisher, knocks down"));
   public static final SimpleMultiHitAttack<KingCrimsonEntity> DUAL_CHOP = ((SimpleMultiHitAttack<KingCrimsonEntity>)((SimpleMultiHitAttack<KingCrimsonEntity>)new SimpleMultiHitAttack<>(
               40, 23, 0.85F, 4.0F, 21, 1.5F, 0.2F, -0.1F, IntSet.of(10, 16)
            )
            .noLoopPrevention())
         .withSound(JSoundRegistry.KC_DUAL_CHOP))
      .withCrouchingVariant(SWEEP)
      .withImpactSound(JSoundRegistry.IMPACT_4)
      .withInfo(Component.literal("Dual Chop"), Component.literal("quick combo starter"));
   public static final BarrageAttack<KingCrimsonEntity> BARRAGE_FINISHER = (BarrageAttack<KingCrimsonEntity>)((BarrageAttack<KingCrimsonEntity>)((BarrageAttack<KingCrimsonEntity>)((BarrageAttack<KingCrimsonEntity>)new BarrageAttack<>(
                  0, 0, 50, 0.85F, 1.0F, 10, 1.5F, 1.1F, 0.0F, 3
               )
               .withImpactSound(JSoundRegistry.IMPACT_6))
            .withHitSpark(JParticleType.HIT_SPARK_2))
         .withLaunch())
      .withInfo(Component.literal("Barrage (Final Hit)"), Component.empty());
   public static final MainBarrageAttack<KingCrimsonEntity> BARRAGE = new MainBarrageAttack<KingCrimsonEntity>(
         280, 0, 40, 0.85F, 1.0F, 20, 1.5F, 0.1F, 0.0F, 3, Blocks.OBSIDIAN.defaultDestroyTime()
      )
      .withFinisher(36, BARRAGE_FINISHER)
      .withSound(JSoundRegistry.KC_BARRAGE)
      .withInfo(Component.literal("Barrage"), Component.literal("fast reliable combo starter/extender/finisher, medium stun, knocks back"));
   public static final KnockdownAttack<KingCrimsonEntity> OVERHEAD_HOOK = (KnockdownAttack<KingCrimsonEntity>)((KnockdownAttack<KingCrimsonEntity>)((KnockdownAttack<KingCrimsonEntity>)((KnockdownAttack<KingCrimsonEntity>)((KnockdownAttack<KingCrimsonEntity>)((KnockdownAttack<KingCrimsonEntity>)new KnockdownAttack<>(
                        0, 22, 32, 0.85F, 9.0F, 11, 2.0F, 1.5F, 0.0F, 35
                     )
                     .withSound(JSoundRegistry.KC_HEAVY2))
                  .withHitSpark(JParticleType.HIT_SPARK_3))
               .withBlockStun(10))
            .withHyperArmor())
         .withLaunch())
      .withInfo(Component.literal("Overhead Hook"), Component.literal("long windup, knockdown"));
   public static final SimpleAttack<KingCrimsonEntity> VERTICAL_CHOP = new SimpleAttack<KingCrimsonEntity>(0, 12, 19, 0.85F, 6.0F, 25, 1.5F, 0.6F, 0.0F)
      .withFollowup(OVERHEAD_HOOK)
      .withFollowupFrame(7)
      .withSound(JSoundRegistry.KC_HEAVY)
      .withImpactSound(JSoundRegistry.IMPACT_9)
      .withExtraHitBox(0.0, 0.5, 1.0)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withInfo(
         Component.literal("Vertical Chop"), Component.literal("medium windup combo starter, has a true followup in the form of a slow, armored knockdown")
      );
   public static final BloodThrowAttack<KingCrimsonEntity> BLOOD_THROW = (BloodThrowAttack<KingCrimsonEntity>)new BloodThrowAttack<>(200, 10, 15, 1.0F)
      .withInfo(
         Component.literal("Blood Throw"), Component.literal("throws a stunning, blinding blood projectile, crouch while it comes out for higher speed")
      );
   public static final SimpleAttack<KingCrimsonEntity> EYE_CHOP = new SimpleAttack<KingCrimsonEntity>(0, 20, 29, 1.0F, 9.0F, 27, 1.75F, 0.7F, -0.3F)
      .withCrouchingVariant(BLOOD_THROW)
      .withSound(JSoundRegistry.KC_EYE_CHOP)
      .withImpactSound(JSoundRegistry.IMPACT_9)
      .withAction(EffectAction.inflict(MobEffects.BLINDNESS, 200, 0))
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withExtraHitBox(0.0, 0.5, 1.0)
      .withBlockStun(4)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.HIGH)
      .withInfo(Component.literal("Eye Chop"), Component.literal("blindness on hit, combo starter, low blockstun"));
   public static final KCDonutAttack<KingCrimsonEntity> DONUT = (KCDonutAttack<KingCrimsonEntity>)((KCDonutAttack<KingCrimsonEntity>)((KCDonutAttack<KingCrimsonEntity>)((KCDonutAttack<KingCrimsonEntity>)((KCDonutAttack<KingCrimsonEntity>)((KCDonutAttack<KingCrimsonEntity>)new KCDonutAttack<>(
                        48, 30, 48, 1.0F, 14.0F, 10, 1.75F, 1.5F, 0.1F
                     )
                     .withSound(JSoundRegistry.KC_DONUT))
                  .withImpactSound(JSoundRegistry.IMPACT_7))
               .withHitSpark(JParticleType.HIT_SPARK_3))
            .withHyperArmor())
         .withLaunch())
      .withInfo(Component.literal("Donut"), Component.literal("slow, uninterruptable, extremely damaging launcher"));
   public static final EpitaphAttack EPITAPH = new EpitaphAttack(480, 4, 34, -1.0F)
      .withInfo(Component.literal("Epitaph"), Component.literal("0.2s windup, 1.5s counter, combo starter. Cannot be buffered."));
   public static final PredictionMove<KingCrimsonEntity> PREDICTION = new PredictionMove<KingCrimsonEntity>(160, 4, 104, -1.0F)
      .withCrouchingVariant(EPITAPH)
      .withSound(JSoundRegistry.KC_EPITAPH)
      .withInfo(
         Component.literal("Prediction/Move Cancel"),
         Component.literal(
            "This move cannot be buffered.\nShows the projected future location of nearby entities, using Time Erase will force them to the projected locations. (20s TE cooldown)\nWhile predicting, you are slowed down.\nMove Cancel - Using Special 3 during any move cancels it and puts Time Erase on a 7s cooldown. (But does not require TE to be usable)"
         )
      );
   public static final TimeEraseMove TIME_ERASE = new TimeEraseMove(1000, 5, 15, 1.0F, 120)
      .withInfo(Component.literal("Time Erase"), Component.literal("6 seconds duration, cancellable by doing anything with King Crimson"));
   public static final TimeSkipMove<KingCrimsonEntity> TIME_SKIP = (TimeSkipMove<KingCrimsonEntity>)new TimeSkipMove<>(300, 16.0, 2, 2, 1.0F)
      .withSound(JSoundRegistry.TE_TP)
      .withParticles()
      .withInfo(Component.literal("Timeskip"), Component.literal("16m range"));
   public static final KingCrimsonTossMove TOSS = new KingCrimsonTossMove(0, 1, 1, 0.75F, 0.13F).withAnim(KingCrimsonEntity.State.ITEM_TOSS);
   public static final TossChargeMove<KingCrimsonEntity> TOSS_CHARGE = new TossChargeMove<KingCrimsonEntity>(70, 21, 40, 1.0F, 10).withFollowup(TOSS);
   private static final EntityDataAccessor<Integer> TIME_ERASE_TIME = SynchedEntityData.defineId(KingCrimsonEntity.class, EntityDataSerializers.INT);

   public KingCrimsonEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.KING_CRIMSON.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(1.0F, 0.0F, 0.0F), new Vector3f(0.9F, 0.5F, 0.7F), new Vector3f(1.0F, 0.4F, 0.4F), new Vector3f(0.3F, 0.0F, 0.5F)
      };
   }

   public int getTETime() {
      return (Integer)this.entityData.get(TIME_ERASE_TIME);
   }

   public void setTETime(int teTime) {
      this.entityData.set(TIME_ERASE_TIME, teTime);
   }

   private static void registerMoves(MoveMap<KingCrimsonEntity, KingCrimsonEntity.State> moves) {
      moves.register(MoveClass.LIGHT, DUAL_CHOP, KingCrimsonEntity.State.DUAL_CHOP).withCrouchingVariant(KingCrimsonEntity.State.SWEEP);
      moves.register(MoveClass.HEAVY, VERTICAL_CHOP, KingCrimsonEntity.State.HEAVY).withFollowup(KingCrimsonEntity.State.OVERHEAD);
      moves.register(MoveClass.BARRAGE, BARRAGE, KingCrimsonEntity.State.BARRAGE);
      moves.register(MoveClass.SPECIAL1, EYE_CHOP, KingCrimsonEntity.State.EYE_CHOP).withCrouchingVariant(KingCrimsonEntity.State.BLOOD_THROW);
      moves.register(MoveClass.SPECIAL2, DONUT, KingCrimsonEntity.State.DONUT);
      moves.register(MoveClass.SPECIAL3, PREDICTION, KingCrimsonEntity.State.PREDICT).withCrouchingVariant(KingCrimsonEntity.State.EPITAPH);
      moves.register(MoveClass.ULTIMATE, TIME_ERASE, KingCrimsonEntity.State.TIME_ERASE);
      moves.register(MoveClass.UTILITY, TIME_SKIP, KingCrimsonEntity.State.TIME_SKIP);
      moves.register(MoveClass.TOSS, TOSS_CHARGE, KingCrimsonEntity.State.ITEM_TOSS_CHARGE).withFollowup(KingCrimsonEntity.State.ITEM_TOSS);
   }

   @Override
   protected void defineSynchedData() {
      super.defineSynchedData();
      this.getEntityData().define(TIME_ERASE_TIME, 0);
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      switch (moveClass) {
         case ULTIMATE:
            if (super.initMove(moveClass)) {
               return true;
            } else {
               if (this.canAttack() && this.getTETime() > 0) {
                  this.getTimeEraseMove().cancelTE(this);
                  return true;
               }

               return false;
            }
         case SPECIAL3:
            LivingEntity user = this.getUserOrThrow();
            boolean start = this.getMoveStun() <= 0;
            if (start) {
               return super.initMove(moveClass);
            }

            this.moveCancel();
            CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(user);
            if (cooldowns.getCooldown(CooldownType.STAND_ULTIMATE) < 140) {
               cooldowns.setCooldown(CooldownType.STAND_ULTIMATE, 140);
            }

            Vec3 oPos = user.position();
            AABB bBox = user.getBoundingBox();
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            buf.writeVarInt(2);
            buf.writeDouble(oPos.x);
            buf.writeDouble(oPos.y);
            buf.writeDouble(oPos.z);
            buf.writeDouble(bBox.getXsize());
            buf.writeDouble(bBox.getYsize());
            buf.writeDouble(bBox.getZsize());
            ServerChannelFeedbackPacket.send(JUtils.around((ServerLevel)this.level(), oPos, 128.0), buf);
            if (user instanceof ServerPlayer player) {
               NetworkManager.sendToPlayer(player, JPacketRegistry.S2C_EPITAPH_STATE, new FriendlyByteBuf(Unpooled.buffer().writeBoolean(false)));
            }

            return true;
         case UTILITY:
            if (this.getTETime() > 0) {
               this.getTimeEraseMove().cancelTE(this);
            }

            return super.initMove(moveClass);
         default:
            if (moveClass == MoveClass.HEAVY && this.getState() == KingCrimsonEntity.State.HEAVY && this.queuedMove == MoveInputType.HEAVY) {
               this.queuedMove = null;
            }

            return super.initMove(moveClass);
      }
   }

   @Override
   public void queueMove(MoveInputType type) {
      if (this.getState() != KingCrimsonEntity.State.HEAVY && this.getState() != KingCrimsonEntity.State.OVERHEAD || type != MoveInputType.HEAVY) {
         super.queueMove(type);
      }
   }

   public void moveCancel() {
      this.getMoveMap().findMoveByType(PredictionMove.class).ifPresent(m -> m.cancelPrediction(this));
      this.setCurrentMove(null);
      this.queuedMove = null;
      this.setMoveStun(2);
      this.setState(KingCrimsonEntity.State.IDLE);
      this.setReset(true);
   }

   @Override
   public void desummon() {
      if (this.getTETime() < 1) {
         super.desummon();
      } else {
         this.getTimeEraseMove().cancelTE(this);
      }
   }

   @NonNull
   protected AABB makeBoundingBox() {
      if (this.getTETime() > 0) {
         double x = this.getX();
         double y = this.getY();
         double z = this.getZ();
         return new AABB(x, y, z, x, y + 0.1, z);
      } else {
         return super.makeBoundingBox();
      }
   }

   public TimeEraseMove getTimeEraseMove() {
      return this.getMove(TimeEraseMove.class);
   }

   @NonNull
   public KingCrimsonEntity getThis() {
      return this;
   }

   protected KingCrimsonEntity.State[] getStateValues() {
      return KingCrimsonEntity.State.values();
   }

   public KingCrimsonEntity.State getBlockState() {
      return KingCrimsonEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<KingCrimsonEntity> {
      IDLE(AzCommand.create("base_controller", "animation.kingcrimson.idle", AzPlayBehaviors.LOOP)),
      DUAL_CHOP(Attacks.createAnimationCommand("base_controller", "animation.kingcrimson.dual_chop", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.kingcrimson.block", AzPlayBehaviors.LOOP)),
      OVERHEAD(Attacks.createAnimationCommand("base_controller", "animation.kingcrimson.overhead", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      DONUT(Attacks.createAnimationCommand("base_controller", "animation.kingcrimson.donut", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.kingcrimson.barrage", AzPlayBehaviors.LOOP)),
      EYE_CHOP(Attacks.createAnimationCommand("base_controller", "animation.kingcrimson.eye_chop", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      TIME_ERASE(Attacks.createAnimationCommand("base_controller", "animation.kingcrimson.time_erase", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      EPITAPH(Attacks.createAnimationCommand("base_controller", "animation.kingcrimson.epitaph", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      HEAVY(Attacks.createAnimationCommand("base_controller", "animation.kingcrimson.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOOD_THROW(Attacks.createAnimationCommand("base_controller", "animation.kingcrimson.bloodthrow", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      PREDICT(Attacks.createAnimationCommand("base_controller", "animation.kingcrimson.predict", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      COUNTER_MISS(Attacks.createAnimationCommand("base_controller", "animation.kingcrimson.counter_miss", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      SWEEP(Attacks.createAnimationCommand("base_controller", "animation.kingcrimson.sweep", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      TIME_SKIP(Attacks.createAnimationCommand("base_controller", "animation.kingcrimson.idle", AzPlayBehaviors.LOOP)),
      ITEM_TOSS_CHARGE(Attacks.createAnimationCommand("base_controller", "itemthrow_charge", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ITEM_TOSS(Attacks.createAnimationCommand("base_controller", "itemthrow", AzPlayBehaviors.PLAY_ONCE));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(KingCrimsonEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
