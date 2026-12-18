package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import java.util.function.DoubleFunction;

public final class MagnaRopeMotion implements CloverMoveMotion {
   private static final double FLY = 5.0;
   private static final double HALF_LINK = 0.5;
   private static final int LINKS = 20;

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      if (fn.equals("knotFacing")) {
         return knotFacing(ctx, tick);
      } else if (fn.equals("knot")) {
         double radius = 0.16 + 0.36 * (1.0 - StrictMath.exp(-Math.max(0.0, tick - ctx.beat("release")) / 4.0));
         return CloverMoveCore.add3(grip(ctx, tick, "hand"), CloverMoveCore.scale3(knotFacing(ctx, tick), radius));
      } else {
         MagnaRopeMotion.Rope rope = rope(ctx, tick);
         double k = ctx.params().num("k", 0.0);

         return switch (fn) {
            case "link" -> (double[])rope.point.apply(rope.station(k, 0.0));
            case "linkFacing" -> subtract(rope.point.apply(rope.station(k, 0.5)), rope.point.apply(rope.station(k, -0.5)));
            case "tip" -> (double[])rope.point.apply(1.0);
            case "fuse" -> (double[])rope.point.apply(Math.clamp(t / ctx.params().num("ticks", 10.0), 0.0, 1.0));
            default -> throw new IllegalArgumentException("Unknown Flame Rope path " + fn);
         };
      }
   }

   private static double[] grip(CloverMoveMotion.Context ctx, double tick, String hand) {
      CloverMoveCore.Frame frame = ctx.frame(hand, tick);
      return CloverMoveCore.add3(frame.at(), CloverMoveCore.scale3(frame.up(), 0.08124999999999999));
   }

   private static double[] subtract(double[] a, double[] b) {
      return new double[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]};
   }

   private static double[] between(double[] a, double[] b, double weight) {
      return new double[]{a[0] + (b[0] - a[0]) * weight, a[1] + (b[1] - a[1]) * weight, a[2] + (b[2] - a[2]) * weight};
   }

   private static double[] unit(double[] vector) {
      double length = CloverMoveCore.hypot(vector);
      return length > 1.0E-6 ? CloverMoveCore.scale3(vector, 1.0 / length) : new double[]{0.0, 0.0, -1.0};
   }

   private static double[] knotFacing(CloverMoveMotion.Context ctx, double tick) {
      double[] ahead = subtract(ctx.anchor("target", tick), grip(ctx, tick, "hand"));
      ahead[1] = 0.0;
      double[] forward = unit(ahead);
      double pitch = Math.PI / 6;
      double flat = StrictMath.cos(pitch);
      return new double[]{flat * (0.6 * forward[0] - 0.8 * forward[2]), StrictMath.sin(pitch), flat * (0.6 * forward[2] + 0.8 * forward[0])};
   }

   private static MagnaRopeMotion.Rope rope(CloverMoveMotion.Context ctx, double tick) {
      double travel = ctx.beat("travel");
      double impact = ctx.beat("impact");
      double caught = travel + 5.0;
      double heldTick = Math.min(tick, impact + 22.0);
      double[] start = grip(ctx, heldTick, "hand");
      double[] attach = ctx.anchor("target_feet", tick);
      attach[1]++;
      attach[2] += 0.36;
      double u = Math.clamp((tick - travel) / 5.0, 0.0, 1.0);
      double[] tip = between(start, attach, u);
      tip[1] += 0.3 * StrictMath.sin(Math.PI * u);
      double[] d = subtract(tip, start);
      double length = CloverMoveCore.hypot(d);
      double full = CloverMoveCore.hypot(subtract(attach, start));
      double slack = tick < caught ? 0.0 : (tick < impact - 1.0 ? Math.min(1.0, (tick - caught) / 3.0) : Math.max(0.0, impact - tick));
      double amp = Math.min(0.6, 0.075 * full);
      DoubleFunction<double[]> loose = v -> {
         double bow = StrictMath.sin(Math.PI * v);
         double wave = amp
            * (tick < caught ? v : bow * StrictMath.exp(-(tick - caught) / 3.0))
            * StrictMath.sin((Math.PI * 2) * (1.25 * v - 0.3 * (tick - travel)));
         double twang = tick >= impact ? 0.2 * bow * StrictMath.exp(-(tick - impact) / 3.0) * StrictMath.cos(1.9 * (tick - impact)) : 0.0;
         double strain = tick >= impact ? 0.02 * bow * StrictMath.sin(2.3 * tick + 6.0 * v) : 0.0;
         return new double[]{
            start[0] + d[0] * v + wave + strain,
            start[1] + d[1] * v - slack * Math.min(0.85, 0.07 * full) * 4.0 * v * (1.0 - v) + 0.35 * wave + twang,
            start[2] + d[2] * v
         };
      };
      double catchWeight = Math.clamp((tick - caught - 1.0) / 5.0, 0.0, 1.0);
      double weight = catchWeight * catchWeight * (3.0 - 2.0 * catchWeight);
      if (weight != 0.0 && !(length < 1.0)) {
         double[] end = CloverMoveCore.add3(start, unit(subtract(grip(ctx, heldTick, "offhand"), start)));
         double[] correction = subtract(end, loose.apply(1.0 / length));
         return new MagnaRopeMotion.Rope(length, full, v -> {
            double distance = v * length;
            double[] original = loose.apply(v);
            if (distance <= 1.0) {
               return between(original, between(start, end, distance), weight);
            } else {
               double k = Math.max(0.0, 2.0 - distance);

               for (int i = 0; i < 3; i++) {
                  original[i] += correction[i] * weight * k;
               }

               return original;
            }
         });
      } else {
         return new MagnaRopeMotion.Rope(length, full, loose);
      }
   }

   private record Rope(double length, double full, DoubleFunction<double[]> point) {
      double station(double k, double offset) {
         double center = Math.max(0.5, this.length - 0.5 - k * Math.max(0.0, this.full - 1.0) / 19.0);
         return Math.min(1.0, Math.max(0.0, center + offset) / Math.max(this.length, 1.0E-6));
      }
   }
}
