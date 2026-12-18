package com.blockclover.combat;

import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

final class LotusAimRules {
   private static final double EPS = 1.0E-8;
   static final double DEFAULT_BODY_HEIGHT = 1.8;
   static final double LEAD_STEP_UP = 1.05;
   static final double TRAIL_MAX_VERTICAL = 0.6;
   static final int LEAD_STEPS = 8;
   static final int LEAD_BINARY = 6;

   private LotusAimRules() {
   }

   static int pingTicks(int rttMs, int pingLockMax) {
      return rttMs > 0 && pingLockMax > 0 ? Math.min(pingLockMax, (int)Math.ceil(rttMs / 50.0) + 1) : 0;
   }

   static int lockAge(int steerTo, int rttMs, int pingLockMax) {
      return steerTo - pingTicks(rttMs, pingLockMax);
   }

   static double steerScale(int steerTo, int commit, int lockAge) {
      return (double)(steerTo - commit) / Math.max(1, lockAge - commit);
   }

   static Vec3 step(Vec3 mark, Vec3 wanted, double most) {
      if (mark.isFinite() && wanted.isFinite() && Double.isFinite(most) && !(most <= 0.0)) {
         double gap = mark.subtract(wanted).horizontalDistance();
         return gap <= most ? wanted : mark.add(wanted.subtract(mark).scale(most / gap));
      } else {
         return mark;
      }
   }

   static double gate(Vec3 eye, Vec3 aim, Vec3 feet, double coneDegrees, double lateral) {
      Vec3 ray = aim.subtract(eye);
      Vec3 to = feet.subtract(eye);
      double length = ray.length();
      double reach = to.length();
      if (!(length < 1.0E-8) && !(reach < 1.0E-8)) {
         double along = to.dot(ray) / length;
         if (along <= 0.0) {
            return Double.NaN;
         } else {
            double sideways = Math.sqrt(Math.max(0.0, reach * reach - along * along));
            double cos = along / reach;
            return !(cos < Math.cos(Math.toRadians(coneDegrees)) - 1.0E-8) && !(sideways > lateral + 1.0E-8) ? cos : Double.NaN;
         }
      } else {
         return Double.NaN;
      }
   }

   static Vec3 pull(Vec3 mark, Vec3 feet, double most) {
      double gap = feet.subtract(mark).horizontalDistance();
      return gap < 1.0E-8 ? mark : mark.add(feet.subtract(mark).scale(Math.min(most, gap) / gap));
   }

   @Nullable
   static LotusAimRules.RayHit rayToBody(Vec3 from, Vec3 aim, Vec3 pos, double bodyHeight) {
      if (from.isFinite() && aim.isFinite() && pos.isFinite() && Double.isFinite(bodyHeight)) {
         double rx = aim.x - from.x;
         double ry = aim.y - from.y;
         double rz = aim.z - from.z;
         double rLen = Math.sqrt(rx * rx + ry * ry + rz * rz);
         if (rLen >= 1.0E-8 && Double.isFinite(rLen)) {
            double ux = rx / rLen;
            double uy = ry / rLen;
            double uz = rz / rLen;
            double h2 = ux * ux + uz * uz;
            double bestY = pos.y;
            if (h2 > 1.0E-6) {
               double sH = ((pos.x - from.x) * ux + (pos.z - from.z) * uz) / h2;
               if (sH > 0.0) {
                  bestY = Math.clamp(from.y + sH * uy, pos.y, pos.y + Math.max(0.0, bodyHeight));
               }
            }

            double tx = pos.x - from.x;
            double ty = bestY - from.y;
            double tz = pos.z - from.z;
            double reach = Math.sqrt(tx * tx + ty * ty + tz * tz);
            double along = tx * ux + ty * uy + tz * uz;
            if (reach >= 1.0E-8 && Double.isFinite(reach) && along > 0.0) {
               double cos = Math.clamp(along / reach, -1.0, 1.0);
               double sideways = Math.sqrt(Math.max(0.0, reach * reach - along * along));
               Vec3 rayPoint = along < rLen - 0.15 ? new Vec3(from.x + ux * along, pos.y, from.z + uz * along) : new Vec3(aim.x, pos.y, aim.z);
               return new LotusAimRules.RayHit(cos, sideways, along, rayPoint);
            } else {
               return null;
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   static double[] crossVelocity(@Nullable List<Vec3> trail, double maxSpeed) {
      if (trail != null && trail.size() >= 2) {
         int win = Math.min(2, trail.size() - 1);
         Vec3 cur = trail.get(trail.size() - 1);
         Vec3 prev = trail.get(trail.size() - 1 - win);
         if (cur.isFinite() && prev.isFinite()) {
            double vx = (cur.x - prev.x) / win;
            double vz = (cur.z - prev.z) / win;
            double spd = Math.hypot(vx, vz);
            if (maxSpeed > 0.0 && spd > maxSpeed) {
               vx = vx / spd * maxSpeed;
               vz = vz / spd * maxSpeed;
            }

            return new double[]{vx, vz};
         } else {
            return new double[]{0.0, 0.0};
         }
      } else {
         return new double[]{0.0, 0.0};
      }
   }

   @Nullable
   static <T> LotusAimRules.Match<T> crossAcquire(
      Vec3 from,
      Vec3 aim,
      List<LotusAimRules.Candidate<T>> candidates,
      double coneDegrees,
      double lateral,
      double closeBand,
      double closeConeDegrees,
      int trailTicks,
      double trailBand,
      double trailMaxStep
   ) {
      double cone = Math.cos(Math.toRadians(coneDegrees));
      double closeCone = Math.cos(Math.toRadians(closeConeDegrees > 0.0 ? closeConeDegrees : coneDegrees));
      LotusAimRules.Match<T> best = null;

      for (LotusAimRules.Candidate<T> cand : candidates) {
         LotusAimRules.Match<T> match = null;
         LotusAimRules.RayHit live = rayToBody(from, aim, cand.pos(), cand.bodyHeight());
         if (live == null
            || !(live.sideways() <= lateral + 1.0E-8)
            || !(live.cos() >= cone - 1.0E-8) && (!(closeBand > 0.0) || !(live.sideways() <= closeBand + 1.0E-8) || !(live.cos() >= closeCone - 1.0E-8))) {
            if (trailTicks > 0 && trailBand > 0.0 && cand.trail() != null) {
               List<Vec3> trail = cand.trail();
               int back = Math.min(trailTicks, trail.size() - 1);

               for (int k = 1; k <= back; k++) {
                  int idx = trail.size() - k;
                  Vec3 newer = trail.get(idx);
                  Vec3 past = trail.get(idx - 1);
                  double stepDist = newer.subtract(past).horizontalDistance();
                  if (Math.abs(newer.y - past.y) > 0.60000001 || stepDist > trailMaxStep * 1.8 + 1.0E-8) {
                     break;
                  }

                  if (stepDist > trailMaxStep + 1.0E-8) {
                     boolean backOk = idx - 2 >= 0 && newer.subtract(trail.get(idx - 2)).horizontalDistance() <= trailMaxStep * 2.0 + 1.0E-8;
                     boolean fwdOk = idx + 1 < trail.size() && trail.get(idx + 1).subtract(past).horizontalDistance() <= trailMaxStep * 2.0 + 1.0E-8;
                     if (!backOk && !fwdOk) {
                        break;
                     }
                  }

                  LotusAimRules.RayHit hit = rayToBody(from, aim, past, cand.bodyHeight());
                  if (hit != null
                     && !(hit.sideways() > trailBand + 1.0E-8)
                     && !(hit.cos() < closeCone - 1.0E-8)
                     && (match == null || hit.sideways() < match.sideways())) {
                     match = new LotusAimRules.Match<>(cand.target(), cand.tieKey(), cand.pos(), hit.cos(), hit.sideways(), past, true, trail);
                  }
               }
            }
         } else {
            match = new LotusAimRules.Match<>(cand.target(), cand.tieKey(), cand.pos(), live.cos(), live.sideways(), live.rayPoint(), false, cand.trail());
         }

         if (match != null) {
            boolean better = best == null
               || best.viaTrail() && !match.viaTrail()
               || best.viaTrail() == match.viaTrail()
                  && (match.cos() > best.cos() + 1.0E-8 || Math.abs(match.cos() - best.cos()) <= 1.0E-8 && match.tieKey().compareTo(best.tieKey()) < 0);
            if (better) {
               best = match;
            }
         }
      }

      return best;
   }

   @Nullable
   static Vec3 crossDesired(
      @Nullable Vec3 raw,
      @Nullable LotusAimRules.Match<?> hit,
      int age,
      int impact,
      double height,
      double assistPull,
      double leadFactor,
      int leadMaxTicks,
      double leadMaxSpeed,
      boolean applyLead,
      LotusAimRules.GroundQuery ground,
      LotusAimRules.ClearLine clearLine
   ) {
      if (hit == null) {
         return raw;
      } else {
         Vec3 anchorPos = hit.viaTrail() ? hit.pos() : hit.rayPoint();
         Vec3 anchor = ground.find(anchorPos, anchorPos.y + 0.25);
         if (anchor == null) {
            anchor = raw;
         }

         if (anchor != null && applyLead) {
            double gap = hit.pos().subtract(anchor).horizontalDistance();
            double pull = gap > 1.0E-8 && assistPull > 0.0 ? Math.min(assistPull, gap) / gap : 0.0;
            Vec3 pulled = new Vec3(anchor.x + (hit.pos().x - anchor.x) * pull, hit.pos().y, anchor.z + (hit.pos().z - anchor.z) * pull);
            double[] vel = crossVelocity(hit.trail(), leadMaxSpeed);
            double leadTicks = Math.min(Math.max(0, impact - age), leadMaxTicks) * leadFactor;
            Vec3 base = ground.find(pulled, pulled.y + 0.25);
            Vec3 landed = base;
            if (base != null && leadTicks > 1.0E-8 && (Math.abs(vel[0]) > 1.0E-8 || Math.abs(vel[1]) > 1.0E-8)) {
               double lo = 0.0;
               Vec3 prev = base;
               boolean hitBlock = false;

               for (int k = 1; k <= 8; k++) {
                  double frac = k / 8.0;
                  Vec3 pt = leadStep(pulled, vel[0], vel[1], leadTicks, frac, prev, height, ground, clearLine);
                  if (pt == null) {
                     hitBlock = true;
                     break;
                  }

                  lo = frac;
                  landed = pt;
                  prev = pt;
               }

               if (hitBlock) {
                  double hi = lo + 0.125;

                  for (int it = 0; it < 6; it++) {
                     double mid = (lo + hi) * 0.5;
                     Vec3 pt = leadStep(pulled, vel[0], vel[1], leadTicks, mid, prev, height, ground, clearLine);
                     if (pt != null) {
                        lo = mid;
                        landed = pt;
                        prev = pt;
                     } else {
                        hi = mid;
                     }
                  }
               }
            }

            return landed != null ? landed : anchor;
         } else {
            return anchor;
         }
      }
   }

   @Nullable
   private static Vec3 leadStep(
      Vec3 pulled,
      double vx,
      double vz,
      double leadTicks,
      double frac,
      Vec3 ref,
      double height,
      LotusAimRules.GroundQuery ground,
      LotusAimRules.ClearLine clearLine
   ) {
      Vec3 candidate = new Vec3(pulled.x + vx * leadTicks * frac, pulled.y, pulled.z + vz * leadTicks * frac);
      Vec3 pt = ground.find(candidate, Math.max(pulled.y, ref.y) + 1.05);
      if (pt == null) {
         return null;
      } else if (pt.y - ref.y > 1.05000001) {
         return null;
      } else if (Math.abs(pt.y - pulled.y) > height + 1.0E-8) {
         return null;
      } else {
         return clearLine.clear(ref, pt) ? pt : null;
      }
   }

   record Candidate<T>(T target, String tieKey, Vec3 pos, double bodyHeight, @Nullable List<Vec3> trail) {
   }

   @FunctionalInterface
   interface ClearLine {
      boolean clear(Vec3 var1, Vec3 var2);
   }

   @FunctionalInterface
   interface GroundQuery {
      @Nullable
      Vec3 find(Vec3 var1, double var2);
   }

   record Match<T>(T target, String tieKey, Vec3 pos, double cos, double sideways, Vec3 rayPoint, boolean viaTrail, @Nullable List<Vec3> trail) {
   }

   record RayHit(double cos, double sideways, double along, Vec3 rayPoint) {
   }
}
