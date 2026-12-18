package com.blockclover.client.magic;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;

@EventBusSubscriber(
   modid = "blockclover",
   value = {Dist.CLIENT}
)
public final class CloverEffectClock {
   static final double SLEW = 0.3;
   static final double SNAP = 40.0;
   static final double MAX_STEP = 10.0;
   static final double RESYNC = 1.0;
   private static double raw = Double.NaN;
   private static double smooth = Double.NaN;
   private static float partial;
   private static long frame;
   private static Object level;

   private CloverEffectClock() {
   }

   public static double now() {
      return smooth;
   }

   public static double raw() {
      return raw;
   }

   public static float partial() {
      return partial;
   }

   public static long frame() {
      return frame;
   }

   @SubscribeEvent(
      priority = EventPriority.HIGHEST
   )
   static void onFrame(Pre event) {
      frame++;
      Minecraft mc = Minecraft.getInstance();
      if (mc.level == null) {
         smooth = Double.NaN;
         raw = Double.NaN;
         level = null;
      } else {
         partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
         double next = (double)mc.level.getGameTime() + partial;
         smooth = level != mc.level ? next : next(smooth, raw, next, mc.getDeltaTracker().getGameTimeDeltaTicks());
         raw = next;
         level = mc.level;
      }
   }

   static double next(double smooth, double lastRaw, double raw, double elapsed) {
      if (!Double.isNaN(smooth) && !Double.isNaN(lastRaw) && !(Math.abs(raw - smooth) > 40.0)) {
         double step = raw - lastRaw;
         if (step < 0.0 || Math.abs(step - elapsed) > 1.0) {
            step = Math.clamp(elapsed, 0.0, 10.0);
         }

         double ahead = smooth + step;
         return ahead + Math.clamp(raw - ahead, -0.3 * step, 0.3 * step);
      } else {
         return raw;
      }
   }
}
