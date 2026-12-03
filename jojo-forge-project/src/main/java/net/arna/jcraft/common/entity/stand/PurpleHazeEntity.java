package net.arna.jcraft.common.entity.stand;

import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import lombok.NonNull;
import mod.azure.azurelib.animation.dispatch.command.AzCommand;
import mod.azure.azurelib.animation.play_behavior.AzPlayBehaviors;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.StateContainer;
import net.arna.jcraft.api.attack.MoveMap.Entry;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.component.player.CommonPhComponent;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JStandTypeRegistry;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandData;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.api.stand.StandInfo;
import net.arna.jcraft.api.stand.StandType;
import net.arna.jcraft.api.stand.StandTypeUtil;
import net.arna.jcraft.api.stand.SummonData;
import net.arna.jcraft.common.ai.AttackerBrainInfo;
import net.arna.jcraft.common.ai.CombatEntityContext;
import net.arna.jcraft.common.ai.CombatInstantContext;
import net.arna.jcraft.common.ai.brain.StandAttackerBrain;
import net.arna.jcraft.common.attack.moves.purplehaze.BackhandAttack;
import net.arna.jcraft.common.attack.moves.purplehaze.PHGroundSlamAttack;
import net.arna.jcraft.common.attack.moves.purplehaze.PHRekkaAttack;
import net.arna.jcraft.common.attack.moves.purplehaze.PlayMove;
import net.arna.jcraft.common.attack.moves.shared.GrabAttack;
import net.arna.jcraft.common.attack.moves.shared.KnockdownAttack;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleAttack;
import net.arna.jcraft.common.attack.moves.shared.SimpleMultiHitAttack;
import net.arna.jcraft.common.util.JParticleType;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.StandAnimationState;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public final class PurpleHazeEntity extends AbstractPurpleHazeEntity<PurpleHazeEntity, PurpleHazeEntity.State> {
   public static final MoveSet MOVE_SET = MoveSetManager.create(
      JStandTypeRegistry.PURPLE_HAZE, PurpleHazeEntity::registerMoves, PurpleHazeEntity.class, PurpleHazeEntity.State.class
   );
   public static final StandData DATA = StandData.builder()
      .idleRotation(225.0F)
      .info(
         StandInfo.builder()
            .name(Component.translatable("entity.jcraft.purple_haze"))
            .proCount(3)
            .conCount(2)
            .freeSpace(
               Component.literal(
                  "PASSIVE: Rage\nBuilds up while the stand is summoned.\nMaxes out after 1 minute. When maxed, aura turns red.\nRage decreases by half with each living thing Purple Haze kills.\nPurple Haze has a chance to target it's own user which increases with rage.\n\nHold Utility to control Purple Haze for a limited time, shown with a purple gauge.\n\nEVOLUTION: Give Purple Haze any flower after it has killed a stand user.\nDoing this 5 times will evolve it into Purple Haze: Distortion."
               )
            )
            .skinName(Component.literal("Toxin"))
            .skinName(Component.literal("Stopping Force"))
            .skinName(Component.literal("Reversal"))
            .build()
      )
      .summonData(SummonData.of(JSoundRegistry.PH_SUMMON))
      .build();
   @NonNull
   private static final KnockdownAttack CROUCHING_LIGHT_FOLLOWUP_ATTACK = (KnockdownAttack)BACKHAND_FOLLOWUP.copy()
      .withAnim(PurpleHazeEntity.State.BACKHAND_FOLLOWUP);
   @NonNull
   private static final BackhandAttack CROUCHING_LIGHT_ATTACK = (BackhandAttack)BACKHAND.copy().withFollowup(CROUCHING_LIGHT_FOLLOWUP_ATTACK);
   @NonNull
   private static final SimpleAttack LIGHT_FOLLOWUP_ATTACK = (SimpleAttack)LIGHT_FOLLOWUP.copy().withAnim(PurpleHazeEntity.State.LIGHT_FOLLOWUP);
   @NonNull
   private static final SimpleAttack LIGHT_ATTACK = (SimpleAttack)((SimpleAttack)LIGHT.copy().withFollowup(LIGHT_FOLLOWUP_ATTACK))
      .withCrouchingVariant(CROUCHING_LIGHT_ATTACK);
   @NonNull
   private static final MainBarrageAttack BARRAGE_ATTACK = AbstractPurpleHazeEntity.BARRAGE.copy();
   @NonNull
   private static final SimpleAttack HEAVY_ATTACK = HEAVY.copy();
   @NonNull
   private static final KnockdownAttack REKKA_3 = (KnockdownAttack)REKKA3.copy().withAnim(PurpleHazeEntity.State.REKKA3);
   @NonNull
   private static final SimpleAttack REKKA_2 = (SimpleAttack)((SimpleAttack)REKKA2.copy().withAnim(PurpleHazeEntity.State.REKKA2)).withFollowup(REKKA_3);
   @NonNull
   private static final PHRekkaAttack REKKA_1 = (PHRekkaAttack)((PHRekkaAttack)REKKA1.copy().withAnim(PurpleHazeEntity.State.REKKA1)).withFollowup(REKKA_2);
   @NonNull
   private static final PHGroundSlamAttack GROUND_SLAM = AbstractPurpleHazeEntity.GROUND_SLAM.copy();
   public static final SimpleAttack GRAB_HIT_FINAL = (SimpleAttack)((SimpleAttack)((SimpleAttack)((SimpleAttack)new SimpleAttack(
                  0, 27, 34, 0.75F, 4.0F, 8, 2.0F, 1.25F, 0.0F
               )
               .withImpactSound(JSoundRegistry.IMPACT_1))
            .withHitSpark(JParticleType.HIT_SPARK_2))
         .withLaunch())
      .withInfo(Component.literal("Grab (Final Hit)"), Component.empty());
   public static final SimpleMultiHitAttack GRAB_HIT = (SimpleMultiHitAttack)((SimpleMultiHitAttack)((SimpleMultiHitAttack)((SimpleMultiHitAttack)new SimpleMultiHitAttack(
                  0, 34, 0.75F, 1.0F, 10, 2.0F, 0.0F, 0.0F, IntSet.of(new int[]{6, 8, 10, 12, 14, 16, 18})
               )
               .withImpactSound(JSoundRegistry.IMPACT_1))
            .withStunType(StunType.UNBURSTABLE))
         .withFinisher(19, GRAB_HIT_FINAL))
      .withInfo(Component.literal("Grab (Final Hit)"), Component.empty());
   public static final GrabAttack GRAB = (GrabAttack)((GrabAttack)((GrabAttack)((GrabAttack)new GrabAttack(
                  280, 12, 24, 0.75F, 0.0F, 45, 1.5F, 0.0F, 0.0F, GRAB_HIT, StateContainer.of(PurpleHazeEntity.State.GRAB_HIT), 25, 1.0
               )
               .withCrouchingVariant(GROUND_SLAM))
            .withSound(JSoundRegistry.D4C_THROW))
         .withImpactSound(JSoundRegistry.PH_GRAB_HIT))
      .withInfo(Component.literal("Grab"), Component.literal("unblockable, combo finisher"));
   private static final PlayMove PLAY = (PlayMove)new PlayMove(0, 30, 31).withInfo(Component.literal("Playing with flower"), Component.empty());
   public static final int MAX_OBEDIENCE = 60;
   public static final int MAX_OBEDIENCE_GAIN_COOLDOWN = 40;
   private int obedienceGainCooldown = 0;
   private static final EntityDataAccessor OBEDIENCE = SynchedEntityData.defineId(PurpleHazeEntity.class, EntityDataSerializers.INT);
   public static final int MAX_RAGE = 1200;
   private int rage = 0;
   private boolean allowMoveUsage = false;
   private boolean wantToDesummon = false;
   private boolean flowerable = false;
   private boolean hasFlower = false;
   private boolean toEvolve = false;
   private final AttackerBrainInfo attackerBrainInfo = new AttackerBrainInfo(15);
   final Comparator<LivingEntity> distanceComparator = (entity1, entity2) -> {
      double distance1 = this.distanceToSqr(entity1);
      double distance2 = this.distanceToSqr(entity2);
      return Double.compare(distance1, distance2);
   };

   public int getObedience() {
      return (Integer)this.entityData.get(OBEDIENCE);
   }

   public void setObedience(int obedience) {
      this.entityData.set(OBEDIENCE, obedience);
   }

   public PurpleHazeEntity(Level worldIn) {
      super((StandType)JStandTypeRegistry.PURPLE_HAZE.get(), worldIn);
      this.auraColors = new Vector3f[]{
         new Vector3f(1.0F, 0.2F, 0.6F), new Vector3f(0.3F, 1.0F, 0.6F), new Vector3f(1.0F, 1.0F, 1.0F), new Vector3f(0.5F, 0.3F, 1.0F)
      };
   }

   protected void defineSynchedData() {
      super.defineSynchedData();
      this.entityData.define(OBEDIENCE, 0);
   }

   public Vector3f getAuraColor() {
      return this.rage == 1200 ? new Vector3f(1.0F, 0.0F, 0.0F) : super.getAuraColor();
   }

   public void desummon() {
      LivingEntity user = this.getUser();
      if (user != null) {
         if (this.toEvolve) {
            JComponentPlatformUtils.getStandComponent(this.getUserOrThrow()).setType((StandType)JStandTypeRegistry.PURPLE_HAZE_DISTORTION.get());
            JCraft.summon(this.level(), this.getUserOrThrow());
         }

         if (!JUtils.canAct(this) || !JUtils.canAct(user)) {
            return;
         }
      }

      super.desummon();
   }

   private static void registerMoves(MoveMap moves) {
      Entry light = moves.register(MoveClass.LIGHT, LIGHT_ATTACK, PurpleHazeEntity.State.PUNCH);
      light.withFollowup(PurpleHazeEntity.State.LIGHT_FOLLOWUP);
      light.withCrouchingVariant(PurpleHazeEntity.State.BACKHAND).withFollowup(PurpleHazeEntity.State.BACKHAND_FOLLOWUP);
      moves.register(MoveClass.BARRAGE, BARRAGE_ATTACK, PurpleHazeEntity.State.BARRAGE);
      moves.register(MoveClass.HEAVY, HEAVY_ATTACK, PurpleHazeEntity.State.HEAVY);
      moves.register(MoveClass.SPECIAL1, LAUNCH_CAPSULE, PurpleHazeEntity.State.LAUNCH).withCrouchingVariant(PurpleHazeEntity.State.LAUNCH2);
      moves.register(MoveClass.SPECIAL2, REKKA_1, PurpleHazeEntity.State.REKKA1);
      moves.register(MoveClass.SPECIAL3, GRAB, PurpleHazeEntity.State.GRAB).withCrouchingVariant(PurpleHazeEntity.State.GROUND_SLAM);
      moves.register(MoveClass.ULTIMATE, FULL_RELEASE, PurpleHazeEntity.State.FULL_RELEASE);
   }

   public void queueMove(MoveInputType type) {
      if (!this.wantToDesummon) {
         super.queueMove(type);
      }
   }

   public boolean handleMove(MoveClass moveClass) {
      Entry entry = this.getFirstValidEntry(moveClass);
      if (entry == null) {
         return false;
      } else {
         LivingEntity user = this.getUser();
         if (user == null) {
            return false;
         } else {
            LivingEntity stateChecker = (LivingEntity)(this.isRemote() && !this.remoteControllable() ? this : user);
            if (!stateChecker.onGround() && entry.getAerialVariant() != null) {
               entry = entry.getAerialVariant();
            }

            if (stateChecker.isShiftKeyDown() && entry.getCrouchingVariant() != null) {
               entry = entry.getCrouchingVariant();
            }

            if (!stateChecker.onGround() && entry.getAerialVariant() != null) {
               entry = entry.getAerialVariant();
            }

            AbstractMove move = entry.getMove();
            return this.handleMove(move.isCopyOnUse() ? move.copy() : move, entry.getCooldownType(), (PurpleHazeEntity.State)entry.getAnimState());
         }
      }
   }

   public void setMove(AbstractMove move, @Nullable PurpleHazeEntity.State animState) {
      super.setMove(move, animState);
      if (this.tickCount > 20) {
         move.allowHitUser();
      }
   }

   public boolean allowMoveHandling() {
      return true;
   }

   public boolean acceptsUserMoveInit(MoveInputType type) {
      return this.allowMoveUsage;
   }

   public boolean remoteControllable() {
      return false;
   }

   public boolean forwardInputToSpec(MoveInputType type) {
      return !this.allowMoveUsage;
   }

   public void onUserMoveInput(AbstractMove currentMove, MoveInputType type, boolean pressed, boolean moveInitiated) {
      if (type != MoveInputType.UTILITY) {
         if (type == MoveInputType.STAND_SUMMON && pressed && this.tickCount > 1) {
            this.wantToDesummon = true;
         } else {
            if (this.allowMoveUsage) {
               super.onUserMoveInput(currentMove, type, pressed, moveInitiated);
            }
         }
      } else {
         this.allowMoveUsage = this.getObedience() > 0 && pressed;
      }
   }

   public void standBlock() {
      if (this.hasUser()) {
         for (Projectile projectile : this.level().getEntitiesOfClass(Projectile.class, this.getBoundingBox().inflate(0.75), EntitySelector.ENTITY_STILL_ALIVE)) {
            if (projectile.getOwner() != this.getUserOrThrow()) {
               projectile.setDeltaMovement(projectile.getDeltaMovement().scale(-0.5).add(0.0, -0.1, 0.0));
               projectile.hurtMarked = true;
            }
         }

         if (!this.isRemote()) {
            JCraft.stun(this.getUserOrThrow(), 2, 2);
         }

         this.getUserOrThrow().addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 5, 3, false, false, true));
      }
   }

   public void tick() {
      super.tick();
      if (this.hasFlower) {
         if (this.getMoveStun() > 0) {
            this.rage = 0;
            if (this.navigation.isInProgress()) {
               this.navigation.stop();
            }
         } else {
            this.desummon();
         }
      } else {
         if (++this.rage >= 1200) {
            this.rage = 1200;
         }

         LivingEntity user = this.getUser();
         if (user == null) {
            return;
         }

         if (!this.level().isClientSide()) {
            if (this.wantToDesummon) {
               if (this.queuedMove != null) {
                  this.queuedMove = null;
               }

               this.desummon();
               return;
            }

            if (this.getTarget() == null) {
               this.wantToBlock = false;
            }

            int obedience = this.getObedience();
            if (this.allowMoveUsage) {
               this.setObedience(--obedience);
               this.obedienceGainCooldown = 40;
               if (obedience <= 0) {
                  this.allowMoveUsage = false;
               }
            } else if (this.obedienceGainCooldown > 0) {
               this.obedienceGainCooldown--;
            } else if (obedience < 60) {
               this.setObedience(obedience + 1);
            }

            boolean isRemote = this.isRemote();
            if (!this.remoteControllable()) {
               if (this.getAlphaOverride() != 1.0F) {
                  this.setAlphaOverride(1.0F);
               }

               LivingEntity target = this.getTarget();
               if (target != null && !target.isAlive() || target instanceof Player player && (player.isCreative() || player.isSpectator())) {
                  target = null;
               }

               if (target == null) {
                  List<LivingEntity> potentialTargets = this.level()
                     .getEntitiesOfClass(
                        LivingEntity.class,
                        this.getBoundingBox().inflate(64.0),
                        EntitySelector.NO_CREATIVE_OR_SPECTATOR.and(EntitySelector.LIVING_ENTITY_STILL_ALIVE).and(entity -> entity.getType() != JEntityTypeRegistry.HAMON_WAVE)
                     );
                  potentialTargets.remove(this);
                  potentialTargets.sort(this.distanceComparator);

                  for (LivingEntity potentialTarget : potentialTargets) {
                     if (this.hasLineOfSight(potentialTarget)) {
                        if (potentialTarget instanceof StandEntity<?, ?> standEntity && standEntity.hasUser()) {
                           this.setTarget(standEntity.getUserOrThrow());
                           break;
                        }

                        if (potentialTarget != user) {
                           this.setTarget(potentialTarget);
                           break;
                        }

                        if (this.tickCount % 20 == 0 && this.random.nextDouble() * 1200.0 <= (double)this.rage) {
                           this.setTarget(user);
                           break;
                        }
                     }
                  }
               } else {
                  double speed = this.getAttributeValue(Attributes.MOVEMENT_SPEED);
                  if (((LivingEntity)Objects.requireNonNull(user)).hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
                     speed = (double)user.getSpeed();
                  }

                  if (this.tickCount % 4 == 0) {
                     this.navigation.moveTo(target, speed);
                  }
               }

               if (!isRemote) {
                  this.setRemote(true);
               }
            }

            if (isRemote) {
               this.tickRemoteState(this.navigation.isInProgress() ? this.getMoveControl().getSpeedModifier() : 0.0, (double)this.getMoveControl().strafeRight, this.onGround());
               if (!this.allowMoveUsage) {
                  StandAttackerBrain.tick(this, this.attackerBrainInfo);
               }
            }
         }
      }
   }

   protected boolean doAutoBlocking(Mob mob, int aiLevel, int reactionTime, CombatEntityContext enemyCtx, double distance) {
      return false;
   }

   public void executePlan(int aiLevel, AttackerBrainInfo info, CombatInstantContext combatCtx) {
      super.executePlan(aiLevel, info, combatCtx);
      LivingEntity user = this.getUser();
      if (user instanceof Mob) {
         info.setDesiredStandOffTime(this.getTarget() == user ? this.random.nextInt(80) : 0);
      }
   }

   public float getSpeed() {
      return 0.15F;
   }

   protected float getFlyingSpeed() {
      return 0.02F;
   }

   protected void tickRemoteState(double f, double s, boolean dashing) {
      LivingEntity user = this.getUserOrThrow();
      if (this.getMoveStun() <= 0) {
         if (JUtils.canAct(user)) {
            if (f == 0.0) {
               if (s > 0.0) {
                  this.setStateNoReset(this.onGround() ? PurpleHazeEntity.State.RIGHT : PurpleHazeEntity.State.RIGHT_DASH);
               } else if (s < 0.0) {
                  this.setStateNoReset(this.onGround() ? PurpleHazeEntity.State.LEFT : PurpleHazeEntity.State.LEFT_DASH);
               } else {
                  this.setStateNoReset(PurpleHazeEntity.State.IDLE);
               }
            } else {
               if (f < 0.0) {
                  this.setStateNoReset(this.onGround() ? PurpleHazeEntity.State.BACKWARD : PurpleHazeEntity.State.BACKWARD_DASH);
               }

               if (f > 0.0) {
                  this.setStateNoReset(this.onGround() ? PurpleHazeEntity.State.FORWARD : PurpleHazeEntity.State.FORWARD_DASH);
               }
            }
         } else {
            this.setStateNoReset(PurpleHazeEntity.State.HURT);
         }
      }
   }

   @NonNull
   public PurpleHazeEntity getThis() {
      return this;
   }

   public void freshKill(@Nullable LivingEntity entity) {
      super.freshKill(entity);
      if (!StandTypeUtil.isNone(JComponentPlatformUtils.getStandComponent(entity).getType())) {
         this.flowerable = true;
      }
   }

   @NotNull
   protected InteractionResult mobInteract(Player player, @NotNull InteractionHand hand) {
      ItemStack stack = player.getItemInHand(hand);
      if (player != this.getUser() || !stack.is(ItemTags.FLOWERS)) {
         return InteractionResult.PASS;
      } else if (!this.flowerable) {
         return InteractionResult.FAIL;
      } else {
         this.setItemInHand(InteractionHand.MAIN_HAND, stack.copy());
         stack.shrink(1);
         this.flowerable = false;
         this.hasFlower = true;
         if (!this.level().isClientSide()) {
            this.setMove(PLAY, PurpleHazeEntity.State.PLAY);
            CommonPhComponent ph = JComponentPlatformUtils.getPhData(player);
            ph.increaseLevel();
            if (ph.getLevel() >= 5) {
               ph.resetLevel();
               this.toEvolve = true;
            }
         }

         return InteractionResult.SUCCESS;
      }
   }

   protected PurpleHazeEntity.State[] getStateValues() {
      return PurpleHazeEntity.State.values();
   }

   public PurpleHazeEntity.State getBlockState() {
      return PurpleHazeEntity.State.BLOCK;
   }

   public static enum State implements StandAnimationState<PurpleHazeEntity> {
      IDLE(AzCommand.create("base_controller", "animation.purple_haze.idle", AzPlayBehaviors.LOOP)),
      PUNCH(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.light", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BLOCK(AzCommand.create("base_controller", "animation.purple_haze.block", AzPlayBehaviors.LOOP)),
      HEAVY(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.heavy", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      FULL_RELEASE(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.full_release", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GROUND_SLAM(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.ground_slam", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BARRAGE(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.barrage", AzPlayBehaviors.LOOP)),
      LAUNCH(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.launch", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LAUNCH2(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.launch2", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      REKKA1(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.rekka1", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      REKKA2(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.rekka2", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      REKKA3(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.rekka3", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.grab", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      GRAB_HIT(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.grab_hit", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BACKHAND(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.backhand", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      BACKHAND_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.backhand_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      LIGHT_FOLLOWUP(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.light_followup", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      HURT(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.hurt", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      PLAY(Attacks.createAnimationCommand("base_controller", "animation.purple_haze.play", AzPlayBehaviors.HOLD_ON_LAST_FRAME)),
      FORWARD(AzCommand.create("base_controller", "animation.purple_haze.forw", AzPlayBehaviors.LOOP)),
      BACKWARD(AzCommand.create("base_controller", "animation.purple_haze.back", AzPlayBehaviors.LOOP)),
      LEFT(AzCommand.create("base_controller", "animation.purple_haze.left", AzPlayBehaviors.LOOP)),
      RIGHT(AzCommand.create("base_controller", "animation.purple_haze.right", AzPlayBehaviors.LOOP)),
      FORWARD_DASH(AzCommand.create("base_controller", "animation.purple_haze.fdash", AzPlayBehaviors.LOOP)),
      BACKWARD_DASH(AzCommand.create("base_controller", "animation.purple_haze.bdash", AzPlayBehaviors.LOOP)),
      LEFT_DASH(AzCommand.create("base_controller", "animation.purple_haze.ldash", AzPlayBehaviors.LOOP)),
      RIGHT_DASH(AzCommand.create("base_controller", "animation.purple_haze.rdash", AzPlayBehaviors.LOOP));

      private final AzCommand animator;

      private State(AzCommand animator) {
         this.animator = animator;
      }

      public void playAnimation(PurpleHazeEntity attacker) {
         this.animator.sendForEntity(attacker);
      }
   }
}
