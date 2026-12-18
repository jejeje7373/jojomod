package com.blockclover.magic;

import com.google.gson.JsonObject;
import java.util.List;

public record CloverFlankTrail(List<Double> births, double life) {
   public static CloverFlankTrail read(JsonObject swordAbility) {
      JsonObject trail = swordAbility.getAsJsonObject("flankTrail");
      return new CloverFlankTrail(trail.getAsJsonArray("births").asList().stream().map(value -> value.getAsDouble()).toList(), trail.get("life").getAsDouble());
   }

   public double age(int stamp, double tick) {
      return (tick - this.births.get(stamp)) / this.life;
   }

   public boolean visible(int stamp, double tick, boolean firstPerson) {
      double age = this.age(stamp, tick);
      return !firstPerson && age >= 0.07 && age < 1.0;
   }

   public double end() {
      return this.births.getLast() + this.life;
   }
}
