package com.jojo.mod.cinematic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Curva Catmull-Rom centripeta en (X, Z) sobre los waypoints simplificados del A*,
 * precalculada por longitud de arco para mapear el progreso [0.0..1.0] con fluidez.
 */
public final class RaceFinaleSpline {
   public record Sample(Vec3 pos, Vec3 forwardDir, Vec3 rightDir, float yawDeg) {
   }

   private final List<Vec3> controlPoints;
   private final Vec3[] densePoints;
   private final Vec3[] denseForwards;
   private final double[] cumDist;
   private final double totalLength;

   public RaceFinaleSpline(List<Vec3> waypoints) {
      List<Vec3> clean = sanitizePoints(waypoints);
      this.controlPoints = Collections.unmodifiableList(clean);

      int segs = clean.size() - 1;
      int subSteps = 16;
      int totalSamples = segs * subSteps + 1;
      List<Vec3> pts = new ArrayList<>(totalSamples);

      Vec3 pStart = clean.get(0).scale(2.0).subtract(clean.get(1));
      Vec3 pEnd = clean.get(clean.size() - 1).scale(2.0).subtract(clean.get(clean.size() - 2));

      for (int i = 0; i < segs; i++) {
         Vec3 p0 = (i == 0) ? pStart : clean.get(i - 1);
         Vec3 p1 = clean.get(i);
         Vec3 p2 = clean.get(i + 1);
         Vec3 p3 = (i + 2 < clean.size()) ? clean.get(i + 2) : pEnd;

         for (int k = 0; k < subSteps; k++) {
            double t = (double)k / (double)subSteps;
            pts.add(evalCentripetalCatmullRom(p0, p1, p2, p3, t));
         }
      }
      pts.add(clean.get(clean.size() - 1));

      int count = pts.size();
      this.densePoints = pts.toArray(new Vec3[0]);
      this.cumDist = new double[count];
      this.denseForwards = new Vec3[count];

      double acc = 0.0;
      this.cumDist[0] = 0.0;
      for (int i = 1; i < count; i++) {
         Vec3 a = this.densePoints[i - 1];
         Vec3 b = this.densePoints[i];
         double dx = b.x - a.x;
         double dz = b.z - a.z;
         acc += Math.sqrt(dx * dx + dz * dz);
         this.cumDist[i] = acc;
      }
      this.totalLength = Math.max(1.0, acc);

      for (int i = 0; i < count; i++) {
         Vec3 prev = this.densePoints[Math.max(0, i - 1)];
         Vec3 next = this.densePoints[Math.min(count - 1, i + 1)];
         Vec3 tangent = new Vec3(next.x - prev.x, 0.0, next.z - prev.z);
         if (tangent.lengthSqr() < 1.0E-8) {
            tangent = new Vec3(0.0, 0.0, 1.0);
         } else {
            tangent = tangent.normalize();
         }
         this.denseForwards[i] = tangent;
      }
   }

   public double getTotalLength() {
      return this.totalLength;
   }

   public List<Vec3> getControlPoints() {
      return this.controlPoints;
   }

   public List<Vec3> getDensePoints() {
      return List.of(this.densePoints);
   }

   public Vec3 getStartPos() {
      return this.densePoints[0];
   }

   public Vec3 getFinishPos() {
      return this.densePoints[this.densePoints.length - 1];
   }

   public Vec3 getFinishRightDir() {
      Vec3 f = this.denseForwards[this.denseForwards.length - 1];
      return new Vec3(-f.z, 0.0, f.x);
   }

   public Sample sampleByProgress(double progress01) {
      double clamped = Mth.clamp(progress01, 0.0, 1.0);
      return sampleByDistance(clamped * this.totalLength);
   }

   public Sample sampleByDistance(double distBlocks) {
      int n = this.densePoints.length;
      if (distBlocks <= 0.0) {
         Vec3 f = this.denseForwards[0];
         return makeSample(this.densePoints[0], f);
      }
      if (distBlocks >= this.totalLength) {
         Vec3 endPos = this.densePoints[n - 1];
         Vec3 endFwd = this.denseForwards[n - 1];
         double extra = distBlocks - this.totalLength;
         return makeSample(endPos.add(endFwd.scale(extra)), endFwd);
      }

      int lo = 0;
      int hi = n - 1;
      while (lo + 1 < hi) {
         int mid = (lo + hi) >>> 1;
         if (this.cumDist[mid] <= distBlocks) {
            lo = mid;
         } else {
            hi = mid;
         }
      }

      double d0 = this.cumDist[lo];
      double d1 = this.cumDist[hi];
      double span = d1 - d0;
      double t = span > 1.0E-7 ? Mth.clamp((distBlocks - d0) / span, 0.0, 1.0) : 0.0;

      Vec3 pos = this.densePoints[lo].lerp(this.densePoints[hi], t);
      Vec3 fwdBlend = this.denseForwards[lo].lerp(this.denseForwards[hi], t);
      Vec3 fwd = fwdBlend.lengthSqr() > 1.0E-7 ? fwdBlend.normalize() : this.denseForwards[lo];
      return makeSample(pos, fwd);
   }

   private static Sample makeSample(Vec3 pos, Vec3 fwd) {
      Vec3 flat = new Vec3(fwd.x, 0.0, fwd.z);
      Vec3 nFwd = flat.lengthSqr() > 1.0E-7 ? flat.normalize() : new Vec3(0.0, 0.0, 1.0);
      Vec3 right = new Vec3(-nFwd.z, 0.0, nFwd.x);
      float yaw = (float)(Mth.atan2(nFwd.z, nFwd.x) * (180.0 / Math.PI)) - 90.0F;
      return new Sample(pos, nFwd, right, yaw);
   }

   /**
    * Simplifica los nodos brutos del A* manteniendo solo waypoints significativos,
    * verificando que ningun segmento ataje sobre agua, paredes o grietas.
    */
   public static List<Vec3> simplifyWaypoints(Level level, List<Vec3> rawPoints) {
      if (rawPoints == null || rawPoints.size() <= 2) {
         return sanitizePoints(rawPoints);
      }
      boolean[] keep = new boolean[rawPoints.size()];
      keep[0] = true;
      keep[rawPoints.size() - 1] = true;
      douglasPeuckerSafe(level, rawPoints, 0, rawPoints.size() - 1, 1.20, keep);

      List<Vec3> result = new ArrayList<>();
      for (int i = 0; i < rawPoints.size(); i++) {
         if (keep[i]) {
            result.add(rawPoints.get(i));
         }
      }
      return sanitizePoints(result);
   }

   private static void douglasPeuckerSafe(
      Level level, List<Vec3> pts, int first, int last, double epsilon, boolean[] keep
   ) {
      if (last - first <= 1) {
         return;
      }
      Vec3 a = pts.get(first);
      Vec3 b = pts.get(last);
      double chordLen = Math.hypot(b.x - a.x, b.z - a.z);

      double maxDist = -1.0;
      int maxIdx = -1;
      for (int i = first + 1; i < last; i++) {
         double d = pointToSegmentDistXZ(pts.get(i), a, b);
         if (d > maxDist) {
            maxDist = d;
            maxIdx = i;
         }
      }

      boolean forceSplit = chordLen > 9.0 || !isChordSafe(level, a, b);
      if (maxIdx > first && (forceSplit || maxDist > epsilon)) {
         keep[maxIdx] = true;
         douglasPeuckerSafe(level, pts, first, maxIdx, epsilon, keep);
         douglasPeuckerSafe(level, pts, maxIdx, last, epsilon, keep);
      }
   }

   private static boolean isChordSafe(Level level, Vec3 a, Vec3 b) {
      if (level == null) {
         return true;
      }
      double[] fracs = {0.25, 0.50, 0.75};
      for (double f : fracs) {
         Vec3 m = a.lerp(b, f);
         int mx = Mth.floor(m.x);
         int my = Mth.floor(m.y + 0.1);
         int mz = Mth.floor(m.z);
         if (!RaceFinaleTerrainSampler.isLoaded(level, mx, mz)) {
            return false;
         }
         double snapped = RaceFinaleTerrainSampler.trySnapGroundY(level, m.x, m.z, m.y, 2);
         if (Double.isNaN(snapped)
            || RaceFinaleTerrainSampler.hasCliffDrop(level, mx, RaceFinaleTerrainSampler.surfaceToAirNodeY(snapped), mz)) {
            return false;
         }
         if (RaceFinaleTerrainSampler.isHazardousFluid(level, new BlockPos(mx, my, mz))) {
            return false;
         }
      }
      return true;
   }

   private static double pointToSegmentDistXZ(Vec3 p, Vec3 a, Vec3 b) {
      double vx = b.x - a.x;
      double vz = b.z - a.z;
      double wx = p.x - a.x;
      double wz = p.z - a.z;
      double lenSq = vx * vx + vz * vz;
      if (lenSq < 1.0E-7) {
         return Math.hypot(wx, wz);
      }
      double proj = Mth.clamp((wx * vx + wz * vz) / lenSq, 0.0, 1.0);
      double px = a.x + proj * vx;
      double pz = a.z + proj * vz;
      return Math.hypot(p.x - px, p.z - pz);
   }

   private static Vec3 evalCentripetalCatmullRom(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
      double dt0 = Math.max(0.05, Math.sqrt(distXZ(p0, p1)));
      double dt1 = Math.max(0.05, Math.sqrt(distXZ(p1, p2)));
      double dt2 = Math.max(0.05, Math.sqrt(distXZ(p2, p3)));

      double u = Mth.lerp(t, dt0, dt0 + dt1);
      double t0 = 0.0;
      double t1 = dt0;
      double t2 = dt0 + dt1;
      double t3 = dt0 + dt1 + dt2;

      Vec3 a1 = p0.scale((t1 - u) / (t1 - t0)).add(p1.scale((u - t0) / (t1 - t0)));
      Vec3 a2 = p1.scale((t2 - u) / (t2 - t1)).add(p2.scale((u - t1) / (t2 - t1)));
      Vec3 a3 = p2.scale((t3 - u) / (t3 - t2)).add(p3.scale((u - t2) / (t3 - t2)));

      Vec3 b1 = a1.scale((t2 - u) / (t2 - t0)).add(a2.scale((u - t0) / (t2 - t0)));
      Vec3 b2 = a2.scale((t3 - u) / (t3 - t1)).add(a3.scale((u - t1) / (t3 - t1)));

      return b1.scale((t2 - u) / (t2 - t1)).add(b2.scale((u - t1) / (t2 - t1)));
   }

   private static double distXZ(Vec3 a, Vec3 b) {
      double dx = b.x - a.x;
      double dz = b.z - a.z;
      return Math.sqrt(dx * dx + dz * dz);
   }

   private static List<Vec3> sanitizePoints(List<Vec3> in) {
      List<Vec3> out = new ArrayList<>();
      if (in != null) {
         for (Vec3 p : in) {
            if (p == null) {
               continue;
            }
            if (out.isEmpty()) {
               out.add(p);
            } else {
               Vec3 last = out.get(out.size() - 1);
               if (distXZ(last, p) > 0.25) {
                  out.add(p);
               }
            }
         }
      }
      if (out.isEmpty()) {
         out.add(Vec3.ZERO);
         out.add(new Vec3(0.0, 0.0, 24.0));
      } else if (out.size() == 1) {
         Vec3 p0 = out.get(0);
         out.add(p0.add(0.0, 0.0, 24.0));
      }
      return out;
   }
}
