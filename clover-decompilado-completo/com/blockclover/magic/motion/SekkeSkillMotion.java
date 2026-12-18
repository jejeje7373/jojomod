package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverSampledPaths;
import com.blockclover.skill.SkillCueState;
import org.jspecify.annotations.Nullable;

public final class SekkeSkillMotion {
   public static final int MARK_FADE_TICKS = 8;
   public static final int SHELL_SHED_TICKS = 5;
   public static final int LEAP_TICKS = 5;
   public static final double GROUND = 0.02;
   public static final double SNOUT = 0.9625;
   public static final double MOUTH_Y = 0.096875;
   public static final double CHEST_DEPTH = 0.1875;
   public static final double HALF_SLEEVE_WIDTH = 0.13125;
   private static final double[] FILING_LEFT_ORIGIN = new double[]{-0.04, 0.02, 0.03};
   private static final double[] FILING_LEFT_KICK = new double[]{-0.085, 0.1, 0.06};
   private static final double[] FILING_CROWN_ORIGIN = new double[]{0.02, 0.055, -0.03};
   private static final double[] FILING_CROWN_KICK = new double[]{0.022, 0.13, -0.035};
   private static final double[] FILING_RIGHT_ORIGIN = new double[]{0.055, -0.015, 0.015};
   private static final double[] FILING_RIGHT_KICK = new double[]{0.1, 0.05, 0.095};
   public static final CloverMoveMotion MOTION = new CloverMoveMotion() {
      @Nullable
      @Override
      public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
         SkillCueState cue = ctx.kitInstance();
         double tick = ctx.start() + t;

         return switch (fn) {
            case "plantHeel" -> {
               double[] pos = SekkeSkillMotion.cuePos(cue);
               if (pos == null) {
                  yield null;
               } else {
                  CloverMoveCore.Frame leg = ctx.frame("right_leg", tick);
                  double soleX = leg.at()[0] - leg.up()[0] * 0.75;
                  double soleZ = leg.at()[2] - leg.up()[2] * 0.75;
                  double floorY = ctx.env().groundY(soleX, soleZ, pos[1]);
                  if (!Double.isFinite(floorY)) {
                     floorY = pos[1];
                  }

                  yield SekkeSkillMotion.plantHeel(pos, SekkeSkillMotion.toFrame(leg), floorY);
               }
            }
            case "cuffContact" -> SekkeSkillMotion.cuffContact(SekkeSkillMotion.toFrame(ctx.frame("hand", tick)));
            case "markHead" -> {
               double[] head = ctx.anchor("target_head", tick);
               CloverMoveCore.Frame caster = ctx.frame("feet", tick);
               double casterYaw = Math.atan2(-caster.forward()[0], -caster.forward()[2]);
               yield SekkeSkillMotion.markHead(head, caster.at(), casterYaw, ctx.params().num("side", 0.0));
            }
            case "refundTrail" -> {
               double[] from = SekkeSkillMotion.cueFrom(cue);
               double[] pos = SekkeSkillMotion.cuePos(cue);
               if (from != null && pos != null) {
                  double[] book = ctx.anchor("book", tick);
                  yield SekkeSkillMotion.refundTrail(t, ctx.params().num("travelTicks", 10.0), from, pos, book);
               } else {
                  yield null;
               }
            }
            case "impactHeading" -> SekkeSkillMotion.impactHeading(SekkeSkillMotion.cuePos(cue), SekkeSkillMotion.cueDir2(cue), SekkeSkillMotion.cueFrom(cue));
            case "impactFace" -> {
               double[] pos = SekkeSkillMotion.cuePos(cue);
               double[] h = SekkeSkillMotion.impactHeading(pos, SekkeSkillMotion.cueDir2(cue), SekkeSkillMotion.cueFrom(cue));
               yield SekkeSkillMotion.impactFace(pos, h, ctx.params().num("side", 0.0), ctx.params().num("lift", 0.0), ctx.params().num("back", 0.0));
            }
            case "snapSeam" -> {
               double[] pos = SekkeSkillMotion.cuePos(cue);
               double[] from = SekkeSkillMotion.cueFrom(cue);
               double[] h = SekkeSkillMotion.impactHeading(pos, SekkeSkillMotion.cueDir2(cue), from);
               yield SekkeSkillMotion.snapSeam(t, pos, from, h, ctx.params().num("flank", 0.0), ctx.params().num("lift", 0.0));
            }
            case "filingLeft", "filingCrown", "filingRight" -> {
               double[] pos = SekkeSkillMotion.cuePos(cue);
               double[] from = SekkeSkillMotion.cueFrom(cue);
               double[] h = SekkeSkillMotion.impactHeading(pos, SekkeSkillMotion.cueDir2(cue), from);
               boolean stop = cue != null && "hairline_stop".equals(cue.kind());
               double side = ctx.params().num("side", 0.0);
               double lift = ctx.params().num("lift", 0.0);
               double back = ctx.params().num("back", 0.0);
               double flank = ctx.params().num("flank", 0.0);
               switch (fn) {
                  case "filingLeft":
                     yield SekkeSkillMotion.filingLeft(t, stop, pos, from, h, side, lift, back, flank);
                  case "filingCrown":
                     yield SekkeSkillMotion.filingCrown(t, stop, pos, from, h, side, lift, back, flank);
                  default:
                     yield SekkeSkillMotion.filingRight(t, stop, pos, from, h, side, lift, back, flank);
               }
            }
            case "wardFlecks" -> {
               boolean shedding = cue != null && "shedding_brass".equals(cue.kind());
               SekkeSkillMotion.Frame wrist = SekkeSkillMotion.toFrame(ctx.frame("offhand", tick));
               SekkeSkillMotion.Frame elbow = SekkeSkillMotion.toFrame(ctx.frame("off_upper_arm", tick));
               SekkeSkillMotion.Frame eye = SekkeSkillMotion.toFrame(ctx.frame("eye", tick));
               SekkeSkillMotion.Frame chest = SekkeSkillMotion.toFrame(ctx.frame("chest", tick));
               boolean wornSleeve = ctx.env().firstPerson() && elbow.at()[1] >= eye.at()[1] - 0.85;
               if (ctx.env().firstPerson() && !wornSleeve) {
                  double[] at = new double[]{
                     wrist.at()[0] - wrist.forward()[0] * 0.34 - wrist.up()[0] * 0.14 - wrist.right()[0] * 0.08,
                     wrist.at()[1] - wrist.forward()[1] * 0.34 - wrist.up()[1] * 0.14 - wrist.right()[1] * 0.08,
                     wrist.at()[2] - wrist.forward()[2] * 0.34 - wrist.up()[2] * 0.14 - wrist.right()[2] * 0.08
                  };
                  elbow = new SekkeSkillMotion.Frame(at, wrist.right(), wrist.up(), wrist.forward());
               }

               yield SekkeSkillMotion.wardFlecks(t, shedding, wrist, elbow, eye, chest, wornSleeve);
            }
            case "shedChest" -> ctx.frame("chest", ctx.start()).at();
            case "shedFacing" -> {
               double[] dir = SekkeSkillMotion.cueDir2(cue);
               yield dir != null ? new double[]{dir[0], 0.0, dir[1]} : ctx.frame("chest", ctx.start()).forward();
            }
            case "guardNormal" -> SekkeSkillMotion.guardNormal(SekkeSkillMotion.cuePos(cue), SekkeSkillMotion.cueFrom(cue));
            case "guardContact" -> {
               double[] normal = SekkeSkillMotion.guardNormal(SekkeSkillMotion.cuePos(cue), SekkeSkillMotion.cueFrom(cue));
               yield SekkeSkillMotion.guardContact(ctx.anchor("target", tick), normal);
            }
            case "guardShavings" -> {
               double[] normal = SekkeSkillMotion.guardNormal(SekkeSkillMotion.cuePos(cue), SekkeSkillMotion.cueFrom(cue));
               double[] contact = SekkeSkillMotion.guardContact(ctx.anchor("target", tick), normal);
               yield SekkeSkillMotion.guardShavings(t, contact, normal);
            }
            case "boreFoot" -> {
               if (cue == null) {
                  yield null;
               } else {
                  double[] pos = SekkeSkillMotion.cuePos(cue);
                  double[] dir = SekkeSkillMotion.cueDir2(cue);
                  double baseRange = cue.number("baseRange", 10.0);
                  double range = cue.number("range", baseRange);
                  double[] pt = SekkeSkillMotion.boreFoot(pos, dir, baseRange, range, range > baseRange);
                  if (pt != null) {
                     double floorY = ctx.env().groundY(pt[0], pt[2], pos[1]);
                     if (Double.isFinite(floorY)) {
                        pt[1] = floorY + 0.028;
                     }
                  }

                  yield pt;
               }
            }
            case "boreHeading" -> SekkeSkillMotion.boreHeading(SekkeSkillMotion.cueDir2(cue));
            case "takeoffPrint" -> {
               if (cue == null) {
                  yield null;
               } else {
                  double[] pos = SekkeSkillMotion.cuePos(cue);
                  double floorY = ctx.env().groundY(pos[0], pos[2], pos[1]);
                  if (Double.isFinite(floorY)) {
                     pos[1] = floorY;
                  }

                  yield SekkeSkillMotion.takeoffPrint(pos, true);
               }
            }
            default -> CloverSampledPaths.MOTION.path(fn, t, ctx);
         };
      }

      @Override
      public CloverMoveMotion.Span span(String fn, double t, CloverMoveMotion.Context ctx) {
         if ("boreSpan".equals(fn)) {
            SkillCueState cue = ctx.kitInstance();
            double[] dir = SekkeSkillMotion.cueDir2(cue);
            double baseRange = cue != null ? cue.number("baseRange", 10.0) : 10.0;
            double range = cue != null ? cue.number("range", baseRange) : baseRange;
            double[][] pair = SekkeSkillMotion.boreSpan(dir, baseRange, range);
            return new CloverMoveMotion.Span(pair[0], pair[1], Double.NaN);
         } else {
            return CloverMoveMotion.super.span(fn, t, ctx);
         }
      }

      @Override
      public double scale(String fn, double t, CloverMoveMotion.Context ctx) {
         if (!"cloudScale".equals(fn)) {
            return CloverMoveMotion.super.scale(fn, t, ctx);
         } else {
            SkillCueState cue = ctx.kitInstance();
            boolean blocked = cue != null && "true".equalsIgnoreCase(cue.text("blocked", "false"));
            return SekkeSkillMotion.cloudScale(blocked, ctx.params().num("guardScale", 0.35));
         }
      }
   };

   private SekkeSkillMotion() {
   }

   private static double[] mix(double[] a, double[] b, double u) {
      return new double[]{a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * u, a[2] + (b[2] - a[2]) * u};
   }

   private static double dot3(double[] a, double[] b) {
      return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
   }

   @Nullable
   public static double[] plantHeel(@Nullable double[] instancePos, SekkeSkillMotion.Frame rightLeg, double groundY) {
      if (instancePos == null) {
         return null;
      } else {
         double soleX = rightLeg.at()[0] - rightLeg.up()[0] * 0.75;
         double soleZ = rightLeg.at()[2] - rightLeg.up()[2] * 0.75;
         return new double[]{soleX, groundY + 0.012, soleZ};
      }
   }

   public static double[] cuffContact(SekkeSkillMotion.Frame hand) {
      double[] out = new double[3];

      for (int i = 0; i < 3; i++) {
         out[i] = hand.at()[i] + hand.up()[i] * 0.22 + hand.forward()[i] * 0.145 + hand.right()[i] * 0.04;
      }

      return out;
   }

   @Nullable
   public static double[] markHead(@Nullable double[] targetHead, @Nullable double[] casterPos, double casterYawRad, double side) {
      if (targetHead != null && casterPos != null) {
         double dx = targetHead[0] - casterPos[0];
         double dz = targetHead[2] - casterPos[2];
         double length = Math.hypot(dx, dz);
         double rightX = length > 1.0E-6 ? -dz / length : Math.cos(casterYawRad);
         double rightZ = length > 1.0E-6 ? dx / length : -Math.sin(casterYawRad);
         return new double[]{targetHead[0] + rightX * side, targetHead[1] + 0.4, targetHead[2] + rightZ * side};
      } else {
         return null;
      }
   }

   @Nullable
   public static double[] refundTrail(
      double localTick, double travelTicks, @Nullable double[] fromFeet, @Nullable double[] ownerFeet, @Nullable double[] bookPos
   ) {
      if (fromFeet != null && ownerFeet != null && bookPos != null) {
         double[] from = new double[]{fromFeet[0], fromFeet[1] + 1.08, fromFeet[2]};
         double u = Math.min(1.0, Math.max(0.0, localTick / travelTicks));
         double progress = u * u * (3.0 - 2.0 * u);
         double[] p = mix(from, bookPos, progress);
         double arc = Math.sin(Math.PI * Math.pow(u, 1.45));
         double dx = bookPos[0] - from[0];
         double dz = bookPos[2] - from[2];
         double length = Math.hypot(dx, dz);
         if (length == 0.0) {
            length = 1.0;
         }

         double flank = (bookPos[0] - ownerFeet[0]) * dz - (bookPos[2] - ownerFeet[2]) * dx < 0.0 ? -1.0 : 1.0;
         p[0] += arc * dz / length * 1.25 * flank;
         p[1] += arc * 1.04;
         p[2] -= arc * dx / length * 1.25 * flank;
         return p;
      } else {
         return null;
      }
   }

   @Nullable
   public static double[] impactHeading(@Nullable double[] pos, @Nullable double[] dir2, @Nullable double[] from) {
      if (pos == null) {
         return null;
      } else {
         double dx;
         double dz;
         if (dir2 != null) {
            dx = dir2[0];
            dz = dir2[1];
         } else if (from != null) {
            dx = pos[0] - from[0];
            dz = pos[2] - from[2];
         } else {
            dx = 0.0;
            dz = -1.0;
         }

         double length = Math.hypot(dx, dz);
         return length > 1.0E-6 ? new double[]{dx / length, 0.0, dz / length} : new double[]{0.0, 0.0, -1.0};
      }
   }

   public static double[] shotOffset(double[] point, double[] heading, double side, double lift, double back) {
      double dx = heading[0];
      double dz = heading[2];
      return new double[]{point[0] - dz * side - dx * back, point[1] + lift, point[2] + dx * side - dz * back};
   }

   @Nullable
   public static double[] impactFace(@Nullable double[] pos, @Nullable double[] heading, double side, double lift, double back) {
      return pos != null && heading != null ? shotOffset(pos, heading, side, 1.2 + lift, back) : null;
   }

   @Nullable
   public static double[] snapSeam(double localTick, @Nullable double[] pos, @Nullable double[] from, @Nullable double[] heading, double flank, double lift) {
      if (pos != null && from != null && heading != null) {
         double u = Math.max(0.0, Math.min(1.0, localTick / 5.0));
         double[] p = mix(pos, from, 0.3 + 0.2 * u);
         return shotOffset(p, heading, -flank, 1.44 + lift, 0.0);
      } else {
         return null;
      }
   }

   @Nullable
   private static double[] impactFiling(
      double localTick,
      boolean hairlineStop,
      @Nullable double[] pos,
      @Nullable double[] from,
      @Nullable double[] heading,
      double side,
      double lift,
      double back,
      double flank,
      double[] origin,
      double[] kick
   ) {
      double[] at = hairlineStop ? snapSeam(localTick, pos, from, heading, flank, lift) : impactFace(pos, heading, side, lift, back);
      return at != null && heading != null
         ? shotOffset(at, heading, origin[0] + localTick * kick[0], origin[1] + localTick * kick[1], origin[2] + localTick * kick[2])
         : null;
   }

   @Nullable
   public static double[] filingLeft(
      double localTick,
      boolean hairlineStop,
      @Nullable double[] pos,
      @Nullable double[] from,
      @Nullable double[] heading,
      double side,
      double lift,
      double back,
      double flank
   ) {
      return impactFiling(localTick, hairlineStop, pos, from, heading, side, lift, back, flank, FILING_LEFT_ORIGIN, FILING_LEFT_KICK);
   }

   @Nullable
   public static double[] filingCrown(
      double localTick,
      boolean hairlineStop,
      @Nullable double[] pos,
      @Nullable double[] from,
      @Nullable double[] heading,
      double side,
      double lift,
      double back,
      double flank
   ) {
      return impactFiling(localTick, hairlineStop, pos, from, heading, side, lift, back, flank, FILING_CROWN_ORIGIN, FILING_CROWN_KICK);
   }

   @Nullable
   public static double[] filingRight(
      double localTick,
      boolean hairlineStop,
      @Nullable double[] pos,
      @Nullable double[] from,
      @Nullable double[] heading,
      double side,
      double lift,
      double back,
      double flank
   ) {
      return impactFiling(localTick, hairlineStop, pos, from, heading, side, lift, back, flank, FILING_RIGHT_ORIGIN, FILING_RIGHT_KICK);
   }

   public static double[] wardFlecks(
      double localTick, boolean shedding, SekkeSkillMotion.Frame wrist, SekkeSkillMotion.Frame elbow, SekkeSkillMotion.Frame eye, SekkeSkillMotion.Frame chest
   ) {
      return wardFlecks(localTick, shedding, wrist, elbow, eye, chest, false);
   }

   private static double[] wardFlecks(
      double localTick,
      boolean shedding,
      SekkeSkillMotion.Frame wrist,
      SekkeSkillMotion.Frame elbow,
      SekkeSkillMotion.Frame eye,
      SekkeSkillMotion.Frame chest,
      boolean wornSleeve
   ) {
      double progress = Math.min(1.0, Math.max(0.0, localTick / 5.0));
      double upSleeve = shedding ? 0.02 + 0.05 * progress : 0.26 + 0.2 * progress;
      double[] seam = mix(wrist.at(), elbow.at(), upSleeve);
      if (!shedding) {
         double rightDot = dot3(wrist.right(), chest.right());
         double frontDot = dot3(wrist.forward(), chest.right());
         double[] axis = Math.abs(rightDot) >= Math.abs(frontDot) ? wrist.right() : wrist.forward();
         double inward = Math.abs(rightDot) >= Math.abs(frontDot) ? rightDot : frontDot;
         double radius = Math.signum(inward) * (0.13125 + (wornSleeve ? 0.03125 : 0.0));
         double[] across = axis == wrist.right() ? wrist.forward() : wrist.right();
         double lip = wornSleeve ? Math.signum(dot3(across, eye.forward())) * 0.75 / 16.0 : 0.0;
         return new double[]{
            seam[0] + radius * axis[0] + lip * across[0], seam[1] + radius * axis[1] + lip * across[1], seam[2] + radius * axis[2] + lip * across[2]
         };
      } else {
         SekkeSkillMotion.Frame part = localTick < 2.0 ? elbow : wrist;
         double[] center;
         if (localTick < 2.0) {
            double s = 0.37 - 0.02 * localTick;
            center = new double[]{elbow.at()[0] + s * elbow.up()[0], elbow.at()[1] + s * elbow.up()[1], elbow.at()[2] + s * elbow.up()[2]};
         } else {
            center = seam;
         }

         double[] nearest = center;
         double smallestAngle = Double.POSITIVE_INFINITY;
         double lifted = 0.1625;
         double[] signs = new double[]{-lifted, lifted};

         for (double right : signs) {
            for (double forward : signs) {
               double[] corner = new double[]{
                  center[0] + right * part.right()[0] + forward * part.forward()[0],
                  center[1] + right * part.right()[1] + forward * part.forward()[1],
                  center[2] + right * part.right()[2] + forward * part.forward()[2]
               };
               double[] ray = new double[]{corner[0] - eye.at()[0], corner[1] - eye.at()[1], corner[2] - eye.at()[2]};
               double depth = dot3(ray, eye.forward());
               if (!(depth <= 0.0)) {
                  double lateral = dot3(ray, eye.right());
                  double vertical = dot3(ray, eye.up());
                  double angle = Math.hypot(vertical, 0.45 * lateral) / depth;
                  if (angle < smallestAngle) {
                     nearest = corner;
                     smallestAngle = angle;
                  }
               }
            }
         }

         return nearest;
      }
   }

   @Nullable
   public static double[] boreFoot(@Nullable double[] origin, @Nullable double[] dir2, double baseRange, double range, boolean trueBore) {
      return trueBore && origin != null && dir2 != null && !(range <= baseRange)
         ? new double[]{origin[0] + dir2[0] * baseRange, origin[1] + 0.028, origin[2] + dir2[1] * baseRange}
         : null;
   }

   public static double[][] boreSpan(@Nullable double[] dir2, double baseRange, double range) {
      double length = dir2 != null ? Math.max(0.0, range - baseRange) : 0.0;
      double dx = dir2 != null ? dir2[0] : 0.0;
      double dz = dir2 != null ? dir2[1] : 0.0;
      return new double[][]{{0.0, 0.0, 0.0}, {length * dx, 0.0, length * dz}};
   }

   @Nullable
   public static double[] takeoffPrint(@Nullable double[] takeoffPos, boolean splitTongue) {
      return splitTongue && takeoffPos != null ? new double[]{takeoffPos[0], takeoffPos[1] + 0.028, takeoffPos[2]} : null;
   }

   public static double recoilStepFraction(double fraction, int step, int steps) {
      if (step == 0) {
         return fraction * fraction * (2.0 - fraction);
      } else {
         return step == steps - 1 ? fraction + fraction * fraction * (1.0 - fraction) : fraction;
      }
   }

   public static double recoilBlendWeight(double tick, boolean cancelled, double cancelTick, double totalDistance, double bakedDistance) {
      if (!(bakedDistance > 0.0)) {
         throw new IllegalArgumentException("Recoil take must contain a positive backward stride");
      } else {
         double settle = cancelled ? Math.max(0.0, Math.min(1.0, (tick - cancelTick) / 6.0)) : 0.0;
         return (1.0 - settle * settle * (3.0 - 2.0 * settle)) * totalDistance / bakedDistance;
      }
   }

   public static double[] recoilVisualPos(double[] pos, double dx, double dz, double moved, double nextMoved, double stepFraction) {
      double interpMoved = moved + (nextMoved - moved) * stepFraction;
      double extra = interpMoved - moved;
      return new double[]{pos[0] + dx * extra, pos[1], pos[2] + dz * extra};
   }

   public static double recoilYaw(double dx, double dz) {
      return Math.atan2(dx, dz);
   }

   @Nullable
   public static double[] boreWake(
      double tick,
      double travelBeat,
      double impactBeat,
      double[] fromPalm,
      double targetY,
      @Nullable double[] laneOrigin,
      @Nullable double[] laneDir2,
      double baseRange,
      double range,
      boolean trueBore
   ) {
      if (trueBore && laneOrigin != null && laneDir2 != null && !(range <= baseRange)) {
         double u = Math.min(1.0, Math.max(0.0, (tick - travelBeat) / (impactBeat - travelBeat)));
         double tipX = laneOrigin[0] + range * laneDir2[0];
         double tipZ = laneOrigin[2] + range * laneDir2[1];
         double x = fromPalm[0] + (tipX - fromPalm[0]) * u;
         double y = fromPalm[1] + (targetY - fromPalm[1]) * u + Math.min(0.45, Math.max(0.0, tick - impactBeat) * 0.075);
         double z = fromPalm[2] + (tipZ - fromPalm[2]) * u;
         return new double[]{x, y, z};
      } else {
         return null;
      }
   }

   @Nullable
   public static double[] boreHeading(@Nullable double[] laneDir2) {
      return laneDir2 != null ? new double[]{laneDir2[0], 0.0, laneDir2[1]} : null;
   }

   public static double[] cloudOrigin(double[] targetFeet, boolean blocked, @Nullable double[] landingPos, @Nullable double[] leapDir2, double guardSetback) {
      return blocked && landingPos != null && leapDir2 != null
         ? new double[]{landingPos[0] - leapDir2[0] * guardSetback, targetFeet[1], landingPos[2] - leapDir2[1] * guardSetback}
         : (double[])targetFeet.clone();
   }

   public static double cloudScale(boolean blocked, double guardScale) {
      return blocked ? guardScale : 1.0;
   }

   @Nullable
   public static double[] guardNormal(@Nullable double[] targetPos, @Nullable double[] takeoffPos) {
      if (targetPos != null && takeoffPos != null) {
         double dx = takeoffPos[0] - targetPos[0];
         double dz = takeoffPos[2] - targetPos[2];
         double len = Math.hypot(dx, dz);
         if (len == 0.0) {
            len = 1.0;
         }

         return new double[]{dx / len, 0.0, dz / len};
      } else {
         return null;
      }
   }

   @Nullable
   public static double[] guardContact(@Nullable double[] targetChest, @Nullable double[] normal) {
      return targetChest != null && normal != null ? new double[]{targetChest[0] + 0.27 * normal[0], targetChest[1], targetChest[2] + 0.27 * normal[2]} : null;
   }

   @Nullable
   public static double[] guardShavings(double localTick, @Nullable double[] contact, @Nullable double[] normal) {
      if (contact != null && normal != null) {
         double outward = 0.04 + 0.4 * (1.0 - Math.exp(-Math.max(0.0, localTick) / 3.0));
         return new double[]{contact[0] + outward * normal[0], contact[1] + 0.18, contact[2] + outward * normal[2]};
      } else {
         return null;
      }
   }

   @Nullable
   public static SekkeSkillMotion.Pose bitePose(
      double tick, double impactBeat, @Nullable double[] takeoffPos, @Nullable double[] leapDir2, @Nullable double[] targetPos, double chestHeight
   ) {
      double u = (tick - (impactBeat - 5.0)) / 5.0;
      if (takeoffPos != null && leapDir2 != null && targetPos != null && !(u <= 0.0) && !(u > 1.0)) {
         double gx = takeoffPos[0];
         double gz = takeoffPos[2];
         double dx = targetPos[0] - gx;
         double dz = targetPos[2] - gz;
         double distance = Math.hypot(dx, dz);
         double fx = distance > 1.0E-6 ? dx / distance : leapDir2[0];
         double fz = distance > 1.0E-6 ? dz / distance : leapDir2[1];
         double s = Math.sin(Math.PI * u);
         double pitch = 0.24434609527920614 * s * s;
         double cp = Math.cos(pitch);
         double sp = Math.sin(pitch);
         double jawTravel = (distance - 0.1875 - 0.9625) * u;
         double bellyTravel = 0.9625 + jawTravel - (0.9625 * cp - 0.096875 * sp);
         double jawStart = takeoffPos[1] + 0.02 + 0.096875;
         double jawY = jawStart + (targetPos[1] + chestHeight - jawStart) * u * (2.0 - u);
         return new SekkeSkillMotion.Pose(
            new double[]{gx + fx * bellyTravel, jawY - 0.9625 * sp - 0.096875 * cp, gz + fz * bellyTravel}, new double[]{fx * cp, sp, fz * cp}
         );
      } else {
         return null;
      }
   }

   public static double familiarSkinFront(double progress) {
      double tail = 30.5;
      double jaw = -16.0;
      double p = Math.max(0.0, Math.min(1.0, progress));
      return tail + (jaw - tail) * p;
   }

   @Nullable
   public static double[] familiarSkinMotes(double tick, double impactBeat, @Nullable double[] shellRoot, @Nullable double[] shellFacing, double floorY) {
      if (shellRoot != null && shellFacing != null) {
         double length = Math.hypot(Math.hypot(shellFacing[0], shellFacing[1]), shellFacing[2]);
         if (length == 0.0) {
            length = 1.0;
         }

         double along = -familiarSkinFront((tick - impactBeat) / 5.0) / 16.0;
         return new double[]{
            shellRoot[0] + shellFacing[0] * along / length,
            Math.max(floorY + 0.1, shellRoot[1] + shellFacing[1] * along / length + 0.08),
            shellRoot[2] + shellFacing[2] * along / length
         };
      } else {
         return null;
      }
   }

   private static SekkeSkillMotion.Frame toFrame(CloverMoveCore.Frame f) {
      return new SekkeSkillMotion.Frame(f.at(), f.right(), f.up(), f.forward());
   }

   @Nullable
   private static double[] cuePos(@Nullable SkillCueState cue) {
      return cue == null ? null : new double[]{cue.pos().x, cue.pos().y, cue.pos().z};
   }

   @Nullable
   private static double[] cueFrom(@Nullable SkillCueState cue) {
      return cue != null && cue.data().containsKey("fromX") ? new double[]{cue.number("fromX", 0.0), cue.number("fromY", 0.0), cue.number("fromZ", 0.0)} : null;
   }

   @Nullable
   private static double[] cueDir2(@Nullable SkillCueState cue) {
      if (cue == null) {
         return null;
      } else if (cue.data().containsKey("dirX") && cue.data().containsKey("dirZ")) {
         return new double[]{cue.number("dirX", 0.0), cue.number("dirZ", -1.0)};
      } else {
         double rad = Math.toRadians(cue.yaw());
         return new double[]{-Math.sin(rad), Math.cos(rad)};
      }
   }

   public record Frame(double[] at, double[] right, double[] up, double[] forward) {
   }

   public record Pose(double[] pos, double[] forward) {
   }
}
