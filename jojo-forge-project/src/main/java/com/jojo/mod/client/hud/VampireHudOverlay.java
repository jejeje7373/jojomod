package com.jojo.mod.client.hud;

import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.client.spin.SpinClientData;
import com.jojo.mod.client.stand.StandClientState;
import com.jojo.mod.client.stand.TheWorldClientData;
import com.jojo.mod.client.stand.TuskClientData;
import com.jojo.mod.client.vampire.VampireClientData;
import com.jojo.mod.stand.entity.TuskStandEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent.Post;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class VampireHudOverlay {
   private static final int SLOT_WIDTH = 104;
   private static final int SLOT_HEIGHT = 17;
   private static final int SLOT_GAP = 4;
   private static final int SLOT_SLANT = 10;
   private static final int RIGHT_MARGIN = 18;
   private static final int KEY_COLUMN_WIDTH = 23;
   private static final int ICON_SIZE = 9;
   private static final int SLOT_BACKGROUND_ALPHA = 108;
   private static final int SLOT_BORDER_ALPHA = 156;
   private static final int SLOT_GLOW_ALPHA = 48;
   private static final int TEXT_ALPHA = 238;
   private static final int MUTED_ALPHA = 112;
   private static final int COOLDOWN_DARK_ALPHA = 126;
   private static final int COOLDOWN_PROGRESS_ALPHA = 62;
   private static final int COOLDOWN_EDGE_ALPHA = 188;
   private static final float PRESS_SCALE_X = 0.045F;
   private static final float PRESS_SCALE_Y = 0.155F;
   private static final float PRESS_SHIFT_X = 2.2F;
   private static final int PRESS_FLASH_ALPHA = 112;
   private static final int KEY_HOLD_WHITE_ALPHA = 148;
   private static final int KEY_HOLD_BORDER_ALPHA = 236;

   private VampireHudOverlay() {
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void onRenderGuiPost(Post event) {
      if (RaceCinematicClientState.isActive()) {
         return;
      }
      Minecraft minecraft = Minecraft.getInstance();
      if (minecraft.player != null && minecraft.level != null && !minecraft.options.hideGui) {
         float partialTick = event.getPartialTick();
         CombatHudClientState.Frame frame = CombatHudClientState.getFrame(partialTick);
         if (frame.shouldRender()) {
            float cutsceneProgress = VampireClientData.getCutsceneSkillHudProgress(partialTick);
            GuiGraphics graphics = event.getGuiGraphics();
            int width = minecraft.getWindow().getGuiScaledWidth();
            int height = minecraft.getWindow().getGuiScaledHeight();
            minecraft.getMainRenderTarget().bindWrite(true);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableDepthTest();
            renderSkillPanel(minecraft, graphics, width, height, frame, cutsceneProgress, partialTick);
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
         }
      }
   }

   private static void renderSkillPanel(
      Minecraft minecraft, GuiGraphics graphics, int width, int height, CombatHudClientState.Frame frame, float cutsceneProgress, float partialTick
   ) {
      CombatHudSlot[] slots = (CombatHudSlot[])(switch (frame.panel()) {
         case STAND -> isLocalTusk() ? TuskHudSlot.orderedValues() : StandHudSlot.values();
         case SPIN -> SpinHudSlot.values();
         case VAMPIRE -> VampireHudSlot.values();
         default -> new CombatHudSlot[0];
      });
      if (JCraftHudBridge.isJCraftHudActive()) {
         slots = JCraftHudBridge.getSlots();
      }

      float progress = frame.panelProgress();
      int totalSlotHeight = slots.length * 17 + (slots.length - 1) * 4;
      int startY = Mth.clamp(height / 2 - totalSlotHeight / 2 + 28, 12, Math.max(12, height - totalSlotHeight - 12));
      int baseX = width - 18 - 104;
      int offscreenX = width + 104 + 10 + 18;
      float handoffMaxShiftX = 70.0F;
      int handoffOffsetX = Math.round(handoffMaxShiftX * frame.horizontalOffset());
      int alphaScale = Math.round(progress * 255.0F);

      for (int i = 0; i < slots.length; i++) {
         int baseY = startY + i * 21;
         float slotProgress = getRightSlideSlotProgress(progress, i, slots.length);
         if (!(slotProgress <= 0.01F)) {
            int normalX = Math.round(Mth.lerp(slotProgress, (float)offscreenX, (float)baseX));
            int x = Math.round(Mth.lerp(cutsceneProgress, (float)offscreenX, (float)(normalX + handoffOffsetX)));
            int slotAlphaScale = Math.round((float)alphaScale * slotProgress * cutsceneProgress);
            if (slotAlphaScale > 1 || !(cutsceneProgress <= 0.01F)) {
               renderSkillSlot(minecraft, graphics, slots[i], i, x, baseY, slotAlphaScale, partialTick, frame.panel());
            }
         }
      }

      if (frame.panel() == CombatHudClientState.Panel.STAND && isLocalTusk()) {
         int indicatorNormalX = baseX + handoffOffsetX + 7;
         int indicatorOffscreenX = offscreenX + 7;
         int indicatorX = Math.round(Mth.lerp(cutsceneProgress, (float)indicatorOffscreenX, (float)indicatorNormalX));
         int indicatorY = startY + totalSlotHeight + 7;
         int indicatorAlphaScale = Math.round((float)alphaScale * cutsceneProgress);
         if (indicatorAlphaScale > 1 || cutsceneProgress > 0.01F) {
            renderTuskActIndicator(graphics, minecraft, indicatorX, indicatorY, indicatorAlphaScale);
         }
      }
   }

   private static float getRightSlideSlotProgress(float panelProgress, int index, int slotCount) {
      int bottomOrder = slotCount - 1 - index;
      float delay = (float)bottomOrder * 0.055F;
      float available = Math.max(0.001F, 1.0F - delay);
      float raw = Mth.clamp((panelProgress - delay) / available, 0.0F, 1.0F);
      return easeOutCubic(raw);
   }

   private static float easeOutCubic(float value) {
      float inverted = 1.0F - Mth.clamp(value, 0.0F, 1.0F);
      return 1.0F - inverted * inverted * inverted;
   }

   private static void renderSkillSlot(
      Minecraft minecraft,
      GuiGraphics graphics,
      CombatHudSlot slot,
      int index,
      int x,
      int y,
      int alphaScale,
      float partialTick,
      CombatHudClientState.Panel panel
   ) {
      int slotIndex = slot.slotIndex();

      float pressPhase = switch (panel) {
         case STAND -> isLocalTusk() ? TuskClientData.getPressPhase(slotIndex, partialTick) : TheWorldClientData.getPressPhase(slotIndex, partialTick);
         case SPIN -> SpinClientData.getPressPhase(slotIndex, partialTick);
         case VAMPIRE -> VampireClientData.getSkillPressPhase(slotIndex, partialTick);
         default -> -1.0F;
      };
      if (JCraftHudBridge.isJCraftHudActive()) {
         pressPhase = JCraftHudBridge.getPressPhase(slotIndex, partialTick);
      }

      float pressStrength = pressPhase < 0.0F ? 0.0F : (float)Math.sin(3.141592653589793 * (double)Mth.clamp(pressPhase, 0.0F, 1.0F));
      float pressFlash = pressPhase < 0.0F ? 0.0F : square(1.0F - Mth.clamp(pressPhase, 0.0F, 1.0F));
      boolean keyHeld = slot.isKeyDown();
      float visualPressStrength = keyHeld ? 1.0F : pressStrength;
      float centerX = (float)x + 52.0F;
      float centerY = (float)y + 8.5F;
      float scaleX = 1.0F - 0.045F * visualPressStrength;
      float scaleY = 1.0F - 0.155F * visualPressStrength;
      float shiftX = 2.2F * visualPressStrength;
      graphics.pose().pushPose();
      graphics.pose().translate(centerX + shiftX, centerY, 0.0F);
      graphics.pose().scale(scaleX, scaleY, 1.0F);
      graphics.pose().translate(-centerX, -centerY, 0.0F);
      renderSkillSlotContents(minecraft, graphics, slot, index, x, y, alphaScale, partialTick, pressFlash, keyHeld, panel);
      graphics.pose().popPose();
   }

   private static void renderSkillSlotContents(
      Minecraft minecraft,
      GuiGraphics graphics,
      CombatHudSlot slot,
      int index,
      int x,
      int y,
      int alphaScale,
      float partialTick,
      float pressFlash,
      boolean keyHeld,
      CombatHudClientState.Panel panel
   ) {
      int slotIndex = slot.slotIndex();

      float remainingTicks = switch (panel) {
         case STAND -> isLocalTusk()
         ? TuskClientData.getCooldownRemainingTicks(slotIndex, partialTick)
         : TheWorldClientData.getCooldownRemainingTicks(slotIndex, partialTick);
         case SPIN -> SpinClientData.getCooldownRemainingTicks(slotIndex, partialTick);
         case VAMPIRE -> VampireClientData.getSkillCooldownRemainingTicks(slotIndex, partialTick);
         default -> 0.0F;
      };
      if (JCraftHudBridge.isJCraftHudActive()) {
         remainingTicks = JCraftHudBridge.getCooldownRemainingTicks(slotIndex, partialTick);
      }

      boolean coolingDown = remainingTicks > 0.01F;

      float cooldownProgress = switch (panel) {
         case STAND -> isLocalTusk()
         ? TuskClientData.getCooldownProgress(slotIndex, partialTick)
         : TheWorldClientData.getCooldownProgress(slotIndex, partialTick);
         case SPIN -> SpinClientData.getCooldownProgress(slotIndex, partialTick);
         case VAMPIRE -> VampireClientData.getSkillCooldownProgress(slotIndex, partialTick);
         default -> 1.0F;
      };
      if (JCraftHudBridge.isJCraftHudActive()) {
         cooldownProgress = JCraftHudBridge.getCooldownProgress(slotIndex, partialTick);
      }

      String cooldownText = coolingDown ? formatCooldown(remainingTicks) : "";
      int cooldownTextWidth = coolingDown ? minecraft.font.width(cooldownText) : 0;
      int bgAlpha = scaleAlpha(108, alphaScale);
      int borderAlpha = scaleAlpha(index == 0 ? 214 : 156, alphaScale);
      int glowAlpha = scaleAlpha(index == 0 ? 96 : 48, alphaScale);
      int bg = argb(bgAlpha, 10, 10, 13);
      int border = argb(borderAlpha, 224, 224, 236);
      int innerBorder = argb(scaleAlpha(58, alphaScale), 255, 255, 255);
      int keyColor = argb(scaleAlpha(238, alphaScale), 238, 238, 244);
      int nameColor = argb(scaleAlpha(238, alphaScale), 238, 238, 238);
      int mutedColor = argb(scaleAlpha(112, alphaScale), 186, 186, 194);
      int glow = argb(glowAlpha, 235, 235, 244);
      drawSlantedRect(graphics, x - 3, y - 2, 109, 20, 10, glow, true);
      drawSlantedRect(graphics, x, y, 104, 17, 10, bg, true);
      drawSlantedRect(graphics, x, y, 104, 17, 10, border, false);
      drawSlantedRect(graphics, x + 2, y + 2, 100, 13, 7, innerBorder, false);
      int keyStartX = x + slantOffset(0, 17, 10) + 2;
      renderKeyText(minecraft, graphics, slot.keyLabel(), keyStartX, y + 2, 23, keyColor);
      int dividerX = x + 23 + 4;
      graphics.fill(dividerX, y + 3, dividerX + 1, y + 17 - 3, argb(scaleAlpha(64, alphaScale), 255, 255, 255));
      boolean iconDrawn = renderIconIfPresent(minecraft, graphics, slot.icon(), dividerX + 5, y + 4, alphaScale);
      String name = slot.displayName().getString();
      int nameX = iconDrawn ? dividerX + 5 + 9 + 4 : dividerX + 5;
      int nameY = y + 8 - 4;
      int nameMaxX = coolingDown ? x + 104 - 10 - cooldownTextWidth - 4 : x + 104 - 6;
      drawTrimmedString(minecraft, graphics, name, nameX, nameY, nameMaxX, nameColor, mutedColor);
      if (coolingDown) {
         renderCooldown(minecraft, graphics, x, y, alphaScale, cooldownProgress, cooldownText, cooldownTextWidth);
      }

      if (keyHeld) {
         drawSlantedRect(graphics, x + 1, y + 1, 102, 15, 9, argb(scaleAlpha(148, alphaScale), 255, 255, 255), true);
         drawSlantedRect(graphics, x, y, 104, 17, 10, argb(scaleAlpha(236, alphaScale), 255, 255, 255), false);
      }

      if (pressFlash > 0.001F) {
         int flashAlpha = scaleAlpha(Math.round(112.0F * pressFlash), alphaScale);
         drawSlantedRect(graphics, x + 1, y + 1, 102, 15, 9, argb(flashAlpha, 255, 255, 255), true);
         drawSlantedRect(graphics, x, y, 104, 17, 10, argb(scaleAlpha(Math.round(220.0F * pressFlash), alphaScale), 255, 255, 255), false);
      }
   }

   private static void renderCooldown(
      Minecraft minecraft, GuiGraphics graphics, int x, int y, int alphaScale, float progress, String cooldownText, int cooldownTextWidth
   ) {
      int innerX = x + 2;
      int innerY = y + 2;
      int innerWidth = 100;
      int innerHeight = 13;
      int innerSlant = 7;
      drawSlantedRect(graphics, innerX, innerY, innerWidth, innerHeight, innerSlant, argb(scaleAlpha(126, alphaScale), 0, 0, 0), true);
      drawSlantedProgressFill(graphics, innerX, innerY, innerWidth, innerHeight, innerSlant, progress, argb(scaleAlpha(62, alphaScale), 225, 228, 238));
      drawSlantedProgressEdge(graphics, innerX, innerY, innerWidth, innerHeight, innerSlant, progress, argb(scaleAlpha(188, alphaScale), 245, 246, 255));
      int textX = x + 104 - 7 - cooldownTextWidth;
      int textY = y + 8 - 4;
      graphics.drawString(minecraft.font, cooldownText, textX, textY, argb(scaleAlpha(246, alphaScale), 255, 255, 255), true);
   }

   private static String formatCooldown(float ticks) {
      float seconds = Math.max(0.0F, ticks / 20.0F);
      if (seconds >= 10.0F) {
         return (int)Math.ceil((double)seconds) + "s";
      } else {
         float roundedUp = (float)Math.ceil((double)(seconds * 10.0F)) / 10.0F;
         return String.format(Locale.ROOT, "%.1fs", roundedUp);
      }
   }

   private static float square(float value) {
      return value * value;
   }

   private static boolean renderIconIfPresent(Minecraft var0, GuiGraphics var1, ResourceLocation var2, int var3, int var4, int var5) {
      return JCraftHudBridge.renderIconIfPresent(var0, var1, var2, var3, var4, var5);
   }

   private static void renderKeyText(Minecraft minecraft, GuiGraphics graphics, String key, int x, int y, int maxWidth, int color) {
      String normalized = normalizeKeyLabel(key);
      int textWidth = minecraft.font.width(normalized);
      float scale = textWidth > maxWidth ? Math.max(0.62F, (float)maxWidth / (float)textWidth) : 1.0F;
      graphics.pose().pushPose();
      graphics.pose().translate((float)x, (float)y, 0.0F);
      graphics.pose().scale(1.22F * scale, 1.22F * scale, 1.0F);
      graphics.drawString(minecraft.font, normalized, 0, 0, color, true);
      graphics.pose().popPose();
   }

   private static String normalizeKeyLabel(String key) {
      return key != null && !key.isBlank()
         ? key.replace("Left Button", "LMB")
            .replace("Right Button", "RMB")
            .replace("Middle Button", "MMB")
            .replace("key.keyboard.", "")
            .replace("key.mouse.", "")
            .toUpperCase()
         : "?";
   }

   private static void drawTrimmedString(Minecraft minecraft, GuiGraphics graphics, String text, int x, int y, int maxX, int color, int fallbackColor) {
      if (text != null && !text.isBlank()) {
         int maxWidth = Math.max(5, maxX - x);
         if (maxWidth > minecraft.font.width("...")) {
            String output = minecraft.font.plainSubstrByWidth(text, maxWidth);
            if (!output.equals(text) && output.length() > 1) {
               output = minecraft.font.plainSubstrByWidth(text, maxWidth - minecraft.font.width("...")) + "...";
            }

            graphics.drawString(minecraft.font, output, x, y, color, true);
         }
      } else {
         graphics.drawString(minecraft.font, "-", x, y, fallbackColor, true);
      }
   }

   private static void drawSlantedRect(GuiGraphics graphics, int x, int y, int width, int height, int slant, int color, boolean filled) {
      if (filled) {
         for (int row = 0; row < height; row++) {
            int offset = slantOffset(row, height, slant);
            graphics.fill(x + offset, y + row, x + offset + width, y + row + 1, color);
         }
      } else {
         int thickness = 1;

         for (int row = 0; row < height; row++) {
            int offset = slantOffset(row, height, slant);
            if (row >= thickness && row < height - thickness) {
               graphics.fill(x + offset, y + row, x + offset + thickness, y + row + 1, color);
               graphics.fill(x + offset + width - thickness, y + row, x + offset + width, y + row + 1, color);
            } else {
               graphics.fill(x + offset, y + row, x + offset + width, y + row + 1, color);
            }
         }
      }
   }

   private static void drawSlantedProgressFill(GuiGraphics graphics, int x, int y, int width, int height, int slant, float progress, int color) {
      int fillWidth = Mth.clamp(Math.round((float)width * Mth.clamp(progress, 0.0F, 1.0F)), 0, width);
      if (fillWidth > 0) {
         for (int row = 0; row < height; row++) {
            int offset = slantOffset(row, height, slant);
            graphics.fill(x + offset, y + row, x + offset + fillWidth, y + row + 1, color);
         }
      }
   }

   private static void drawSlantedProgressEdge(GuiGraphics graphics, int x, int y, int width, int height, int slant, float progress, int color) {
      int edge = Mth.clamp(Math.round((float)width * Mth.clamp(progress, 0.0F, 1.0F)), 0, width);
      if (edge > 0 && edge < width) {
         for (int row = 0; row < height; row++) {
            int offset = slantOffset(row, height, slant);
            graphics.fill(x + offset + edge - 1, y + row, x + offset + edge, y + row + 1, color);
         }
      }
   }

   private static int slantOffset(int row, int height, int slant) {
      return height <= 1 ? slant : Math.round((float)slant * (1.0F - (float)row / (float)(height - 1)));
   }

   private static int scaleAlpha(int alpha, int alphaScale) {
      return Mth.clamp(alpha * alphaScale / 255, 0, 255);
   }

   private static int argb(int alpha, int red, int green, int blue) {
      return (alpha & 0xFF) << 24 | (red & 0xFF) << 16 | (green & 0xFF) << 8 | blue & 0xFF;
   }

   private static boolean isLocalTusk() {
      return StandClientState.getLocalStand() instanceof TuskStandEntity;
   }

   private static void renderTuskActIndicator(GuiGraphics graphics, Minecraft minecraft, int x, int y, int alphaScale) {
      int unlocked = TuskClientData.getUnlockedAct();
      int current = TuskClientData.getCurrentAct();

      for (int act = 1; act <= 4; act++) {
         int boxX = x + (act - 1) * 19;
         boolean available = act <= unlocked;
         boolean selected = act == current;
         int background = selected ? argb(scaleAlpha(210, alphaScale), 244, 151, 210) : argb(scaleAlpha(130, alphaScale), 16, 13, 22);
         int border = selected ? argb(scaleAlpha(245, alphaScale), 255, 234, 125) : argb(scaleAlpha(available ? 175 : 70, alphaScale), 225, 220, 235);
         graphics.fill(boxX, y, boxX + 15, y + 15, background);
         graphics.fill(boxX, y, boxX + 15, y + 1, border);
         graphics.fill(boxX, y + 14, boxX + 15, y + 15, border);
         graphics.fill(boxX, y, boxX + 1, y + 15, border);
         graphics.fill(boxX + 14, y, boxX + 15, y + 15, border);
         graphics.drawCenteredString(
            minecraft.font,
            Integer.toString(act),
            boxX + 7,
            y + 3,
            available ? argb(scaleAlpha(245, alphaScale), 255, 255, 255) : argb(scaleAlpha(85, alphaScale), 170, 170, 178)
         );
      }
   }
}
