package net.arna.jcraft.mixin;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Map.Entry;
import lombok.NonNull;
import net.arna.jcraft.api.Attacks;
import net.arna.jcraft.api.MoveUsage;
import net.arna.jcraft.api.attack.moves.AbstractCounterAttack;
import net.arna.jcraft.api.attack.moves.AbstractMove;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.registry.JTagRegistry;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.effects.FlammableEffect;
import net.arna.jcraft.common.entity.stand.KingCrimsonEntity;
import net.arna.jcraft.common.network.s2c.IPSTriggeredPacket;
import net.arna.jcraft.common.util.IJCraftComboTracker;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.mixin_logic.LivingEntityMixinLogic;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({LivingEntity.class})
public abstract class LivingEntityMixin implements IJCraftComboTracker {
   @Shadow
   protected int lastHurtByPlayerTime;
   @Shadow
   @Nullable
   protected Player lastHurtByPlayer;
   @Unique
   private float damageScaling = 1.0F;
   @Unique
   private int hitCount = 0;
   @Unique
   private final Map<LivingEntity, HashSet<MoveUsage>> usedComboMoves = new HashMap<>();

   @Override
   public float jcraft$getDamageScaling() {
      return this.damageScaling;
   }

   @Override
   public int jcraft$getHitCount() {
      return this.hitCount;
   }

   @Override
   public void jcraft$increaseHitCount(boolean tsHit) {
      this.hitCount++;
      float minimum = JServerConfig.DAMAGE_SCALING_MINIMUM.getValue();
      float penalty = JServerConfig.SCALING_PENALTY_PER_HIT.getValue();
      if (tsHit) {
         minimum /= 2.0F;
         penalty *= 2.0F;
      }

      this.damageScaling = Math.max(minimum, this.damageScaling - penalty);
   }

   @Override
   public boolean jcraft$addMoveToCombo(@NonNull LivingEntity attacker, MoveUsage moveUsage) {
      if (attacker == null) {
         throw new NullPointerException("attacker is marked non-null but is null");
      } else {
         if (this.usedComboMoves.containsKey(attacker)) {
            AbstractMove<?, ?> move = moveUsage.move();
            HashSet<MoveUsage> moveList = this.usedComboMoves.get(attacker);

            for (MoveUsage pastUsage : moveList) {
               if (moveUsage != pastUsage && Attacks.prototypeMatch(pastUsage.move(), move)) {
                  if (JUtils.getUserIfStand(attacker) instanceof ServerPlayer serverPlayer) {
                     IPSTriggeredPacket.send(serverPlayer);
                  }

                  return true;
               }
            }

            if (move.isLoopPrevention()) {
               moveList.add(moveUsage);
               return false;
            }
         } else {
            AbstractMove<?, ?> move = moveUsage.move();
            HashSet<MoveUsage> moveList = new HashSet<>(2);
            if (move.isLoopPrevention()) {
               moveList.add(moveUsage);
               this.usedComboMoves.put(attacker, moveList);
            }
         }

         return false;
      }
   }

   @Override
   public boolean jcraft$comboFromAttackerContains(LivingEntity attacker, AbstractMove<?, ?> move) {
      if (!this.usedComboMoves.containsKey(attacker)) {
         return false;
      } else {
         for (MoveUsage moveUsage : this.usedComboMoves.get(attacker)) {
            if (Attacks.prototypeMatch(moveUsage.move(), move)) {
               return true;
            }
         }

         return false;
      }
   }

   @Override
   public void jcraft$resetCombo() {
      for (Entry<LivingEntity, HashSet<MoveUsage>> entry : this.usedComboMoves.entrySet()) {
         entry.getValue().clear();
      }

      this.damageScaling = 1.0F;
      this.hitCount = 0;
   }

   @Inject(
      method = {"tick"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/LivingEntity;aiStep()V",
         shift = Shift.AFTER
      )}
   )
   public void jcraft$tick(CallbackInfo callbackInfo) {
      LivingEntity living = LivingEntity.class.cast(this);
      if (this.hitCount > 0 && !living.hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
         this.jcraft$resetCombo();
      }

      if (!living.level().isClientSide() && FlammableEffect.isFlammable(living)) {
         if (living.isOnFire() && living.getRemainingFireTicks() <= 1) {
            living.setRemainingFireTicks(20);
         }

         BlockPos pos = living.blockPosition();
         if (living.level().getBlockState(pos).is(BlockTags.FIRE) || living.level().getBlockState(pos.below()).is(BlockTags.FIRE)) {
            living.setSecondsOnFire(2);
         }
      }
   }

   @Inject(
      cancellable = true,
      method = {"setLastHurtMob"},
      at = {@At("HEAD")}
   )
   public void jcraft$onAttacking(Entity target, CallbackInfo info) {
      if (JUtils.isAffectedByTimeStop((LivingEntity)(Object)this)) {
         info.cancel();
      }
   }

   @Inject(
      cancellable = true,
      method = {"getJumpBoostPower"},
      at = {@At("HEAD")}
   )
   public void jcraft$getJumpBoostVelocityModifier(CallbackInfoReturnable<Float> cir) {
      LivingEntity entity = (LivingEntity)(Object)this;
      if (!JUtils.canJump(entity)) {
         cir.setReturnValue(-1.0F);
      }
   }

   @Inject(
      cancellable = true,
      method = {"jumpFromGround"},
      at = {@At("HEAD")}
   )
   public void jcraft$jumpFromGround(CallbackInfo ci) {
      LivingEntity entity = (LivingEntity)(Object)this;
      if (!JUtils.canJump(entity)) {
         ci.cancel();
      }
   }

   @Inject(
      cancellable = true,
      at = {@At("HEAD")},
      method = {"actuallyHurt"}
   )
   protected void jcraft$applyDamage(DamageSource source, float amount, CallbackInfo info) {
      LivingEntity living = (LivingEntity)(Object)this;
      AbstractCounterAttack.handleCounter(living, source, amount, info);
   }

   @Inject(
      cancellable = true,
      method = {"hasLineOfSight"},
      at = {@At("HEAD")}
   )
   public void jcraft$canSee(Entity entity, CallbackInfoReturnable<Boolean> cir) {
      LivingEntity livingEntity = (LivingEntity)(Object)this;
      doChecks(entity, cir, livingEntity);
   }

   @Inject(
      cancellable = true,
      method = {"canAttack(Lnet/minecraft/world/entity/LivingEntity;)Z"},
      at = {@At("HEAD")}
   )
   public void jcraft$canTarget(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
      doChecks(target, cir, (LivingEntity)(Object)this);
   }

   @Inject(
      cancellable = true,
      at = {@At("HEAD")},
      method = {"tickEffects"}
   )
   protected void jcraft$tickStatusEffects(CallbackInfo ci) {
      if (JComponentPlatformUtils.getTimeStopData((LivingEntity)(Object)this).isPresent()
         && JComponentPlatformUtils.getTimeStopData((LivingEntity)(Object)this).get().getTicks() > 0) {
         ci.cancel();
      }
   }

   @Unique
   private static void doChecks(Entity entity, CallbackInfoReturnable<Boolean> cir, LivingEntity livingEntity) {
      if ((
            livingEntity.hasEffect((MobEffect)JStatusRegistry.DAZED.get()) && !JUtils.isBlocking(livingEntity)
               || livingEntity.hasEffect((MobEffect)JStatusRegistry.KNOCKDOWN.get())
         )
         && !livingEntity.getType().is(JTagRegistry.CANNOT_BE_STUNNED)) {
         cir.setReturnValue(false);
      }

      if (entity.getFirstPassenger() instanceof KingCrimsonEntity kingCrimson && kingCrimson.getTETime() > 0) {
         cir.setReturnValue(false);
      }

      if (JComponentPlatformUtils.getMiscData(livingEntity).getMaster() == entity) {
         cir.setReturnValue(false);
      }
   }

   @Inject(
      cancellable = true,
      method = {"dropFromLootTable(Lnet/minecraft/world/damagesource/DamageSource;Z)V"},
      at = {@At("HEAD")}
   )
   protected void jcraft$dropFromLootTable(DamageSource damageSource, boolean hitByPlayer, CallbackInfo ci) {
      LivingEntity living = (LivingEntity)(Object)this;
      if (JComponentPlatformUtils.getMiscData(living).getMaster() != null) {
         ci.cancel();
      }
   }

   @Inject(
      method = {"canStandOnFluid(Lnet/minecraft/world/level/material/FluidState;)Z"},
      at = {@At("RETURN")},
      cancellable = true
   )
   protected void jcraft$walkOnLiquid(CallbackInfoReturnable<Boolean> cir) {
      if (!cir.getReturnValueZ()) {
         LivingEntity living = (LivingEntity)(Object)this;
         cir.setReturnValue(LivingEntityMixinLogic.canWalkOnLiquid(living.level(), living));
      }
   }

   @Inject(
      method = {"isAffectedByPotions()Z"},
      at = {@At("RETURN")},
      cancellable = true
   )
   public void jcraft$dontApplyPotionsToTE(CallbackInfoReturnable<Boolean> cir) {
      if ((Boolean)cir.getReturnValue() && JUtils.inTimeErase((LivingEntity)(Object)this)) {
         cir.setReturnValue(false);
      }
   }
}
