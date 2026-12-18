package com.blockclover.magic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record CloverTargetLift(
   double from, double to, double land, double height, double spin, double orbit, String ease, double[] thrown, List<CloverTargetLift.Jolt> jolts
) {
   private static final double JOLT_TICKS = 4.0;

   public CloverTargetLift(double from, double to, double land, double height, double spin, double orbit, String ease, double[] thrown) {
      this(from, to, land, height, spin, orbit, ease, thrown, List.of());
   }

   @Nullable
   public static CloverTargetLift of(CloverMoveDef def) {
      if (!def.json().has("targetLift")) {
         return null;
      } else {
         JsonObject o = def.json().getAsJsonObject("targetLift");
         List<CloverTargetLift.Jolt> jolts = List.of();
         if (o.has("jolts") && o.get("jolts").isJsonArray()) {
            List<CloverTargetLift.Jolt> list = new ArrayList<>();

            for (JsonElement el : o.getAsJsonArray("jolts")) {
               JsonArray pair = el.getAsJsonArray();
               list.add(new CloverTargetLift.Jolt(pair.get(0).getAsDouble(), CloverMoveDef.numbers(pair.get(1).getAsJsonArray())));
            }

            jolts = List.copyOf(list);
         }

         return new CloverTargetLift(
            o.get("from").getAsDouble(),
            o.get("to").getAsDouble(),
            o.get("land").getAsDouble(),
            o.get("height").getAsDouble(),
            o.get("spin").getAsDouble(),
            o.get("orbit").getAsDouble(),
            o.get("ease").getAsString(),
            CloverMoveDef.numbers(o.getAsJsonArray("throw")),
            jolts
         );
      }
   }

   private double angle() {
      return (Math.PI * 2) * this.spin;
   }

   private double u() {
      return (Math.sqrt(this.thrown[1]) + Math.sqrt(this.thrown[1] + this.height)) / (this.land - this.to);
   }

   public double[] pos(double tick) {
      double a1 = this.angle();
      double[] at;
      if (tick <= this.from) {
         at = new double[]{0.0, 0.0, 0.0};
      } else if (tick < this.to) {
         double k = (tick - this.from) / (this.to - this.from);
         double e = CloverMoveCore.ease(this.ease, k);
         double a = a1 * k;
         at = CloverMoveCore.r6(new double[]{this.orbit * e * StrictMath.sin(a), this.height * e, this.orbit * e * StrictMath.cos(a)});
      } else {
         double d = this.land - this.to;
         double s = Math.min(tick, this.land) - this.to;
         double px = this.orbit * StrictMath.sin(a1);
         double pz = this.orbit * StrictMath.cos(a1);
         double u = this.u();
         double y = Math.max(0.0, this.height + 2.0 * u * Math.sqrt(this.thrown[1]) * s - u * u * s * s);
         at = CloverMoveCore.r6(new double[]{px + (this.thrown[0] - px) * s / d, s >= d ? 0.0 : y, pz + (this.thrown[2] - pz) * s / d});
      }

      if (!this.jolts.isEmpty()) {
         for (CloverTargetLift.Jolt j : this.jolts) {
            if (tick >= j.tick && tick < j.tick + 4.0) {
               double k = 1.0 - (tick - j.tick) / 4.0;
               double w = k * k;
               at[0] += j.vec[0] * w;
               at[1] += j.vec[1] * w;
               at[2] += j.vec[2] * w;
            }
         }

         at = CloverMoveCore.r6(at);
      }

      return at;
   }

   public double yaw(double tick) {
      double a1 = this.angle();
      double w = a1 / (this.to - this.from);
      if (tick <= this.from) {
         return 0.0;
      } else if (tick < this.to) {
         return CloverMoveCore.round6(a1 * ((tick - this.from) / (this.to - this.from)));
      } else {
         double d = this.land - this.to;
         double s = Math.min(tick, this.land) - this.to;
         return CloverMoveCore.round6(a1 + w * s * (1.0 - s / (2.0 * d)));
      }
   }

   public double[] release() {
      double d = this.land - this.to;
      return new double[]{
         (this.thrown[0] - this.orbit * StrictMath.sin(this.angle())) / d,
         2.0 * this.u() * Math.sqrt(this.thrown[1]),
         (this.thrown[2] - this.orbit * StrictMath.cos(this.angle())) / d
      };
   }

   public record Jolt(double tick, double[] vec) {
   }
}
