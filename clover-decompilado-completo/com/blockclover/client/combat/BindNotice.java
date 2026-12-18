package com.blockclover.client.combat;

import com.blockclover.BlockClover;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.combat.CloverNoelleStatus;
import com.blockclover.magic.CloverNoelleKit;
import java.util.Locale;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

final class BindNotice {
   private static final int H = 34;
   private static final int PAD = 7;
   private static final int FOOT = 84;
   private static int occupied;
   private static final CloverUiTexture TEXTURE = new CloverUiTexture("bind_notice");
   private static final CloverTexelSurface.Text MICRO = CloverTexelSurface.Text.of("micro").tracking(1);
   private static int width;
   private static int shownFill = -1;
   private static String shownKey = "";
   private static boolean shownDrowning;

   private BindNotice() {
   }

   static void register(IEventBus modBus) {
      modBus.addListener(BindNotice::layers);
   }

   private static void layers(RegisterGuiLayersEvent event) {
      event.registerAbove(VanillaGuiLayers.HOTBAR, BlockClover.id("bind_notice"), BindNotice::render);
   }

   static int bottomInset() {
      return occupied;
   }

   private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
      occupied = 0;
      Minecraft mc = Minecraft.getInstance();
      if (mc.player != null && !mc.gui.hud.isHidden()) {
         long left = CloverNoelleStatus.of(mc.player).drownUntil() - mc.player.level().getGameTime();
         boolean drowning = left > 0L;
         if (ClientControlLock.bound() || drowning) {
            String key = mc.options.keyJump.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT);
            double share = drowning
               ? Math.clamp((double)left / CloverNoelleKit.page("noelle_water_shield").drown().ticks(), 0.0, 1.0)
               : ClientControlLock.bindLeft();
            int fill = (int)Math.ceil(share * 100.0);
            if (fill != shownFill || !key.equals(shownKey) || drowning != shownDrowning || TEXTURE.id() == null) {
               paint(key, fill / 100.0, drowning);
               shownDrowning = drowning;
               shownFill = fill;
               shownKey = key;
            }

            CloverTexelFrame f = CloverTexelFrame.of(mc.getWindow());
            occupied = 118;
            f.push(g.pose(), (f.cols() - width >> 1) * f.t(), (f.rows() - occupied) * f.t());
            TEXTURE.draw(g, 0, 0);
            g.pose().popMatrix();
         }
      }
   }

   private static void paint(String key, double left, boolean drowning) {
      CloverUiThemes.Palette theme = CloverUiThemes.grimoire();
      StatSheetPaint.Pal pal = new StatSheetPaint.Pal(theme);
      String title = Component.translatable(drowning ? "blockclover_combat.drowning.title" : "blockclover_combat.bind.title")
         .getString()
         .toUpperCase(Locale.ROOT);
      String hint = Component.translatable("blockclover_combat.bind.hint").getString().toUpperCase(Locale.ROOT);
      int keyW = Math.max(9, CloverTexelSurface.measure(key, "micro", null, 1) + 6);
      int row = keyW + 4 + CloverTexelSurface.measure(hint, MICRO);
      width = Math.max(row, 96) + 14 + 4;
      CloverTexelSurface s = new CloverTexelSurface(width, 34);
      int pw = width - 4;
      int ph = 30;
      StatSheetPaint.dropShadow(s, 0, 0, pw, ph, pal, 2);
      StatSheetPaint.panel(s, 0, 0, pw, ph, pal, "page", null, false, 61, 2, true);
      int ink = theme.c("ink");
      s.type(title, pw >> 1, 4, MICRO.colour(theme.c("down")).shadow(ink).align(CloverTexelSurface.Align.CENTRE));
      int x = pw - row >> 1;
      StatSheetPaint.keycap(s, x, 11, key, pal);
      s.type(hint, x + keyW + 4, 13, MICRO.colour(theme.c("hi")).shadow(ink));
      StatSheetPaint.bar(s, 7, 22, pw - 14, 5, left, theme.tones("seal"), pal, 0, 0, false, 0.0, theme.tones("goldDim").b());
      TEXTURE.upload(s);
   }
}
