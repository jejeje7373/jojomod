package net.arna.jcraft.api.spec;

import com.google.common.base.MoreObjects;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.IntObjectPair;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.NoSuchElementException;
import java.util.Objects;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.MoveUsage;
import net.arna.jcraft.api.attack.IAttacker;
import net.arna.jcraft.api.attack.MoveMap;
import net.arna.jcraft.api.attack.MoveSet;
import net.arna.jcraft.api.attack.MoveSetManager;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.attack.moves.AbstractMultiHitAttack;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.ai.AttackerBrainInfo;
import net.arna.jcraft.common.ai.CombatEntityContext;
import net.arna.jcraft.common.ai.CombatInstantContext;
import net.arna.jcraft.common.attack.core.MoveMapImpl;
import net.arna.jcraft.common.entity.damage.JDamageSources;
import net.arna.jcraft.common.network.s2c.PlayerAnimPacket;
import net.arna.jcraft.common.network.s2c.ServerChannelFeedbackPacket;
import net.arna.jcraft.common.tickable.MoveTickQueue;
import net.arna.jcraft.common.util.CooldownType;
import net.arna.jcraft.common.util.DashData;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.common.util.SpecAnimationState;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.control.JumpControl;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public abstract class JSpec<A extends JSpec<A, S>, S extends Enum<S> & SpecAnimationState<A>> implements IAttacker<A, S>, MoveSet.ReloadListener<A, S> {
   private MoveSet<A, S> moveSet;
   private final MoveMap<A, S> moveMap = new MoveMapImpl<>();
   private final SpecType type;
   public final LivingEntity user;
   public final Player player;
   public int moveStun = 0;
   private boolean performedThisTick;
   private S state;
   private MoveUsage moveUsage;
   public AbstractMove<?, ? super A> curMove;
   public AbstractMove<?, ? super A> prevMove;
   public MoveInputType queuedMove;
   public int armorPoints = 0;
   private boolean holding = false;
   private MoveInputType holdingType = null;

   protected JSpec(SpecType type, LivingEntity livingEntity) {
      this.type = type;
      this.user = livingEntity;
      if (this.user instanceof Player playerEntity) {
         this.player = playerEntity;
      } else {
         this.player = null;
      }

      this.moveSet = MoveSetManager.get(type, "default");
      if (this.moveSet == null) {
         throw new NoSuchElementException("No 'default' move set found for spec " + type);
      } else {
         this.moveSet.registerListener(this);
      }
   }

   public SpecData getSpecData() {
      return this.type.getData();
   }

   @Override
   public LivingEntity getUser() {
      return this.user;
   }

   @Override
   public LivingEntity getBaseEntity() {
      return this.user;
   }

   @Override
   public DamageSource getDamageSource() {
      return JDamageSources.spec(this.user);
   }

   @Override
   public boolean hasUser() {
      return this.user != null;
   }

   @Override
   public LivingEntity getUserOrThrow() {
      return Objects.requireNonNull(this.user, "Player must not be null");
   }

   @Override
   public AbstractMove<?, ? super A> getCurrentMove() {
      return this.curMove;
   }

   @Override
   public void setCurrentMove(@Nullable AbstractMove<?, ? super A> move) {
      this.prevMove = this.curMove;
      this.curMove = move;
      if (this.prevMove != null) {
         this.prevMove.onDeactivate(this.getThis());
      }

      if (this.curMove != null) {
         this.moveUsage = new MoveUsage(this.user.tickCount, move);
      }
   }

   @Override
   public void queueMove(MoveInputType type) {
      if (this.user != null) {
         this.queuedMove = type;
      }
   }

   @Override
   public void setState(S state) {
      this.state = state;
      this.setAnimation(state.getKey(this.getThis()), this.moveStun, 1.0F);
   }

   @Override
   public void onMoveSetReload(MoveSet<A, S> moveSet) {
      if (this.moveSet.getName().equals(moveSet.getName())) {
         this.switchMoveSet(moveSet);
      }
   }

   public void switchMoveSet(String name) {
      MoveSet<A, S> moveSet = MoveSetManager.get(this.getType(), name);
      if (moveSet == null) {
         JCraft.LOGGER.error("Move set '{}' not found for {}", name, this.getType());
      } else {
         this.switchMoveSet(moveSet);
      }
   }

   private void switchMoveSet(MoveSet<A, S> moveSet) {
      this.moveSet = moveSet;
      moveSet.registerListener(this);
      this.moveMap.copyFrom(moveSet.getMoveMap());
   }

   @Override
   public boolean initMove(MoveClass moveClass) {
      if (this.getCurrentMove() != null) {
         if (this.getCurrentMove().onInitMove(this.getThis(), moveClass)) {
            return true;
         }

         if (this.getCurrentMove().getFollowup() != null
            && this.getCurrentMove().getFollowupFrame().isPresent()
            && this.getCurrentMove().getMoveClass() == moveClass
            && this.getMoveStun() <= this.getCurrentMove().getFollowupFrame().getAsInt()) {
            this.moveMap.initiateFollowup(this.getThis(), this.getCurrentMove(), false, 0);
         }
      }

      return this.handleMove(moveClass);
   }

   @Override
   public boolean canHoldMove(@Nullable MoveInputType type) {
      if (type != null && type.getMoveClass() != null) {
         boolean crouching = this.hasUser() && this.isSelectingCrouch();
         boolean aerial = this.hasUser() && this.isSelectingAerial();
         MoveMap.Entry<A, S> entry = this.getMoveEntry(type.getMoveClass(), crouching, aerial);
         return entry == null ? type.isHoldable() : (Boolean)MoreObjects.firstNonNull(entry.getMove().getIsHoldable(), type.isHoldable());
      } else {
         return false;
      }
   }

   public final void onUserMoveInput(MoveInputType type, boolean pressed, boolean moveInitiated) {
      this.onUserMoveInput(this.curMove, type, pressed, moveInitiated);
   }

   @Override
   public boolean canAttack() {
      return this.moveStun <= 0
         && !JUtils.isAffectedByTimeStop(this.user)
         && !this.user.hasEffect((MobEffect)JStatusRegistry.DAZED.get())
         && !this.user.hasEffect((MobEffect)JStatusRegistry.SPECLESS.get());
   }

   public boolean handleMove(MoveClass moveClass) {
      return this.handleMove(moveClass, 1.0F);
   }

   public MoveMap.Entry<A, S> getMoveEntry(MoveClass moveClass, boolean crouching, boolean aerial) {
      return this.moveMap.getFirstValidEntry(moveClass, this.getThis(), crouching, aerial);
   }

   protected AbstractMove<?, ? super A> overrideMoveSelection(AbstractMove<?, ? super A> original, boolean crouching, boolean aerial) {
      return original;
   }

   public boolean handleMove(MoveClass moveClass, float animationSpeed) {
      boolean crouching = this.hasUser() && this.isSelectingCrouch();
      boolean aerial = this.hasUser() && this.isSelectingAerial();
      MoveMap.Entry<A, S> entry = this.getMoveEntry(moveClass, crouching, aerial);
      if (entry == null) {
         return false;
      } else {
         AbstractMove<?, ? super A> move = this.overrideMoveSelection(entry.getMove(), crouching, aerial);
         return this.handleMove(move.isCopyOnUse() ? move.copy() : move, entry.getCooldownType(), entry.getAnimState(), animationSpeed);
      }
   }

   public boolean handleMove(AbstractMove<?, ? super A> move, CooldownType cooldownType, S state) {
      return this.handleMove(move, cooldownType, state, 1.0F);
   }

   public boolean handleMove(AbstractMove<?, ? super A> move, CooldownType cooldownType, @Nullable S state, float animationSpeed) {
      if (!move.canBeInitiated(this.getThis())) {
         return false;
      } else {
         if (cooldownType != null && move.getCooldown() > 0) {
            CommonCooldownsComponent cooldowns = JComponentPlatformUtils.getCooldowns(this.user);
            int cd = cooldowns.getCooldown(cooldownType);
            if (cd > 0) {
               return false;
            }

            if (!move.isManualCooldown()) {
               cooldowns.setCooldown(cooldownType, move.getCooldown());
            }
         }

         move = animationSpeed == 1.0F
            ? move
            : move.copy().withDuration((int)((float)move.getDuration() / animationSpeed)).withWindup((int)((float)move.getWindup() / animationSpeed));
         move.onInitiate(this.getThis());
         if (move.getDuration() == 0) {
            move.perform(this.getThis(), this.getUserOrThrow());
            return true;
         } else {
            this.setCurrentMove(move);
            this.moveStun = move.getDuration();
            if (this.curMove instanceof AbstractMultiHitAttack<?, ?> multiHitAttack) {
               multiHitAttack.withHitMoments(IntSet.of(multiHitAttack.getHitMoments().intStream().map(i -> (int)((float)i / animationSpeed)).toArray()));
            }

            IntObjectPair<? extends AbstractMove<?, ? super A>> finisher = move.getFinisher();
            if (finisher != null) {
               int finisherSwapTick = (int)((float)finisher.leftInt() / animationSpeed);
               move.modifyFinisherTime(finisherSwapTick);
               int finisherWindupTime = ((AbstractMove)finisher.right()).getWindup() + 1;
               if (this.moveStun < finisherWindupTime) {
                  this.moveStun = finisherWindupTime;
               }
            }

            this.armorPoints = move.getArmor();
            Enum<? extends Enum<?>> overrideAnimation = (Enum<? extends Enum<?>>)move.getAnimation();
            if (overrideAnimation != null) {
               state = (S)overrideAnimation;
            }

            if (state != null) {
               this.setAnimation((this.state = state).getKey(this.getThis()), this.moveStun, animationSpeed);
            }

            return true;
         }
      }
   }

   public void setAnimation(String animationID, int duration, float animationSpeed) {
      if (this.player == null) {
         if (this.user instanceof JSpecHolder specHolder) {
            specHolder.setAnimation(animationID, animationSpeed);
         } else {
            JCraft.LOGGER.error("Tried to set animation for non-player entity with JSpec that does not implement JSpecHolder!");
         }
      } else {
         PlayerAnimPacket.sendSpec(
            this.player,
            JUtils.around((ServerLevel)this.user.level(), this.user.position(), (double)JUtils.PLAYER_ANIMATION_DIST),
            animationID,
            duration,
            animationSpeed
         );
      }
   }

   @Override
   public void cancelMove() {
      this.cancelMove(false);
   }

   public void cancelMove(boolean offensiveCancel) {
      if (this.curMove != null) {
         if (offensiveCancel && !this.performedThisTick && this.curMove.shouldPerform(this.getThis(), this.getMoveStun() - 1)) {
            this.setPerformedThisTick(true);
            this.curMove.perform(this.getThis(), this.getUserOrThrow());
         }

         if (this.curMove != null) {
            this.curMove.onCancel(this.getThis());
         }
      }

      this.curMove = null;
      this.queuedMove = null;
      this.armorPoints = 0;
      this.moveStun = 0;
      if (this.user != null) {
         FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
         buf.writeShort(13);
         buf.writeInt(this.user.getId());
         ServerChannelFeedbackPacket.send(JUtils.around((ServerLevel)this.user.level(), this.user.position(), (double)JUtils.PLAYER_ANIMATION_DIST), buf);
      }
   }

   public boolean shouldSneak() {
      return false;
   }

   public void processAttackClient() {
   }

   public void tickSpec() {
      if (!this.user.isSpectator()) {
         Level world = this.user.level();
         if (world.isClientSide()) {
            if (this.moveStun > 0) {
               this.moveStun--;
               this.processAttackClient();
            }
         } else {
            this.moveMap.tickMoves(this.getThis());
            if (this.moveStun <= 0) {
               this.armorPoints = 0;
               if (this.queuedMove != null) {
                  this.initMove(this.queuedMove.getMoveClass());
                  this.queuedMove = null;
               }

               if (this.curMove != this.prevMove && this.curMove != null) {
                  this.prevMove = this.curMove;
               }
            } else {
               AbstractMove<?, ? super A> move = this.curMove;
               this.moveStun--;
               if (move != null) {
                  MoveInputType curMoveInputType = MoveInputType.fromMoveClass(move.getMoveClass());
                  if (this.canHoldMove(curMoveInputType) && this.getHoldingType() != curMoveInputType) {
                     this.setHoldingType(curMoveInputType);
                  }

                  MoveTickQueue.queueTick(this.getThis(), move, this.getMoveStun());
               }
            }
         }
      }
   }

   @Override
   public boolean isRemote() {
      return false;
   }

   @Override
   public boolean isHolding() {
      return this.holding;
   }

   @Override
   public void setHolding(boolean holding) {
      this.holding = holding;
   }

   @Override
   public MoveInputType getHoldingType() {
      return this.holdingType;
   }

   @Override
   public void setHoldingType(MoveInputType holdingType) {
      this.holdingType = holdingType;
   }

   @Override
   public void setPerformedThisTick(boolean b) {
      this.performedThisTick = b;
   }

   @Override
   public boolean performedThisTick() {
      return this.performedThisTick;
   }

   public abstract A getThis();

   @Override
   public void executePlan(int aiLevel, AttackerBrainInfo info, CombatInstantContext combatCtx) {
      CombatEntityContext attackerCtx = combatCtx.getAttackerCtx();
      CombatEntityContext targetCtx = combatCtx.getTargetCtx();
      Mob mob = (Mob)attackerCtx.entity();
      PathfinderMob pathfinder = mob instanceof PathfinderMob pathfinderMob ? pathfinderMob : null;
      LivingEntity target = targetCtx.entity();
      LookControl lookControl = mob.getLookControl();
      JumpControl jumpControl = mob.getJumpControl();
      AttackerBrainInfo.State state = info.getState();
      RandomSource random = this.getBaseEntity().getRandom();
      switch (state) {
         case IDLE:
            break;
         case APPROACH:
            PathNavigation navigationx = mob.getNavigation();
            navigationx.moveTo(target, 1.0);
            lookControl.setLookAt(target);
            if (aiLevel >= 3 && random.nextFloat() > 0.2F) {
               DashData.tryDash(random.nextBoolean() ? -1 : 1, random.nextBoolean() ? -1 : 1, this.user);
               if (random.nextBoolean()) {
                  jumpControl.jump();
               }
            }
            break;
         case PRESSURE:
         case COMBOING:
            PathNavigation navigation = mob.getNavigation();
            Path path = navigation.createPath(target, 1);
            if (path != null) {
               navigation.moveTo(path, 1.0);
            }

            lookControl.setLookAt(target);
            if (!info.desiresNoAttack()) {
               this.doMoveSelection(
                  info,
                  mob,
                  target,
                  mob.getJumpControl(),
                  targetCtx.stand(),
                  targetCtx.standAttack() != null ? targetCtx.standAttack() : targetCtx.specAttack(),
                  combatCtx.getDistanceBetween(),
                  targetCtx.moveStun(),
                  targetCtx.stun() != null ? targetCtx.stun().getDuration() : 0
               );
               if (aiLevel >= 3 && random.nextFloat() > 0.1F) {
                  DashData.tryDash(1, random.nextBoolean() ? -1 : 1, this.user);
               }
            }
            break;
         case DISENGAGE:
         case KEEPAWAY:
         case DEFENSE:
            if (pathfinder != null) {
               if (info.getAwayPos() == null || pathfinder.distanceToSqr(info.getAwayPos()) < 3.0) {
                  info.setAwayPos(DefaultRandomPos.getPosAway(pathfinder, state == AttackerBrainInfo.State.DISENGAGE ? 16 : 8, 7, target.position()));
               }

               Vec3 away = info.getAwayPos();
               if (away != null) {
                  mob.getNavigation().moveTo(away.x, away.y, away.z, 1.0);
               }

               lookControl.setLookAt(target);
               if (!info.desiresNoAttack()) {
                  this.doMoveSelection(
                     info,
                     mob,
                     target,
                     mob.getJumpControl(),
                     targetCtx.stand(),
                     targetCtx.standAttack() != null ? targetCtx.standAttack() : targetCtx.specAttack(),
                     combatCtx.getDistanceBetween(),
                     targetCtx.moveStun(),
                     targetCtx.stun() != null ? targetCtx.stun().getDuration() : 0
                  );
                  if (aiLevel >= 3 && random.nextFloat() > 0.1F) {
                     DashData.tryDash(1, random.nextBoolean() ? -1 : 1, this.user);
                  }
               }
            }
            break;
         case COMBOED:
            this.decideComboBreak(aiLevel, combatCtx);
            break;
         default:
            throw new IllegalStateException("Unexpected value: " + info.getState());
      }
   }

   @Override
   public AbstractMove<?, ? super A> doMoveSelection(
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
      StandEntity<?, ?> stand = JUtils.getStand(mob);
      return stand != null && stand.allowMoveHandling()
         ? null
         : IAttacker.super.doMoveSelection(info, mob, target, mobJumpControl, enemyStand, enemyAttack, distance, enemyMoveStun, stunTicks);
   }

   public MoveSet<A, S> getMoveSet() {
      return this.moveSet;
   }

   @Override
   public MoveMap<A, S> getMoveMap() {
      return this.moveMap;
   }

   public SpecType getType() {
      return this.type;
   }

   public Player getPlayer() {
      return this.player;
   }

   @Override
   public int getMoveStun() {
      return this.moveStun;
   }

   public boolean isPerformedThisTick() {
      return this.performedThisTick;
   }

   @Override
   public S getState() {
      return this.state;
   }

   public AbstractMove<?, ? super A> getCurMove() {
      return this.curMove;
   }

   public AbstractMove<?, ? super A> getPrevMove() {
      return this.prevMove;
   }

   public MoveInputType getQueuedMove() {
      return this.queuedMove;
   }

   public int getArmorPoints() {
      return this.armorPoints;
   }

   @Override
   public void setMoveStun(int moveStun) {
      this.moveStun = moveStun;
   }

   @Override
   public MoveUsage getMoveUsage() {
      return this.moveUsage;
   }
}
