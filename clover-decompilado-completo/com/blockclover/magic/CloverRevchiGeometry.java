package com.blockclover.magic;

import java.util.Arrays;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverRevchiGeometry {
   public static final double MAX_SUBSTEP_BLOCKS = 0.15;
   private static final int MIN_SUBSTEPS = 4;
   private static final int MAX_SUBSTEPS = 32;

   private CloverRevchiGeometry() {
   }

   public static double pointBoxDistSq(Vec3 p, AABB box) {
      double dx = p.x < box.minX ? box.minX - p.x : (p.x > box.maxX ? p.x - box.maxX : 0.0);
      double dy = p.y < box.minY ? box.minY - p.y : (p.y > box.maxY ? p.y - box.maxY : 0.0);
      double dz = p.z < box.minZ ? box.minZ - p.z : (p.z > box.maxZ ? p.z - box.maxZ : 0.0);
      return dx * dx + dy * dy + dz * dz;
   }

   public static double segmentBoxDistSq(Vec3 a, Vec3 b, AABB box) {
      double dx = b.x - a.x;
      double dy = b.y - a.y;
      double dz = b.z - a.z;
      if (dx * dx + dy * dy + dz * dz < 1.0E-12) {
         return pointBoxDistSq(a, box);
      } else {
         double[] cuts = new double[8];
         int n = 0;
         cuts[n++] = 0.0;
         cuts[n++] = 1.0;
         n = addCut(cuts, n, a.x, dx, box.minX);
         n = addCut(cuts, n, a.x, dx, box.maxX);
         n = addCut(cuts, n, a.y, dy, box.minY);
         n = addCut(cuts, n, a.y, dy, box.maxY);
         n = addCut(cuts, n, a.z, dz, box.minZ);
         n = addCut(cuts, n, a.z, dz, box.maxZ);
         Arrays.sort(cuts, 0, n);
         double best = Math.min(pointBoxDistSq(a, box), pointBoxDistSq(b, box));
         if (best <= 0.0) {
            return 0.0;
         } else {
            for (int i = 0; i < n - 1; i++) {
               double lo = cuts[i];
               double hi = cuts[i + 1];
               if (!(hi - lo <= 1.0E-12)) {
                  double mid = 0.5 * (lo + hi);
                  double qa = 0.0;
                  double qb = 0.0;
                  double mx = a.x + dx * mid;
                  if (mx < box.minX) {
                     qa += dx * dx;
                     qb += dx * (a.x - box.minX);
                  } else if (mx > box.maxX) {
                     qa += dx * dx;
                     qb += dx * (a.x - box.maxX);
                  }

                  double my = a.y + dy * mid;
                  if (my < box.minY) {
                     qa += dy * dy;
                     qb += dy * (a.y - box.minY);
                  } else if (my > box.maxY) {
                     qa += dy * dy;
                     qb += dy * (a.y - box.maxY);
                  }

                  double mz = a.z + dz * mid;
                  if (mz < box.minZ) {
                     qa += dz * dz;
                     qb += dz * (a.z - box.minZ);
                  } else if (mz > box.maxZ) {
                     qa += dz * dz;
                     qb += dz * (a.z - box.maxZ);
                  }

                  double tStar = qa == 0.0 ? mid : Math.clamp(-qb / qa, lo, hi);
                  double dSq = pointBoxDistSq(new Vec3(a.x + dx * tStar, a.y + dy * tStar, a.z + dz * tStar), box);
                  if (dSq < best) {
                     best = dSq;
                     if (dSq <= 0.0) {
                        return 0.0;
                     }
                  }
               }
            }

            return best;
         }
      }
   }

   private static int addCut(double[] cuts, int n, double a, double d, double plane) {
      if (Math.abs(d) > 1.0E-12) {
         double t = (plane - a) / d;
         if (t > 0.0 && t < 1.0) {
            cuts[n++] = t;
         }
      }

      return n;
   }

   public static AABB lerpBox(AABB box0, AABB box1, double u) {
      if (u <= 0.0) {
         return box0;
      } else {
         return u >= 1.0
            ? box1
            : new AABB(
               box0.minX + (box1.minX - box0.minX) * u,
               box0.minY + (box1.minY - box0.minY) * u,
               box0.minZ + (box1.minZ - box0.minZ) * u,
               box0.maxX + (box1.maxX - box0.maxX) * u,
               box0.maxY + (box1.maxY - box0.maxY) * u,
               box0.maxZ + (box1.maxZ - box0.maxZ) * u
            );
      }
   }

   @Nullable
   public static Vec3 hitsMovingBox(double t0, double t1, AABB box0, AABB box1, CloverRevchiGeometry.Sampler sampler) {
      if (t1 < t0) {
         return null;
      } else {
         CloverRevchiGeometry.ChainSample s0 = sampler.sample(t0);
         CloverRevchiGeometry.ChainSample s1 = t1 > t0 ? sampler.sample(t1) : s0;
         double entityDisp = box0.getCenter().distanceTo(box1.getCenter());
         double tipDisp = s0.tip() != null && s1.tip() != null ? s0.tip().distanceTo(s1.tip()) : 0.0;
         int steps = t1 <= t0 ? 1 : Math.clamp((long)((int)Math.ceil(Math.max(entityDisp, tipDisp) / 0.15)), 4, 32);
         Vec3 prevTip = null;

         for (int i = 0; i <= steps; i++) {
            double u = steps == 0 ? 1.0 : (double)i / steps;
            double t = t0 + (t1 - t0) * u;
            CloverRevchiGeometry.ChainSample sample = i == 0 ? s0 : (i == steps ? s1 : sampler.sample(t));
            AABB boxU = lerpBox(box0, box1, u);
            if (sample.tip() != null && sample.tipRadius() > 0.0) {
               double rSq = sample.tipRadius() * sample.tipRadius();
               double distSq = prevTip != null ? segmentBoxDistSq(prevTip, sample.tip(), boxU) : pointBoxDistSq(sample.tip(), boxU);
               if (distSq <= rSq) {
                  return sample.tip();
               }
            }

            prevTip = sample.tip();
            List<Vec3> body = sample.body();
            if (body.size() >= 2 && sample.bodyRadius() > 0.0) {
               double rSq = sample.bodyRadius() * sample.bodyRadius();

               for (int j = 0; j < body.size() - 1; j++) {
                  Vec3 p0 = body.get(j);
                  Vec3 p1 = body.get(j + 1);
                  if (segmentBoxDistSq(p0, p1, boxU) <= rSq) {
                     return p0.lerp(p1, 0.5);
                  }
               }
            } else if (body.size() == 1 && sample.bodyRadius() > 0.0 && pointBoxDistSq(body.getFirst(), boxU) <= sample.bodyRadius() * sample.bodyRadius()) {
               return body.getFirst();
            }
         }

         return null;
      }
   }

   public record ChainSample(List<Vec3> body, @Nullable Vec3 tip, double bodyRadius, double tipRadius) {
      public static final CloverRevchiGeometry.ChainSample EMPTY = new CloverRevchiGeometry.ChainSample(List.of(), null, 0.0, 0.0);
   }

   @FunctionalInterface
   public interface Sampler {
      CloverRevchiGeometry.ChainSample sample(double var1);
   }
}
