package com.blockclover.client.ui.hud;

import com.blockclover.client.skill.ClientSkills;
import com.blockclover.client.ui.CloverTexelFrame;
import com.blockclover.client.ui.CloverUiTexture;
import com.blockclover.client.ui.battle.BattleModeRules;
import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.magic.AstaSkillRules;
import com.blockclover.magic.CloverAntiMagicRules;
import com.blockclover.magic.CloverAntiMagicStrain;
import com.blockclover.magic.CloverUnrealSword;
import com.blockclover.skill.SkillCueState;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.HumanoidArm;
import org.jspecify.annotations.Nullable;

public final class CloverAntiMagicGauge {
   static final int HEIGHT = 30;
   private static final int WIDTH = 148;
   private static final int INK = 2235168;
   private static final int LIGHT = 16771545;
   private static final int[] EDGE = new int[]{16375244, 10322048, 7890023, 4341064, 6771803, 12625566};
   private static final int[] SCARLET = new int[]{16751750, 12992841, 10762051, 8792891};
   private static final int[] AMBER = new int[]{16773807, 16749390, 14972994, 13326135};
   private static final int[] TIP = new int[]{6, 4, 2, 0, 3, 5};
   private static final int[] BONE = new int[]{16774374, 16182488, 14931647, 13483942};
   private static final CloverUiTexture TEXTURE = new CloverUiTexture("demon_slayer_anti_magic");
   private static final CloverAntiMagicGauge.View HIDDEN = new CloverAntiMagicGauge.View(false, 0, 0, 0, CloverAntiMagicGauge.CueKind.NONE, 0.0);
   static final int GAP = 28;
   static final int DROP = 17;
   private static CloverAntiMagicGauge.View last = HIDDEN;
   @Nullable
   private static CloverAntiMagicGauge.View painted;

   private CloverAntiMagicGauge() {
   }

   static CloverAntiMagicGauge.View last() {
      return last;
   }

   static void hide() {
      last = HIDDEN;
   }

   public static int[] place(int cols, int rows, int guiScale, int t, boolean indicatorRight) {
      int gap = Math.max(28, indicatorRight ? Math.ceilDiv(22 * guiScale, t) + 4 : 0);
      return new int[]{Math.min(cols - 6 - 148, BattleModeRules.barX(cols) + 334 + gap), BattleModeRules.barY(rows) + 17};
   }

   static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
      Minecraft mc = Minecraft.getInstance();
      LocalPlayer player = mc.player;
      if (player != null && !CloverHudLayers.hidden() && !CloverHudLayers.covered()) {
         long now = player.level().getGameTime();
         CloverAntiMagicRules.Meter state = CloverAntiMagicStrain.state(player);
         double reducedK = reducedCueK(player.getId(), now);
         CloverAntiMagicGauge.View view = view(state, now, CloverUnrealSword.held(player), reducedK);
         last = view;
         if (view.visible()) {
            if (!view.equals(painted) || TEXTURE.id() == null) {
               TEXTURE.upload(paint(view));
               painted = view;
            }

            CloverTexelFrame f = CloverTexelFrame.of(mc.getWindow());
            boolean indicatorRight = mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR && player.getMainArm() == HumanoidArm.RIGHT;
            int[] at = place(f.cols(), f.rows(), f.guiScale(), f.t(), indicatorRight);
            f.push(g.pose(), at[0] * f.t(), at[1] * f.t());
            TEXTURE.draw(g, 0, 0);
            g.pose().popMatrix();
         }
      } else {
         hide();
      }
   }

   private static boolean reducedKind(String kind) {
      return "hold_the_flat".equals(kind) || "steady_blade".equals(kind) || "swing_through_it".equals(kind);
   }

   private static double reducedCueK(int playerId, long now) {
      long latest = Long.MIN_VALUE;
      double best = Double.NaN;

      for (SkillCueState cue : ClientSkills.cues(playerId)) {
         if (reducedKind(cue.kind()) && cue.from() >= latest) {
            double k = AstaSkillRules.hudK(cue.from(), 8.0, now);
            if (Double.isFinite(k) && k > 0.0) {
               latest = cue.from();
               best = k;
            }
         }
      }

      return best;
   }

   static CloverAntiMagicGauge.View view(CloverAntiMagicRules.Meter state, long now, boolean drawn) {
      return view(state, now, drawn, Double.NaN);
   }

   static CloverAntiMagicGauge.View view(CloverAntiMagicRules.Meter state, long now, boolean drawn, double reducedCueK) {
      double heat = state.heatAt(now);
      if (!drawn && heat <= 0.0) {
         return HIDDEN;
      } else {
         int burnoutTenths = (int)Math.ceil(state.burnoutTicks(now) / 2.0);
         CloverAntiMagicGauge.CueKind cueKind = CloverAntiMagicGauge.CueKind.NONE;
         double cueK = 0.0;
         if (burnoutTenths == 0) {
            if (Double.isFinite(reducedCueK) && reducedCueK > 0.0) {
               cueKind = CloverAntiMagicGauge.CueKind.REDUCED;
               cueK = reducedCueK;
            } else {
               double earlyK = state.earlyRecoveryGlint(now);
               if (Double.isFinite(earlyK) && earlyK > 0.0) {
                  cueKind = CloverAntiMagicGauge.CueKind.EARLY;
                  cueK = earlyK;
               }
            }
         }

         return new CloverAntiMagicGauge.View(
            true, (int)Math.ceil(heat - 1.0E-6), (int)Math.round(143.0 * heat / CloverAntiMagicRules.capacity()), burnoutTenths, cueKind, cueK
         );
      }
   }

   static CloverTexelSurface paint(CloverAntiMagicGauge.View view) {
      CloverTexelSurface s = new CloverTexelSurface(148, 30);
      boolean burnout = view.burnoutTenths > 0;
      CloverTexelSurface.Text label = CloverTexelSurface.Text.of("text").colour(burnout ? 16756126 : 16771545).shadow(2235168);
      CloverTexelSurface.Text small = CloverTexelSurface.Text.of("micro").colour(14403770).shadow(2235168);
      String title = Component.translatable("blockclover.hud.anti_magic." + (burnout ? "burnout" : "strain")).getString();
      int cap = CloverAntiMagicRules.capacity();
      String value = Component.translatable("blockclover.hud.anti_magic.value", new Object[]{view.heat, cap}).getString();
      s.type(title, 1, 1, label.maxWidth(148 - CloverTexelSurface.measure(value, small) - 7));
      s.type(value, 147, 2, small.align(CloverTexelSurface.Align.RIGHT));
      paintBar(s, view);
      String note;
      if (burnout) {
         int tenths = view.burnoutTenths;
         note = Component.translatable("blockclover.hud.anti_magic.recovers", new Object[]{tenths / 10, tenths % 10}).getString();
      } else if (view.warning()) {
         note = Component.translatable("blockclover.hud.anti_magic.near").getString();
      } else {
         note = Component.translatable("blockclover.hud.anti_magic.notch", new Object[]{CloverAntiMagicRules.warnAt()}).getString();
      }

      s.type(note, 1, 20, small.maxWidth(146));
      return s;
   }

   static void paintBar(CloverTexelSurface s, CloverAntiMagicGauge.View view) {
      boolean burnout = view.burnoutTenths > 0;
      int cap = CloverAntiMagicRules.capacity();
      int notch = 143 * CloverAntiMagicRules.warnAt() / cap;
      int[] palette = view.warning() ? AMBER : SCARLET;

      for (int row = 0; row < EDGE.length; row++) {
         int end = 147 - TIP[row];
         s.hline(0, 12 + row, end + 1, 2235168);
         s.hline(1, 11 + row, end - 1, EDGE[row]);
         if (row != 0 && row != EDGE.length - 1) {
            s.hline(2, 11 + row, end - 3, 2236972);
            int filled = Math.min(view.fill, end - 3);
            s.hline(2, 11 + row, filled, palette[row - 1]);
            if (burnout) {
               for (int i = 0; i < filled; i++) {
                  int crack = (i + row) % 12;
                  s.px(2 + i, 11 + row, crack < 2 ? 3747385 : (crack == 2 ? 11240326 : 6904165));
               }
            }

            s.px(2 + notch, 11 + row, 16769703);
            if (!burnout && view.cueKind == CloverAntiMagicGauge.CueKind.EARLY && view.cueK > 0.0) {
               int head = (int)Math.round(filled * view.cueK);

               for (int i = Math.max(0, head - 9); i < head; i++) {
                  s.px(2 + i, 11 + row, CloverTexelSurface.mix(palette[row - 1], 16771545, 0.75 * (1.0 - (head - 1 - i) / 9.0)));
               }
            }
         }
      }

      if (!burnout && view.cueKind == CloverAntiMagicGauge.CueKind.REDUCED && view.cueK > 0.0 && view.fill + 4 < 138) {
         double k = Math.min(1.0, view.cueK * 2.0);
         int x = 2 + view.fill;

         for (int rowx = 0; rowx < EDGE.length; rowx++) {
            boolean rim = rowx == 0 || rowx == EDGE.length - 1;
            int under = rim ? EDGE[rowx] : 2236972;
            s.hline(x, 11 + rowx, rim ? 2 : 3, CloverTexelSurface.mix(under, rim ? BONE[2] : BONE[rowx - 1], k));
            if (!rim && (rowx == 1 || rowx == 4)) {
               s.px(x + 2, 11 + rowx, CloverTexelSurface.mix(under, BONE[3], k));
            }
         }
      }
   }

   public static enum CueKind {
      NONE,
      EARLY,
      REDUCED;
   }

   public record View(boolean visible, int heat, int fill, int burnoutTenths, CloverAntiMagicGauge.CueKind cueKind, double cueK) {
      public View(boolean visible, int heat, int fill, int burnoutTenths) {
         this(visible, heat, fill, burnoutTenths, CloverAntiMagicGauge.CueKind.NONE, 0.0);
      }

      public boolean warning() {
         return this.burnoutTenths == 0 && this.heat >= CloverAntiMagicRules.warnAt();
      }
   }
}
