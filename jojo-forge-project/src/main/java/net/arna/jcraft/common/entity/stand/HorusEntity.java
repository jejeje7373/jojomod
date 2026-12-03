package net.arna.jcraft.common.entity.stand;

import java.lang.ref.WeakReference;
import java.util.Objects;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.actions.PlaySoundAction;
import net.arna.jcraft.common.attack.moves.horus.ChasingFreezeAttack;
import net.arna.jcraft.common.attack.moves.horus.HorusBarrageAttack;
import net.arna.jcraft.common.attack.moves.horus.HorusDetonateAttack;
import net.arna.jcraft.common.attack.moves.horus.HorusDivekickAttack;
import net.arna.jcraft.common.attack.moves.horus.IceLanceAttack;
import net.arna.jcraft.common.attack.moves.horus.IcicleFireAttack;
import net.arna.jcraft.common.attack.moves.horus.PerfectFreezeAttack;
import net.arna.jcraft.common.attack.moves.horus.ScatterAttack;
import net.arna.jcraft.common.attack.moves.horus.StompAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleHoldableMove;
import net.arna.jcraft.common.entity.projectile.LargeIcicleProjectile;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.FrostWalkerEnchantment;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameRules.BooleanValue;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public class HorusEntity extends StandEntity<HorusEntity, HorusEntity.State> {
   public static final MoveSet<HorusEntity, HorusEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.HORUS, HorusEntity::registerMoves, HorusEntity.class, HorusEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.horus"))
            .proCount(2)
            .conCount(2)
            .freeSpace(Component.literal("BNBs:\n    -bad birdie\n    Light~Light>dash>crouch.Light\n\n"))
            .skinName(Component.literal("Pearl"))
            .skinName(Component.literal("Dual"))
            .skinName(Component.literal("Evil Incarnation"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.HORUS_SUMMON))
      .build();
   public static final SimpleAttack<HorusEntity> LIGHT_CROUCHING_FOLLOWUP = (SimpleAttack<HorusEntity>)((SimpleAttack<HorusEntity>)((SimpleAttack<HorusEntity>)((SimpleAttack<HorusEntity>)((SimpleAttack<HorusEntity>)((SimpleAttack<HorusEntity>)new SimpleAttack<>(
                        0, 15, 25, 0.75F, 7.0F, 25, 1.85F, 1.5F, 0.2F
                     )
                     .withAnim(HorusEntity.State.IMPALE))
                  .withImpactSound(JSoundRegistry.IMPACT_9))
               .withBlockStun(25))
            .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Impale"), Component.literal("slow reset tool, high stun and blockstun"));
   public static final SimpleAttack<HorusEntity> LIGHT_FOLLOWUP = ((SimpleAttack<HorusEntity>)new SimpleAttack<>(0, 9, 13, 0.75F, 6.0F, 10, 1.5F, 1.0F, 0.2F)
         .withAnim(HorusEntity.State.LIGHT_FOLLOWUP))
      .withCrouchingVariant(LIGHT_CROUCHING_FOLLOWUP)
      .withImpactSound(JSoundRegistry.IMPACT_3)
      .withLaunch()
      .withBlockStun(4)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withInfo(Component.literal("Finisher"), Component.literal("quick combo finisher"));
   public static final SimpleAttack<HorusEntity> LIGHT_LOW = (SimpleAttack<HorusEntity>)((SimpleAttack<HorusEntity>)((SimpleAttack<HorusEntity>)new SimpleAttack<>(
               9, 5, 9, 0.95F, 4.0F, 8, 1.25F, 0.25F, 0.5F
            )
            .withImpactSound(JSoundRegistry.IMPACT_9))
         .withHitAnimation(CommonHitPropertyComponent.HitAnimation.LOW))
      .withInfo(Component.literal("Low Claw"), Component.literal("faster and further hitting than standing, but doesn't combo into anything"));
   public static final SimpleAttack<HorusEntity> LIGHT_AIR = (SimpleAttack<HorusEntity>)((SimpleAttack<HorusEntity>)new SimpleAttack<>(
            11, 6, 11, 0.75F, 5.0F, 12, 1.5F, 0.25F, 0.5F
         )
         .withImpactSound(JSoundRegistry.IMPACT_9))
      .withInfo(Component.literal("Downward Claw"), Component.literal("quick combo starter, meant for air-to-ground"));
   public static final SimpleAttack<HorusEntity> LIGHT = SimpleAttack.<HorusEntity>lightAttack(6, 11, 0.75F, 5.0F, 12, 0.2F, 0.0F)
      .withFollowup(LIGHT_FOLLOWUP)
      .withCrouchingVariant(LIGHT_LOW)
      .withAerialVariant(LIGHT_AIR)
      .withImpactSound(JSoundRegistry.IMPACT_3)
      .withInfo(Component.literal("Slash"), Component.literal("quick combo starter, has a standing and crouching followup"));
   public static final HorusBarrageAttack<HorusEntity> BARRAGE = ((HorusBarrageAttack<HorusEntity>)new HorusBarrageAttack<>(240, 5, 80, 0.75F, 0.0F, 0, 0.0F, 0.0F, 0.0F, 5)
         .withInfo(Component.literal("Barrage"), Component.literal("4s max duration, can be held")))
      .withAction(PlaySoundAction.playSound(JSoundRegistry.HORUS_BARRAGE_FIRE));
   public static final HorusDetonateAttack DETONATE = new HorusDetonateAttack(0, 10, 12, 0.75F)
      .withAnim(HorusEntity.State.DETONATE)
      .withInfo(Component.literal("Detonate"), Component.empty());
   public static final StompAttack STOMP = new StompAttack(22, 11, 22, 0.75F, 9.0F, 12, 1.3F, 0.6F, 0.4F)
      .withFollowup(DETONATE)
      .withSound(JSoundRegistry.HORUS_STOMP)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.LOW)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withInfo(Component.literal("Stomp"), Component.literal("summons a large icicle, press Heavy again to detonate it"));
   public static final HorusDivekickAttack DIVEKICK = new HorusDivekickAttack(240, 8, 25, 8.0F, 6.0F, 19, 1.5F, 0.23F, 0.3F)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.HIGH)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withInfo(
         Component.literal("Beak Dive"),
         Component.literal("Lasts longer the lower you aim while starting the move.\nStalls the user in the air when starting.\nRemoves fall damage.")
      );
   public static final IceLanceAttack LANCE = new IceLanceAttack(80, 18, 24, 0.75F)
      .withAnim(HorusEntity.State.LANCE)
      .withInfo(Component.literal("Ice Lance"), Component.literal("Also slow, slightly higher cooldown.\nFires a large icicle that detonates after 2s."))
      .withSound(JSoundRegistry.HORUS_LANCE_CHARGE);
   public static final ScatterAttack<HorusEntity> SCATTER = new ScatterAttack<HorusEntity>(60, 16, 20, 0.75F)
      .withCrouchingVariant(LANCE)
      .withInfo(Component.literal("Scatter"), Component.literal("Relatively slow, very low cooldown.\nFires 6 icicles that bounce off walls."))
      .withSound(JSoundRegistry.HORUS_SCATTER);
   public static final IcicleFireAttack<HorusEntity> CHARGE_FIRE = (IcicleFireAttack<HorusEntity>)new IcicleFireAttack<>(0, 1, 11, 0.75F)
      .withInfo(Component.literal("Icicle Fire"), Component.empty());
   public static final SimpleHoldableMove<HorusEntity> CHARGE_ICICLE = new SimpleHoldableMove<HorusEntity>(
         0, IcicleFireAttack.MAX_ICICLE_CHARGE_TIME + 1, IcicleFireAttack.MAX_ICICLE_CHARGE_TIME, 0.75F, 9
      )
      .withFollowup(CHARGE_FIRE)
      .withArmor(3)
      .withInfo(
         Component.literal("Icicle Charge"),
         Component.literal(
            "3 armor points while charging\nCan be held, and released 0.45s in.\nIf charged fully, attack becomes unblockable and launches far."
         )
      );
   public static final ChasingFreezeAttack<HorusEntity> PLACE = (ChasingFreezeAttack<HorusEntity>)((ChasingFreezeAttack<HorusEntity>)new ChasingFreezeAttack<>(
            200, 8, 14, 0.75F
         )
         .withInfo(Component.literal("Chasing Freeze"), Component.empty()))
      .withSound(JSoundRegistry.HORUS_PlACE_CREEPING_ICE);
   public static final PerfectFreezeAttack<HorusEntity> PERFECT_FREEZE = (PerfectFreezeAttack<HorusEntity>)((PerfectFreezeAttack<HorusEntity>)new PerfectFreezeAttack<>(
            1000, 14, 30, 0.0F, 4.0F, 10, 2.5F, 0.3F, 0.0F
         )
         .withInfo(
            Component.literal("Perfect Freeze"),
            Component.literal("freezes all nearby enemies\nsummons 3 ice branches to chase opponents\nstops all nearby projectiles")
         ))
      .withSound(JSoundRegistry.HORUS_PlACE_CREEPING_ICE);
   private WeakReference<LargeIcicleProjectile> lastLargeIcicle = new WeakReference<>(null);

   public HorusEntity(Level world) {
      super((StandType)JStandTypeRegistry.HORUS.get(), world);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.2F, 0.5F, 0.8F), new Vector3f(0.3F, 0.6F, 1.0F), new Vector3f(1.0F, 0.3F, 0.7F), new Vector3f(1.0F, 0.0F, 0.0F)
      };
   }

   public LargeIcicleProjectile getLastLargeIcicle() {
      return this.lastLargeIcicle.get();
   }

   public void setLastLargeIcicle(LargeIcicleProjectile icicle) {
      this.lastLargeIcicle = new WeakReference<>(icicle);
   }

   private static void registerMoves(MoveMap<HorusEntity, HorusEntity.State> moves) {
      MoveMap.Entry<HorusEntity, HorusEntity.State> light = moves.register(MoveClass.LIGHT, LIGHT, HorusEntity.State.LIGHT);
      light.withFollowup(HorusEntity.State.LIGHT_FOLLOWUP).withCrouchingVariant(HorusEntity.State.IMPALE);
      light.withCrouchingVariant(HorusEntity.State.LIGHT_LOW);
      light.withAerialVariant(HorusEntity.State.LIGHT_AIR);
      moves.register(MoveClass.BARRAGE, BARRAGE, HorusEntity.State.BARRAGE);
      moves.register(MoveClass.HEAVY, STOMP, HorusEntity.State.STOMP).withFollowup(HorusEntity.State.DETONATE);
      moves.registerImmediate(MoveClass.SPECIAL1, SCATTER, HorusEntity.State.SCATTER);
      moves.register(MoveClass.SPECIAL2, CHARGE_ICICLE, HorusEntity.State.CHARGE_ICICLE).withFollowup(HorusEntity.State.CHARGE_FIRE);
      moves.register(MoveClass.SPECIAL3, PLACE, HorusEntity.State.PLACE);
      moves.register(MoveClass.ULTIMATE, PERFECT_FREEZE, HorusEntity.State.ULTIMATE);
      moves.register(MoveClass.UTILITY, DIVEKICK, HorusEntity.State.DIVEKICK);
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      if (this.tryFollowUp(moveClass, MoveClass.HEAVY)) {
         return true;
      } else if (moveClass == MoveClass.LIGHT
         && this.getCurrentMove() != null
         && this.getCurrentMove().getMoveClass() == MoveClass.LIGHT
         && this.getMoveStun() < this.getCurrentMove().getWindupPoint()) {
         AbstractMove<?, ? super HorusEntity> followup = this.getCurrentMove().getFollowup();
         if (followup != null) {
            if (this.getUserOrThrow().isDiscrete()) {
               followup = followup.getCrouchingVariant();
            }

            if (followup != null) {
               this.setMove(followup, (HorusEntity.State)Objects.requireNonNull(followup).getAnimation());
            }
         }

         return true;
      } else {
         return super.initMove(moveClass);
      }
   }

   @Override
   public void tick() {
      super.tick();
      int moveStun = this.getMoveStun();
      LivingEntity user = JUtils.getUserIfStand(this);
      if (user != null && ((BooleanValue)this.level().getGameRules().getRule(JCraft.STAND_GRIEFING)).get()) {
         FrostWalkerEnchantment.onEntityMoved(user, this.level(), this.getOnPos().above(), 2);
      }

      if (moveStun <= IcicleFireAttack.MAX_ICICLE_CHARGE_TIME + 1 && this.level().isClientSide()) {
         if (this.getState() == HorusEntity.State.CHARGE_ICICLE) {
            double completion = (double)moveStun / ((double)IcicleFireAttack.MAX_ICICLE_CHARGE_TIME + 1.0);
            Vec3 direction = this.getLookAngle().add(GravityChangerAPI.getEyeOffset(this).scale(0.75));
            if (this.random.nextDouble() >= completion) {
               Vec3 offset = new Vec3(this.random.nextGaussian() * completion, this.random.nextGaussian() * completion, this.random.nextGaussian() * completion);
               this.level()
                  .addParticle(
                     ParticleTypes.SNOWFLAKE,
                     this.getX() + direction.x + offset.x,
                     this.getY() + direction.y + offset.y,
                     this.getZ() + direction.z + offset.z,
                     -offset.x / 6.0,
                     -offset.y / 6.0,
                     -offset.z / 6.0
                  );
            }

            this.level()
               .addParticle(
                  (ParticleOptions)(this.random.nextBoolean() ? ParticleTypes.SPIT : LargeIcicleProjectile.ICE_PARTICLE),
                  this.getX() + direction.x,
                  this.getY() + direction.y,
                  this.getZ() + direction.z,
                  0.0,
                  0.0,
                  0.0
               );
         } else if (this.getState() == HorusEntity.State.ULTIMATE && this.getMoveStun() == PERFECT_FREEZE.getWindupPoint()) {
            for (int i = 0; i < 64; i++) {
               this.level()
                  .addParticle(
                     ParticleTypes.SNOWFLAKE,
                     this.getX() + this.random.nextGaussian(),
                     this.getY() + this.random.nextGaussian(),
                     this.getZ() + this.random.nextGaussian(),
                     this.random.nextGaussian(),
                     this.random.nextGaussian(),
                     this.random.nextGaussian()
                  );
               this.level()
                  .addParticle(
                     (ParticleOptions)(this.random.nextBoolean() ? ParticleTypes.SPIT : LargeIcicleProjectile.ICE_PARTICLE),
                     this.getX() + this.random.nextGaussian(),
                     this.getY() + this.random.nextGaussian(),
                     this.getZ() + this.random.nextGaussian(),
                     this.random.nextGaussian(),
                     this.random.nextGaussian(),
                     this.random.nextGaussian()
                  );
            }
         }
      }
   }

   @NonNull
   public HorusEntity getThis() {
      return this;
   }

   protected HorusEntity.State[] getStateValues() {
      return HorusEntity.State.values();
   }

   public HorusEntity.State getBlockState() {
      return HorusEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<HorusEntity> {
      IDLE(AzCommand.create("base_controller", "animation.horus.idle", AzPlayBehaviors.LOOP)),
      BLOCK(AzCommand.create("base_controller", "animation.horus.block", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.horus.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.horus.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_LOW(Attacks.createAnimationCommand("base_controller", "animation.horus.light_low", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_AIR(Attacks.createAnimationCommand("base_controller", "animation.horus.light_air", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      IMPALE(Attacks.createAnimationCommand("base_controller", "animation.horus.impale", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.horus.barrage", AzPlayBehaviors.LOOP)),
      STOMP(Attacks.createAnimationCommand("base_controller", "animation.horus.stomp", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      DETONATE(Attacks.createAnimationCommand("base_controller", "animation.horus.detonate", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      DIVEKICK(Attacks.createAnimationCommand("base_controller", "animation.horus.divekick", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      DIVEKICK_HIT(Attacks.createAnimationCommand("base_controller", "animation.horus.divekick_hit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      SCATTER(Attacks.createAnimationCommand("base_controller", "animation.horus.scatter", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CHARGE_ICICLE(Attacks.createAnimationCommand("base_controller", "animation.horus.charge_icicle", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CHARGE_FIRE(Attacks.createAnimationCommand("base_controller", "animation.horus.charge_fire", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      PLACE(Attacks.createAnimationCommand("base_controller", "animation.horus.place", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      ULTIMATE(Attacks.createAnimationCommand("base_controller", "animation.horus.ultimate", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LANCE(Attacks.createAnimationCommand("base_controller", "animation.horus.lance", AzPlayBehaviors.HOLD_ON_LAST_FRAME));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(HorusEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
