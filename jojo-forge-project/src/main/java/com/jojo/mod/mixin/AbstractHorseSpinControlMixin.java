package com.jojo.mod.mixin;

import com.jojo.mod.spin.SpinHorseController;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({AbstractHorse.class})
public abstract class AbstractHorseSpinControlMixin {
   @Inject(
      method = {"tickRidden"},
      at = {@At("HEAD")}
   )
   private void jojo$prepareSpinHorse(Player rider, Vec3 travelVector, CallbackInfo ci) {
      AbstractHorse self = (AbstractHorse)(Object)this;
      if (!self.level().isClientSide() && self instanceof Horse horse) {
         SpinHorseController.prepareRiddenTick(horse, rider);
      }
   }

   @Inject(
      method = {"getRiddenInput"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$replaceSpinHorseInput(Player rider, Vec3 travelVector, CallbackInfoReturnable<Vec3> cir) {
      AbstractHorse self = (AbstractHorse)(Object)this;
      if (!self.level().isClientSide()
         && self instanceof Horse horse
         && rider instanceof ServerPlayer player
         && SpinHorseController.isControlledHorse(horse, player)) {
         cir.setReturnValue(SpinHorseController.riddenInput(player));
      }
   }

   @Inject(
      method = {"getRiddenRotation"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$replaceSpinHorseRotation(LivingEntity rider, CallbackInfoReturnable<Vec2> cir) {
      AbstractHorse self = (AbstractHorse)(Object)this;
      if (!self.level().isClientSide()
         && self instanceof Horse horse
         && rider instanceof ServerPlayer player
         && SpinHorseController.isControlledHorse(horse, player)) {
         cir.setReturnValue(SpinHorseController.riddenRotation(player, horse));
      }
   }

   @Inject(
      method = {"getRiddenSpeed"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jojo$replaceSpinHorseSpeed(Player rider, CallbackInfoReturnable<Float> cir) {
      AbstractHorse self = (AbstractHorse)(Object)this;
      if (!self.level().isClientSide()
         && self instanceof Horse horse
         && rider instanceof ServerPlayer player
         && SpinHorseController.isControlledHorse(horse, player)) {
         cir.setReturnValue(SpinHorseController.riddenSpeed(player));
      }
   }
}
