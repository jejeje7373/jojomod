package net.arna.jcraft.common.entity.stand;

import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.MoveSelectionResult;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.StateContainer;
import net.arna.jcraft.api.attack.MoveMap.Entry;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonMiscComponent;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent.HitAnimation;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.ai.AttackerBrainInfo;
import net.arna.jcraft.common.attack.actions.CancelSpecMoveAction;
import net.arna.jcraft.common.attack.actions.EffectAction;
import net.arna.jcraft.common.attack.actions.MetallicaAddIronAction;
import net.arna.jcraft.common.attack.actions.UserAnimationAction;
import net.arna.jcraft.common.attack.conditions.MetallicaIronCondition;
import net.arna.jcraft.common.attack.moves.metallica.BisectAttack;
import net.arna.jcraft.common.attack.moves.metallica.BisectChargeMove;
import net.arna.jcraft.common.attack.moves.metallica.CreateMagneticFieldMove;
import net.arna.jcraft.common.attack.moves.metallica.ExplodeMagneticFieldMove;
import net.arna.jcraft.common.attack.moves.metallica.FanTossAttack;
import net.arna.jcraft.common.attack.moves.metallica.GiveScalpelMove;
import net.arna.jcraft.common.attack.moves.metallica.HarvestMove;
import net.arna.jcraft.common.attack.moves.metallica.InvisibilityMove;
import net.arna.jcraft.common.attack.moves.metallica.PreciseTossAttack;
import net.arna.jcraft.common.attack.moves.metallica.RazorCoughAttack;
import net.arna.jcraft.common.attack.moves.metallica.RemoteScalpelMove;
import net.arna.jcraft.common.attack.moves.shared.BarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.GrabAttack;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleUppercutAttack;
import net.arna.jcraft.common.entity.projectile.RazorProjectile;
import net.arna.jcraft.common.entity.projectile.ScalpelProjectile;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.JumpControl;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public class MetallicaEntity extends StandEntity<MetallicaEntity, MetallicaEntity.State> {
   public static final MoveSet MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.METALLICA, MetallicaEntity::registerMoves, MetallicaEntity.class, MetallicaEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleDistance(0.0F)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.metallica"))
            .proCount(3)
            .conCount(3)
            .freeSpace(Component.literal("Contains up to 80 units of iron.\nRequires iron to create objects used in attacks."))
            .skinName(Component.literal("Lead"))
            .skinName(Component.literal("Brass"))
            .skinName(Component.literal("Hollow"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.METALLICA_SUMMON))
      .build();
   public static final EntityDataAccessor SIPHON_POS = SynchedEntityData.defineId(MetallicaEntity.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);
   public static final EntityDataAccessor IRON = SynchedEntityData.defineId(MetallicaEntity.class, EntityDataSerializers.FLOAT);
   public static final EntityDataAccessor INVISIBLE = SynchedEntityData.defineId(MetallicaEntity.class, EntityDataSerializers.BOOLEAN);
   public static final float IRON_MAX = 80.0F;
   public static final GiveScalpelMove GIVE_SCALPEL = (GiveScalpelMove)((GiveScalpelMove)((GiveScalpelMove)new GiveScalpelMove(0, 8, 9, 0.0F)
            .withInfo(Component.literal("Give Scalpel"), Component.empty()))
         .withInitAction(UserAnimationAction.play("mtl.gsl")))
      .withCondition(MetallicaIronCondition.atLeast(5.0F));
   public static final SimpleAttack LIGHT_LAUNCH = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                  0, 18, 22, 0.75F, 5.0F, 6, 1.7F, 1.25F, 0.2F
               )
               .withLaunch())
            .withImpactSound(JSoundRegistry.IMPACT_9))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Launch"), Component.empty());
   public static final SimpleAttack LIGHT_FOLLOWUP_2 = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                     0, 12, 22, 0.75F, 3.0F, 10, 1.6F, 0.25F, 0.2F
                  )
                  .withSound(SoundEvents.PLAYER_ATTACK_SWEEP))
               .withAnim(MetallicaEntity.State.LIGHT_FINAL))
            .withImpactSound(JSoundRegistry.IMPACT_7))
         .withFinisher(16, LIGHT_LAUNCH))
      .withInfo(Component.literal("Impale"), Component.literal("quick combo starter"));
   public static final SimpleAttack LIGHT_FOLLOWUP = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)SimpleAttack.lightAttack(
                     6, 15, 0.75F, 4.0F, 14, 0.25F, 0.2F
                  )
                  .withSound(SoundEvents.PLAYER_ATTACK_SWEEP))
               .withAnim(MetallicaEntity.State.LIGHT_FOLLOWUP))
            .withFollowup(LIGHT_FOLLOWUP_2))
         .withImpactSound(JSoundRegistry.IMPACT_9))
      .withInfo(Component.literal("Slice (2nd Hit)"), Component.literal("quick combo starter"));
   public static final SimpleAttack LIGHT = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)SimpleAttack.lightAttack(
                     6, 10, 0.75F, 4.0F, 11, 0.15F, 0.2F
                  )
                  .withSound(SoundEvents.PLAYER_ATTACK_SWEEP))
               .withFollowup(LIGHT_FOLLOWUP))
            .withCrouchingVariant(GIVE_SCALPEL))
         .withImpactSound(JSoundRegistry.IMPACT_9))
      .withInfo(Component.literal("Slice"), Component.literal("quick combo starter"));
   public static final BarrageAttack BARRAGE = (BarrageAttack)((BarrageAttack)((BarrageAttack)((BarrageAttack)((BarrageAttack)new BarrageAttack(
                     240, 0, 30, 0.75F, 0.8F, 20, 1.6F, 0.25F, 0.0F, 3
                  )
                  .withSound(JSoundRegistry.METALLICA_BARRAGE))
               .withHitSpark(JParticleType.HIT_SPARK_1))
            .withImpactSound(JSoundRegistry.IMPACT_9))
         .withInfo(Component.literal("Barrage"), Component.literal("fast reliable combo starter/extender, high stun, smaller hitbox than most barrages")))
      .withInitAction(UserAnimationAction.play("mtl.brg"));
   public static final KnockdownAttack SWEEP = (KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)((KnockdownAttack)new KnockdownAttack(
                                 0, 7, 14, 0.75F, 5.0F, 8, 1.5F, 0.3F, 0.4F, 35
                              )
                              .withSound(JSoundRegistry.METALLICA_BLADE_SWIPE))
                           .withImpactSound(SoundEvents.PLAYER_ATTACK_SWEEP))
                        .withHitSpark(JParticleType.SWEEP_ATTACK))
                     .withHitAnimation(HitAnimation.LOW))
                  .withExtraHitBox(1.75, -0.4, 0.85))
               .withStaticY())
            .withInfo(Component.literal("Sweep"), Component.literal("Fast 1.5s knockdown.\n§1Requires at least 25% iron to be usable.")))
         .withInitAction(UserAnimationAction.play("mtl.swp")))
      .withCondition(MetallicaIronCondition.atLeast(20.0F));
   public static final SimpleAttack CLEAVE = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                                    0, 12, 21, 1.5F, 6.5F, 11, 2.5F, 2.0F, 0.2F
                                 )
                                 .withSound(JSoundRegistry.D4C_LIGHT))
                              .withAnim(MetallicaEntity.State.CLEAVE))
                           .withLaunch())
                        .withImpactSound(JSoundRegistry.IMPACT_1))
                     .withHitSpark(JParticleType.HIT_SPARK_3))
                  .withHitAnimation(HitAnimation.CRUSH))
               .withExtraHitBox(3.0, 0.5, 1.5))
            .withInfo(Component.literal("Cleave"), Component.literal("Interruptible, very far-reaching followup.")))
         .withInitAction(UserAnimationAction.play("mtl.clv")))
      .withCondition(MetallicaIronCondition.atLeast(40.0F));
   public static final SimpleUppercutAttack SMASH = (SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)((SimpleUppercutAttack)new SimpleUppercutAttack(
                                          0, 11, 21, 1.0F, 7.5F, 18, 2.0F, 2.0F, 0.2F, -0.5F
                                       )
                                       .withSound(JSoundRegistry.D4C_LIGHT))
                                    .withCrouchingVariant(SWEEP))
                                 .withFollowup(CLEAVE))
                              .withImpactSound(JSoundRegistry.IMPACT_1))
                           .withHitSpark(JParticleType.HIT_SPARK_3))
                        .withHitAnimation(HitAnimation.CRUSH))
                     .withHyperArmor())
                  .withExtraHitBox(2.0, 0.5, 1.5))
               .markRanged())
            .withInfo(
               Component.literal("Smash"),
               Component.literal("Uninterruptible combo starter.\nVery far-reaching.\n§1Requires at least 50% iron to be usable.")
            ))
         .withInitAction(UserAnimationAction.play("mtl.sms")))
      .withCondition(MetallicaIronCondition.atLeast(40.0F));
   public static final RemoteScalpelMove REMOTE_SCALPEL_MOVE = (RemoteScalpelMove)((RemoteScalpelMove)((RemoteScalpelMove)new RemoteScalpelMove(0, 7, 12, 0.0F)
            .withInfo(
               Component.literal("Scalpel Toss (Remote)"),
               Component.literal(
                  "Decently fast, very low cooldown.\nCreates 3 scalpels at the pointed location.\nThey will only fire if in the presence of a magnetic field."
               )
            ))
         .withInitAction(UserAnimationAction.play("mtl.rs")))
      .withCondition(MetallicaIronCondition.atLeast(5.0F));
   public static final FanTossAttack FAN_TOSS = (FanTossAttack)((FanTossAttack)((FanTossAttack)((FanTossAttack)new FanTossAttack(0, 7, 12, 0.75F)
               .withSound(JSoundRegistry.METALLICA_SCALPEL_SUMMON))
            .withInfo(Component.literal("Scalpel Toss (Wide)"), Component.literal("Decently fast, very low cooldown.\nFires 5 scalpels in a fan pattern.")))
         .withInitAction(UserAnimationAction.play("mtl.ft")))
      .withCondition(MetallicaIronCondition.atLeast(5.0F));
   public static final PreciseTossAttack PRECISE_TOSS = (PreciseTossAttack)((PreciseTossAttack)((PreciseTossAttack)((PreciseTossAttack)((PreciseTossAttack)((PreciseTossAttack)new PreciseTossAttack(
                        0, 7, 12, 0.75F
                     )
                     .withSound(JSoundRegistry.METALLICA_SCALPEL_SUMMON))
                  .withCrouchingVariant(REMOTE_SCALPEL_MOVE))
               .withAerialVariant(FAN_TOSS))
            .withInfo(
               Component.literal("Scalpel Toss (Precise)"),
               Component.literal(
                  "Decently fast, very low cooldown.\nFires 3 scalpels in the exact pointed direction.\nScalpels disappear after 15s in the ground, and may be picked up to regain iron."
               )
            ))
         .withInitAction(UserAnimationAction.play("mtl.pt")))
      .withCondition(MetallicaIronCondition.atLeast(5.0F));
   public static final RazorCoughAttack RAZOR_COUGH_ATTACK = (RazorCoughAttack)((RazorCoughAttack)new RazorCoughAttack(140, 10, 20)
         .withInfo(
            Component.literal("Internal Attack"),
            Component.literal(
               "All living entities within magnetic fields will begin to vomit razors on the ground.\nIncreases Hypoxia for all affected entities."
            )
         ))
      .withInitAction(UserAnimationAction.play("mtl.rca"));
   public static final CreateMagneticFieldMove CREATE_MAGNETIC_FIELD = (CreateMagneticFieldMove)((CreateMagneticFieldMove)((CreateMagneticFieldMove)((CreateMagneticFieldMove)new CreateMagneticFieldMove(
                  200, 5, 15
               )
               .withCrouchingVariant(RAZOR_COUGH_ATTACK))
            .withInfo(
               Component.literal("Place Magnetic Field"),
               Component.literal("12 meter range.\nMust be pointed at a block.\nSummons an attractive ferromagnetic field which lasts for 1 minute.")
            ))
         .withInitAction(UserAnimationAction.play("mtl.sfk")))
      .withCondition(MetallicaIronCondition.atLeast(10.0F));
   public static final ExplodeMagneticFieldMove EXPLODE_MAGNETIC_FIELD = (ExplodeMagneticFieldMove)((ExplodeMagneticFieldMove)new ExplodeMagneticFieldMove(
            0, 10, 20
         )
         .withInfo(
            Component.literal("Explode Magnetic Field"), Component.literal("Reverses the polarity of the nearest aimed magnetic field, then detonates it.")
         ))
      .withInitAction(UserAnimationAction.play("mtl.emf"));
   public static final SimpleAttack GRAB_HIT_FINAL = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                     0, 18, 24, 0.5F, 4.0F, 9, 2.0F, 1.2F, 0.0F
                  )
                  .withAction(EffectAction.inflict(JStatusRegistry.HYPOXIA, 200, 0, false, true)))
               .withHitSpark(JParticleType.HIT_SPARK_2))
            .withLaunch())
         .withInfo(Component.literal("Grab (Final Hit)"), Component.empty()))
      .withAction(MetallicaAddIronAction.addIron(15.0F));
   public static final SimpleAttack GRAB_HIT = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                     0, 13, 24, 0.5F, 4.0F, 10, 2.0F, 0.0F, 0.0F
                  )
                  .withStunType(StunType.UNBURSTABLE))
               .withInfo(Component.literal("Grab (Second Hit)"), Component.empty()))
            .withFinisher(14, GRAB_HIT_FINAL))
         .withAction(MetallicaAddIronAction.addIron(10.0F)))
      .withInitAction(UserAnimationAction.play("mtl.grab_hit").force());
   public static final GrabAttack GRAB = (GrabAttack)((GrabAttack)((GrabAttack)((GrabAttack)((GrabAttack)new GrabAttack(
                     280, 9, 20, 0.5F, 0.0F, 15, 1.5F, 0.0F, 0.0F, GRAB_HIT, StateContainer.of(MetallicaEntity.State.GRAB_HIT), 17, 0.4
                  )
                  .withInfo(
                     Component.literal("Grab"),
                     Component.literal("Unblockable, inflicts Hypoxia (10s).\nRestores 30 iron.\nCannot be used alongside spec moves and will override them.")
                  ))
               .withCrouchingVariant(EXPLODE_MAGNETIC_FIELD))
            .withImpactSound(JSoundRegistry.IMPACT_9))
         .withInitAction(CancelSpecMoveAction.cancelSpecMove()))
      .withInitAction(UserAnimationAction.play("mtl.grab"));
   public static final InvisibilityMove GO_INVISIBLE = (InvisibilityMove)((InvisibilityMove)((InvisibilityMove)((InvisibilityMove)new InvisibilityMove(
                  20, 10, 15
               )
               .withSound(JSoundRegistry.METALLICA_INVISIBILITY))
            .withInfo(
               Component.literal("Invisibility"),
               Component.literal("Projects a field of iron particles that reflect light away from the user.\nUses 5 iron per second.\nCannot be queued.")
            ))
         .withInitAction(UserAnimationAction.play("mtl.ivs")))
      .withCondition(MetallicaIronCondition.atLeast(5.0F));
   public static final HarvestMove HARVEST = (HarvestMove)((HarvestMove)new HarvestMove(1200, 0.75F, 3).withCrouchingVariant(GO_INVISIBLE))
      .withInfo(
         Component.literal("Harvest Iron"),
         Component.literal(
            "Harvests 1 iron with a 0.15s interval from the looked at block.\n3 times faster if harvesting from an iron block.\n5m max range.\nCannot be queued."
         )
      );
   public static final BisectAttack BISECT = (BisectAttack)((BisectAttack)new BisectAttack(0, 1, 11, 0.75F).withSound(JSoundRegistry.METALLICA_CRY))
      .withInitAction(UserAnimationAction.play("mtl.bsc_fire"));
   public static final BisectChargeMove BISECT_CHARGE = (BisectChargeMove)((BisectChargeMove)((BisectChargeMove)((BisectChargeMove)new BisectChargeMove(
                  600, 81, 80, 0.75F, 12
               )
               .withInfo(
                  Component.literal("Bisect"),
                  Component.literal("Chargeable projectile that consumes iron over time to become larger and more powerful.\nUnblockable.")
               ))
            .withFollowup(BISECT))
         .withSound(JSoundRegistry.METALLICA_TAKETHIS))
      .withInitAction(UserAnimationAction.play("mtl.bsc"));
   private static final BlockParticleOption FAKE_BLOOD = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_WIRE.defaultBlockState());
   private int bisectChargeTime = 0;
   private CommonMiscComponent miscComponent;
   private final Set<AbstractArrow> pickingUp = new HashSet<>(12);

   public MetallicaEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.METALLICA.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(0.1F, 0.1F, 0.4F), new Vector3f(0.2F, 0.1F, 0.3F), new Vector3f(0.2F, 0.2F, 0.05F), new Vector3f(0.3F, 0.01F, 0.1F)
      };
   }

   @NonNull
   protected AABB makeBoundingBox() {
      return AABB.ofSize(this.getPosition(0.0F).add(0.0, 0.5, 0.0), 0.5, 1.0, 0.5);
   }

   public Vector3f getAuraColor() {
      return !this.isInvisible() || !this.isIdle() && !this.blocking ? super.getAuraColor() : new Vector3f(0.0F, 0.0F, 0.0F);
   }

   public Vector3f getMoshColor() {
      return this.getSkin() == 0 ? new Vector3f(1.0F, 1.0F, 1.0F) : this.getAuraColor();
   }

   public void setUser(@Nullable LivingEntity user) {
      super.setUser(user);
      if (user != null) {
         this.miscComponent = JComponentPlatformUtils.getMiscData(this.getUser());
         if (this.miscComponent != null) {
            this.setIron(this.miscComponent.getMetallicaIron());
         }
      }
   }

   private boolean shouldThrowScalpels() {
      float iron = this.getIron();
      if (iron < 5.0F) {
         return false;
      } else {
         float choice = this.random.nextFloat();
         return (double)choice <= 0.05 * (double)(iron / 80.0F);
      }
   }

   public MoveSelectionResult overrideMoveExecution(
      AbstractMove selectedAttack,
      AttackerBrainInfo info,
      Mob mob,
      LivingEntity target,
      JumpControl mobJumpControl,
      StandEntity enemyStand,
      AbstractMove enemyAttack,
      double distance,
      int enemyMoveStun,
      int stunTicks
   ) {
      return (
               selectedAttack instanceof PreciseTossAttack precise
                  || selectedAttack instanceof FanTossAttack fan
                  || selectedAttack instanceof RemoteScalpelMove var14
            )
            && !this.shouldThrowScalpels()
         ? MoveSelectionResult.STOP
         : MoveSelectionResult.PASS;
   }

   private static void registerMoves(MoveMap moves) {
      Entry light = moves.register(MoveClass.LIGHT, LIGHT, MetallicaEntity.State.LIGHT);
      light.withFollowup(MetallicaEntity.State.LIGHT_FOLLOWUP).withFollowup(MetallicaEntity.State.LIGHT_FINAL);
      light.withCrouchingVariant(MetallicaEntity.State.GIVE_SCALPEL);
      moves.register(MoveClass.BARRAGE, BARRAGE, MetallicaEntity.State.BARRAGE);
      Entry heavy = moves.register(MoveClass.HEAVY, SMASH, MetallicaEntity.State.SMASH);
      heavy.withFollowup(MetallicaEntity.State.CLEAVE);
      heavy.withCrouchingVariant(MetallicaEntity.State.SWEEP);
      Entry sp1 = moves.register(MoveClass.SPECIAL1, PRECISE_TOSS, MetallicaEntity.State.PRECISE_TOSS);
      sp1.withCrouchingVariant(MetallicaEntity.State.NONE);
      sp1.withAerialVariant(MetallicaEntity.State.FAN_TOSS);
      moves.register(MoveClass.SPECIAL2, CREATE_MAGNETIC_FIELD, MetallicaEntity.State.NONE).withCrouchingVariant(MetallicaEntity.State.NONE);
      Entry sp3 = moves.register(MoveClass.SPECIAL3, GRAB, MetallicaEntity.State.NONE);
      sp3.withCrouchingVariant(MetallicaEntity.State.NONE);
      moves.register(MoveClass.ULTIMATE, BISECT_CHARGE, MetallicaEntity.State.BISECT).withFollowup(MetallicaEntity.State.NONE);
      moves.register(MoveClass.UTILITY, HARVEST, MetallicaEntity.State.HARVEST).withCrouchingVariant(MetallicaEntity.State.NONE);
   }

   public boolean initMove(MoveClass moveClass) {
      if (this.tryFollowUp(moveClass, MoveClass.LIGHT)) {
         return true;
      } else if (this.tryFollowUp(moveClass, MoveClass.HEAVY)) {
         return true;
      } else if (moveClass == MoveClass.SPECIAL2 && this.canAttack() && this.getUserOrThrow().isShiftKeyDown()) {
         this.setMove(RAZOR_COUGH_ATTACK, MetallicaEntity.State.NONE);
         return true;
      } else {
         return super.initMove(moveClass);
      }
   }

   public void queueMove(MoveInputType type) {
      if (type != MoveInputType.UTILITY) {
         super.queueMove(type);
      }
   }

   public boolean shouldOffsetHeight() {
      return this.getState() == MetallicaEntity.State.SWEEP ? false : super.shouldOffsetHeight();
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(SIPHON_POS, Optional.empty());
      this.entityData.define(IRON, 80.0F);
      this.entityData.define(INVISIBLE, false);
   }

   public float getIron() {
      return (Float)this.entityData.get(IRON);
   }

   public void setIron(float iron) {
      this.entityData.set(IRON, iron);
      if (this.miscComponent != null) {
         this.miscComponent.setMetallicaIron(iron);
      }
   }

   public void addIron(float add) {
      this.setIron(Mth.clamp((Float)this.entityData.get(IRON) + add, 0.0F, 80.0F));
   }

   public boolean drainIron(float r) {
      float iron = this.getIron();
      if (iron < r) {
         return false;
      } else {
         this.setIron(iron - r);
         return true;
      }
   }

   public void tick() {
      super.tick();
      if (this.level().isClientSide()) {
         if (this.isInvisible() && !this.isIdle() && !this.isBlocking()) {
            JCraft.getClientEntityHandler().displayMetallicaAura(this);
         }

         if (this.getState() == MetallicaEntity.State.GRAB_HIT) {
            Vec3 toUser = this.getUserOrThrow().position().subtract(this.position()).normalize().scale(0.5);
            Vec3 midVec = GravityChangerAPI.getEyeOffset(this).add(this.position());

            for (int i = 0; i < 3; i++) {
               this.level()
                  .addParticle(
                     (ParticleOptions)(this.random.nextBoolean() ? ParticleTypes.ELECTRIC_SPARK : FAKE_BLOOD),
                     midVec.x + this.random.nextGaussian() * 0.2 - 0.1,
                     midVec.y + this.random.nextGaussian() * 0.2 - 0.1,
                     midVec.z + this.random.nextGaussian() * 0.2 - 0.1,
                     toUser.x,
                     toUser.y,
                     toUser.z
                  );
            }
         }
      } else if (this.getUser() instanceof Mob mob) {
         if (this.getIron() >= 80.0F) {
            return;
         }

         AABB aabb = mob.getBoundingBox();

         for (AbstractArrow proj : this.level().getEntitiesOfClass(AbstractArrow.class, aabb.inflate(1.0))) {
            if (!this.pickingUp.contains(proj)
               && proj.inGround
               && (proj instanceof ScalpelProjectile scalpelProjectile || proj instanceof RazorProjectile projx)) {
               proj.setDeltaMovement(Vec3.ZERO);
               proj.setNoPhysics(true);
               proj.setNoGravity(true);
               proj.inGround = false;
               this.pickingUp.add(proj);
            }
         }

         this.pickingUp.removeIf(a -> !a.isAlive());
         if (this.pickingUp.isEmpty()) {
            return;
         }

         Vec3 target = mob.position();
         boolean clearAll = false;

         for (AbstractArrow projx : this.pickingUp) {
            if (projx.isAlive()) {
               Vec3 toward = target.subtract(projx.position()).normalize().scale(0.02);
               projx.push(toward.x, toward.y, toward.z);
               if (projx.distanceToSqr(mob) <= aabb.getSize() * aabb.getSize()) {
                  ironProjectilePickup(mob, 5.0F);
                  projx.kill();
                  if (this.getIron() >= 80.0F) {
                     clearAll = true;
                     break;
                  }
               }
            }
         }

         if (clearAll) {
            for (AbstractArrow projxx : this.pickingUp) {
               projxx.setNoPhysics(false);
               projxx.setNoGravity(false);
            }

            this.pickingUp.clear();
         }
      }
   }

   public static boolean ironProjectilePickup(@NonNull LivingEntity grabber, float ironCost) {
      if (grabber == null) {
         throw new NullPointerException("grabber is marked non-null but is null");
      } else {
         if (JComponentPlatformUtils.getStandComponent(grabber).getStand() instanceof MetallicaEntity metallica && metallica.getIron() < 80.0F) {
            metallica.addIron(ironCost);
            return true;
         }

         return false;
      }
   }

   @Nullable
   public Mob standUserPassiveAI() {
      Mob mob = super.standUserPassiveAI();
      if (mob != null && this.hasUser() && this.getIron() < 80.0F) {
         ((LivingEntity)Objects.requireNonNull(this.getUser())).setShiftKeyDown(false);
         this.initMove(MoveClass.UTILITY);
      }

      return mob;
   }

   public boolean isInvulnerableTo(DamageSource damageSource) {
      return !damageSource.is(DamageTypes.GENERIC_KILL) && !damageSource.is(DamageTypes.FELL_OUT_OF_WORLD);
   }

   public boolean isInvisible() {
      return (Boolean)this.entityData.get(INVISIBLE);
   }

   @NonNull
   public MetallicaEntity getThis() {
      return this;
   }

   public Optional getSiphonPos() {
      return (Optional)this.entityData.get(SIPHON_POS);
   }

   protected MetallicaEntity.State[] getStateValues() {
      return MetallicaEntity.State.values();
   }

   public MetallicaEntity.State getBlockState() {
      return MetallicaEntity.State.BLOCK;
   }

   public int getBisectChargeTime() {
      return this.bisectChargeTime;
   }

   public void setBisectChargeTime(int bisectChargeTime) {
      this.bisectChargeTime = bisectChargeTime;
   }

   public static enum State implements StandAnimationState<MetallicaEntity> {
      IDLE(AzCommand.create("base_controller", "animation.metallica.idle", AzPlayBehaviors.LOOP)),
      NONE(AzCommand.create("base_controller", "animation.metallica.idle", AzPlayBehaviors.LOOP)),
      BLOCK(AzCommand.create("base_controller", "animation.metallica.block", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.metallica.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.metallica.light2", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FINAL(Attacks.createAnimationCommand("base_controller", "animation.metallica.light3", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      PRECISE_TOSS(Attacks.createAnimationCommand("base_controller", "animation.metallica.precise_toss", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      FAN_TOSS(Attacks.createAnimationCommand("base_controller", "animation.metallica.fan_toss", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      HARVEST(Attacks.createAnimationCommand("base_controller", "animation.metallica.harvest", AzPlayBehaviors.LOOP)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.metallica.barrage", AzPlayBehaviors.LOOP)),
      SMASH(Attacks.createAnimationCommand("base_controller", "animation.metallica.smash", AzPlayBehaviors.LOOP)),
      CLEAVE(Attacks.createAnimationCommand("base_controller", "animation.metallica.cleave", AzPlayBehaviors.LOOP)),
      SWEEP(Attacks.createAnimationCommand("base_controller", "animation.metallica.sweep", AzPlayBehaviors.LOOP)),
      GRAB_HIT(Attacks.createAnimationCommand("base_controller", "animation.metallica.grab_hit", AzPlayBehaviors.LOOP)),
      BISECT(Attacks.createAnimationCommand("base_controller", "animation.metallica.bisect", AzPlayBehaviors.LOOP)),
      GIVE_SCALPEL(Attacks.createAnimationCommand("base_controller", "animation.metallica.give_scalpel", AzPlayBehaviors.LOOP));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(MetallicaEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
