package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.magic.NoelleSkillRules;
import com.blockclover.skill.SkillCueState;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jspecify.annotations.Nullable;

public final class NoelleWaterShieldMotion implements CloverMoveMotion {
   private static final double BASE_HOSTILE_RADIUS = 2.5;

   private static double[] cueDir(@Nullable SkillCueState cue) {
      if (cue == null) {
         return new double[]{0.0, 0.0, 1.0};
      } else {
         double rad = Math.toRadians(cue.yaw());
         return new double[]{-Math.sin(rad), 0.0, Math.cos(rad)};
      }
   }

   private static double cueDuration(@Nullable SkillCueState cue, CloverMoveMotion.Context ctx) {
      return cue != null && cue.ticks() > 0 ? cue.ticks() : Math.max(1.0, ctx.end() - ctx.start());
   }

   private static boolean isHostileTell(CloverMoveMotion.Context ctx) {
      SkillCueState cue = ctx.kitInstance();
      return cue != null
         ? "tell_base".equals(cue.kind()) || "tell_royal".equals(cue.kind())
         : ctx.env() instanceof NoelleWaterShieldMotion.ShieldEnv env && env.hostileWindup();
   }

   private static boolean isRoyalTell(CloverMoveMotion.Context ctx) {
      SkillCueState cue = ctx.kitInstance();
      return cue != null ? "tell_royal".equals(cue.kind()) : isHostileTell(ctx) && NoelleSkillRules.active(ctx.skills(), "royal_promise");
   }

   private static double[] tearSource(int index, double age, CloverMoveMotion.Context ctx) {
      JsonArray sources = ctx.params().json().getAsJsonArray("sources");
      if (sources != null && index >= 0 && index < sources.size()) {
         JsonObject row = sources.get(index).getAsJsonObject();
         JsonArray offset = row.getAsJsonArray("offset");
         JsonArray drift = row.getAsJsonArray("drift");
         double[] centre = ctx.anchor("target_feet", ctx.start());
         double clamped = Math.min(age, 0.0);
         return new double[]{
            centre[0] + offset.get(0).getAsDouble() + clamped * drift.get(0).getAsDouble(),
            centre[1] + offset.get(1).getAsDouble() + clamped * drift.get(1).getAsDouble(),
            centre[2] + offset.get(2).getAsDouble() + clamped * drift.get(2).getAsDouble()
         };
      } else {
         return null;
      }
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      SkillCueState cue = ctx.kitInstance();
      double tick = ctx.start() + t;

      return switch (fn) {
         case "shellFling0" -> tearSource(0, t, ctx);
         case "shellFling1" -> tearSource(1, t, ctx);
         case "shellFling2" -> tearSource(2, t, ctx);
         case "royalPlainGather" -> isRoyalTell(ctx) ? null : ctx.anchor("target_feet", tick);
         case "royalTightGather" -> isRoyalTell(ctx) ? ctx.anchor("target_feet", tick) : null;
         case "skillPoint" -> {
            double[] base = cue != null && "true".equalsIgnoreCase(cue.text("fixed", ""))
               ? new double[]{cue.pos().x, cue.pos().y, cue.pos().z}
               : ctx.anchor("target_feet", tick);
            double[] pt = NoelleSkillRules.skillPoint(
               base, cueDir(cue), ctx.params().num("forward", 0.0), ctx.params().num("right", 0.0), ctx.params().num("height", 0.0)
            );
            if (cue != null && ("tell_base".equals(cue.kind()) || "tell_royal".equals(cue.kind()) || "still_waters".equals(cue.kind()))) {
               double ground = ctx.env().groundY(pt[0], pt[2], base[1] - 0.1);
               if (Double.isFinite(ground)) {
                  pt[1] = ground + ctx.params().num("height", 0.0);
               }
            }

            yield pt;
         }
         case "skillFacing" -> cue != null ? cueDir(cue) : new double[]{0.0, 0.0, -1.0};
         default -> throw new IllegalArgumentException("Unknown Noelle Water Shield path " + fn);
      };
   }

   @Override
   public double scale(String fn, double t, CloverMoveMotion.Context ctx) {
      SkillCueState cue = ctx.kitInstance();

      return switch (fn) {
         case "skillTailScale" -> NoelleSkillRules.skillTailScale(t, cueDuration(cue, ctx), ctx.params().num("tailTicks", 6.0));
         case "royalPoolScale" -> {
            boolean royal = isRoyalTell(ctx);
            double radius = cue != null
               ? cue.number("radius", royal ? NoelleSkillRules.ROYAL_PROMISE_HOSTILE_RADIUS_BLOCKS : 2.5)
               : (royal ? NoelleSkillRules.ROYAL_PROMISE_HOSTILE_RADIUS_BLOCKS : 2.5);
            double baseRadius = cue != null ? cue.number("baseRadius", 2.5) : 2.5;
            yield NoelleSkillRules.royalPoolScale(royal, radius, baseRadius);
         }
         case "hostileGatherScale" -> {
            boolean hostile = isHostileTell(ctx) || isRoyalTell(ctx);
            if (!hostile) {
               yield 1.0;
            } else {
               double[] bounds = ctx.params().vec("bounds", null);
               if (bounds != null && bounds.length != 0) {
                  JsonElement blendedEl = ctx.params().json().get("blendedInk");
                  boolean blendedInk = blendedEl != null && blendedEl.isJsonPrimitive() && blendedEl.getAsBoolean();
                  boolean royal = isRoyalTell(ctx);
                  double radius = cue != null
                     ? cue.number("radius", royal ? NoelleSkillRules.ROYAL_PROMISE_HOSTILE_RADIUS_BLOCKS : 2.5)
                     : (royal ? NoelleSkillRules.ROYAL_PROMISE_HOSTILE_RADIUS_BLOCKS : 2.5);
                  double baseRadius = cue != null ? cue.number("baseRadius", 2.5) : 2.5;
                  double duration = cue != null && cue.ticks() > 0 ? cue.ticks() : Math.max(1.0, ctx.beat("impact") - ctx.beat("release"));
                  yield NoelleSkillRules.hostileGatherScale(t, duration, radius, baseRadius, bounds, blendedInk);
               } else {
                  yield 1.0;
               }
            }
         }
         default -> throw new IllegalArgumentException("Unknown Noelle Water Shield scale " + fn);
      };
   }

   public interface ShieldEnv {
      boolean hostileWindup();
   }
}
