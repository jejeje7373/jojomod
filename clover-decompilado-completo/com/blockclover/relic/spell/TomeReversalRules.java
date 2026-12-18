package com.blockclover.relic.spell;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public final class TomeReversalRules {
   public static final String MOVE = "tome_reversal";
   private static final double EPS = 1.0E-9;

   private TomeReversalRules() {
   }

   public static TomeReversalRules.Seal sealOf(double casterX, double casterY, double casterZ, double aimX, double aimZ, TomePowerConfig.ReversalSpec spec) {
      double dx = aimX - casterX;
      double dz = aimZ - casterZ;
      double len = Math.hypot(dx, dz);
      double nx = len < 1.0E-9 ? 0.0 : dx / len;
      double nz = len < 1.0E-9 ? -1.0 : dz / len;
      double rx = -nz;
      return new TomeReversalRules.Seal(
         casterX + nx * spec.distance(), casterY + spec.height(), casterZ + nz * spec.distance(), nx, nz, rx, nx, spec.width() * 0.5, spec.width()
      );
   }

   @Nullable
   public static TomeReversalRules.Crossing crossesFront(
      TomeReversalRules.Seal s, double px, double py, double pz, double qx, double qy, double qz, double radius
   ) {
      double dx = qx - px;
      double dy = qy - py;
      double dz = qz - pz;
      double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
      if (len < 1.0E-9) {
         return null;
      } else {
         double vx = dx / len;
         double vz = dz / len;
         if (vx * s.nx() + vz * s.nz() >= -1.0E-9) {
            return null;
         } else {
            double d0 = (px - s.cx()) * s.nx() + (pz - s.cz()) * s.nz();
            double d1 = (qx - s.cx()) * s.nx() + (qz - s.cz()) * s.nz();
            if (!(d0 < -1.0E-9) && !(d1 > radius + 1.0E-9)) {
               double u = d0 <= radius ? 0.0 : (d0 - radius) / (d0 - d1);
               if (!(u < -1.0E-9) && !(u > 1.000000001)) {
                  u = Math.max(0.0, Math.min(1.0, u));
                  double hx = px + dx * u;
                  double hy = py + dy * u;
                  double hz = pz + dz * u;
                  double ox = hx - s.cx();
                  double oy = hy - s.cy();
                  double oz = hz - s.cz();
                  double proj = ox * s.nx() + oz * s.nz();
                  double perpX = ox - s.nx() * proj;
                  double perpZ = oz - s.nz() * proj;
                  return Math.sqrt(perpX * perpX + oy * oy + perpZ * perpZ) > s.radius() + radius + 1.0E-9
                     ? null
                     : new TomeReversalRules.Crossing(u, hx, hy, hz);
               } else {
                  return null;
               }
            } else {
               return null;
            }
         }
      }
   }

   @Nullable
   public static TomeReversalRules.Crossing laneSwallowed(
      TomeReversalRules.Seal s,
      double casterX,
      double casterY,
      double casterZ,
      double bodyRadius,
      double bodyHeight,
      double fromX,
      double fromY,
      double fromZ,
      double toX,
      double toY,
      double toZ,
      double laneRadius,
      double cutShare
   ) {
      double dx = toX - fromX;
      double dy = toY - fromY;
      double dz = toZ - fromZ;
      double d0 = (fromX - s.cx()) * s.nx() + (fromZ - s.cz()) * s.nz();
      double d1 = (toX - s.cx()) * s.nx() + (toZ - s.cz()) * s.nz();
      if (d0 > 0.0 && d1 <= 0.0) {
         double k = d0 / (d0 - d1);
         if (k <= cutShare + 1.0E-9) {
            double hx = fromX + dx * k;
            double hy = fromY + dy * k;
            double hz = fromZ + dz * k;
            double ox = hx - s.cx();
            double oy = hy - s.cy();
            double oz = hz - s.cz();
            double proj = ox * s.nx() + oz * s.nz();
            double perpX = ox - s.nx() * proj;
            double perpZ = oz - s.nz() * proj;
            if (Math.sqrt(perpX * perpX + oy * oy + perpZ * perpZ) <= s.radius() + 1.0E-9) {
               return new TomeReversalRules.Crossing(k, hx, hy, hz);
            }
         }
      }

      double flatL2 = dx * dx + dz * dz;
      double u = flatL2 < 1.0E-9 ? 0.0 : Math.max(0.0, Math.min(1.0, ((casterX - fromX) * dx + (casterZ - fromZ) * dz) / flatL2));
      if (u <= cutShare + 1.0E-9) {
         double hx = fromX + dx * u;
         double hy = fromY + dy * u;
         double hz = fromZ + dz * u;
         double flatDist = Math.hypot(casterX - hx, casterZ - hz);
         if (flatDist <= laneRadius + bodyRadius + 1.0E-9 && hy >= casterY - 0.5 && hy <= casterY + bodyHeight + 0.5) {
            return new TomeReversalRules.Crossing(u, hx, hy, hz);
         }
      }

      return null;
   }

   public static double[] orbitPos(
      TomeReversalRules.Seal s, int slot, TomePowerConfig.ReversalSpec spec, double startX, double startY, double startZ, long catchTick, long now
   ) {
      double a = 5.141592653589793 - ((Math.PI * 2) * slot / spec.maxHeld() + now * spec.spin());
      double r = s.radius() * spec.orbit();
      double spotX = s.cx() + s.rx() * Math.cos(a) * r;
      double spotY = s.cy() + Math.sin(a) * r;
      double spotZ = s.cz() + s.rz() * Math.cos(a) * r;
      double k = Math.min(1.0, Math.max(0.0, (double)(now - catchTick) / Math.max(1, spec.drawIn())));
      return new double[]{startX + (spotX - startX) * k, startY + (spotY - startY) * k, startZ + (spotZ - startZ) * k};
   }

   public static double[] turnY(double vx, double vy, double vz, double deg) {
      double a = Math.toRadians(deg);
      double c = Math.cos(a);
      double s = Math.sin(a);
      return new double[]{vx * c + vz * s, vy, -vx * s + vz * c};
   }

   public static double[] releaseDirection(
      TomeReversalRules.Seal s, double pieceX, double pieceY, double pieceZ, double goalX, double goalY, double goalZ, boolean isVolley, double spreadDeg
   ) {
      double dx;
      double dy;
      double dz;
      if (isVolley) {
         dx = goalX - s.cx();
         dy = goalY - s.cy();
         dz = goalZ - s.cz();
      } else {
         dx = goalX - pieceX;
         dy = goalY - pieceY;
         dz = goalZ - pieceZ;
      }

      double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
      if (len < 1.0E-9) {
         return new double[]{s.nx(), 0.0, s.nz()};
      } else {
         double[] u = new double[]{dx / len, dy / len, dz / len};
         return isVolley && Math.abs(spreadDeg) > 1.0E-9 ? turnY(u[0], u[1], u[2], spreadDeg) : u;
      }
   }

   public static TomeReversalRules.BossAimPlan bossAim(
      double wx, double wy, double wz, List<TomeReversalRules.AimCandidate> foes, Map<UUID, Integer> fedCounts, boolean forRelease
   ) {
      if (foes.isEmpty()) {
         return new TomeReversalRules.BossAimPlan(wx, wy, wz - 6.0, null, "none");
      } else {
         if (forRelease && !fedCounts.isEmpty()) {
            TomeReversalRules.AimCandidate top = null;
            int topFed = -1;
            double topThreat = Double.NEGATIVE_INFINITY;
            double topDist = Double.POSITIVE_INFINITY;

            for (TomeReversalRules.AimCandidate f : foes) {
               int fed = fedCounts.getOrDefault(f.id(), 0);
               double d = Math.hypot(f.x() - wx, f.z() - wz);
               if (top == null
                  || fed > topFed
                  || fed == topFed && f.threat() > topThreat + 1.0E-9
                  || fed == topFed && Math.abs(f.threat() - topThreat) <= 1.0E-9 && d < topDist) {
                  top = f;
                  topFed = fed;
                  topThreat = f.threat();
                  topDist = d;
               }
            }

            if (top != null && topFed > 0) {
               return new TomeReversalRules.BossAimPlan(top.x(), top.y(), top.z(), top.id(), "punish_shooter");
            }
         }

         TomeReversalRules.AimCandidate top = foes.getFirst();
         double topDist = Math.hypot(top.x() - wx, top.z() - wz);

         for (int i = 1; i < foes.size(); i++) {
            TomeReversalRules.AimCandidate c = foes.get(i);
            double cd = Math.hypot(c.x() - wx, c.z() - wz);
            if (c.threat() > top.threat() + 1.0E-9 || Math.abs(c.threat() - top.threat()) <= 1.0E-9 && cd < topDist) {
               top = c;
               topDist = cd;
            }
         }

         double sumW = 0.0;
         double sx = 0.0;
         double sy = 0.0;
         double sz = 0.0;

         for (TomeReversalRules.AimCandidate fx : foes) {
            double w = fx == top ? 2.0 : 1.0;
            sumW += w;
            sx += fx.x() * w;
            sy += fx.y() * w;
            sz += fx.z() * w;
         }

         return new TomeReversalRules.BossAimPlan(sx / sumW, sy / sumW, sz / sumW, null, "face_barrage");
      }
   }

   public static boolean isCatchableMagicLane(String moveId, @Nullable String cutParam) {
      return "beam".equals(cutParam)
         ? false
         : moveId.equals("bandit_water_bullet")
            || moveId.equals("bandit_stone_shot")
            || moveId.equals("bandit_ice_shard")
            || moveId.equals("bandit_spark_bolt")
            || moveId.equals("bandit_wind_cutter")
            || moveId.equals("bandit_thunder_ball")
            || moveId.equals("mage_ember_bolt")
            || moveId.equals("mage_water_lash")
            || moveId.equals("mage_blaze_lance");
   }

   public record AimCandidate(UUID id, double x, double y, double z, double threat) {
   }

   public record BossAimPlan(double x, double y, double z, @Nullable UUID targetBody, String mode) {
   }

   public record Crossing(double share, double x, double y, double z) {
   }

   public record Seal(double cx, double cy, double cz, double nx, double nz, double rx, double rz, double radius, double width) {
   }
}
