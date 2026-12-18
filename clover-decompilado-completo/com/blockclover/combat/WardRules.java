package com.blockclover.combat;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

public final class WardRules {
   private WardRules() {
   }

   public static boolean live(@Nullable WardRules.Ward w, long now) {
      return w != null && !w.broken && now < w.until;
   }

   public static WardRules.Taken take(@Nullable WardRules.Ward w, long now, float damage, boolean antiMagic) {
      if (!live(w, now)) {
         return new WardRules.Taken(damage, false, false);
      } else {
         w.left = w.left - (antiMagic ? w.left : damage);
         w.blows--;
         w.broken = w.left <= 1.0E-6 || w.blows <= 0;
         return new WardRules.Taken(0.0F, true, w.broken);
      }
   }

   public record Taken(float passed, boolean absorbed, boolean broke) {
   }

   public static final class Ward {
      public final UUID caster;
      public final long until;
      public final double absorb;
      public final int stagger;
      public final String burst;
      public final String move;
      double left;
      int blows;
      boolean broken;

      public Ward(UUID caster, double absorb, int blows, long until, int stagger, String burst) {
         this(caster, absorb, blows, until, stagger, burst, "");
      }

      public Ward(UUID caster, double absorb, int blows, long until, int stagger, String burst, String move) {
         this.move = move;
         this.caster = caster;
         this.absorb = absorb;
         this.left = absorb;
         this.blows = Math.max(1, blows);
         this.until = until;
         this.stagger = stagger;
         this.burst = burst;
      }

      public double share() {
         return this.absorb <= 0.0 ? 0.0 : Math.clamp(this.left / this.absorb, 0.0, 1.0);
      }
   }
}
