package com.blockclover.mixin;

import com.blockclover.client.release.ClientReleaseGate;
import com.blockclover.client.release.ReleaseMapOverlay;
import com.blockclover.worldgen.HageWorld;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.At.Shift;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
   targets = {"xaero.map.gui.GuiMap"},
   remap = false
)
abstract class ReleaseWorldMapMixin {
   @Unique
   private static final String FRAME = "Lxaero/map/graphics/ImprovedFramebuffer;bindDefaultFramebuffer(Lnet/minecraft/client/Minecraft;)V";
   @Shadow
   private double cameraX;
   @Shadow
   private double cameraZ;
   @Shadow
   private double scale;
   @Shadow
   private double screenScale;
   @Shadow
   private ResourceKey<Level> mouseBlockDim;
   @Shadow
   private int mouseBlockPosX;
   @Shadow
   private int mouseBlockPosZ;

   @Unique
   private boolean blockclover$unreleasedPoint() {
      return this.mouseBlockDim == HageWorld.LEVEL && !ClientReleaseGate.allows(this.mouseBlockPosX + 0.5, this.mouseBlockPosZ + 0.5);
   }

   @Inject(
      method = {"extractRenderState"},
      at = {@At(
         value = "INVOKE",
         target = "Lxaero/map/graphics/ImprovedFramebuffer;bindDefaultFramebuffer(Lnet/minecraft/client/Minecraft;)V",
         shift = Shift.AFTER
      )},
      require = 0
   )
   private void blockclover$releasedTerrain(GuiGraphicsExtractor gui, int x, int y, float partial, CallbackInfo ci) {
      if (this.mouseBlockDim == HageWorld.LEVEL) {
         ReleaseMapOverlay.fullscreen(gui, this.cameraX, this.cameraZ, this.scale, this.screenScale);
      }
   }

   @ModifyExpressionValue(
      method = {"extractRenderState"},
      slice = {@Slice(
         from = @At(
            value = "INVOKE",
            target = "Lxaero/map/graphics/ImprovedFramebuffer;bindDefaultFramebuffer(Lnet/minecraft/client/Minecraft;)V"
         )
      )},
      at = {@At(
         value = "FIELD",
         target = "Lxaero/map/gui/GuiMap;hiddenUI:Z",
         ordinal = 0
      )},
      require = 0
   )
   private boolean blockclover$hideTerrainInfo(boolean hidden) {
      return hidden || this.blockclover$unreleasedPoint();
   }

   @Inject(
      method = {"mouseClicked"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private void blockclover$noDestination(MouseButtonEvent click, boolean twice, CallbackInfoReturnable<Boolean> ci) {
      if (click.button() == 1 && this.blockclover$unreleasedPoint()) {
         ci.setReturnValue(true);
      }
   }

   @Inject(
      method = {"onInputRelease"},
      at = {@At(
         value = "FIELD",
         target = "Lxaero/map/gui/GuiMap;mouseBlockPosX:I"
      )},
      cancellable = true,
      require = 0
   )
   private void blockclover$noShortcut(CallbackInfoReturnable<Boolean> ci) {
      if (this.blockclover$unreleasedPoint()) {
         ci.setReturnValue(true);
      }
   }
}
