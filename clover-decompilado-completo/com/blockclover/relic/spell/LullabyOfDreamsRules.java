package com.blockclover.relic.spell;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

public final class LullabyOfDreamsRules {
   private static final double EPS = 1.0E-9;

   private LullabyOfDreamsRules() {
   }

   public static double wrapDeg(double deg) {
      double a = ((deg + 180.0) % 360.0 + 360.0) % 360.0 - 180.0;
      return a <= -180.0 ? a + 360.0 : a;
   }

   public static double stepYaw(double currentYawDeg, double targetYawDeg, double maxTurnDeg) {
      double delta = wrapDeg(targetYawDeg - currentYawDeg);
      return Math.abs(delta) <= maxTurnDeg ? wrapDeg(targetYawDeg) : wrapDeg(currentYawDeg + Math.signum(delta) * maxTurnDeg);
   }

   public static double[] forward(double yawDeg) {
      double r = Math.toRadians(yawDeg);
      return new double[]{Math.sin(r), -Math.cos(r)};
   }

   public static boolean inCone(LullabyOfDreamsRules.Params spell, double[] origin, double yawDeg, double[] p) {
      double dx = p[0] - origin[0];
      double dy = p[1] - origin[1];
      double dz = p[2] - origin[2];
      if (!(dy < -spell.heightBelowBlocks() - 1.0E-9) && !(dy > spell.heightAboveBlocks() + 1.0E-9)) {
         double dist = Math.hypot(dx, dz);
         if (dist > spell.reachBlocks() + 1.0E-9) {
            return false;
         } else if (dist <= 0.35) {
            return true;
         } else {
            double[] fwd = forward(yawDeg);
            double cos = (dx * fwd[0] + dz * fwd[1]) / dist;
            return cos + 1.0E-9 >= Math.cos(Math.toRadians(spell.halfAngleDeg()));
         }
      } else {
         return false;
      }
   }

   public static LullabyOfDreamsRules.ConeWarning warning(LullabyOfDreamsRules.Params spell, int age, double[] origin, double yawDeg) {
      return age >= -spell.warnLeadTicks() && age < spell.channelTicks()
         ? new LullabyOfDreamsRules.ConeWarning((double[])origin.clone(), yawDeg, spell.reachBlocks(), spell.halfAngleDeg())
         : null;
   }

   public static boolean onDamage(LullabyOfDreamsRules.Cast cast, String bodyId, double damageHp) {
      if (!(damageHp > 0.0)) {
         return false;
      } else if (cast.sleepUntil.remove(bodyId) == null) {
         return false;
      } else {
         cast.streaks.remove(bodyId);
         return true;
      }
   }

   public static boolean isAsleep(LullabyOfDreamsRules.Cast cast, String bodyId, int age) {
      Integer until = cast.sleepUntil.get(bodyId);
      return until != null && age < until;
   }

   public static double slowOf(LullabyOfDreamsRules.Params spell, LullabyOfDreamsRules.Cast cast, String bodyId, int age) {
      Integer until = cast.bossSlowUntil.get(bodyId);
      return until != null && age < until ? spell.bossSlow() : 0.0;
   }

   public static List<LullabyOfDreamsRules.Event> tickCone(
      LullabyOfDreamsRules.Params spell,
      LullabyOfDreamsRules.Cast cast,
      int age,
      double[] origin,
      double targetYawDeg,
      List<LullabyOfDreamsRules.Body> bodies,
      Predicate<LullabyOfDreamsRules.Body> isAlly,
      Predicate<LullabyOfDreamsRules.Body> isBoss,
      BiPredicate<double[], double[]> blocked
   ) {
      List<LullabyOfDreamsRules.Event> events = new ArrayList<>();
      cast.inside.clear();
      cast.sleepUntil.entrySet().removeIf(e -> age >= e.getValue());
      cast.bossSlowUntil.entrySet().removeIf(e -> age >= e.getValue());
      if (age >= 0 && age < spell.channelTicks()) {
         cast.origin = (double[])origin.clone();
         cast.yawDeg = age == 0 ? wrapDeg(targetYawDeg) : stepYaw(cast.yawDeg, targetYawDeg, spell.turnRateDegPerTick());
         Set<String> present = new HashSet<>();

         for (LullabyOfDreamsRules.Body b : bodies) {
            if (!b.id().equals(cast.casterId) && !isAlly.test(b)) {
               boolean hit = inCone(spell, cast.origin, cast.yawDeg, b.pos()) && !blocked.test(cast.origin, b.pos());
               if (!hit) {
                  cast.streaks.remove(b.id());
               } else {
                  present.add(b.id());
                  cast.inside.add(b.id());
                  if (!isAsleep(cast, b.id(), age)) {
                     Integer immune = cast.immuneUntil.get(b.id());
                     if (immune == null || age >= immune) {
                        int next = cast.streaks.getOrDefault(b.id(), 0) + 1;
                        if (next >= spell.sleepAfterTicks()) {
                           cast.streaks.remove(b.id());
                           if (isBoss.test(b)) {
                              cast.bossSlowUntil.put(b.id(), age + spell.bossSlowTicks());
                              cast.immuneUntil.put(b.id(), age + spell.bossSlowTicks());
                              events.add(new LullabyOfDreamsRules.Event(b.id(), "boss_slow", spell.bossSlowTicks(), spell.bossSlow()));
                           } else {
                              cast.sleepUntil.put(b.id(), age + spell.sleepTicks());
                              cast.immuneUntil.put(b.id(), age + spell.sleepTicks() + spell.immunityTicks());
                              events.add(new LullabyOfDreamsRules.Event(b.id(), "sleep", spell.sleepTicks(), 0.0));
                           }
                        } else {
                           cast.streaks.put(b.id(), next);
                        }
                     }
                  }
               }
            }
         }

         cast.streaks.keySet().removeIf(id -> !present.contains(id));
         return events;
      } else {
         cast.streaks.clear();
         return events;
      }
   }

   public record Body(String id, double[] pos) {
   }

   public static final class Cast {
      public final String casterId;
      public double[] origin;
      public double yawDeg;
      public final Map<String, Integer> streaks = new HashMap<>();
      public final Map<String, Integer> sleepUntil = new HashMap<>();
      public final Map<String, Integer> bossSlowUntil = new HashMap<>();
      public final Map<String, Integer> immuneUntil = new HashMap<>();
      public final Set<String> inside = new HashSet<>();

      public Cast(String casterId, double[] origin, double yawDeg) {
         this.casterId = casterId;
         this.origin = (double[])origin.clone();
         this.yawDeg = LullabyOfDreamsRules.wrapDeg(yawDeg);
      }
   }

   public record ConeWarning(double[] origin, double yawDeg, double reach, double halfAngleDeg) {
   }

   public record Event(String id, String kind, int ticks, double slow) {
   }

   public record Params(
      double reachBlocks,
      double halfAngleDeg,
      double turnRateDegPerTick,
      double heightBelowBlocks,
      double heightAboveBlocks,
      int warnLeadTicks,
      int channelTicks,
      int sleepAfterTicks,
      int sleepTicks,
      double bossSlow,
      int bossSlowTicks,
      int immunityTicks
   ) {
      public static final Codec<LullabyOfDreamsRules.Params> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.DOUBLE.fieldOf("reachBlocks").forGetter(LullabyOfDreamsRules.Params::reachBlocks),
               Codec.DOUBLE.fieldOf("halfAngleDeg").forGetter(LullabyOfDreamsRules.Params::halfAngleDeg),
               Codec.DOUBLE.fieldOf("turnRateDegPerTick").forGetter(LullabyOfDreamsRules.Params::turnRateDegPerTick),
               Codec.DOUBLE.fieldOf("heightBelowBlocks").forGetter(LullabyOfDreamsRules.Params::heightBelowBlocks),
               Codec.DOUBLE.fieldOf("heightAboveBlocks").forGetter(LullabyOfDreamsRules.Params::heightAboveBlocks),
               Codec.INT.fieldOf("warnLeadTicks").forGetter(LullabyOfDreamsRules.Params::warnLeadTicks),
               Codec.INT.fieldOf("channelTicks").forGetter(LullabyOfDreamsRules.Params::channelTicks),
               Codec.INT.fieldOf("sleepAfterTicks").forGetter(LullabyOfDreamsRules.Params::sleepAfterTicks),
               Codec.INT.fieldOf("sleepTicks").forGetter(LullabyOfDreamsRules.Params::sleepTicks),
               Codec.DOUBLE.fieldOf("bossSlow").forGetter(LullabyOfDreamsRules.Params::bossSlow),
               Codec.INT.fieldOf("bossSlowTicks").forGetter(LullabyOfDreamsRules.Params::bossSlowTicks),
               Codec.INT.fieldOf("immunityTicks").forGetter(LullabyOfDreamsRules.Params::immunityTicks)
            )
            .apply(i, LullabyOfDreamsRules.Params::new)
      );
   }
}
