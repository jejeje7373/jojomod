package com.blockclover.client.camera;

import com.blockclover.BlockClover;
import com.blockclover.client.config.CloverClientConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

final class CloverCrosshair {
   private static final Identifier AIM = BlockClover.id("textures/gui/crosshair/aim.png");
   private static final int AIM_SIZE = 15;

   private CloverCrosshair() {
   }

   static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != null && !player.isSpectator()) {
         boolean task = CloverTaskCamera.showsTaskCrosshair(player);
         if (!task) {
            if (!CloverShoulderCamera.applies(player)) {
               return;
            }

            Camera camera = mc.gameRenderer.mainCamera();
            if (!CloverFollowCamera.owns(camera)) {
               return;
            }
         }

         drawAt(g, g.guiWidth() / 2, g.guiHeight() / 2, CloverClientConfig.crosshairSize());
      }
   }

   static void drawAt(GuiGraphicsExtractor g, int cx, int cy, int percent) {
      int guiScale = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
      int width = CloverCameraMath.crosshairPixels(guiScale, percent);
      g.pose().pushMatrix();
      float inset = (float)((width - 1) / 2) / guiScale;
      g.pose().translate(cx - inset, cy - inset);
      g.pose().scale(width / 15.0F / guiScale);
      g.blit(RenderPipelines.GUI_TEXTURED, AIM, 0, 0, 0.0F, 0.0F, 15, 15, 15, 15);
      g.pose().popMatrix();
   }
}
