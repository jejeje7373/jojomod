package net.arna.jcraft.api.attack;

import dev.architectury.platform.Platform;
import java.util.List;
import java.util.Set;
import net.arna.jcraft.JCraft;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.MoveSelectionResult;
import net.arna.jcraft.api.MoveUsage;
import net.arna.jcraft.api.attack.enums.MobilityType;
import net.arna.jcraft.api.attack.enums.MoveClass;
import net.arna.jcraft.api.attack.enums.MoveInputType;
import net.arna.jcraft.api.attack.enums.StunType;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.attack.moves.AbstractSimpleAttack;
import net.arna.jcraft.api.component.living.CommonCooldownsComponent;
import net.arna.jcraft.api.misc.BoundSoundPlayer;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.common.ai.AttackerBrainInfo;
import net.arna.jcraft.common.ai.CombatEntityContext;
import net.arna.jcraft.common.ai.CombatInstantContext;
import net.arna.jcraft.common.attack.moves.shared.MainBarrageAttack;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.network.c2s.VariantInputPacket;
import net.arna.jcraft.common.util.IJCraftComboTracker;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.JumpControl;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public interface IAttacker<A extends IAttacker<? extends A, S>, S extends Enum<?>> {
   boolean hasUser();

   LivingEntity getUser();

   LivingEntity getUserOrThrow();

   int getMoveStun();

   void setMoveStun(int var1);

   default Level getEntityWorld() {
      return this.getBaseEntity().level();
   }

   LivingEntity getBaseEntity();

   DamageSource getDamageSource();

   MoveMap<A, S> getMoveMap();

   boolean initMove(MoveClass var1);

   boolean canHoldMove(@Nullable MoveInputType var1);

   default void onUserMoveInput(AbstractMove<?, ? super A> currentMove, MoveInputType type, boolean pressed, boolean moveInitiated) {
      if (moveInitiated && pressed && this.canHoldMove(type)) {
         this.setHoldingType(type);
      }

      if (this.getHoldingType() == type) {
         this.setHolding(pressed);
      }

      if (currentMove != null) {
         currentMove.onUserMoveInput(this.getThis(), type, pressed, moveInitiated);
      }
   }

   boolean isHolding();

   void setHolding(boolean var1);

   MoveInputType getHoldingType();

   void setHoldingType(MoveInputType var1);

   boolean canAttack();

   void cancelMove();

   void queueMove(MoveInputType var1);

   boolean isRemote();

   AbstractMove<?, ? super A> getCurrentMove();

   void setCurrentMove(AbstractMove<?, ? super A> var1);

   default void setMove(AbstractMove<?, ? super A> move, S state) {
      this.setCurrentMove(move);
      this.setState(state);
   }

   S getState();

   void setState(S var1);

   @Nullable
   default BoundSoundPlayer.EntitySoundHandle playAttackerSound(SoundEvent sound, float volume, float pitch, boolean bind, boolean linger) {
      LivingEntity e = this.getBaseEntity();
      if (e.isSilent()) {
         return null;
      } else if (bind) {
         BoundSoundPlayer.EntitySoundHandle handle = BoundSoundPlayer.playSoundFrom(e, sound, e.getSoundSource(), volume, pitch);
         if (!linger && this.getCurrentMove() != null) {
            this.getCurrentMove().submitBoundSound(this.getThis(), handle);
         }

         return handle;
      } else {
         e.level().playSound(null, e.getX(), e.getY(), e.getZ(), sound, e.getSoundSource(), volume, pitch);
         return null;
      }
   }

   default void onPerform(AbstractMove<?, ? super A> move, Set<LivingEntity> targets) {
   }

   void setPerformedThisTick(boolean var1);

   boolean performedThisTick();

   A getThis();

   MoveUsage getMoveUsage();

   void executePlan(int var1, AttackerBrainInfo var2, CombatInstantContext var3);

   default void plan(int aiLevel, AttackerBrainInfo info, CombatInstantContext combatCtx) {
      if (info.getTicksSinceStateChange() > (20 - aiLevel) / 4) {
         CombatEntityContext attackerCtx = combatCtx.getAttackerCtx();
         CombatEntityContext targetCtx = combatCtx.getTargetCtx();
         AttackerBrainInfo.State state = info.getState();
         if (state == AttackerBrainInfo.State.COMBOED) {
            if (attackerCtx.stun() != null && !attackerCtx.blocking()) {
               return;
            }

            state = AttackerBrainInfo.State.DEFENSE;
         } else if (state == AttackerBrainInfo.State.DEFENSE) {
            if (attackerCtx.disadvantage() > targetCtx.disadvantage()) {
               return;
            }

            state = JUtils.chooseRandom(
               this.getBaseEntity().getRandom(), AttackerBrainInfo.State.KEEPAWAY, AttackerBrainInfo.State.PRESSURE, AttackerBrainInfo.State.DISENGAGE
            );
         }

         if (this.getMoveStun() <= 0) {
            this.getUser().setShiftKeyDown(false);
         }

         double distance = combatCtx.getDistanceBetween();
         if (distance <= this.getEngagementDistance()) {
            if (targetCtx.stun() != null && !targetCtx.blocking()) {
               state = AttackerBrainInfo.State.COMBOING;
            } else if (targetCtx.moveStun() < 1) {
               state = AttackerBrainInfo.State.PRESSURE;
            }
         } else if (info.getTicksSinceStateChange() % 10 == 0 && this.getBaseEntity().getRandom().nextBoolean()) {
            state = JUtils.chooseRandom(
               this.getBaseEntity().getRandom(), AttackerBrainInfo.State.APPROACH, AttackerBrainInfo.State.KEEPAWAY, AttackerBrainInfo.State.DISENGAGE
            );
         }

         info.setState(state);
      }
   }

   default double getEngagementDistance() {
      return 6.0;
   }

   @Nullable
   default MoveMap.Entry<A, S> getFirstValidEntry(MoveClass moveClass) {
      boolean hasUser = this.hasUser();
      boolean crouching = hasUser && this.isSelectingCrouch();
      boolean aerial = hasUser && this.isSelectingAerial();
      return this.getMoveMap().getFirstValidEntry(moveClass, this.getThis(), crouching, aerial);
   }

   default AbstractMove<?, ? super A> getFallbackMove() {
      MoveMap.Entry<A, S> lightEntry = this.getFirstValidEntry(MoveClass.LIGHT);
      if (lightEntry != null) {
         return lightEntry.getMove();
      } else {
         MoveMap.Entry<A, S> heavyEntry = this.getFirstValidEntry(MoveClass.HEAVY);
         if (heavyEntry == null) {
            if (Platform.isDevelopmentEnvironment()) {
               JCraft.LOGGER.warn("Couldn't find light or heavy attack entry while running selectAttack on attacker: {}", this);
            }

            return null;
         } else {
            return heavyEntry.getMove();
         }
      }
   }

   default MoveSelectionResult specificMoveSelectionCriterion(
      AbstractMove<?, ? super A> attack,
      LivingEntity mob,
      LivingEntity target,
      int stunTicks,
      int enemyMoveStun,
      double distance,
      StandEntity<?, ?> enemyStand,
      AbstractMove<?, ?> enemyAttack
   ) {
      return attack.specificMoveSelectionCriterion(this.getThis(), mob, target, stunTicks, enemyMoveStun, distance, enemyStand, enemyAttack);
   }

   default MoveSelectionResult overrideMoveExecution(
      AbstractMove<?, ? super A> selectedAttack,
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
      return MoveSelectionResult.PASS;
   }

   @Nullable
   default AbstractMove<?, ? super A> doMoveSelection(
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
      CommonCooldownsComponent var10002;
      label49: {
         if (mob instanceof StandEntity<?, ?> standEntity && standEntity.hasUser()) {
            var10002 = JComponentPlatformUtils.getCooldowns(standEntity.getUser());
            break label49;
         }

         var10002 = JComponentPlatformUtils.getCooldowns(mob);
      }

      AbstractMove<?, ? super A> selectedAttack = this.selectAttack(info, var10002, mob, target, stunTicks, enemyMoveStun, distance, enemyStand, enemyAttack);
      if (selectedAttack == null) {
         return null;
      } else {
         MoveSelectionResult result = this.overrideMoveExecution(
            selectedAttack, info, mob, target, mobJumpControl, enemyStand, enemyAttack, distance, enemyMoveStun, stunTicks
         );
         if (result == MoveSelectionResult.STOP) {
            return null;
         } else if (result == MoveSelectionResult.USE) {
            return selectedAttack;
         } else {
            boolean shouldPerformMove = this.getMoveStun() < 1;
            AbstractMove<?, ? super A> currentMove = this.getCurrentMove();
            if (currentMove != null) {
               AbstractMove<?, ? super A> followup = currentMove.getFollowup();
               if (followup != null && Attacks.prototypeMatch(followup, selectedAttack)) {
                  shouldPerformMove = true;
               }
            }

            mob.setShiftKeyDown(selectedAttack.isCrouchingVariant());
            if (selectedAttack.isAerialVariant()) {
               mob.setJumping(true);
               mobJumpControl.jump();
               mob.setOnGround(false);
            }

            if (shouldPerformMove) {
               if (selectedAttack.getMoveClass() == null) {
                  JCraft.LOGGER.error("Attempting to use move with unset MoveClass: {}, stand: {}", selectedAttack.getName().getString(), this);
               } else {
                  this.initMove(selectedAttack.getMoveClass());
               }
            } else {
               this.queueMove(MoveInputType.fromMoveClass(selectedAttack.getMoveClass()));
            }

            return selectedAttack;
         }
      }
   }

   default List<AbstractMove<?, ? super A>> allAttacks() {
      return this.getMoveMap().asMovesList();
   }

   @Nullable
   default AbstractMove<?, ? super A> selectAttack(
      AttackerBrainInfo info,
      CommonCooldownsComponent cooldowns,
      LivingEntity mob,
      LivingEntity target,
      int stunTicks,
      int enemyMoveStun,
      double distance,
      StandEntity<?, ?> enemyStand,
      AbstractMove<?, ?> enemyAttack
   ) {
      AttackerBrainInfo.State state = info.getState();
      boolean doFinalChecks = true;
      boolean enemyIsAttacking = enemyAttack != null;
      if (enemyIsAttacking && enemyAttack.isCounter()) {
         return null;
      } else {
         int movesOnCooldown = 0;
         AbstractMove<?, ? super A> selectedAttack = this.getFallbackMove();
         if (selectedAttack == null) {
            return null;
         } else {
            int selectedAttackInitTime = selectedAttack.getWindupPoint();
            RandomSource random = mob.getRandom();
            int aiLevel = info.getAiLevel();

            for (AbstractMove<?, ? super A> attack : this.allAttacks()) {
               int windupPoint = attack.getWindupPoint();
               MoveClass moveClass = attack.getMoveClass();
               if (attack.isFollowup()) {
                  if (this.getCurrentMove() == null || this.getCurrentMove().getFollowup() == null) {
                     continue;
                  }
               } else if (moveClass != null && cooldowns.getCooldown(moveClass.getDefaultCooldownType()) > 0 && attack.getCooldown() != 0) {
                  movesOnCooldown++;
                  continue;
               }

               MoveSelectionResult result = this.specificMoveSelectionCriterion(
                  attack, mob, target, stunTicks, enemyMoveStun, distance, enemyStand, enemyAttack
               );
               if (result == MoveSelectionResult.USE) {
                  selectedAttack = attack;
                  break;
               }

               if (result != MoveSelectionResult.STOP) {
                  if (attack.getMobilityType() != null) {
                     if (stunTicks > 0) {
                        continue;
                     }

                     if (attack.getMobilityType() != MobilityType.HIGHJUMP && distance > 6.0) {
                        if (target.onGround()) {
                           if (attack.getMobilityType() == MobilityType.TELEPORT) {
                              mob.lookAt(Anchor.EYES, target.position());
                           } else if (attack.getMobilityType() == MobilityType.DASH) {
                              mob.lookAt(Anchor.EYES, target.getEyePosition().add(0.0, 0.5, 0.0));
                           }
                        }

                        if (attack.getMobilityType() == MobilityType.FLIGHT) {
                           mob.lookAt(Anchor.EYES, target.getEyePosition());
                        }

                        selectedAttack = attack;
                        break;
                     }

                     if (target.getY() > mob.getY() + 2.0 || enemyAttack != null && enemyStand != null && enemyAttack.hasWindupPassed(enemyStand)) {
                        selectedAttack = attack;
                        break;
                     }
                  }

                  if (enemyIsAttacking && enemyAttack != null && !enemyAttack.isRanged() && attack.isCounter()) {
                     if (enemyStand != null && !enemyStand.blocking && enemyMoveStun > 0) {
                        selectedAttack = attack;
                        break;
                     }
                  } else {
                     boolean isBarrage = attack.isBarrage();
                     boolean isCharge = attack.isCharge();
                     if (distance <= 5.0) {
                        if (isBarrage && !isCharge && !mob.hasLineOfSight(target) && attack instanceof MainBarrageAttack) {
                           selectedAttack = attack;
                           doFinalChecks = false;
                           break;
                        }

                        if (distance <= 2.0 && (isBarrage || attack.isMultiHit() && attack.hasWindupPassed(this))) {
                           if (enemyStand != null && enemyStand.blocking) {
                              continue;
                           }

                           selectedAttack = attack;
                           break;
                        }
                     }

                     if (attack.isRanged() && distance > (double)attack.getDuration() * target.getAttributeValue(Attributes.MOVEMENT_SPEED) * 2.0) {
                        mob.lookAt(Anchor.EYES, target.getEyePosition());
                        selectedAttack = attack;
                        break;
                     }
                     boolean baseSelectionCondition = switch (state) {
                        case KEEPAWAY, DISENGAGE, DEFENSE -> windupPoint <= selectedAttackInitTime || attack.isRanged() || attack.getArmor() > 0;
                        case COMBOING -> windupPoint <= stunTicks && windupPoint >= selectedAttackInitTime;
                        case PRESSURE -> windupPoint <= selectedAttackInitTime;
                        default -> windupPoint <= stunTicks;
                     };
                     if (baseSelectionCondition && random.nextBoolean() || random.nextFloat() <= 0.05F) {
                        if (state == AttackerBrainInfo.State.COMBOING) {
                           if (attack.isLoopPrevention() && ((IJCraftComboTracker)target).jcraft$comboFromAttackerContains(mob, attack)) {
                              continue;
                           }

                           float chanceToNotUseLaunchAttack = 0.9F;
                           if (aiLevel < 15) {
                              chanceToNotUseLaunchAttack -= (float)(15 - aiLevel) * 0.02F;
                           }

                           if (attack instanceof AbstractSimpleAttack<?, ?> simpleAttack
                              && simpleAttack.getStunType() == StunType.LAUNCH
                              && random.nextFloat() <= chanceToNotUseLaunchAttack) {
                              continue;
                           }
                        }

                        selectedAttackInitTime = windupPoint;
                        selectedAttack = attack;
                     }
                  }
               }
            }

            if (movesOnCooldown > 5 && JServerConfig.SURVIVAL_CDC.getValue() && !(mob instanceof StandEntity)) {
               cooldowns.cooldownCancel();
            }

            if (doFinalChecks) {
               if (selectedAttack.isCounter()) {
                  if (aiLevel > 3 && stunTicks > 0) {
                     return null;
                  }
               } else if (state != AttackerBrainInfo.State.PRESSURE
                  && state != AttackerBrainInfo.State.COMBOING
                  && selectedAttack.getMobilityType() == null
                  && selectedAttack instanceof AbstractSimpleAttack<?, ?> boxAttack
                  && boxAttack.getHitboxSize() > 0.0F
                  && !selectedAttack.isRanged()
                  && distance > (double)(selectedAttack.getMoveDistance() + boxAttack.getHitboxSize())) {
                  return null;
               }
            }

            return selectedAttack;
         }
      }
   }

   default boolean decideComboBreak(int aiLevel, CombatInstantContext combatCtx) {
      if (aiLevel <= 3) {
         return false;
      } else {
         MobEffectInstance stun = combatCtx.getAttackerCtx().stun();
         if (stun == null) {
            return false;
         } else {
            LivingEntity user = this.getUser();
            RandomSource random = user.getRandom();
            CombatEntityContext targetCtx = combatCtx.getTargetCtx();
            boolean lowHP = user.getHealth() < user.getMaxHealth() / 2.0F || user.getHealth() < 5.0F;
            boolean enemyIsActing = targetCtx.standAttack() != null || targetCtx.specAttack() != null;
            boolean burstCondition;
            if (aiLevel >= 15) {
               burstCondition = combatCtx.getDistanceBetween() <= 2.0 && lowHP && enemyIsActing || random.nextFloat() < 0.02F;
            } else if (aiLevel >= 10) {
               burstCondition = lowHP || enemyIsActing || random.nextFloat() < 0.05F;
            } else {
               burstCondition = random.nextFloat() < 0.1F;
            }

            if (burstCondition) {
               JCraft.comboBreak((ServerLevel)user.level(), user, stun);
               return true;
            } else {
               return false;
            }
         }
      }
   }

   default boolean isSelectingAerial() {
      if (!this.hasUser()) {
         return false;
      } else {
         LivingEntity user = this.getUserOrThrow();
         return user instanceof ServerPlayer player ? VariantInputPacket.getState(player).aerial() : !user.onGround();
      }
   }

   default boolean isSelectingCrouch() {
      if (!this.hasUser()) {
         return false;
      } else {
         LivingEntity user = this.getUserOrThrow();
         return user instanceof ServerPlayer player ? VariantInputPacket.getState(player).crouch() : user.isShiftKeyDown();
      }
   }
}
