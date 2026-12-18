package com.blockclover.mixin;

import com.blockclover.client.camera.CloverCameraMath;
import com.blockclover.client.camera.CloverDodgeCamera;
import com.blockclover.client.camera.CloverFollowCamera;
import com.blockclover.client.camera.CloverImpactShake;
import com.blockclover.client.camera.CloverShoulderCamera;
import com.blockclover.client.camera.CloverTaskCamera;
import com.blockclover.client.camera.ComboOneCamera;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.magic.ClientLuckMelee;
import com.blockclover.client.magic.ClientMarsEffects;
import com.blockclover.client.magic.ClientSekkeSeat;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Camera.class})
abstract class ShoulderCameraMixin {
   @Shadow
   private Entity entity;

   @Shadow
   protected abstract void setPosition(Vec3 var1);

   @Shadow
   protected abstract void setRotation(float var1, float var2, float var3);

   @Shadow
   public abstract Vec3 position();

   @Shadow
   protected abstract void move(float var1, float var2, float var3);

   @Shadow
   private float getMaxZoom(float cameraDist) {
      return cameraDist;
   }

   @Inject(
      method = {"alignWithEntity(F)V"},
      at = {@At("RETURN")}
   )
   private void blockclover$comboOneFraming(float partial, CallbackInfo ci) {
      Vec3 framing = ComboOneCamera.thirdPersonPosition((Camera)this, partial);
      if (framing != null) {
         this.setPosition(framing);
      }

      Camera self = (Camera)this;
      if (self == Minecraft.getInstance().gameRenderer.mainCamera() && this.entity == Minecraft.getInstance().player) {
         Vec3 shake = CloverImpactShake.offsetFor(self);
         if (shake.lengthSqr() != 0.0) {
            boolean owned = CloverFollowCamera.owns(self);
            this.setPosition(this.position().add(shake));
            if (owned) {
               CloverFollowCamera.overrideSolved(this.position());
            }
         }
      }
   }

   @Inject(
      method = {"update(Lnet/minecraft/client/DeltaTracker;)V"},
      at = {@At("HEAD")}
   )
   private void blockclover$beginShoulderFrame(DeltaTracker deltaTracker, CallbackInfo ci) {
      if (this == Minecraft.getInstance().gameRenderer.mainCamera()) {
         CloverTaskCamera.beginFrame();
         CloverFollowCamera.beginFrame();
         CloverDodgeCamera.beginFrame(deltaTracker);
      }
   }

   @Redirect(
      method = {"alignWithEntity(F)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/Camera;setPosition(DDD)V"
      )
   )
   private void blockclover$shoulderPivot(Camera camera, double x, double y, double z, float partialTick) {
      Vec3 pivot = new Vec3(x, y, z);
      if (this.entity instanceof Player player && player == Minecraft.getInstance().player) {
         double height = ClientMarsEffects.riderHeight(player, partialTick);
         if (CloverShoulderCamera.applies(player)) {
            height = height * 0.76 + 0.55 * ClientMarsEffects.swordCamera(player, partialTick);
         }

         pivot = pivot.add(ClientSekkeSeat.eye(player, partialTick)).add(0.0, height, 0.0);
      }

      if (this.entity instanceof AbstractClientPlayer client) {
         Vec3 feet = client.getPosition(partialTick);
         Vec3 smooth = ClientLuckMelee.renderFeet(client, partialTick, feet);
         if (smooth != feet) {
            pivot = pivot.add(smooth.x - feet.x, 0.0, smooth.z - feet.z);
         }
      }

      Vec3 rawPivot = pivot;
      if (this.entity instanceof Player player && CloverShoulderCamera.applies(player)) {
         pivot = CloverDodgeCamera.pivot(player, pivot, partialTick);
         pivot = CloverFollowCamera.pivot(player, pivot);
         double zoom = CloverTaskCamera.easedZoom(player);
         if (zoom > 0.0) {
            pivot = pivot.lerp(rawPivot, zoom);
         }
      }

      this.setPosition(pivot);
   }

   @Redirect(
      method = {"alignWithEntity(F)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"
      )
   )
   private float blockclover$shoulderZoom(Camera camera, float cameraDist) {
      return CloverShoulderCamera.applies(this.entity) ? cameraDist : this.getMaxZoom(cameraDist);
   }

   @Redirect(
      method = {"alignWithEntity(F)V"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/Camera;move(FFF)V",
         ordinal = 0
      )
   )
   private void blockclover$shoulderBoom(Camera camera, float forwards, float up, float right, float partialTick) {
      if (CloverShoulderCamera.qaDefenderShoulder(this.entity)) {
         this.setRotation(camera.yRot(), 23.0F, 0.0F);
         this.move(-4.5F, 0.0F, -1.5F);
      } else if (this.entity instanceof Player player && CloverShoulderCamera.applies(player)) {
         double zoom = CloverTaskCamera.easedZoom(player);
         Vec3 eye = this.position();
         Vec3 shoulder = CloverFollowCamera.solve(player, eye, camera.forwardVector(), camera.upVector(), camera.leftVector(), -forwards);
         Vec3 placed = zoom > 0.0 ? shoulder.lerp(eye, zoom) : shoulder;
         if (zoom > 0.0) {
            CloverFollowCamera.overrideSolved(placed);
         }

         this.setPosition(placed);
         float lensPitch = CloverCameraMath.lensPitch(camera.xRot(), CloverClientConfig.cameraHeight() * (1.0 - zoom));
         if (lensPitch != camera.xRot()) {
            this.setRotation(camera.yRot(), lensPitch, camera.getRoll());
         }
      } else if (this.entity instanceof Player player && CloverTaskCamera.transitioning(player)) {
         double scale = 1.0 - CloverTaskCamera.easedZoom(player);
         this.move((float)(forwards * scale), up, right);
      } else {
         this.move(forwards, up, right);
      }
   }
}
