package net.arna.jcraft.common.spec;

import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.MoveSelectionResult;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHamonComponent;
import net.arna.jcraft.api.registry.JAdvancementTriggerRegistry;
import net.arna.jcraft.api.registry.JParticleTypeRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JSpecTypeRegistry;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.api.spec.SpecData;
import net.arna.jcraft.api.spec.SpecType;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.ai.AttackerBrainInfo;
import net.arna.jcraft.common.attack.actions.LaunchUpAction;
import net.arna.jcraft.common.attack.actions.LungeAction;
import net.arna.jcraft.common.attack.actions.NotifyHamonStompAction;
import net.arna.jcraft.common.attack.actions.UserAnimationAction;
import net.arna.jcraft.common.attack.conditions.HamonBreathCondition;
import net.arna.jcraft.common.attack.conditions.HamonChargeCondition;
import net.arna.jcraft.common.attack.conditions.HamonOverdriveCondition;
import net.arna.jcraft.common.attack.conditions.HamonSendoWaveKickAerialCondition;
import net.arna.jcraft.common.attack.conditions.HamonSendoWaveKickGroundedCondition;
import net.arna.jcraft.common.attack.conditions.HamonWaveCondition;
import net.arna.jcraft.common.attack.conditions.HamonZoomPunchCondition;
import net.arna.jcraft.common.attack.moves.hamon.ChargeHamonMove;
import net.arna.jcraft.common.attack.moves.hamon.ImproviserAttack;
import net.arna.jcraft.common.attack.moves.hamon.ImproviserMove;
import net.arna.jcraft.common.attack.moves.hamon.RippleAttack;
import net.arna.jcraft.common.attack.moves.hamon.SendoAttack;
import net.arna.jcraft.common.attack.moves.hamon.ZoomPunchAttack;
import net.arna.jcraft.common.attack.moves.shared.NoOpMove;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.SpecAnimationState;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.JumpControl;

public class HamonSpec extends JSpec<HamonSpec, HamonSpec.State> {
   public static final MoveSet<HamonSpec, HamonSpec.State> MOVE_SET = MoveSetManager.create(
      JSpecTypeRegistry.HAMON, HamonSpec::registerMoves, HamonSpec.class, HamonSpec.State.class
   );
   public static final SpecData DATA = SpecData.builder()
      .name(Component.translatable("spec.jcraft.hamon"))
      .description(Component.literal("Versatility perfected"))
      .details(
         Component.literal(
            "PASSIVE: Hamon breathing\nYour Hamon charges passively while you can breathe, or faster while you actively hold down Charge Hamon.\nThe speed of charging depends on your health.\nYou can use Hamon to empower your standard jabs into far more powerful and versatile tools."
         )
      )
      .build();
   public static final float MAX_CHARGE = 20.0F;
   private boolean useHamonNext = false;
   private float charge = 0.0F;
   private final CommonHamonComponent hamon;
   public static final ChargeHamonMove CHARGE_HAMON = new ChargeHamonMove(1200, 0.0F, 1)
      .withCondition(HamonBreathCondition.of(1800))
      .withInfo(Component.literal("Charge Hamon"), Component.literal("Hold to charge Hamon. Slows you down while active."));
   public static final SimpleAttack<HamonSpec> FOCUS_STRIKE = ((SimpleAttack<HamonSpec>)((SimpleAttack<HamonSpec>)new SimpleAttack<>(0, 8, 14, 1.5F, 5.0F, 11, 1.5F, 1.0F, 0.0F)
            .withImpactSound(JSoundRegistry.IMPACT_6))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInitAction(UserAnimationAction.play("hm.fcs").force())
      .withInfo(
         Component.literal("Focus Strike"),
         Component.literal("Charge with hamon for Zoom Punch, a slow yet far-reaching, launching strike. Can take one hit without being stopped.")
      );
   public static final ZoomPunchAttack ZOOM_PUNCH = new ZoomPunchAttack(0, 18, 24, 1.0F, 7.0F, 13, 1.5F, 1.5F, -0.5F)
      .withSound(JSoundRegistry.HAMON_CRASH)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withImpactSound(JSoundRegistry.HAMON_CRACKLE_IMPACT)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withLaunch()
      .withCondition(HamonChargeCondition.atLeast(6.7F))
      .withCondition(HamonZoomPunchCondition.of(1800))
      .withExtraHitBox(1.5)
      .withExtraHitBox(-0.5, 0.0, 1.5)
      .withHyperArmor()
      .withMobilityType(MobilityType.DASH)
      .withInfo(Component.literal("Zoom Punch"), Component.literal("Slow, hyper-armored punch with great reach, launches victims away."));
   public static final SimpleAttack<HamonSpec> STOMP = ((SimpleAttack<HamonSpec>)((SimpleAttack<HamonSpec>)((SimpleAttack<HamonSpec>)new SimpleAttack<>(0, 7, 13, 1.0F, 3.0F, 9, 1.25F, 0.5F, 0.4F)
               .withImpactSound(JSoundRegistry.IMPACT_4))
            .withHitSpark(JParticleType.HIT_SPARK_1))
         .withStaticY())
      .withAction(NotifyHamonStompAction.run())
      .withInfo(Component.literal("Stomp"), Component.literal("Charge with hamon for Ripple, a powerful stomp that creates a Hamon Wave."));
   public static final RippleAttack RIPPLE_ATTACK = new RippleAttack(0, 9, 17, 1.1F, 6.0F, 18, 1.6F, 1.0F, 0.4F)
      .withSound(JSoundRegistry.HAMON_ECHO)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withStaticY()
      .withCondition(HamonChargeCondition.atLeast(15.0F))
      .withCondition(HamonWaveCondition.of(1800))
      .withAnim(HamonSpec.State.RIPPLE)
      .markRanged()
      .withInfo(Component.literal("Ripple"), Component.literal("Creates an expanding, horizontal wave of Hamon."));
   public static final SimpleAttack<HamonSpec> KNEE_THRUST = ((SimpleAttack<HamonSpec>)((SimpleAttack<HamonSpec>)new SimpleAttack<>(100, 12, 19, 1.0F, 5.0F, 20, 1.5F, 1.0F, -0.1F)
            .withImpactSound(JSoundRegistry.IMPACT_3))
         .withHitSpark(JParticleType.HIT_SPARK_1))
      .withInitAction(LungeAction.lunge(0.5F, 0.25F))
      .withInfo(
         Component.literal("Knee Thrust"),
         Component.literal("Charge with hamon for Sendo Wave Kick, which knocks the enemy down, and then props them back up with an aftershock of hamon.")
      );
   public static final SendoAttack SENDO_KICK = new SendoAttack(100, 12, 19, 1.0F, 6.5F, 20, 1.6F, 2.0F, -0.1F)
      .withSound(JSoundRegistry.HAMON_SWOOSH)
      .withImpactSound(JSoundRegistry.HAMON_CRACKLE_IMPACT)
      .withCondition(HamonChargeCondition.atLeast(6.7F))
      .withCondition(HamonSendoWaveKickAerialCondition.of(1800))
      .withInitAction(LungeAction.lunge(0.5F, 0.25F))
      .withLaunch()
      .withMobilityType(MobilityType.DASH)
      .withInfo(Component.literal("Sendo Wave Kick"), Component.literal(""));
   public static final SimpleAttack<HamonSpec> UPPERCUT = ((SimpleAttack<HamonSpec>)((SimpleAttack<HamonSpec>)new SimpleAttack<>(0, 10, 16, 1.0F, 6.0F, 18, 1.5F, 1.0F, -0.4F)
            .withImpactSound(JSoundRegistry.IMPACT_3))
         .withHitSpark(JParticleType.HIT_SPARK_1))
      .withAction(LaunchUpAction.launchUp(1.0F))
      .withAerialVariant(KNEE_THRUST)
      .withInfo(
         Component.literal("Uppercut"),
         Component.literal("Charge with hamon for Sendo Punch, which knocks the enemy down, and then props them back up with an aftershock of hamon.")
      );
   public static final SendoAttack SENDO_UPPERCUT = new SendoAttack(0, 10, 16, 1.0F, 6.5F, 18, 1.5F, 1.0F, -0.4F)
      .withSound(JSoundRegistry.HAMON_SWOOSH)
      .withImpactSound(JSoundRegistry.HAMON_CRACKLE_IMPACT)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withCondition(HamonChargeCondition.atLeast(6.7F))
      .withCondition(HamonSendoWaveKickGroundedCondition.of(1800))
      .withAction(LaunchUpAction.launchUp(1.0F))
      .withAerialVariant(SENDO_KICK)
      .withMobilityType(MobilityType.DASH)
      .withInfo(
         Component.literal("Sendo Uppercut"),
         Component.literal("Charge with hamon for Sendo Punch, which knocks the enemy down, and then props them back up with an aftershock of hamon.")
      );
   public static final ImproviserAttack IMPROVISER = new ImproviserAttack(0, 8, 19, 1.0F, 6.5F, 12, 1.6F, 2.0F, -0.1F)
      .withLaunch()
      .withSound(JSoundRegistry.HAMON_RING)
      .withImpactSound(JSoundRegistry.HAMON_CRACKLE_IMPACT)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withCondition(HamonChargeCondition.atLeast(6.0F))
      .withCondition(HamonSendoWaveKickGroundedCondition.of(-1))
      .withInfo(
         Component.literal("Improviser Attack"),
         Component.literal(
            "When attacking with a weapon, does a Hamon-infused strike with it.\nCan infuse projectiles such as arrows and tridents with ripple."
         )
      );
   public static final ImproviserMove IMPROVISER_MOVE = new ImproviserMove(1200, 0.25F, 1)
      .withCondition(HamonChargeCondition.atLeast(0.25F))
      .withSound(JSoundRegistry.HAMON_EXHALE)
      .withInfo(
         Component.literal("Improviser Move"),
         Component.literal("Exhales, surging hamon  through your body and into your hands, allowing for situational hamon application.\nHeld input.")
      );
   public static final NoOpMove<HamonSpec> EMPOWER = (NoOpMove<HamonSpec>)new NoOpMove<>()
      .withInfo(Component.literal("Empower Move"), Component.literal("Empowers your standard jabs into far more powerful and versatile tools."));
   private final ZoomPunchAttack zoomPunchAttack = ZOOM_PUNCH.copy();
   private final RippleAttack rippleAttack = RIPPLE_ATTACK.copy();
   private final SendoAttack sendoKick = SENDO_KICK.copy().markAerialVariant();
   private final SendoAttack sendoUppercut = SENDO_UPPERCUT.copy();
   private final HamonOverdriveCondition overdriveCondition = HamonOverdriveCondition.of(1800);

   public HamonSpec(LivingEntity livingEntity) {
      super((SpecType)JSpecTypeRegistry.HAMON.get(), livingEntity);
      this.hamon = JComponentPlatformUtils.getHamon(this.user);
      this.zoomPunchAttack.onRegister(MoveClass.HEAVY);
      this.rippleAttack.onRegister(MoveClass.SPECIAL1);
      this.sendoUppercut.onRegister(MoveClass.SPECIAL2);
      this.sendoKick.onRegister(MoveClass.SPECIAL2);
   }

   private static void registerMoves(MoveMap<HamonSpec, HamonSpec.State> moves) {
      moves.register(MoveClass.LIGHT, IMPROVISER, CooldownType.LIGHT, HamonSpec.State.IMPROVISER);
      moves.register(MoveClass.HEAVY, FOCUS_STRIKE, CooldownType.HEAVY, null);
      moves.register(MoveClass.BARRAGE, EMPOWER, CooldownType.BARRAGE, null);
      moves.register(MoveClass.SPECIAL1, STOMP, CooldownType.SPECIAL1, HamonSpec.State.STOMP);
      moves.register(MoveClass.SPECIAL2, UPPERCUT, CooldownType.SPECIAL2, HamonSpec.State.UPPERCUT).withAerialVariant(HamonSpec.State.SENDO);
      moves.register(MoveClass.SPECIAL3, IMPROVISER_MOVE, CooldownType.SPECIAL3, null);
      moves.register(MoveClass.ULTIMATE, CHARGE_HAMON, CooldownType.ULTIMATE, null);
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      if (moveClass == MoveClass.BARRAGE && this.overdriveCondition.test(this)) {
         this.setUseHamonNext(!this.useHamonNext);
         if (this.useHamonNext) {
            this.flashHamonSurge();
         }

         return true;
      } else {
         return super.initMove(moveClass);
      }
   }

   private void flashHamonSurge() {
      ServerLevel level = (ServerLevel)this.user.level();
      JCraft.createParticle(level, this.user.getX(), this.user.getY(), this.user.getZ(), JParticleType.FLASH);
      ClientboundLevelParticlesPacket packet = new ClientboundLevelParticlesPacket(
         (SimpleParticleType)JParticleTypeRegistry.HAMON_SPARK.get(),
         false,
         this.user.getX(),
         this.user.getY(),
         this.user.getZ(),
         1.0F,
         1.0F,
         1.0F,
         1.0F,
         10
      );

      for (ServerPlayer tracker : JUtils.around(level, this.user.position(), 128.0)) {
         tracker.connection.send(packet);
      }

      this.playAttackerSound((SoundEvent)JSoundRegistry.HAMON_SURGE.get(), 1.0F, 1.0F, true, false);
   }

   @Override
   public boolean handleMove(MoveClass moveClass) {
      if (moveClass == MoveClass.LIGHT) {
         if (!(this.curMove instanceof ImproviserMove)) {
            return false;
         }

         this.cancelMove(false);
      }

      return super.handleMove(moveClass);
   }

   @Override
   protected AbstractMove<?, ? super HamonSpec> overrideMoveSelection(AbstractMove<?, ? super HamonSpec> original, boolean crouching, boolean aerial) {
      if (this.willUseHamonNext()) {
         if (this.getCurrentMove() instanceof ChargeHamonMove && !(original instanceof ChargeHamonMove)) {
            this.cancelMove();
         }

         return switch (original.getMoveClass()) {
            case HEAVY -> this.zoomPunchAttack;
            case SPECIAL1 -> this.rippleAttack;
            case SPECIAL2 -> aerial ? this.sendoKick : this.sendoUppercut;
            default -> super.overrideMoveSelection(original, crouching, aerial);
         };
      }
      return super.overrideMoveSelection(original, crouching, aerial);
   }

   public boolean willUseHamonNext() {
      return this.useHamonNext || this.getCurrentMove() instanceof ChargeHamonMove;
   }

   @Override
   public void tickSpec() {
      super.tickSpec();
      if (!this.getEntityWorld().isClientSide && (this.user == null || !this.user.isSpectator())) {
         if (this.moveStun <= 0 && (this.user == null || this.user.getAirSupply() == this.user.getMaxAirSupply())) {
            if (this.charge < 20.0F) {
               float add = 0.1F;
               if (this.user != null) {
                  float healthRatio = this.user.getHealth() / this.user.getMaxHealth();
                  add *= healthRatio;
               }

               this.charge += add;
            }

            this.hamon.setHamonCharge(this.charge);
            if (this.charge >= 20.0F && this.user instanceof ServerPlayer player) {
               JAdvancementTriggerRegistry.HAMON1.trigger(player);
            }
         }

         if (this.hamon.getLastZoomPunchedTick() >= 0) {
            this.hamon.increaseLastZoomPunchedTick();
         }

         if (this.hamon.getLastSendoedTick() >= 0) {
            this.hamon.increaseLastSendoedTick();
         }

         if (this.hamon.getLastSendoAiredTick() >= 0) {
            this.hamon.increaseLastSendoAiredTick();
         }

         if (this.hamon.getLastStompedTick() >= 0) {
            this.hamon.increaseLastStompedTick();
         }

         this.zoomPunchAttack.tick(this);
         this.rippleAttack.tick(this);
         this.sendoKick.tick(this);
         this.sendoUppercut.tick(this);
      }
   }

   @Override
   public List<AbstractMove<?, ? super HamonSpec>> allAttacks() {
      List<AbstractMove<?, ? super HamonSpec>> base = super.allAttacks();
      List<AbstractMove<?, ? super HamonSpec>> attacks = new ArrayList<>(base);
      java.util.Collections.addAll(attacks, this.zoomPunchAttack, this.rippleAttack, this.sendoKick, this.sendoUppercut);
      return attacks;
   }

   @Override
   public MoveSelectionResult overrideMoveExecution(
      AbstractMove<?, ? super HamonSpec> selectedAttack,
      AttackerBrainInfo info,
      Mob mob,
      LivingEntity target,
      JumpControl mobJumpControl,
      StandEntity<?, ?> enemyStand,
      AbstractMove<?, ?> enemyAttack,
      double distance,
      int enemyMoveStun,
      int stunTicks
   ) {
      if ((selectedAttack instanceof ZoomPunchAttack zoomPunch || selectedAttack instanceof RippleAttack ripple || selectedAttack instanceof SendoAttack var14)
         && !this.willUseHamonNext()
         && (double)this.charge >= 10.0) {
         this.useHamonNext = true;
         this.flashHamonSurge();
      }

      return MoveSelectionResult.PASS;
   }

   public void processTarget(@NonNull LivingEntity target) {
      if (target == null) {
         throw new NullPointerException("target is marked non-null but is null");
      } else if (target.isInvertedHealAndHarm() || JServerConfig.PLAYER_VAMPS_DIE_TO_HAMON.getValue() && JUtils.getSpec(target) instanceof VampireSpec) {
         target.hurt(target.damageSources().indirectMagic(this.user, null), 1.5F);
         target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 10, 0, false, true));
         target.setRemainingFireTicks(10);
      }
   }

   public void drainCharge(float reduction) {
      this.charge = Mth.clamp(this.charge - reduction, 0.0F, 20.0F);
      this.hamon.setHamonCharge(this.charge);
   }

   public void flashClientHamonBar() {
      this.hamon.setHamonizeReady(true);
   }

   public void updateClientHamonBar() {
      this.hamon.setHamonizeReady(this.willUseHamonNext());
   }

   public void setUseHamonNext(boolean use) {
      this.useHamonNext = use;
      if (use && this.user instanceof ServerPlayer player) {
         JAdvancementTriggerRegistry.HAMON2.trigger(player);
      }

      this.updateClientHamonBar();
   }

   public HamonSpec getThis() {
      return this;
   }

   public float getCharge() {
      return this.charge;
   }

   public static enum State implements SpecAnimationState<HamonSpec> {
      FOCUS_STRIKE("hm.fcs"),
      ZOOM_PUNCH_HIGH("hm.zp.hi"),
      ZOOM_PUNCH_MID("hm.zp.mi"),
      ZOOM_PUNCH_LOW("hm.zp.lo"),
      SENDO("hm.snd"),
      UPPERCUT("hm.uct"),
      STOMP("hm.stm"),
      RIPPLE("hm.rpl"),
      IMPROVISER("hm.imp.r");

      private final String key;

      private State(String key) {
         this.key = key;
      }

      public String getKey(HamonSpec spec) {
         return this.key;
      }
   }
}
