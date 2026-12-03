package net.arna.jcraft.api.attack.moves;

import com.google.common.base.MoreObjects;
import com.mojang.datafixers.Products.P5;
import com.mojang.datafixers.kinds.App;
import com.mojang.datafixers.util.Function10;
import com.mojang.datafixers.util.Function11;
import com.mojang.datafixers.util.Function12;
import com.mojang.datafixers.util.Function13;
import com.mojang.datafixers.util.Function14;
import com.mojang.datafixers.util.Function15;
import com.mojang.datafixers.util.Function16;
import com.mojang.datafixers.util.Function3;
import com.mojang.datafixers.util.Function4;
import com.mojang.datafixers.util.Function5;
import com.mojang.datafixers.util.Function6;
import com.mojang.datafixers.util.Function7;
import com.mojang.datafixers.util.Function8;
import com.mojang.datafixers.util.Function9;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import dev.architectury.platform.Platform;
import dev.architectury.registry.registries.RegistrySupplier;
import it.unimi.dsi.fastutil.ints.IntObjectPair;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import lombok.NonNull;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.JRegistries;
import net.arna.jcraft.api.MoveSelectionResult;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveType;
import net.arna.jcraft.api.attack.core.MoveAction;
import net.arna.jcraft.api.attack.core.MoveCondition;
import net.arna.jcraft.api.attack.core.RunMoment;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.misc.BoundSoundPlayer;
import net.arna.jcraft.api.registry.JEntityTypeRegistry;
import net.arna.jcraft.api.registry.JSoundRegistry;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.attack.actions.PlaySoundAction;
import net.arna.jcraft.common.attack.core.data.BaseMoveExtras;
import net.arna.jcraft.common.gravity.api.GravityChangerAPI;
import net.arna.jcraft.common.util.ExtraProducts;
import net.arna.jcraft.common.util.JUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.ApiStatus.Internal;

public abstract class AbstractMove<T extends AbstractMove<T, A>, A extends IAttacker<? extends A, ?>> {
   private final List<MoveCondition<?, ? super A>> conditions = new ArrayList<>();
   private final List<MoveAction<?, ? super A>> actions = new ArrayList<>();
   private T originalMove = this.getThis();
   private Class<? extends A> attackerClass;
   private MoveClass moveClass;
   private int cooldown;
   private int windup;
   private int duration;
   private float moveDistance;
   private Enum<?> animation;
   @NonNull
   private Component name = Component.empty();
   @NonNull
   private Component description = Component.empty();
   @Nullable
   private AbstractMove<?, ? super A> crouchingVariant;
   @Nullable
   private AbstractMove<?, ? super A> aerialVariant;
   @Nullable
   private AbstractMove<?, ? super A> followup;
   private boolean isCrouchingVariant;
   private boolean isAerialVariant;
   private boolean isFollowup;
   private int armor;
   private IntObjectPair<AbstractMove<?, ? super A>> finisher;
   protected MobilityType mobilityType;
   private Boolean isHoldable;
   private boolean loopPrevention = true;
   private OptionalInt followupFrame = OptionalInt.empty();
   private boolean lingeringSounds;
   protected boolean ranged;
   protected boolean barrage;
   protected boolean multiHit;
   protected boolean charge;
   protected boolean counter;
   protected boolean dash;
   protected boolean grab;
   protected boolean copyOnUse;
   protected boolean mayHitUser;
   protected boolean manualCooldown;
   private boolean copiedExtras;
   private int chargeTime = 0;
   private final Map<A, List<BoundSoundPlayer.SoundHandle>> activeSounds = new WeakHashMap<>();

   protected AbstractMove(int cooldown, int windup, int duration, float moveDistance) {
      this.cooldown = cooldown;
      this.windup = windup;
      this.duration = duration;
      this.moveDistance = moveDistance;
   }

   public T withCooldown(int cooldown) {
      this.cooldown = cooldown;
      return this.getThis();
   }

   public T withWindup(int windup) {
      this.windup = windup;
      return this.getThis();
   }

   public T withAnim(Enum<?> state) {
      this.animation = state;
      return this.getThis();
   }

   public T withDuration(int duration) {
      this.duration = duration;
      return this.getThis();
   }

   public T withMoveDistance(float moveDistance) {
      this.moveDistance = moveDistance;
      return this.getThis();
   }

   public T withInfo(@NonNull Component name, @NonNull Component description) {
      if (name == null) {
         throw new NullPointerException("name is marked non-null but is null");
      } else if (description == null) {
         throw new NullPointerException("description is marked non-null but is null");
      } else {
         this.name = name;
         this.description = description;
         return this.getThis();
      }
   }

   public T withCrouchingVariant(AbstractMove<?, ? super A> crouchingVariant) {
      if (this.isCrouchingVariant) {
         throw new IllegalStateException("Can't assign a crouching variant to a crouching variant.");
      } else if (crouchingVariant.getCrouchingVariant() != null) {
         throw new IllegalArgumentException("Given move has a crouching variant. Crouching variants cannot have crouching variants.");
      } else {
         this.crouchingVariant = crouchingVariant.copy();
         this.crouchingVariant.isCrouchingVariant = true;
         return this.getThis();
      }
   }

   public T withAerialVariant(AbstractMove<?, ? super A> aerialVariant) {
      if (this.isAerialVariant) {
         throw new IllegalStateException("Can't assign an aerial variant to an aerial variant.");
      } else {
         this.aerialVariant = aerialVariant.copy();
         this.aerialVariant.isAerialVariant = true;
         return this.getThis();
      }
   }

   public T noLoopPrevention() {
      this.loopPrevention = false;
      return this.getThis();
   }

   public T markRanged() {
      this.ranged = true;
      return this.getThis();
   }

   public T allowHitUser() {
      this.mayHitUser = true;
      return this.getThis();
   }

   public T withFollowup(AbstractMove<?, ? super A> followup) {
      this.followup = followup.copy();
      this.followup.isFollowup = true;
      return this.getThis();
   }

   public T withArmor(int armor) {
      this.armor = armor;
      return this.getThis();
   }

   public T withHyperArmor() {
      return this.withArmor(2147483647);
   }

   public T withMobilityType(MobilityType mobilityType) {
      this.mobilityType = mobilityType;
      return this.getThis();
   }

   public T withHoldable() {
      return this.withHoldable(true);
   }

   public T withCondition(MoveCondition<?, ? super A> condition) {
      this.conditions.add(condition);
      return this.getThis();
   }

   public T withConditions(Collection<MoveCondition<?, ? super A>> conditions) {
      this.conditions.addAll(conditions);
      return this.getThis();
   }

   @Internal
   @SuppressWarnings("unchecked")
   public T withConditionsRaw(Collection<MoveCondition<?, ?>> conditions) {
      this.conditions.addAll((Collection<? extends MoveCondition<?, ? super A>>)(Collection<?>)conditions);
      return this.getThis();
   }

   public T withAction(MoveAction<?, ? super A> action) {
      this.actions.add(action);
      return this.getThis();
   }

   public T withAction(MoveAction<?, ? super A> action, RunMoment runMoment) {
      action.setRunMoment(runMoment);
      this.actions.add(action);
      return this.getThis();
   }

   public T withActions(Collection<MoveAction<?, ? super A>> actions) {
      this.actions.addAll(actions);
      return this.getThis();
   }

   public T withActions(Collection<MoveAction<?, ? super A>> actions, RunMoment runMoment) {
      this.actions.addAll(actions.stream().peek(a -> a.setRunMoment(runMoment)).toList());
      return this.getThis();
   }

   @Internal
   @SuppressWarnings("unchecked")
   public T withActionsRaw(Collection<MoveAction<?, ?>> actions) {
      this.actions.addAll((Collection<? extends MoveAction<?, ? super A>>)(Collection<?>)actions);
      return this.getThis();
   }

   public T withInitAction(MoveAction<?, ? super A> action) {
      return this.withAction(action, RunMoment.AT_INIT);
   }

   public T withInitActions(Collection<MoveAction<?, ? super A>> actions) {
      return this.withActions(actions, RunMoment.AT_INIT);
   }

   @Internal
   @SuppressWarnings("unchecked")
   public T withInitActionsRaw(Collection<MoveAction<?, ?>> actions) {
      return this.withInitActions((Collection<MoveAction<?, ? super A>>)(Collection<?>)actions);
   }

   public T withSound(RegistrySupplier<SoundEvent> sound) {
      return this.withInitAction(PlaySoundAction.playSound(sound));
   }

   public T withSound(SoundEvent sound) {
      return this.withInitAction(PlaySoundAction.playSound(sound));
   }

   public T withImpactSound(RegistrySupplier<SoundEvent> sound) {
      return this.withAction(PlaySoundAction.playImpactSound(sound));
   }

   public T withImpactSound(SoundEvent sound) {
      return this.withAction(PlaySoundAction.playImpactSound(sound));
   }

   public T withHoldable(Boolean holdable) {
      this.isHoldable = holdable;
      return this.getThis();
   }

   public T withFinisher(int tick, AbstractMove<?, ? super A> move) {
      this.finisher = IntObjectPair.of(tick, move);
      return this.getThis();
   }

   public T modifyFinisherTime(int tick) {
      if (this.finisher == null) {
         throw new IllegalStateException("modifyFinisherTime(" + tick + ") called without a pre-set finisher!");
      } else {
         this.finisher = IntObjectPair.of(tick, (AbstractMove)this.finisher.right());
         return this.getThis();
      }
   }

   public T withFollowupFrame(int frame) {
      return this.withFollowupFrame(OptionalInt.of(frame));
   }

   public T withFollowupFrame(OptionalInt frame) {
      this.followupFrame = frame;
      return this.getThis();
   }

   public T withLingeringSounds() {
      return this.withLingeringSounds(true);
   }

   public T withLingeringSounds(boolean lingeringSounds) {
      this.lingeringSounds = lingeringSounds;
      return this.getThis();
   }

   public boolean isCrouchingVariant() {
      return this.isCrouchingVariant;
   }

   public T markCrouchingVariant() {
      this.isCrouchingVariant = true;
      return this.getThis();
   }

   public boolean isAerialVariant() {
      return this.isAerialVariant;
   }

   public T markAerialVariant() {
      this.isAerialVariant = true;
      return this.getThis();
   }

   public boolean isFollowup() {
      return this.isFollowup;
   }

   public T markFollowup() {
      this.isFollowup = true;
      return this.getThis();
   }

   public Class<? extends A> getAttackerClass() {
      if (this.attackerClass == null) {
         Class<?> resolvedClass = JUtils.resolveAttackerClass(AbstractMove.class, this);
         this.attackerClass = (Class<? extends A>)MoreObjects.firstNonNull(resolvedClass, IAttacker.class);
      }

      return this.attackerClass;
   }

   @Internal
   public final void onRegister(MoveClass moveClass) {
      this.moveClass = moveClass;
      if (this.crouchingVariant != null) {
         this.crouchingVariant.onRegister(moveClass);
      }

      if (this.aerialVariant != null) {
         this.aerialVariant.onRegister(moveClass);
      }

      if (this.followup != null) {
         this.followup.onRegister(moveClass);
      }

      if (this.finisher != null) {
         ((AbstractMove)this.finisher.right()).onRegister(moveClass);
      }

      if (Platform.isDevelopmentEnvironment()) {
         this.testCopy();

         assert this.getThis() == this;

         if (this.getMoveType() == null) {
            throw new IllegalStateException("MoveType not set for " + this);
         }
      }
   }

   public BaseMoveExtras getExtras() {
      return BaseMoveExtras.fromMove(this.getThis());
   }

   @NonNull
   public abstract MoveType<T> getMoveType();

   public final boolean canBeInitiated(A attacker) {
      return (this.isFollowup() || attacker.canAttack()) && this.conditionsMet(attacker);
   }

   public boolean conditionsMet(A attacker) {
      return this.conditions.stream().allMatch(condition -> condition.test(attacker));
   }

   public void onInitiate(A attacker) {
      this.activeSounds.remove(attacker);
      LivingEntity user = attacker.getUser();
      Set<LivingEntity> targets = Set.of();

      for (MoveAction<?, ? super A> action : this.actions) {
         if (action.getRunMoment() == RunMoment.AT_INIT) {
            action.perform(attacker, user, targets);
         }
      }
   }

   public void onCancel(A attacker) {
   }

   public void submitBoundSound(A attacker, BoundSoundPlayer.SoundHandle handle) {
      this.activeSounds.computeIfAbsent(attacker, a -> new ArrayList<>()).add(handle);
   }

   public void onDeactivate(A attacker) {
      List<BoundSoundPlayer.SoundHandle> sounds = this.activeSounds.remove(attacker);
      if (sounds != null && !sounds.isEmpty() && this.shouldCancelSounds(attacker)) {
         BoundSoundPlayer.stopAll(sounds);
      }
   }

   public final void verifyCompatibility(@NonNull ResourceLocation moveId, ResourceLocation attackerId, Class<? extends A> attackerClass) {
      if (moveId == null) {
         throw new NullPointerException("moveId is marked non-null but is null");
      } else {
         this.verifyCompatibility(moveId, attackerId, attackerClass, null);
      }
   }

   protected void verifyCompatibility(@NonNull ResourceLocation moveId, ResourceLocation attackerId, Class<? extends A> attackerClass, String variant) {
      if (moveId == null) {
         throw new NullPointerException("moveId is marked non-null but is null");
      } else {
         String variantText = variant == null ? "" : " + " + variant;
         String moveText = moveId + variantText;
         if (this.getAttackerClass() != null && !this.getAttackerClass().isAssignableFrom(attackerClass)) {
            throw new IllegalStateException("Move " + moveText + " is incompatible with attacker " + attackerId + ".");
         } else {
            for (MoveAction<?, ? super A> action : this.getActions()) {
               if (action.getAttackerClass() != null && !action.getAttackerClass().isAssignableFrom(attackerClass)) {
                  ResourceLocation actionTypeId = JRegistries.MOVE_ACTION_TYPE_REGISTRY.getId(action.getType());
                  throw new IllegalStateException(
                     "Move " + moveText + " has an action that's incompatible with attacker " + attackerId + ": " + actionTypeId + "."
                  );
               }
            }

            for (MoveCondition<?, ? super A> condition : this.getConditions()) {
               if (condition.getAttackerClass() != null && !condition.getAttackerClass().isAssignableFrom(attackerClass)) {
                  ResourceLocation conditionTypeId = JRegistries.MOVE_CONDITION_TYPE_REGISTRY.getId(condition.getType());
                  throw new IllegalStateException(
                     "Move " + moveText + " has a condition that's incompatible with attacker " + attackerId + ": " + conditionTypeId + "."
                  );
               }
            }

            String variantPrefix = variant == null ? "" : variant + " + ";
            AbstractMove<?, ? super A> followup = this.getFollowup();
            if (followup != null) {
               followup.verifyCompatibility(moveId, attackerId, attackerClass, variantPrefix + "followup");
            }

            AbstractMove<?, ? super A> aerial = this.getAerialVariant();
            if (aerial != null) {
               aerial.verifyCompatibility(moveId, attackerId, attackerClass, variantPrefix + "aerial");
            }

            AbstractMove<?, ? super A> crouching = this.getCrouchingVariant();
            if (crouching != null) {
               crouching.verifyCompatibility(moveId, attackerId, attackerClass, variantPrefix + "crouching");
            }

            AbstractMove<?, ? super A> finisher = this.getFinisher() == null ? null : (AbstractMove)this.getFinisher().right();
            if (finisher != null) {
               finisher.verifyCompatibility(moveId, attackerId, attackerClass, variantPrefix + "finisher");
            }
         }
      }
   }

   protected boolean shouldCancelSounds(A attacker) {
      return attacker.getMoveStun() != 0
         && !this.isLingeringSounds()
         && (this.finisher == null || attacker.getCurrentMove() != this.finisher.right())
         && (this.followup == null || attacker.getCurrentMove() != this.followup);
   }

   public boolean canFinish(A attacker) {
      return true;
   }

   public boolean canBeQueued(A attacker) {
      return true;
   }

   public void activeTick(A attacker, int moveStun) {
      Set<LivingEntity> targets = Set.of();

      for (MoveAction<?, ? super A> action : this.actions) {
         if (action.getRunMoment() == RunMoment.EVERY_TICK
            || action.getRunMoment() == RunMoment.AT_END && moveStun == 0
            || action.getRunMoment().shouldRun(this.getThis(), attacker, attacker.getUser(), this.getDuration() - moveStun, targets)) {
            action.perform(attacker, attacker.getUserOrThrow(), targets);
         }
      }

      if (this.finisher != null && this.canFinish(attacker) && this.finisher.leftInt() <= this.getDuration() - moveStun) {
         attacker.setCurrentMove((AbstractMove<?, ? super A>)this.finisher.right());
      }

      if (this.shouldPerform(attacker, moveStun)) {
         attacker.setPerformedThisTick(true);
         this.doPerform(attacker);
      }
   }

   public void tick(A attacker) {
   }

   public boolean shouldPerform(A attacker, int moveStun) {
      return moveStun == this.getWindupPoint() && attacker.hasUser();
   }

   public final void doPerform(A attacker) {
      LivingEntity user = attacker.getUserOrThrow();
      Set<LivingEntity> targets = this.perform(attacker, user);
      boolean hit = !targets.isEmpty();
      if (!hit) {
         this.playWhiffSound(attacker);
      }

      for (MoveAction<?, ? super A> action : this.actions) {
         if (action.getRunMoment() == RunMoment.ON_STRIKE || hit && action.getRunMoment() == RunMoment.ON_HIT) {
            action.perform(attacker, attacker.getUserOrThrow(), targets);
         }
      }

      attacker.onPerform(this, targets);
   }

   protected boolean shouldPlayWhiffSound(A attacker) {
      return false;
   }

   private void playWhiffSound(A attacker) {
      if (this.shouldPlayWhiffSound(attacker) && !attacker.getEntityWorld().isClientSide && attacker.getCurrentMove() == this) {
         RandomSource random = attacker.getBaseEntity().getRandom();
         float volume = 0.6F + random.nextFloat() * 0.35F;
         float pitch = 0.85F + random.nextFloat() * 0.3F;
         attacker.playAttackerSound((SoundEvent)JSoundRegistry.WHIFF.get(), volume, pitch, false, true);
      }
   }

   @NonNull
   public abstract Set<LivingEntity> perform(A var1, LivingEntity var2);

   public int getBlow(A attacker) {
      return 0;
   }

   public int getWindupPoint() {
      return this.duration - this.windup;
   }

   public boolean hasWindupPassed(IAttacker<?, ?> attacker) {
      return attacker.getMoveStun() <= this.getWindupPoint();
   }

   public boolean hasWindupPassed(IAttacker<?, ?> attacker, int moveStun) {
      return moveStun <= this.getWindupPoint();
   }

   public static Vec3 getRotVec(IAttacker<?, ?> attacker) {
      Vec3 rotVec = attacker.getBaseEntity().getLookAngle();
      if (GravityChangerAPI.getGravityDirection(attacker.getUserOrThrow()) == Direction.UP) {
         rotVec = new Vec3(rotVec.x, -rotVec.y, rotVec.z);
      }

      return rotVec;
   }

   protected Vec3 getOffsetHeightPos(A attacker) {
      Vec3 upVec = GravityChangerAPI.getEyeOffset(attacker.getUserOrThrow());
      Vec3 heightOffset = upVec.scale(0.5);
      return attacker.getBaseEntity().position().add(heightOffset);
   }

   public static boolean mayBreak(LivingEntity user, @Nullable BlockPos pos) {
      return mayBreak(user, pos, null);
   }

   public static boolean mayBreak(LivingEntity user, @Nullable BlockPos pos, @Nullable Predicate<BlockState> pred) {
      return mayBreak(user.level(), user, pos, pred);
   }

   public static boolean mayBreak(@NonNull Level level, @Nullable LivingEntity user, @Nullable BlockPos pos, @Nullable Predicate<BlockState> pred) {
      if (level == null) {
         throw new NullPointerException("level is marked non-null but is null");
      } else {
         if (user != null) {
            if (user.getType().is(JTagRegistry.CANT_BREAK_BLOCKS)) {
               return false;
            }

            if (user.getType() == JEntityTypeRegistry.BRAWLER_SPEC_USER.get()
               && user instanceof Mob brawler
               && brawler.getTarget() != null
               && brawler.getTarget().getType() == JEntityTypeRegistry.TRAINING_DUMMY.get()) {
               return false;
            }
         }

         Predicate<BlockState> isDestructable = state -> {
            if (state.isAir()) {
               return true;
            } else {
               Block block = state.getBlock();
               float destroyTime = block.defaultDestroyTime();
               return destroyTime > 0.0F;
            }
         };
         boolean standGriefing = level.getGameRules().getBoolean(JCraft.STAND_GRIEFING);
         pred = pred == null ? isDestructable : pred.and(isDestructable);
         return standGriefing && JUtils.mayAlter(level, user, pos, pred);
      }
   }

   public void onUserMoveInput(A attacker, MoveInputType type, boolean pressed, boolean moveInitiated) {
   }

   public MoveSelectionResult specificMoveSelectionCriterion(
      A attacker,
      LivingEntity mob,
      LivingEntity target,
      int stunTicks,
      int enemyMoveStun,
      double distance,
      StandEntity<?, ?> enemyStand,
      AbstractMove<?, ?> enemyAttack
   ) {
      return MoveSelectionResult.PASS;
   }

   public boolean onInitMove(A attacker, MoveClass moveClass) {
      return false;
   }

   public boolean preventsMoves() {
      return true;
   }

   @NonNull
   protected abstract T getThis();

   public boolean prototypeMatches(AbstractMove<?, ?> other) {
      if (this instanceof AbstractSimpleAttack<?, ?> aa) {
         if (!(other instanceof AbstractSimpleAttack<?, ?> ab)) {
            return false;
         }

         int aid = aa.getIpsId();
         int bid = ab.getIpsId();
         if (aid != 0 && bid != 0) {
            return aid == bid;
         }

         if (aa.getStun() != ab.getStun()) {
            return false;
         }

         if (aa.getOffset() != ab.getOffset()) {
            return false;
         }

         if (aa.getKnockback() != ab.getKnockback()) {
            return false;
         }
      }

      if (this.getClass() != other.getClass()) {
         return false;
      } else if (this.getMoveClass() != other.getMoveClass()) {
         return false;
      } else if (this.isAerialVariant() != other.isAerialVariant()) {
         return false;
      } else if (this.isCrouchingVariant() != other.isCrouchingVariant()) {
         return false;
      } else if (this.getCooldown() != other.getCooldown()) {
         return false;
      } else {
         return this.getDuration() != other.getDuration() ? false : this.getWindup() == other.getWindup();
      }
   }

   @NonNull
   protected T copyExtras(@NonNull T base) {
      if (base == null) {
         throw new NullPointerException("base is marked non-null but is null");
      } else {
         AbstractMove<T, A> target = base;
         target.originalMove = this.originalMove;
         target.attackerClass = this.attackerClass;
         target.moveClass = this.moveClass;
         target.name = this.name;
         target.description = this.description;
         target.followup = this.followup == null ? null : this.followup.copy();
         target.crouchingVariant = this.crouchingVariant == null ? null : this.crouchingVariant.copy();
         target.aerialVariant = this.aerialVariant == null ? null : this.aerialVariant.copy();
         target.conditions.addAll(this.conditions);
         target.actions.addAll(this.actions);
         target.followupFrame = this.followupFrame;
         target.ranged = this.ranged;
         target.isCrouchingVariant = this.isCrouchingVariant;
         target.isAerialVariant = this.isAerialVariant;
         target.isFollowup = this.isFollowup;
         target.armor = this.armor;
         target.isHoldable = this.isHoldable;
         target.copyOnUse = this.copyOnUse;
         target.finisher = this.finisher == null
            ? null
            : IntObjectPair.of(this.finisher.leftInt(), (AbstractMove<?, ? super A>)((AbstractMove<?, ?>)this.finisher.right()).copy());
         target.mobilityType = this.mobilityType;
         target.animation = this.animation;
         target.mayHitUser = this.mayHitUser;
         target.loopPrevention = this.loopPrevention;
         this.copiedExtras = true;
         return base;
      }
   }

   @NonNull
   public abstract T copy();

   private void testCopy() {
      this.copiedExtras = false;
      T copy = this.copy();
      if (copy == null) {
         throw new NullPointerException(this.getClass().getSimpleName() + "#copy() returned null");
      } else if (!this.copiedExtras) {
         throw new IllegalStateException(this.getClass().getSimpleName() + "#copy() does not call #copyExtras(AbstractMove).");
      } else {
         if (this.crouchingVariant != null) {
            this.crouchingVariant.testCopy();
         }

         if (this.aerialVariant != null) {
            this.aerialVariant.testCopy();
         }

         if (this.followup != null) {
            this.followup.testCopy();
         }

         if (this.finisher != null) {
            ((AbstractMove)this.finisher.right()).testCopy();
         }
      }
   }

   public List<MoveCondition<?, ? super A>> getConditions() {
      return this.conditions;
   }

   public List<MoveAction<?, ? super A>> getActions() {
      return this.actions;
   }

   public T getOriginalMove() {
      return this.originalMove;
   }

   public MoveClass getMoveClass() {
      return this.moveClass;
   }

   public int getCooldown() {
      return this.cooldown;
   }

   public int getWindup() {
      return this.windup;
   }

   public int getDuration() {
      return this.duration;
   }

   public float getMoveDistance() {
      return this.moveDistance;
   }

   public Enum<?> getAnimation() {
      return this.animation;
   }

   @NonNull
   public Component getName() {
      return this.name;
   }

   @NonNull
   public Component getDescription() {
      return this.description;
   }

   @Nullable
   public AbstractMove<?, ? super A> getCrouchingVariant() {
      return this.crouchingVariant;
   }

   @Nullable
   public AbstractMove<?, ? super A> getAerialVariant() {
      return this.aerialVariant;
   }

   @Nullable
   public AbstractMove<?, ? super A> getFollowup() {
      return this.followup;
   }

   public int getArmor() {
      return this.armor;
   }

   public IntObjectPair<AbstractMove<?, ? super A>> getFinisher() {
      return this.finisher;
   }

   public MobilityType getMobilityType() {
      return this.mobilityType;
   }

   public Boolean getIsHoldable() {
      return this.isHoldable;
   }

   public boolean isLoopPrevention() {
      return this.loopPrevention;
   }

   public OptionalInt getFollowupFrame() {
      return this.followupFrame;
   }

   public boolean isLingeringSounds() {
      return this.lingeringSounds;
   }

   public boolean isRanged() {
      return this.ranged;
   }

   public boolean isBarrage() {
      return this.barrage;
   }

   public boolean isMultiHit() {
      return this.multiHit;
   }

   public boolean isCharge() {
      return this.charge;
   }

   public boolean isCounter() {
      return this.counter;
   }

   public boolean isDash() {
      return this.dash;
   }

   public boolean isGrab() {
      return this.grab;
   }

   public boolean isCopyOnUse() {
      return this.copyOnUse;
   }

   public boolean isMayHitUser() {
      return this.mayHitUser;
   }

   public boolean isManualCooldown() {
      return this.manualCooldown;
   }

   public boolean isCopiedExtras() {
      return this.copiedExtras;
   }

   public Map<A, List<BoundSoundPlayer.SoundHandle>> getActiveSounds() {
      return this.activeSounds;
   }

   public int getChargeTime() {
      return this.chargeTime;
   }

   public void setChargeTime(int chargeTime) {
      this.chargeTime = chargeTime;
   }

   protected abstract static class Type<M extends AbstractMove<? extends M, ?>> implements MoveType<M> {
      private final AtomicReference<Object> codec = new AtomicReference<>();

      protected RecordCodecBuilder<M, BaseMoveExtras> extras() {
         return BaseMoveExtras.CODEC.get().fieldOf("extras").forGetter(AbstractMove::getExtras);
      }

      protected RecordCodecBuilder<M, Integer> cooldown() {
         return Codec.INT.fieldOf("cooldown").forGetter(AbstractMove::getCooldown);
      }

      protected RecordCodecBuilder<M, Integer> windup() {
         return Codec.INT.fieldOf("windup").forGetter(AbstractMove::getWindup);
      }

      protected RecordCodecBuilder<M, Integer> duration() {
         return Codec.INT.fieldOf("duration").forGetter(AbstractMove::getDuration);
      }

      protected RecordCodecBuilder<M, Float> moveDistance() {
         return Codec.FLOAT.fieldOf("move_distance").forGetter(AbstractMove::getMoveDistance);
      }

      @NonNull
      protected abstract App<Mu<M>, M> buildCodec(Instance<M> var1);

      protected Function<BaseMoveExtras, M> applyExtras(Supplier<M> function) {
         return extras -> extras.apply(function.get());
      }

      protected <T1> BiFunction<BaseMoveExtras, T1, M> applyExtras(Function<T1, M> function) {
         return (extras, t1) -> extras.apply(function.apply(t1));
      }

      protected <T1, T2> Function3<BaseMoveExtras, T1, T2, M> applyExtras(BiFunction<T1, T2, M> function) {
         return (extras, t1, t2) -> extras.apply(function.apply((T1)t1, (T2)t2));
      }

      protected <T1, T2, T3> Function4<BaseMoveExtras, T1, T2, T3, M> applyExtras(Function3<T1, T2, T3, M> function) {
         return (extras, t1, t2, t3) -> extras.apply(function.apply(t1, t2, t3));
      }

      protected <T1, T2, T3, T4> Function5<BaseMoveExtras, T1, T2, T3, T4, M> applyExtras(Function4<T1, T2, T3, T4, M> function) {
         return (extras, t1, t2, t3, t4) -> extras.apply(function.apply(t1, t2, t3, t4));
      }

      protected <T1, T2, T3, T4, T5> Function6<BaseMoveExtras, T1, T2, T3, T4, T5, M> applyExtras(Function5<T1, T2, T3, T4, T5, M> function) {
         return (extras, t1, t2, t3, t4, t5) -> extras.apply(function.apply(t1, t2, t3, t4, t5));
      }

      protected <T1, T2, T3, T4, T5, T6> Function7<BaseMoveExtras, T1, T2, T3, T4, T5, T6, M> applyExtras(Function6<T1, T2, T3, T4, T5, T6, M> function) {
         return (extras, t1, t2, t3, t4, t5, t6) -> extras.apply(function.apply(t1, t2, t3, t4, t5, t6));
      }

      protected <T1, T2, T3, T4, T5, T6, T7> Function8<BaseMoveExtras, T1, T2, T3, T4, T5, T6, T7, M> applyExtras(
         Function7<T1, T2, T3, T4, T5, T6, T7, M> function
      ) {
         return (extras, t1, t2, t3, t4, t5, t6, t7) -> extras.apply(function.apply(t1, t2, t3, t4, t5, t6, t7));
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8> Function9<BaseMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, M> applyExtras(
         Function8<T1, T2, T3, T4, T5, T6, T7, T8, M> function
      ) {
         return (extras, t1, t2, t3, t4, t5, t6, t7, t8) -> extras.apply(function.apply(t1, t2, t3, t4, t5, t6, t7, t8));
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9> Function10<BaseMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, M> applyExtras(
         Function9<T1, T2, T3, T4, T5, T6, T7, T8, T9, M> function
      ) {
         return (extras, t1, t2, t3, t4, t5, t6, t7, t8, t9) -> extras.apply(function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9));
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> Function11<BaseMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, M> applyExtras(
         Function10<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, M> function
      ) {
         return (extras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10) -> extras.apply(function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10));
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> Function12<BaseMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, M> applyExtras(
         Function11<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, M> function
      ) {
         return (extras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11) -> extras.apply(
               function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11)
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> Function13<BaseMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, M> applyExtras(
         Function12<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, M> function
      ) {
         return (extras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12) -> extras.apply(
               function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12)
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13> Function14<BaseMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, M> applyExtras(
         Function13<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, M> function
      ) {
         return (extras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13) -> extras.apply(
               function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13)
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14> Function15<BaseMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, M> applyExtras(
         Function14<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, M> function
      ) {
         return (extras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14) -> extras.apply(
               function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14)
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15> Function16<BaseMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, M> applyExtras(
         Function15<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, M> function
      ) {
         return (extras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15) -> extras.apply(
               function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15)
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16> ExtraProducts.P17.Function17<BaseMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, M> applyExtras(
         Function16<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, M> function
      ) {
         return (extras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16) -> extras.apply(
               (M)function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16)
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17> ExtraProducts.P18.Function18<BaseMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, M> applyExtras(
         ExtraProducts.P17.Function17<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, M> function
      ) {
         return (extras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16, t17) -> extras.apply(
               function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16, t17)
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18> ExtraProducts.P19.Function19<BaseMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, M> applyExtras(
         ExtraProducts.P18.Function18<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, M> function
      ) {
         return (extras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16, t17, t18) -> extras.apply(
               function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16, t17, t18)
            );
      }

      protected <T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, T19> ExtraProducts.P20.Function20<BaseMoveExtras, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, T19, M> applyExtras(
         ExtraProducts.P19.Function19<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, T13, T14, T15, T16, T17, T18, T19, M> function
      ) {
         return (extras, t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16, t17, t18, t19) -> extras.apply(
               function.apply(t1, t2, t3, t4, t5, t6, t7, t8, t9, t10, t11, t12, t13, t14, t15, t16, t17, t18, t19)
            );
      }

      protected P5<Mu<M>, BaseMoveExtras, Integer, Integer, Integer, Float> baseDefault(Instance<M> instance) {
         return instance.group(this.extras(), this.cooldown(), this.windup(), this.duration(), this.moveDistance());
      }

      protected App<Mu<M>, M> baseDefault(Instance<M> instance, Function4<Integer, Integer, Integer, Float, M> function) {
         return this.baseDefault(instance).apply(instance, this.applyExtras(function));
      }

      @Override
      public Codec<M> getCodec() {
         Object $value = this.codec.get();
         if ($value == null) {
            synchronized (this.codec) {
               $value = this.codec.get();
               if ($value == null) {
                  Codec<M> actualValue = RecordCodecBuilder.create(this::buildCodec);
                  $value = actualValue == null ? this.codec : actualValue;
                  this.codec.set($value);
               }
            }
         }

         return (Codec<M>)($value == this.codec ? null : $value);
      }
   }
}
