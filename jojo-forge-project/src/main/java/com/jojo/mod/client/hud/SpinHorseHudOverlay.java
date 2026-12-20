package com.jojo.mod.client.hud;

import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import com.jojo.mod.client.spin.SpinClientData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent.Post;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus;

@EventBusSubscriber(
   modid = "jojo",
   bus = Bus.FORGE,
   value = {Dist.CLIENT}
)
public final class SpinHorseHudOverlay {
   private static final int BAR_WIDTH = 2;
   private static final int BAR_HEIGHT = 48;
   private static final int BAR_TOTAL_WIDTH = 2;
   private static final int BAR_TOTAL_HEIGHT = 48;
   private static final int BAR_GAP = 2;
   private static final int BACKGROUND_COLOR = 2013265920;
   private static final int SPIN_HIDE_DELAY_TICKS = 40;
   private static final int SPIN_FADE_TICKS = 20;
   private static long spinEmptySinceGameTick = -9223372036854775808L;
   private static final int NORMAL_BOTTOM = -13779357;
   private static final int NORMAL_TOP = -3604648;
   private static final int GOLDEN_BOTTOM = -2050785;
   private static final int GOLDEN_TOP = -3958;
   private static final int COMPLETE_BOTTOM = -1542890;
   private static final int COMPLETE_TOP = -15268;

   private SpinHorseHudOverlay() {
   }

   @SubscribeEvent
   public static void onRenderGui(Post event) {
      if (RaceCinematicClientState.isActive()) {
         return;
      }
      Minecraft minecraft = Minecraft.getInstance();
      if (ThirdPersonHudProjection.isAvailable(minecraft) && SpinClientData.isSpinUser()) {
         boolean ridingHorse = minecraft.player.getVehicle() instanceof Horse;
         boolean spinUnlocked = SpinClientData.getCompletedLessons() >= 2;
         int gauge = Mth.clamp(SpinClientData.getSpinGauge(), 0, 1000);
         float spinVisibility = getSpinVisibility(minecraft, spinUnlocked, gauge, event.getPartialTick());
         boolean showSpin = spinUnlocked && spinVisibility > 0.001F;
         if (ridingHorse || showSpin) {
            ThirdPersonHudProjection.ScreenPoint torso = ThirdPersonHudProjection.projectEntity(
               minecraft, minecraft.player, (double)minecraft.player.getBbHeight() * 0.57, event.getPartialTick()
            );
            if (torso != null) {
               int barCount = (ridingHorse ? 1 : 0) + (showSpin ? 1 : 0);
               int totalWidth = barCount * 2 + Math.max(0, barCount - 1) * 2;
               int x = Mth.clamp(torso.x() + 22, 6, minecraft.getWindow().getGuiScaledWidth() - totalWidth - 7);
               int y = Mth.clamp(torso.y() - 24, 6, minecraft.getWindow().getGuiScaledHeight() - 48 - 7);
               GuiGraphics graphics = event.getGuiGraphics();
               int nextX = x;
               if (ridingHorse) {
                  drawStandardBar(graphics, x, y, (float)SpinClientData.getHorseStamina() / 1000.0F, -11548172, -721409);
                  nextX = x + 4;
               }

               if (showSpin) {
                  drawSpinBar(graphics, nextX, y, gauge, gauge >= 1000, spinVisibility);
               }
            }
         }
      } else {
         resetSpinVisibility();
      }
   }

   private static void drawStandardBar(GuiGraphics graphics, int x, int y, float fill, int bottomColor, int topColor) {
      drawBackground(graphics, x, y);
      drawGradientFill(graphics, x, y, fill, bottomColor, topColor, 1.0F);
   }

   private static void drawSpinBar(GuiGraphics graphics, int x, int y, int gauge, boolean completeGoldenRotation, float visibility) {
      drawBackground(graphics, x, y, visibility);
      float fill = (float)gauge / 1000.0F;
      int bottomColor;
      int topColor;
      if (completeGoldenRotation) {
         bottomColor = -1542890;
         topColor = -15268;
      } else if (gauge >= 900) {
         bottomColor = -2050785;
         topColor = -3958;
      } else {
         bottomColor = -13779357;
         topColor = -3604648;
      }

      drawGradientFill(graphics, x, y, fill, bottomColor, topColor, visibility);
      drawStageLine(graphics, x, y, 250, -385875969, visibility);
      drawStageLine(graphics, x, y, 500, -385875969, visibility);
      drawStageLine(graphics, x, y, 900, -7318, visibility);
      if (completeGoldenRotation) {
         graphics.fill(x - 1, y, x + 2 + 1, y + 1, multiplyAlpha(-29916, visibility));
      }
   }

   private static void drawBackground(GuiGraphics graphics, int x, int y) {
      drawBackground(graphics, x, y, 1.0F);
   }

   private static void drawBackground(GuiGraphics graphics, int x, int y, float visibility) {
      graphics.fill(x, y, x + 2, y + 48, multiplyAlpha(2013265920, visibility));
   }

   private static void drawStageLine(GuiGraphics graphics, int backgroundX, int barY, int gaugeThreshold, int color, float visibility) {
      int thresholdHeight = Math.round(48.0F * ((float)gaugeThreshold / 1000.0F));
      int lineY = barY + 48 - Mth.clamp(thresholdHeight, 1, 47);
      graphics.fill(backgroundX, lineY, backgroundX + 2, lineY + 1, multiplyAlpha(color, visibility));
   }

   private static void drawGradientFill(GuiGraphics graphics, int x, int y, float fill, int bottomColor, int topColor, float visibility) {
      int filled = Math.round(48.0F * Mth.clamp(fill, 0.0F, 1.0F));

      for (int row = 0; row < filled; row++) {
         float ratio = (float)row / (float)Math.max(1, 47);
         int color = multiplyAlpha(lerpColor(bottomColor, topColor, ratio), visibility);
         int rowY = y + 48 - 1 - row;
         graphics.fill(x, rowY, x + 2, rowY + 1, color);
      }

      if (filled > 0) {
         int capY = y + 48 - filled;
         graphics.fill(x, capY, x + 2, capY + 1, multiplyAlpha(-1, visibility));
      }
   }

   private static float getSpinVisibility(Minecraft minecraft, boolean spinUnlocked, int gauge, float partialTick) {
      if (spinUnlocked && minecraft.level != null && minecraft.player != null) {
         boolean mountedGoldenUnlocked = minecraft.player.getVehicle() instanceof Horse
            && SpinClientData.hasObservedSunflower()
            && SpinClientData.hasObservedNautilus();
         boolean chargingOrPrepared = gauge > 0
            || mountedGoldenUnlocked
            || SpinClientData.isGoldenRectangleCharging()
            || SpinClientData.isNaturalMountedSpinCharging()
            || SpinClientData.isCompleteGoldenRotationActive();
         if (chargingOrPrepared) {
            spinEmptySinceGameTick = -9223372036854775808L;
            return 1.0F;
         } else {
            long gameTick = minecraft.level.getGameTime();
            if (spinEmptySinceGameTick == -9223372036854775808L || gameTick < spinEmptySinceGameTick) {
               spinEmptySinceGameTick = gameTick;
            }

            float emptyTicks = (float)(gameTick - spinEmptySinceGameTick) + Mth.clamp(partialTick, 0.0F, 1.0F);
            if (emptyTicks <= 40.0F) {
               return 1.0F;
            } else {
               float fadeProgress = (emptyTicks - 40.0F) / 20.0F;
               return 1.0F - Mth.clamp(fadeProgress, 0.0F, 1.0F);
            }
         }
      } else {
         resetSpinVisibility();
         return 0.0F;
      }
   }

   private static void resetSpinVisibility() {
      spinEmptySinceGameTick = -9223372036854775808L;
   }

   private static int multiplyAlpha(int color, float visibility) {
      int originalAlpha = color >>> 24 & 0xFF;
      int alpha = Mth.clamp(Math.round((float)originalAlpha * Mth.clamp(visibility, 0.0F, 1.0F)), 0, 255);
      return color & 16777215 | alpha << 24;
   }

   private static int lerpColor(int from, int to, float ratio) {
      int a = Mth.lerpInt(ratio, from >>> 24 & 0xFF, to >>> 24 & 0xFF);
      int r = Mth.lerpInt(ratio, from >>> 16 & 0xFF, to >>> 16 & 0xFF);
      int g = Mth.lerpInt(ratio, from >>> 8 & 0xFF, to >>> 8 & 0xFF);
      int b = Mth.lerpInt(ratio, from & 0xFF, to & 0xFF);
      return a << 24 | r << 16 | g << 8 | b;
   }
}
