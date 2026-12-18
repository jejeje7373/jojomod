package com.blockclover.magic.motion;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveMotion;
import org.jspecify.annotations.Nullable;

public final class LotusSmokeMotion implements CloverMoveMotion {
   private static final double EASE = 0.22;
   @Nullable
   private static volatile LotusSmokeMotion.LeafBridge leafBridge;

   public static void setLeafBridge(@Nullable LotusSmokeMotion.LeafBridge bridge) {
      leafBridge = bridge;
   }

   @Override
   public double[] path(String fn, double t, CloverMoveMotion.Context ctx) {
      if ("lotus_leaf_position".equals(fn)) {
         LotusLeafMotion.Piece piece = leafPiece(t, ctx);
         return piece == null ? null : (double[])piece.pos().clone();
      } else if ("lotus_leaf_direction".equals(fn)) {
         LotusLeafMotion.Piece piece = leafPiece(t, ctx);
         return piece == null ? new double[]{0.0, 0.0, -1.0} : piece.direction();
      } else {
         double tick = ctx.start() + t;

         return switch (fn) {
            case "tile", "front", "runner" -> groundLine(fn, tick, ctx);
            case "drain" -> drain(tick, ctx);
            case "spill" -> ctx.params().json().has("hand") ? palm(tick, ctx) : soleSpill(ctx);
            case "wisp" -> {
               double[] a = ctx.anchor("chest", tick - 3.0);
               double[] b = ctx.anchor("chest", tick - 6.0);
               yield drift((a[0] + b[0]) / 2.0, (a[1] + b[1]) / 2.0, (a[2] + b[2]) / 2.0, tick);
            }
            case "wispAlly" -> drift(1.4, 1.1875, -0.9, tick + 16.0);
            case "cart", "puff" -> {
               boolean puff = fn.equals("puff");
               double[] p = cartAt(puff ? ctx.start() : tick, ctx.beat("travel"), ctx.beat("impact"), ctx.params().num("distance", 8.0));
               if (puff) {
                  p[0] += ctx.params().num("x", 0.0);
                  p[1] += 0.3 + 0.012 * t;
                  p[2] += 2.2 + 0.02 * t;
               }

               yield p;
            }
            default -> throw new IllegalArgumentException("Unknown Lotus smoke path " + fn);
         };
      }
   }

   @Override
   public CloverMoveMotion.Look look(String fn, double t, CloverMoveMotion.Context ctx) {
      if ("lotus_leaf_look".equals(fn)) {
         LotusLeafMotion.Piece piece = leafPiece(t, ctx);
         if (piece == null) {
            return new CloverMoveMotion.Look(0, 1.0);
         } else {
            LotusLeafMotion.Look look = piece.look();
            return new CloverMoveMotion.Look(look.frame(), look.dissolve());
         }
      } else {
         return CloverMoveMotion.super.look(fn, t, ctx);
      }
   }

   @Nullable
   private static LotusLeafMotion.Piece leafPiece(double t, CloverMoveMotion.Context ctx) {
      LotusSmokeMotion.LeafBridge bridge = leafBridge;
      if (bridge != null && ctx.kitInstance() != null) {
         String paint = ctx.params().str("leafPaint", "");
         int slot = (int)Math.round(ctx.params().num("leafSlot", 0.0));
         return bridge.evaluate(paint, slot, t, ctx);
      } else {
         return null;
      }
   }

   private static double[] groundLine(String fn, double tick, CloverMoveMotion.Context ctx) {
      double[] to = ctx.anchor("target_feet", ctx.beat("impact"));
      double length = Math.hypot(to[0], to[2]);
      if (length == 0.0) {
         length = 1.0;
      }

      boolean cross = fn.equals("runner");
      double end = Math.max(0.9, length - (cross ? 0.5 : 2.1));
      double u = Math.clamp((tick - ctx.beat("travel")) / Math.max(1.0, ctx.beat("impact") - 2.0 - ctx.beat("travel")), 0.0, 1.0);
      double s = 0.9 + (end - 0.9) * (cross ? smooth(u) : u);
      double side = 0.0;
      if (fn.equals("tile")) {
         int i = (int)ctx.params().num("i", 0.0);
         double tile = 1.5 + 1.45 * i;
         if (tile > end + 0.4 || s < tile + 0.5) {
            return null;
         }

         s = tile;
         side = i % 2 == 0 ? -0.3 : 0.3;
      }

      return new double[]{(to[0] * s - to[2] * side) / length, to[1], (to[2] * s + to[0] * side) / length};
   }

   private static double[] palm(double tick, CloverMoveMotion.Context ctx) {
      CloverMoveCore.Frame hand = ctx.frame(ctx.params().str("hand", "hand"), tick);
      double[] p = CloverMoveCore.add3(hand.at(), CloverMoveCore.scale3(hand.up(), -0.15));
      p[1] -= 0.1;
      return p;
   }

   private static double[] drain(double tick, CloverMoveMotion.Context ctx) {
      double i = ctx.params().num("i", 0.0);
      double age = tick - ctx.beat("impact") - 8.0 - 5.0 * i;
      if (!(age < 0.0) && !(tick > ctx.beat("dissipate"))) {
         double u = (age - 15.0 * Math.floor(age / 15.0)) / 15.0;
         double e = u * (0.45 + 0.55 * u);
         double[] a = ctx.anchor("target", tick);
         double[] b = ctx.frame("hand", tick).at();
         double dx = b[0] - a[0];
         double dz = b[2] - a[2];
         double len = Math.hypot(dx, dz);
         if (len == 0.0) {
            len = 1.0;
         }

         double w = 0.3 * Math.sin(Math.PI * u) * Math.sin((Math.PI * 2) * (1.25 * u + i / 3.0));
         return new double[]{a[0] + dx * e - dz / len * w, a[1] + (b[1] - a[1]) * e + 0.45 * Math.sin(Math.PI * u), a[2] + dz * e + dx / len * w};
      } else {
         return null;
      }
   }

   private static double[] sole(CloverMoveCore.Frame f) {
      double[] p = CloverMoveCore.add3(f.at(), CloverMoveCore.scale3(f.up(), -0.75));
      p[1] -= 0.125 * (Math.abs(f.right()[1]) + Math.abs(f.forward()[1]));
      return p;
   }

   private static double[] soleSpill(CloverMoveMotion.Context ctx) {
      double[] a = sole(ctx.frame("right_leg", ctx.start()));
      double[] b = sole(ctx.frame("left_leg", ctx.start()));
      return new double[]{(a[0] + b[0]) / 2.0, Math.min(a[1], b[1]) + 0.02, (a[2] + b[2]) / 2.0};
   }

   private static double[] drift(double x, double y, double z, double tick) {
      double a = (Math.PI * 2) * tick / 32.0;
      return new double[]{x + 0.22 * Math.cos(a), y + 0.1 + 0.07 * Math.sin(2.0 * a), z + 0.22 * Math.sin(a)};
   }

   private static double smooth(double x) {
      double u = Math.clamp(x, 0.0, 1.0);
      return u * u * (3.0 - 2.0 * u);
   }

   public static double[] cartAt(double tick, double travel, double impact, double distance) {
      double age = tick - travel;
      double flight = impact - travel;
      double up = smooth(age / 18.0) - smooth((age - flight + 18.0) / 18.0);
      double u = Math.clamp((age - 8.0) / (flight - 8.0 - 4.0), 0.0, 1.0);
      double k = 0.3432;
      double run = u < 0.22 ? u * u / k : (u > 0.78 ? 1.0 - (1.0 - u) * (1.0 - u) / k : (u - 0.11) / 0.78);
      return new double[]{0.0, Math.max(0.0, 2.5 * up + 0.05 * Math.sin(0.21 * age) * up), -distance * run};
   }

   @FunctionalInterface
   public interface LeafBridge {
      @Nullable
      LotusLeafMotion.Piece evaluate(String var1, int var2, double var3, CloverMoveMotion.Context var5);
   }
}
