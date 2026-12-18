package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;

public final class MagnaBuckshotMotion implements CloverMoveMotion {
   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;

      return switch (fn) {
         case "clutch" -> tick <= ctx.beat("travel") ? cup(ctx, tick) : null;
         case "shot" -> shot(ctx, tick, ctx.params().vec("from", null), ctx.params().vec("land", null), ctx.params().num("late", 0.0));
         case "land" -> land(ctx, ctx.params().vec("land", null));
         case "field" -> ctx.anchor("target_feet", ctx.beat("impact"));
         case "heelDirection" -> MagnaFireballMotion.heelDirection(ctx);
         default -> numbered(fn, ctx, tick);
      };
   }

   private static double[] cup(CloverMoveMotion.Context ctx, double tick) {
      CloverMoveCore.Frame a = ctx.frame("hand", tick);
      CloverMoveCore.Frame b = ctx.frame("offhand", tick);
      double[] center = new double[3];

      for (int i = 0; i < 3; i++) {
         center[i] = (a.at()[i] + b.at()[i]) / 2.0 - (a.up()[i] + b.up()[i]) * 0.19;
      }

      return center;
   }

   private static double[] land(CloverMoveMotion.Context ctx, double[] offset) {
      double[] feet = ctx.anchor("target_feet", ctx.beat("impact"));
      double spread = Math.clamp(ctx.targetDistance() / 10.0, 0.75, 1.25);
      return new double[]{feet[0] + offset[0] * spread, feet[1] + offset[1], feet[2] + offset[2] * spread};
   }

   private static double[] shot(CloverMoveMotion.Context ctx, double tick, double[] from, double[] offset, double late) {
      double travel = ctx.beat("travel");
      double impact = ctx.beat("impact");
      double u = (tick - travel) / (impact - travel + late);
      if (!(u < 0.0) && !(u > 1.0)) {
         double[] start = cup(ctx, travel);
         double[] end = land(ctx, offset);
         double[] middle = ctx.anchor("target_feet", impact);
         middle[1]++;
         double k = Math.max(0.0, (u - 0.2) / 0.8);
         double w = k * k * (3.0 - 2.0 * k);

         for (int i = 0; i < 3; i++) {
            start[i] += from[i];
            start[i] += ((middle[i] - start[i]) * (1.0 - w) + (end[i] - start[i]) * w) * u;
         }

         start[1] += 4.0 * u * (1.0 - u) * (1.1 + 0.12 * ctx.targetDistance());
         return start;
      } else {
         return null;
      }
   }

   private static double[] numbered(String name, CloverMoveMotion.Context ctx, double tick) {
      if (name.length() == 2 && name.charAt(1) >= '0' && name.charAt(1) <= '8') {
         int index = name.charAt(1) - '0';
         double late = ctx.params().json().getAsJsonArray("lates").get(index).getAsDouble();
         double[] offset = ctx.params().row("lands", index);

         return switch (name.charAt(0)) {
            case 'p' -> {
               double age = tick - Math.round(ctx.beat("impact") + late);
               double[] window = ctx.params().vec("during", new double[]{0.0, 1.0});
               yield age >= window[0] && age < window[1] ? land(ctx, offset) : null;
            }
            case 's' -> shot(ctx, tick, ctx.params().row("froms", index), offset, late);
            default -> throw new IllegalArgumentException("Unknown Buckshot path " + name);
         };
      } else {
         throw new IllegalArgumentException("Unknown Buckshot path " + name);
      }
   }
}
