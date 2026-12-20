package com.jojo.mod.client.hud;

import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.client.effect.TuskNativeArmState;
import com.jojo.mod.client.stand.TuskClientData;
import com.jojo.mod.client.vampire.VampireClientData;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

/**
 * Contador HUD compacto con forma de bala (6x12 px, 2 px de separacion, sin marcos pesados)
 * debajo del panel de habilidades derecho. Muestra las unas listas (brillantes) y las
 * gastadas/recargando rellenandose verticalmente segun el progreso de regeneracion.
 */
@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.MOD,
   value = {Dist.CLIENT}
)
public final class TuskNailBulletsHudOverlay {
   private static final int BULLET_W = 6;
   private static final int BULLET_H = 12;
   private static final int BULLET_GAP = 2;
   private static final int HAND_GAP = 4;

   private TuskNailBulletsHudOverlay() {
   }

   @SubscribeEvent
   public static void onRegisterGuiOverlays(RegisterGuiOverlaysEvent event) {
      event.registerAboveAll("tusk_nail_bullets", TuskNailBulletsHudOverlay::render);
   }

   private static void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int screenWidth, int screenHeight) {
      if (RaceCinematicClientState.isActive()) {
         return;
      }
      Minecraft mc = Minecraft.getInstance();
      if (mc == null || mc.player == null || mc.level == null || mc.options.hideGui) {
         return;
      }

      float tuskProgress = TuskNativeArmState.getVisualProgress(mc.player, partialTick);
      float cutsceneProgress = VampireClientData.getCutsceneSkillHudProgress(partialTick);
      float alphaMul = Mth.clamp(tuskProgress * cutsceneProgress, 0.0F, 1.0F);
      if (alphaMul <= 0.01F) {
         return;
      }

      int slotCount = JCraftHudBridge.isJCraftHudActive() ? JCraftHudBridge.getSlots().length : TuskHudSlot.orderedValues().length;
      int totalSlotHeight = slotCount * 17 + Math.max(0, slotCount - 1) * 4;
      int startY = Mth.clamp(screenHeight / 2 - totalSlotHeight / 2 + 28, 12, Math.max(12, screenHeight - totalSlotHeight - 12));

      int totalWidth = 10 * BULLET_W + 8 * BULLET_GAP + HAND_GAP;
      int rowX = screenWidth - 18 - totalWidth - 4;
      int rowY = Math.min(screenHeight - BULLET_H - 6, startY + totalSlotHeight + 26);

      int rightNails = Mth.clamp(TuskClientData.getRightNails(), 0, 5);
      int leftNails = Mth.clamp(TuskClientData.getLeftNails(), 0, 5);
      float rightRegen = TuskClientData.getRightRegenProgress(partialTick);
      float leftRegen = TuskClientData.getLeftRegenProgress(partialTick);
      boolean goldPalette = TuskClientData.getCurrentAct() >= 2;

      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableDepthTest();
      RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      try {
         // 5 balas de la mano derecha (izquierda del grupo)
         for (int i = 0; i < 5; i++) {
            int bx = rowX + i * (BULLET_W + BULLET_GAP);
            boolean ready = i < rightNails;
            float fill = ready ? 1.0F : (i == rightNails ? rightRegen : 0.0F);
            drawBulletIcon(graphics, bx, rowY, ready, fill, goldPalette, alphaMul);
         }

         // 5 balas de la mano izquierda (derecha del grupo)
         int leftStartX = rowX + 5 * BULLET_W + 4 * BULLET_GAP + HAND_GAP;
         for (int i = 0; i < 5; i++) {
            int bx = leftStartX + i * (BULLET_W + BULLET_GAP);
            boolean ready = i < leftNails;
            float fill = ready ? 1.0F : (i == leftNails ? leftRegen : 0.0F);
            drawBulletIcon(graphics, bx, rowY, ready, fill, goldPalette, alphaMul);
         }
      } finally {
         RenderSystem.enableDepthTest();
         RenderSystem.disableBlend();
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      }
   }

   private static void drawBulletIcon(
      GuiGraphics graphics, int x, int y, boolean ready, float fillProgress, boolean goldPalette, float alphaMul
   ) {
      int emptyFill = argb(scaleAlpha(108, alphaMul), 12, 16, 26);
      int emptyRim = goldPalette
         ? argb(scaleAlpha(88, alphaMul), 170, 128, 36)
         : argb(scaleAlpha(88, alphaMul), 24, 126, 196);

      int tipColor = argb(scaleAlpha(250, alphaMul), 255, 255, 255);
      int highlightColor = goldPalette
         ? argb(scaleAlpha(245, alphaMul), 255, 245, 175)
         : argb(scaleAlpha(245, alphaMul), 165, 245, 255);
      int bodyColor = goldPalette
         ? argb(scaleAlpha(235, alphaMul), 255, 206, 52)
         : argb(scaleAlpha(235, alphaMul), 0, 191, 255);
      int shadeColor = goldPalette
         ? argb(scaleAlpha(225, alphaMul), 205, 134, 8)
         : argb(scaleAlpha(225, alphaMul), 0, 102, 224);

      int fillRows = ready ? BULLET_H : Mth.clamp(Math.round(Mth.clamp(fillProgress, 0.0F, 1.0F) * (float)BULLET_H), 0, BULLET_H);
      int fillStartRow = BULLET_H - fillRows;

      for (int row = 0; row < BULLET_H; row++) {
         int leftPad = bulletLeftPad(row);
         int rightPad = bulletRightPad(row);
         int rx0 = x + leftPad;
         int rx1 = x + BULLET_W - rightPad;
         int ry = y + row;

         if (ready || row >= fillStartRow) {
            int rowCol;
            if (!ready && row == fillStartRow && fillRows > 0 && fillRows < BULLET_H) {
               rowCol = tipColor;
            } else if (row <= 1) {
               rowCol = ready ? tipColor : highlightColor;
            } else if (row <= 3) {
               rowCol = highlightColor;
            } else if (row >= 10) {
               rowCol = shadeColor;
            } else {
               rowCol = bodyColor;
            }
            graphics.fill(rx0, ry, rx1, ry + 1, rowCol);
            // Brillo especular izquierdo sutil para dar volumen cilindrico a la bala
            if (row >= 3 && row <= 9 && rx1 - rx0 >= 4) {
               graphics.fill(rx0 + 1, ry, rx0 + 2, ry + 1, highlightColor);
            }
            if (!ready) {
               // Relleno de recarga ligeramente mas tenue que una bala lista
               graphics.fill(rx0, ry, rx1, ry + 1, argb(scaleAlpha(45, alphaMul), 12, 16, 26));
            }
         } else {
            graphics.fill(rx0, ry, rx1, ry + 1, emptyFill);
            if (row == 0 || row == BULLET_H - 1) {
               graphics.fill(rx0, ry, rx1, ry + 1, emptyRim);
            } else {
               graphics.fill(rx0, ry, rx0 + 1, ry + 1, emptyRim);
               graphics.fill(rx1 - 1, ry, rx1, ry + 1, emptyRim);
            }
         }
      }
   }

   private static int bulletLeftPad(int row) {
      if (row <= 1) {
         return 2;
      }
      if (row <= 3 || row == BULLET_H - 1) {
         return 1;
      }
      return 0;
   }

   private static int bulletRightPad(int row) {
      if (row <= 1) {
         return 2;
      }
      if (row <= 3 || row == BULLET_H - 1) {
         return 1;
      }
      return 0;
   }

   private static int scaleAlpha(int baseAlpha, float alphaMul) {
      return Mth.clamp(Math.round((float)baseAlpha * Mth.clamp(alphaMul, 0.0F, 1.0F)), 0, 255);
   }

   private static int argb(int a, int r, int g, int b) {
      return (a & 0xFF) << 24 | (r & 0xFF) << 16 | (g & 0xFF) << 8 | b & 0xFF;
   }
}
