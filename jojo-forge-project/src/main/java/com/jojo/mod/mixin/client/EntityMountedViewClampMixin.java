package com.jojo.mod.mixin.client;

import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.client.spin.SpinHorseClientController;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.Horse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Entity.class})
public abstract class EntityMountedViewClampMixin {
   @Unique
   private float jojo$spinYawBeforeTurn;
   @Unique
   private boolean jojo$spinMountedTurn;

   @Inject(
      method = {"turn(DD)V"},
      at = {@At("HEAD")}
   )
   private void jojo$captureSpinMountedView(double yawChange, double pitchChange, CallbackInfo callbackInfo) {
      this.jojo$spinMountedTurn = false;
      if ((Object)this instanceof LocalPlayer player && SpinClientData.isSpinUser() && player.getVehicle() instanceof Horse horse && horse.getControllingPassenger() == player) {
         this.jojo$spinMountedTurn = true;
         this.jojo$spinYawBeforeTurn = player.getYRot();
         return;
      }
   }

   @Inject(
      method = {"turn(DD)V"},
      at = {@At("RETURN")}
   )
   private void jojo$finishSpinMountedView(double yawChange, double pitchChange, CallbackInfo callbackInfo) {
      if (this.jojo$spinMountedTurn && (Object)this instanceof LocalPlayer player && player.getVehicle() instanceof Horse horse) {
         this.jojo$spinMountedTurn = false;
         SpinHorseClientController.finishMountedViewTurn(horse, player, this.jojo$spinYawBeforeTurn);
         return;
      }
   }
}
