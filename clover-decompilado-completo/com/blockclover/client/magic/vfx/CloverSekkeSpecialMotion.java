package com.blockclover.client.magic.vfx;

import com.blockclover.client.magic.CloverCastRig;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverSekkeKit;
import com.blockclover.magic.motion.SekkeSkillMotion;
import com.blockclover.network.CloverSekkeEventPayload;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public final class CloverSekkeSpecialMotion {
   private CloverSekkeSpecialMotion() {
   }

   @Nullable
   static double[] path(
      CloverMoveDef def,
      String fn,
      double tick,
      CloverMoveMotion.Context ctx,
      @Nullable double[] baked,
      CloverCastRig rig,
      List<CloverSekkeEventPayload> events
   ) {
      if (def.id().equals("sekke_poison_lizard")) {
         if (fn.equals("lizard")) {
            return lizardPoint(def, tick, ctx, baked, rig, events, false);
         } else if (fn.equals("lizardHeading")) {
            return lizardHeading(def, tick, ctx, baked, rig, events, false);
         } else if (fn.equals("familiarShell")) {
            return lizardPoint(def, def.beat("impact"), ctx, baked, rig, events, true);
         } else if (fn.equals("familiarShellFacing")) {
            return lizardHeading(def, def.beat("impact"), ctx, baked, rig, events, true);
         } else if (fn.equals("familiarSkinMotes")) {
            double[] root = lizardPoint(def, def.beat("impact"), ctx, baked, rig, events, true);
            double[] facing = lizardHeading(def, def.beat("impact"), ctx, baked, rig, events, true);
            if (root != null && facing != null) {
               double floorY = rig.groundY(root[0], root[2], root[1]);
               if (!Double.isFinite(floorY)) {
                  floorY = rig.feetY();
               }

               return SekkeSkillMotion.familiarSkinMotes(tick, def.beat("impact"), root, facing, floorY);
            } else {
               return null;
            }
         } else if (fn.equals("cloudOrigin")) {
            double[] feet = impactAnchor("target_feet", rig, events);
            if (feet == null) {
               feet = ctx.anchor("target_feet", tick);
            }

            CloverSekkeEventPayload blocked = event(events, "blocked");
            if (blocked == null) {
               return feet;
            } else {
               double[] landLab = rig.toLab(blocked.pos());
               Vec3 dirVec = blocked.direction();
               if (dirVec.horizontalDistanceSqr() <= 1.0E-8) {
                  CloverSekkeEventPayload leap = event(events, "leap");
                  if (leap != null) {
                     dirVec = blocked.pos().subtract(leap.pos());
                  }
               }

               double[] dir = labDir2(rig, blocked.pos(), dirVec);
               return SekkeSkillMotion.cloudOrigin(feet, true, landLab, dir, ctx.params().num("guardSetback", 0.45));
            }
         } else if (fn.equals("takeoffPrint")) {
            CloverSekkeEventPayload leap = event(events, "leap");
            Vec3 takeoffWorld = leap != null ? leap.pos() : lastPredictedGround(events);
            if (takeoffWorld == null) {
               return null;
            } else {
               double[] local = rig.toLab(takeoffWorld);
               double floorY = rig.groundY(local[0], local[2], local[1]);
               if (Double.isFinite(floorY)) {
                  local[1] = floorY;
               }

               return SekkeSkillMotion.takeoffPrint(local, true);
            }
         } else {
            return baked;
         }
      } else if (def.id().equals("sekke_shooting_star") && (fn.equals("bike") || fn.equals("rear") || fn.equals("front"))) {
         CloverSekkeEventPayload ride = event(events, "ride");
         if (ride != null && !(tick < age(ride))) {
            CloverSekkeEventPayload brake = event(events, "brake");
            CloverSekkeEventPayload land = event(events, "land");
            CloverSekkeEventPayload ram = event(events, "ram");
            CloverSekkeKit.Ride rules = CloverSekkeKit.page("sekke_shooting_star").ride();
            Vec3 at;
            if (land != null && tick >= age(land)) {
               at = land.pos();
            } else if (ram != null && brake != null && tick >= age(brake) && age(brake) == age(ram)) {
               at = brake.pos();
            } else {
               int extra = brake == null ? rules.maxExtraCruise() : Math.clamp((long)brake.index(), 0, rules.maxExtraCruise());
               int whole = (int)Math.floor(tick);
               double dist = Mth.lerp(tick - whole, rules.distance(whole, extra), rules.distance(whole + 1, extra));
               if (brake != null && tick >= age(brake)) {
                  at = brake.pos().add(ride.direction().scale(Math.max(0.0, dist - rules.distance(age(brake), extra))));
               } else {
                  at = ride.pos().add(ride.direction().scale(dist));
               }
            }

            double forward = fn.equals("front") ? 1.6 : (fn.equals("rear") ? -1.55 : 0.0);
            double[] local = rig.toLab(at.add(ride.direction().scale(forward)));
            double ground = rig.groundY(local[0], local[2], local[1]);
            if (Double.isFinite(ground)) {
               local[1] = ground;
            }

            local[1] += fn.equals("front") ? 0.15 : (fn.equals("rear") ? 0.3 : 0.0);
            return local;
         } else {
            return baked;
         }
      } else {
         return baked;
      }
   }

   static double cloudScale(CloverMoveMotion.Context ctx, List<CloverSekkeEventPayload> events) {
      return SekkeSkillMotion.cloudScale(event(events, "blocked") != null, ctx.params().num("guardScale", 0.35));
   }

   @Nullable
   private static SekkeSkillMotion.Pose lizardBitePose(double sampleTick, CloverCastRig rig, List<CloverSekkeEventPayload> events) {
      CloverSekkeEventPayload leap = event(events, "leap");
      if (leap == null) {
         return null;
      } else {
         double leapAge = age(leap);
         if (sampleTick <= leapAge) {
            return null;
         } else {
            CloverSekkeEventPayload impact = terminal(events);
            boolean contactHit = impact != null && (impact.event().equals("hit") || impact.event().equals("blocked"));
            if (!contactHit) {
               return null;
            } else {
               double[] takeoff = rig.toLab(leap.pos());
               double takeoffFloorY = rig.groundY(takeoff[0], takeoff[2], takeoff[1]);
               double[] takeoffFloor = new double[]{takeoff[0], Double.isFinite(takeoffFloorY) ? takeoffFloorY : takeoff[1] - 0.02, takeoff[2]};
               int targetId = impact.targetId();
               ClientLevel level = Minecraft.getInstance().level;
               Entity targetEntity = level != null && targetId >= 0 ? level.getEntity(targetId) : null;
               double[] hitLab = rig.toLab(impact.pos());
               double[] targetFeet;
               double chestHeight;
               if (targetEntity != null) {
                  targetFeet = rig.toLab(targetEntity.position());
                  double tfY = rig.groundY(targetFeet[0], targetFeet[2], targetFeet[1]);
                  if (Double.isFinite(tfY) && Math.abs(tfY - targetFeet[1]) < 0.25) {
                     targetFeet[1] = tfY;
                  }

                  chestHeight = Math.clamp(hitLab[1] - targetFeet[1], 0.55, Math.max(0.8, targetEntity.getBbHeight() * 0.85));
               } else {
                  double tfY = rig.groundY(hitLab[0], hitLab[2], hitLab[1]);
                  double floorY = Double.isFinite(tfY) ? tfY : takeoffFloor[1];
                  targetFeet = new double[]{hitLab[0], floorY, hitLab[2]};
                  chestHeight = Math.clamp(hitLab[1] - floorY, 0.55, 1.5);
               }

               double[] leapDir2 = labDir2(rig, leap.pos(), leap.direction());
               double actualSpan = Math.max(1.0, age(impact) - leapAge);
               double normalizedTick = leapAge + Math.clamp((sampleTick - leapAge) / actualSpan, 0.0, 1.0) * 5.0;
               return SekkeSkillMotion.bitePose(normalizedTick, leapAge + 5.0, takeoffFloor, leapDir2, targetFeet, chestHeight);
            }
         }
      }
   }

   @Nullable
   private static double[] lizardPoint(
      CloverMoveDef def,
      double tick,
      CloverMoveMotion.Context ctx,
      @Nullable double[] baked,
      CloverCastRig rig,
      List<CloverSekkeEventPayload> events,
      boolean holdAtImpact
   ) {
      CloverSekkeEventPayload impact = terminal(events);
      if (!holdAtImpact && impact != null && tick > age(impact)) {
         return null;
      } else {
         double sampleTick = holdAtImpact && impact != null ? age(impact) : tick;
         CloverSekkeEventPayload release = event(events, "release");
         if (release != null && !(sampleTick < age(release))) {
            SekkeSkillMotion.Pose bite = lizardBitePose(sampleTick, rig, events);
            if (bite != null) {
               return bite.pos();
            } else {
               CloverSekkeEventPayload leap = event(events, "leap");
               if (leap != null && sampleTick >= age(leap)) {
                  return rig.toLab(point(leap, sampleTick));
               } else {
                  CloverSekkeEventPayload segment = release;

                  for (CloverSekkeEventPayload e : events) {
                     if (e.event().equals("steer") && sampleTick >= age(e) && age(e) >= age(segment)) {
                        segment = e;
                     }
                  }

                  double travelBeat = def.beat("travel");
                  return sampleTick < travelBeat ? rig.toLab(point(segment, sampleTick)) : rig.toLab(groundPoint(segment, sampleTick, travelBeat));
               }
            }
         } else if (baked == null) {
            return null;
         } else {
            double[] book = ctx.anchor("book", sampleTick);
            double u = Math.clamp((sampleTick - def.beat("release")) / 6.0, 0.0, 1.0);
            return new double[]{book[0], book[1] + 0.14, book[2] + 0.15 - 0.4 * u * u * (3.0 - 2.0 * u)};
         }
      }
   }

   @Nullable
   private static double[] lizardHeading(
      CloverMoveDef def,
      double tick,
      CloverMoveMotion.Context ctx,
      @Nullable double[] baked,
      CloverCastRig rig,
      List<CloverSekkeEventPayload> events,
      boolean holdAtImpact
   ) {
      CloverSekkeEventPayload impact = terminal(events);
      double sampleTick = holdAtImpact && impact != null ? age(impact) : tick;
      SekkeSkillMotion.Pose bite = lizardBitePose(sampleTick, rig, events);
      if (bite != null) {
         return bite.forward();
      } else {
         CloverSekkeEventPayload release = event(events, "release");
         CloverSekkeEventPayload leap = event(events, "leap");
         double travelBeat = def.beat("travel");
         boolean groundRun = release != null && sampleTick >= travelBeat && (leap == null || sampleTick < age(leap));
         double[] a = lizardPoint(def, Math.max(0.0, sampleTick - 0.1), ctx, baked, rig, events, false);
         double[] b = lizardPoint(def, sampleTick, ctx, baked, rig, events, true);
         if (a != null && b != null) {
            double dx = b[0] - a[0];
            double dy = b[1] - a[1];
            double dz = b[2] - a[2];
            if (groundRun) {
               CloverSekkeEventPayload segment = release;

               for (CloverSekkeEventPayload e : events) {
                  if (e.event().equals("steer") && sampleTick >= age(e) && age(e) >= age(segment)) {
                     segment = e;
                  }
               }

               double horiz = Math.hypot(dx, dz);
               if (horiz > 1.0E-5) {
                  double hx = dx / horiz;
                  double hz = dz / horiz;
                  double pitchRad = groundStepLookahead(segment, sampleTick, travelBeat).pitchRad();
                  double cp = Math.cos(pitchRad);
                  double sp = Math.sin(pitchRad);
                  return new double[]{hx * cp, sp, hz * cp};
               }

               if (segment.direction().lengthSqr() > 1.0E-8) {
                  double[] d2 = labDir2(rig, segment.pos(), segment.direction());
                  return new double[]{d2[0], 0.0, d2[1]};
               }

               dy = 0.0;
            }

            double len = Math.hypot(Math.hypot(dx, dy), dz);
            if (len > 1.0E-6) {
               return new double[]{dx / len, dy / len, dz / len};
            }
         }

         if (impact != null && impact.direction().lengthSqr() > 1.0E-8) {
            double[] p0 = rig.toLab(impact.pos());
            double[] p1 = rig.toLab(impact.pos().add(impact.direction()));
            double dxx = p1[0] - p0[0];
            double dyx = p1[1] - p0[1];
            double dzx = p1[2] - p0[2];
            double len = Math.hypot(Math.hypot(dxx, dyx), dzx);
            if (len > 1.0E-6) {
               return new double[]{dxx / len, dyx / len, dzx / len};
            }
         }

         return new double[]{0.0, 0.0, -1.0};
      }
   }

   private static double[] labDir2(CloverCastRig rig, Vec3 origin, Vec3 dir) {
      double[] a = rig.toLab(origin);
      double[] b = rig.toLab(origin.add(dir));
      double dx = b[0] - a[0];
      double dz = b[2] - a[2];
      double len = Math.hypot(dx, dz);
      return len > 1.0E-6 ? new double[]{dx / len, dz / len} : new double[]{0.0, -1.0};
   }

   @Nullable
   private static Vec3 lastPredictedGround(List<CloverSekkeEventPayload> events) {
      CloverSekkeEventPayload segment = null;

      for (CloverSekkeEventPayload e : events) {
         if ((e.event().equals("release") || e.event().equals("steer")) && !e.path().isEmpty()) {
            segment = e;
         }
      }

      return segment == null ? null : segment.path().getLast();
   }

   public static double ridePoseTick(double tick, List<CloverSekkeEventPayload> events) {
      CloverSekkeKit.Ride rules = CloverSekkeKit.page("sekke_shooting_star").ride();
      CloverSekkeEventPayload brake = event(events, "brake");
      CloverSekkeEventPayload land = event(events, "land");
      if (land != null && tick >= age(land)) {
         return rules.land() + tick - age(land);
      } else if (brake != null && tick >= age(brake)) {
         return rules.brake() + tick - age(brake);
      } else {
         return !(tick < rules.brake()) && event(events, "ride") != null ? rules.brake() - 0.01 : tick;
      }
   }

   @Nullable
   static double[] impactAnchor(String name, CloverCastRig rig, List<CloverSekkeEventPayload> events) {
      CloverSekkeEventPayload e = terminal(events);
      if (e == null) {
         return null;
      } else {
         double[] at = rig.toLab(e.pos());
         if (name.equals("target_feet") || name.equals("target_ground")) {
            double ground = rig.groundY(at[0], at[2], at[1]);
            if (Double.isFinite(ground)) {
               at[1] = ground;
            }
         }

         return at;
      }
   }

   @Nullable
   private static CloverSekkeEventPayload terminal(List<CloverSekkeEventPayload> events) {
      for (CloverSekkeEventPayload e : events) {
         if (e.event().equals("hit") || e.event().equals("blocked") || e.event().equals("ground")) {
            return e;
         }
      }

      return null;
   }

   @Nullable
   private static CloverSekkeEventPayload event(List<CloverSekkeEventPayload> events, String kind) {
      for (CloverSekkeEventPayload e : events) {
         if (e.event().equals(kind)) {
            return e;
         }
      }

      return null;
   }

   private static int age(CloverSekkeEventPayload e) {
      return Math.toIntExact(e.tick() - e.start());
   }

   private static Vec3 point(CloverSekkeEventPayload segment, double tick) {
      if (segment.path().isEmpty()) {
         return segment.pos();
      } else {
         double age = Math.clamp(tick - age(segment), 0.0, segment.path().size() - 1.0);
         int i = (int)age;
         return segment.path().get(i).lerp(segment.path().get(Math.min(i + 1, segment.path().size() - 1)), age - i);
      }
   }

   private static CloverSekkeSpecialMotion.StepLookahead groundStepLookahead(CloverSekkeEventPayload segment, double tick, double travelBeat) {
      List<Vec3> path = segment.path();
      if (path.isEmpty()) {
         return new CloverSekkeSpecialMotion.StepLookahead(segment.pos().y, 0.0);
      } else if (path.size() == 1) {
         return new CloverSekkeSpecialMotion.StepLookahead(path.getFirst().y, 0.0);
      } else {
         double local = Math.clamp(tick - age(segment), 0.0, path.size() - 1.0);
         int i = (int)local;
         int j = Math.min(path.size() - 1, i + 1);
         double f = local - i;
         Vec3 a = path.get(i);
         Vec3 b = path.get(j);
         double dy = b.y - a.y;
         int runStartIdx = Math.clamp((long)((int)Math.ceil(travelBeat - age(segment))), 0, path.size() - 1);
         double[] arc = new double[path.size()];

         for (int k = 1; k < path.size(); k++) {
            Vec3 p0 = path.get(k - 1);
            Vec3 p1 = path.get(k);
            arc[k] = arc[k - 1] + Math.hypot(p1.x - p0.x, p1.z - p0.z);
         }

         double curS = arc[i] + (arc[j] - arc[i]) * f;
         double y = a.y + dy * (dy < -0.05 ? smooth(Math.max(0.0, (f - 0.35) / 0.65)) : f);
         double pitchRad = 0.0;

         for (int k = runStartIdx; k < path.size() - 1; k++) {
            double stepDy = path.get(k + 1).y - path.get(k).y;
            if (stepDy > 0.05) {
               double edgeS = 0.5 * (arc[k] + arc[k + 1]);
               double dAhead = edgeS - curS;
               double u = (1.35 - dAhead) / 1.3;
               if (u > 0.0 && u < 1.15) {
                  double clamped = Math.clamp(u, 0.0, 1.0);
                  y = Math.max(y, path.get(k).y + stepDy * smooth(clamped));
                  if (u > 0.0 && u < 1.0) {
                     double maxRad = Math.toRadians(34.0) * Math.min(1.0, stepDy);
                     pitchRad = Math.max(pitchRad, maxRad * Math.pow(Math.sin(Math.PI * clamped), 0.85));
                  }
               }
            } else if (stepDy < -0.05 && k == i) {
               double dropRad = Math.toRadians(20.0) * Math.min(1.0, -stepDy);
               pitchRad = Math.min(pitchRad, -dropRad * Math.sin(Math.PI * f));
            }
         }

         return new CloverSekkeSpecialMotion.StepLookahead(y, pitchRad);
      }
   }

   private static Vec3 groundPoint(CloverSekkeEventPayload segment, double tick, double travelBeat) {
      if (segment.path().isEmpty()) {
         return segment.pos();
      } else {
         double local = Math.clamp(tick - age(segment), 0.0, segment.path().size() - 1.0);
         int i = (int)local;
         int j = Math.min(segment.path().size() - 1, i + 1);
         double f = local - i;
         Vec3 a = segment.path().get(i);
         Vec3 b = segment.path().get(j);
         double y = groundStepLookahead(segment, tick, travelBeat).y();
         return new Vec3(a.x + (b.x - a.x) * f, y, a.z + (b.z - a.z) * f);
      }
   }

   private static double smooth(double x) {
      double t = Math.clamp(x, 0.0, 1.0);
      return t * t * (3.0 - 2.0 * t);
   }

   private record StepLookahead(double y, double pitchRad) {
   }
}
