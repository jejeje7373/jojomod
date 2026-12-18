package com.blockclover.combat.clash;

import java.util.List;

public final class ClashRules {
   private ClashRules() {
   }

   public static double rank(ClashTraits t, double level) {
      return 1.0 + t.tuning().rankPerLevel() * (Math.max(1.0, level) - 1.0);
   }

   public static boolean advantaged(ClashTraits t, String a, String b) {
      return t.advantage().getOrDefault(a, List.of()).contains(b);
   }

   public static double matchup(ClashTraits t, String a, String b) {
      return advantaged(t, a, b) ? t.tuning().matchup() : 1.0;
   }

   public static double weight(ClashTraits t, String move) {
      ClashTraits.Piece p = t.pieces().get(move);
      if (p == null) {
         throw new IllegalArgumentException("no clash traits for " + move);
      } else {
         return p.mana() / p.pieces();
      }
   }

   public static double base(ClashTraits t, ClashRules.Cast cast, double repeatScale) {
      return (cast.weight() != null ? cast.weight() : weight(t, cast.move())) * rank(t, cast.caster().level()) * cast.caster().power() * repeatScale;
   }

   public static double base(ClashTraits t, ClashRules.Cast cast) {
      return base(t, cast, 1.0);
   }

   public static ClashRules.Cast zone(ClashTraits t, String zoneMove, ClashRules.Cast source) {
      return new ClashRules.Cast(zoneMove, source.caster(), false, source.weight() != null ? source.weight() : weight(t, source.move()));
   }

   public static double strength(ClashTraits t, ClashRules.Cast cast, String vsElement, double repeatScale) {
      return base(t, cast, repeatScale) * matchup(t, t.pieces().get(cast.move()).element(), vsElement);
   }

   public static ClashRules.Survivor survivor(ClashTraits t, String move, double f, boolean identity) {
      ClashTraits.Piece p = t.pieces().get(move);
      ClashTraits.Tuning u = t.tuning();
      boolean control = f >= u.controlFloor();
      return new ClashRules.Survivor(
         f, f, u.areaFloor() + (1.0 - u.areaFloor()) * f, control, control ? f : 0.0, f >= u.controlFloor() || identity && p.status() != null, f
      );
   }

   public static ClashRules.Resolve resolve(ClashTraits t, ClashRules.Cast a, ClashRules.Cast b) {
      return resolve(t, a, b, 1.0, 1.0);
   }

   public static ClashRules.Resolve resolve(ClashTraits t, ClashRules.Cast a, ClashRules.Cast b, double repeatA, double repeatB) {
      if (a.anti() && !b.anti()) {
         return new ClashRules.Resolve(ClashRules.Kind.CUT, "a", Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, 0.0, 1.0, null, null);
      } else if (b.anti() && !a.anti()) {
         return new ClashRules.Resolve(ClashRules.Kind.CUT, "b", Double.POSITIVE_INFINITY, 0.0, Double.POSITIVE_INFINITY, 1.0, null, null);
      } else {
         String ea = t.pieces().get(a.move()).element();
         String eb = t.pieces().get(b.move()).element();
         if (!advantaged(t, ea, eb) && !advantaged(t, eb, ea)) {
            return new ClashRules.Resolve(ClashRules.Kind.NONE, null, 1.0, 0.0, 0.0, 1.0, null, null);
         } else {
            double sa = strength(t, a, eb, repeatA);
            double sb = strength(t, b, ea, repeatB);
            double hi = Math.max(sa, sb);
            double lo = Math.min(sa, sb);
            double ratio = hi / lo;
            if (ratio < t.tuning().tieRatio()) {
               return new ClashRules.Resolve(ClashRules.Kind.TIE, null, ratio, sa, sb, 0.0, null, null);
            } else {
               boolean aWins = sa > sb;
               ClashRules.Cast w = aWins ? a : b;
               String we = aWins ? ea : eb;
               String le = aWins ? eb : ea;
               double f = 1.0 - lo / hi;
               return new ClashRules.Resolve(ClashRules.Kind.CARRY, aWins ? "a" : "b", ratio, sa, sb, 1.0, f, survivor(t, w.move(), 1.0, advantaged(t, we, le)));
            }
         }
      }
   }

   public static double barrierPool(ClashTraits t, String barrier, ClashRules.Caster caster) {
      return t.tuning().barrierPerMana() * t.barriers().get(barrier).mana() * rank(t, caster.level()) * caster.power();
   }

   public static double barrierCost(ClashTraits t, ClashRules.Cast cast, String barrier, double repeatScale) {
      String pe = t.pieces().get(cast.move()).element();
      String be = t.barriers().get(barrier).element();
      return base(t, cast, repeatScale) * matchup(t, pe, be) / matchup(t, be, pe);
   }

   public static ClashRules.BarrierHit hitBarrier(ClashTraits t, ClashRules.Cast cast, String barrier, double pool, double repeatScale) {
      double cost = barrierCost(t, cast, barrier, repeatScale);
      if (cost < pool) {
         return new ClashRules.BarrierHit(pool - cost, cost, false, 0.0, null, null);
      } else {
         double margin = (cost - pool) / cost;
         return new ClashRules.BarrierHit(0.0, cost, true, margin > 0.0 ? 1.0 : 0.0, margin, margin > 0.0 ? survivor(t, cast.move(), 1.0, false) : null);
      }
   }

   public static ClashRules.BarrierHit hitBarrier(ClashTraits t, ClashRules.Cast cast, String barrier, double pool) {
      return hitBarrier(t, cast, barrier, pool, 1.0);
   }

   public static double repeatScale(ClashTraits t, Double sinceFirstClash) {
      return sinceFirstClash != null && sinceFirstClash <= t.tuning().repeatWindow() ? t.tuning().repeatScale() : 1.0;
   }

   public static ClashRules.Union union(ClashTraits t, ClashRules.Cast fireball, ClashRules.Cast bolt) {
      ClashTraits.Tuning u = t.tuning();
      ClashTraits.Piece fp = t.pieces().get(fireball.move());
      ClashTraits.Piece bp = t.pieces().get(bolt.move());
      return !bolt.move().equals(fp.union())
         ? null
         : new ClashRules.Union(
            (fp.damage() * fireball.caster().power() + bp.damage() * bolt.caster().power()) * u.unionBonus(),
            fp.damage() * fireball.caster().power(),
            u.unionRadius(),
            (base(t, fireball) + base(t, bolt)) * u.unionBonus(),
            u.unionLockout()
         );
   }

   public static ClashRules.SegmentMeet segmentsMeet(double[] p0, double[] p1, double[] q0, double[] q1, double rp, double rq) {
      double[] d = new double[3];
      double[] v = new double[3];
      double[] g = new double[3];

      for (int i = 0; i < 3; i++) {
         d[i] = p0[i] - q0[i];
         v[i] = p1[i] - p0[i] - (q1[i] - q0[i]);
      }

      double vv = v[0] * v[0] + v[1] * v[1] + v[2] * v[2];
      double s = vv > 1.0E-12 ? Math.min(1.0, Math.max(0.0, -(d[0] * v[0] + d[1] * v[1] + d[2] * v[2]) / vv)) : 0.0;

      for (int i = 0; i < 3; i++) {
         g[i] = d[i] + s * v[i];
      }

      double dist = Math.sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2]);
      return new ClashRules.SegmentMeet(dist <= rp + rq, s, dist);
   }

   public static boolean bladeMeets(ClashTraits.Cut arc, double[] at, double radius, double[] forward) {
      if (!(at[1] + radius < arc.base()) && !(at[1] - radius > arc.top())) {
         double flat = Math.hypot(at[0], at[2]);
         if (flat <= radius + arc.bearer()) {
            return true;
         } else {
            double along = (forward[0] * at[0] + forward[1] * at[2]) / flat;
            double half = arc.angle() / 2.0 * Math.PI / 180.0 + Math.asin(Math.min(1.0, radius / flat));
            return flat - radius <= arc.reach() && Math.acos(Math.max(-1.0, Math.min(1.0, along))) <= half;
         }
      } else {
         return false;
      }
   }

   public static boolean bladeLive(ClashTraits.Cut arc, double since) {
      return since >= -arc.before() && since <= arc.after();
   }

   public static ClashRules.WaveMeet waveMeetsZone(ClashTraits t, ClashRules.Cast wave, ClashRules.Cast zoneCast) {
      ClashRules.Resolve r = resolve(t, wave, zoneCast);
      if (r.kind() == ClashRules.Kind.NONE) {
         return new ClashRules.WaveMeet(r, false, false, 1.0, null);
      } else {
         boolean waveWins = r.kind() == ClashRules.Kind.CARRY && "a".equals(r.winner());
         boolean zoneWins = r.kind() == ClashRules.Kind.CARRY && "b".equals(r.winner());
         return new ClashRules.WaveMeet(r, !zoneWins, !waveWins, zoneWins ? r.keep().linger() : 0.0, waveWins ? r.keep() : null);
      }
   }

   public static ClashRules.NestHit waveHitsNest(ClashTraits t, ClashRules.Cast wave, double pool) {
      return waveHitsNest(t, wave, pool, "noelle_sea_dragons_nest");
   }

   public static ClashRules.NestHit waveHitsNest(ClashTraits t, ClashRules.Cast wave, double pool, String barrier) {
      ClashRules.BarrierHit hit = hitBarrier(t, wave, barrier, pool);
      boolean freezes = advantaged(t, t.pieces().get(wave.move()).element(), t.barriers().get(barrier).element());
      return new ClashRules.NestHit(hit, freezes && !hit.broken() ? new ClashRules.Freeze(t.tuning().breachWidth(), t.tuning().breachTicks()) : null);
   }

   public static boolean strikeMelts(ClashTraits t, ClashRules.Cast burst, ClashRules.Cast strike) {
      return strikeMelts(t, burst, strike, resolve(t, burst, strike));
   }

   public static boolean strikeMelts(ClashTraits t, ClashRules.Cast burst, ClashRules.Cast strike, ClashRules.Resolve r) {
      return r.kind() == ClashRules.Kind.TIE || r.kind() != ClashRules.Kind.NONE && "a".equals(r.winner());
   }

   public static ClashRules.Reach waveReach(boolean waveStops, boolean zoneOut, double reach, double along, double across, double radius) {
      double h2 = radius * radius - across * across;
      if (!(h2 <= 0.0) && !(along + Math.sqrt(h2) <= 0.0)) {
         double near = Math.max(0.0, along - Math.sqrt(h2));
         double far = along + Math.sqrt(h2);
         if (near >= reach) {
            return new ClashRules.Reach(reach, null);
         } else {
            return !waveStops ? new ClashRules.Reach(reach, near) : new ClashRules.Reach(Math.min(reach, zoneOut ? far : near), null);
         }
      } else {
         return new ClashRules.Reach(reach, null);
      }
   }

   public static boolean breachOpen(ClashRules.Breach breach, double[] point, double tick) {
      return tick >= breach.t()
         && tick < breach.t() + breach.ticks()
         && Math.hypot(point[0] - breach.at()[0], point[2] - breach.at()[2]) <= breach.width() / 2.0;
   }

   public static Double skimAt(ClashTraits t, double[] p0, double[] p1, double r, double[] zoneAt, double zoneRadius) {
      return skimAt(t, p0, p1, r, zoneAt, zoneRadius, 16);
   }

   public static Double skimAt(ClashTraits t, double[] p0, double[] p1, double r, double[] zoneAt, double zoneRadius, int steps) {
      for (int i = 0; i <= steps; i++) {
         double s = (double)i / steps;
         double x = p0[0] + (p1[0] - p0[0]) * s;
         double y = p0[1] + (p1[1] - p0[1]) * s;
         double z = p0[2] + (p1[2] - p0[2]) * s;
         if (Math.hypot(x - zoneAt[0], z - zoneAt[2]) <= zoneRadius + r && y - r - zoneAt[1] <= t.tuning().skimHeight()) {
            return s;
         }
      }

      return null;
   }

   public static ClashRules.SkimMeet skimZone(ClashTraits t, ClashRules.Cast piece, ClashRules.Cast zoneCast) {
      ClashRules.Resolve r = resolve(t, piece, zoneCast);
      if (r.kind() == ClashRules.Kind.NONE) {
         return new ClashRules.SkimMeet(r, false, false, 1.0, null);
      } else {
         boolean pieceWins = r.kind() == ClashRules.Kind.CARRY && "a".equals(r.winner());
         boolean zoneWins = r.kind() == ClashRules.Kind.CARRY && "b".equals(r.winner());
         return new ClashRules.SkimMeet(r, !zoneWins, !pieceWins, zoneWins ? r.keep().linger() : 0.0, pieceWins ? r.keep() : null);
      }
   }

   public record BarrierHit(double pool, double cost, boolean broken, double f, Double margin, ClashRules.Survivor keep) {
   }

   public record Breach(double[] at, double t, double width, double ticks) {
   }

   public record Cast(String move, ClashRules.Caster caster, boolean anti, Double weight) {
      public Cast(String move, ClashRules.Caster caster) {
         this(move, caster, false, null);
      }
   }

   public record Caster(double level, double power) {
   }

   public record Freeze(double width, double ticks) {
   }

   public static enum Kind {
      NONE,
      CUT,
      TIE,
      CARRY;
   }

   public record NestHit(ClashRules.BarrierHit hit, ClashRules.Freeze breach) {
   }

   public record Reach(double stop, Double weakFrom) {
   }

   public record Resolve(ClashRules.Kind kind, String winner, double ratio, double sa, double sb, double f, Double margin, ClashRules.Survivor keep) {
   }

   public record SegmentMeet(boolean meet, double s, double dist) {
   }

   public record SkimMeet(ClashRules.Resolve r, boolean zoneOut, boolean pieceEnds, double zoneLinger, ClashRules.Survivor pieceKeep) {
   }

   public record Survivor(double f, double damage, double area, boolean control, double controlTime, boolean status, double linger) {
   }

   public record Union(double damage, double alone, double radius, double strength, double lockout) {
   }

   public record WaveMeet(ClashRules.Resolve r, boolean zoneOut, boolean waveStops, double zoneLinger, ClashRules.Survivor waveKeep) {
   }
}
