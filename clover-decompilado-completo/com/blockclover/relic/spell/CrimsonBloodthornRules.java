package com.blockclover.relic.spell;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class CrimsonBloodthornRules {
   public static final String MOVE = "scroll_crimson_bloodthorn";
   public static final double RANGE = 16.0;
   public static final double CONE_DEG = 11.0;
   public static final double LATERAL_MAX = 1.9;
   public static final double EYE_HEIGHT = 1.8;
   public static final double SPREAD = 5.0;
   public static final int EXTRA = 2;
   public static final int MAX_RINGS = 3;
   public static final double RADIUS = 1.4;
   public static final float DAMAGE = 12.0F;
   public static final double HEAL_SHARE = 0.4;
   public static final int EMERGE = 12;
   public static final int RELEASE = 14;
   public static final int LOCK = 20;
   public static final int ERUPT = 32;
   public static final int DISSIPATE = 72;
   public static final int END = 100;
   public static final int LOCK_LEAD = 12;
   public static final double LEAD_MAX = 3.6;
   public static final double STOP_GAP = 1.2;
   public static final double VEL_SMOOTH = 0.5;
   public static final double STEP_MAX = 0.65;
   public static final double HIT_DOWN = 1.0;
   public static final double HIT_UP = 2.8;
   private static final double EPS = 1.0E-8;
   private static final double MIN_COS = Math.cos(Math.toRadians(11.0)) - 1.0E-8;

   private CrimsonBloodthornRules() {
   }

   private static double level(double[] a, double[] b) {
      return Math.hypot(a[0] - b[0], a[2] - b[2]);
   }

   @Nullable
   public static CrimsonBloodthornRules.Fighter pickPrimary(
      List<CrimsonBloodthornRules.Fighter> fighters, CrimsonBloodthornRules.Fighter caster, double[] eye, double[] dir
   ) {
      double len = Math.sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2]);
      if (len < 1.0E-8) {
         return null;
      } else {
         double ux = dir[0] / len;
         double uy = dir[1] / len;
         double uz = dir[2] / len;
         double flatLen = Math.hypot(ux, uz);
         CrimsonBloodthornRules.Fighter best = null;
         double bestCos = -2.0;
         double bestDist = Double.POSITIVE_INFINITY;

         for (CrimsonBloodthornRules.Fighter f : fighters) {
            if (!f.id().equals(caster.id()) && !f.side().equals(caster.side()) && !f.hidden()) {
               double dist = level(caster.pos(), f.pos());
               if (!(dist > 16.00000001)) {
                  double tx = f.pos()[0] - eye[0];
                  double tz = f.pos()[2] - eye[2];
                  double flat = Math.hypot(tx, tz);
                  double rayY = flatLen > 1.0E-6 ? eye[1] + uy * (flat / flatLen) : f.pos()[1] + 0.9;
                  double ty = Math.max(f.pos()[1], Math.min(f.pos()[1] + 1.8, rayY)) - eye[1];
                  double far = Math.sqrt(tx * tx + ty * ty + tz * tz);
                  if (far < 1.0E-8) {
                     return f;
                  }

                  double along = tx * ux + ty * uy + tz * uz;
                  if (!(along <= 0.0)) {
                     double cos = along / far;
                     double side = Math.sqrt(Math.max(0.0, far * far - along * along));
                     if (!(cos < MIN_COS)
                        && !(side > 1.9000000099999999)
                        && (
                           best == null
                              || cos > bestCos + 1.0E-8
                              || Math.abs(cos - bestCos) <= 1.0E-8
                                 && (dist < bestDist - 1.0E-8 || Math.abs(dist - bestDist) <= 1.0E-8 && f.id().compareTo(best.id()) < 0)
                        )) {
                        best = f;
                        bestCos = cos;
                        bestDist = dist;
                     }
                  }
               }
            }
         }

         return best;
      }
   }

   public static List<CrimsonBloodthornRules.Fighter> pickTargets(
      List<CrimsonBloodthornRules.Fighter> fighters, CrimsonBloodthornRules.Fighter caster, double[] eye, double[] dir
   ) {
      CrimsonBloodthornRules.Fighter primary = pickPrimary(fighters, caster, eye, dir);
      if (primary == null) {
         return List.of();
      } else {
         List<CrimsonBloodthornRules.Fighter> near = new ArrayList<>();

         for (CrimsonBloodthornRules.Fighter f : fighters) {
            if (!f.id().equals(primary.id())
               && !f.id().equals(caster.id())
               && !f.side().equals(caster.side())
               && !f.hidden()
               && level(f.pos(), primary.pos()) <= 5.00000001) {
               near.add(f);
            }
         }

         near.sort(
            Comparator.<CrimsonBloodthornRules.Fighter>comparingDouble(fx -> level(fx.pos(), primary.pos())).thenComparing(CrimsonBloodthornRules.Fighter::id)
         );
         List<CrimsonBloodthornRules.Fighter> out = new ArrayList<>(1 + Math.min(2, near.size()));
         out.add(primary);

         for (int i = 0; i < Math.min(2, near.size()); i++) {
            out.add(near.get(i));
         }

         return List.copyOf(out);
      }
   }

   public static double[] groundPoint(double[] casterPos, double[] aimPoint) {
      double dx = aimPoint[0] - casterPos[0];
      double dz = aimPoint[2] - casterPos[2];
      double far = Math.hypot(dx, dz);
      double k = far > 16.0 ? 16.0 / far : 1.0;
      return new double[]{casterPos[0] + dx * k, aimPoint[1], casterPos[2] + dz * k};
   }

   public static double[] smoothVelocity(@Nullable double[] prev, double[] pos, double[] lastPos) {
      double vx = pos[0] - lastPos[0];
      double vz = pos[2] - lastPos[2];
      double sp = Math.hypot(vx, vz);
      if (sp > 0.65) {
         vx *= 0.65 / sp;
         vz *= 0.65 / sp;
      }

      if (prev == null) {
         return new double[]{vx, 0.0, vz};
      } else {
         double a = 0.5;
         return new double[]{prev[0] * (1.0 - a) + vx * a, 0.0, prev[2] * (1.0 - a) + vz * a};
      }
   }

   public static double[] ledRing(double[] casterPos, double[] pos, double[] vel) {
      double dx = vel[0] * 12.0;
      double dz = vel[2] * 12.0;
      double shift = Math.hypot(dx, dz);
      double toX = casterPos[0] - pos[0];
      double toZ = casterPos[2] - pos[2];
      double cap = dx * toX + dz * toZ > 0.0 ? Math.min(3.6, Math.max(0.0, Math.hypot(toX, toZ) - 1.2)) : 3.6;
      if (shift > cap && shift > 1.0E-8) {
         dx *= cap / shift;
         dz *= cap / shift;
      }

      return new double[]{pos[0] + dx, pos[1], pos[2] + dz};
   }

   public static List<CrimsonBloodthornRules.Ring> startRings(List<CrimsonBloodthornRules.Fighter> targets, double[] casterPos, double[] aimPoint) {
      if (targets.isEmpty()) {
         return List.of(new CrimsonBloodthornRules.Ring(null, groundPoint(casterPos, aimPoint), null, null, true));
      } else {
         List<CrimsonBloodthornRules.Ring> rings = new ArrayList<>(targets.size());

         for (CrimsonBloodthornRules.Fighter f : targets) {
            rings.add(new CrimsonBloodthornRules.Ring(f.id(), (double[])f.pos().clone(), null, (double[])f.pos().clone(), false));
         }

         return List.copyOf(rings);
      }
   }

   public static CrimsonBloodthornRules.Ring stepRing(CrimsonBloodthornRules.Ring ring, @Nullable double[] foePos, double[] casterPos, int tick) {
      if (!ring.locked() && tick < 20 && foePos != null) {
         double[] vel = smoothVelocity(ring.vel(), foePos, ring.last() != null ? ring.last() : foePos);
         return new CrimsonBloodthornRules.Ring(ring.id(), ledRing(casterPos, foePos, vel), vel, (double[])foePos.clone(), tick + 1 >= 20);
      } else {
         return new CrimsonBloodthornRules.Ring(
            ring.id(),
            (double[])ring.at().clone(),
            ring.vel() == null ? null : (double[])ring.vel().clone(),
            ring.last() == null ? null : (double[])ring.last().clone(),
            ring.locked() || tick >= 20
         );
      }
   }

   public static boolean inRing(CrimsonBloodthornRules.Ring ring, double[] pos) {
      return level(ring.at(), pos) <= 1.4000000099999999;
   }

   public static boolean inRingColumn(CrimsonBloodthornRules.Ring ring, double x, double feetY, double z, double bodyHeight) {
      double dx = ring.at()[0] - x;
      double dz = ring.at()[2] - z;
      if (Math.hypot(dx, dz) > 1.4000000099999999) {
         return false;
      } else {
         double groundY = ring.at()[1];
         return feetY + bodyHeight >= groundY - 1.0 && feetY <= groundY + 2.8;
      }
   }

   public static CrimsonBloodthornRules.EruptResult erupt(
      List<CrimsonBloodthornRules.Ring> rings, List<CrimsonBloodthornRules.Fighter> fighters, CrimsonBloodthornRules.Fighter caster
   ) {
      return erupt(rings, fighters, caster, (f, d) -> d);
   }

   public static CrimsonBloodthornRules.EruptResult erupt(
      List<CrimsonBloodthornRules.Ring> rings,
      List<CrimsonBloodthornRules.Fighter> fighters,
      CrimsonBloodthornRules.Fighter caster,
      CrimsonBloodthornRules.Guard guard
   ) {
      List<CrimsonBloodthornRules.Hit> hits = new ArrayList<>();
      double dealt = 0.0;

      for (CrimsonBloodthornRules.Fighter f : fighters) {
         if (!f.id().equals(caster.id()) && !f.side().equals(caster.side())) {
            boolean inside = false;

            for (CrimsonBloodthornRules.Ring r : rings) {
               if (inRing(r, f.pos())) {
                  inside = true;
                  break;
               }
            }

            if (inside) {
               double d = Math.max(0.0, guard.apply(f, 12.0));
               hits.add(new CrimsonBloodthornRules.Hit(f.id(), d));
               dealt += d;
            }
         }
      }

      return new CrimsonBloodthornRules.EruptResult(List.copyOf(hits), dealt, healFor(dealt));
   }

   public static double healFor(double dealt) {
      return 0.4 * dealt;
   }

   public record EruptResult(List<CrimsonBloodthornRules.Hit> hits, double dealt, double heal) {
   }

   public record Fighter(String id, String side, double[] pos, boolean hidden) {
      public Fighter(String id, String side, double[] pos) {
         this(id, side, pos, false);
      }
   }

   @FunctionalInterface
   public interface Guard {
      double apply(CrimsonBloodthornRules.Fighter var1, double var2);
   }

   public record Hit(String id, double dealt) {
   }

   public record Ring(@Nullable String id, double[] at, @Nullable double[] vel, @Nullable double[] last, boolean locked) {
   }
}
