package com.blockclover.magic;

import com.blockclover.magic.motion.CloverTruthAreaMotion;
import com.blockclover.magic.motion.YunoCrescentKamaitachiMotion;
import com.blockclover.magic.motion.YunoWindBladesMotion;
import com.blockclover.skill.SkillBuild;
import com.blockclover.skill.SkillCueState;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

public final class CloverMoveCore {
   public static final int TPS = 20;
   public static final int CAP_LIVE = 2048;
   public static final int CAP_PER_EMITTER = 512;
   public static final int CAP_LIFETIME = 200;
   public static final int CAP_BURST = 512;
   public static final double ORIENT_STEP = 0.05;
   public static final int ORIENT_STRIDE = 8;
   public static final Map<String, String> CAST_ANCHORS = Map.ofEntries(
      Map.entry("hand", "right_hand"),
      Map.entry("offhand", "left_hand"),
      Map.entry("eye", "eye"),
      Map.entry("head", "head"),
      Map.entry("chest", "chest"),
      Map.entry("book", "book"),
      Map.entry("target", "target_chest"),
      Map.entry("target_feet", "target_feet"),
      Map.entry("target_head", "target_head"),
      Map.entry("sword", "sword"),
      Map.entry("left_leg", "left_leg"),
      Map.entry("right_leg", "right_leg"),
      Map.entry("upper_arm", "right_upper_arm"),
      Map.entry("off_upper_arm", "left_upper_arm"),
      Map.entry("left_thigh", "left_thigh"),
      Map.entry("right_thigh", "right_thigh")
   );

   private CloverMoveCore() {
   }

   public static String rigName(String castName) {
      return CAST_ANCHORS.getOrDefault(castName, castName);
   }

   public static long hash32(int a, int b, int c) {
      int h = a * 668265261 ^ b * 374761393 ^ c * -1640531535;
      h = (h ^ h >>> 15) * -2048144789;
      h = (h ^ h >>> 13) * -1028477387;
      return (h ^ h >>> 16) & 4294967295L;
   }

   public static double hash01(int a, int b, int c) {
      return hash32(a, b, c) / 4.2949673E9F;
   }

   public static double jsRound(double x) {
      double r = Math.floor(x);
      return x - r >= 0.5 ? r + 1.0 : r;
   }

   public static double round6(double v) {
      return jsRound(v * 1000000.0) / 1000000.0 + 0.0;
   }

   static double[] r6(double[] p) {
      double[] out = new double[p.length];

      for (int i = 0; i < p.length; i++) {
         out[i] = round6(p[i]);
      }

      return out;
   }

   public static double hypot(double... v) {
      double max = 0.0;
      boolean nan = false;

      for (double x : v) {
         if (Double.isNaN(x)) {
            nan = true;
         } else if (Math.abs(x) > max) {
            max = Math.abs(x);
         }
      }

      if (max == Double.POSITIVE_INFINITY) {
         return Double.POSITIVE_INFINITY;
      } else if (nan) {
         return Double.NaN;
      } else if (max == 0.0) {
         return 0.0;
      } else {
         double sum = 0.0;
         double compensation = 0.0;

         for (double xx : v) {
            double n = Math.abs(xx) / max;
            double summand = n * n - compensation;
            double preliminary = sum + summand;
            compensation = preliminary - sum - summand;
            sum = preliminary;
         }

         return Math.sqrt(sum) * max;
      }
   }

   public static double[] add3(double[] a, double[] b) {
      return new double[]{a[0] + b[0], a[1] + b[1], a[2] + b[2]};
   }

   public static double[] scale3(double[] v, double s) {
      return new double[]{v[0] * s, v[1] * s, v[2] * s};
   }

   static double[] norm(double[] v) {
      double l = hypot(v[0], v[1], v[2]);
      if (l == 0.0 || Double.isNaN(l)) {
         l = 1.0;
      }

      return new double[]{v[0] / l, v[1] / l, v[2] / l};
   }

   static double ease(String name, double k) {
      if (name == null) {
         return k;
      } else {
         return switch (name) {
            case "step" -> 0.0;
            case "in" -> k * k;
            case "out" -> 1.0 - (1.0 - k) * (1.0 - k);
            case "inout" -> k < 0.5 ? 2.0 * k * k : 1.0 - 2.0 * (1.0 - k) * (1.0 - k);
            default -> k;
         };
      }
   }

   public static Object sampleTrack(CloverMoveDef.Track track, double x, Object fallback) {
      if (track == null) {
         return fallback;
      } else if (!track.keyed()) {
         return track.constant == null ? fallback : track.constant;
      } else if (x <= track.xs[0]) {
         return track.values[0];
      } else {
         for (int i = 1; i < track.xs.length; i++) {
            double x1 = track.xs[i];
            if (!(x >= x1)) {
               Object v0 = track.values[i - 1];
               Object v1 = track.values[i];
               if (v0 instanceof Double a && v1 instanceof Double b) {
                  double k = ease(track.eases[i], (x - track.xs[i - 1]) / (x1 - track.xs[i - 1]));
                  return a + (b - a) * k;
               }

               return v0;
            }
         }

         return track.values[track.values.length - 1];
      }
   }

   public static double sampleNum(CloverMoveDef.Track track, double x, double fallback) {
      return sampleTrack(track, x, fallback) instanceof Double d ? d : Double.NaN;
   }

   public static CloverMoveCore.PaletteMix samplePalette(CloverMoveDef.PaletteTrack track, String fallbackName, double x) {
      if (track == null) {
         return new CloverMoveCore.PaletteMix(fallbackName, fallbackName, 0.0);
      } else if (track.name() != null) {
         return new CloverMoveCore.PaletteMix(track.name(), track.name(), 0.0);
      } else {
         int i = 0;

         while (i + 1 < track.xs().length && x >= track.xs()[i + 1]) {
            i++;
         }

         double x0 = track.xs()[i];
         double blend = track.blends()[i];
         String name = track.names()[i];
         return i > 0 && blend > 0.0 && x >= x0 && x < x0 + blend
            ? new CloverMoveCore.PaletteMix(track.names()[i - 1], name, (x - x0) / blend)
            : new CloverMoveCore.PaletteMix(name, name, 0.0);
      }
   }

   static double[] anchorAt(CloverMoveDef nm, CloverMoveDef.Layer layer, String anchor, double tick, CloverMoveCore.Env env, CloverMoveMotion motion, int depth) {
      String a = anchor == null ? "world" : anchor;
      if (a.equals("world") && env.authoritativeShower()) {
         double[] p = env.casterAt(tick);
         double y = env.groundY(p[0], p[2], p[1]);
         return Double.isFinite(y) ? new double[]{p[0], y, p[2]} : null;
      } else if (a.equals("world")) {
         return nm.mode() == null ? env.worldAnchor(layer) : new double[3];
      } else if (a.equals("book_rim")) {
         double[][] pts = env.bookRim(tick);
         return pts.length > 0
            ? (double[])pts[(int)Math.min((double)(pts.length - 1), Math.floor(layer.rim() * pts.length))].clone()
            : new double[]{0.0, 0.0, 0.0};
      } else if (a.startsWith("path:")) {
         return motion.path(a.substring(5), tick - layer.start(), context(nm, layer, env));
      } else if (!a.startsWith("layer:")) {
         return (double[])env.anchor(CAST_ANCHORS.get(a), tick).clone();
      } else {
         String otherId = a.substring(6);
         CloverMoveDef.Layer other = null;

         for (CloverMoveDef.Layer l : nm.layers()) {
            if (l.id().equals(otherId)) {
               other = l;
               break;
            }
         }

         if (other != null && depth <= 8) {
            return positionAt(nm, other, other.anchor(), tick, env, motion, depth + 1);
         } else {
            throw new IllegalStateException("layer " + layer.id() + ": anchor " + a + " names no layer (or a loop)");
         }
      }
   }

   static CloverMoveMotion.Context context(CloverMoveDef nm, CloverMoveDef.Layer layer, CloverMoveCore.Env env) {
      return new CloverMoveMotion.Context(layer.start(), layer.end(), nm, layer.params(), env, layer.index());
   }

   static CloverMoveCore.Frame wornFrame(CloverMoveDef.Layer layer, String anchor, double tick, CloverMoveCore.Env env, CloverMoveMotion motion) {
      CloverMoveCore.Frame f = env.frame(CAST_ANCHORS.getOrDefault(anchor, anchor), tick);
      if (layer.bonePitch() == null) {
         return f;
      } else {
         CloverMoveCore.Frame c = env.frame(CAST_ANCHORS.get("chest"), tick);
         double deg = 180.0 / Math.PI;
         double dot = Math.max(-1.0, Math.min(1.0, f.forward()[0] * c.up()[0] + f.forward()[1] * c.up()[1] + f.forward()[2] * c.up()[2]));
         double rel = StrictMath.asin(dot) * deg;
         double d = (motion.bonePitch(layer.bonePitch(), rel) - rel) / deg;
         if (Math.abs(d) < 1.0E-9) {
            return f;
         } else {
            double co = StrictMath.cos(d);
            double si = StrictMath.sin(d);
            double[] forward = new double[3];
            double[] up = new double[3];
            double[] at = new double[3];

            for (int i = 0; i < 3; i++) {
               forward[i] = f.forward()[i] * co + f.up()[i] * si;
               up[i] = f.up()[i] * co - f.forward()[i] * si;
               at[i] = f.at()[i] + (up[i] - f.up()[i]) * 0.25;
            }

            return new CloverMoveCore.Frame(at, (double[])f.right().clone(), up, forward);
         }
      }
   }

   static double[] positionAt(
      CloverMoveDef nm, CloverMoveDef.Layer layer, String anchor, double tick, CloverMoveCore.Env env, CloverMoveMotion motion, int depth
   ) {
      double[] offset = env.offsetOverride() != null ? env.offsetOverride() : layer.offset();
      if (!"frame".equals(layer.orient())) {
         double[] a = anchorAt(nm, layer, anchor, tick, env, motion, depth);
         return a == null ? null : add3(a, offset);
      } else {
         CloverMoveCore.Frame f = wornFrame(layer, anchor, tick, env, motion);
         double[] p = new double[3];

         for (int i = 0; i < 3; i++) {
            p[i] = f.at()[i] + f.right()[i] * offset[0] + f.up()[i] * offset[1] - f.forward()[i] * offset[2];
         }

         return p;
      }
   }

   public static double[] positionAt(CloverMoveDef nm, CloverMoveDef.Layer layer, double tick, CloverMoveCore.Env env, CloverMoveMotion motion) {
      String anchor = env.anchorOverride() != null ? env.anchorOverride() : layer.anchor();
      return positionAt(nm, layer, anchor, tick, env, motion, 0);
   }

   private static boolean still(double[] v) {
      return !(hypot(v[0], v[1], v[2]) > 1.0E-9);
   }

   private static boolean same(double[] p, double[] q) {
      return p == q || p != null && q != null && p[0] == q[0] && p[1] == q[1] && p[2] == q[2];
   }

   static double[] facingAt(CloverMoveDef nm, CloverMoveDef.Layer layer, double tick, CloverMoveCore.Env env, CloverMoveMotion motion, double[] pos) {
      String effectiveAnchor = env.anchorOverride() != null ? env.anchorOverride() : layer.anchor();
      if ("frame".equals(layer.orient())) {
         CloverMoveCore.Frame f = wornFrame(layer, effectiveAnchor, tick, env, motion);
         double dg = 180.0 / Math.PI;
         double s = Math.max(-1.0, Math.min(1.0, f.forward()[1]));
         return r6(
            Math.abs(s) < 0.9999999
               ? new double[]{StrictMath.atan2(-f.forward()[0], -f.forward()[2]) * dg, StrictMath.asin(s) * dg, StrictMath.atan2(f.right()[1], f.up()[1]) * dg}
               : new double[]{StrictMath.atan2(-f.right()[2], f.right()[0]) * dg, StrictMath.asin(s) * dg, 0.0}
         );
      } else {
         double[] d;
         if (env.authoritativeShower() && "path:wake".equals(layer.anchor()) && "path".equals(layer.orient())) {
            double yaw = env.aimYaw(tick);
            d = new double[]{-Math.sin(yaw), 0.0, -Math.cos(yaw)};
         } else if (layer.orient().startsWith("path:")) {
            d = anchorAt(nm, layer, layer.orient(), tick, env, motion, 0);
            if (d == null) {
               d = new double[3];
            }
         } else if ("path".equals(layer.orient())) {
            double lo = Math.min(tick, layer.start());
            d = tangent(nm, layer, tick, env, motion);

            for (int back = 1; still(d) && back <= 8 && tick - back >= lo; back++) {
               d = tangent(nm, layer, tick - back, env, motion);
            }

            double hi = tick - 8.0;
            double[] pHi = still(d) && hi > lo ? positionAt(nm, layer, hi, env, motion) : null;

            while (still(d) && hi > lo) {
               double a = Math.max(lo, hi - 8.0);
               double[] pa = positionAt(nm, layer, a, env, motion);
               if (!same(pa, pHi)) {
                  for (double t = hi - 1.0; t >= a && still(d); t--) {
                     d = tangent(nm, layer, t, env, motion);
                  }
               }

               hi = a;
               pHi = pa;
            }
         } else if ("target".equals(layer.orient())) {
            d = add3(env.anchor(CAST_ANCHORS.get("target"), tick), scale3(pos, -1.0));
         } else {
            d = scale3(env.frame(CAST_ANCHORS.getOrDefault(effectiveAnchor, effectiveAnchor), tick).up(), -1.0);
         }

         double len = hypot(d[0], d[1], d[2]);
         double[] u = len > 1.0E-9 ? scale3(d, 1.0 / len) : new double[]{0.0, 0.0, -1.0};
         return r6(
            new double[]{
               StrictMath.atan2(-u[0], -u[2]) * 180.0 / Math.PI,
               StrictMath.asin(Math.max(-1.0, Math.min(1.0, u[1]))) * 180.0 / Math.PI,
               sampleNum(layer.orientRoll(), tick, 0.0)
            }
         );
      }
   }

   private static double[] tangent(CloverMoveDef nm, CloverMoveDef.Layer layer, double t, CloverMoveCore.Env env, CloverMoveMotion motion) {
      double[] a = positionAt(nm, layer, t + 0.05, env, motion);
      double[] b = positionAt(nm, layer, t - 0.05, env, motion);
      if (a == null || b == null) {
         double[] c = positionAt(nm, layer, t, env, motion);
         if (a == null) {
            a = c;
         }

         if (b == null) {
            b = c;
         }
      }

      return a != null && b != null ? add3(a, scale3(b, -1.0)) : new double[]{0.0, 0.0, 0.0};
   }

   private static int clampFrame(double f, int n) {
      return (int)Math.max(0.0, Math.min((double)(n - 1), Math.floor(f + 1.0E-9)));
   }

   private static CloverMoveCore.FrameBlend frameBlend(CloverMoveDef.Layer layer, CloverMoveDef.Texture tex, double tick) {
      CloverMoveDef.Track track = layer.frames();
      Object value = sampleTrack(track, tick, 0.0);
      int from = 0;
      int count = 0;
      double raw;
      if (value instanceof CloverMoveDef.FrameSpec spec) {
         if (track.keyed() && spec.hasRange()) {
            double start = track.xs[0];

            for (double at : track.xs) {
               if (at <= tick) {
                  start = at;
               }
            }

            from = spec.from();
            count = spec.to() - from + 1;
            raw = from + Math.max(0.0, tick - start) * (spec.fps() != 0.0 ? spec.fps() : 20.0) / 20.0;
         } else {
            raw = (tick - layer.start()) / Math.max(1.0E-6, spec.ticksPerFrame() != 0.0 ? spec.ticksPerFrame() : 1.0);
            if (spec.loop()) {
               count = tex.frames();
            }
         }
      } else {
         raw = value instanceof Double number ? number : 0.0;
      }

      int frame = (int)Math.floor(raw + 1.0E-9);
      return new CloverMoveCore.FrameBlend(
         count == 0 ? clampFrame(frame, tex.frames()) : from + Math.floorMod(frame - from, count),
         count == 0 ? clampFrame(frame + 1, tex.frames()) : from + Math.floorMod(frame + 1 - from, count),
         round6(Math.max(0.0, raw - frame))
      );
   }

   static int frameAt(CloverMoveDef.Layer layer, CloverMoveDef.Texture tex, double tick) {
      CloverMoveDef.Track f = layer.frames();
      if (f != null && !f.keyed() && f.constant instanceof CloverMoveDef.FrameSpec c) {
         double tpf = c.ticksPerFrame() != 0.0 ? c.ticksPerFrame() : 1.0;
         double k = Math.floor((tick - layer.start()) / Math.max(1.0E-6, tpf) + 1.0E-9);
         return c.loop() ? (int)((k % tex.frames() + tex.frames()) % tex.frames()) : clampFrame(k, tex.frames());
      } else {
         Object v = sampleTrack(f, tick, 0.0);
         if (v instanceof CloverMoveDef.FrameSpec loop && loop.hasRange()) {
            double x = f.xs[0];

            for (int i = 0; i < f.xs.length; i++) {
               if (f.xs[i] <= tick) {
                  x = f.xs[i];
               }
            }

            double fps = loop.fps() != 0.0 ? loop.fps() : 20.0;
            double k = Math.floor(Math.max(0.0, tick - x) * fps / 20.0 + 1.0E-9);
            int n = loop.to() - loop.from() + 1;
            return clampFrame(loop.from() + k % n, tex.frames());
         } else {
            return clampFrame(v instanceof Double d ? d : Double.NaN, tex.frames());
         }
      }
   }

   private static CloverMoveCore.Looks looks(
      CloverMoveDef nm, double x, CloverMoveDef.PaletteTrack palette, CloverMoveDef.Track shift, CloverMoveDef.Track dissolve
   ) {
      CloverMoveCore.PaletteMix p = samplePalette(palette, nm.firstPalette(), x);
      return new CloverMoveCore.Looks(
         p.a(), p.b(), round6(p.mix()), (int)jsRound(sampleNum(shift, x, 0.0)), round6(Math.max(0.0, Math.min(1.0, sampleNum(dissolve, x, 0.0))))
      );
   }

   public static int spawnCount(CloverMoveDef.Layer layer, double k) {
      return spawnCount(layer, k, layer.end());
   }

   private static int spawnCount(CloverMoveDef.Layer layer, double k, double end) {
      int n = 0;

      for (CloverMoveDef.Burst b : layer.burst()) {
         if (jsRound(b.at() - layer.spawnPhase()) == k && (end >= layer.end() || b.at() < end)) {
            n += Math.min(512, b.count());
         }
      }

      k += layer.spawnPhase();
      if (layer.rate() > 0.0 && k >= layer.start() && k < end) {
         n += (int)(Math.floor((k + 1.0 - layer.start()) * layer.rate() + 1.0E-9) - Math.floor((k - layer.start()) * layer.rate() + 1.0E-9));
      }

      return n;
   }

   static double[] coneDir(double[] axis, double spread, double u, double v) {
      double[] a = norm(axis);
      double cosMax = StrictMath.cos(Math.min(180.0, spread) * Math.PI / 180.0);
      double z = 1.0 - u * (1.0 - cosMax);
      double r = Math.sqrt(Math.max(0.0, 1.0 - z * z));
      double phi = (Math.PI * 2) * v;
      double[] t = Math.abs(a[1]) < 0.99 ? norm(new double[]{a[2], 0.0, -a[0]}) : new double[]{1.0, 0.0, 0.0};
      double[] b = new double[]{a[1] * t[2] - a[2] * t[1], a[2] * t[0] - a[0] * t[2], a[0] * t[1] - a[1] * t[0]};
      double cp = StrictMath.cos(phi);
      double sp = StrictMath.sin(phi);
      double[] out = new double[3];

      for (int i = 0; i < 3; i++) {
         out[i] = t[i] * r * cp + b[i] * r * sp + a[i] * z;
      }

      return out;
   }

   private static CloverMoveCore.Offset spawnOffset(String type, double radius, double h0, double h1, double h2) {
      double ang = (Math.PI * 2) * h0;
      switch (type) {
         case "sphere": {
            double[] d = coneDir(new double[]{0.0, 1.0, 0.0}, 180.0, h1, h0);
            double k = radius * StrictMath.cbrt(h2);
            return new CloverMoveCore.Offset(scale3(d, k), d);
         }
         case "disc": {
            double k = radius * Math.sqrt(h1);
            double[] d = new double[]{StrictMath.cos(ang), 0.0, StrictMath.sin(ang)};
            return new CloverMoveCore.Offset(scale3(d, k), d);
         }
         case "ring": {
            double[] d = new double[]{StrictMath.cos(ang), 0.0, StrictMath.sin(ang)};
            return new CloverMoveCore.Offset(scale3(d, radius), d);
         }
         default:
            return new CloverMoveCore.Offset(new double[]{0.0, 0.0, 0.0}, coneDir(new double[]{0.0, 1.0, 0.0}, 180.0, h1, h0));
      }
   }

   static double[] stepTo(double[] p0, double[] v0, double gravity, double drag, double age, @Nullable double[] settle) {
      return stepTo(p0, v0, gravity, drag, age, settle, null);
   }

   private static double[] stepTo(
      double[] p0, double[] v0, double gravity, double drag, double age, @Nullable double[] settle, @Nullable CloverMoveCore.Env terrain
   ) {
      double[] p = (double[])p0.clone();
      double[] v = (double[])v0.clone();
      double whole = Math.floor(age);
      double[] prev = (double[])p.clone();

      for (int k = 0; k <= whole; k++) {
         prev = (double[])p.clone();
         if (k == whole) {
            break;
         }

         v[1] -= gravity;
         p[0] += v[0];
         p[1] += v[1];
         p[2] += v[2];
         double floor = settle == null ? Double.NaN : settle[0] + (terrain == null ? 0.0 : terrain.groundY(p[0], p[2], prev[1]));
         if (settle != null && p[1] < floor) {
            p[1] = floor;
            v[1] = 0.0;
            v[0] *= settle[1];
            v[2] *= settle[1];
         }

         v[0] *= 1.0 - drag;
         v[1] *= 1.0 - drag;
         v[2] *= 1.0 - drag;
      }

      double f = age - whole;
      if (f <= 0.0) {
         return prev;
      } else {
         double[] next = new double[]{p[0] + v[0], p[1] + v[1] - gravity, p[2] + v[2]};
         if (settle != null) {
            double floor = settle[0] + (terrain == null ? 0.0 : terrain.groundY(next[0], next[2], p[1]));
            if (next[1] < floor) {
               next[1] = floor;
            }
         }

         return new double[]{prev[0] + (next[0] - prev[0]) * f, prev[1] + (next[1] - prev[1]) * f, prev[2] + (next[2] - prev[2]) * f};
      }
   }

   public static List<CloverMoveCore.Particle> emitterParticles(
      CloverMoveDef nm, CloverMoveDef.Layer layer, double tick, CloverMoveCore.Env env, CloverMoveMotion motion
   ) {
      CloverMoveDef.Texture tex = nm.texture(layer.texture());
      List<CloverMoveCore.Particle> out = new ArrayList<>();
      SkillBuild skills = env.skills();
      double skillScale = skillScaleFactor(layer, skills);
      double extendedEnd = layer.end() + skillExtendTicks(layer, skills);
      double envEnd = env.emitterEnd(layer);
      double end = env.closeEnd(layer, envEnd == layer.end() ? extendedEnd : envEnd);
      double maxLife = Math.min(200.0, layer.lifetime() + layer.lifetimeJitter());
      double cap = Math.min(512.0, layer.max());
      double phase = layer.spawnPhase();
      double first = Math.max(Math.floor(layer.start() - phase), Math.ceil(tick - maxLife - phase));
      double lastBurst = Double.NEGATIVE_INFINITY;

      for (CloverMoveDef.Burst b : layer.burst()) {
         if (end >= layer.end() || b.at() < end) {
            lastBurst = Math.max(lastBurst, b.at());
         }
      }

      double last = Math.min(Math.floor(tick - phase + 1.0E-10), Math.max(Math.ceil(end - phase) - 1.0, jsRound(lastBurst - phase)));
      double onlyBirth = env.singleBirth();
      if (Double.isFinite(onlyBirth)) {
         first = Math.max(first, onlyBirth);
         last = Math.min(last, onlyBirth);
      }

      String shapeType = layer.shape().type();
      String anchorOverride = env.anchorOverride();
      List<CloverMoveDef.AnchorShare> anchors = anchorOverride != null ? null : layer.anchors();
      String baseAnchor = anchorOverride != null ? anchorOverride : layer.anchor();
      double[] baseVelocity = env.velocityOverride() != null ? env.velocityOverride() : layer.velocity();
      int subCount = anchors == null ? 1 : anchors.size();
      double[] shares = null;
      double shareSum = 0.0;
      if (anchors != null) {
         boolean any = false;

         for (CloverMoveDef.AnchorShare a : anchors) {
            if (!a.named() && a.share() != null) {
               any = true;
            }
         }

         if (any) {
            shares = new double[anchors.size()];

            for (int i = 0; i < shares.length; i++) {
               CloverMoveDef.AnchorShare ax = anchors.get(i);
               shares[i] = ax.named() ? 1.0 : (ax.share() != null ? ax.share() : 1.0);
               shareSum += shares[i];
            }
         }
      }

      double[][] now = new double[subCount][];
      int seed = env.emitterSeed(layer);
      double radiusScale = env.radiusScale(layer) * skillScale;

      for (double k = last; k >= first && out.size() < cap; k--) {
         int n = spawnCount(layer, k, end);
         double birth = k + phase;
         double seedTick = layer.seedPeriod() > 0 ? k % layer.seedPeriod() : k;
         CloverMoveCore.Rig[] rigs = new CloverMoveCore.Rig[subCount];

         for (int i = n - 1; i >= 0 && out.size() < cap; i--) {
            int bx = (int)(seedTick * 1024.0 + i);
            double life = Math.min(200.0, Math.max(1.0, jsRound(layer.lifetime() + layer.lifetimeJitter() * (2.0 * hash01(seed, bx, 1) - 1.0))));
            double age = tick - birth;
            if (!(age < 0.0) && !(age >= life)) {
               double u = age / life;
               int ai = 0;
               if (shares != null) {
                  double r = hash01(seed, bx, 10) * shareSum;

                  while (ai < shares.length - 1 && r >= shares[ai]) {
                     r -= shares[ai++];
                  }
               } else if (subCount > 1) {
                  ai = (int)(((Math.floor((k - layer.start()) * layer.rate() + 1.0E-9) + i) % subCount + subCount) % subCount);
               }

               String subAnchor = anchors == null ? baseAnchor : anchors.get(ai).anchor();
               if (rigs[ai] == null) {
                  double[] base = positionAt(nm, layer, subAnchor, birth, env, motion, 0);
                  double[] prev = layer.inherit() != 0.0 && base != null ? positionAt(nm, layer, subAnchor, birth - 1.0, env, motion, 0) : null;
                  rigs[ai] = base == null
                     ? CloverMoveCore.Rig.HIDDEN
                     : new CloverMoveCore.Rig(
                        base,
                        shapeType.equals("rim") ? env.bookRim(k) : null,
                        layer.inherit() != 0.0 ? (prev != null ? add3(base, scale3(prev, -1.0)) : new double[]{0.0, 0.0, 0.0}) : null
                     );
               }

               CloverMoveCore.Rig rig = rigs[ai];
               if (rig != CloverMoveCore.Rig.HIDDEN) {
                  double[] base = rig.base();
                  CloverMoveCore.Offset off;
                  if (shapeType.equals("rim")) {
                     double[][] pts = rig.rim();
                     off = new CloverMoveCore.Offset(
                        pts.length > 0 ? add3(pts[(int)Math.floor(hash01(seed, bx, 2) * pts.length)], scale3(base, -1.0)) : new double[]{0.0, 0.0, 0.0},
                        new double[]{0.0, 1.0, 0.0}
                     );
                  } else if (shapeType.equals("path")) {
                     double back = hash01(seed, bx, 2) * layer.shape().lag();
                     double[] q = positionAt(nm, layer, subAnchor, k - back, env, motion, 0);
                     off = new CloverMoveCore.Offset(add3(q != null ? q : base, scale3(base, -1.0)), new double[]{0.0, 1.0, 0.0});
                  } else {
                     double radius = sampleNum(layer.shape().radius(), k, 0.0) * radiusScale;
                     if (Double.isNaN(radius)) {
                        radius = 0.0;
                     }

                     double angle = layer.shape().even() ? (i + hash01(seed, (int)seedTick, 13)) / n : hash01(seed, bx, 2);
                     off = spawnOffset(shapeType, radius, angle, hash01(seed, bx, 3), hash01(seed, bx, 4));
                  }

                  double speed = layer.speed() * (1.0 + layer.speedJitter() * (2.0 * hash01(seed, bx, 5) - 1.0));
                  double[] dir = layer.radial() ? off.out() : coneDir(layer.direction(), layer.spread(), hash01(seed, bx, 6), hash01(seed, bx, 7));
                  double[] v0 = add3(baseVelocity, scale3(dir, speed));
                  if (layer.inherit() != 0.0) {
                     v0 = add3(v0, scale3(rig.vel(), layer.inherit()));
                  }

                  if (layer.tangential() != 0.0) {
                     double t = hypot(off.at()[0], off.at()[2]);
                     if (t > 1.0E-9) {
                        v0 = add3(v0, new double[]{off.at()[2] / t * layer.tangential(), 0.0, -off.at()[0] / t * layer.tangential()});
                     }
                  }

                  double[] birthPosition = add3(base, off.at());
                  CloverMoveCore.Env terrain = layer.settle() != null && env.settleOnTerrain() ? env : null;
                  double[] pos = stepTo(birthPosition, v0, layer.gravity(), layer.drag(), age, layer.settle(), terrain);
                  if (layer.local()) {
                     if (now[ai] == null) {
                        double[] at = positionAt(nm, layer, subAnchor, tick, env, motion, 0);
                        now[ai] = at != null ? at : base;
                     }

                     pos = add3(pos, add3(now[ai], scale3(base, -1.0)));
                  }

                  double[] sz = layer.size();
                  double size = sz == null ? tex.frameW() : (sz.length == 2 ? sz[0] + hash01(seed, bx, 8) * (sz[1] - sz[0]) : sz[0]);
                  int sizePx = (int)Math.max(1.0, jsRound(sampleNum(layer.sizeOverAge(), u, size)));
                  int frame = clampFrame(layer.frameOverAge() != null ? sampleNum(layer.frameOverAge(), u, 0.0) : u * tex.frames(), tex.frames());
                  if (layer.frameVariant() > 1) {
                     frame = (int)((frame + Math.floor(hash01(seed, bx, 11) * layer.frameVariant())) % tex.frames());
                  }

                  CloverMoveCore.Looks look = looks(
                     nm,
                     u,
                     layer.paletteOverAge() != null ? layer.paletteOverAge() : layer.palette(),
                     layer.shiftOverAge() != null ? layer.shiftOverAge() : layer.shift(),
                     layer.dissolveOverAge() != null ? layer.dissolveOverAge() : layer.dissolve()
                  );
                  out.add(
                     new CloverMoveCore.Particle(
                        r6(pos),
                        sizePx,
                        frame,
                        look.palA(),
                        look.palB(),
                        look.mix(),
                        look.shift(),
                        look.dissolve(),
                        (int)(hash32(seed, bx, 9) & 65535L),
                        round6(age),
                        (int)life,
                        layer.rotate90() ? (int)(hash32(seed, bx, 12) & 7L) : -1,
                        layer.align() > 0.0 ? flightSpan(layer, birthPosition, v0, age, terrain) : null
                     )
                  );
               }
            }
         }
      }

      return out;
   }

   private static double[] flightSpan(CloverMoveDef.Layer layer, double[] start, double[] velocity, double age, @Nullable CloverMoveCore.Env terrain) {
      double a = Math.max(0.0, age - 0.25);
      double[] from = stepTo(start, velocity, layer.gravity(), layer.drag(), a, layer.settle(), terrain);
      double[] to = stepTo(start, velocity, layer.gravity(), layer.drag(), a + 0.25, layer.settle(), terrain);

      for (int i = 0; i < 3; i++) {
         to[i] -= from[i];
      }

      for (double[] direction : new double[][]{to, velocity, layer.direction()}) {
         if (direction != null) {
            double length = hypot(direction);
            if (length > 1.0E-9) {
               return r6(scale3(scale3(direction, 1.0 / length), layer.align()));
            }
         }
      }

      return r6(new double[]{0.0, layer.align(), 0.0});
   }

   public static CloverMoveCore.State evaluate(CloverMoveDef nm, double tick, CloverMoveCore.Env env, CloverMoveMotion motion) {
      return evaluate(nm, tick, env, motion, null);
   }

   public static CloverMoveCore.State evaluate(
      CloverMoveDef nm, double tick, CloverMoveCore.Env env, CloverMoveMotion motion, Predicate<CloverMoveDef.Layer> only
   ) {
      if (nm.json().has("truthArea")) {
         return soloTruth(nm, round6(tick), env, motion, only);
      } else {
         int live = 0;
         List<CloverMoveCore.LayerState> layers = new ArrayList<>(nm.layers().size());

         for (CloverMoveDef.Layer layer : nm.layers()) {
            if (only != null && !only.test(layer)) {
               layers.add(CloverMoveCore.LayerState.hidden(layer));
            } else if (!layer.activeFor(env.skills())) {
               layers.add(CloverMoveCore.LayerState.hidden(layer));
            } else {
               CloverMoveCore.LayerState state = layer.kit() != null && "hide".equals(layer.kit().get("fallback").getAsString())
                  ? CloverMoveCore.LayerState.hidden(layer)
                  : evaluateLayer(nm, layer, tick, env, motion, 2048 - live);
               live += state.count();
               layers.add(state);
            }
         }

         return new CloverMoveCore.State(round6(tick), List.copyOf(layers), live);
      }
   }

   private static CloverMoveCore.State soloTruth(
      CloverMoveDef def, double now, final CloverMoveCore.Env env, CloverMoveMotion motion, Predicate<CloverMoveDef.Layer> only
   ) {
      CloverTruthAreaMotion area = new CloverTruthAreaMotion(def);
      final CloverMoveCore.Frame center = env.frame("target_feet", Math.min(now, area.lockTick));
      CloverTruthAreaMotion.Sprout sprout = new CloverTruthAreaMotion.Sprout(area.bindTick, area.releaseTick, area.bloomTick, Double.NaN, Double.NaN);
      boolean rooted = now >= area.bindTick;
      CloverTruthAreaMotion.Border border = area.border(rooted ? area.releaseTick : area.bindTick, rooted ? List.of(sprout) : List.of());
      CloverMoveCore.Env planted = new CloverMoveCore.Env() {
         @Override
         public CloverMoveCore.Frame frame(String name, double t) {
            if (!name.startsWith("target_")) {
               return env.frame(name, t);
            } else {
               double[] position = (double[])center.at().clone();
               double var10002 = position[1];

               position[1] = var10002 + switch (name) {
                  case "target_head" -> 1.75;
                  case "target_chest" -> 1.2;
                  default -> 0.0;
               };
               return new CloverMoveCore.Frame(position, center.right(), center.up(), center.forward());
            }
         }

         @Override
         public long castSeed() {
            return env.castSeed();
         }

         @Override
         public double[][] bookRim(double t) {
            return env.bookRim(t);
         }

         @Override
         public SkillBuild skills() {
            return env.skills();
         }
      };
      int live = 0;
      List<CloverMoveCore.LayerState> layers = new ArrayList<>(def.layers().size());

      for (CloverMoveDef.Layer layer : def.layers()) {
         if (!layer.activeFor(env.skills())) {
            layers.add(CloverMoveCore.LayerState.hidden(layer));
         } else {
            boolean field = area.isField(layer.id());
            double clock = field ? now : area.bodyTick(sprout, now);
            JsonObject kit = layer.kit();
            if (kit != null && kit.has("from")) {
               String var22 = kit.get("from").getAsString();

               double event = switch (var22) {
                  case "truth.startTick" -> area.tellTick;
                  case "truth.bloomTick" -> area.bloomTick;
                  default -> Double.NaN;
               };
               clock = now >= event ? layer.start() + now - event : Double.NaN;
            }

            boolean visible = (only == null || only.test(layer)) && (field || rooted) && Double.isFinite(clock) && (kit == null || !kit.has("each"));
            CloverMoveCore.LayerState state = visible ? evaluateLayer(def, layer, clock, planted, motion, 2048 - live) : null;
            if (field && state != null) {
               state = area.borderLayer(state, now, now, border);
            }

            if (state == null) {
               state = CloverMoveCore.LayerState.hidden(layer);
            }

            layers.add(state);
            live += state.count();
         }
      }

      return new CloverMoveCore.State(now, List.copyOf(layers), live);
   }

   public static double skillScaleFactor(CloverMoveDef.Layer layer, @Nullable SkillBuild skills) {
      CloverMoveDef.SkillScale ss = layer.skillScale();
      if (ss != null && skills != null && !skills.isEmpty()) {
         double sum = 0.0;

         for (CloverMoveDef.HookRef ref : ss.add()) {
            sum += skills.param(ref.hook(), ref.key());
         }

         return sum == 0.0 ? 1.0 : Math.max(0.0, (ss.base() + sum) / ss.base());
      } else {
         return 1.0;
      }
   }

   public static int skillExtendTicks(CloverMoveDef.Layer layer, @Nullable SkillBuild skills) {
      List<CloverMoveDef.HookRef> ext = layer.skillExtend();
      if (!ext.isEmpty() && skills != null && !skills.isEmpty()) {
         double sum = 0.0;

         for (CloverMoveDef.HookRef ref : ext) {
            sum += skills.param(ref.hook(), ref.key()) * ("s".equals(ref.unit()) ? 20.0 : 1.0);
         }

         return (int)Math.floor(sum + 1.0E-9);
      } else {
         return 0;
      }
   }

   public static CloverMoveCore.LayerState evaluateLayer(
      CloverMoveDef nm, CloverMoveDef.Layer layer, double tick, CloverMoveCore.Env env, CloverMoveMotion motion, int room
   ) {
      SkillBuild skills = env.skills();
      if (!layer.activeFor(skills)) {
         return CloverMoveCore.LayerState.hidden(layer);
      } else if (layer.isSkillCueLayer() && "hide".equals(layer.kitSpec().fallback()) && env.kitInstance() == null) {
         return CloverMoveCore.LayerState.hidden(layer);
      } else if (layer.isEmitter()) {
         List<CloverMoveCore.Particle> particles = (List<CloverMoveCore.Particle>)(tick >= layer.start()
            ? emitterParticles(nm, layer, tick, env, motion)
            : new ArrayList<>());
         if (particles.size() > room) {
            particles = particles.subList(0, room);
         }

         return new CloverMoveCore.LayerState(
            layer.id(),
            layer.kind(),
            layer.texture(),
            !particles.isEmpty(),
            null,
            0,
            null,
            null,
            0.0,
            0,
            0.0,
            null,
            null,
            Double.NaN,
            null,
            0.0,
            null,
            null,
            0.0,
            particles.size(),
            List.copyOf(particles),
            null,
            0.0,
            null,
            0.0,
            null,
            0.0,
            null,
            layer.recipientEyeFade()
         );
      } else {
         double effectiveEnd = env.closeEnd(layer, layer.end() + skillExtendTicks(layer, skills));
         boolean visible = tick >= layer.start() && tick < effectiveEnd;
         if (!visible) {
            return CloverMoveCore.LayerState.hidden(layer);
         } else if (layer.kind().equals("bookAura")) {
            return new CloverMoveCore.LayerState(
               layer.id(),
               layer.kind(),
               layer.texture(),
               true,
               null,
               0,
               null,
               null,
               0.0,
               0,
               0.0,
               null,
               null,
               Double.NaN,
               null,
               0.0,
               null,
               null,
               0.0,
               0,
               null,
               null,
               0.0,
               null,
               0.0,
               layer.element(),
               round6(sampleNum(layer.strength(), tick, 1.0)),
               null,
               0.0
            );
         } else {
            double[] pos = positionAt(nm, layer, tick, env, motion);
            if (pos == null) {
               return CloverMoveCore.LayerState.hidden(layer);
            } else if (layer.kind().equals("screen")) {
               Object mode = sampleTrack(layer.mode(), tick, "flash");
               return new CloverMoveCore.LayerState(
                  layer.id(),
                  layer.kind(),
                  layer.texture(),
                  true,
                  r6(pos),
                  0,
                  null,
                  null,
                  0.0,
                  0,
                  0.0,
                  null,
                  null,
                  Double.NaN,
                  null,
                  0.0,
                  null,
                  null,
                  0.0,
                  0,
                  null,
                  (String)mode,
                  round6(Math.max(0.0, Math.min(1.0, sampleNum(layer.intensity(), tick, 1.0)))),
                  (double[])layer.falloff().clone(),
                  layer.rays(),
                  null,
                  0.0,
                  null,
                  0.0
               );
            } else {
               CloverMoveDef.Texture tex = nm.texture(layer.texture());
               double[] outPos = r6(pos);
               CloverMoveCore.FrameBlend blend = layer.smooth() ? frameBlend(layer, tex, tick) : null;
               int frame = blend == null ? frameAt(layer, tex, tick) : blend.frame();
               CloverMoveCore.Looks look = looks(nm, tick, layer.palette(), layer.shift(), layer.dissolve());
               double dissolve = look.dissolve();
               double scaleFactor = skillScaleFactor(layer, skills);
               double[] sizePx = null;
               double[] span = null;
               double[] rotation = null;
               double[] facing = null;
               double revealed = Double.NaN;
               double scale = 0.0;
               double clipTime = 0.0;
               double recipientEyeFade = layer.recipientEyeFade();
               String clip = null;
               if (layer.kind().equals("sprite")) {
                  sizePx = layer.size() != null ? (double[])layer.size().clone() : new double[]{tex.frameW(), tex.frameH()};
                  if (scaleFactor != 1.0) {
                     sizePx[0] = round6(sizePx[0] * scaleFactor);
                     sizePx[1] = round6(sizePx[1] * scaleFactor);
                  }

                  if (layer.span() != null) {
                     CloverMoveMotion.Context spanCtx = context(nm, layer, env);
                     if (layer.hiltClip()) {
                        double hc = env.hiltClip(layer, tick - layer.start());
                        if (Double.isFinite(hc)) {
                           JsonObject merged = layer.params().json().deepCopy();
                           merged.addProperty("clip", Math.clamp(hc, 0.0, 1.0));
                           spanCtx = new CloverMoveMotion.Context(layer.start(), layer.end(), nm, new CloverMoveDef.Params(merged), env, layer.index());
                        }
                     }

                     CloverMoveMotion.Span s = motion.span(layer.span(), tick - layer.start(), spanCtx);
                     double[] tail = s.tail();
                     double[] tip = s.tip();
                     span = r6(new double[]{tip[0] - tail[0], tip[1] - tail[1], tip[2] - tail[2]});
                     outPos = r6(new double[]{pos[0] + (tail[0] + tip[0]) / 2.0, pos[1] + (tail[1] + tip[1]) / 2.0, pos[2] + (tail[2] + tip[2]) / 2.0});
                     if (!Double.isNaN(s.revealed())) {
                        revealed = round6(Math.min(1.0, Math.max(0.0, s.revealed())));
                     }
                  }
               } else {
                  double local = tick - layer.start();
                  double[] rot = layer.rotation();
                  double[] spin = layer.spin();
                  rotation = r6(new double[]{rot[0] + spin[0] * local, rot[1] + spin[1] * local, rot[2] + spin[2] * local});
                  if (layer.lookPath() != null) {
                     CloverMoveMotion.Look lp = motion.look(layer.lookPath(), local, context(nm, layer, env));
                     if (lp == null || lp.frame() == null && lp.dissolve() == null) {
                        throw new IllegalStateException("layer " + layer.id() + ": lookPath " + layer.lookPath() + " must return a frame or dissolve");
                     }

                     if (lp.frame() != null) {
                        int lf = lp.frame();
                        if (lf < 0 || lf >= tex.frames()) {
                           throw new IllegalStateException("layer " + layer.id() + ": lookPath frame out of range: " + lf);
                        }

                        frame = lf;
                        if (layer.smooth()) {
                           blend = new CloverMoveCore.FrameBlend(lf, lf, 0.0);
                        }
                     }

                     if (lp.dissolve() != null) {
                        double ld = lp.dissolve();
                        if (!Double.isFinite(ld) || ld < 0.0 || ld > 1.0) {
                           throw new IllegalStateException("layer " + layer.id() + ": lookPath dissolve out of range: " + ld);
                        }

                        dissolve = round6(ld);
                     }
                  }

                  scale = layer.scale().keyed() ? round6(sampleNum(layer.scale(), tick, 1.0)) : sampleNum(layer.scale(), tick, 1.0);
                  if (scaleFactor != 1.0) {
                     scale = round6(scale * scaleFactor);
                  }

                  if (layer.scalePath() != null) {
                     scale = round6(scale * motion.scale(layer.scalePath(), local, context(nm, layer, env)));
                     if (!(scale > 0.0)) {
                        return CloverMoveCore.LayerState.hidden(layer);
                     }
                  }

                  double scaleMultiplier = env.modelScale(layer, tick);
                  if (scaleMultiplier <= 0.0) {
                     return CloverMoveCore.LayerState.hidden(layer);
                  }

                  scale *= scaleMultiplier;
                  if (layer.orient() != null) {
                     facing = facingAt(nm, layer, tick, env, motion, pos);
                  }

                  String cClip = layer.clip();
                  double cAt = layer.clipStart() != null ? layer.clipStart() : layer.start();
                  if (layer.clips() != null) {
                     cClip = layer.clips().get(0).clip();
                     cAt = layer.clips().get(0).at();

                     for (CloverMoveDef.ClipAt e : layer.clips()) {
                        if (e.at() <= tick) {
                           cClip = e.clip();
                           cAt = e.at();
                        }
                     }
                  }

                  if (cClip != null && layer.animation() != null && env.kitInstance() != null) {
                     String cueClip = env.kitInstance().text("clip", "");
                     if (!cueClip.isEmpty() && (cueClip.equals(cClip) || cueClip.startsWith(cClip + "_"))) {
                        cClip = cueClip;
                     }
                  }

                  CloverMoveDef.SkillClip variant = layer.skillClip();
                  boolean useVariant = variant != null && cClip != null && cClip.equals(layer.clip()) && skills != null && skills.active(variant.skill());
                  clip = useVariant ? variant.clip() : cClip;
                  if (useVariant && variant.recipientEyeFade() > 0.0) {
                     recipientEyeFade = variant.recipientEyeFade();
                  }

                  double priorTicks = env.kitInstance() == null ? 0.0 : Math.max(0.0, env.kitInstance().number("clipAgeTicks", 0.0));
                  clipTime = round6(Math.max(0.0, tick - cAt + priorTicks) / 20.0);
               }

               return new CloverMoveCore.LayerState(
                  layer.id(),
                  layer.kind(),
                  layer.texture(),
                  true,
                  outPos,
                  frame,
                  look.palA(),
                  look.palB(),
                  look.mix(),
                  look.shift(),
                  dissolve,
                  sizePx,
                  span,
                  revealed,
                  rotation,
                  scale,
                  facing,
                  clip,
                  clipTime,
                  0,
                  null,
                  null,
                  0.0,
                  null,
                  0.0,
                  null,
                  0.0,
                  blend,
                  recipientEyeFade
               );
            }
         }
      }
   }

   public static double screenWeight(CloverMoveCore.LayerState state, double distance, double scale) {
      double near = state.falloff()[0];
      double far = state.falloff()[1];
      double k = Math.max(0.0, Math.min(1.0, (distance - near) / Math.max(1.0E-6, far - near)));
      return Math.max(0.0, Math.min(1.0, state.intensity() * (1.0 - k * k * (3.0 - 2.0 * k)) * scale));
   }

   public interface Env {
      CloverMoveCore.Frame frame(String var1, double var2);

      default double[] anchor(String rigName, double tick) {
         return this.frame(rigName, tick).at();
      }

      double[][] bookRim(double var1);

      long castSeed();

      default double targetDistance(double authored) {
         return authored;
      }

      default double feetY() {
         return 0.0;
      }

      default double hawkLiftCorrection(double tick) {
         return 0.0;
      }

      default double[] casterAt(double tick) {
         return new double[]{0.0, this.feetY(), 0.0};
      }

      default double aimYaw(double tick) {
         return 0.0;
      }

      default double aimDistance(double tick, double authored) {
         return this.targetDistance(authored);
      }

      default double[] aimPoint(double tick) {
         return this.anchor("target_chest", tick);
      }

      default YunoWindBladesMotion.Shot showerShot(int knife) {
         return null;
      }

      default int showerImpactKnife() {
         return -1;
      }

      default double showerClock(double tick) {
         return tick;
      }

      default double singleBirth() {
         return Double.NaN;
      }

      default double[] formingOrigin(int knife, double born, double[] point) {
         return point;
      }

      default boolean authoritativeShower() {
         return false;
      }

      default YunoWindBladesMotion.Knife[] showerCache() {
         return null;
      }

      default YunoCrescentKamaitachiMotion.Shot crescentShot(int n) {
         return null;
      }

      default YunoCrescentKamaitachiMotion.Slash[] crescentCache() {
         return null;
      }

      default double reachScale() {
         return 1.0;
      }

      default int emitterSeed(CloverMoveDef.Layer layer) {
         return (int)layer.seed();
      }

      default double modelScale(CloverMoveDef.Layer layer, double tick) {
         return 1.0;
      }

      default double[] worldAnchor(CloverMoveDef.Layer layer) {
         return new double[]{0.0, this.feetY(), 0.0};
      }

      default double radiusScale(CloverMoveDef.Layer layer) {
         return 1.0;
      }

      default double emitterEnd(CloverMoveDef.Layer layer) {
         return layer.end();
      }

      default double vineFloor(double x, double y, double z) {
         return 0.0;
      }

      default double guideDistance(double[] target) {
         return CloverMoveCore.hypot(target[0] - 0.6, target[2] + 2.1);
      }

      default double standY(double feetY) {
         return feetY;
      }

      default boolean firstPerson() {
         return false;
      }

      @Nullable
      default double[] lockedLanding() {
         return null;
      }

      @Nullable
      default double[] waveFoot(int tick) {
         return (double[])this.anchor("target_feet", tick).clone();
      }

      default double plantedGroundY(double x, double z, double stage) {
         return stage;
      }

      default double groundY(double x, double z, double feetY) {
         return Math.min(0.0, feetY);
      }

      default boolean settleOnTerrain() {
         return false;
      }

      @Nullable
      default double[][] terrain(double dx, double dz) {
         return null;
      }

      default SkillBuild skills() {
         return SkillBuild.EMPTY;
      }

      @Nullable
      default SkillCueState kitInstance() {
         return null;
      }

      @Nullable
      default CloverMoveCore.Frame recipientFrame(String name, double tick) {
         return null;
      }

      @Nullable
      default double[] trackedFeet(int entityId) {
         return null;
      }

      @Nullable
      default double[] viewerEye() {
         return null;
      }

      @Nullable
      default String viewerId() {
         return null;
      }

      @Nullable
      default Boolean bound() {
         return null;
      }

      @Nullable
      default double[] boundFeet() {
         return null;
      }

      default boolean isRecipientEyes() {
         return false;
      }

      @Nullable
      default String anchorOverride() {
         return null;
      }

      @Nullable
      default double[] offsetOverride() {
         return null;
      }

      @Nullable
      default double[] velocityOverride() {
         return null;
      }

      default double closeEnd(CloverMoveDef.Layer layer, double extendedEnd) {
         return extendedEnd;
      }

      default double hiltClip(CloverMoveDef.Layer layer, double localTick) {
         return Double.NaN;
      }
   }

   public record Frame(double[] at, double[] right, double[] up, double[] forward) {
      public CloverMoveCore.Frame copy() {
         return new CloverMoveCore.Frame((double[])this.at.clone(), (double[])this.right.clone(), (double[])this.up.clone(), (double[])this.forward.clone());
      }
   }

   public record FrameBlend(int frame, int nextFrame, double amount) {
   }

   public record LayerState(
      String id,
      String kind,
      String texture,
      boolean visible,
      double[] pos,
      int frame,
      String palA,
      String palB,
      double mix,
      int shift,
      double dissolve,
      double[] sizePx,
      double[] span,
      double revealed,
      double[] rotation,
      double scale,
      double[] facing,
      String clip,
      double clipTime,
      int count,
      List<CloverMoveCore.Particle> particles,
      String mode,
      double intensity,
      double[] falloff,
      double rays,
      String element,
      double strength,
      CloverMoveCore.FrameBlend blend,
      double recipientEyeFade
   ) {
      private static final int HIDDEN_MASK = 2047;
      private static final AtomicReferenceArray<CloverMoveCore.LayerState.HiddenEntry> HIDDEN_CACHE = new AtomicReferenceArray<>(2048);

      public LayerState(
         String id,
         String kind,
         String texture,
         boolean visible,
         double[] pos,
         int frame,
         String palA,
         String palB,
         double mix,
         int shift,
         double dissolve,
         double[] sizePx,
         double[] span,
         double revealed,
         double[] rotation,
         double scale,
         double[] facing,
         String clip,
         double clipTime,
         int count,
         List<CloverMoveCore.Particle> particles,
         String mode,
         double intensity,
         double[] falloff,
         double rays,
         String element,
         double strength,
         CloverMoveCore.FrameBlend blend
      ) {
         this(
            id,
            kind,
            texture,
            visible,
            pos,
            frame,
            palA,
            palB,
            mix,
            shift,
            dissolve,
            sizePx,
            span,
            revealed,
            rotation,
            scale,
            facing,
            clip,
            clipTime,
            count,
            particles,
            mode,
            intensity,
            falloff,
            rays,
            element,
            strength,
            blend,
            0.0
         );
      }

      public static CloverMoveCore.LayerState hidden(CloverMoveDef.Layer l) {
         int slot = System.identityHashCode(l) & 2047;
         CloverMoveCore.LayerState.HiddenEntry e = HIDDEN_CACHE.getAcquire(slot);
         if (e != null && e.layer == l) {
            return e.state;
         } else {
            CloverMoveCore.LayerState s = new CloverMoveCore.LayerState(
               l.id(),
               l.kind(),
               l.texture(),
               false,
               null,
               0,
               null,
               null,
               0.0,
               0,
               0.0,
               null,
               null,
               Double.NaN,
               null,
               0.0,
               null,
               null,
               0.0,
               0,
               l.isEmitter() ? List.of() : null,
               null,
               0.0,
               null,
               0.0,
               null,
               0.0,
               null,
               0.0
            );
            HIDDEN_CACHE.setRelease(slot, new CloverMoveCore.LayerState.HiddenEntry(l, s));
            return s;
         }
      }

      public CloverMoveCore.LayerState withFacing(double[] newFacing) {
         return new CloverMoveCore.LayerState(
            this.id,
            this.kind,
            this.texture,
            this.visible,
            this.pos,
            this.frame,
            this.palA,
            this.palB,
            this.mix,
            this.shift,
            this.dissolve,
            this.sizePx,
            this.span,
            this.revealed,
            this.rotation,
            this.scale,
            newFacing,
            this.clip,
            this.clipTime,
            this.count,
            this.particles,
            this.mode,
            this.intensity,
            this.falloff,
            this.rays,
            this.element,
            this.strength,
            this.blend,
            this.recipientEyeFade
         );
      }

      private record HiddenEntry(CloverMoveDef.Layer layer, CloverMoveCore.LayerState state) {
      }
   }

   private record Looks(String palA, String palB, double mix, int shift, double dissolve) {
   }

   private record Offset(double[] at, double[] out) {
   }

   public record PaletteMix(String a, String b, double mix) {
   }

   public record Particle(
      double[] pos,
      int sizePx,
      int frame,
      String palA,
      String palB,
      double mix,
      int shift,
      double dissolve,
      int seed,
      double age,
      int life,
      int rot,
      @Nullable double[] span
   ) {
   }

   private record Rig(double[] base, double[][] rim, double[] vel) {
      static final CloverMoveCore.Rig HIDDEN = new CloverMoveCore.Rig(null, null, null);
   }

   public record State(double tick, List<CloverMoveCore.LayerState> layers, int live) {
   }
}
