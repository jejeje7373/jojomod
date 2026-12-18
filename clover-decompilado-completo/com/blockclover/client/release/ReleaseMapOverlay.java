package com.blockclover.client.release;

import com.blockclover.release.ReleaseMapMask;
import com.blockclover.release.ReleaseRoadmap;
import com.blockclover.worldgen.HageWorld;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Matrix4f;

public final class ReleaseMapOverlay {
   private static final int UNCHARTED = -15657443;

   private ReleaseMapOverlay() {
   }

   public static boolean inHage() {
      ClientLevel level = Minecraft.getInstance().level;
      return level != null && level.dimension() == HageWorld.LEVEL && !ClientReleaseGate.bypass();
   }

   public static void fullscreen(GuiGraphicsExtractor gui, double cameraX, double cameraZ, double zoom, double guiScale) {
      if (!ClientReleaseGate.bypass() && !(zoom <= 0.0) && !(guiScale <= 0.0)) {
         Window window = Minecraft.getInstance().getWindow();
         int cx = window.getWidth() / 2;
         int cz = window.getHeight() / 2;
         double west = cameraX - cx / zoom;
         double north = cameraZ - cz / zoom;
         double east = cameraX + (window.getWidth() - cx) / zoom;
         double south = cameraZ + (window.getHeight() - cz) / zoom;
         gui.pose().pushMatrix();
         gui.pose().scale((float)(1.0 / guiScale), (float)(1.0 / guiScale));
         ReleaseMapMask.outside(
            ClientReleaseGate.areas(),
            west,
            north,
            east,
            south,
            (x, z, x2, z2) -> gui.fill(
               (int)Math.floor(cx + (x - cameraX) * zoom),
               (int)Math.floor(cz + (z - cameraZ) * zoom),
               (int)Math.ceil(cx + (x2 - cameraX) * zoom),
               (int)Math.ceil(cz + (z2 - cameraZ) * zoom),
               -15657443
            )
         );
         gui.pose().popMatrix();
      }
   }

   public static void minimap(PoseStack pose, VertexConsumer overlay, int cx, int cz, double radius) {
      if (!ClientReleaseGate.bypass()) {
         double r = Math.ceil(radius) + 2.0;
         List<ReleaseRoadmap.Area> areas = ClientReleaseGate.areas();
         if (!ReleaseRoadmap.covers(areas, cx - r, cz - r, cx + r, cz + r)) {
            Matrix4f matrix = pose.last().pose();
            ReleaseMapMask.outside(areas, cx - r, cz - r, cx + r, cz + r, (x, z, x2, z2) -> {
               float w = (float)(x - cx);
               float n = (float)(z - cz);
               float e = (float)(x2 - cx);
               float s = (float)(z2 - cz);
               overlay.addVertex(matrix, w, s, 0.0F).setColor(-15657443);
               overlay.addVertex(matrix, e, s, 0.0F).setColor(-15657443);
               overlay.addVertex(matrix, e, n, 0.0F).setColor(-15657443);
               overlay.addVertex(matrix, w, n, 0.0F).setColor(-15657443);
            });
         }
      }
   }

   public static boolean hidden(Object waypoint) {
      return waypoint instanceof ReleaseMapOverlay.SavedPoint point && inHage() && !ClientReleaseGate.allows(point.getX() + 0.5, point.getZ() + 0.5);
   }

   public interface SavedPoint {
      int getX();

      int getZ();
   }

   public interface WaypointReader {
      double getRenderX(Object var1, Object var2, float var3);

      double getRenderZ(Object var1, Object var2, float var3);
   }
}
