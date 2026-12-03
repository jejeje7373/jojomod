package net.arna.jcraft.common.entity.stand;

import it.unimi.dsi.fastutil.ints.IntSet;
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
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.registry.JBlockRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.attack.actions.EffectAction;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleMultiHitAttack;
import net.arna.jcraft.common.attack.moves.thefool.AirBarrageAttack;
import net.arna.jcraft.common.attack.moves.thefool.GlideMove;
import net.arna.jcraft.common.attack.moves.thefool.PoundAttack;
import net.arna.jcraft.common.attack.moves.thefool.SandCloneMove;
import net.arna.jcraft.common.attack.moves.thefool.SandTornadoMove;
import net.arna.jcraft.common.attack.moves.thefool.SandWaveAttack;
import net.arna.jcraft.common.attack.moves.thefool.SandstormAttack;
import net.arna.jcraft.common.attack.moves.thefool.SlamAttack;
import net.arna.jcraft.common.attack.moves.thefool.TFChargeAttack;
import net.arna.jcraft.common.attack.moves.thefool.TFComboAttack;
import net.arna.jcraft.common.attack.moves.thefool.TFLaunchAttack;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public class TheFoolEntity extends StandEntity<TheFoolEntity, TheFoolEntity.State> {
   public static final MoveSet<TheFoolEntity, TheFoolEntity.State> MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.THE_FOOL, TheFoolEntity::registerMoves, TheFoolEntity.class, TheFoolEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(225.0F)
      .idleDistance(2.0F)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.thefool"))
            .proCount(5)
            .conCount(3)
            .freeSpace(
               Component.literal(
                  "CROUCHING reduces attack distance by half, allowing better space control\n\nBNBs:\n    Light>Pound~Slam>Launch>Light>Burn Rubber>Finisher*\n    Burn Rubber>Light>Pound~Slam>Launch>Finisher*\n    Launch>Light>Burn Rubber>Light>Pound~Slam>Finisher*\n\n    Stylish:\n    the social distancing\n    Light>Pound~Slam>Light>Combo>Charge>Sandwave\n    the pancake flip\n    Launch>Pound~Slam>Light>Burn Rubber>Finisher*\n\n    *Finisher: Light>...\n               Charge/Tornado>...\n               Sand Clone/Sandwave"
               )
            )
            .skinName(Component.literal("Chilled"))
            .skinName(Component.literal("OVA"))
            .skinName(Component.literal("Neon"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.FOOL_SUMMON))
      .build();
   public static final SimpleMultiHitAttack<TheFoolEntity> DRILL = (SimpleMultiHitAttack<TheFoolEntity>)((SimpleMultiHitAttack<TheFoolEntity>)((SimpleMultiHitAttack<TheFoolEntity>)((SimpleMultiHitAttack<TheFoolEntity>)((SimpleMultiHitAttack<TheFoolEntity>)new SimpleMultiHitAttack<>(
                     0, 14, 1.5F, 2.5F, 7, 1.5F, 0.2F, 0.25F, IntSet.of(5, 8, 11)
                  )
                  .withAnim(TheFoolEntity.State.DRILL))
               .withBlockStun(4))
            .withHitAnimation(CommonHitPropertyComponent.HitAnimation.LOW))
         .withExtraHitBox(1.75, -0.1, 0.75))
      .withInfo(Component.literal("Drill"), Component.literal("Fast, multi-hitting combo starter, low stun and blockstun."));
   public static final SimpleAttack<TheFoolEntity> LIGHT_FOLLOWUP = (SimpleAttack<TheFoolEntity>)((SimpleAttack<TheFoolEntity>)((SimpleAttack<TheFoolEntity>)((SimpleAttack<TheFoolEntity>)((SimpleAttack<TheFoolEntity>)((SimpleAttack<TheFoolEntity>)((SimpleAttack<TheFoolEntity>)new SimpleAttack<>(
                           0, 9, 16, 1.5F, 6.0F, 9, 2.0F, 1.5F, 0.0F
                        )
                        .withAnim(TheFoolEntity.State.LIGHT_FOLLOWUP))
                     .withImpactSound(JSoundRegistry.IMPACT_2))
                  .withLaunch())
               .withBlockStun(4))
            .withExtraHitBox(0.0, 0.25, 1.0))
         .withHitSpark(JParticleType.HIT_SPARK_2))
      .withInfo(Component.literal("Swipe"), Component.literal("Quick combo finisher."));
   public static final SimpleAttack<TheFoolEntity> LIGHT = ((SimpleAttack<TheFoolEntity>)((SimpleAttack<TheFoolEntity>)((SimpleAttack<TheFoolEntity>)new SimpleAttack<>(
                  30, 7, 14, 1.5F, 6.0F, 15, 2.0F, 0.5F, -0.1F
               )
               .noLoopPrevention())
            .withImpactSound(JSoundRegistry.IMPACT_2))
         .withExtraHitBox(0.0, 0.25, 1.0))
      .withFollowup(LIGHT_FOLLOWUP)
      .withCrouchingVariant(DRILL)
      .withInfo(Component.literal("Swipe"), Component.literal("Slow, long-reaching poke."));
   public static final AirBarrageAttack<TheFoolEntity> AIR_BARRAGE = (AirBarrageAttack<TheFoolEntity>)((AirBarrageAttack<TheFoolEntity>)new AirBarrageAttack<>(
            240, 0, 30, 1.0F, 1.0F, 10, 2.0F, 0.1F, 0.0F, 3
         )
         .withHitAnimation(CommonHitPropertyComponent.HitAnimation.HIGH))
      .withInfo(Component.literal("Burn Rubber"), Component.literal("Slows down all movement, combo starter/extender."));
   public static final TFComboAttack<TheFoolEntity> COMBO = new TFComboAttack<TheFoolEntity>(
         200, 29, 1.5F, 4.5F, 20, 1.75F, 0.1F, -0.1F, IntSet.of(new int[]{6, 14, 18, 19})
      )
      .withAerialVariant(AIR_BARRAGE)
      .withImpactSound(JSoundRegistry.IMPACT_2)
      .withExtraHitBox(0.5, 0.0, 1.25)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withInfo(Component.literal("3-hit Combo"), Component.literal("fast knockdown provider"));
   public static final TFLaunchAttack LAUNCH = new TFLaunchAttack(20, 16, 20, 1.25F, 8.0F, 25, 2.0F, 0.5F, -0.3F)
      .withSound(JSoundRegistry.FOOL_LAUNCH)
      .withAction(EffectAction.inflict(MobEffects.LEVITATION, 5, 19, true, false))
      .withExtraHitBox(1.5)
      .withHitSpark(JParticleType.HIT_SPARK_3)
      .withBlockStun(4)
      .withHyperArmor()
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withInfo(Component.literal("Launch"), Component.literal("Uninterruptible, slow, vertically launching uppercut. Low blockstun."));
   public static final SlamAttack SLAM = new SlamAttack(10, 4, 10, 1.25F, 4.0F, 24, 2.0F, 0.2F, 0.1F)
      .withBlockStun(5)
      .withSound(JSoundRegistry.FOOL_BARK1)
      .withImpactSound(JSoundRegistry.IMPACT_2)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withInfo(Component.literal("Slam"), Component.literal(""));
   public static final PoundAttack POUND = new PoundAttack(0, 7, 22, 1.25F, 4.0F, 25, 1.5F, 0.1F, -0.1F)
      .withFollowup(SLAM)
      .withSound(JSoundRegistry.FOOL_BARK2)
      .withImpactSound(JSoundRegistry.IMPACT_2)
      .withLift(false)
      .withHitAnimation(CommonHitPropertyComponent.HitAnimation.LOW)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withInfo(
         Component.literal("Pound"),
         Component.literal(
            "Has followups which create different sand patterns based on which key was pressed:\nSPECIAL 1 - no sand\nSPECIAL 2 - semicircle\nSPECIAL 3 - diagonal pattern (influenced by where the user is looking)"
         )
      );
   public static final SandCloneMove SAND_CLONE = new SandCloneMove(200, 7, 11, 1.0F)
      .withSound(SoundEvents.SAND_PLACE)
      .withInfo(Component.literal("Sand Manipulation"), Component.literal("Creates a blinding sand cloud, then a clone or (if crouching) circles of sand."));
   public static final GlideMove GLIDE = new GlideMove(300, 5, 125, 0.0F)
      .withSound(JSoundRegistry.FOOL_GLIDE)
      .withInfo(Component.literal("Glider"), Component.literal("Turns The Fool into a glider for 6s."));
   public static final SandWaveAttack SAND_WAVE = new SandWaveAttack(340, 0, 80, 0.0F, 1.0F, 0, 2.0F, 0.1F, 0.0F, 3, 15)
      .withAerialVariant(GLIDE)
      .withBackstab(false)
      .withInfo(Component.literal("Sandwave"), Component.literal("The Fool turns into a quick sandwave that knocks anything it touches down."));
   public static final SandTornadoMove<TheFoolEntity> SAND_TORNADO = (SandTornadoMove<TheFoolEntity>)((SandTornadoMove<TheFoolEntity>)new SandTornadoMove<>(200, 12, 13, 1.0F)
         .withSound(JSoundRegistry.FOOL_LAUNCH))
      .withInfo(Component.literal("Sand Tornado"), Component.literal("Summons a slow, long-lasting sand tornado. Use to control space."));
   public static final TFChargeAttack CHARGE = new TFChargeAttack(200, 5, 20, 7.0F, 6.0F, 10, 1.5F, 1.2F, 0.0F)
      .withSound(JSoundRegistry.FOOL_CHARGE)
      .withImpactSound(JSoundRegistry.IMPACT_2)
      .withAerialVariant(SAND_TORNADO)
      .withLaunch()
      .withBackstab(false)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withInfo(Component.literal("Charge"), Component.literal("The Fool detaches from the user and charges forward, launches on hit."));
   public static final SandstormAttack<TheFoolEntity> SANDSTORM = (SandstormAttack<TheFoolEntity>)((SandstormAttack<TheFoolEntity>)((SandstormAttack<TheFoolEntity>)((SandstormAttack<TheFoolEntity>)((SandstormAttack<TheFoolEntity>)((SandstormAttack<TheFoolEntity>)((SandstormAttack<TheFoolEntity>)new SandstormAttack<>(
                           800, 28, 41, 1.5F, 7.0F, 20, 2.0F, 0.1F, 0.0F
                        )
                        .withSound(JSoundRegistry.FOOL_ULT))
                     .withImpactSound(JSoundRegistry.TW_KICK_HIT))
                  .withExtraHitBox(1.5))
               .withHyperArmor())
            .withBlockableType(BlockableType.NON_BLOCKABLE_EFFECTS_ONLY))
         .withHitAnimation(CommonHitPropertyComponent.HitAnimation.CRUSH))
      .withInfo(
         Component.literal("Suffocating Sandstorm"),
         Component.literal("Very slow, unblockable, uninterruptible, traps the victims in a cloud of blinding and slowing sand.")
      );
   private static final BlockState sandState = Blocks.SAND.defaultBlockState();
   private static final EntityDataAccessor<Boolean> IS_SAND = SynchedEntityData.defineId(TheFoolEntity.class, EntityDataSerializers.BOOLEAN);
   private static final EntityDataAccessor<Boolean> IS_WAVE = SynchedEntityData.defineId(TheFoolEntity.class, EntityDataSerializers.BOOLEAN);

   public TheFoolEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.THE_FOOL.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(1.0F, 0.8F, 0.4F), new Vector3f(0.8F, 0.3F, 1.0F), new Vector3f(1.0F, 0.6F, 0.2F), new Vector3f(0.4F, 0.5F, 1.0F)
      };
   }

   private static void registerMoves(MoveMap<TheFoolEntity, TheFoolEntity.State> moves) {
      moves.registerImmediate(MoveClass.LIGHT, LIGHT, TheFoolEntity.State.SWIPE);
      moves.register(MoveClass.HEAVY, LAUNCH, TheFoolEntity.State.LAUNCH);
      moves.register(MoveClass.BARRAGE, COMBO, TheFoolEntity.State.COMBO).withAerialVariant(TheFoolEntity.State.AIR_BARRAGE);
      moves.register(MoveClass.SPECIAL1, POUND, TheFoolEntity.State.POUND_UP);
      moves.register(MoveClass.SPECIAL2, CHARGE, TheFoolEntity.State.CHARGE).withAerialVariant(TheFoolEntity.State.TORNADO);
      moves.register(MoveClass.SPECIAL3, SAND_CLONE, TheFoolEntity.State.CREATE);
      moves.register(MoveClass.ULTIMATE, SANDSTORM, TheFoolEntity.State.SANDSTORM);
      moves.register(MoveClass.UTILITY, SAND_WAVE, TheFoolEntity.State.SAND_WAVE).withAerialVariant(TheFoolEntity.State.GLIDE);
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      switch (moveClass) {
         case SPECIAL2:
         case SPECIAL3:
            boolean s = super.initMove(moveClass);
            if (moveClass == MoveClass.SPECIAL2 && !this.getUserOrThrow().onGround() || moveClass == MoveClass.SPECIAL3) {
               this.setSand(true);
            }

            return s;
         case LIGHT:
            if (!this.tryFollowUp(moveClass, MoveClass.LIGHT)) {
               return super.initMove(moveClass);
            }
         default:
            return super.initMove(moveClass);
      }
   }

   public boolean isSand() {
      return (Boolean)this.entityData.get(IS_SAND);
   }

   public void setSand(boolean b) {
      this.entityData.set(IS_SAND, b);
   }

   public boolean isWave() {
      return (Boolean)this.entityData.get(IS_WAVE);
   }

   public void setWave(boolean b) {
      this.setAlphaOverride(b ? 1.0F : -1.0F);
      this.entityData.set(IS_WAVE, b);
   }

   @Override
   protected void defineSynchedData() {
      super.defineSynchedData();
      this.getEntityData().define(IS_SAND, false);
      this.getEntityData().define(IS_WAVE, false);
   }

   @Override
   public void standBlock() {
      LivingEntity user = this.getUser();
      if (user != null) {
         if (this.getState() == TheFoolEntity.State.GLIDE) {
            this.cancelMove();
         }

         boolean sand = user.getBbHeight() < 1.8F;
         this.setSand(sand);
         if (sand) {
            this.setDistanceOffset(0.0F);
         }

         for (Projectile projectile : this.level().getEntitiesOfClass(Projectile.class, this.getBoundingBox().inflate(0.75), EntitySelector.ENTITY_STILL_ALIVE)) {
            if (projectile.getOwner() != user) {
               projectile.setDeltaMovement(projectile.getDeltaMovement().scale(-0.5).add(0.0, -0.1, 0.0));
               projectile.hurtMarked = true;
            }
         }

         user.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 2, 9, false, false, true));
         JCraft.stun(user, 2, 2);
         user.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 5, 4, false, false, true));
      }
   }

   @Override
   public boolean shouldOffsetHeight() {
      return this.getState() != TheFoolEntity.State.GLIDE && this.getState() != TheFoolEntity.State.SAND_WAVE && this.getState() != TheFoolEntity.State.BLOCK
         ? super.shouldOffsetHeight()
         : false;
   }

   public void setMove(AbstractMove<?, ? super TheFoolEntity> move, @Nullable TheFoolEntity.State animState) {
      // $VF: Couldn't be decompiled
      // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
      // java.lang.StackOverflowError
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.InvocationExprent.lambda$isMappingInBounds$19(InvocationExprent.java:1648)
      //
      // Bytecode:
      // 00: aload 0
      // 01: invokevirtual net/arna/jcraft/common/entity/stand/TheFoolEntity.getUser ()Lnet/minecraft/world/entity/LivingEntity;
      // 04: ifnull 2b
      // 07: aload 0
      // 08: invokevirtual net/arna/jcraft/common/entity/stand/TheFoolEntity.getUser ()Lnet/minecraft/world/entity/LivingEntity;
      // 0b: invokevirtual net/minecraft/world/entity/LivingEntity.isShiftKeyDown ()Z
      // 0e: ifeq 2b
      // 11: aload 0
      // 12: bipush 1
      // 13: invokevirtual net/arna/jcraft/common/entity/stand/TheFoolEntity.setSand (Z)V
      // 16: aload 0
      // 17: aload 1
      // 18: invokevirtual net/arna/jcraft/api/attack/moves/AbstractMove.copy ()Lnet/arna/jcraft/api/attack/moves/AbstractMove;
      // 1b: aload 1
      // 1c: invokevirtual net/arna/jcraft/api/attack/moves/AbstractMove.getMoveDistance ()F
      // 1f: fconst_2
      // 20: fdiv
      // 21: invokevirtual net/arna/jcraft/api/attack/moves/AbstractMove.withMoveDistance (F)Lnet/arna/jcraft/api/attack/moves/AbstractMove;
      // 24: aload 2
      // 25: invokespecial net/arna/jcraft/api/stand/StandEntity.setMove (Lnet/arna/jcraft/api/attack/moves/AbstractMove;Ljava/lang/Enum;)V
      // 28: goto 31
      // 2b: aload 0
      // 2c: aload 1
      // 2d: aload 2
      // 2e: invokespecial net/arna/jcraft/api/stand/StandEntity.setMove (Lnet/arna/jcraft/api/attack/moves/AbstractMove;Ljava/lang/Enum;)V
      // 31: return
   }

   @Override
   public void desummon() {
      SAND_CLONE.discardClone(this);
      SANDSTORM.discardSands(this);
      super.desummon();
   }

   public static void createFoolishSand(Level world, TheFoolEntity theFool, BlockPos pos, Vec3 vel) {
      BlockPos midBlockPos = pos.subtract(GravityChangerAPI.getGravityDirection(theFool).getNormal());
      if (!world.getBlockState(midBlockPos).canOcclude()) {
         FallingBlockEntity sand = FallingBlockEntity.fall(world, midBlockPos, ((Block)JBlockRegistry.FOOLISH_SAND_BLOCK.get()).defaultBlockState());
         sand.setHurtsEntities(5.0F, 5);
         sand.setDeltaMovement(vel);
         sand.hurtMarked = true;
         sand.hasImpulse = true;
         sand.blocksBuilding = false;
         sand.dropItem = false;
         world.addFreshEntity(sand);
      }
   }

   @Override
   public void tick() {
      super.tick();
      if (this.hasUser()) {
         if (!this.level().isClientSide) {
            AbstractMove<?, ? super TheFoolEntity> move = this.getCurrentMove();
            if (this.lastRemoteInputTime - this.tickCount > 4) {
               this.updateRemoteInputs(0, 0, false, false);
            }

            if (move == null && !this.blocking && this.getMoveStun() < 1) {
               this.setSand(false);
               this.setWave(false);
            }
         } else if (this.tickCount % 2 == 0) {
            int particleNum = this.isWave() ? 32 : 1 + Mth.clamp(this.getMoveStun() / 2, 0, 5) * (this.isSand() ? 2 : 1);
            int height = !this.isWave() && !this.blocking ? 2 : 1;
            double x = this.getX();
            double y = this.getY();
            double z = this.getZ();

            for (int i = 0; i < particleNum; i++) {
               ParticleOptions effect = this.isWave() && this.random.nextFloat() * 0.5F > 0.0F
                  ? new BlockParticleOption(ParticleTypes.BLOCK, sandState)
                  : new BlockParticleOption(ParticleTypes.FALLING_DUST, sandState);
               this.level()
                  .addParticle(
                     effect,
                     x + this.random.triangle(0.0, 1.0),
                     y + this.random.triangle((double)((float)height / 2.0F), (double)((float)height / 2.0F)),
                     z + this.random.triangle(0.0, 1.0),
                     0.0,
                     0.0,
                     0.0
                  );
            }
         }
      }
   }

   @NonNull
   public TheFoolEntity getThis() {
      return this;
   }

   protected TheFoolEntity.State[] getStateValues() {
      return TheFoolEntity.State.values();
   }

   public TheFoolEntity.State getBlockState() {
      return TheFoolEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<TheFoolEntity> {
      IDLE(AzCommand.create("base_controller", "animation.thefool.idle", AzPlayBehaviors.LOOP)),
      SWIPE(Attacks.createAnimationCommand("base_controller", "animation.thefool.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.thefool.block", AzPlayBehaviors.LOOP)),
      COMBO(Attacks.createAnimationCommand("base_controller", "animation.thefool.combo", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      AIR_BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.thefool.airbarrage", AzPlayBehaviors.LOOP)),
      LAUNCH(Attacks.createAnimationCommand("base_controller", "animation.thefool.launch", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      POUND_UP(Attacks.createAnimationCommand("base_controller", "animation.thefool.poundup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      POUND_DOWN(Attacks.createAnimationCommand("base_controller", "animation.thefool.pounddown", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CHARGE(Attacks.createAnimationCommand("base_controller", "animation.thefool.charge", AzPlayBehaviors.LOOP)),
      CHARGE_HIT(Attacks.createAnimationCommand("base_controller", "animation.thefool.charge_hit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      CREATE(Attacks.createAnimationCommand("base_controller", "animation.thefool.create", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      SAND_WAVE(Attacks.createAnimationCommand("base_controller", "animation.thefool.sandwave", AzPlayBehaviors.LOOP)),
      SANDSTORM(Attacks.createAnimationCommand("base_controller", "animation.thefool.sandstorm", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GLIDE(Attacks.createAnimationCommand("base_controller", "animation.thefool.glide", AzPlayBehaviors.LOOP)),
      TORNADO(Attacks.createAnimationCommand("base_controller", "animation.thefool.tornado", AzPlayBehaviors.LOOP)),
      DRILL(Attacks.createAnimationCommand("base_controller", "animation.thefool.drill", AzPlayBehaviors.LOOP)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.thefool.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(TheFoolEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
