package com.blockclover.mixin;

import com.blockclover.client.camera.CloverShoulderAim;
import com.blockclover.magic.CloverMeleeApproach;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({LocalPlayer.class})
abstract class LocalPlayerAimMixin {
   @ModifyVariable(
      method = {"move"},
      at = @At("HEAD"),
      argsOnly = true
   )
   private Vec3 blockclover$meleeRecovery(Vec3 delta, MoverType type, Vec3 original) {
      return type != MoverType.SELF ? delta : CloverMeleeApproach.recovery((LocalPlayer)this, delta);
   }

   @Inject(
      method = {"pick(Lnet/minecraft/world/entity/Entity;DDF)Lnet/minecraft/world/phys/HitResult;"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private static void blockclover$shoulderPick(
      Entity cameraEntity, double blockRange, double entityRange, float partialTicks, CallbackInfoReturnable<HitResult> cir
   ) {
      HitResult hit = CloverShoulderAim.pick(cameraEntity, blockRange, entityRange, partialTicks);
      if (hit != null) {
         cir.setReturnValue(hit);
      }
   }

   @Inject(
      method = {"sendPosition()V"},
      at = {@At("TAIL")}
   )
   private void blockclover$sendAimPoint(CallbackInfo ci) {
      CloverShoulderAim.sync((LocalPlayer)this);
   }

   @Redirect(
      method = {"sendPosition()V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/player/LocalPlayer;getYRot()F"
      )
   )
   private float blockclover$sentYRot(LocalPlayer player) {
      return CloverShoulderAim.moveRotation(player)[0];
   }

   @Redirect(
      method = {"sendPosition()V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/player/LocalPlayer;getXRot()F"
      )
   )
   private float blockclover$sentXRot(LocalPlayer player) {
      return CloverShoulderAim.moveRotation(player)[1];
   }
}
