package com.blockclover.magic;

import java.util.ArrayList;
import java.util.List;

public final class CloverModeClock {
   private CloverModeClock() {
   }

   public static CloverModeClock.Kind kindOf(CloverMoveDef.Layer layer, CloverMoveDef.Mode mode) {
      if (layer.end() <= mode.end()) {
         return CloverModeClock.Kind.ONSET;
      } else {
         return layer.start() > mode.hold() ? CloverModeClock.Kind.END : CloverModeClock.Kind.HELD;
      }
   }

   public static double tick(CloverModeClock.Kind kind, CloverMoveDef.Mode mode, double s, double e) {
      return switch (kind) {
         case ONSET -> s;
         case END -> Double.isNaN(e) ? Double.NaN : mode.end() + e;
         case HELD -> held(mode, s, e);
      };
   }

   public static double held(CloverMoveDef.Mode mode, double s, double e) {
      if (!Double.isNaN(e)) {
         return mode.end() + e;
      } else if (s < mode.hold()) {
         return s;
      } else {
         double phase = (s - mode.hold()) % mode.loop();
         return mode.hold() + (phase < 0.0 ? phase + mode.loop() : phase);
      }
   }

   public static CloverMoveCore.State evaluate(CloverMoveDef nm, double s, double e, CloverMoveCore.Env env, CloverMoveMotion motion) {
      CloverMoveDef.Mode mode = nm.mode();
      List<CloverMoveCore.LayerState> layers = new ArrayList<>(nm.layers().size());

      for (int i = 0; i < nm.layers().size(); i++) {
         layers.add(null);
      }

      int live = 0;

      for (CloverModeClock.Kind kind : new CloverModeClock.Kind[]{CloverModeClock.Kind.ONSET, CloverModeClock.Kind.HELD, CloverModeClock.Kind.END}) {
         double t = tick(kind, mode, s, e);
         CloverMoveCore.State f = CloverMoveCore.evaluate(nm, Double.isNaN(t) ? -1.0 : t, env, motion, l -> kindOf(l, mode) == kind);

         for (int i = 0; i < nm.layers().size(); i++) {
            if (kindOf(nm.layers().get(i), mode) == kind) {
               layers.set(i, f.layers().get(i));
            }
         }

         live += f.live();
      }

      return new CloverMoveCore.State(CloverMoveCore.round6(s), List.copyOf(layers), live);
   }

   public static enum Kind {
      ONSET,
      END,
      HELD;
   }
}
