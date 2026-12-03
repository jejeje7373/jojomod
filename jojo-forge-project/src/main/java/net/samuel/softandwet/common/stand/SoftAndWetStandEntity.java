package net.samuel.softandwet.common.stand;

import dev.architectury.registry.registries.RegistrySupplier;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.api.AttackData;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.living.CommonHitPropertyComponent;
import net.arna.jcraft.api.misc.BoundSoundPlayer;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.StandAnimationState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.samuel.softandwet.common.BubbleKind;
import net.samuel.softandwet.common.attack.BubbleBeatdownMove;
import net.samuel.softandwet.common.attack.BubbleCaptureMove;
import net.samuel.softandwet.common.attack.BubbleTrapMove;
import net.samuel.softandwet.common.attack.CommandCollectBubblesMove;
import net.samuel.softandwet.common.attack.ExplosiveBubbleMove;
import net.samuel.softandwet.common.attack.FrictionSlideMove;
import net.samuel.softandwet.common.attack.GoBeyondMove;
import net.samuel.softandwet.common.attack.GuidedBubbleMove;
import net.samuel.softandwet.common.attack.PlunderMove;
import net.samuel.softandwet.common.attack.PopAllBubblesMove;
import net.samuel.softandwet.common.attack.SelectPlunderMove;
import net.samuel.softandwet.common.attack.StoreBubbleMove;
import net.samuel.softandwet.common.entity.BubbleTrapEntity;
import net.samuel.softandwet.common.entity.HeldCollectBubbleEntity;
import net.samuel.softandwet.common.entity.SoftAndWetBubbleEntity;
import net.samuel.softandwet.registry.SoftAndWetRegistries;
import net.samuel.softandwet.util.BarricadeLayout;
import net.samuel.softandwet.util.LightInputState;
import net.samuel.softandwet.util.PlunderBlockInteractions;
import net.samuel.softandwet.util.PlunderPlayerState;
import net.samuel.softandwet.util.PlunderRules;
import net.samuel.softandwet.util.PositionalSounds;
import net.samuel.softandwet.util.SoftAndWetEffectTracker;
import net.samuel.softandwet.util.TimedCombo;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public class SoftAndWetStandEntity extends StandEntity<SoftAndWetStandEntity, SoftAndWetStandEntity.State> {
   private static final AzCommand SUMMON_ANIMATION = AzCommand.create("base_controller", "animation.soft_and_wet.summon", AzPlayBehaviors.HOLD_ON_LAST_FRAME);
   public static final MoveSet<SoftAndWetStandEntity, SoftAndWetStandEntity.State> MOVE_SET = MoveSetManager.create(
      SoftAndWetRegistries.SOFT_AND_WET, SoftAndWetStandEntity::registerRegularMoves, SoftAndWetStandEntity.State.class
   );
   public static final MoveSet<SoftAndWetStandEntity, SoftAndWetStandEntity.State> GO_BEYOND_MOVE_SET = MoveSetManager.create(
      SoftAndWetRegistries.SOFT_AND_WET_GO_BEYOND, SoftAndWetStandEntity::registerGoBeyondMoves, SoftAndWetStandEntity.State.class
   );
   public static final CommandCollectBubblesMove COMMAND_COLLECT = new CommandCollectBubblesMove(0, 0, 0, 0.0F)
      .withAnim(SoftAndWetStandEntity.State.IDLE)
      .withInfo(
         Component.translatable("softandwet.move.command_collect"),
         Component.literal("Sends all your Collect bubbles, including held items and mobs, to your cursor.")
      );
   public static final PopAllBubblesMove POP_ALL_BUBBLES = new PopAllBubblesMove(0, 0, 0, 0.0F)
      .withAnim(SoftAndWetStandEntity.State.IDLE)
      .withInfo(
         Component.translatable("softandwet.move.pop_all_bubbles"),
         Component.literal("Pops all your active bubbles and restores friction to entities affected by your bubbles.")
      );
   public static final SelectPlunderMove PREVIOUS_PLUNDER = new SelectPlunderMove(0, 0, 0, 0.0F)
      .withAnim(SoftAndWetStandEntity.State.IDLE)
      .withInfo(Component.translatable("softandwet.move.previous_plunder"), Component.literal("Goes to the previous bubble when \"Cycle Bubbles\" is enabled."));
   public static final SelectPlunderMove PLUNDER_MENU = new SelectPlunderMove(0, 0, 0, 0.0F)
      .withCrouchingVariant(PREVIOUS_PLUNDER)
      .withInfo(
         Component.translatable("softandwet.move.plunder_menu"), Component.literal("Opens up the Plunder Menu for you to select from. Or cycle to next bubble.")
      );
   public static final SimpleAttack<SoftAndWetStandEntity> LIGHT_FOLLOWUP = (SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)new SimpleAttack<>(
                           0, 7, 16, 0.75F, 8.0F, 23, 1.4F, 1.0F, -0.25F
                        )
                        .withAnim(SoftAndWetStandEntity.State.LIGHT_FOLLOWUP))
                     .withImpactSound(JSoundRegistry.IMPACT_1))
                  .withHitSpark(JParticleType.HIT_SPARK_2))
               .withLaunch())
            .withBlockStun(4))
         .withExtraHitBox(0.0, 0.0, 1.0))
      .withInfo(Component.translatable("softandwet.move.light_followup"), Component.literal("Quick follow-up finisher."));
   public static final SimpleAttack<SoftAndWetStandEntity> LIGHT = ((SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)SimpleAttack.lightAttack(9, 16, 0.75F, 7.0F, 25, 0.2F, -0.1F)
            .withCooldown(26))
         .withAnim(SoftAndWetStandEntity.State.LIGHT))
      .withFollowup(LIGHT_FOLLOWUP)
      .withCrouchingVariant(COMMAND_COLLECT)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withInfo(Component.translatable("softandwet.move.light"), Component.literal("Heavy combo starter"));
   public static final SimpleAttack<SoftAndWetStandEntity> HEAVY = createHeavy(false);
   public static final SimpleAttack<SoftAndWetStandEntity> GB_HEAVY = createHeavy(true);
   public static final MainBarrageAttack<SoftAndWetStandEntity> BARRAGE = createBarrage(false);
   public static final MainBarrageAttack<SoftAndWetStandEntity> GB_BARRAGE = createBarrage(true);
   public static final FrictionSlideMove MOISTURE_GLIDE = new FrictionSlideMove(400, 1, 52, 0.0F)
      .withAnim(SoftAndWetStandEntity.State.MOISTURE_GLIDE_START)
      .withInfo(Component.translatable("softandwet.move.moisture_glide"), Component.literal("Slides forward after removing friction."));
   public static final SimpleAttack<SoftAndWetStandEntity> REKKA_3 = (SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)new SimpleAttack<>(
                              0, 7, 18, 0.85F, 4.0F, 18, 1.8F, 1.2F, 0.0F
                           )
                           .withAnim(SoftAndWetStandEntity.State.REKKA_3))
                        .withImpactSound(SoftAndWetRegistries.REKKA3_HIT))
                     .withHitSpark(JParticleType.HIT_SPARK_3))
                  .withExtraHitBox(0.5))
               .withExtraHitBox(1.35, 0.0, 1.8))
            .withBlockStun(2))
         .withLaunch())
      .withInfo(Component.translatable("softandwet.move.rekka"), Component.literal("A set of three attacks, which cancel into each other during recovery."));
   public static final SimpleAttack<SoftAndWetStandEntity> REKKA_2 = ((SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)new SimpleAttack<>(
               0, 7, 16, 0.75F, 3.0F, 14, 1.6F, 0.05F, -0.1F
            )
            .withAnim(SoftAndWetStandEntity.State.REKKA_2))
         .withExtraHitBox(1.25, 0.1, 1.6))
      .withFollowup(REKKA_3)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withBlockStun(2)
      .withInfo(Component.translatable("softandwet.move.rekka"), Component.literal("A set of three attacks, which cancel into each other during recovery."));
   public static final SimpleAttack<SoftAndWetStandEntity> REKKA_1 = ((SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack<SoftAndWetStandEntity>)new SimpleAttack<>(
               0, 7, 16, 0.75F, 3.0F, 12, 1.6F, 0.05F, -0.15F
            )
            .withAnim(SoftAndWetStandEntity.State.REKKA_1))
         .withExtraHitBox(1.25, 0.15, 1.6))
      .withFollowup(REKKA_2)
      .withCrouchingVariant(MOISTURE_GLIDE)
      .withImpactSound(JSoundRegistry.IMPACT_1)
      .withHitSpark(JParticleType.HIT_SPARK_2)
      .withBlockStun(2)
      .withInfo(Component.translatable("softandwet.move.rekka"), Component.literal("A set of three attacks, which cancel into each other during recovery."));
   public static final PlunderMove PLUNDER = new PlunderMove(80, 4, 44, 0.75F)
      .withCrouchingVariant(POP_ALL_BUBBLES)
      .withInfo(Component.translatable("softandwet.move.plunder"), Component.literal("Uses the selected Plunder bubble type."));
   public static final BubbleTrapMove BUBBLE_BARRICADE = new BubbleTrapMove(400, 8, 46, 0.75F)
      .withInfo(
         Component.translatable("softandwet.move.saw_bubble_barricade"), Component.literal("Places six explosive bubbles that disappear after 10 seconds.")
      );
   public static final BubbleCaptureMove BUBBLE_TRAP = new BubbleCaptureMove(200, 8, 20, 0.75F)
      .withInfo(
         Component.translatable("softandwet.move.saw_bubble_trap"),
         Component.literal(
            "Encases an enemy in a bubble; stunning them, disabling their stand, then detonating. Can be placed on blocks for 20 seconds to trap anything that steps on that block."
         )
      );
   public static final BubbleBeatdownMove BUBBLE_BEATDOWN = new BubbleBeatdownMove(180, 20, 55, 0.85F)
      .withInfo(Component.translatable("softandwet.move.saw_bubble_beatdown"), Component.literal("A short beatdown combo."));
   public static final ExplosiveBubbleMove EXPLOSIVE_BUBBLE = new ExplosiveBubbleMove(500, 4, 31, 0.75F)
      .withInfo(
         Component.translatable("softandwet.move.explosive_saw_bubble"), Component.literal("Fires a supercharged version of the selected Plunder bubble.")
      );
   public static final GuidedBubbleMove GUIDED_BUBBLE = new GuidedBubbleMove(80, 4, 31, 0.75F)
      .withCrouchingVariant(POP_ALL_BUBBLES)
      .withInfo(Component.translatable("softandwet.move.guided_saw_bubble"), Component.literal("Fires a supercharged Plunder bubble that follows your aim."));
   public static final GoBeyondMove GO_BEYOND = new GoBeyondMove(600, 8, 20, 0.75F)
      .withInfo(
         Component.translatable("softandwet.move.go_beyond"),
         Component.literal("Fires a tracking bubble that applies many debuffs. Will also break through Love Train.")
      );
   public static final StoreBubbleMove STORE = new StoreBubbleMove(0, 0, 1, 0.0F)
      .withInfo(Component.translatable("softandwet.move.store"), Component.literal("Sends a bubble, or crouch-stores the held item."));
   private static final SelectPlunderMove SELECT_PLUNDER = new SelectPlunderMove(0, 0, 13, 0.0F);
   private static final EntityDataAccessor<Integer> SELECTED_BUBBLE_KIND = SynchedEntityData.defineId(
      SoftAndWetStandEntity.class, EntityDataSerializers.INT
   );
   private int beatdownTargetEntityId = -1;
   private int lastBeatdownFrame = -1;
   private boolean beatdownInitialChecked;
   private boolean beatdownConnected;
   private final Set<Integer> moistureGlideHitEntityIds = new HashSet<>();
   private boolean moistureGlideSpinStarted;
   private final TimedCombo rekkaCombo = new TimedCombo(12, 16, 11, 15);
   private boolean processingQueuedCombo;
   private final LightInputState lightInput = new LightInputState();

   private static SimpleAttack<SoftAndWetStandEntity> createHeavy(boolean goBeyond) {
      return (SimpleAttack<SoftAndWetStandEntity>)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                                 40, 19, 26, 1.0F, 13.0F, 14, 2.0F, 1.5F, 0.0F
                              )
                              .withAnim(SoftAndWetStandEntity.State.HEAVY))
                           .withImpactSound(JSoundRegistry.IMPACT_8))
                        .withHitSpark(JParticleType.HIT_SPARK_3))
                     .withExtraHitBox(1.5))
                  .withBlockStun(8))
               .withHyperArmor())
            .withLaunch())
         .withInfo(Component.translatable("softandwet.move.heavy"), Component.literal("Moderate, uninterruptable hit"));
   }

   private static MainBarrageAttack<SoftAndWetStandEntity> createBarrage(boolean goBeyond) {
      return (MainBarrageAttack<SoftAndWetStandEntity>)new MainBarrageAttack(280, 0, 40, 0.75F, 1.0F, 30, 2.0F, 0.25F, 0.0F, 3, Blocks.OBSIDIAN.defaultDestroyTime())
         .withInfo(Component.translatable("jcraft.generic.barrage"), Component.literal("Fast, reliable combo starter/extender, high stun."));
   }

   public SoftAndWetStandEntity(StandType type, Level world) {
      super(type, world);
      this.seedDefaultMovesIfNeeded();
      this.auraColors = new Vector3f[]{
         new Vector3f(0.12F, 0.42F, 1.0F),
         new Vector3f(0.55F, 0.9F, 1.0F),
         new Vector3f(1.0F, 0.86F, 0.08F),
         this.isGoBeyondForm() ? new Vector3f(0.12F, 0.42F, 1.0F) : new Vector3f(0.12F, 0.85F, 0.25F)
      };
   }

   public static void bootstrap() {
   }

   private void seedDefaultMovesIfNeeded() {
      MoveSet<SoftAndWetStandEntity, SoftAndWetStandEntity.State> defaults = this.getStandType() == SoftAndWetRegistries.SOFT_AND_WET_GO_BEYOND.get()
         ? GO_BEYOND_MOVE_SET
         : MOVE_SET;
      ensureDefaultMovesLoaded(defaults);
      this.getMoveMap().copyFrom(defaults.getMoveMap());
   }

   private static void ensureDefaultMovesLoaded(MoveSet<SoftAndWetStandEntity, SoftAndWetStandEntity.State> moveSet) {
      if (moveSet.getMoveMap().asMovesList().isEmpty()) {
         moveSet.getMoveMap().copyFrom(moveSet.save());
      }
   }

   @Override
   public void playSummonAnimation() {
      SUMMON_ANIMATION.sendForEntity(this);
   }

   @Override
   protected void playSummonSound() {
      if (!this.shouldNotPlaySummonSound()) {
         PositionalSounds.play(this, this.isGoBeyondForm() ? SoftAndWetRegistries.GB_SUMMON : SoftAndWetRegistries.SUMMON);
      }
   }

   @Nullable
   @Override
   public BoundSoundPlayer.EntitySoundHandle playAttackerSound(SoundEvent sound, float volume, float pitch, boolean bind, boolean linger) {
      return super.playAttackerSound(sound, volume, pitch, bind || "jcraft_saw".equals(sound.getLocation().getNamespace()), linger);
   }

   public void setMove(AbstractMove<?, ? super SoftAndWetStandEntity> move, @Nullable SoftAndWetStandEntity.State state) {
      // $VF: Couldn't be decompiled
      // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
      // java.lang.StackOverflowError
      //   at java.base/java.util.stream.AbstractPipeline.evaluate(AbstractPipeline.java:265)
      //   at java.base/java.util.stream.ReferencePipeline.anyMatch(ReferencePipeline.java:668)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.InvocationExprent.lambda$isMappingInBounds$20(InvocationExprent.java:1648)
      //
      // Bytecode:
      // 00: aload 0
      // 01: aload 1
      // 02: aload 2
      // 03: invokespecial net/arna/jcraft/api/stand/StandEntity.setMove (Lnet/arna/jcraft/api/attack/moves/AbstractMove;Ljava/lang/Enum;)V
      // 06: aload 2
      // 07: ifnonnull 0b
      // 0a: return
      // 0b: getstatic net/samuel/softandwet/common/stand/SoftAndWetStandEntity$1.$SwitchMap$net$samuel$softandwet$common$stand$SoftAndWetStandEntity$State [I
      // 0e: aload 2
      // 0f: invokevirtual net/samuel/softandwet/common/stand/SoftAndWetStandEntity$State.ordinal ()I
      // 12: iaload
      // 13: tableswitch 139 1 10 53 72 91 97 103 109 115 121 127 133
      // 48: aload 0
      // 49: invokevirtual net/samuel/softandwet/common/stand/SoftAndWetStandEntity.isGoBeyondForm ()Z
      // 4c: ifeq 55
      // 4f: getstatic net/samuel/softandwet/registry/SoftAndWetRegistries.GB_HEAVY Ldev/architectury/registry/registries/RegistrySupplier;
      // 52: goto 9f
      // 55: getstatic net/samuel/softandwet/registry/SoftAndWetRegistries.HEAVY Ldev/architectury/registry/registries/RegistrySupplier;
      // 58: goto 9f
      // 5b: aload 0
      // 5c: invokevirtual net/samuel/softandwet/common/stand/SoftAndWetStandEntity.isGoBeyondForm ()Z
      // 5f: ifeq 68
      // 62: getstatic net/samuel/softandwet/registry/SoftAndWetRegistries.GB_BARRAGE Ldev/architectury/registry/registries/RegistrySupplier;
      // 65: goto 9f
      // 68: getstatic net/samuel/softandwet/registry/SoftAndWetRegistries.BARRAGE Ldev/architectury/registry/registries/RegistrySupplier;
      // 6b: goto 9f
      // 6e: getstatic net/samuel/softandwet/registry/SoftAndWetRegistries.PLUNDER_SOUND Ldev/architectury/registry/registries/RegistrySupplier;
      // 71: goto 9f
      // 74: getstatic net/samuel/softandwet/registry/SoftAndWetRegistries.GUIDED_BUBBLE_SOUND Ldev/architectury/registry/registries/RegistrySupplier;
      // 77: goto 9f
      // 7a: getstatic net/samuel/softandwet/registry/SoftAndWetRegistries.REKKA1 Ldev/architectury/registry/registries/RegistrySupplier;
      // 7d: goto 9f
      // 80: getstatic net/samuel/softandwet/registry/SoftAndWetRegistries.REKKA2 Ldev/architectury/registry/registries/RegistrySupplier;
      // 83: goto 9f
      // 86: getstatic net/samuel/softandwet/registry/SoftAndWetRegistries.MOISTURE_GLIDE_SOUND Ldev/architectury/registry/registries/RegistrySupplier;
      // 89: goto 9f
      // 8c: getstatic net/samuel/softandwet/registry/SoftAndWetRegistries.BUBBLE_BARRICADE_SOUND Ldev/architectury/registry/registries/RegistrySupplier;
      // 8f: goto 9f
      // 92: getstatic net/samuel/softandwet/registry/SoftAndWetRegistries.BUBBLE_BEATDOWN_WINDUP Ldev/architectury/registry/registries/RegistrySupplier;
      // 95: goto 9f
      // 98: getstatic net/samuel/softandwet/registry/SoftAndWetRegistries.GO_BEYOND_SHOOT Ldev/architectury/registry/registries/RegistrySupplier;
      // 9b: goto 9f
      // 9e: aconst_null
      // 9f: astore 3
      // a0: aload 3
      // a1: ifnull a9
      // a4: aload 0
      // a5: aload 3
      // a6: invokestatic net/samuel/softandwet/util/PositionalSounds.play (Lnet/minecraft/world/entity/Entity;Ldev/architectury/registry/registries/RegistrySupplier;)V
      // a9: return
   }

   @Override
   public void setUser(LivingEntity user) {
      super.setUser(user);
      if (user != null && !this.level().isClientSide()) {
         this.setSelectedBubbleKind(PlunderPlayerState.selected(user));
      }
   }

   private boolean usesIdlePosition() {
      return !this.isFree()
         && !this.isRemote()
         && (
            this.getCurrentMove() instanceof PlunderMove
               || this.getCurrentMove() instanceof GuidedBubbleMove
               || this.getCurrentMove() instanceof SelectPlunderMove
               || this.getCurrentMove() instanceof ExplosiveBubbleMove
               || this.getState() == SoftAndWetStandEntity.State.EXPLOSIVE_BUBBLE
               || this.getState() == SoftAndWetStandEntity.State.PLUNDER
               || this.getState() == SoftAndWetStandEntity.State.GUIDED_BUBBLE
               || this.getState() == SoftAndWetStandEntity.State.PLUNDER_SELECT
         );
   }

   @Override
   public boolean shouldOffsetHeight() {
      return !this.usesIdlePosition() && super.shouldOffsetHeight();
   }

   @Override
   public void setDistanceOffset(float distance) {
      super.setDistanceOffset(this.usesIdlePosition() ? this.getStandData().getIdleDistance() : distance);
   }

   @Override
   public void setRotationOffset(float rotation) {
      super.setRotationOffset(this.usesIdlePosition() ? this.getStandData().getIdleRotation() : rotation);
   }

   private static void registerRegularMoves(MoveMap<SoftAndWetStandEntity, SoftAndWetStandEntity.State> moveMap) {
      registerSharedMoves(moveMap, false);
      moveMap.register(MoveClass.SPECIAL1, PLUNDER, SoftAndWetStandEntity.State.PLUNDER).withCrouchingVariant(SoftAndWetStandEntity.State.IDLE);
      moveMap.registerImmediate(MoveClass.SPECIAL2, REKKA_1, SoftAndWetStandEntity.State.REKKA_1);
      moveMap.register(MoveClass.SPECIAL3, BUBBLE_BEATDOWN, SoftAndWetStandEntity.State.BUBBLE_BEATDOWN_HIT);
      moveMap.register(MoveClass.ULTIMATE, EXPLOSIVE_BUBBLE, SoftAndWetStandEntity.State.EXPLOSIVE_BUBBLE);
   }

   private static void registerGoBeyondMoves(MoveMap<SoftAndWetStandEntity, SoftAndWetStandEntity.State> moveMap) {
      registerSharedMoves(moveMap, true);
      moveMap.register(MoveClass.SPECIAL1, GUIDED_BUBBLE, SoftAndWetStandEntity.State.GUIDED_BUBBLE).withCrouchingVariant(SoftAndWetStandEntity.State.IDLE);
      moveMap.register(MoveClass.SPECIAL2, BUBBLE_BARRICADE, SoftAndWetStandEntity.State.BUBBLE_BARRICADE);
      moveMap.register(MoveClass.SPECIAL3, BUBBLE_TRAP, SoftAndWetStandEntity.State.BUBBLE_TRAP);
      moveMap.register(MoveClass.ULTIMATE, GO_BEYOND, SoftAndWetStandEntity.State.GO_BEYOND);
   }

   private static void registerSharedMoves(MoveMap<SoftAndWetStandEntity, SoftAndWetStandEntity.State> moveMap, boolean goBeyond) {
      moveMap.registerImmediate(MoveClass.LIGHT, LIGHT, SoftAndWetStandEntity.State.LIGHT);
      moveMap.register(MoveClass.HEAVY, goBeyond ? GB_HEAVY : HEAVY, SoftAndWetStandEntity.State.HEAVY);
      moveMap.register(MoveClass.BARRAGE, goBeyond ? GB_BARRAGE : BARRAGE, SoftAndWetStandEntity.State.BARRAGE);
      moveMap.registerImmediate(MoveClass.UTILITY, PLUNDER_MENU, null);
   }

   @Override
   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(SELECTED_BUBBLE_KIND, BubbleKind.UTILITY.ordinal());
   }

   public BubbleKind getSelectedBubbleKind() {
      return BubbleKind.byId((Integer)this.entityData.get(SELECTED_BUBBLE_KIND));
   }

   public void setSelectedBubbleKind(BubbleKind kind) {
      this.entityData.set(SELECTED_BUBBLE_KIND, kind.ordinal());
   }

   public void selectBubbleKind(BubbleKind kind) {
      if (kind != this.getSelectedBubbleKind()) {
         this.setSelectedBubbleKind(kind);
         if (this.getUser() instanceof ServerPlayer player) {
            PlunderPlayerState.remember(player, kind);
         }

         if (this.getCurrentMove() == null || !this.getCurrentMove().preventsMoves()) {
            this.setMove(SELECT_PLUNDER.copy(), SoftAndWetStandEntity.State.PLUNDER_SELECT);
         }
      }
   }

   public boolean isGoBeyondForm() {
      return this.getStandType() == SoftAndWetRegistries.SOFT_AND_WET_GO_BEYOND.get();
   }

   @NotNull
   public Set<LivingEntity> performPlunder(LivingEntity user) {
      if (!this.level().isClientSide()) {
         if (this.getSelectedBubbleKind() == BubbleKind.WEAPONIZED) {
            return this.doWeaponizedPlunder(user);
         }

         this.firePlunderBubble(user, false);
      }

      return Set.of();
   }

   @Nullable
   private SoftAndWetBubbleEntity firePlunderBubble(LivingEntity user, boolean guided) {
      return this.firePlunderBubble(user, guided, false);
   }

   @Nullable
   private SoftAndWetBubbleEntity firePlunderBubble(LivingEntity user, boolean guided, boolean ultimate) {
      BubbleKind kind = this.getSelectedBubbleKind();
      if (kind == BubbleKind.COLLECT && !SoftAndWetBubbleEntity.hasCollectCapacity(user)) {
         return null;
      } else {
         if (kind == BubbleKind.UTILITY && !user.onGround()) {
            SoftAndWetEffectTracker.protectUntilLanding(user);
         }

         if (this.isAimingAtOwnFeet(user) && kind != BubbleKind.WEAPONIZED) {
            if (kind == BubbleKind.COLLECT) {
               SoftAndWetBubbleEntity bubble = new HeldCollectBubbleEntity(this.level(), user);
               bubble.setGoBeyondOrigin(this.isGoBeyondForm());
               bubble.setSupercharged(ultimate);
               this.level().addFreshEntity(bubble);
               bubble.captureCollect(user, true);
               return bubble;
            } else {
               user.clearFire();
               if (kind == BubbleKind.UTILITY) {
                  SoftAndWetBubbleEntity.applyUtilityRecoil(user, ultimate);
               } else {
                  SoftAndWetEffectTracker.removeFriction(user, PlunderRules.frictionTicks(true, ultimate), user);
               }

               SoftAndWetBubbleEntity visual = this.fireBubble(user, kind, SoftAndWetBubbleEntity.Mode.PLUNDER_VISUAL, 1.25F, 24);
               if (visual != null) {
                  visual.setSupercharged(ultimate);
               }

               return visual;
            }
         } else {
            SoftAndWetBubbleEntity.Mode mode = ultimate && kind == BubbleKind.WEAPONIZED
               ? SoftAndWetBubbleEntity.Mode.EXPLOSIVE
               : (guided ? SoftAndWetBubbleEntity.Mode.GUIDED : SoftAndWetBubbleEntity.Mode.PLUNDER);
            SoftAndWetBubbleEntity bubble = this.fireBubble(user, kind, mode, guided ? 0.65F : 1.25F, 100);
            if (bubble != null) {
               bubble.setSupercharged(ultimate);
               if (kind == BubbleKind.UTILITY && !user.onGround()) {
                  SoftAndWetBubbleEntity.applyUtilityRecoil(user, ultimate);
                  bubble.markSelfUtilityApplied();
               }
            }

            return bubble;
         }
      }
   }

   private boolean isAimingAtOwnFeet(LivingEntity user) {
      Vec3 look = user.getLookAngle().normalize();
      HitResult hit = this.raycast(user, 2.5);
      if (!(look.y >= -0.8) && hit.getType() != Type.ENTITY) {
         BlockHitResult blockHit = this.level()
            .clip(
               new ClipContext(
                  user.getEyePosition(),
                  user.getEyePosition().add(look.scale(2.5)),
                  this.getSelectedBubbleKind() == BubbleKind.UTILITY ? Block.OUTLINE : Block.COLLIDER,
                  this.getSelectedBubbleKind() == BubbleKind.COLLECT ? Fluid.SOURCE_ONLY : Fluid.NONE,
                  user
               )
            );
         if (blockHit.getType() == Type.BLOCK) {
            BlockState state = this.level().getBlockState(blockHit.getBlockPos());
            if (this.getSelectedBubbleKind() == BubbleKind.COLLECT && state.getFluidState().isSource()
               || this.getSelectedBubbleKind() == BubbleKind.UTILITY && PlunderBlockInteractions.isControl(state)) {
               return false;
            }
         }

         double distance = (user.getEyeY() - user.getY()) / -look.y;
         return look.scale(distance).horizontalDistanceSqr() < 1.0;
      } else {
         return false;
      }
   }

   private Set<LivingEntity> doWeaponizedPlunder(LivingEntity user) {
      SoftAndWetBubbleEntity stored = this.getActiveBubbles(user)
         .stream()
         .filter(SoftAndWetBubbleEntity::hasContent)
         .min(Comparator.comparingInt(Entity::getId))
         .orElse(null);
      SoftAndWetBubbleEntity bubble = this.fireBubble(user, BubbleKind.WEAPONIZED, SoftAndWetBubbleEntity.Mode.SHOT, 1.35F, 100);
      if (stored != null) {
         bubble.copyStoredContentFrom(stored);
         stored.pop();
      }

      return Set.of();
   }

   public void storeOrSendBubble(LivingEntity user) {
      if (user.isShiftKeyDown()) {
         this.storeHeldItem(user);
      } else {
         this.sendOldestBubbleToCursor(user);
      }
   }

   private void storeHeldItem(LivingEntity user) {
      if (SoftAndWetBubbleEntity.hasCollectCapacity(user)) {
         InteractionHand hand = !user.getMainHandItem().isEmpty() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
         ItemStack held = user.getItemInHand(hand);
         if (held.isEmpty()) {
            this.spawnOrbitBubble(user, BubbleKind.COLLECT, ItemStack.EMPTY, null, false);
         } else {
            ItemStack stored = held.copyWithCount(1);
            held.shrink(1);
            this.spawnOrbitBubble(user, BubbleKind.COLLECT, stored, null, false);
         }
      }
   }

   private void sendOldestBubbleToCursor(LivingEntity user) {
      SoftAndWetBubbleEntity bubble = this.getActiveBubbles(user)
         .stream()
         .filter(entity -> entity.getMode() == SoftAndWetBubbleEntity.Mode.ORBIT)
         .min(Comparator.comparingInt(Entity::getId))
         .orElse(null);
      if (bubble == null) {
         this.spawnOrbitBubble(user, this.getSelectedBubbleKind(), ItemStack.EMPTY, null, false);
      } else {
         bubble.commandTo(this.aimPoint(user, 24.0));
      }
   }

   public static void commandCollectBubbles(LivingEntity user) {
      if (!user.level().isClientSide()) {
         Vec3 start = user.getEyePosition();
         Vec3 end = start.add(user.getLookAngle().scale(24.0));
         HitResult hit = user.level().clip(new ClipContext(start, end, Block.COLLIDER, Fluid.SOURCE_ONLY, user));
         Vec3 target = hit.getType() == Type.MISS ? end : hit.getLocation();

         for (SoftAndWetBubbleEntity bubble : user.level()
            .getEntitiesOfClass(
               SoftAndWetBubbleEntity.class, user.getBoundingBox().inflate(128.0), bubblex -> bubblex.getOwner() == user && bubblex.getKind() == BubbleKind.COLLECT
            )) {
            bubble.commandTo(target);
         }
      }
   }

   public static void popAllBubbles(ServerPlayer player) {
      PlunderPlayerState.cancelPending(player);
      List<SoftAndWetBubbleEntity> bubbles = new ArrayList<>();

      for (ServerLevel level : player.server.getAllLevels()) {
         for (Entity entity : level.getAllEntities()) {
            SoftAndWetEffectTracker.restoreFriction(entity, player.getUUID());
            if (entity instanceof SoftAndWetBubbleEntity) {
               SoftAndWetBubbleEntity bubble = (SoftAndWetBubbleEntity)entity;
               if (!bubble.isRemoved() && bubble.isOwnedBy(player)) {
                  bubbles.add(bubble);
               }
            }
         }
      }

      bubbles.forEach(SoftAndWetBubbleEntity::pop);
   }

   public void spawnBubbleBarricade(LivingEntity user) {
      UUID barricadeId = UUID.randomUUID();
      BarricadeLayout.Facing facing = BarricadeLayout.facing(user.getXRot(), user.getYRot());
      Vec3 origin = user.position().add(0.0, 1.0, 0.0);
      Vec3 center = origin.add(facing.forward().scale(2.0));
      BlockHitResult obstruction = this.level().clip(new ClipContext(origin, center, Block.COLLIDER, Fluid.NONE, user));
      if (obstruction.getType() == Type.BLOCK) {
         Vec3 safeCenter = obstruction.getLocation().add(Vec3.atLowerCornerOf(obstruction.getDirection().getNormal()).scale(0.7));
         origin = safeCenter.subtract(facing.forward().scale(2.0));
      }

      BubbleKind trapKind = this.isGoBeyondForm() ? BubbleKind.WEAPONIZED : BubbleKind.UTILITY;

      for (int i = 0; i < 6; i++) {
         SoftAndWetBubbleEntity bubble = new SoftAndWetBubbleEntity(this.level(), user, trapKind, SoftAndWetBubbleEntity.Mode.TRAP, 200);
         Vec3 pos = facing.bubblePosition(origin, i);
         bubble.setPos(pos.x, pos.y, pos.z);
         bubble.setBarricadeId(barricadeId);
         bubble.faceDirection(facing.forward());
         bubble.setDeltaMovement(Vec3.ZERO);
         this.level().addFreshEntity(bubble);
      }
   }

   @NotNull
   public Set<LivingEntity> captureInBubble(LivingEntity user) {
      if (this.level().isClientSide()) {
         return Set.of();
      } else {
         HitResult hit = this.raycast(user, 3.0);
         if (hit instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof LivingEntity living) {
            LivingEntity target = JUtils.getUserIfStand(living);
            if (this.isValidExternalTarget(target, user) && !SoftAndWetBubbleEntity.isCollectCaptured(target)) {
               BubbleTrapEntity bubble = new BubbleTrapEntity(this.level(), user);
               bubble.setPos(target.getX(), target.getY() + (double)target.getBbHeight() * 0.5, target.getZ());
               if (this.level().addFreshEntity(bubble)) {
                  bubble.triggerBubbleTrap(target);
                  return Set.of(target);
               }
            }

            return Set.of();
         }

         if (hit instanceof BlockHitResult blockHit) {
            BubbleTrapEntity bubble = new BubbleTrapEntity(this.level(), user);
            bubble.armBlockTrap(blockHit.getBlockPos());
            this.level().addFreshEntity(bubble);
         }

         return Set.of();
      }
   }

   @Override
   public void tryBlock() {
      boolean started = !this.blocking;
      super.tryBlock();
      if (started && !this.level().isClientSide() && this.hasUser() && this.getUserOrThrow().isShiftKeyDown()) {
         SoftAndWetBubbleEntity.launchCollectedItems(this.getUserOrThrow());
      }
   }

   @Nullable
   public SoftAndWetBubbleEntity fireUltimatePlunder(LivingEntity user) {
      PositionalSounds.play(this, SoftAndWetRegistries.PLUNDER_SOUND);
      return this.firePlunderBubble(user, false, true);
   }

   @Nullable
   public SoftAndWetBubbleEntity fireGuidedBubble(LivingEntity user) {
      return this.firePlunderBubble(user, true, true);
   }

   public SoftAndWetBubbleEntity fireGoBeyondBubble(LivingEntity user) {
      return this.fireBubble(user, BubbleKind.UTILITY, SoftAndWetBubbleEntity.Mode.GO_BEYOND, 1.4F, 100);
   }

   public void resetBeatdown() {
      this.beatdownTargetEntityId = -1;
      this.lastBeatdownFrame = -1;
      this.beatdownInitialChecked = false;
      this.beatdownConnected = false;
   }

   public boolean isBeatdownInitialChecked() {
      return this.beatdownInitialChecked;
   }

   public void markBeatdownInitialChecked() {
      this.beatdownInitialChecked = true;
   }

   public boolean isBeatdownConnected() {
      return this.beatdownConnected;
   }

   public void rememberBeatdownTarget(LivingEntity target) {
      this.beatdownTargetEntityId = target.getId();
      this.beatdownConnected = true;
      this.lastBeatdownFrame = -1;
   }

   @Nullable
   public LivingEntity getBeatdownTarget() {
      if (this.beatdownTargetEntityId < 0) {
         return null;
      } else {
         return this.level().getEntity(this.beatdownTargetEntityId) instanceof LivingEntity living ? living : null;
      }
   }

   public boolean markBeatdownFrame(int frame) {
      if (frame <= this.lastBeatdownFrame) {
         return false;
      } else {
         this.lastBeatdownFrame = frame;
         return true;
      }
   }

   @Nullable
   public LivingEntity findBeatdownTarget(LivingEntity user) {
      Vec3 center = user.getEyePosition().add(user.getLookAngle().normalize().scale(1.8));
      return this.level()
         .getEntitiesOfClass(
            LivingEntity.class,
            this.getBoundingBox().move(user.position().subtract(this.position())).inflate(2.2, 1.3, 2.2),
            target -> this.isValidExternalTarget(target, user) && target.distanceToSqr(center) < 7.0
         )
         .stream()
         .min(Comparator.comparingDouble(user::distanceToSqr))
         .orElse(null);
   }

   public void damageBeatdownTarget(LivingEntity target, LivingEntity user, float damage) {
      Vec3 knockback = user.getLookAngle().normalize().scale(0.25);
      Attacks.damageLogic(
         this.level(),
         JUtils.getUserIfStand(target),
         new AttackData(
            knockback,
            18,
            1,
            true,
            damage,
            true,
            6,
            this.level().damageSources().mobAttack(user),
            user,
            CommonHitPropertyComponent.HitAnimation.MID,
            this.getMoveUsage(),
            false,
            false,
            true
         )
      );
   }

   public void resetMoistureGlide() {
      this.moistureGlideHitEntityIds.clear();
      this.moistureGlideSpinStarted = false;
      if (!this.level().isClientSide() && this.hasUser()) {
         LivingEntity user = this.getUserOrThrow();
         Vec3 slide = horizontalLook(user).scale(0.7124999999999999);
         user.setDeltaMovement(slide.x, user.getDeltaMovement().y, slide.z);
         user.hurtMarked = true;
         SoftAndWetEffectTracker.glideFriction(user);
      }
   }

   public void startMoistureGlideSpinIfReady(int elapsedTicks) {
      if (!this.moistureGlideSpinStarted && elapsedTicks >= 28) {
         this.moistureGlideSpinStarted = true;
         this.setState(SoftAndWetStandEntity.State.MOISTURE_GLIDE_SPIN);
      }
   }

   public void tickMoistureGlide(LivingEntity user) {
      Vec3 motion = user.getDeltaMovement();
      Vec3 look = motion.horizontalDistanceSqr() > 0.001 ? new Vec3(motion.x, 0.0, motion.z).normalize() : horizontalLook(user);
      Vec3 slide = new Vec3(motion.x, 0.0, motion.z);
      if (slide.length() > 0.7124999999999999) {
         slide = slide.normalize().scale(0.7124999999999999);
         user.setDeltaMovement(slide.x, motion.y, slide.z);
         user.hurtMarked = true;
      }

      SoftAndWetEffectTracker.glideFriction(user);
      SoftAndWetEffectTracker.glideFriction(this);
      this.setDeltaMovement(slide.x, this.getDeltaMovement().y, slide.z);
      this.hurtMarked = true;
      AABB hitbox = user.getBoundingBox().expandTowards(look.scale(1.8)).inflate(1.1, 0.55, 1.1);

      for (LivingEntity target : this.level()
         .getEntitiesOfClass(
            LivingEntity.class, hitbox, targetx -> this.isValidExternalTarget(targetx, user) && !this.moistureGlideHitEntityIds.contains(targetx.getId())
         )) {
         this.moistureGlideHitEntityIds.add(target.getId());
         Vec3 knockback = look.scale(0.9).add(0.0, 0.18, 0.0);
         Attacks.damageLogic(
            this.level(),
            JUtils.getUserIfStand(target),
            new AttackData(
               knockback,
               20,
               1,
               true,
               3.0F,
               true,
               6,
               this.level().damageSources().mobAttack(user),
               user,
               CommonHitPropertyComponent.HitAnimation.LOW,
               this.getMoveUsage(),
               false,
               false,
               true
            )
         );
         JUtils.getUserIfStand(target).addEffect(new MobEffectInstance((MobEffect)JStatusRegistry.KNOCKDOWN.get(), 35, 0, true, false, true));
      }
   }

   @Nullable
   private SoftAndWetBubbleEntity fireBubble(LivingEntity user, BubbleKind kind, SoftAndWetBubbleEntity.Mode mode, float speed, int maxAge) {
      if (kind == BubbleKind.COLLECT && !SoftAndWetBubbleEntity.hasCollectCapacity(user)) {
         return null;
      } else {
         SoftAndWetBubbleEntity bubble = new SoftAndWetBubbleEntity(this.level(), user, kind, mode, maxAge);
         bubble.setGoBeyondOrigin(this.isGoBeyondForm());
         Vec3 start = user.getEyePosition().add(user.getLookAngle().normalize().scale(0.8));
         bubble.setPos(start.x, start.y, start.z);
         bubble.setDeltaMovement(user.getLookAngle().normalize().scale((double)speed));
         bubble.faceDirection(user.getLookAngle());
         this.level().addFreshEntity(bubble);
         return bubble;
      }
   }

   private void spawnVisualBubble(LivingEntity user, BubbleKind kind) {
      this.fireBubble(user, kind, SoftAndWetBubbleEntity.Mode.PLUNDER_VISUAL, 1.25F, 24);
   }

   private void spawnOrbitBubble(LivingEntity user, BubbleKind kind, ItemStack item, @Nullable MobEffectInstance effect, boolean fire) {
      if (kind != BubbleKind.COLLECT || SoftAndWetBubbleEntity.hasCollectCapacity(user)) {
         SoftAndWetBubbleEntity bubble = new SoftAndWetBubbleEntity(this.level(), user, kind, SoftAndWetBubbleEntity.Mode.ORBIT, 1200);
         bubble.setStoredItem(item);
         bubble.setStoredEffect(effect);
         bubble.setStoredFire(fire);
         bubble.faceDirection(user.getLookAngle());
         this.level().addFreshEntity(bubble);
      }
   }

   private List<SoftAndWetBubbleEntity> getActiveBubbles(LivingEntity user) {
      return this.level()
         .getEntitiesOfClass(
            SoftAndWetBubbleEntity.class,
            user.getBoundingBox().inflate(64.0),
            bubble -> bubble.isAlive() && bubble.getOwner() == user && bubble.getMode() == SoftAndWetBubbleEntity.Mode.ORBIT
         );
   }

   private HitResult raycast(LivingEntity user, double range) {
      Vec3 start = user.getEyePosition();
      Vec3 look = user.getLookAngle().normalize();
      Vec3 end = start.add(look.scale(range));
      HitResult blockHit = this.level().clip(new ClipContext(start, end, Block.COLLIDER, Fluid.NONE, user));
      double maxDistanceSqr = blockHit.getType() == Type.MISS ? range * range : start.distanceToSqr(blockHit.getLocation());
      EntityHitResult entityHit = null;
      double bestDistanceSqr = maxDistanceSqr;
      AABB searchBox = user.getBoundingBox().expandTowards(look.scale(range)).inflate(1.25);

      for (Entity entity : this.level()
         .getEntities(
            user,
            searchBox,
            entityx -> entityx instanceof LivingEntity living && this.isValidExternalTarget(living, user)
                  || entityx instanceof ItemEntity
                  || entityx instanceof PrimedTnt
         )) {
         double inflate = entity instanceof LivingEntity ? 0.85 : 0.45;
         AABB generousBox = entity.getBoundingBox().inflate(inflate);
         Optional<Vec3> hit = generousBox.contains(start) ? Optional.of(start) : generousBox.clip(start, end);
         if (!hit.isEmpty()) {
            double distanceSqr = start.distanceToSqr(hit.get());
            if (distanceSqr <= bestDistanceSqr) {
               bestDistanceSqr = distanceSqr;
               entityHit = new EntityHitResult(entity, hit.get());
            }
         }
      }

      return (HitResult)(entityHit == null ? blockHit : entityHit);
   }

   private Optional<SoftAndWetStandEntity.TargetHit> findLookTarget(LivingEntity user, double range) {
      if (this.raycast(user, range) instanceof EntityHitResult entityHit && entityHit.getEntity() instanceof LivingEntity living) {
         LivingEntity var10 = JUtils.getUserIfStand(living);
         if (!this.isValidExternalTarget(var10, user)) {
            return Optional.empty();
         }

         double hitHeight = entityHit.getLocation().y - var10.getY();
         return Optional.of(new SoftAndWetStandEntity.TargetHit(var10, entityHit.getLocation(), hitHeight <= (double)var10.getBbHeight() * 0.45));
      }

      return Optional.empty();
   }

   private Vec3 aimPoint(LivingEntity user, double range) {
      HitResult result = this.raycast(user, range);
      return result.getType() == Type.MISS ? user.getEyePosition().add(user.getLookAngle().normalize().scale(range)) : result.getLocation();
   }

   private boolean isValidExternalTarget(LivingEntity target, LivingEntity user) {
      return target.isAlive() && target != user && JUtils.getUserIfStand(target) != user;
   }

   private static Vec3 horizontalLook(LivingEntity user) {
      Vec3 look = user.getLookAngle();
      Vec3 flat = new Vec3(look.x, 0.0, look.z);
      return flat.lengthSqr() < 0.001 ? new Vec3(0.0, 0.0, 1.0) : flat.normalize();
   }

   @Override
   public void tick() {
      super.tick();
      if (!this.level().isClientSide() && this.isAlive() && this.hasUser() && !this.blocking) {
         if (this.getQueuedMove() == MoveInputType.LIGHT
            && this.getCurrentMove() != null
            && this.getCurrentMove().getMoveClass() == MoveClass.LIGHT
            && this.getCurrentMove().getFollowup() != null
            && !JUtils.isAffectedByTimeStop(this.getUserOrThrow())
            && !this.getUserOrThrow().hasEffect((MobEffect)JStatusRegistry.DAZED.get())
            && (!this.isRemote() || !this.hasEffect((MobEffect)JStatusRegistry.DAZED.get()))
            && this.getMoveStun() <= 5
            && this.initMove(MoveClass.LIGHT)) {
            this.setQueuedMove(null);
         }

         long now = this.level().getGameTime();
         this.processingQueuedCombo = true;

         try {
            if (!this.isGoBeyondForm() && this.rekkaCombo.hasQueuedInput(now)) {
               this.initMove(MoveClass.SPECIAL2);
            }
         } finally {
            this.processingQueuedCombo = false;
         }
      }
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      boolean heldRepeat = moveClass == MoveClass.LIGHT && this.lightInput.isHeld() && this.getQueuedMove() != MoveInputType.LIGHT;
      if (heldRepeat && !this.lightInput.canRepeat(this.level().getGameTime())) {
         return false;
      } else if (this.getCurrentMove() == null
         || this.getCurrentMove().getMoveClass() != MoveClass.LIGHT
         || this.getMoveStun() <= 0
         || moveClass == MoveClass.LIGHT && this.getCurrentMove().getFollowup() != null && this.getMoveStun() <= 5) {
         if (moveClass == MoveClass.LIGHT) {
            if (this.hasUser() && this.getUserOrThrow().isShiftKeyDown()) {
               COMMAND_COLLECT.perform(this, this.getUserOrThrow());
               return true;
            }

            if (this.tryFollowUp(moveClass, MoveClass.LIGHT)) {
               if (this.getQueuedMove() == MoveInputType.LIGHT) {
                  this.setQueuedMove(null);
               }

               this.rekkaCombo.reset();
               return true;
            }
         }

         if (moveClass == MoveClass.SPECIAL1 && this.hasUser() && this.getUserOrThrow().isShiftKeyDown()) {
            POP_ALL_BUBBLES.perform(this, this.getUserOrThrow());
            return true;
         } else if (moveClass != MoveClass.SPECIAL2 || this.isGoBeyondForm()) {
            boolean initiated = super.initMove(moveClass);
            if (initiated) {
               this.rekkaCombo.reset();
            }

            return initiated;
         } else if (this.hasUser() && this.getUserOrThrow().isShiftKeyDown()) {
            boolean initiated = super.initMove(moveClass);
            if (initiated) {
               this.rekkaCombo.reset();
            }

            return initiated;
         } else {
            return this.initTimedCombo(moveClass, this.rekkaCombo);
         }
      } else {
         if (moveClass == MoveClass.LIGHT && !heldRepeat) {
            this.setQueuedMove(MoveInputType.LIGHT);
         }

         return false;
      }
   }

   private boolean initTimedCombo(MoveClass moveClass, TimedCombo combo) {
      long now = this.level().getGameTime();
      int stage = combo.nextStage(now);
      if (this.hasUser()
         && !JUtils.isAffectedByTimeStop(this.getUserOrThrow())
         && !this.getUserOrThrow().hasEffect((MobEffect)JStatusRegistry.DAZED.get())
         && (!this.isRemote() || !this.hasEffect((MobEffect)JStatusRegistry.DAZED.get()))) {
         boolean continuing = stage > 1 && this.getCurrentMove() != null && this.getCurrentMove().getMoveClass() == moveClass;
         if (!this.canAttack() && !continuing) {
            if (!this.processingQueuedCombo) {
               this.queueCombo(combo, now);
            }

            return false;
         } else {
            MoveMap.Entry<SoftAndWetStandEntity, SoftAndWetStandEntity.State> entry = this.getFirstValidEntry(moveClass);
            if (stage != 0 && entry != null) {
               AbstractMove<?, ? super SoftAndWetStandEntity> move = entry.getMove();

               for (int i = 1; i < stage; i++) {
                  move = move.getFollowup();
                  if (move == null) {
                     return false;
                  }
               }

               SoftAndWetStandEntity.State animation = stage == 1 ? entry.getAnimState() : (SoftAndWetStandEntity.State)move.getAnimation();
               if (!this.handleMove(move.isCopyOnUse() ? move.copy() : move, entry.getCooldownType(), animation)) {
                  if (!this.processingQueuedCombo) {
                     this.queueCombo(combo, now);
                  }

                  return false;
               } else {
                  combo.accept(stage, now);
                  return true;
               }
            } else {
               if (stage == 0 && !this.processingQueuedCombo) {
                  this.queueCombo(combo, now);
               }

               return false;
            }
         }
      } else {
         return false;
      }
   }

   @Override
   public boolean canHoldMove(@Nullable MoveInputType type) {
      return type == MoveInputType.LIGHT ? true : type != MoveInputType.SPECIAL1 && !this.isTimedComboInput(type) && super.canHoldMove(type);
   }

   @Override
   public boolean acceptsUserMoveInit(MoveInputType type) {
      if (type == MoveInputType.SPECIAL1 && this.hasUser() && SoftAndWetBubbleEntity.releaseSelfBubble(this.getUserOrThrow())) {
         return false;
      } else {
         return type == MoveInputType.SPECIAL2 && !this.isGoBeyondForm() && !this.rekkaCombo.press() ? false : super.acceptsUserMoveInit(type);
      }
   }

   @Override
   public void onUserMoveInput(AbstractMove<?, ? super SoftAndWetStandEntity> currentMove, MoveInputType type, boolean pressed, boolean moveInitiated) {
      // $VF: Couldn't be decompiled
      // Please report this to the Vineflower issue tracker, at https://github.com/Vineflower/vineflower/issues with a copy of the class file (if you have the rights to distribute it!)
      // java.lang.StackOverflowError
      //   at org.jetbrains.java.decompiler.struct.StructContext.getClass(StructContext.java:77)
      //   at org.jetbrains.java.decompiler.struct.StructContext.instanceOf(StructContext.java:282)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.InvocationExprent.lambda$isMappingInBounds$18(InvocationExprent.java:1598)
      //   at org.jetbrains.java.decompiler.modules.decompiler.exps.InvocationExprent.lambda$isMappingInBounds$19(InvocationExprent.java:1648)
      //
      // Bytecode:
      // 00: aload 2
      // 01: getstatic net/arna/jcraft/api/attack/enums/MoveInputType.LIGHT Lnet/arna/jcraft/api/attack/enums/MoveInputType;
      // 04: if_acmpne 16
      // 07: aload 0
      // 08: getfield net/samuel/softandwet/common/stand/SoftAndWetStandEntity.lightInput Lnet/samuel/softandwet/util/LightInputState;
      // 0b: iload 3
      // 0c: aload 0
      // 0d: invokevirtual net/samuel/softandwet/common/stand/SoftAndWetStandEntity.level ()Lnet/minecraft/world/level/Level;
      // 10: invokevirtual net/minecraft/world/level/Level.getGameTime ()J
      // 13: invokevirtual net/samuel/softandwet/util/LightInputState.update (ZJ)V
      // 16: aload 2
      // 17: getstatic net/arna/jcraft/api/attack/enums/MoveInputType.SPECIAL2 Lnet/arna/jcraft/api/attack/enums/MoveInputType;
      // 1a: if_acmpne 2b
      // 1d: aload 0
      // 1e: invokevirtual net/samuel/softandwet/common/stand/SoftAndWetStandEntity.isGoBeyondForm ()Z
      // 21: ifne 2b
      // 24: aload 0
      // 25: getfield net/samuel/softandwet/common/stand/SoftAndWetStandEntity.rekkaCombo Lnet/samuel/softandwet/util/TimedCombo;
      // 28: goto 2c
      // 2b: aconst_null
      // 2c: astore 5
      // 2e: aload 5
      // 30: ifnull 45
      // 33: iload 3
      // 34: ifeq 40
      // 37: aload 5
      // 39: invokevirtual net/samuel/softandwet/util/TimedCombo.press ()Z
      // 3c: pop
      // 3d: goto 45
      // 40: aload 5
      // 42: invokevirtual net/samuel/softandwet/util/TimedCombo.release ()V
      // 45: aload 0
      // 46: aload 1
      // 47: aload 2
      // 48: iload 3
      // 49: iload 4
      // 4b: invokespecial net/arna/jcraft/api/stand/StandEntity.onUserMoveInput (Lnet/arna/jcraft/api/attack/moves/AbstractMove;Lnet/arna/jcraft/api/attack/enums/MoveInputType;ZZ)V
      // 4e: return
   }

   @Override
   public void queueMove(@Nullable MoveInputType type) {
      if (type == MoveInputType.LIGHT && this.getCurrentMove() != null && this.getCurrentMove().getMoveClass() == MoveClass.LIGHT) {
         if (!this.lightInput.isHeld()) {
            this.setQueuedMove(type);
         }
      } else {
         if (type == MoveInputType.SPECIAL2 && !this.isGoBeyondForm()) {
            this.queueCombo(this.rekkaCombo, this.level().getGameTime());
         } else {
            super.queueMove(type);
            if (type != null && this.getQueuedMove() == type) {
               this.rekkaCombo.clearQueuedInput();
            }
         }
      }
   }

   private void queueCombo(TimedCombo combo, long now) {
      combo.queue(now);
      super.queueMove(null);
   }

   private boolean isTimedComboInput(@Nullable MoveInputType type) {
      return type == MoveInputType.SPECIAL2 && !this.isGoBeyondForm();
   }

   @Override
   public void addAdditionalSaveData(@NotNull CompoundTag tag) {
      super.addAdditionalSaveData(tag);
      tag.putInt("SelectedBubbleKind", this.getSelectedBubbleKind().ordinal());
   }

   @Override
   public void readAdditionalSaveData(@NotNull CompoundTag tag) {
      super.readAdditionalSaveData(tag);
      if (tag.contains("SelectedBubbleKind")) {
         this.setSelectedBubbleKind(BubbleKind.byId(tag.getInt("SelectedBubbleKind")));
      }
   }

   @NotNull
   public SoftAndWetStandEntity getThis() {
      return this;
   }

   protected SoftAndWetStandEntity.State[] getStateValues() {
      return SoftAndWetStandEntity.State.values();
   }

   public SoftAndWetStandEntity.State getBlockState() {
      return SoftAndWetStandEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<SoftAndWetStandEntity> {
      IDLE(AzCommand.create("base_controller", "animation.soft_and_wet.idle", AzPlayBehaviors.LOOP)),
      LIGHT(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      REKKA_1(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.rekka1", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      REKKA_2(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.rekka2", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      REKKA_3(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.rekka3", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.soft_and_wet.block", AzPlayBehaviors.LOOP)),
      HEAVY(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      UPPERCUT(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.barrage", AzPlayBehaviors.LOOP)),
      PLUNDER(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.plunder", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BUBBLE_TRAP(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.bubble_trap", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BUBBLE_BEATDOWN_HIT(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.shovel_beatdown", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BUBBLE_BEATDOWN(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.shovel_beatdown_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      EXPLOSIVE_BUBBLE(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.ultimate_plunder", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GUIDED_BUBBLE(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.ultimate_plunder", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GO_BEYOND(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.go_beyond", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      MOISTURE_GLIDE_START(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.moisture_glide_start", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      MOISTURE_GLIDE_SPIN(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.moisture_glide_spin", AzPlayBehaviors.LOOP)),
      STORE(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.plunder", AzPlayBehaviors.PLAY_ONCE)),
      BUBBLE_BARRICADE(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.bubble_barricade", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      PLUNDER_SELECT(Attacks.createAnimationCommand("base_controller", "animation.soft_and_wet.plunder_select", AzPlayBehaviors.HOLD_ON_LAST_FRAME));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(SoftAndWetStandEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }

   private static record TargetHit(LivingEntity target, Vec3 location, boolean feet) {
   }
}
