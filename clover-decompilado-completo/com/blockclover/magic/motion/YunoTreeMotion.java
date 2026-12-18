package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.YunoSkillRules;
import com.blockclover.skill.SkillCueState;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

public final class YunoTreeMotion {
   public static final double HALF_WIDTH = 0.75;
   public static final double HALF_HEIGHT = 1.0;
   public static final double RECIPIENT_EYE_STRIKE_SCALE = 0.24;
   public static final double RECIPIENT_EYE_ALLY_WASH_SCALE = 0.54;
   public static final double RECIPIENT_EYE_SHIN_HEIGHT = 0.2;
   public static final double CASTER_EYE_HEIGHT = 1.62;
   public static final String CASTER_ID = "caster";

   private YunoTreeMotion() {
   }

   private static double clamp01(double n) {
      return Math.max(0.0, Math.min(1.0, n));
   }

   private static double smooth(double u) {
      return u * u * (3.0 - 2.0 * u);
   }

   public static double markOpen(double phase, double remaining) {
      return (0.53 + 0.47 * smooth(clamp01(phase / 4.0))) * (0.72 + 0.28 * smooth(clamp01(remaining / 5.0)));
   }

   public static double markInkDissolve(double phase, double remaining) {
      return Math.max(0.45 * (1.0 - clamp01(phase / 3.0)), 1.0 - clamp01(remaining / 5.0));
   }

   public static double[] casterEye(double[] casterPos) {
      return new double[]{casterPos[0], casterPos[1] + 1.62, casterPos[2]};
   }

   public static double[] markDirection(double[] featherPoint, double[] viewerEye, double phase) {
      double angle = Math.atan2(featherPoint[0] - viewerEye[0], viewerEye[2] - featherPoint[2]) + 0.19 * Math.sin(0.2 * phase + 0.45);
      return new double[]{Math.sin(angle), 0.09 * Math.sin(0.18 * phase), -Math.cos(angle)};
   }

   public static double[] funnelRim(YunoSkillRules.Column column, double[] casterPos, double[] fighterPos, int side, double y) {
      double[] feet = column.feet();
      double dx = feet[0] - casterPos[0];
      double dz = feet[2] - casterPos[2];
      double length = Math.hypot(dx, dz);
      double rightX = length > 0.0 ? -dz / length : 1.0;
      double rightZ = length > 0.0 ? dx / length : 0.0;
      double h = clamp01((y - feet[1]) / column.fullHeight());
      double radiusAtMark = column.radius() + column.slope() * h + column.flare() * h * h + 0.75 + 0.22;
      double lateral = (fighterPos[0] - feet[0]) * rightX + (fighterPos[2] - feet[2]) * rightZ;
      double offset = side * Math.max(0.0, radiusAtMark - side * lateral);
      return new double[]{fighterPos[0] + rightX * offset, y, fighterPos[2] + rightZ * offset};
   }

   public static double liftAboveNeighbours(String viewerId, double[] viewerEye, List<YunoTreeMotion.Fighter> fighters, String recipientId, double[] point) {
      return liftAboveNeighbours(viewerId, viewerEye, fighters, recipientId, point, null);
   }

   private static double liftAboveNeighbours(
      String viewerId,
      double[] viewerEye,
      List<YunoTreeMotion.Fighter> fighters,
      String recipientId,
      double[] point,
      @Nullable List<YunoTreeMotion.Fighter> blockers
   ) {
      YunoTreeMotion.Fighter highest = null;
      double x = viewerEye[0];
      double eye = viewerEye[1];
      double z = viewerEye[2];
      double dx = point[0] - x;
      double dz = point[2] - z;
      double depth = Math.hypot(dx, dz);
      if (depth == 0.0) {
         return 0.0;
      } else {
         double forwardX = dx / depth;
         double forwardZ = dz / depth;
         double lift = 0.0;

         for (int i = 0; i < fighters.size(); i++) {
            YunoTreeMotion.Fighter other = fighters.get(i);
            if (!viewerId.equals(other.id) && !recipientId.equals(other.id)) {
               double rx = other.pos[0] - x;
               double rz = other.pos[2] - z;
               double bodyDepth = rx * forwardX + rz * forwardZ;
               if (!(bodyDepth <= 0.0)) {
                  double scale = depth / bodyDepth;
                  double lateral = Math.abs(rz * forwardX - rx * forwardZ) * scale;
                  double bottom = eye + (other.pos[1] - eye) * scale;
                  double top = bottom + (other.height > 0.0 ? other.height : 1.8) * scale;
                  double halfBody = (other.width > 0.0 ? other.width : 0.6) * 0.5 * scale;
                  double gapX = lateral - halfBody - 0.75;
                  double gapY = bottom - point[1] - 1.0;
                  double clearance = clamp01(1.0 - Math.max(Math.max(gapX, gapY), 0.0) / 0.5);
                  double weight = clearance * clearance * (3.0 - 2.0 * clearance);
                  double required = (top + 1.0 + 0.0625 - point[1]) * weight;
                  if (required > lift) {
                     lift = required;
                     highest = other;
                  }
               }
            }
         }

         if (blockers != null && highest != null && !blockers.contains(highest)) {
            blockers.add(highest);
         }

         return lift;
      }
   }

   public static double[] markFeather(
      double[] targetFeet,
      YunoTreeMotion.Fighter fighter,
      double[] casterPos,
      List<YunoTreeMotion.Fighter> fighters,
      @Nullable YunoSkillRules.Column column,
      double phase,
      double nowContinuousTick,
      @Nullable YunoSkillRules.Column contactColumn,
      @Nullable double[] contactCasterPos,
      @Nullable List<YunoTreeMotion.Fighter> contactFighters,
      @Nullable YunoTreeMotion.Fighter contactMarked,
      String viewerId,
      double[] viewerEye
   ) {
      double height = fighter.height > 0.0 ? fighter.height : 1.8;
      double level = column != null ? height * 0.86 : height + 0.5 + 1.0;
      double centreY = targetFeet[1] + level + 0.045 * Math.sin(phase * 0.32);
      if (column == null) {
         return new double[]{targetFeet[0], centreY, targetFeet[2]};
      } else {
         YunoSkillRules.Column cCol = contactColumn != null ? contactColumn : column;
         double[] cCaster = contactCasterPos != null ? contactCasterPos : casterPos;
         List<YunoTreeMotion.Fighter> cFighters = contactFighters != null ? contactFighters : fighters;
         YunoTreeMotion.Fighter cMarked = contactMarked != null ? contactMarked : fighter;
         double startY = cMarked.pos[1] + (cMarked.height > 0.0 ? cMarked.height : 1.8) * 0.86;
         double[] cEye = casterEye(cCaster);
         double left = liftAboveNeighbours("caster", cEye, cFighters, cMarked.id, funnelRim(cCol, cCaster, cMarked.pos, -1, startY));
         double right = liftAboveNeighbours("caster", cEye, cFighters, cMarked.id, funnelRim(cCol, cCaster, cMarked.pos, 1, startY));
         int side = left < right ? -1 : 1;
         return markFeatherWithSide(targetFeet, fighter, casterPos, column, phase, nowContinuousTick, side, fighters, viewerId, viewerEye, null);
      }
   }

   public static List<String> markBlockers(
      YunoTreeMotion.Fighter victim,
      double[] casterPos,
      YunoSkillRules.Column column,
      double phase,
      double tick,
      int side,
      List<YunoTreeMotion.Fighter> neighbours
   ) {
      List<YunoTreeMotion.Fighter> blocked = new ArrayList<>(2);
      markFeatherWithSide(victim.pos(), victim, casterPos, column, phase, tick, side, neighbours, "caster", casterEye(casterPos), blocked);
      return blocked.stream().map(body -> body.id() + "," + (float)body.width() + "," + (float)body.height()).toList();
   }

   private static double[] markFeatherWithSide(
      double[] targetFeet,
      YunoTreeMotion.Fighter fighter,
      double[] casterPos,
      @Nullable YunoSkillRules.Column column,
      double phase,
      double nowContinuousTick,
      int side,
      List<YunoTreeMotion.Fighter> fighters,
      String viewerId,
      double[] viewerEye,
      @Nullable List<YunoTreeMotion.Fighter> blockers
   ) {
      double height = fighter.height > 0.0 ? fighter.height : 1.8;
      double centreY = targetFeet[1] + (column == null ? height + 0.5 + 1.0 : height * 0.86) + 0.045 * Math.sin(phase * 0.32);
      if (column == null) {
         return new double[]{targetFeet[0], centreY, targetFeet[2]};
      } else {
         double[] point = funnelRim(column, casterPos, fighter.pos, side, centreY);
         double rimLift = liftAboveNeighbours(viewerId, viewerEye, fighters, fighter.id, point, blockers);
         if (rimLift != 0.0) {
            point = funnelRim(column, casterPos, fighter.pos, side, centreY + rimLift);
         }

         if (column.goneAt() > column.unravelsAt()) {
            double handoff = Math.ceil(column.unravelsAt() + (column.goneAt() - column.unravelsAt()) * 2.0 / 3.0);
            double follow = smooth(clamp01((nowContinuousTick - handoff) / (column.goneAt() - handoff)));
            double dx = targetFeet[0] - casterPos[0];
            double dz = targetFeet[2] - casterPos[2];
            double depth = Math.hypot(dx, dz);
            if (depth == 0.0) {
               depth = 1.0;
            }

            double space = (fighter.width > 0.0 ? fighter.width : 0.6) / 2.0 + 0.75 + 0.125;
            double[] shoulder = new double[]{
               targetFeet[0] - side * space * dz / depth, targetFeet[1] + height + 0.18, targetFeet[2] + side * space * dx / depth
            };

            for (int i = 0; i < 3; i++) {
               point[i] += (shoulder[i] - point[i]) * follow;
            }

            if (follow != 0.0) {
               point[1] += liftAboveNeighbours(viewerId, viewerEye, fighters, fighter.id, point, blockers);
            }
         }

         return point;
      }
   }

   public static double[] heelOrigin(double start, double age, double[] feet, double[] velocity, boolean released) {
      double f = released ? 0.0 : (start + age) % 1.0;
      return new double[]{feet[0] + f * velocity[0], feet[1] + f * velocity[1], feet[2] + f * velocity[2]};
   }

   public static double heelAllyScale(boolean isRecipientEyes) {
      return isRecipientEyes ? 0.54 : 1.0;
   }

   public static double heelSurfaceDissolve(double start, double age, int frameTick, @Nullable Integer release) {
      double tick = start + age;
      double fade = release == null ? 0.0 : (frameTick + tick % 1.0 - release.intValue() + 1.0) / 3.0;
      return Math.min(1.0, Math.max(0.0, Math.max(0.52 * (1.0 - age / 3.0), fade)));
   }

   public static double[] heelParticleBirth(double[] targetFeet, double[] velocity, int frameTick, double part, boolean casterActor, boolean leaf) {
      double vx = velocity[0];
      double vz = velocity[2];
      double speed = Math.hypot(vx, vz);
      double dx = vx / speed;
      double dz = vz / speed;
      double x = targetFeet[0] + part * vx;
      double y = targetFeet[1];
      double z = targetFeet[2] + part * vz;
      int stride = frameTick + (casterActor ? 0 : 3);
      double side = (Math.floorMod(stride, 4) < 2 ? -1.0 : 1.0) * (leaf ? 0.38 : 0.27);
      double back = leaf ? 0.46 + 0.15 * Math.floorMod(stride, 4) : 0.21 + 0.09 * Math.floorMod(stride, 5);
      return new double[]{x - dx * back + dz * side, y + (leaf ? 0.24 : 0.19), z - dz * back - dx * side};
   }

   public static double[] heelCurl(double t, int frameTick, int fromTick, double[] feet, double[] velocity, double yaw) {
      double part = Math.max(0.0, t - Math.floor(t + 1.0E-6));
      double u = (frameTick + part - fromTick) / 9.0;
      int right = Math.floorMod(Math.floorDiv(fromTick, 9), 2) != 0 ? 1 : -1;
      double forward = 0.32 + u * 2.15;
      double side = right * (0.21 + 0.38 * Math.sin(Math.PI * u));
      double carried = 9.0 * u * (1.0 - 0.55 * u);
      double sin = Math.sin(yaw);
      double cos = Math.cos(yaw);
      return new double[]{
         feet[0] + carried * velocity[0] + forward * sin + side * cos,
         feet[1] + 0.12 + 4.9 * u * (1.0 - u),
         feet[2] + carried * velocity[2] - forward * cos + side * sin
      };
   }

   public static double[] foldFlight(double tick, int launch, int impact, double[] from, double[] to) {
      double u = (tick - launch) / (impact - launch);
      return new double[]{from[0] + (to[0] - from[0]) * u, from[1] + (to[1] - from[1]) * u, from[2] + (to[2] - from[2]) * u};
   }

   public static double[] foldStrikeOrigin(double[] contact, boolean isRecipientEyes, double[] targetFeet, double[] dir) {
      return !isRecipientEyes ? (double[])contact.clone() : new double[]{contact[0] - dir[0], Math.min(contact[1], targetFeet[1] + 0.2), contact[2] - dir[2]};
   }

   public static double foldStrikeScale(boolean isRecipientEyes) {
      return isRecipientEyes ? 0.24 : 1.0;
   }

   public static double[] vortexPoint(double[] ground, double scale, double[] point) {
      return new double[]{ground[0] + point[0] * scale, ground[1] + point[1], ground[2] + point[2] * scale};
   }

   @Nullable
   public static YunoTreeMotion.GroundLine crescentTellLine(
      double[] from, double[] end, int packet, boolean extended, boolean tip, double floorY, double groundClearance
   ) {
      double dx = end[0] - from[0];
      double dz = end[2] - from[2];
      double length = Math.hypot(dx, dz);
      if (length < 1.0E-4) {
         return null;
      } else {
         double fullDist = YunoSkillRules.hypot3(dx, end[1] - from[1], dz);
         if (packet == 3 && fullDist > 14.000001 != extended) {
            return null;
         } else {
            double y = floorY + groundClearance + packet * 0.002 + (tip ? 0.001 : 0.0);
            return new YunoTreeMotion.GroundLine(new double[]{from[0], y, from[2]}, new double[]{dx, 0.0, dz}, length);
         }
      }
   }

   public static YunoTreeMotion.TellSpan crescentTellSpan(YunoTreeMotion.GroundLine line, double sheetLength, boolean tip) {
      double revealed = Math.min(1.0, line.length / sheetLength);
      if (!tip) {
         return new YunoTreeMotion.TellSpan(new double[]{0.0, 0.0, 0.0}, (double[])line.delta.clone(), revealed);
      } else {
         double start = Math.max(0.0, 1.0 - sheetLength / line.length);
         return new YunoTreeMotion.TellSpan(new double[]{line.delta[0] * start, 0.0, line.delta[2] * start}, (double[])line.delta.clone(), revealed);
      }
   }

   public static boolean boolParam(CloverMoveMotion.Context ctx, String key) {
      JsonObject json = ctx.params().json();
      return json.has(key) && json.get(key).isJsonPrimitive() && json.get(key).getAsBoolean();
   }

   private static List<YunoTreeMotion.Fighter> trackedMarkBlockers(SkillCueState cue, CloverMoveMotion.Context ctx) {
      if (!cue.data().containsKey("mark_body_0")) {
         return List.of();
      } else {
         List<YunoTreeMotion.Fighter> result = new ArrayList<>(2);

         for (int i = 0; i < 2; i++) {
            String packed = cue.data().get("mark_body_" + i);
            if (packed == null) {
               break;
            }

            String[] fields = packed.split(",", 3);
            if (fields.length == 3) {
               try {
                  double[] feet = ctx.env().trackedFeet(Integer.parseInt(fields[0]));
                  if (feet != null) {
                     result.add(new YunoTreeMotion.Fighter(fields[0], feet, Double.parseDouble(fields[1]), Double.parseDouble(fields[2])));
                  }
               } catch (NumberFormatException var7) {
               }
            }
         }

         return result;
      }
   }

   private static double[] cueFeather(double t, CloverMoveMotion.Context ctx, SkillCueState cue, double evalTick) {
      double[] targetFeet = ctx.anchor("target_feet", evalTick);
      double[] casterFeet = ctx.anchor("caster_feet", evalTick);
      double formed = cue.number("formed", cue.from());
      double phase = Math.max(0.0, cue.from() + t - formed);
      YunoSkillRules.Column col = null;
      if (cue.data().containsKey("col_r")) {
         double outRel = cue.number("col_out", formed) - formed;
         double goneRel = cue.number("col_gone", formed) - formed;
         col = new YunoSkillRules.Column(
            new double[]{cue.number("col_x", targetFeet[0]), cue.number("col_y", targetFeet[1]), cue.number("col_z", targetFeet[2])},
            cue.number("col_h", 7.5),
            (int)Math.round(outRel),
            (int)Math.round(goneRel),
            cue.number("col_r", 1.32),
            cue.number("col_s", 0.45),
            cue.number("col_f", 0.9),
            1.0,
            1.0,
            7.5,
            true,
            false
         );
      }

      int side = (int)Math.round(cue.number("side", 1.0));
      YunoTreeMotion.Fighter target = new YunoTreeMotion.Fighter(Integer.toString(cue.id()), targetFeet, cue.number("width", 0.6), cue.number("height", 1.8));
      return markFeatherWithSide(
         targetFeet, target, casterFeet, col, phase, phase, side, trackedMarkBlockers(cue, ctx), viewerId(ctx), viewerEye(ctx, casterFeet), null
      );
   }

   private static double[] viewerEye(CloverMoveMotion.Context ctx, double[] casterFeet) {
      double[] eye = ctx.env().viewerEye();
      return eye != null ? eye : casterEye(casterFeet);
   }

   private static String viewerId(CloverMoveMotion.Context ctx) {
      String id = ctx.env().viewerId();
      return id != null && ctx.env().viewerEye() != null ? id : "caster";
   }

   public static boolean isCuePath(String fn) {
      return switch (fn) {
         case "yw_mark_feather", "yw_mark_direction", "yw_heel_origin", "yw_heel_heading", "yw_heel_curl", "yw_heel_leaf_birth", "yw_heel_chip_birth" -> true;
         default -> false;
      };
   }

   @Nullable
   public static double[] evalCuePath(String fn, double t, CloverMoveMotion.Context ctx) {
      SkillCueState cue = ctx.kitInstance();
      if (cue == null) {
         return null;
      } else {
         double evalTick = ctx.start() + t;

         return switch (fn) {
            case "yw_mark_feather" -> cueFeather(t, ctx, cue, evalTick);
            case "yw_mark_direction" -> {
               double[] casterFeet = ctx.anchor("caster_feet", evalTick);
               double phase = Math.max(0.0, cue.from() + t - cue.number("formed", cue.from()));
               yield markDirection(cueFeather(t, ctx, cue, evalTick), viewerEye(ctx, casterFeet), phase);
            }
            case "yw_heel_origin" -> cue.data().containsKey("release")
               ? new double[]{cue.pos().x, cue.pos().y, cue.pos().z}
               : ctx.anchor("target_feet", evalTick);
            case "yw_heel_heading" -> {
               double vx = cue.number("vx", 0.0);
               double vz = cue.number("vz", 0.0);
               if (Math.hypot(vx, vz) > 1.0E-6) {
                  yield new double[]{vx, 0.0, vz};
               } else {
                  double rad = Math.toRadians(cue.yaw());
                  yield new double[]{-Math.sin(rad), 0.0, Math.cos(rad)};
               }
            }
            case "yw_heel_curl" -> {
               double[] launchFeet = new double[]{cue.pos().x, cue.pos().y, cue.pos().z};
               double[] vel = new double[]{cue.number("vx", 0.0), 0.0, cue.number("vz", 0.0)};
               double yawRad = YunoSkillRules.mcYawToLabYaw(cue.yaw());
               int frameTick = (int)Math.floor(cue.from() + t);
               yield heelCurl(t, frameTick, (int)cue.from(), launchFeet, vel, yawRad);
            }
            case "yw_heel_leaf_birth", "yw_heel_chip_birth" -> {
               double[] feet = ctx.anchor("target_feet", evalTick);
               double vx = cue.number("vx", 0.0);
               double vz = cue.number("vz", 0.0);
               if (Math.hypot(vx, vz) < 1.0E-6) {
                  double rad = Math.toRadians(cue.yaw());
                  vx = -Math.sin(rad) * 0.2;
                  vz = Math.cos(rad) * 0.2;
               }

               boolean casterActor = !"ally".equals(ctx.params().str("actor", "caster"));
               int frameTick = (int)Math.floor(cue.from() + t);
               yield heelParticleBirth(feet, new double[]{vx, 0.0, vz}, frameTick, 0.0, casterActor, "yw_heel_leaf_birth".equals(fn));
            }
            default -> null;
         };
      }
   }

   public static double evalCueScale(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "yw_heel_ally_scale" -> heelAllyScale(ctx.isRecipientEyes());
         case "yw_mark_open" -> {
            SkillCueState cue = ctx.kitInstance();
            if (cue == null) {
               yield 0.0;
            } else {
               double formed = cue.number("formed", cue.from());
               double until = cue.number("until", cue.until());
               double now = cue.from() + t;
               yield markOpen(Math.max(0.0, now - formed), Math.max(0.0, until - now));
            }
         }
         default -> throw new IllegalArgumentException("unknown Yuno skill scale function " + fn);
      };
   }

   public static CloverMoveMotion.Look evalCueLook(String fn, double t, CloverMoveMotion.Context ctx) {
      SkillCueState cue = ctx.kitInstance();

      return switch (fn) {
         case "yw_mark_ink" -> {
            if (cue == null) {
               yield new CloverMoveMotion.Look(null, 1.0);
            } else {
               double formed = cue.number("formed", cue.from());
               double until = cue.number("until", cue.until());
               double now = cue.from() + t;
               yield new CloverMoveMotion.Look(null, markInkDissolve(Math.max(0.0, now - formed), Math.max(0.0, until - now)));
            }
         }
         case "yw_heel_surface" -> {
            if (cue == null) {
               yield new CloverMoveMotion.Look(null, 1.0);
            } else {
               Integer release = null;
               double age = t + cue.number("clipAgeTicks", cue.data().containsKey("release") ? 3.0 : 0.0);
               int frameTick = (int)Math.floor(cue.from() + t);
               if (cue.data().containsKey("release")) {
                  release = (int)Math.round(cue.number("release", cue.from()));
               }

               int frame = Math.floorMod((int)Math.floor(age + 1.0E-9), 8);
               yield new CloverMoveMotion.Look(frame, heelSurfaceDissolve(ctx.start(), age, frameTick, release));
            }
         }
         default -> throw new IllegalArgumentException("unknown Yuno skill lookPath function " + fn);
      };
   }

   public record Fighter(String id, double[] pos, double width, double height) {
   }

   public record GroundLine(double[] from, double[] delta, double length) {
   }

   public record TellSpan(double[] tail, double[] tip, double revealed) {
   }
}
