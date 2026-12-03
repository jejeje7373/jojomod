package net.arna.jcraft.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.Window;
import net.arna.jcraft.api.attack.moves.AbstractTossMove;
import net.arna.jcraft.api.stand.StandEntity;
import net.arna.jcraft.client.rendering.api.callbacks.DisplayResizeCallback;
import net.arna.jcraft.common.attack.moves.ranger.RangerFocusMove;
import net.arna.jcraft.common.entity.stand.AerosmithEntity;
import net.arna.jcraft.common.item.Peacemaker;
import net.arna.jcraft.common.spec.RangerSpec;
import net.arna.jcraft.common.util.JUtils;
import net.arna.jcraft.platform.JComponentPlatformUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Minecraft.class})
public class MinecraftMixin {
   @Shadow
   @Final
   private Window window;
   @Shadow
   @Nullable
   public LocalPlayer player;

   @Inject(
      method = {"resizeDisplay"},
      at = {@At("RETURN")}
   )
   private void jcraft$onResizeDisplay(CallbackInfo ci) {
      ((DisplayResizeCallback)DisplayResizeCallback.EVENT.invoker()).onResolutionChanged(this.window.getWidth(), this.window.getHeight());
   }

   @Inject(
      method = {"shouldEntityAppearGlowing"},
      at = {@At("RETURN")},
      cancellable = true
   )
   private void jcraft$aerosmithUserGlow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
      if (!(Boolean)cir.getReturnValue()) {
         if (entity instanceof AerosmithEntity aerosmith) {
            if (aerosmith.isRemote()) {
               LocalPlayer player = ((Minecraft)(Object)this).player;
               if (player != null) {
                  if (JUtils.getStand(player) == aerosmith) {
                     if (!player.hasLineOfSight(aerosmith)) {
                        cir.setReturnValue(true);
                     }
                  }
               }
            }
         }
      }
   }

   @WrapOperation(
      method = {"handleKeybinds"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/Minecraft;pickBlock()V"
      )}
   )
   private void jcraft$ignorePickBlockWhenStandOut(Minecraft instance, Operation<Void> original) {
      if (instance.player == null || !(instance.player.getMainHandItem().getItem() instanceof Peacemaker)) {
         StandEntity<?, ?> stand = JUtils.getStand(instance.player);
         if (stand == null || stand.getMove(AbstractTossMove.class) == null) {
            original.call(new Object[]{instance});
         }
      }
   }

   @Inject(
      method = {"startAttack"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void jcraft$noMeleeWithGun(CallbackInfoReturnable<Boolean> cir) {
      if (this.player != null && this.player.getMainHandItem().getItem() instanceof Peacemaker) {
         cir.setReturnValue(false);
      }
   }

   @ModifyReturnValue(
      method = {"shouldEntityAppearGlowing"},
      at = {@At("RETURN")}
   )
   private boolean jcraft$makeAerosmithGlowWhenNotInLos(boolean original, @Local(argsOnly = true) Entity entity) {
      if (original) {
         return true;
      } else {
         if (entity instanceof AerosmithEntity as && as.isRemote() && !as.isInLineOfSight() && as.getUser() == this.player) {
            return true;
         }

         return false;
      }
   }

   @ModifyReturnValue(
      method = {"shouldEntityAppearGlowing"},
      at = {@At("RETURN")}
   )
   private boolean jcraft$rangerFocusGlow(boolean original, @Local(argsOnly = true) Entity entity) {
      return !original && this.player != null
         ? JUtils.getSpec(this.player) instanceof RangerSpec
            && JComponentPlatformUtils.getGunslinger(this.player).isFocusActive()
            && RangerFocusMove.selectOutlineTarget(this.player) == entity
         : original;
   }
}
