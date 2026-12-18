package com.blockclover.combat.clash;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ClashContacts {
   private ClashContacts() {
   }

   public static boolean related(ClashTraits t, String a, String b) {
      ClashTraits.Piece pa = t.pieces().get(a);
      ClashTraits.Piece pb = t.pieces().get(b);
      return pa != null && pb != null
         ? b.equals(pa.union())
            || a.equals(pb.union())
            || ClashRules.advantaged(t, pa.element(), pb.element())
            || ClashRules.advantaged(t, pb.element(), pa.element())
         : false;
   }

   public static ClashContacts.Route route(ClashTraits t, boolean ally, boolean enemy, String a, String b) {
      ClashTraits.Piece pa = t.pieces().get(a);
      ClashTraits.Piece pb = t.pieces().get(b);
      if (pa == null || pb == null) {
         return ClashContacts.Route.NONE;
      } else if (ally) {
         return !b.equals(pa.union()) && !a.equals(pb.union()) ? ClashContacts.Route.NONE : ClashContacts.Route.UNION;
      } else if (!enemy) {
         return ClashContacts.Route.NONE;
      } else {
         return !ClashRules.advantaged(t, pa.element(), pb.element()) && !ClashRules.advantaged(t, pb.element(), pa.element())
            ? ClashContacts.Route.NONE
            : ClashContacts.Route.CLASH;
      }
   }

   public static boolean shadowed(List<ClashContacts.WaveCut> cuts, double reach, double side, double forward) {
      double angle = Math.atan2(side, forward);
      double dist = Math.hypot(side, forward);

      for (ClashContacts.WaveCut k : cuts) {
         if (dist
            > ClashRules.waveReach(
                  true, k.zoneOut(), reach, k.distance() * Math.cos(k.bearing() - angle), k.distance() * Math.sin(k.bearing() - angle), k.radius()
               )
               .stop()) {
            return true;
         }
      }

      return false;
   }

   public static boolean host(ClashTraits t, String host, String bolt) {
      ClashTraits.Piece p = t.pieces().get(host);
      return p != null && bolt.equals(p.union());
   }

   public static double share(int cost, int hitPoints) {
      return hitPoints <= 0 ? 1.0 : (double)cost / hitPoints;
   }

   public static ClashRules.BarrierHit spend(
      ClashTraits t, String move, ClashRules.Caster caster, String barrier, double share, double pool, double maxPool, double repeat
   ) {
      ClashTraits.Piece p = move == null ? null : t.pieces().get(move);
      if (p != null && !p.wave() && !p.zone()) {
         return ClashRules.hitBarrier(t, new ClashRules.Cast(move, caster), barrier, pool, repeat);
      } else {
         double cost = share * maxPool;
         boolean broken = cost >= pool - 1.0E-9;
         return new ClashRules.BarrierHit(broken ? 0.0 : pool - cost, cost, broken, broken ? 1.0 : 0.0, null, null);
      }
   }

   public record Key(int entity, String move, long start, int index) {
      public static final ClashContacts.Key NONE = new ClashContacts.Key(-1, "", 0L, 0);
   }

   public static final class PairMemory {
      private final Set<Set<ClashContacts.Key>> seen = new HashSet<>();

      public boolean first(ClashContacts.Key a, ClashContacts.Key b) {
         return this.seen.add(Set.of(a, b));
      }

      public void forget(ClashContacts.Key key) {
         this.seen.removeIf(pair -> pair.contains(key));
      }

      public boolean isEmpty() {
         return this.seen.isEmpty();
      }

      public void clear() {
         this.seen.clear();
      }
   }

   public static enum Route {
      NONE,
      CLASH,
      UNION;
   }

   public record WaveCut(double distance, double bearing, double radius, boolean zoneOut) {
   }
}
