package com.blockclover.combat.ai;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public record Condition(String is, double value, List<String> any, boolean not) {
   private static final FighterDef.Answer HEALING = observed(PlayerHabits.Habit.HEALING);
   private static final FighterDef.Answer TRADING = observed(PlayerHabits.Habit.TRADE);
   static final List<String> KNOWN = List.of(
      "target_casting",
      "cast_at_me",
      "target_swinging",
      "target_whiffed",
      "target_trading",
      "target_healing",
      "target_held",
      "target_low",
      "target_back_turned",
      "target_backing",
      "target_airborne",
      "wall_near",
      "self_low",
      "phase",
      "allies",
      "alone",
      "after_hit",
      "after_miss",
      "cast_interrupts",
      "since_attack",
      "since_attack_under",
      "ally_engaged",
      "ally_recovering",
      "ally_down",
      "clear_line",
      "target_knocked",
      "ward_exposed",
      "hurt_recently",
      "rushed",
      "target_camping",
      "target_melee"
   );

   private static FighterDef.Answer observed(PlayerHabits.Habit habit) {
      return new FighterDef.Answer(habit, 0.35, 0.65, 1.0, Map.of());
   }

   static Condition parse(JsonObject o, List<String> errors, String where) {
      String is = o.has("is") ? o.get("is").getAsString() : "";
      List<String> any = new ArrayList<>();
      if (o.has("phase")) {
         for (JsonElement e : o.get("phase").isJsonArray() ? o.getAsJsonArray("phase").asList() : List.of(o.get("phase"))) {
            any.add(e.getAsString());
         }
      }

      if (!KNOWN.contains(is)) {
         errors.add(where + ": unknown condition '" + is + "'");
      }

      if (is.equals("target_casting")) {
         for (String phase : any) {
            if (List.of(Snapshot.Cast.values()).stream().noneMatch(c -> c.name().equals(phase.toUpperCase(Locale.ROOT)))) {
               errors.add(where + ": unknown cast phase '" + phase + "'");
            }
         }
      }
      double fallback = switch (is) {
         case "target_whiffed" -> 3.2;
         case "target_low", "self_low" -> 0.4;
         case "wall_near" -> 2.0;
         case "allies", "ally_down" -> 1.0;
         case "cast_interrupts" -> 2.0;
         case "clear_line" -> 0.9;
         case "target_knocked" -> 20.0;
         case "ward_exposed" -> 8.0;
         case "hurt_recently" -> 24.0;
         case "rushed" -> 4.2;
         case "target_camping" -> 60.0;
         default -> 40.0;
      };
      return new Condition(is, o.has("value") ? o.get("value").getAsDouble() : fallback, List.copyOf(any), o.has("not") && o.get("not").getAsBoolean());
   }

   public boolean holds(Situation s) {
      boolean var10000 = this.not;
      String var2 = this.is;

      return var10000 != switch (var2) {
         case "target_casting" -> s.cast() != Snapshot.Cast.NONE && (this.any.isEmpty() || this.any.contains(s.cast().name().toLowerCase(Locale.ROOT)));
         case "cast_at_me" -> s.cast() != Snapshot.Cast.NONE && s.cast() != Snapshot.Cast.RECOVERY && s.facing() > 0.72;
         case "target_trading" -> s.habit().applyAsDouble(TRADING) >= 0.5;
         case "target_healing" -> s.habit().applyAsDouble(HEALING) >= 0.5;
         case "target_swinging" -> s.swinging();
         case "target_whiffed" -> s.swinging() && s.distance() > this.value;
         case "target_held" -> s.targetHeld();
         case "target_low" -> s.targetHealth() < this.value;
         case "target_back_turned" -> s.facing() < -0.2;
         case "target_backing" -> s.backing() > 0.08;
         case "target_airborne" -> s.targetAirborne();
         case "wall_near" -> s.wall().test(this.value);
         case "self_low" -> s.selfHealth() < this.value;
         case "phase" -> this.any.stream().anyMatch(s.phases()::contains);
         case "allies" -> s.pack() - 1 >= this.value;
         case "alone" -> s.pack() <= 1;
         case "after_hit" -> s.sinceHit() <= this.value;
         case "after_miss" -> s.sinceMiss() <= this.value;
         case "cast_interrupts" -> s.interruptedCasts() >= this.value;
         case "since_attack" -> s.sinceAttack() >= this.value;
         case "since_attack_under" -> s.sinceAttack() < this.value;
         case "ally_engaged" -> s.allies().engaged();
         case "ally_recovering" -> s.allies().recovering();
         case "ally_down" -> s.allies().down() >= this.value;
         case "clear_line" -> s.allies().clear().test(this.value);
         case "target_knocked" -> s.allies().sinceKnocked() <= this.value;
         case "ward_exposed" -> s.allies().wardGap() > this.value;
         case "hurt_recently" -> s.sinceHurt() <= this.value;
         case "rushed" -> s.distance() <= this.value && s.closingSpeed() > 0.14;
         case "target_melee" -> s.targetMelee();
         case "target_camping" -> s.camping() >= this.value;
         default -> false;
      };
   }

   @Override
   public String toString() {
      return (this.not ? "not " : "") + this.is + (this.any.isEmpty() ? "" : this.any);
   }
}
