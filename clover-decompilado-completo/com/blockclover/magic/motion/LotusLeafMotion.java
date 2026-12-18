package com.blockclover.magic.motion;

import com.blockclover.magic.LotusSkillRules;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.DoubleUnaryOperator;
import org.jspecify.annotations.Nullable;

public final class LotusLeafMotion {
   public static final double TEXEL = 0.0625;
   private static final double EPS = 1.0E-8;
   private static final int[] ASH_MOTE_SLOTS = new int[]{6, 0, 1, 7, 2};
   public static final LotusLeafMotion.Socket HUMANOID_MOUTH = new LotusLeafMotion.Socket("bipedHead", 0.0, 26.0, -4.0);
   public static final LotusLeafMotion.Socket HUMANOID_EYE = new LotusLeafMotion.Socket("bipedHead", 0.0, 25.92, 0.0);
   public static final LotusLeafMotion.Socket HUMANOID_LOTUS_COAT = new LotusLeafMotion.Socket("bipedBody", 0.0, 13.5, 2.75);
   public static final LotusLeafMotion.Socket HUMANOID_ASH_SHOULDER = new LotusLeafMotion.Socket("bipedBody", 0.0, 18.1, 1.0);
   public static final LotusLeafMotion.Socket BOAR_MOUTH = new LotusLeafMotion.Socket("jaw", 0.0, 9.6, -24.5);
   public static final LotusLeafMotion.Socket BOAR_EYE = new LotusLeafMotion.Socket("head", 0.0, 18.83, -18.52);
   public static final LotusLeafMotion.Socket BOAR_ASH_SHOULDER = new LotusLeafMotion.Socket("body", 0.0, 21.0, -5.0);
   public static final LotusLeafMotion.Socket WOLF_MOUTH = new LotusLeafMotion.Socket("jaw", 0.0, 33.4, -34.8);
   public static final LotusLeafMotion.Socket WOLF_EYE = new LotusLeafMotion.Socket("head", 0.0, 39.6, -25.0);
   public static final LotusLeafMotion.Socket WOLF_ASH_SHOULDER = new LotusLeafMotion.Socket("body", 0.0, 32.0, -8.0);

   private LotusLeafMotion() {
   }

   @Nullable
   public static LotusLeafMotion.Socket socket(String rig, String name) {
      return switch (rig) {
         case "humanoid" -> {
            switch (name) {
               case "mouth":
                  yield HUMANOID_MOUTH;
               case "eye":
                  yield HUMANOID_EYE;
               case "lotus_coat":
                  yield HUMANOID_LOTUS_COAT;
               case "ash_shoulder":
                  yield HUMANOID_ASH_SHOULDER;
               default:
                  yield null;
            }
         }
         case "saussy_boar", "boar" -> {
            switch (name) {
               case "mouth":
                  yield BOAR_MOUTH;
               case "eye":
                  yield BOAR_EYE;
               case "ash_shoulder":
                  yield BOAR_ASH_SHOULDER;
               default:
                  yield null;
            }
         }
         case "wild_wolf", "wolf" -> {
            switch (name) {
               case "mouth":
                  yield WOLF_MOUTH;
               case "eye":
                  yield WOLF_EYE;
               case "ash_shoulder":
                  yield WOLF_ASH_SHOULDER;
               default:
                  yield null;
            }
         }
         default -> null;
      };
   }

   @Nullable
   public static LotusLeafMotion.Piece clearWardAttacker(
      LotusLeafMotion.Terrain terrain, LotusLeafMotion.Piece piece, double[] recipient, double[] attacker, double attackerWidth
   ) {
      if ("impactFold".equals(piece.paint()) && !(Math.abs(attacker[1] - recipient[1]) > 1.6)) {
         double dx = attacker[0] - recipient[0];
         double dz = attacker[2] - recipient[2];
         double distance = Math.hypot(dx, dz);
         double clearance = 0.5 * attackerWidth + 0.25;
         if (!(distance < 1.0E-8) && !(distance >= 3.0 + clearance)) {
            dx /= distance;
            dz /= distance;
            double[] pos = piece.pos();
            double along = (pos[0] - recipient[0]) * dx + (pos[2] - recipient[2]) * dz;
            double sin = Math.sin(piece.angle());
            double cos = Math.cos(piece.angle());
            double x = dx * cos - dz * sin;
            double z = dx * sin + dz * cos;
            double extent = (Math.max(-16.0 * x, 10.0 * x) + Math.max(-4.0 * z, 6.0 * z)) * 0.0625;
            double shift = Math.min(along - 0.25, along + extent - (distance - clearance));
            if (shift <= 0.0) {
               return piece;
            } else {
               double[] adjusted = xyz(pos, -dx * shift, 0.0, -dz * shift);
               return adjusted[1] - recipient[1] + 0.88 > roofRoom(terrain.boxes(), rect(adjusted[0], adjusted[2], 1.0, 1.0), recipient[1])
                  ? null
                  : new LotusLeafMotion.Piece(
                     piece.move(),
                     piece.kind(),
                     piece.paint(),
                     piece.slot(),
                     adjusted,
                     piece.alpha(),
                     piece.angle(),
                     piece.pitch(),
                     piece.ground(),
                     piece.wear(),
                     piece.frame(),
                     piece.ceiling()
                  );
            }
         } else {
            return piece;
         }
      } else {
         return piece;
      }
   }

   @Nullable
   public static LotusLeafMotion.Piece inRecipientEyes(LotusLeafMotion.Piece p, double eyeX, double eyeY, double eyeZ, double wardX, double wardY, double wardZ) {
      boolean cough = "coughing_fit".equals(p.kind());
      boolean palm = "open_palm".equals(p.kind()) || "palm_ward_spent".equals(p.kind());
      if (!cough && !palm) {
         return p;
      } else {
         if (palm && ("ward".equals(p.paint()) || "guardFold".equals(p.paint()) || "impactFold".equals(p.paint()))) {
            double dx = eyeX - wardX;
            double dz = eyeZ - wardZ;
            if (dx * dx + dz * dz <= 9.0 && eyeY >= wardY - 0.5 && eyeY <= wardY + 3.5) {
               return null;
            }
         }

         String var33 = p.paint();

         double radius = switch (var33) {
            case "impactFold" -> 1.35;
            case "guardFold" -> 0.74;
            case "ward" -> 0.52;
            case "cough" -> 0.36;
            case "cough_tail", "wardPuff" -> 0.24;
            default -> 0.1;
         };
         double[] pos = p.pos();
         double dx = pos[0] - eyeX;
         double dy = pos[1] - eyeY;
         double dz = pos[2] - eyeZ;
         double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
         double clearance = cough ? 1.45 : 0.82;
         if ("wardPuff".equals(p.paint())) {
            clearance = 2.25;
         }

         double fade = clamp((distance - radius - clearance) / 0.55);
         if (fade <= 0.0) {
            return null;
         } else if (fade >= 1.0) {
            return p;
         } else {
            double alpha = p.alpha() * fade * fade * (3.0 - 2.0 * fade);
            return new LotusLeafMotion.Piece(
               p.move(), p.kind(), p.paint(), p.slot(), pos, alpha, p.angle(), p.pitch(), p.ground(), p.wear(), p.frame(), p.ceiling()
            );
         }
      }
   }

   public static LotusLeafMotion.SocketFrame nativeMouth(double eyeX, double eyeY, double eyeZ, double labYaw, double pitch, double scale) {
      double sin = Math.sin(labYaw);
      double cos = Math.cos(labYaw);
      double sp = Math.sin(pitch);
      double cp = Math.cos(pitch);
      double[] forward = new double[]{-sin * cp, -sp, -cos * cp};
      double[] up = new double[]{-sin * sp, cp, -cos * sp};
      double[] lip = new double[]{eyeX, eyeY, eyeZ};

      for (int i = 0; i < 3; i++) {
         lip[i] += scale * 0.0625 * (4.0 * forward[i] - 2.0 * up[i]);
      }

      return new LotusLeafMotion.SocketFrame(HUMANOID_MOUTH.bone(), lip, new double[]{cos, 0.0, -sin}, up, forward);
   }

   private static double clamp(double value) {
      return Math.max(0.0, Math.min(1.0, value));
   }

   private static double[] xyz(double[] p, double x, double y, double z) {
      return new double[]{p[0] + x, p[1] + y, p[2] + z};
   }

   private static double fade(double age, double life, double enter, double leave) {
      return Math.min(clamp((age + 1.0) / enter), clamp((life - age) / leave));
   }

   private static boolean overlaps(LotusLeafMotion.Rect r, LotusSkillRules.Box3 b) {
      return r.x0 < b.maxX() - 1.0E-8 && r.x1 > b.minX() + 1.0E-8 && r.z0 < b.maxZ() - 1.0E-8 && r.z1 > b.minZ() + 1.0E-8;
   }

   private static LotusLeafMotion.Rect rect(double x, double z, double rx, double rz) {
      return new LotusLeafMotion.Rect(x - rx, x + rx, z - rz, z + rz);
   }

   public static double roofRoom(List<LotusSkillRules.Box3> boxes, double cx, double cz, double rx, double rz, double floor) {
      return roofRoom(boxes, rect(cx, cz, rx, rz), floor);
   }

   private static double roofRoom(List<LotusSkillRules.Box3> boxes, LotusLeafMotion.Rect footprint, double floor) {
      double room = Double.POSITIVE_INFINITY;

      for (LotusSkillRules.Box3 b : boxes) {
         if (b.maxY() > floor && overlaps(footprint, b)) {
            room = Math.min(room, Math.max(0.0, b.minY() - floor));
         }
      }

      return room;
   }

   static double siphonClearance(List<LotusSkillRules.Box3> boxes, double[] at, double dx, double dz, double distance) {
      if (boxes.isEmpty()) {
         return Double.POSITIVE_INFINITY;
      } else {
         double reach = Math.min(4.15, 0.72 * distance);
         double across = 2.5;
         LotusLeafMotion.Rect sweep = rect(
            at[0] + dx * reach * 0.5,
            at[2] + dz * reach * 0.5,
            Math.abs(dx) * reach * 0.5 + Math.abs(dz) * across + 1.5,
            Math.abs(dz) * reach * 0.5 + Math.abs(dx) * across + 1.5
         );
         double room = Double.POSITIVE_INFINITY;

         for (LotusSkillRules.Box3 box : boxes) {
            if (box.minY() > at[1] && overlaps(sweep, box)) {
               room = Math.min(room, box.minY() - at[1]);
            }
         }

         return room;
      }
   }

   static double siphonStop(List<LotusSkillRules.Box3> boxes, double[] at, double[] offset, double height, double bottom, double top, double rx, double rz) {
      double stop = 1.0;

      for (LotusSkillRules.Box3 box : boxes) {
         if (!(box.minY() >= at[1] + height + top) && !(box.maxY() <= at[1] + height - bottom)) {
            double enter = 0.0;
            double exit = 1.0;

            for (int axisIdx = 0; axisIdx < 2; axisIdx++) {
               int axis = axisIdx == 0 ? 0 : 2;
               double radius = axisIdx == 0 ? rx : rz;
               double lo = (axis == 0 ? box.minX() : box.minZ()) - radius - at[axis];
               double hi = (axis == 0 ? box.maxX() : box.maxZ()) + radius - at[axis];
               double delta = offset[axis];
               if (Math.abs(delta) < 1.0E-8) {
                  if (lo >= 0.0 || hi <= 0.0) {
                     exit = -1.0;
                     break;
                  }
               } else {
                  double a = lo / delta;
                  double b = hi / delta;
                  enter = Math.max(enter, Math.min(a, b));
                  exit = Math.min(exit, Math.max(a, b));
               }
            }

            if (exit > enter) {
               stop = Math.min(stop, enter);
            }
         }
      }

      return stop;
   }

   @Nullable
   static double[] printStep(LotusLeafMotion.Terrain terrain, double[] origin, double[] requested, double rx, double rz) {
      List<LotusSkillRules.Box3> boxes = terrain.boxes();
      List<LotusSkillRules.Box3> gaps = terrain.gaps();
      List<LotusSkillRules.Box3> unloaded = terrain.unloaded();
      if (terrain.flatFloorAtZero() && boxes.isEmpty() && gaps.isEmpty() && unloaded.isEmpty()) {
         return requested;
      } else {
         double x = origin[0];
         double y = origin[1];
         double z = origin[2];
         List<LotusSkillRules.Box3> floor = new ArrayList<>();
         List<LotusSkillRules.Box3> blocked = new ArrayList<>();

         for (LotusSkillRules.Box3 b : boxes) {
            if (Math.abs(b.maxY() - y) < 1.0E-7) {
               floor.add(b);
            }

            if (b.minY() <= y + 1.0E-7 && b.maxY() > y + 1.0E-7) {
               blocked.add(b);
            }
         }

         blocked.addAll(unloaded);
         List<LotusSkillRules.Box3> floorAndGaps = new ArrayList<>(floor.size() + gaps.size());
         floorAndGaps.addAll(floor);
         floorAndGaps.addAll(gaps);
         List<LotusSkillRules.Box3> allTerrain = new ArrayList<>(floor.size() + blocked.size() + gaps.size());
         allTerrain.addAll(floor);
         allTerrain.addAll(blocked);
         allTerrain.addAll(gaps);
         if (isPrintSupported(requested[0], requested[2], x, y, z, rx, rz, floor, blocked, gaps, floorAndGaps, terrain.flatFloorAtZero())) {
            return requested;
         } else if (isPrintSupported(origin[0], origin[2], x, y, z, rx, rz, floor, blocked, gaps, floorAndGaps, terrain.flatFloorAtZero())) {
            return origin;
         } else {
            Set<Double> xs = new LinkedHashSet<>();
            Set<Double> zs = new LinkedHashSet<>();
            xs.add(x);
            zs.add(z);

            for (LotusSkillRules.Box3 b : allTerrain) {
               for (double edgeX : new double[]{b.minX(), b.maxX()}) {
                  for (double v : new double[]{edgeX - rx, edgeX + rx}) {
                     if (Math.abs(v - x) <= rx + 1.0E-7) {
                        xs.add(v);
                     }
                  }
               }

               for (double edgeZ : new double[]{b.minZ(), b.maxZ()}) {
                  for (double vx : new double[]{edgeZ - rz, edgeZ + rz}) {
                     if (Math.abs(vx - z) <= rz + 1.0E-7) {
                        zs.add(vx);
                     }
                  }
               }
            }

            List<double[]> candidates = new ArrayList<>(xs.size() * zs.size());

            for (double px : xs) {
               for (double pz : zs) {
                  candidates.add(new double[]{px, y, pz});
               }
            }

            candidates.sort(Comparator.comparingDouble(a -> Math.hypot(a[0] - x, a[2] - z)));

            for (double[] candidate : candidates) {
               if (isPrintSupported(candidate[0], candidate[2], x, y, z, rx, rz, floor, blocked, gaps, floorAndGaps, terrain.flatFloorAtZero())) {
                  return candidate;
               }
            }

            return null;
         }
      }
   }

   private static boolean isPrintSupported(
      double px,
      double pz,
      double x,
      double y,
      double z,
      double rx,
      double rz,
      List<LotusSkillRules.Box3> floor,
      List<LotusSkillRules.Box3> blocked,
      List<LotusSkillRules.Box3> gaps,
      List<LotusSkillRules.Box3> floorAndGaps,
      boolean flatFloorAtZero
   ) {
      LotusLeafMotion.Rect r = new LotusLeafMotion.Rect(Math.min(px - rx, x), Math.max(px + rx, x), Math.min(pz - rz, z), Math.max(pz + rz, z));

      for (LotusSkillRules.Box3 b : blocked) {
         if (overlaps(r, b)) {
            return false;
         }
      }

      boolean flatBase = flatFloorAtZero && y == 0.0;
      if (flatBase) {
         boolean anyGap = false;

         for (LotusSkillRules.Box3 g : gaps) {
            if (overlaps(r, g)) {
               anyGap = true;
               break;
            }
         }

         if (!anyGap) {
            return true;
         }
      }

      List<Double> xs = new ArrayList<>();
      List<Double> zs = new ArrayList<>();
      xs.add(r.x0);
      xs.add(r.x1);
      zs.add(r.z0);
      zs.add(r.z1);

      for (LotusSkillRules.Box3 bx : floorAndGaps) {
         if (overlaps(r, bx)) {
            if (r.x0 < bx.minX() && bx.minX() < r.x1) {
               xs.add(bx.minX());
            }

            if (r.x0 < bx.maxX() && bx.maxX() < r.x1) {
               xs.add(bx.maxX());
            }

            if (r.z0 < bx.minZ() && bx.minZ() < r.z1) {
               zs.add(bx.minZ());
            }

            if (r.z0 < bx.maxZ() && bx.maxZ() < r.z1) {
               zs.add(bx.maxZ());
            }
         }
      }

      xs.sort(Double::compareTo);
      zs.sort(Double::compareTo);

      for (int i = 1; i < xs.size(); i++) {
         double xLo = xs.get(i - 1);
         double xHi = xs.get(i);
         if (xHi != xLo) {
            for (int j = 1; j < zs.size(); j++) {
               double zLo = zs.get(j - 1);
               double zHi = zs.get(j);
               if (zHi != zLo) {
                  LotusLeafMotion.Rect probe = rect((xLo + xHi) * 0.5, (zLo + zHi) * 0.5, 0.0, 0.0);
                  boolean hasFloor = false;

                  for (LotusSkillRules.Box3 f : floor) {
                     if (overlaps(probe, f)) {
                        hasFloor = true;
                        break;
                     }
                  }

                  if (!hasFloor) {
                     if (!flatBase) {
                        return false;
                     }

                     for (LotusSkillRules.Box3 gx : gaps) {
                        if (overlaps(probe, gx)) {
                           return false;
                        }
                     }
                  }
               }
            }
         }
      }

      return true;
   }

   private static LotusLeafMotion.TearPose tearPose(double x, double z, double lift, double settled, double yaw, double pitch, double side) {
      double s = Math.sin(pitch);
      double c = Math.cos(pitch);
      double sy = Math.sin(yaw);
      double cy = Math.cos(yaw);
      double lean = 0.875 * s;
      double lateral = pitch != 0.0 ? side * 3.0 * 0.0625 : 0.0;
      double px = x + lean * sy + lateral * cy;
      double pz = z + lean * cy - lateral * sy;
      double height = 0.0625 * (14.0 * c + s) + lift * (1.0 - 0.73 * settled) + 0.54 * settled;
      double depth = 0.0625 * (15.0 * Math.abs(s) + 4.0 * Math.abs(c));
      double half = 0.4375;
      LotusLeafMotion.Rect footprint = rect(
         px + 0.0625 * s * sy, pz + 0.0625 * s * cy, half * Math.abs(cy) + depth * Math.abs(sy), half * Math.abs(sy) + depth * Math.abs(cy)
      );
      double top = height + 0.0625 * (c + 15.0 * Math.abs(c) + 4.0 * Math.abs(s));
      return new LotusLeafMotion.TearPose(px, pz, height, pitch, lean, footprint, top);
   }

   private static LotusLeafMotion.WardPose wardPose(boolean back, double[] at, double yaw, @Nullable double[] ownerAt, double age) {
      double phase = age * 0.12;
      double roll = Math.sin(phase);
      if (back) {
         double right = 1.09 + 0.09 * roll;
         double behind = 0.49 + 0.11 * Math.cos(phase);
         return new LotusLeafMotion.WardPose(
            xyz(at, right * Math.cos(yaw) + behind * Math.sin(yaw), 1.78 + 0.13 * Math.sin(phase * 0.81), -right * Math.sin(yaw) + behind * Math.cos(yaw)),
            yaw - 0.32 + 0.27 * roll
         );
      } else {
         double dx = (ownerAt != null ? ownerAt[0] : at[0]) - at[0];
         double dz = (ownerAt != null ? ownerAt[2] : at[2]) - at[2];
         double facing = Math.hypot(dx, dz) > 0.01 ? Math.atan2(dx, dz) : yaw + Math.PI;
         double azimuth = facing + 1.02 + 0.14 * roll;
         double reach = 1.09 + 0.045 * Math.cos(phase);
         return new LotusLeafMotion.WardPose(
            xyz(at, reach * Math.sin(azimuth), 1.6 + 0.11 * Math.sin(phase * 0.91), reach * Math.cos(azimuth)), facing + 0.18 + 0.27 * Math.cos(phase)
         );
      }
   }

   @Nullable
   public static LotusLeafMotion.Piece movementMark(
      LotusLeafMotion.Cue row, double t, @Nullable LotusLeafMotion.ActorAnchor actor, @Nullable LotusLeafMotion.SocketFrame attachment, boolean plume
   ) {
      if (actor != null && actor.alive()) {
         double age = t - row.from();
         double left = row.until() - t;
         if (!(age < 0.0) && !(left <= 0.0)) {
            double[] fPos = actor.pos();
            double[] fHeading = actor.heading() != null ? actor.heading() : new double[]{0.0, -1.0};
            if ("evening_dew".equals(row.kind())) {
               int cleanDelay = actor.exposureCleanDelay();
               if (cleanDelay > 0 && actor.exposureStacks() > 0) {
                  double peelTicks = Math.min(row.until() - row.from(), Math.max(14.0, cleanDelay * 2.0));
                  double progress = clamp(1.0 - left / peelTicks);
                  double lift = progress * progress * (3.0 - 2.0 * progress);
                  if (plume && progress == 0.0) {
                     return null;
                  } else {
                     double[] dir = row.toward() != null ? row.toward() : fHeading;
                     double facing = Math.atan2(dir[0], dir[1]);
                     double curl = Math.sin(age * 0.16);
                     double flank = facing + 1.12 + 0.045 * curl;
                     double distance = plume ? 0.82 + 0.57 * lift : 0.72 + 0.035 * curl;
                     double height = plume ? 1.49 + 1.26 * lift : 1.13 + 0.03 * Math.sin(age * 0.15) * (1.0 - lift) + 0.21 * lift;
                     double[] shoulder = attachment != null ? attachment.at() : new double[]{fPos[0], fPos[1] + 1.13, fPos[2]};
                     double[] pos = new double[]{
                        shoulder[0] + distance * Math.sin(flank), shoulder[1] + height - 1.13, shoulder[2] + distance * Math.cos(flank)
                     };
                     double angle = facing + 0.14 * curl + (plume ? 0.5 * lift : 0.18 * lift);
                     double entering = plume ? clamp((progress * peelTicks + 0.15) / 3.5) : clamp((age + 0.3) / 4.0);
                     double leaving = clamp(left / (plume ? 5.5 : 9.0));
                     double alpha = entering * entering * (3.0 - 2.0 * entering) * leaving * leaving * (3.0 - 2.0 * leaving);
                     int wear = Math.min(5, (int)Math.floor(5.99 * (1.0 - alpha)));
                     String paint = plume ? "ashPlume" : "flecks";
                     int frame = 6 * ((int)Math.floor(age * 0.35 + (plume ? 2.0 : 0.0)) % 4) + wear;
                     return new LotusLeafMotion.Piece(row.move(), row.kind(), paint, 0, pos, alpha, angle, 0.0, false, wear, frame, 17);
                  }
               } else {
                  return null;
               }
            } else {
               LotusSkillRules.SmokeStride stride = actor.smokeStride();
               if (stride != null && stride.tick() == (long)Math.floor(t + 1.0E-6) && stride.groundValid() && !(Math.abs(fPos[1] - stride.groundY()) > 0.13)) {
                  boolean isRecovery = false;
                  boolean isSlip = false;
                  String sub = row.kind();
                  String shape;
                  boolean flagMatches;
                  switch (sub) {
                     case "crosswind":
                        flagMatches = stride.slip();
                        shape = "slip";
                        isSlip = true;
                        break;
                     case "soot_ribbon":
                        flagMatches = stride.ribbon();
                        shape = "ribbon";
                        break;
                     case "loose_sleeves":
                        flagMatches = stride.recovery();
                        shape = "cuff";
                        isRecovery = true;
                        break;
                     default:
                        return null;
                  }

                  if (!flagMatches) {
                     return null;
                  } else {
                     double sub = clamp(t - stride.tick());
                     double dx = stride.flowFromX() + (stride.flowToX() - stride.flowFromX()) * sub;
                     double dz = stride.flowFromZ() + (stride.flowToZ() - stride.flowFromZ()) * sub;
                     double sideX = -fHeading[1];
                     double sideZ = fHeading[0];
                     double phase = age / (isRecovery ? 7.0 : 10.0);
                     double swell = (1.0 - Math.cos(phase * 2.0 * Math.PI)) * 0.5;
                     double lateral = dx * sideX + dz * sideZ;
                     double yaw = stride.yawFrom() + sub * (stride.yawTo() - stride.yawFrom());
                     double[] pos;
                     double angle;
                     if (!isRecovery && !isSlip) {
                        double foot = -lateral + (1.0 - Math.abs(lateral)) * Math.cos(phase * Math.PI);
                        double width = 0.36 + 0.065 * swell;
                        double behind = 0.19 + 0.18 * swell;
                        pos = new double[]{
                           fPos[0] + sideX * width * foot - dx * behind, stride.groundY() + 0.18 + 0.095 * swell, fPos[2] + sideZ * width * foot - dz * behind
                        };
                        angle = yaw + 0.065 * foot;
                     } else {
                        double[] seam = attachment != null
                           ? attachment.at()
                           : new double[]{fPos[0] - 0.17 * fHeading[0], fPos[1] + 0.84375, fPos[2] - 0.17 * fHeading[1]};
                        double[] right = attachment != null ? attachment.right() : new double[]{sideX, 0.0, sideZ};
                        double[] up = attachment != null ? attachment.up() : new double[]{0.0, 1.0, 0.0};
                        double along = isRecovery ? -0.2 * lateral : 0.36 * lateral;
                        double high = isRecovery ? 0.04 + 0.025 * swell : 0.16 + 0.055 * swell;
                        pos = new double[]{
                           seam[0] + right[0] * along + up[0] * high, seam[1] + right[1] * along + up[1] * high, seam[2] + right[2] * along + up[2] * high
                        };
                        angle = yaw + (isRecovery ? Math.PI : 0.0) + 0.1 * Math.sin(phase * Math.PI * 2.0);
                     }

                     double gate = Math.min(clamp((age + 0.22) / 2.5), clamp(left / 3.6));
                     double alpha = gate * (0.86 + 0.14 * swell);
                     int wear = Math.max((int)Math.floor(swell * 1.65), (int)Math.floor(5.99 * (1.0 - gate)));
                     int frame = 6 * ((int)Math.floor((age + 0.7) * 0.55) % 6) + wear;
                     return new LotusLeafMotion.Piece(row.move(), row.kind(), shape, 0, pos, alpha, angle, 0.0, false, wear, frame, 17);
                  }
               } else {
                  return null;
               }
            }
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   public static List<LotusLeafMotion.Piece> lotusLeafMarks(
      LotusLeafMotion.Terrain terrain, double t, List<LotusLeafMotion.Cue> skills, Map<String, LotusLeafMotion.ActorAnchor> anchors
   ) {
      List<LotusLeafMotion.Piece> out = new ArrayList<>();

      for (int i = skills.size() - 1; i >= 0; i--) {
         LotusLeafMotion.Cue row = skills.get(i);
         evaluateCue(terrain, t, row, anchors, out);
      }

      return out;
   }

   public static List<LotusLeafMotion.Piece> piecesForCue(
      LotusLeafMotion.Terrain terrain, double t, LotusLeafMotion.Cue row, Map<String, LotusLeafMotion.ActorAnchor> anchors
   ) {
      List<LotusLeafMotion.Piece> out = new ArrayList<>();
      evaluateCue(terrain, t, row, anchors, out);
      return out;
   }

   private static void addMark(
      List<LotusLeafMotion.Piece> out, String move, String kind, String paint, double[] pos, double alpha, double angle, boolean ground, int wear, int slot
   ) {
      if (alpha > 0.0) {
         out.add(new LotusLeafMotion.Piece(move, kind, paint, slot, pos, alpha, angle, 0.0, ground, wear, -1, 17));
      }
   }

   private static void evaluateCue(
      LotusLeafMotion.Terrain terrain, double t, LotusLeafMotion.Cue row, Map<String, LotusLeafMotion.ActorAnchor> anchors, List<LotusLeafMotion.Piece> out
   ) {
      double age = t - row.from();
      double life = row.until() - row.from();
      String kind = row.kind();
      String move = row.move();
      String type = row.eventType();
      if (LotusSkillRules.isPrivateMovement(kind)) {
         LotusLeafMotion.ActorAnchor actor = anchors.get(row.recipientKey());
         LotusLeafMotion.SocketFrame primary = actor == null ? null : ("evening_dew".equals(kind) ? actor.shoulder() : actor.coat());
         LotusLeafMotion.Piece piece = movementMark(row, t, actor, primary, false);
         if (piece != null) {
            out.add(piece);
            if ("evening_dew".equals(kind)) {
               LotusLeafMotion.Piece plume = movementMark(row, t, actor, actor.shoulder(), true);
               if (plume != null) {
                  out.add(plume);
               }
            }
         }
      } else {
         if ("finalBreath".equals(type) && age >= 0.0 && age < life) {
            evaluateFinalBreath(terrain, row, age, life, out);
         } else if (("palmWard".equals(type) || "palmWardSpent".equals(type) || "backWard".equals(type) || "backWardSpent".equals(type))
            && age >= 0.0
            && age < life) {
            evaluateWard(terrain, row, age, life, anchors, out);
         } else if ("cough".equals(type) && age >= 8.0 && age < 27.0) {
            evaluateCough(terrain, row, age, anchors, out);
         }
      }
   }

   private static double halfWidth(double angle, double wide, double len, double slope) {
      return (Math.abs(Math.cos(angle)) * wide + Math.abs(Math.sin(angle)) * (len + Math.sin(slope))) * 0.0625;
   }

   private static void evaluateFinalBreath(LotusLeafMotion.Terrain terrain, LotusLeafMotion.Cue e, double age, double life, List<LotusLeafMotion.Piece> out) {
      double[] toward = e.toward() != null ? e.toward() : new double[]{0.0, 1.0};
      double dx = toward[0];
      double dz = toward[1];
      double yaw = Math.atan2(dx, dz);
      double[] ePos = e.pos();
      double clearance = siphonClearance(terrain.boxes(), ePos, dx, dz, e.distance());

      for (int k = 0; k < 3; k++) {
         double elapsed = age - 2.0 * k;
         double duration = life - 2.0 * k;
         if (!(elapsed < 0.0)) {
            double u = clamp(elapsed / duration);
            double arch = Math.sin(Math.PI * u);
            double swept = 1.0 - Math.pow(1.0 - u, 2.15);
            double side = (k - 1) * (0.4 + 2.1 * Math.sin(Math.PI * swept));
            double travel = Math.min(4.15, 0.72 * e.distance()) * swept;
            double height = 0.92 + 2.53 * Math.sin(Math.PI * swept) + 0.74 * u + 0.43 * (k % 2) * arch;
            double[] pos = xyz(ePos, dx * travel + dz * side, height, dz * travel - dx * side);
            int wear = (int)Math.floor(3.0 * clamp((u - 0.48) / 0.52));
            double alpha = fade(elapsed, duration, 3.0, 5.0);
            if (clearance < 5.25) {
               double angle = yaw + (k - 1) * (0.42 + 0.54 * arch) + 0.19 * Math.sin((Math.PI * 2) * u);
               double pitch = Math.PI * (0.45 + 0.035 * arch);
               double sn = Math.sin(pitch);
               double cs = Math.cos(pitch);
               double bottom = (19.0 * cs + 7.0 * sn) * 0.0625;
               double top = (17.0 * cs + 5.0 * sn) * 0.0625;
               if (!(clearance < bottom + top + 0.03125)) {
                  double low = Math.max(bottom + 0.015625, Math.min(clearance - top - 0.015625, 0.78 + 0.23 * arch + 0.07 * (k % 2)));
                  double advance = travel + (1.0 - swept) * Math.min(0.95, 0.4 * e.distance());
                  double[] offset = new double[]{dx * advance + dz * side, 0.0, dz * advance - dx * side};
                  double depth = (19.0 * sn + 7.0 * cs) * 0.0625;
                  double ca = Math.abs(Math.cos(angle));
                  double sa = Math.abs(Math.sin(angle));
                  double rx = 0.8125 * ca + depth * sa;
                  double rz = 0.8125 * sa + depth * ca;
                  double stop = Math.min(
                     siphonStop(terrain.boxes(), ePos, offset, low, bottom, top, rx, rz),
                     siphonStop(terrain.unloaded(), ePos, offset, low, bottom, top, rx, rz)
                  );
                  if (stop > 0.0 && alpha > 0.0) {
                     out.add(
                        new LotusLeafMotion.Piece(
                           e.move(), e.kind(), "siphon", k, xyz(ePos, offset[0] * stop, low, offset[2] * stop), alpha, angle, pitch, false, wear, -1, 17
                        )
                     );
                  }
               }
            } else {
               double room = roofRoom(terrain.boxes(), rect(pos[0], pos[2], 0.95, 0.95), ePos[1]);
               if (!(height + 1.22 > room)) {
                  addMark(out, e.move(), e.kind(), "siphon", pos, alpha, yaw + (k - 1) * (0.8 + 1.4 * u) + u, false, wear, k);
               }
            }
         }
      }
   }

   private static double sweptRoom(List<LotusSkillRules.Box3> boxes, LotusLeafMotion.Rect r, double dx, double dz, double y) {
      return roofRoom(
         boxes, new LotusLeafMotion.Rect(r.x0 + Math.min(0.0, dx), r.x1 + Math.max(0.0, dx), r.z0 + Math.min(0.0, dz), r.z1 + Math.max(0.0, dz)), y
      );
   }

   private static void evaluateWard(
      LotusLeafMotion.Terrain terrain,
      LotusLeafMotion.Cue e,
      double age,
      double life,
      Map<String, LotusLeafMotion.ActorAnchor> anchors,
      List<LotusLeafMotion.Piece> out
   ) {
      boolean back = e.eventType().startsWith("back");
      boolean spent = e.eventType().endsWith("Spent");
      LotusLeafMotion.ActorAnchor anchor = anchors.get(e.recipientKey());
      if (anchor != null) {
         LotusLeafMotion.ActorAnchor ownerAnchor = anchors.get(e.ownerKey());
         if (!back) {
            double[] h = e.heading() != null ? e.heading() : new double[]{0.0, -1.0};
            double yaw = spent ? Math.atan2(-h[0], -h[1]) : anchor.yaw();
            double[] source = spent ? e.pos() : anchor.pos();
            double phase = spent ? e.eventTick() - e.since() : age;
            double[] ownerAt = spent ? (ownerAnchor != null ? e.ownerPos() : null) : (ownerAnchor != null ? ownerAnchor.pos() : null);
            LotusLeafMotion.WardPose guarded = wardPose(false, source, yaw, ownerAt, phase);
            double u = spent ? clamp(age / 9.0) : 0.0;
            double roll = Math.sin(phase * 0.16);
            if (spent && u > 0.0 && u < 1.0) {
               double facing = ownerAt != null ? Math.atan2(ownerAt[0] - source[0], ownerAt[2] - source[2]) : yaw + Math.PI;
               double forwardX = Math.sin(facing);
               double forwardZ = Math.cos(facing);
               double opening = clamp(age / 2.8);
               double swing = 1.0 - (1.0 - opening) * (1.0 - opening);
               double crest = Math.sin(Math.PI * u);
               double outward = 0.4 + 0.81 * u + 0.29 * crest;
               double[] center = xyz(source, 0.48 * forwardX, 1.54 + 0.78 * crest - 0.33 * u, 0.48 * forwardZ);
               double[] pivot = new double[]{
                  guarded.pos[0] + swing * (center[0] - guarded.pos[0]),
                  guarded.pos[1] + swing * (center[1] - guarded.pos[1]),
                  guarded.pos[2] + swing * (center[2] - guarded.pos[2])
               };
               double alpha = Math.min(clamp(age / 1.5), clamp((9.0 - age) / 3.6));

               for (int k = 0; k < 2; k++) {
                  double side = k != 0 ? 1.0 : -1.0;
                  double yawOut = facing + (k != 0 ? Math.PI : 0.0) + side * (0.12 + 0.48 * u);
                  double[] pos = xyz(pivot, side * forwardZ * outward * swing, -0.12 * k * u, -side * forwardX * outward * swing);
                  double room = roofRoom(terrain.boxes(), rect(pos[0], pos[2], 1.0, 1.0), source[1]);
                  if (pos[1] - source[1] + 0.88 <= room) {
                     addMark(out, e.move(), e.kind(), "impactFold", pos, alpha, yawOut, false, (int)Math.floor(3.0 * clamp((u - 0.32) / 0.64)), k);
                  }
               }
            }

            for (int kx = 0; kx < 2; kx++) {
               double sign = 2.0 * kx - 1.0;
               double angle = guarded.angle + sign * (0.26 + 0.12 * roll + u);
               double dist = sign * (0.36 + 0.38 * u);
               double[] pos = xyz(guarded.pos, dist * Math.cos(angle), -0.15 + 0.15 * sign * roll + 0.33 * u, -dist * Math.sin(angle));
               addMark(
                  out,
                  e.move(),
                  e.kind(),
                  "guardFold",
                  pos,
                  spent ? 1.0 - u : fade(age, life, 4.0, 6.0),
                  angle + kx * Math.PI,
                  false,
                  (int)Math.floor(3.0 * u),
                  kx
               );
            }
         }

         if (e.absorbed() > 0.0 && age < 9.0) {
            double[] h = e.heading() != null ? e.heading() : new double[]{0.0, -1.0};
            double yaw = Math.atan2(-h[0], -h[1]);
            LotusLeafMotion.WardPose burst = wardPose(back, e.pos(), yaw, ownerAnchor != null ? e.ownerPos() : null, e.eventTick() - e.since());
            double u = age / 9.0;
            double spread = 0.11 + 0.57 * (1.0 - (1.0 - u) * (1.0 - u));
            double alpha = fade(age, 9.0, 1.0, 5.0);

            for (int kx = 0; kx < 5; kx++) {
               double dir = burst.angle + kx * 2.4;
               addMark(
                  out,
                  e.move(),
                  e.kind(),
                  "wardPuff",
                  xyz(burst.pos, spread * Math.cos(dir), 0.055 * kx + 0.22 * u - 0.1 * (kx % 2), spread * Math.sin(dir)),
                  alpha * (1.0 - 0.06 * kx),
                  dir + 0.7 * u,
                  false,
                  (int)Math.floor(3.0 * u),
                  kx
               );
            }
         }

         if (!spent) {
            double[] ownerAt = ownerAnchor != null ? ownerAnchor.pos() : null;
            LotusLeafMotion.WardPose pose = wardPose(back, anchor.pos(), anchor.yaw(), ownerAt, age);
            double alpha = fade(age, life, 3.0, 6.0);
            addMark(out, e.move(), e.kind(), back ? "sash" : "ward", pose.pos, alpha, pose.angle, false, 0, 0);

            for (int kx = 0; kx < 2; kx++) {
               double phase = (age * 0.055 + kx * 0.45) % 1.0;
               double drift = 0.22 + 0.29 * phase;
               addMark(
                  out,
                  e.move(),
                  e.kind(),
                  "mote",
                  xyz(pose.pos, -drift * Math.cos(pose.angle), -0.11 - 0.17 * phase, drift * Math.sin(pose.angle)),
                  alpha * (1.0 - phase) * 0.83,
                  pose.angle + phase,
                  false,
                  0,
                  kx
               );
            }
         }
      }
   }

   private static void evaluateCough(
      LotusLeafMotion.Terrain terrain, LotusLeafMotion.Cue e, double age, Map<String, LotusLeafMotion.ActorAnchor> anchors, List<LotusLeafMotion.Piece> out
   ) {
      LotusLeafMotion.ActorAnchor actor = anchors.get(e.recipientKey());
      if (actor != null && actor.mouth() != null) {
         LotusLeafMotion.SocketFrame mouth = actor.mouth();
         boolean jaw = "jaw".equals(mouth.bone());
         double actorYaw = Math.atan2(-mouth.forward()[0], -mouth.forward()[2]);

         for (int beat = 0; beat < 2; beat++) {
            double dt = age - 8.0 - beat * 6.0;
            if (!(dt < 0.0) && !(dt >= 13.0)) {
               double u = dt / 13.0;
               double travel = 1.0 - (1.0 - u) * (1.0 - u);
               double yaw = actorYaw + (beat == 0 ? -0.64 : 0.68);
               double lipClearance = jaw ? clamp(dt / 3.0) : 1.0;
               double drift = 0.32 * lipClearance + 1.0 * travel;
               double up = 0.14 * lipClearance + 0.67 * travel;
               double alpha = fade(dt, 13.0, 2.0, 4.0);
               int wear = (int)Math.floor(3.0 * clamp((dt - 6.0) / 6.0));
               addBreath(
                  out,
                  terrain.boxes(),
                  e.move(),
                  e.kind(),
                  "cough",
                  mouth.at(),
                  xyz(mouth.at(), -Math.sin(yaw) * drift, up, -Math.cos(yaw) * drift),
                  alpha,
                  yaw,
                  4.0,
                  3.0,
                  3.0,
                  wear,
                  beat
               );
               addBreath(
                  out,
                  terrain.boxes(),
                  e.move(),
                  e.kind(),
                  "cough_tail",
                  mouth.at(),
                  xyz(mouth.at(), -Math.sin(yaw) * drift * 0.56, up * 0.51, -Math.cos(yaw) * drift * 0.56),
                  alpha * 0.83,
                  yaw + 1.1,
                  2.0,
                  2.0,
                  2.0,
                  wear,
                  beat
               );
            }
         }
      }
   }

   private static void addBreath(
      List<LotusLeafMotion.Piece> out,
      List<LotusSkillRules.Box3> boxes,
      String move,
      String kind,
      String paint,
      double[] mouthAt,
      double[] pos,
      double opacity,
      double angle,
      double halfX,
      double top,
      double halfZ,
      int wear,
      int beat
   ) {
      double c = Math.abs(Math.cos(angle));
      double sn = Math.abs(Math.sin(angle));
      LotusLeafMotion.Rect footprint = rect(pos[0], pos[2], (halfX * c + halfZ * sn) * 0.0625, (halfX * sn + halfZ * c) * 0.0625);
      double clearance = roofRoom(boxes, footprint, mouthAt[1]) - (pos[1] - mouthAt[1] + top * 0.0625);
      addMark(out, move, kind, paint, pos, opacity * clamp(clearance / 0.1875), angle, false, wear, beat);
   }

   public static LotusLeafMotion.HumanoidCoughSample humanoidCough(double ageTicks) {
      double seconds = ageTicks / 20.0;
      double end = 1.24;
      if (!(seconds <= 0.0) && !(seconds >= end)) {
         double a = clamp(seconds / 0.22);
         double b = clamp((end - seconds) / 0.36);
         double weight = 0.82 * (a * a * (3.0 - 2.0 * a)) * (b * b * (3.0 - 2.0 * b));
         return new LotusLeafMotion.HumanoidCoughSample(weight, 0.55 + seconds);
      } else {
         return LotusLeafMotion.HumanoidCoughSample.NONE;
      }
   }

   public static double creatureJawOpening(String species, double coughAge, DoubleUnaryOperator jawRotXAtSeconds) {
      if (!Double.isFinite(coughAge)) {
         return 0.0;
      } else {
         double peak;
         double gain;
         if (!"saussy_boar".equals(species) && !"boar".equals(species)) {
            if (!"wild_wolf".equals(species) && !"wolf".equals(species)) {
               return 0.0;
            }

            peak = 1.0;
            gain = 1.0;
         } else {
            peak = 0.48;
            gain = 12.5;
         }

         double phase = coughAge - (coughAge < 11.0 ? 8.0 : 14.0);
         if (Math.abs(phase) >= 3.0) {
            return 0.0;
         } else {
            double degrees = jawRotXAtSeconds.applyAsDouble(peak + phase / 20.0);
            double u = Math.min(1.0, 3.0 - Math.abs(phase));
            return Math.min(0.0, degrees) * gain * u * u * (3.0 - 2.0 * u);
         }
      }
   }

   public record ActorAnchor(
      double[] pos,
      double yaw,
      double[] heading,
      boolean alive,
      int exposureStacks,
      int exposureCleanDelay,
      @Nullable LotusSkillRules.SmokeStride smokeStride,
      @Nullable LotusLeafMotion.SocketFrame mouth,
      @Nullable LotusLeafMotion.SocketFrame coat,
      @Nullable LotusLeafMotion.SocketFrame shoulder
   ) {
   }

   public record Cue(
      String move,
      String kind,
      String eventType,
      String ownerKey,
      String recipientKey,
      double from,
      double until,
      double eventTick,
      double[] pos,
      @Nullable double[] heading,
      @Nullable double[] ownerPos,
      @Nullable double[] toward,
      double distance,
      double lift,
      double peelYaw,
      double since,
      double absorbed,
      double radius
   ) {
   }

   public record HumanoidCoughSample(double weight, double takeSeconds) {
      public static final LotusLeafMotion.HumanoidCoughSample NONE = new LotusLeafMotion.HumanoidCoughSample(0.0, 0.0);
   }

   public record Look(int frame, double dissolve) {
   }

   public record Piece(
      String move,
      String kind,
      String paint,
      int slot,
      double[] pos,
      double alpha,
      double angle,
      double pitch,
      boolean ground,
      int wear,
      int frame,
      int ceiling
   ) {
      public LotusLeafMotion.Look look() {
         int resolvedFrame = this.frame >= 0 ? this.frame : this.wear + ("tear".equals(this.paint) ? 4 * (17 - this.ceiling) : 0);
         return new LotusLeafMotion.Look(resolvedFrame, 1.0 - this.alpha);
      }

      public double[] direction() {
         double p = this.pitch - ("tear".equals(this.paint) ? Math.PI / 2 : 0.0);
         double depth = Math.cos(p);
         return new double[]{-depth * Math.sin(this.angle), Math.sin(p), -depth * Math.cos(this.angle)};
      }
   }

   private record Rect(double x0, double x1, double z0, double z1) {
   }

   public record Socket(String bone, double x, double y, double z) {
   }

   public record SocketFrame(String bone, double[] at, double[] right, double[] up, double[] forward) {
   }

   private record TearPose(double px, double pz, double height, double pitch, double lean, LotusLeafMotion.Rect footprint, double top) {
   }

   public record Terrain(List<LotusSkillRules.Box3> boxes, List<LotusSkillRules.Box3> gaps, List<LotusSkillRules.Box3> unloaded, boolean flatFloorAtZero) {
      public static final LotusLeafMotion.Terrain FLAT_LAB = new LotusLeafMotion.Terrain(List.of(), List.of(), List.of(), true);

      public Terrain(List<LotusSkillRules.Box3> boxes, List<LotusSkillRules.Box3> gaps, List<LotusSkillRules.Box3> unloaded, boolean flatFloorAtZero) {
         boxes = boxes == null ? List.of() : boxes;
         gaps = gaps == null ? List.of() : gaps;
         unloaded = unloaded == null ? List.of() : unloaded;
         this.boxes = boxes;
         this.gaps = gaps;
         this.unloaded = unloaded;
         this.flatFloorAtZero = flatFloorAtZero;
      }
   }

   private record WardPose(double[] pos, double angle) {
   }
}
