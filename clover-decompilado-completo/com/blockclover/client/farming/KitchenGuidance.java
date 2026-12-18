package com.blockclover.client.farming;

import com.blockclover.client.farming.kitchen.KitchenCooks;
import com.blockclover.client.magic.book.CloverBookViewProjection;
import com.blockclover.client.quest.QuestHud;
import com.blockclover.farming.kitchen.KitchenParts;
import com.blockclover.farming.kitchen.KitchenPlan;
import com.blockclover.network.KitchenCookPayload;
import com.blockclover.worldgen.HageWorld;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

public final class KitchenGuidance {
   private static final Matrix4f FALLBACK_VIEW = new Matrix4f();
   private static final Vector4f CLIP = new Vector4f();

   private KitchenGuidance() {
   }

   @Nullable
   public static KitchenGuidance.Guide current(Minecraft mc, int guiWidth, int guiHeight, int inset) {
      KitchenCookPayload cook = KitchenCooks.own();
      if (cook != null && mc.level != null && mc.level.dimension() == HageWorld.LEVEL && guiWidth > 0 && guiHeight > 0) {
         KitchenPlan plan = KitchenPlan.plans().get(cook.recipe());
         int index = cook.index();
         if (plan != null && index >= 0 && index < plan.steps().size()) {
            KitchenPlan.KitchenStep step = plan.steps().get(index);
            KitchenParts.Part part = KitchenParts.PARTS.get(step.part());
            Camera camera = mc.gameRenderer.mainCamera();
            if (part != null && camera.isInitialized()) {
               Vec3 world = part.box().getCenter();
               Vec3 offset = world.subtract(camera.position());
               if (!QuestHud.worldToClip(world.x, world.y, world.z, CLIP)) {
                  CLIP.set((float)offset.x, (float)offset.y, (float)offset.z, 1.0F);
                  CLIP.mul(camera.getViewRotationMatrix(FALLBACK_VIEW)).mul(CloverBookViewProjection.worldProjection());
               }

               float cx = guiWidth * 0.5F;
               float cy = guiHeight * 0.5F;
               float margin = Math.clamp((float)inset, 0.0F, Math.min(cx, cy));
               float roomX = cx - margin;
               float roomY = cy - margin;
               float dx = CLIP.x * cx;
               float dy = -CLIP.y * cy;
               KitchenGuidance.Placement placement;
               if (CLIP.w > 0.0F) {
                  if (Math.abs(dx) <= roomX * CLIP.w && Math.abs(dy) <= roomY * CLIP.w) {
                     float length = (float)Math.hypot(dx, dy);
                     return new KitchenGuidance.Guide(
                        index,
                        step,
                        world,
                        KitchenGuidance.Placement.ON_SCREEN,
                        cx + dx / CLIP.w,
                        cy + dy / CLIP.w,
                        length > 0.0F ? dx / length : 0.0F,
                        length > 0.0F ? dy / length : 0.0F
                     );
                  }

                  placement = KitchenGuidance.Placement.EDGE;
               } else {
                  double yaw = Math.toDegrees(Math.atan2(-offset.x, offset.z));
                  dx = (float)Mth.wrapDegrees(yaw - camera.yRot());
                  if (Math.abs(dx) > 179.999F) {
                     dx = 180.0F;
                  }

                  double pitch = Math.toDegrees(Math.atan2(-offset.y, offset.horizontalDistance()));
                  dy = (float)(pitch - camera.xRot());
                  placement = KitchenGuidance.Placement.BEHIND;
               }

               float length = (float)Math.hypot(dx, dy);
               if (length == 0.0F) {
                  dx = 1.0F;
                  length = 1.0F;
               }

               dx /= length;
               dy /= length;
               float distanceX = dx == 0.0F ? Float.POSITIVE_INFINITY : roomX / Math.abs(dx);
               float distanceY = dy == 0.0F ? Float.POSITIVE_INFINITY : roomY / Math.abs(dy);
               float distance = Math.min(distanceX, distanceY);
               return new KitchenGuidance.Guide(index, step, world, placement, cx + dx * distance, cy + dy * distance, dx, dy);
            } else {
               return null;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   public record Guide(int index, KitchenPlan.KitchenStep step, Vec3 world, KitchenGuidance.Placement placement, float x, float y, float dx, float dy) {
      public String part() {
         return this.step.part();
      }
   }

   public static enum Placement {
      ON_SCREEN,
      EDGE,
      BEHIND;
   }
}
