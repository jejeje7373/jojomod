package com.blockclover.client.ui.hud;

import com.blockclover.client.ui.CloverTexelFrame;
import net.minecraft.util.Util;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

public final class CloverHudProbe {
   @Nullable
   public static CloverHudProbe.Observer observer;
   private static final int[] PROBE = new int[3];

   private CloverHudProbe() {
   }

   public static void drawn(String piece, CloverTexelFrame f, Matrix3x2fc pose, int x, int y, int w, int h, double alpha) {
      CloverHudProbe.Observer o = observer;
      if (o != null) {
         f.probe(pose, PROBE);
         int t = PROBE[2];
         o.drawn(piece, PROBE[0] + x * t, PROBE[1] + y * t, w * t, h * t, t, alpha, Util.getMillis());
      }
   }

   public interface Observer {
      void drawn(String var1, int var2, int var3, int var4, int var5, int var6, double var7, long var9);
   }
}
