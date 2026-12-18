package com.blockclover.client.ui.hud;

import com.blockclover.BlockClover;
import com.blockclover.client.config.CloverClientConfig;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.raceroll.RaceRollScreen;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Util;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

public final class CloverLowHealthLayer {
   private static final CloverUiTexture RIM = new CloverUiTexture("low_health_rim");
   private static final CloverUiTexture DEEP = new CloverUiTexture("low_health_deep");
   private static final CloverUiTexture FAR = new CloverUiTexture("low_health_far");
   private static final LowHealthRules.State STATE = new LowHealthRules.State();
   private static LocalPlayer who;
   private static double last = Double.NaN;
   private static int cols;
   private static int rows;
   private static int quads;

   private CloverLowHealthLayer() {
   }

   public static void register(IEventBus modBus) {
      modBus.addListener(e -> e.registerBelow(VanillaGuiLayers.CAMERA_OVERLAYS, BlockClover.id("low_health"), CloverLowHealthLayer::render));
   }

   public static double beat() {
      return STATE.env > 0.0 ? STATE.u : Double.NaN;
   }

   public static LowHealthRules.State state() {
      return STATE;
   }

   public static int quads() {
      return quads;
   }

   private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      quads = 0;
      if (player != null && !CloverHudLayers.hidden() && !(mc.gui.screen() instanceof RaceRollScreen)) {
         double t = Util.getMillis() / 1000.0;
         double dt = !Double.isNaN(last) && player == who ? Math.max(0.0, Math.min(0.1, t - last)) : 0.0;
         last = t;
         if (player != who) {
            who = player;
            STATE.health = Double.POSITIVE_INFINITY;
         }

         double health = player.getHealth();
         double max = player.getMaxHealth();
         boolean on = !player.isDeadOrDying() && LowHealthRules.low(health, max);
         LowHealthRules.step(STATE, dt, t, on, health, max > 0.0 ? health / max : 0.0);
         if (!(STATE.env <= 0.0)) {
            double motion = Math.max(0.0, Math.min(1.0, Math.min((Double)mc.options.screenEffectScale().get(), (Double)mc.options.darknessEffectScale().get())));
            LowHealthRules.draws(STATE, t, motion, CloverClientConfig.screenFlash());
            Window w = mc.getWindow();
            int texel = CloverTexelFrame.texel(w);
            int c = LowHealthRules.grid(w.getWidth(), texel);
            int r = LowHealthRules.grid(w.getHeight(), texel);
            if (c != cols || r != rows || RIM.id() == null || DEEP.id() == null || FAR.id() == null) {
               cols = c;
               rows = r;
               CloverTexelSurface s = new CloverTexelSurface(c, r);
               LowHealthRules.paintVeil(c, r, LowHealthRules.RIM, s.data);
               RIM.upload(s);
               LowHealthRules.paintVeil(c, r, LowHealthRules.DEEP, s.data);
               DEEP.upload(s);
               LowHealthRules.paintVeil(c, r, LowHealthRules.FAR, s.data);
               FAR.upload(s);
            }

            g.pose().pushMatrix();
            g.pose().scale((float)texel / w.getGuiScale());
            veil(g, FAR, STATE.far);
            veil(g, DEEP, STATE.deep);
            veil(g, RIM, STATE.rim);
            g.pose().popMatrix();
         }
      } else {
         STATE.reset();
         last = Double.NaN;
      }
   }

   private static void veil(GuiGraphicsExtractor g, CloverUiTexture texture, double alpha) {
      if (alpha >= 0.004) {
         texture.draw(g, 0, 0, 0, 0, cols, rows, tint(alpha));
         quads++;
      }
   }

   private static int tint(double alpha) {
      return (int)Math.round(Math.min(1.0, alpha) * 255.0) << 24 | 16777215;
   }
}
