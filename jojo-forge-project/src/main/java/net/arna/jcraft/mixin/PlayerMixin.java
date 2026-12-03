package net.arna.jcraft.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.authlib.GameProfile;
import net.arna.jcraft.api.attack.moves.AbstractCounterAttack;
import net.arna.jcraft.api.registry.JStatusRegistry;
import net.arna.jcraft.api.spec.JSpec;
import net.arna.jcraft.common.attack.moves.hamon.ImproviserAttack;
import net.arna.jcraft.common.attack.moves.ranger.RangerRollMove;
import net.arna.jcraft.common.attack.moves.ranger.RangerSlideMove;
import net.arna.jcraft.common.config.JServerConfig;
import net.arna.jcraft.common.entity.stand.CreamEntity;
import net.arna.jcraft.common.food.IFoodData;
import net.arna.jcraft.common.network.s2c.ComboCounterPacket;
import net.arna.jcraft.common.spec.HamonSpec;
import net.arna.jcraft.common.util.IComboCounter;
import net.arna.jcraft.common.util.IOwnable;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.mixin_logic.AbilitiesAddon;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Player.class})
public abstract class PlayerMixin implements IComboCounter, IFoodData {
   @Shadow
   protected FoodData foodData;
   @Shadow
   @Final
   private Abilities abilities;
   @Unique
   private int comboCount = 1;
   @Unique
   private LivingEntity lastAttacked;

   @Override
   public LivingEntity jcraft$getLastAttacked() {
      return this.lastAttacked;
   }

   @Override
   public void jcraft$setLastAttacked(LivingEntity l) {
      this.lastAttacked = l;
   }

   @Override
   public int jcraft$getComboCount() {
      return this.comboCount;
   }

   @Override
   public void jcraft$setComboCount(int i) {
      this.comboCount = i;
   }

   @Override
   public void jcraft$incrementComboCount() {
      this.comboCount++;
   }

   @Override
   public FoodData getFoodData() {
      return this.foodData;
   }

   @Inject(
      method = {"canEat"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jcraft$canEat(boolean canAlwaysEat, CallbackInfoReturnable<Boolean> cir) {
      if (((Player)(Object)this).hasEffect((MobEffect)JStatusRegistry.DAZED.get())) {
         cir.setReturnValue(false);
      }
   }

   @WrapWithCondition(
      method = {"aiStep"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;touch(Lnet/minecraft/world/entity/Entity;)V"
      )}
   )
   public boolean dontHandleTouchInTimestop(Player player, Entity entity) {
      return !JUtils.isAffectedByTimeStop(entity);
   }

   @Inject(
      at = {@At("TAIL")},
      method = {"tick"}
   )
   public void jcraft$playerTickTail(CallbackInfo info) {
      Player player = (Player)(Object)this;
      if (!JUtils.isAffectedByTimeStop(player)) {
         JSpec<?, ?> spec = JComponentPlatformUtils.getSpecData(player).getSpec();
         if (spec != null) {
            spec.tickSpec();
         }

         if (this.lastAttacked != null && this.lastAttacked.isAlive()) {
            LivingEntity attacker = this.lastAttacked.getLastHurtByMob();
            if (attacker != null && attacker != player) {
               if (attacker instanceof IOwnable ownableAttacker && ownableAttacker.getMaster() == player) {
                  return;
               }

               this.lastAttacked = null;
               this.comboCount = 0;
               if (player instanceof ServerPlayer serverPlayer) {
                  ComboCounterPacket.send(serverPlayer, 0, 1.0F);
               }
            }
         }
      }
   }

   @Inject(
      cancellable = true,
      at = {@At("HEAD")},
      method = {"updatePlayerPose"}
   )
   public void jcraft$updatePose(CallbackInfo info) {
      if (((Player)(Object)this).hasEffect((MobEffect)JStatusRegistry.KNOCKDOWN.get())
         || ((Player)(Object)this).hasEffect((MobEffect)JStatusRegistry.WSPOISON.get())
         || this.jcraft$inRangerMobilityMove()) {
         info.cancel();
      }
   }

   @Unique
   private boolean jcraft$inRangerMobilityMove() {
      JSpec<?, ?> spec = JComponentPlatformUtils.getSpecData((Player)(Object)this).getSpec();
      if (spec == null || spec.moveStun <= 0) {
         return false;
      } else {
         return spec.getCurrentMove() instanceof RangerRollMove ? spec.moveStun > 4 : spec.getCurrentMove() instanceof RangerSlideMove;
      }
   }

   @Inject(
      cancellable = true,
      method = {"attack"},
      at = {@At("HEAD")}
   )
   public void jcraft$attack(Entity target, CallbackInfo info) {
      Player player = (Player)(Object)this;
      if (JUtils.isAffectedByTimeStop(player)) {
         info.cancel();
      }

      if (JUtils.getStand(player) != null && player.getMainHandItem().getAttributeModifiers(EquipmentSlot.MAINHAND).isEmpty()) {
         info.cancel();
      }

      JSpec<?, ?> spec = JComponentPlatformUtils.getSpecData(player).getSpec();
      if (spec != null && spec.moveStun > 0) {
         info.cancel();
      }
   }

   @Inject(
      cancellable = true,
      at = {@At("HEAD")},
      method = {"actuallyHurt"}
   )
   protected void jcraft$applyDamage(DamageSource source, float amount, CallbackInfo info) {
      Player player = (Player)(Object)this;
      AbstractCounterAttack.handleCounter(player, source, amount, info);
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
      method = {"startFallFlying"}
   )
   void jcraft$startFallFlying(CallbackInfo ci) {
      Player player = (Player)(Object)this;
      if (JServerConfig.DISABLE_COMBAT_ELYTRA.getValue() && JComponentPlatformUtils.getMiscData(player).isOnDamageTimer()) {
         ci.cancel();
      }
   }

   @ModifyReturnValue(
      method = {"isAffectedByFluids"},
      at = {@At("RETURN")}
   )
   private boolean jcraft$unaffectedByFluidsIfCreaming(boolean original) {
      return original && !CreamEntity.isCreaming((LivingEntity)(Object)this);
   }

   @ModifyExpressionValue(
      method = {"tick"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/entity/player/Player;isSpectator()Z"
      )}
   )
   private boolean jcraft$noPhysicsIfCreaming(boolean original) {
      return original || CreamEntity.isCreaming((LivingEntity)(Object)this);
   }

   @ModifyReturnValue(
      method = {"getFlyingSpeed"},
      at = {@At("RETURN")}
   )
   private float jcraft$overrideFlightSpeedIfCreaming(float original) {
      return CreamEntity.isCreaming((LivingEntity)(Object)this) ? 0.05F : original;
   }

   @Inject(
      method = {"<init>"},
      at = {@At("TAIL")}
   )
   private void jcraft$setAbilitiesPlayer(Level level, BlockPos pos, float yRot, GameProfile gameProfile, CallbackInfo ci) {
      ((AbilitiesAddon)(Object)this.abilities).jcraft$setPlayer((Player)(Object)this);
   }

   @Inject(
      method = {"attack(Lnet/minecraft/world/entity/Entity;)V"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jcraft$substituteAttack(Entity target, CallbackInfo ci) {
      Player player = (Player)(Object)this;
      if (player instanceof ServerPlayer && JUtils.getSpec(player) instanceof HamonSpec hamon && hamon.getCurrentMove() instanceof ImproviserAttack) {
         ci.cancel();
      }
   }
}
