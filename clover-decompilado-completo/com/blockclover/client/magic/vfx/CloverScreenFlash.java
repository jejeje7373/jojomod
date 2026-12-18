package com.blockclover.client.magic.vfx;

import com.blockclover.network.MoveHitFlashPayload;
import java.util.ArrayDeque;
import java.util.function.DoubleSupplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class CloverScreenFlash {
   private static final int WARM_WHITE = 16774614;
   private static DoubleSupplier scale = () -> 1.0;
   private static double weight;
   private static final ArrayDeque<MoveHitFlashPayload> hits = new ArrayDeque<>();
   private static final int HIT_WINDOW = 12;
   private static final double BYSTANDER_SCALE = 0.1;
   private static final double BYSTANDER_RANGE = 10.0;

   static void hit(MoveHitFlashPayload hit) {
      hits.removeIf(old -> old.sameCast(hit.caster(), hit.move(), hit.start()) || hit.hitTick() - old.hitTick() > 12L);
      hits.addLast(hit);
   }

   static boolean struck(int caster, String move, long start, long now) {
      for (MoveHitFlashPayload hit : hits) {
         if (hit.sameCast(caster, move, start) && now - hit.hitTick() <= 12L) {
            return true;
         }
      }

      return false;
   }

   static void clear() {
      hits.clear();
      weight = 0.0;
   }

   static double viewerWeight(double authored, boolean participant, double eyeDistance) {
      return participant ? authored : screenWeight(authored, 0.0, 10.0, eyeDistance, 0.1);
   }

   private CloverScreenFlash() {
   }

   public static void setScaleSource(DoubleSupplier source) {
      scale = source;
   }

   static double scale() {
      double s = scale.getAsDouble();
      return Double.isFinite(s) ? Math.max(0.0, Math.min(1.0, s)) : 1.0;
   }

   static double screenWeight(double intensity, double near, double far, double distance, double scale) {
      double k = Math.max(0.0, Math.min(1.0, (distance - near) / Math.max(1.0E-6, far - near)));
      return Math.max(0.0, Math.min(1.0, intensity * (1.0 - k * k * (3.0 - 2.0 * k)) * scale));
   }

   static void setWeight(double w) {
      weight = w;
   }

   public static double weight() {
      return weight;
   }

   static void render(GuiGraphicsExtractor graphics, DeltaTracker delta) {
      int alpha = (int)Math.round(weight * 255.0);
      if (alpha > 0) {
         graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), Math.min(255, alpha) << 24 | 16774614);
      }
   }
}
