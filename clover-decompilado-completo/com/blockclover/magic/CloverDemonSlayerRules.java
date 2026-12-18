package com.blockclover.magic;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

public final class CloverDemonSlayerRules {
   private static final CloverDemonSlayerRules.Kit KIT = load();
   public static final double STRING_RATE = KIT.swordString == null ? 1.0 : KIT.swordString.rate;
   public static final int MARK_TICKS = KIT.fracture.durationTicks;
   public static final int FLANK_WINDOW = KIT.fracture.flankWindowTicks;
   public static final int MAX_MARKS = KIT.fracture.cap;
   public static final double GROUND_SPEED_BONUS = KIT.passive.groundSpeedBonus;

   private CloverDemonSlayerRules() {
   }

   private static CloverDemonSlayerRules.Kit load() {
      String path = "/data/blockclover/combat/asta_demon_slayer_kit.json";

      try {
         CloverDemonSlayerRules.Kit var2;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(CloverDemonSlayerRules.class.getResourceAsStream(path), path), StandardCharsets.UTF_8
            )) {
            var2 = (CloverDemonSlayerRules.Kit)new Gson().fromJson(reader, CloverDemonSlayerRules.Kit.class);
         }

         return var2;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   public static boolean strained(boolean wasActive, boolean drawn, float hp, float maximum) {
      float threshold = maximum * (float)(wasActive ? KIT.passive.releaseHealth : KIT.passive.enterHealth);
      return drawn && hp > 0.0F && hp <= threshold;
   }

   public static double rate(boolean strained) {
      return STRING_RATE * (strained ? KIT.passive.meleeRate : 1.0);
   }

   public static double damage(boolean strained, int spentMarks) {
      return (strained ? 1.0 + KIT.passive.damageBonus : 1.0) * (1.0 + KIT.fracture.slamBonusPerMark * Math.clamp((long)spentMarks, 0, MAX_MARKS));
   }

   private record Fracture(int cap, int durationTicks, double slamBonusPerMark, int flankWindowTicks) {
   }

   private record Kit(CloverDemonSlayerRules.Passive passive, CloverDemonSlayerRules.Fracture fracture, CloverDemonSlayerRules.SwordString swordString) {
   }

   public record Mark(int count, long until, int span) {
      public Mark(int count, long until) {
         this(count, until, CloverDemonSlayerRules.MARK_TICKS);
      }

      public int countAt(long now) {
         return this.until > now ? this.count : 0;
      }

      public CloverDemonSlayerRules.Mark gain(long now, int amount) {
         return this.gain(now, amount, CloverDemonSlayerRules.MARK_TICKS);
      }

      public CloverDemonSlayerRules.Mark gain(long now, int amount, int durationTicks) {
         int duration = Math.max(1, durationTicks);
         return new CloverDemonSlayerRules.Mark(Math.min(CloverDemonSlayerRules.MAX_MARKS, this.countAt(now) + amount), now + duration, duration);
      }

      public CloverDemonSlayerRules.Mark extend(long now, int extraTicks) {
         if (this.countAt(now) > 0 && extraTicks > 0) {
            long nextUntil = this.until + extraTicks;
            int nextSpan = (int)Math.max((long)this.span, nextUntil - now);
            return new CloverDemonSlayerRules.Mark(this.count, nextUntil, nextSpan);
         } else {
            return this;
         }
      }
   }

   private record Passive(double enterHealth, double releaseHealth, double damageBonus, double groundSpeedBonus, double meleeRate) {
   }

   private record SwordString(double rate) {
   }
}
