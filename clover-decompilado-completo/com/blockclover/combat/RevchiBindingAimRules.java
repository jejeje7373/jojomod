package com.blockclover.combat;

import com.blockclover.magic.CloverRevchiKit;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class RevchiBindingAimRules {
   public static final double EPS = 1.0E-8;
   public static final double PLAYER_HEIGHT = 1.8;
   public static final double AIRBORNE_THRESHOLD = 0.35;
   public static final double MAX_STEP_PER_TICK = 0.65;
   private static final double STAGGER = 1.5;
   private static final double PLAYER_LAUNCH_EXP = 0.85;
   private static final double ENCOUNTER_LAUNCH_EXP = 1.4;

   private RevchiBindingAimRules() {
   }

   public static int acquireBindingTarget(
      Vec3 casterPos, Vec3 eye, Vec3 dir, double range, List<RevchiBindingAimRules.Candidate> candidates, @Nullable CloverRevchiKit.AimSpec cfg
   ) {
      if (cfg != null && eye != null && dir != null && candidates != null && !candidates.isEmpty()) {
         double dirLen = dir.length();
         if (Double.isFinite(dirLen) && !(dirLen < 1.0E-8)) {
            double ux = dir.x / dirLen;
            double uy = dir.y / dirLen;
            double uz = dir.z / dirLen;
            double dirH = Math.hypot(ux, uz);
            double minCos = Math.cos(Math.toRadians(cfg.coneDeg())) - 1.0E-8;
            int bestId = -1;
            double bestCos = -2.0;
            double bestDist = Double.POSITIVE_INFINITY;

            for (RevchiBindingAimRules.Candidate c : candidates) {
               if (c.visible() && c.pos() != null) {
                  double hDist = Math.hypot(c.pos().x - casterPos.x, c.pos().z - casterPos.z);
                  if (!(hDist > range + 1.0E-8)) {
                     double tx = c.pos().x - eye.x;
                     double tz = c.pos().z - eye.z;
                     double horiz = Math.hypot(tx, tz);
                     double bodyH = c.height() > 0.0 ? c.height() : 1.8;
                     double rayYAtTarget = dirH > 1.0E-6 ? eye.y + uy * (horiz / dirH) : c.pos().y + bodyH * 0.5;
                     double sampleY = Math.max(c.pos().y, Math.min(c.pos().y + bodyH, rayYAtTarget));
                     double ty = sampleY - eye.y;
                     double len = Math.sqrt(tx * tx + ty * ty + tz * tz);
                     if (len < 1.0E-8) {
                        return c.id();
                     }

                     double along = tx * ux + ty * uy + tz * uz;
                     if (!(along <= 0.0) && !(along > range + 1.5)) {
                        double side = Math.sqrt(Math.max(0.0, len * len - along * along));
                        double cos = along / len;
                        if (!(cos < minCos)
                           && !(side > cfg.lateralMax() + 1.0E-8)
                           && (
                              bestId < 0
                                 || cos > bestCos + 1.0E-8
                                 || Math.abs(cos - bestCos) <= 1.0E-8 && (hDist < bestDist - 1.0E-8 || Math.abs(hDist - bestDist) <= 1.0E-8 && c.id() < bestId)
                           )) {
                           bestId = c.id();
                           bestCos = cos;
                           bestDist = hDist;
                        }
                     }
                  }
               }
            }

            return bestId;
         } else {
            return -1;
         }
      } else {
         return -1;
      }
   }

   public static Vec3 smoothTargetVelocity(@Nullable Vec3 prevVel, Vec3 curPos, Vec3 prevPos, double alpha) {
      double vx = curPos.x - prevPos.x;
      double vz = curPos.z - prevPos.z;
      if (Double.isFinite(vx) && Double.isFinite(vz)) {
         double sp = Math.hypot(vx, vz);
         if (sp > 0.65) {
            double scale = 0.65 / sp;
            vx *= scale;
            vz *= scale;
         }

         if (prevVel == null) {
            return new Vec3(vx, 0.0, vz);
         } else {
            double keep = 1.0 - alpha;
            return new Vec3(prevVel.x * keep + vx * alpha, 0.0, prevVel.z * keep + vz * alpha);
         }
      } else {
         return prevVel == null ? Vec3.ZERO : prevVel;
      }
   }

   public static Vec3 bindingDesiredAim(
      Vec3 casterPos, Vec3 targetPos, @Nullable Vec3 smoothVel, double leadTicks, double leadMax, double stopGap, double range
   ) {
      Vec3 vel = smoothVel == null ? Vec3.ZERO : smoothVel;
      double ldx = vel.x * leadTicks;
      double ldz = vel.z * leadTicks;
      double shift = Math.hypot(ldx, ldz);
      double toX = casterPos.x - targetPos.x;
      double toZ = casterPos.z - targetPos.z;
      double cap = ldx * toX + ldz * toZ > 0.0 ? Math.min(leadMax, Math.max(0.0, Math.hypot(toX, toZ) - stopGap)) : leadMax;
      if (shift > cap && shift > 1.0E-9) {
         ldx *= cap / shift;
         ldz *= cap / shift;
      }

      double ledX = targetPos.x + ldx;
      double ledZ = targetPos.z + ldz;
      double dx = ledX - casterPos.x;
      double dz = ledZ - casterPos.z;
      double h = Math.hypot(dx, dz);
      return h > range && h > 1.0E-8 ? new Vec3(casterPos.x + dx * range / h, targetPos.y, casterPos.z + dz * range / h) : new Vec3(ledX, targetPos.y, ledZ);
   }

   public static Vec3 bendBindingAim(
      Vec3 casterPos, Vec3 currentAim, Vec3 desiredPos, double maxTurnDeg, double maxRadial, double maxLat, double vertMax, double range
   ) {
      if (desiredPos != null && Double.isFinite(desiredPos.x) && Double.isFinite(desiredPos.y) && Double.isFinite(desiredPos.z)) {
         double cx = currentAim.x - casterPos.x;
         double cz = currentAim.z - casterPos.z;
         double dx = desiredPos.x - casterPos.x;
         double dz = desiredPos.z - casterPos.z;
         double rCur = Math.hypot(cx, cz);
         double rDes = Math.min(range, Math.hypot(dx, dz));
         double dY = Math.max(-vertMax, Math.min(vertMax, desiredPos.y - currentAim.y));
         if (!(rCur < 0.1) && !(rDes < 0.1)) {
            double aCur = Math.atan2(cx, cz);
            double aDes = Math.atan2(dx, dz);
            double dAng = Math.atan2(Math.sin(aDes - aCur), Math.cos(aDes - aCur));
            double capAng = Math.min(Math.toRadians(maxTurnDeg), maxLat / Math.max(1.0, rCur));
            dAng = Math.max(-capAng, Math.min(capAng, dAng));
            double aNext = aCur + dAng;
            double rNext = Math.max(0.5, Math.min(range, rCur + Math.max(-maxRadial, Math.min(maxRadial, rDes - rCur))));
            double nx = casterPos.x + Math.sin(aNext) * rNext;
            double nz = casterPos.z + Math.cos(aNext) * rNext;
            double stepH = Math.hypot(nx - currentAim.x, nz - currentAim.z);
            if (stepH > maxLat && stepH > 1.0E-8) {
               double s = maxLat / stepH;
               nx = currentAim.x + (nx - currentAim.x) * s;
               nz = currentAim.z + (nz - currentAim.z) * s;
            }

            return new Vec3(nx, currentAim.y + dY, nz);
         } else {
            double gap = Math.hypot(desiredPos.x - currentAim.x, desiredPos.z - currentAim.z);
            if (gap < 1.0E-8) {
               return new Vec3(desiredPos.x, currentAim.y + dY, desiredPos.z);
            } else {
               double u = Math.min(gap, maxLat) / gap;
               return new Vec3(currentAim.x + (desiredPos.x - currentAim.x) * u, currentAim.y + dY, currentAim.z + (desiredPos.z - currentAim.z) * u);
            }
         }
      } else {
         return currentAim;
      }
   }

   public static boolean bindingVerticalHit(double victimY, double aimY, double groundY, double heightAbove, double airHeight, double heightBelow) {
      double upper = isAirborneTell(aimY, groundY) ? airHeight : heightAbove;
      return bindingVerticalHit(victimY, aimY, upper, heightBelow);
   }

   public static boolean bindingVerticalHit(double victimY, double aimY, double heightAbove, double heightBelow) {
      double dy = victimY - aimY;
      return dy >= -heightBelow - 1.0E-8 && dy <= heightAbove + 1.0E-8;
   }

   public static boolean isAirborneTell(double aimY, double groundY) {
      return aimY - groundY > 0.35;
   }

   public static boolean showGroundTell(double aimY, double groundY, double heightBelow) {
      return aimY - heightBelow <= groundY + 1.0E-8;
   }

   public static double playerBindingAudioTick(double rawTick, double sourceTravel, double sourceImpact, double playerTravel, double playerImpact) {
      if (rawTick < sourceTravel) {
         return rawTick * (playerTravel / Math.max(1.0, sourceTravel));
      } else if (rawTick < sourceImpact) {
         double u = (rawTick - sourceTravel) / Math.max(1.0, sourceImpact - sourceTravel);
         return playerTravel + u * (playerImpact - playerTravel);
      } else {
         return Math.max(0.0, rawTick + (playerImpact - sourceImpact));
      }
   }

   public static double encounterVisualTick(
      double tick, double release, double playerCommit, double playerTravel, double playerImpact, double encounterTravel, double encounterImpact
   ) {
      if (tick <= release) {
         return tick;
      } else if (tick <= encounterTravel) {
         double u = (tick - release) / Math.max(1.0, encounterTravel - release);
         return release + u * (playerCommit - release);
      } else if (tick <= encounterImpact) {
         double u = (tick - encounterTravel) / Math.max(1.0, encounterImpact - encounterTravel);
         return playerTravel + u * (playerImpact - playerTravel);
      } else {
         return tick + (playerImpact - encounterImpact);
      }
   }

   public static double encounterStrandVisualTick(
      double encounterTick, int strand, double releaseTick, double playerTravel, double playerImpact, double encounterTravel, double encounterImpact
   ) {
      double encT = encounterTravel + strand * 1.5;
      double encI = encounterImpact + strand * 1.5;
      double playT = playerTravel + strand * 1.5;
      double playI = playerImpact + strand * 1.5;
      if (encounterTick <= encT) {
         double encEmergEnd = releaseTick + strand + Math.max(1.0E-6, encounterTravel - releaseTick - 2.0);
         double playEmergEnd = releaseTick + strand + Math.max(1.0E-6, playerTravel - releaseTick - 2.0);
         if (encounterTick <= releaseTick + strand) {
            return encounterTick;
         } else if (encounterTick <= encEmergEnd) {
            double u = (encounterTick - (releaseTick + strand)) / Math.max(1.0E-6, encEmergEnd - (releaseTick + strand));
            return releaseTick + strand + u * (playEmergEnd - (releaseTick + strand));
         } else {
            double holdSpan = Math.max(1.0E-6, encT - encEmergEnd);
            double h = Math.clamp((encounterTick - encEmergEnd) / holdSpan, 0.0, 1.0);
            return playEmergEnd + h * (playT - playEmergEnd);
         }
      } else if (encounterTick <= encI) {
         double uEnc = Math.clamp((encounterTick - encT) / Math.max(1.0E-6, encI - encT), 0.0, 1.0);
         double uPlay = StrictMath.pow(uEnc, 1.6470588235294117);
         return playT + uPlay * (playI - playT);
      } else {
         return encounterTick - (encounterImpact - playerImpact);
      }
   }

   public record Candidate(int id, Vec3 pos, double height, boolean visible) {
   }
}
