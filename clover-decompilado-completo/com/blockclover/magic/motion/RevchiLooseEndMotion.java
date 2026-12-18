package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.CloverSkillKitLink;
import com.blockclover.skill.SkillCueState;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

public final class RevchiLooseEndMotion implements CloverMoveMotion {
   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "captiveWrist" -> captiveWrist(t, ctx);
         case "fallingWrist" -> fallingWrist(t, ctx);
         case "releaseGlint" -> releaseGlint(t, ctx);
         default -> throw new IllegalArgumentException("revchi_loose_end.motion.js exports no " + fn);
      };
   }

   static double[] standaloneWrist(double now, CloverMoveMotion.Context ctx) {
      JsonElement raw = ctx.params().json().get("wrist");
      if (raw != null && raw.isJsonArray()) {
         JsonArray list = raw.getAsJsonArray();
         int len = list.size();
         if (len == 0) {
            return ctx.anchor("target_feet", now);
         } else {
            double sample = Math.max(0.0, Math.min((double)(len - 1), now));
            int index = Math.min(Math.max(0, len - 2), (int)Math.floor(sample));
            double[] a = vec3(list.get(index).getAsJsonArray());
            double[] b = vec3(list.get(Math.min(len - 1, index + 1)).getAsJsonArray());
            double frac = sample - index;
            double[] feet = ctx.anchor("target_feet", now);
            return new double[]{feet[0] + a[0] + (b[0] - a[0]) * frac, feet[1] + a[1] + (b[1] - a[1]) * frac, feet[2] + a[2] + (b[2] - a[2]) * frac};
         }
      } else {
         return ctx.anchor("target_feet", now);
      }
   }

   static double[] wrist(double now, CloverMoveMotion.Context ctx) {
      SkillCueState cue = ctx.kitInstance();
      if (cue == null) {
         return standaloneWrist(now, ctx);
      } else {
         boolean fixed = "1".equals(cue.text("fixed", "")) || "true".equalsIgnoreCase(cue.text("fixed", ""));
         CloverMoveCore.Frame posed = ctx.recipientFrame("wrist_r", now);
         double[] contact = ctx.anchor("target_feet", now);
         if (posed != null) {
            if (!fixed) {
               return posed.at();
            }

            double dist = CloverMoveCore.hypot(posed.at()[0] - contact[0], posed.at()[2] - contact[2]);
            if (dist < 0.35) {
               return posed.at();
            }
         }

         CloverSkillKitLink.RigPoint rigPoint = CloverSkillKitLink.RIG_POINTS.get("wrist_r");
         return CloverSkillKitLink.restRigFrame(contact, -Math.toRadians(cue.yaw()), rigPoint).at();
      }
   }

   static double[] captiveWrist(double t, CloverMoveMotion.Context ctx) {
      return wrist(ctx.start() + t, ctx);
   }

   static double[] fallingWrist(double t, CloverMoveMotion.Context ctx) {
      double now = ctx.start() + t;
      double[] at = wrist(now, ctx);
      double[] feet = ctx.anchor("target_feet", now);
      return fallingWrist(t, at, feet[1]);
   }

   static double[] releaseGlint(double t, CloverMoveMotion.Context ctx) {
      double now = ctx.start() + t;
      double[] to = wrist(now, ctx);
      SkillCueState cue = ctx.kitInstance();
      double[] from;
      if (cue != null) {
         double px = cue.number("casterPalmX", Double.NaN);
         if (!Double.isNaN(px)) {
            from = new double[]{px, cue.number("casterPalmY", 1.25), cue.number("casterPalmZ", 0.0)};
         } else {
            double cx = cue.number("casterX", Double.NaN);
            from = !Double.isNaN(cx) ? new double[]{cx, cue.number("casterY", 0.0) + 1.25, cue.number("casterZ", 0.0)} : ctx.anchor("hand", now);
         }
      } else {
         from = ctx.anchor("hand", now);
      }

      return releaseGlint(t, from, to, ctx.params().num("bead", 0.0));
   }

   public static double[] kitWrist(double[] posedWrist, double[] fighterFeet, double[] contactFeet, boolean fixed) {
      return !fixed
         ? (double[])posedWrist.clone()
         : new double[]{
            posedWrist[0] - fighterFeet[0] + contactFeet[0], posedWrist[1] - fighterFeet[1] + contactFeet[1], posedWrist[2] - fighterFeet[2] + contactFeet[2]
         };
   }

   public static double[] fallingWrist(double t, double[] wristPos, double targetFeetY) {
      double fall = Math.max(0.0, t - 1.4);
      double displacement = 0.063 * fall - 0.01 * fall * fall;
      double floor = targetFeetY + 0.048;
      return new double[]{wristPos[0], Math.max(wristPos[1], floor - displacement), wristPos[2]};
   }

   public static double[] releaseGlint(double t, double[] from, double[] to, double bead) {
      double u = Math.max(0.0, Math.min(1.0, t / 4.0) - bead * 0.029);
      double dip = 0.13 * StrictMath.sin(Math.PI * u);
      return new double[]{from[0] + (to[0] - from[0]) * u, from[1] + (to[1] - from[1]) * u - dip, from[2] + (to[2] - from[2]) * u};
   }

   private static double[] vec3(JsonArray arr) {
      return new double[]{arr.get(0).getAsDouble(), arr.get(1).getAsDouble(), arr.get(2).getAsDouble()};
   }
}
