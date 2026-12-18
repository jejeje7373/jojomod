package com.blockclover.combat;

import com.google.gson.JsonObject;

public final class PoiseRules {
   private static final long NEVER = -4611686018427387904L;

   private PoiseRules() {
   }

   public static double value(PoiseRules.Meter m, long now, PoiseRules.Config c) {
      long quiet = now - m.lastHit - c.delay();
      return quiet >= 0L && !(m.value <= 0.0) ? Math.max(0.0, m.value - (quiet / Math.max(1, c.every()) + 1L) * c.drain()) : Math.max(0.0, m.value);
   }

   public static double of(Strike s, PoiseRules.Config c) {
      return s.poise() >= 0.0 ? s.poise() : (s.kind() == Strike.Kind.HAND ? c.hand() : c.move());
   }

   public static double scaled(double amount, boolean guarded, boolean armoured, PoiseRules.Config c) {
      if (amount <= 0.0) {
         return 0.0;
      } else {
         if (guarded) {
            amount = Math.max(0.5, Math.floor(amount * c.guard() * 2.0) / 2.0);
         }

         return armoured ? amount * c.armour() : amount;
      }
   }

   public static boolean add(PoiseRules.Meter m, long now, double amount, double max, PoiseRules.Config c) {
      if (!(max <= 0.0) && !(amount <= 0.0) && !staggered(m, now)) {
         double v = value(m, now, c) + amount;
         m.lastHit = now;
         if (v >= max - 1.0E-9) {
            m.value = 0.0;
            m.staggers++;
            return true;
         } else {
            m.value = v;
            return false;
         }
      } else {
         return false;
      }
   }

   public static void stagger(StunRules.Clock clock, PoiseRules.Meter m, long now, int ticks) {
      m.staggerUntil = now + ticks;
      clock.armourUntil = Math.min(clock.armourUntil, now);
      clock.attackArmourUntil = Math.min(clock.attackArmourUntil, now);
      clock.guardUntil = Math.min(clock.guardUntil, now);
      clock.parryUntil = Math.min(clock.parryUntil, now);
      clock.openUntil = Math.max(clock.openUntil, now + ticks);
      clock.blows.clear();
   }

   public static boolean staggered(PoiseRules.Meter m, long now) {
      return now < m.staggerUntil;
   }

   public static int staggerTicks(CombatTable.Kit kit, PoiseRules.Config c) {
      return (int)kit.num("staggerTicks", kit.kind().equals("boss") ? c.boss() : c.stagger());
   }

   public record Config(double drain, int every, int delay, double guard, double armour, double hand, double move, int stagger, int boss) {
      public static final PoiseRules.Config DEFAULT = new PoiseRules.Config(1.0, 10, 50, 0.5, 1.5, 1.0, 2.0, 40, 50);

      static PoiseRules.Config parse(JsonObject o) {
         PoiseRules.Config d = DEFAULT;
         return new PoiseRules.Config(
            num(o, "drain", d.drain),
            (int)num(o, "every", d.every),
            (int)num(o, "delay", d.delay),
            num(o, "guard", d.guard),
            num(o, "armour", d.armour),
            num(o, "hand", d.hand),
            num(o, "move", d.move),
            (int)num(o, "stagger", d.stagger),
            (int)num(o, "boss", d.boss)
         );
      }

      private static double num(JsonObject o, String key, double fallback) {
         return o.has(key) ? o.get(key).getAsDouble() : fallback;
      }
   }

   public static final class Meter {
      double value;
      long lastHit = -4611686018427387904L;
      long staggerUntil = -4611686018427387904L;
      int staggers;

      public int staggers() {
         return this.staggers;
      }
   }
}
