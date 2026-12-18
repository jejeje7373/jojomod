package com.blockclover.magic;

import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class CloverYunoPose {
   private static final Map<CloverYunoPose.Strip, CloverUnrealMove.Take> STRIPS = new LinkedHashMap<>(16, 0.75F, true);

   private CloverYunoPose() {
   }

   public static boolean articulated(String move) {
      return "yuno_spirit_dive".equals(move) || CloverYunoKit.isPage(move);
   }

   @Nullable
   public static CloverUnrealMove.Sample transition(
      CloverUnrealMove.Timeline cast, double tick, int castEnd, CloverUnrealMove.Timeline spirit, CloverMoveDef.Mode mode, double holdAge, boolean dismiss
   ) {
      int begin = dismiss ? mode.end() : 0;
      double phase = CloverModeClock.held(mode, holdAge, Double.NaN);
      if (dismiss && Math.abs(phase - mode.hold()) < 1.0E-7) {
         return null;
      } else {
         boolean incoming = tick < begin + (dismiss ? 6 : 9);
         if (!dismiss && tick >= castEnd) {
            return new CloverUnrealMove.Sample(spirit.at(CloverModeClock.held(mode, phase + tick, Double.NaN)), 0.0);
         } else {
            int start = incoming ? begin : castEnd - 16;
            int length = incoming ? (dismiss ? 6 : 9) : 16;
            if (!(tick < start) && !(tick >= start + length) && (!dismiss || incoming)) {
               CloverYunoPose.Strip key = new CloverYunoPose.Strip(spirit, cast, mode, phase, start, length, incoming);
               CloverUnrealMove.Take strip;
               synchronized (STRIPS) {
                  strip = STRIPS.computeIfAbsent(key, ignored -> {
                     CloverUnrealMove.BlendKey[] frames = new CloverUnrealMove.BlendKey[length * 3 + 1];

                     for (int i = 0; i < frames.length; i++) {
                        double k = start + i / 3.0;
                        double held = CloverModeClock.held(mode, phase + k - begin, Double.NaN);
                        frames[i] = new CloverUnrealMove.BlendKey(spirit.at(held), cast.at(k), weight((double)i / (frames.length - 1), incoming));
                     }

                     return new CloverUnrealMove.Take(frames);
                  });
                  if (STRIPS.size() > 24) {
                     STRIPS.remove(STRIPS.keySet().iterator().next());
                  }
               }

               return new CloverUnrealMove.Sample(new CloverUnrealMove.At(strip, (tick - start) / 20.0), weight((tick - start) / length, incoming));
            } else {
               return null;
            }
         }
      }
   }

   private static double weight(double x, boolean incoming) {
      double f = x * x * (3.0 - 2.0 * x);
      return incoming ? f : 1.0 - f;
   }

   private record Strip(
      CloverUnrealMove.Timeline source, CloverUnrealMove.Timeline cast, CloverMoveDef.Mode mode, double phase, int start, int length, boolean incoming
   ) {
   }
}
