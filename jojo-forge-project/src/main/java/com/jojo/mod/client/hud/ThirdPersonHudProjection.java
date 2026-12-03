package com.jojo.mod.client.hud;

import com.jojo.mod.client.camera.CombatShoulderCamera;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

final class ThirdPersonHudProjection {
   private ThirdPersonHudProjection() {
   }

   static boolean isAvailable(Minecraft minecraft) {
      return minecraft.player != null
         && minecraft.level != null
         && !minecraft.options.hideGui
         && (CombatShoulderCamera.isActive() || minecraft.options.getCameraType() != CameraType.FIRST_PERSON);
   }

   static ThirdPersonHudProjection.ScreenPoint projectEntity(Minecraft minecraft, Entity entity, double heightOffset, float partialTick) {
      if (isAvailable(minecraft) && entity != null) {
         Vec3 position = new Vec3(
            Mth.lerp((double)partialTick, entity.xOld, entity.getX()),
            Mth.lerp((double)partialTick, entity.yOld, entity.getY()) + heightOffset,
            Mth.lerp((double)partialTick, entity.zOld, entity.getZ())
         );
         ThirdPersonHudProjection.ScreenPoint projected = project(minecraft, position);
         if (projected != null) {
            return projected;
         } else {
            return entity == minecraft.player ? fallbackLocalPlayerPoint(minecraft, heightOffset) : null;
         }
      } else {
         return null;
      }
   }

   private static ThirdPersonHudProjection.ScreenPoint project(Minecraft minecraft, Vec3 worldPosition) {
      Camera camera = minecraft.gameRenderer.getMainCamera();
      Vec3 relative = worldPosition.subtract(camera.getPosition());
      Vec3 forward = Vec3.directionFromRotation(camera.getXRot(), camera.getYRot()).normalize();
      Vec3 right = Vec3.directionFromRotation(0.0F, camera.getYRot() + 90.0F).normalize();
      Vec3 up = right.cross(forward).normalize();
      double depth = relative.dot(forward);
      if (depth <= 0.05) {
         return null;
      } else {
         double viewX = relative.dot(right);
         double viewY = relative.dot(up);
         float width = (float)minecraft.getWindow().getGuiScaledWidth();
         float height = (float)minecraft.getWindow().getGuiScaledHeight();
         float aspect = width / Math.max(1.0F, height);
         float tangent = (float)Math.tan(Math.toRadians((double)((Integer)minecraft.options.fov().get()).intValue()) * 0.5);
         if (tangent <= 1.0E-4F) {
            return null;
         } else {
            float ndcX = (float)(viewX / (depth * (double)tangent * (double)aspect));
            float ndcY = (float)(viewY / (depth * (double)tangent));
            return Float.isFinite(ndcX) && Float.isFinite(ndcY) && !(Math.abs(ndcX) > 1.35F) && !(Math.abs(ndcY) > 1.35F)
               ? new ThirdPersonHudProjection.ScreenPoint(Math.round((ndcX * 0.5F + 0.5F) * width), Math.round((0.5F - ndcY * 0.5F) * height), (float)depth)
               : null;
         }
      }
   }

   private static ThirdPersonHudProjection.ScreenPoint fallbackLocalPlayerPoint(Minecraft minecraft, double heightOffset) {
      int width = minecraft.getWindow().getGuiScaledWidth();
      int height = minecraft.getWindow().getGuiScaledHeight();
      int horizontalOffset = 0;
      if (CombatShoulderCamera.isActive()) {
         horizontalOffset = CombatShoulderCamera.isCameraOnRightShoulder() ? -38 : 38;
      }

      double playerHeight = Math.max(0.1, (double)minecraft.player.getBbHeight());
      double normalizedHeight = heightOffset / playerHeight;
      int verticalOffset = Mth.clamp((int)Math.round((0.9 - normalizedHeight) * 50.0), -24, 30);
      return new ThirdPersonHudProjection.ScreenPoint(width / 2 + horizontalOffset, height / 2 + verticalOffset, 3.5F);
   }

   static record ScreenPoint(int x, int y, float depth) {
   }
}
