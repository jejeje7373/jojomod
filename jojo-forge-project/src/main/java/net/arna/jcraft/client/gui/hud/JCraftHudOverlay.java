package net.arna.jcraft.client.gui.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import net.arna.jcraft.JCraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Vector3f;

@OnlyIn(Dist.CLIENT)
public class JCraftHudOverlay {
   private static final ResourceLocation EMPTY_GAUGE = JCraft.id("textures/gui/empty_gauge.png");
   private static final ResourceLocation FULL_GAUGE = JCraft.id("textures/gui/full_gauge.png");
   private static final ResourceLocation PH_INDICATOR = JCraft.id("textures/gui/purple_haze/indicator.png");
   private static final int gaugeWidth = 42;
   private static int gaugeHeightOffset;
   private static final int GAUGE_HEIGHT_OFFSET_MAX = -65;
   private static int lastStandGauge = 90;
   private static int standGaugeFlashTicks = 0;
   private static final int STAND_GAUGE_FLASH_DURATION = 60;
   private static final Vector3f BLOCK_GAUGE_UNDER_THIRD = new Vector3f(0.5F, 0.5F, 1.0F);
   private static final Vector3f BLOCK_GAUGE_OVER_THIRD = new Vector3f(0.55F, 0.8F, 1.0F);
   private static final JCraftHudOverlay.Gauge BLOCK_GAUGE = new JCraftHudOverlay.Gauge(0.5F, 0.5F, 1.0F, 90);
   private static final JCraftHudOverlay.Gauge SUN_SIZE_GAUGE = new JCraftHudOverlay.Gauge(1.0F, 0.7F, 0.4F, 30);
   private static final JCraftHudOverlay.Gauge TIME_ACCEL_GAUGE = new JCraftHudOverlay.Gauge(1.0F, 0.8F, 0.0F, 30);
   private static final JCraftHudOverlay.Gauge BLOODLUST_GAUGE = new JCraftHudOverlay.Gauge(0.8F, 0.1F, 0.2F, 5);
   private static final JCraftHudOverlay.Gauge HAMON_GAUGE = new JCraftHudOverlay.Gauge(0.8F, 0.5F, 0.2F, 20);
   private static final JCraftHudOverlay.Gauge FOCUS_GAUGE = new JCraftHudOverlay.Gauge(0.4F, 0.75F, 0.5F, 100);
   private static final JCraftHudOverlay.Gauge IRON_GAUGE = new JCraftHudOverlay.Gauge(0.7F, 0.7F, 0.9F, 80);
   private static final JCraftHudOverlay.Gauge OVERHEAT_GAUGE = new JCraftHudOverlay.Gauge(0.8F, 0.1F, 0.2F, 15);
   private static final JCraftHudOverlay.Gauge PH_OBEDIENCE_GAUGE = new JCraftHudOverlay.Gauge(0.8F, 0.3F, 0.9F, 60);

   public static void render(GuiGraphics ctx) {
   }

   protected static record Gauge(float red, float green, float blue, int max) {
      public Gauge(Vector3f color, int max) {
         this(color.x(), color.y(), color.z(), max);
      }

      public void render(GuiGraphics ctx, int x, int y, int value) {
         this.render(ctx, this.red, this.green, this.blue, x, y, value);
      }

      public void render(GuiGraphics ctx, float r, float g, float b, int x, int y, int value) {
         RenderSystem.setShaderColor(r, g, b, 1.0F);
         ctx.blit(JCraftHudOverlay.EMPTY_GAUGE, x, y, 0.0F, 0.0F, 42, 5, 42, 5);
         ctx.blit(JCraftHudOverlay.FULL_GAUGE, x, y, 0.0F, 0.0F, value * 42 / this.max, 5, 42, 5);
         JCraftHudOverlay.gaugeHeightOffset -= 6;
         RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
      }

      public Vector3f colorCopy() {
         return new Vector3f(this.red, this.green, this.blue);
      }
   }
}
