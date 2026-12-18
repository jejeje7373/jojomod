package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.skill.SkillCueState;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class LuckSkillMotion {
   private LuckSkillMotion() {
   }

   public static double[] mix(double[] a, double[] b, double t) {
      return new double[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
   }

   public static double[] delta(double[] a, double[] b) {
      return new double[]{b[0] - a[0], b[1] - a[1], b[2] - a[2]};
   }

   public static double length(double[] a, double[] b) {
      double dx = b[0] - a[0];
      double dy = b[1] - a[1];
      double dz = b[2] - a[2];
      return Math.sqrt(dx * dx + dy * dy + dz * dz);
   }

   public static double clamp01(double t) {
      return Math.clamp(t, 0.0, 1.0);
   }

   public static List<LuckSkillMotion.Segment> sparkLegs(
      double age,
      String part,
      String kind,
      @Nullable double[] fromPos,
      @Nullable double[] traveledHeel,
      @Nullable double[] primaryPos,
      @Nullable double[] limbAt,
      @Nullable double[] targetSpot,
      double radius,
      double startTick,
      double atTick
   ) {
      if ("dodge".equals(part)) {
         return fromPos != null && traveledHeel != null ? List.of(new LuckSkillMotion.Segment(fromPos, traveledHeel)) : List.of();
      } else if (primaryPos != null && targetSpot != null) {
         double[] joint = new double[]{primaryPos[0], primaryPos[1] + 0.62, primaryPos[2]};
         if ("contact".equals(part)) {
            return age < 4.0 && limbAt != null ? List.of(new LuckSkillMotion.Segment(limbAt, joint)) : List.of();
         } else {
            boolean leader = kind.startsWith("leader");
            double progress = leader ? clamp01(age / Math.max(1.0, atTick - startTick)) : 1.0;
            if (!kind.endsWith("_forked")) {
               return List.of(new LuckSkillMotion.Segment(joint, mix(joint, targetSpot, progress)));
            } else {
               double dx = targetSpot[0] - joint[0];
               double dz = targetSpot[2] - joint[2];
               double flat = Math.hypot(dx, dz);
               double nx = flat > 1.0E-5 ? -dz / flat : 1.0;
               double nz = flat > 1.0E-5 ? dx / flat : 0.0;
               double[] mid = mix(joint, targetSpot, 0.5);
               double bow = Math.min(radius, length(joint, targetSpot) * 0.36);
               List<LuckSkillMotion.Segment> legs = new ArrayList<>(4);

               for (int side : new int[]{-1, 1}) {
                  double spread = bow * (side > 0 ? 2.75 : 2.1);
                  double[] elbow = new double[]{
                     mid[0] + side * nx * spread, Math.max(targetSpot[1] + 0.04, mid[1] + (side > 0 ? 5.9 : -0.52) * bow), mid[2] + side * nz * spread
                  };
                  if (progress <= 0.5) {
                     legs.add(new LuckSkillMotion.Segment(joint, mix(joint, elbow, progress * 2.0)));
                  } else {
                     legs.add(new LuckSkillMotion.Segment(joint, elbow));
                     legs.add(new LuckSkillMotion.Segment(elbow, mix(elbow, targetSpot, (progress - 0.5) * 2.0)));
                  }
               }

               return legs;
            }
         }
      } else {
         return List.of();
      }
   }

   @Nullable
   public static LuckSkillMotion.Piece sparkPiece(
      String part, String kind, double unit, int pool, int k, List<LuckSkillMotion.Segment> rawLegs, boolean nearEye, @Nullable double[] eyePos
   ) {
      final class Leg {
         final double[] a;
         final double[] b;
         final double len;
         int count;

         Leg(double[] a, double[] b, double len) {
            this.a = a;
            this.b = b;
            this.len = len;
         }
      }

      List<Leg> legs = new ArrayList<>(rawLegs.size());
      int total = 0;

      for (LuckSkillMotion.Segment seg : rawLegs) {
         double len = length(seg.a(), seg.b());
         if (!(len <= 1.0E-4)) {
            Leg l = new Leg(seg.a(), seg.b(), len);
            l.count = (int)Math.ceil(len / unit);
            total += l.count;
            legs.add(l);
         }
      }

      if (legs.isEmpty()) {
         return null;
      } else {
         if (total > pool) {
            for (Leg l : legs) {
               l.count = 1;
            }

            for (int n = legs.size(); n < pool; n++) {
               Leg longest = legs.getFirst();

               for (int i = 1; i < legs.size(); i++) {
                  Leg cand = legs.get(i);
                  if (cand.len / cand.count > longest.len / longest.count) {
                     longest = cand;
                  }
               }

               longest.count++;
            }
         }

         int index = k;
         boolean forked = kind.endsWith("_forked");

         for (Leg leg : legs) {
            if (index < leg.count) {
               double piece = forked ? leg.len / leg.count : (leg.count == 1 ? leg.len : Math.max(unit, leg.len / leg.count));
               double offset = leg.count == 1 ? 0.0 : index * (leg.len - piece) / (leg.count - 1);
               double[] origin = mix(leg.a, leg.b, offset / leg.len);
               if ("hop".equals(part) && forked && nearEye && eyePos != null) {
                  double[] center = mix(leg.a, leg.b, (offset + piece * 0.5) / leg.len);
                  if (length(center, eyePos) < 1.65 + piece * 0.5) {
                     return null;
                  }
               }

               return new LuckSkillMotion.Piece(origin, delta(leg.a, leg.b), piece / unit);
            }

            index -= leg.count;
         }

         return null;
      }
   }

   public static int skillLeaderLookFrame(double age, String kind, boolean nearEye) {
      boolean near = "leader_forked".equals(kind) && nearEye;
      int f = Math.floorMod((int)Math.floor(age), near ? 4 : 8);
      return near ? 8 + f : f;
   }

   public static int skillStrikeLookFrame(double age, String kind, boolean nearEye) {
      if (!"strike_forked".equals(kind)) {
         return Math.floorMod((int)Math.floor(age), 10);
      } else {
         int t = Math.min(3, Math.max(0, (int)Math.floor(age)));
         return (nearEye ? 14 : 10) + t;
      }
   }

   public static LuckSkillMotion.CurvePoint returnedWrist(double age, double[] eye, double[] hand, double yawRad) {
      double[] forward = new double[]{-Math.sin(yawRad), 0.0, -Math.cos(yawRad)};
      double[] right = new double[]{Math.cos(yawRad), 0.0, -Math.sin(yawRad)};
      double[] d = delta(eye, hand);
      double dotFwd = d[0] * forward[0] + d[1] * forward[1] + d[2] * forward[2];
      double dotRight = d[0] * right[0] + d[1] * right[1] + d[2] * right[2];
      double t = clamp01(age / 9.0);
      double depth = Math.clamp(dotFwd - 0.1, 0.43, 0.67);
      double side = Math.clamp(dotRight, 0.08, 0.25) - 0.02 + 0.17 * Math.sin(t * Math.PI);
      double lift = Math.clamp(d[1], -0.22, -0.03) + 0.12 * Math.sin(t * Math.PI);
      double[] pos = new double[]{
         eye[0] + depth * forward[0] + side * right[0], eye[1] + depth * forward[1] + side * right[1] + lift, eye[2] + depth * forward[2] + side * right[2]
      };
      return new LuckSkillMotion.CurvePoint(pos, forward);
   }

   public static LuckSkillMotion.CurvePoint refundCurve(
      double age,
      String kind,
      double[] grantPos,
      double fromTick,
      double untilTick,
      double[] fighterPos,
      double fighterYawRad,
      double[] bookPos,
      boolean firstPerson
   ) {
      double[] from = new double[]{grantPos[0], grantPos[1] + ("blue_afterglow".equals(kind) ? 0.28 : 0.79), grantPos[2]};
      double[] right = new double[]{Math.cos(fighterYawRad), 0.0, -Math.sin(fighterYawRad)};
      double bookSide = (bookPos[0] - fighterPos[0]) * right[0] + (bookPos[2] - fighterPos[2]) * right[2];
      double side = bookSide >= 0.0 ? 1.0 : -1.0;
      double[] bend = mix(from, bookPos, 0.56);
      double width = firstPerson ? 0.76 : 2.25;
      bend[0] += right[0] * side * width;
      bend[1] = firstPerson ? Math.max(from[1], bookPos[1]) + 0.66 : Math.max(Math.max(from[1], bookPos[1]), fighterPos[1] + 1.8) + 1.56;
      bend[2] += right[2] * side * width;
      double t = clamp01(age / Math.max(1.0, untilTick - fromTick - 1.0));
      double[] a = mix(from, bend, t);
      double[] b = mix(bend, bookPos, t);
      return new LuckSkillMotion.CurvePoint(mix(a, b, t), delta(a, b));
   }

   public static LuckSkillMotion.Look manaReturnLook(double age, double fromTick, double untilTick) {
      double remaining = untilTick - fromTick - age;
      int frame = remaining <= 3.0 ? 9 - Math.max(1, (int)Math.ceil(remaining)) : Math.floorMod((int)Math.floor(age), 6);
      double dissolve = 1.0 - clamp01(Math.min((age + 1.0) / 2.0, remaining / 3.0));
      return new LuckSkillMotion.Look(frame, dissolve);
   }

   public static double[] skillPrimaryContact(double[] chestAt, double[] chestUp, double[] towardCaster) {
      return new double[]{
         chestAt[0] + 0.16 * towardCaster[0] + 0.12 * chestUp[0],
         chestAt[1] + 0.16 * towardCaster[1] + 0.12 * chestUp[1],
         chestAt[2] + 0.16 * towardCaster[2] + 0.12 * chestUp[2]
      };
   }

   public static double[] bootCurrentHeel(double[] legAt, double[] legUp) {
      return new double[]{legAt[0] - 0.71 * legUp[0], legAt[1] - 0.71 * legUp[1], legAt[2] - 0.71 * legUp[2]};
   }

   public static LuckSkillMotion.Look bootCurrentLook(double now, double fromTick, double untilTick, String kind, int stride, int intro, int release, int k) {
      double elapsed = now - fromTick;
      double remaining = untilTick - now;
      int tick = Math.max(0, (int)Math.floor(elapsed));
      int loopEnd = stride - release;
      int phase = remaining <= release ? stride - Math.max(1, (int)Math.ceil(remaining)) : (tick < intro ? tick : intro + (tick - intro) % (loopEnd - intro));
      int variant = "clear_air".equals(kind) ? 2 : 0;
      return new LuckSkillMotion.Look((variant + k) * stride + phase, 1.0 - clamp01(remaining / 3.0));
   }

   public static int skillCounterLookFrame(double age, boolean nearEye) {
      return (nearEye ? 0 : 6) + Math.min(5, Math.max(0, (int)Math.floor(age)));
   }

   public static int skillArmedCuffLookFrame(double age, double fromTick, double untilTick) {
      int remaining = (int)Math.ceil(untilTick - fromTick - age);
      return remaining > 5 ? Math.floorMod((int)Math.floor(age), 10) : 15 - Math.max(1, remaining);
   }

   public static double skillSlowReleaseDissolve(double age, double fromTick, double untilTick) {
      double remaining = untilTick - fromTick - age;
      return 1.0 - clamp01((remaining - 0.75) / 6.0);
   }

   public static LuckSkillMotion.Look skillSlowThreadsLook(double age, double fromTick, double untilTick) {
      int remaining = (int)Math.ceil(untilTick - fromTick - age);
      int frame = remaining > 6 ? Math.floorMod((int)Math.floor(age), 10) : 16 - Math.max(1, remaining);
      return new LuckSkillMotion.Look(frame, skillSlowReleaseDissolve(age, fromTick, untilTick));
   }

   public static double skillImpactScale(double dealtHp, double baseDamageHp) {
      return baseDamageHp > 0.0 ? Math.cbrt(dealtHp / baseDamageHp) : 0.0;
   }

   @Nullable
   private static LuckSkillMotion.Piece pieceForContext(double age, CloverMoveMotion.Context ctx) {
      SkillCueState row = ctx.kitInstance();
      if (row == null) {
         return null;
      } else {
         String part = ctx.params().str("part", "hop");
         double unit = ctx.params().num("unit", 0.5);
         int pool = (int)Math.round(ctx.params().num("pool", 16.0));
         int k = (int)Math.round(ctx.params().num("k", 0.0));
         double tick = ctx.start() + age;
         String kind = row.kind();
         double[] fromPos = null;
         double[] traveledHeel = null;
         double[] primaryPos = null;
         double[] limbAt = null;
         double[] targetSpot = new double[]{row.pos().x, row.pos().y, row.pos().z};
         double radius = row.number("radius", 0.45);
         double startTick = row.number("start", row.from());
         double atTick = row.number("at", row.from() + Math.max(1, row.ticks()));
         if ("dodge".equals(part)) {
            fromPos = new double[]{row.number("fromX", targetSpot[0]), row.number("fromY", targetSpot[1]), row.number("fromZ", targetSpot[2])};
            double[] predictedTo = new double[]{row.number("toX", targetSpot[0]), row.number("toY", targetSpot[1]), row.number("toZ", targetSpot[2])};
            if (row.from() + age < atTick + 1.0) {
               traveledHeel = ctx.frame("target_feet", tick).at();
            } else {
               traveledHeel = predictedTo;
            }
         } else {
            int primaryId = (int)row.number("primary", -1.0);
            primaryPos = primaryId < 0 ? null : ctx.env().trackedFeet(primaryId);
            if (primaryPos == null) {
               primaryPos = new double[]{row.number("primaryX", targetSpot[0]), row.number("primaryY", targetSpot[1]), row.number("primaryZ", targetSpot[2])};
            }

            if ("contact".equals(part) && age < 4.0) {
               String eyePos = row.text("limb", "");

               String socket = switch (eyePos) {
                  case "RightArm" -> "hand";
                  case "LeftArm" -> "offhand";
                  case "RightLeg" -> "right_leg";
                  case "LeftLeg" -> "left_leg";
                  default -> null;
               };
               if (socket != null) {
                  limbAt = ctx.frame(socket, tick).at();
               }
            }
         }

         List<LuckSkillMotion.Segment> legs = sparkLegs(age, part, kind, fromPos, traveledHeel, primaryPos, limbAt, targetSpot, radius, startTick, atTick);
         boolean nearEye = ctx.isRecipientEyes() || ctx.env().firstPerson();
         double[] eyePos = null;
         if ("hop".equals(part) && kind.endsWith("_forked") && nearEye) {
            if (ctx.isRecipientEyes()) {
               CloverMoveCore.Frame eye = ctx.recipientFrame("eye", tick);
               if (eye != null) {
                  eyePos = eye.at();
               }
            } else if (ctx.env().firstPerson()) {
               eyePos = new double[]{
                  row.number("casterEyeX", primaryPos[0]), row.number("casterEyeY", primaryPos[1] + 1.62), row.number("casterEyeZ", primaryPos[2])
               };
            }
         }

         return sparkPiece(part, kind, unit, pool, k, legs, nearEye, eyePos);
      }
   }

   private static LuckSkillMotion.CurvePoint returnedWristForContext(double age, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + age;
      CloverMoveCore.Frame eye = ctx.recipientFrame("eye", tick);
      if (eye == null) {
         eye = ctx.frame("eye", tick);
      }

      CloverMoveCore.Frame hand = ctx.frame("right_hand", tick);
      double fx = eye.forward()[0];
      double fz = eye.forward()[2];
      if (Math.hypot(fx, fz) < 1.0E-4) {
         fx = eye.right()[2];
         fz = -eye.right()[0];
      }

      double yawRad = Math.atan2(-fx, -fz);
      return returnedWrist(age, eye.at(), hand.at(), yawRad);
   }

   @Nullable
   private static LuckSkillMotion.CurvePoint refundCurveForContext(double age, CloverMoveMotion.Context ctx) {
      SkillCueState row = ctx.kitInstance();
      if (row == null) {
         return null;
      } else {
         double tick = ctx.start() + age;
         double[] fighterPos = ctx.frame("target_feet", tick).at();
         CloverMoveCore.Frame body = ctx.frame("chest", tick);
         double yawRad = Math.atan2(-body.forward()[0], -body.forward()[2]);
         double[] bookPos = ctx.anchor("book", tick);
         double[] grantPos = new double[]{row.pos().x, row.pos().y, row.pos().z};
         double fromTick = row.from();
         double untilTick = row.number("until", row.until());
         return refundCurve(age, row.kind(), grantPos, fromTick, untilTick, fighterPos, yawRad, bookPos, ctx.env().firstPerson());
      }
   }

   public static boolean handlesPath(String fn) {
      return switch (fn) {
         case "skillPieceOrigin", "skillPieceDirection", "skillContactFacing", "skillReturnWrist", "skillReturnFacing", "manaReturnPoint", "manaReturnHeading", "skillPrimaryContact", "bootCurrentHeel" -> true;
         default -> false;
      };
   }

   @Nullable
   public static double[] skillPath(String fn, double age, CloverMoveMotion.Context ctx) {
      SkillCueState row = ctx.kitInstance();

      return switch (fn) {
         case "skillPieceOrigin" -> {
            LuckSkillMotion.Piece p = pieceForContext(age, ctx);
            yield p == null ? null : p.pos();
         }
         case "skillPieceDirection" -> {
            LuckSkillMotion.Piece p = pieceForContext(age, ctx);
            yield p == null ? new double[]{0.0, 0.0, -1.0} : p.direction();
         }
         case "skillContactFacing" -> row == null
            ? new double[]{0.0, 0.0, 1.0}
            : new double[]{row.number("towardX", 0.0), row.number("towardY", 0.0), row.number("towardZ", 1.0)};
         case "skillReturnWrist" -> returnedWristForContext(age, ctx).pos();
         case "skillReturnFacing" -> returnedWristForContext(age, ctx).heading();
         case "manaReturnPoint" -> {
            LuckSkillMotion.CurvePoint pt = refundCurveForContext(age, ctx);
            yield pt == null ? null : pt.pos();
         }
         case "manaReturnHeading" -> {
            LuckSkillMotion.CurvePoint pt = refundCurveForContext(age, ctx);
            yield pt == null ? new double[]{0.0, 0.0, -1.0} : pt.heading();
         }
         case "skillPrimaryContact" -> {
            if (row == null) {
               yield null;
            } else {
               CloverMoveCore.Frame chest = ctx.recipientFrame("chest", ctx.start() + age);
               double[] chestAt = chest != null ? chest.at() : new double[]{row.pos().x, row.pos().y + 1.2, row.pos().z};
               double[] chestUp = chest != null ? chest.up() : new double[]{0.0, 1.0, 0.0};
               double[] toward = new double[]{row.number("towardX", 0.0), row.number("towardY", 0.0), row.number("towardZ", 1.0)};
               yield skillPrimaryContact(chestAt, chestUp, toward);
            }
         }
         case "bootCurrentHeel" -> {
            int k = (int)Math.round(ctx.params().num("k", 0.0));
            double tick = ctx.start() + age;
            CloverMoveCore.Frame leg = ctx.frame(k == 0 ? "right_leg" : "left_leg", tick);
            double[] legAt = leg.at();
            double[] feet = ctx.frame("target_feet", tick).at();
            if (legAt[1] < feet[1] + 0.1) {
               double side = k == 0 ? 0.125 : -0.125;
               double[] r = leg.right();
               double[] u = leg.up();
               legAt = new double[]{feet[0] + r[0] * side + u[0] * 0.75, feet[1] + r[1] * side + u[1] * 0.75, feet[2] + r[2] * side + u[2] * 0.75};
            }

            yield bootCurrentHeel(legAt, leg.up());
         }
         default -> throw new IllegalArgumentException("LuckSkillMotion exports no path " + fn);
      };
   }

   public static double skillScale(String fn, double age, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "skillPieceScale" -> {
            LuckSkillMotion.Piece p = pieceForContext(age, ctx);
            yield p == null ? 0.0 : p.scale();
         }
         case "skillImpactScale" -> {
            SkillCueState row = ctx.kitInstance();
            yield row == null ? 0.0 : skillImpactScale(row.number("dealtHp", 0.0), row.number("baseDamageHp", 0.0));
         }
         default -> throw new IllegalArgumentException("LuckSkillMotion exports no scale " + fn);
      };
   }

   public static CloverMoveMotion.Look skillLook(String fn, double age, CloverMoveMotion.Context ctx) {
      SkillCueState row = ctx.kitInstance();
      String kind = row == null ? "" : row.kind();
      double fromTick = row == null ? 0.0 : row.from();
      double untilTick = row == null ? 1.0 : row.number("until", row.until());
      boolean nearEye = ctx.isRecipientEyes() || ctx.env().firstPerson();

      return switch (fn) {
         case "skillLeaderLook" -> new CloverMoveMotion.Look(skillLeaderLookFrame(age, kind, nearEye), null);
         case "skillStrikeLook" -> new CloverMoveMotion.Look(skillStrikeLookFrame(age, kind, nearEye), null);
         case "manaReturnLook" -> {
            LuckSkillMotion.Look l = manaReturnLook(age, fromTick, untilTick);
            yield new CloverMoveMotion.Look(l.frame(), l.dissolve());
         }
         case "bootCurrentLook" -> {
            int stride = (int)Math.round(ctx.params().num("stride", 16.0));
            int intro = (int)Math.round(ctx.params().num("intro", 3.0));
            int release = (int)Math.round(ctx.params().num("release", 3.0));
            int k = (int)Math.round(ctx.params().num("k", 0.0));
            LuckSkillMotion.Look l = bootCurrentLook(fromTick + age, fromTick, untilTick, kind, stride, intro, release, k);
            yield new CloverMoveMotion.Look(l.frame(), l.dissolve());
         }
         case "skillCounterLook" -> new CloverMoveMotion.Look(skillCounterLookFrame(age, nearEye), null);
         case "skillArmedCuffLook" -> new CloverMoveMotion.Look(skillArmedCuffLookFrame(age, fromTick, untilTick), null);
         case "skillSlowRelease" -> new CloverMoveMotion.Look(null, skillSlowReleaseDissolve(age, fromTick, untilTick));
         case "skillSlowThreads" -> {
            LuckSkillMotion.Look l = skillSlowThreadsLook(age, fromTick, untilTick);
            yield new CloverMoveMotion.Look(l.frame(), l.dissolve());
         }
         default -> throw new IllegalArgumentException("LuckSkillMotion exports no look " + fn);
      };
   }

   public record CurvePoint(double[] pos, double[] heading) {
   }

   public record Look(int frame, double dissolve) {
   }

   public record Piece(double[] pos, double[] direction, double scale) {
   }

   public record Segment(double[] a, double[] b) {
   }
}
