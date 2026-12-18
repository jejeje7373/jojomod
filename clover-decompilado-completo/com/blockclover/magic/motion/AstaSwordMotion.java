package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import com.blockclover.skill.SkillCueState;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

public final class AstaSwordMotion implements CloverMoveMotion {
   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "page" -> gutter(ctx, ctx.start() + t, 0.03);
         case "slide" -> slide(t, ctx);
         case "steelEdge" -> steelEdge(t, ctx);
         case "slamBootAnchor" -> slamBootAnchor(ctx);
         case "soleScuff" -> soleScuff(t, ctx);
         case "leadSole" -> leadSole(ctx);
         case "hiltTip" -> hiltTip(ctx);
         case "flatOfBlade" -> flatOfBlade(t, ctx);
         case "bladeShed" -> bladeShed(t, ctx);
         case "bootSole" -> bootSole(t, ctx);
         case "targetGround" -> targetGround(t, ctx);
         case "markHead" -> markHead(t, ctx);
         case "markChest" -> markChest(t, ctx);
         case "markFacing" -> markFacing(t, ctx);
         default -> throw new IllegalArgumentException("Asta's sword motions export no " + fn);
      };
   }

   @Override
   public CloverMoveMotion.Span span(String fn, double t, CloverMoveMotion.Context ctx) {
      return switch (fn) {
         case "tellSpan" -> tellSpan(t, ctx);
         case "skidSpan" -> skidSpan(t, ctx);
         default -> throw new IllegalArgumentException("Asta's sword motions export no span " + fn);
      };
   }

   private static double[] along(CloverMoveCore.Frame f, double r, double u, double w) {
      return new double[]{
         f.at()[0] + f.right()[0] * r + f.up()[0] * u + f.forward()[0] * w,
         f.at()[1] + f.right()[1] * r + f.up()[1] * u + f.forward()[1] * w,
         f.at()[2] + f.right()[2] * r + f.up()[2] * u + f.forward()[2] * w
      };
   }

   private static double floorY(CloverMoveMotion.Context ctx, double x, double y, double hintY, double z) {
      return ctx.env().settleOnTerrain() ? ctx.env().groundY(x, z, Math.max(y, hintY)) : ctx.env().standY(y);
   }

   private static double[] leadSole(CloverMoveMotion.Context ctx) {
      CloverMoveCore.Frame f = ctx.frame("left_leg", ctx.params().num("tick", 0.0));
      double x = f.at()[0] - f.up()[0] * 12.0 / 16.0;
      double y = f.at()[1] - f.up()[1] * 12.0 / 16.0;
      double z = f.at()[2] - f.up()[2] * 12.0 / 16.0;
      return new double[]{x, floorY(ctx, x, y, f.at()[1], z) + 0.08, z};
   }

   private static double[] hiltTip(CloverMoveMotion.Context ctx) {
      SkillCueState cue = ctx.env().kitInstance();
      if (cue != null && "true".equalsIgnoreCase(cue.text("wallHit", ""))) {
         return new double[]{cue.pos().x, cue.pos().y, cue.pos().z};
      } else {
         CloverMoveCore.Frame f = ctx.frame("sword", ctx.params().num("tick", 0.0));
         double back = ctx.params().num("back", 0.0);
         return new double[]{f.at()[0] - f.forward()[0] * back, f.at()[1] - f.forward()[1] * back, f.at()[2] - f.forward()[2] * back};
      }
   }

   private static CloverMoveMotion.Span skidSpan(double t, CloverMoveMotion.Context ctx) {
      double[] sole = leadSole(ctx);
      double yaw = ctx.env().aimYaw(ctx.params().num("commit", 0.0));
      double len = ctx.params().num("length", 0.75);
      double[] tail = new double[]{sole[0] + Math.sin(yaw) * len, 0.02, sole[2] + Math.cos(yaw) * len};
      double[] head = new double[]{tail[0] - Math.sin(yaw) * len, tail[1], tail[2] - Math.cos(yaw) * len};
      return new CloverMoveMotion.Span(tail, head, 1.0);
   }

   private static CloverMoveMotion.Span tellSpan(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      double yaw = ctx.env().aimYaw(Math.min(tick, ctx.params().num("commit", 0.0)));
      double reach = ctx.params().num("reach", 0.0);
      double clip = ctx.params().num("clip", 1.0);
      if (!ctx.params().json().has("launch")) {
         return new CloverMoveMotion.Span(new double[]{0.0, 0.0, 0.0}, new double[]{-Math.sin(yaw) * reach, 0.0, -Math.cos(yaw) * reach}, clip);
      } else {
         double launch = ctx.params().num("launch", 6.0);
         double arrive = ctx.params().num("arrive", 9.5);
         double box = ctx.params().num("box", 1.25);
         double travel = ctx.params().json().has("travel") ? ctx.params().num("travel", Math.max(0.0, reach - box)) : Math.max(0.0, reach - box);
         double u = arrive > launch ? Math.max(0.0, Math.min(1.0, (tick - launch) / (arrive - launch))) : 0.0;
         double gone = travel * u * u * (3.0 - 2.0 * u);
         double left = Math.max(0.0, clip * reach - gone);
         double dx = -Math.sin(yaw);
         double dz = -Math.cos(yaw);
         double[] feet = new double[]{dx * gone, 0.0, dz * gone};
         double[] far = new double[]{feet[0] + dx * left, 0.0, feet[2] + dz * left};
         return new CloverMoveMotion.Span(far, feet, reach > 0.0 ? left / reach : 0.0);
      }
   }

   private static double[] flatOfBlade(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      CloverMoveCore.Frame f = ctx.frame("sword", tick);
      if (ctx.env().settleOnTerrain()) {
         SkillCueState cue = ctx.env().kitInstance();
         boolean atFeetFallback = cue != null && Math.abs(f.at()[1] - cue.pos().y) < 0.15;
         if (ctx.env().firstPerson() || atFeetFallback) {
            CloverMoveCore.Frame hand = ctx.frame("right_hand", tick);
            return along(hand, 0.03, 0.18, ctx.env().firstPerson() ? 0.35 : 0.65);
         }
      }

      return along(f, 0.03, 0.42, 1.2);
   }

   private static double[] bladeShed(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      double run = 0.5 + 1.4 * Math.min(1.0, Math.max(0.0, t) / 5.0);
      CloverMoveCore.Frame f = ctx.frame("sword", tick);
      if (ctx.env().settleOnTerrain()) {
         SkillCueState cue = ctx.env().kitInstance();
         boolean atFeetFallback = cue != null && Math.abs(f.at()[1] - cue.pos().y) < 0.15;
         if (ctx.env().firstPerson() || atFeetFallback) {
            return along(ctx.frame("right_hand", tick), 0.03, 0.18, ctx.env().firstPerson() ? 0.35 * run / 1.9 : run);
         }
      }

      return along(f, 0.03, 0.2, run);
   }

   private static double[] bootSole(double t, CloverMoveMotion.Context ctx) {
      CloverMoveCore.Frame f = ctx.frame(ctx.params().str("boot", "right_leg"), ctx.start() + t);
      double[] p = along(f, 0.0, -0.75, 0.0);
      return new double[]{p[0], floorY(ctx, p[0], p[1], f.at()[1], p[2]) + 0.06, p[2]};
   }

   private static double[] targetGround(double t, CloverMoveMotion.Context ctx) {
      double[] p = ctx.anchor("target_feet", ctx.start() + t);
      return new double[]{p[0], floorY(ctx, p[0], p[1], p[1], p[2]) + 0.02, p[2]};
   }

   private static double[] markHead(double t, CloverMoveMotion.Context ctx) {
      return ctx.env().settleOnTerrain() ? null : ctx.anchor("target_head", ctx.start() + t);
   }

   private static CloverMoveCore.Frame recipientChest(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      CloverMoveCore.Frame rec = ctx.recipientFrame("chest", tick);
      if (rec == null) {
         rec = ctx.recipientFrame("target_chest", tick);
      }

      return rec != null ? rec : ctx.frame("target_chest", tick);
   }

   private static double[] markChest(double t, CloverMoveMotion.Context ctx) {
      return recipientChest(t, ctx).at();
   }

   private static double[] markFacing(double t, CloverMoveMotion.Context ctx) {
      double[] f = recipientChest(t, ctx).forward();
      return new double[]{-f[0], -f[1], -f[2]};
   }

   private static double[] soleScuff(double t, CloverMoveMotion.Context ctx) {
      double[] lowest = null;

      for (String leg : new String[]{"left_leg", "right_leg"}) {
         CloverMoveCore.Frame frame = ctx.frame(leg, ctx.start() + t);

         for (double x : new double[]{-0.125, 0.125}) {
            for (double z : new double[]{-0.125, 0.125}) {
               double[] corner = new double[3];

               for (int i = 0; i < 3; i++) {
                  corner[i] = frame.at()[i] - 0.75 * frame.up()[i] + x * frame.right()[i] + z * frame.forward()[i];
               }

               if (lowest == null || corner[1] < lowest[1]) {
                  lowest = corner;
               }
            }
         }
      }

      lowest[1] += 0.075;
      return lowest;
   }

   private static double[] gutter(CloverMoveMotion.Context ctx, double tick, double up) {
      CloverMoveCore.Frame b = ctx.frame("book", tick);
      return new double[]{b.at()[0] + b.forward()[0] * up, b.at()[1] + b.forward()[1] * up, b.at()[2] + b.forward()[2] * up};
   }

   private static double[] basis(CloverMoveMotion.Context ctx, double tick, double[] slot) {
      CloverMoveCore.Frame b = ctx.frame("book", tick);
      double[] out = new double[3];

      for (int i = 0; i < 3; i++) {
         out[i] = b.right()[i] * slot[0] + b.up()[i] * slot[1] - b.forward()[i] * slot[2];
      }

      return out;
   }

   private static double[] slide(double t, CloverMoveMotion.Context ctx) {
      double at = ctx.params().num("at", 0.0);
      double from = ctx.params().num("from", 0.0);
      double to = ctx.params().num("to", 0.0);
      double u0 = ctx.params().num("u0", 0.0);
      double gripUp = ctx.params().num("gripUp", 0.0);
      double pageUp = ctx.params().num("pageUp", 0.0);
      double[] slot = ctx.params().vec("slot", null);
      double k = ctx.start() + t;
      CloverMoveCore.Frame f = ctx.frame(ctx.params().str("anchor", "hand"), at);
      double[] g = gutter(ctx, k, pageUp);
      double[] g0 = gutter(ctx, at, pageUp);
      double[] d = basis(ctx, k, slot);
      double[] d0 = basis(ctx, at, slot);
      double far = 0.0;

      for (int i = 0; i < 3; i++) {
         far += d0[i] * (f.at()[i] + f.up()[i] * gripUp - g0[i]);
      }

      double x = Math.min(1.0, Math.max(0.0, (k - from) / (to - from)));
      double e = ctx.params().json().get("rise").getAsBoolean() ? 1.0 - (1.0 - x) * (1.0 - x) * (1.0 - x) : 1.0 - x * x;
      double u = u0 + (far - u0) * e;
      return new double[]{g[0] + d[0] * u, g[1] + d[1] * u, g[2] + d[2] * u};
   }

   private static double[] steelEdge(double t, CloverMoveMotion.Context ctx) {
      double tick = ctx.start() + t;
      JsonArray rails = ctx.params().json().getAsJsonArray("rails");
      int i = (int)CloverMoveCore.jsRound(t);
      JsonElement rail = i >= 0 && i < rails.size() ? rails.get(i) : null;
      if (rail != null && !rail.isJsonNull()) {
         double u = CloverMoveCore.hash01((int)ctx.castSeed(), (int)ctx.params().num("seed", 0.0), (int)CloverMoveCore.jsRound(tick));
         CloverMoveCore.Frame f = ctx.frame(ctx.params().str("anchor", "hand"), tick);
         JsonArray a = rail.getAsJsonArray().get(0).getAsJsonArray();
         JsonArray b = rail.getAsJsonArray().get(1).getAsJsonArray();
         double[] local = new double[3];
         double[] out = new double[3];

         for (int c = 0; c < 3; c++) {
            local[c] = a.get(c).getAsDouble() + (b.get(c).getAsDouble() - a.get(c).getAsDouble()) * u;
         }

         for (int c = 0; c < 3; c++) {
            out[c] = f.at()[c] + f.right()[c] * local[0] + f.up()[c] * local[1] - f.forward()[c] * local[2];
         }

         return out;
      } else {
         return null;
      }
   }

   private static double[] slamBootAnchor(CloverMoveMotion.Context ctx) {
      CloverMoveCore.Frame f = ctx.frame(ctx.params().str("boot", ""), ctx.params().num("plant", 0.0));
      double[][] corners = new double[4][3];
      double base = Double.POSITIVE_INFINITY;
      int n = 0;

      for (double x : new double[]{-0.125, 0.125}) {
         for (double z : new double[]{-0.125, 0.125}) {
            for (int i = 0; i < 3; i++) {
               corners[n][i] = f.at()[i] - 0.75 * f.up()[i] + x * f.right()[i] + z * f.forward()[i];
            }

            base = Math.min(base, corners[n++][1]);
         }
      }

      double[] out = new double[3];
      int count = 0;

      for (double[] p : corners) {
         if (p[1] <= base + 0.012) {
            count++;

            for (int i = 0; i < 3; i++) {
               out[i] += p[i];
            }
         }
      }

      for (int i = 0; i < 3; i++) {
         out[i] /= count;
      }

      return out;
   }
}
