package com.blockclover.client.ui.hud;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.UiJson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Arrays;

public final class LowHealthRules {
   private static final JsonObject FX = UiJson.load("low_health.json");
   private static final CloverUiThemes.Palette HUD = CloverUiThemes.hud();
   static final double CURVE = FX.get("curve").getAsDouble();
   static final double FOLLOW = FX.get("follow").getAsDouble();
   static final double ATTACK = FX.get("attack").getAsDouble();
   static final double DECAY = FX.get("decay").getAsDouble();
   static final double PERIOD_0 = FX.getAsJsonArray("period").get(0).getAsDouble();
   static final double PERIOD_1 = FX.getAsJsonArray("period").get(1).getAsDouble();
   static final double STEADY = FX.get("steady").getAsDouble();
   private static final int NOISE_CELL = FX.getAsJsonObject("noise").get("cell").getAsInt();
   private static final int NOISE_SEED = FX.getAsJsonObject("noise").get("seed").getAsInt();
   private static final double SURGE_RISE = FX.getAsJsonObject("surge").get("rise").getAsDouble();
   private static final double SURGE_FALL = FX.getAsJsonObject("surge").get("fall").getAsDouble();
   private static final double SURGE_ALPHA = FX.getAsJsonObject("surge").get("alpha").getAsDouble();
   private static final double RISE = HUD.num("pulse.low.rise");
   private static final double FALL = HUD.num("pulse.low.fall");
   private static final double DUB = HUD.num("pulse.low.dub");
   private static final double DUB_AT = HUD.num("pulse.low.dubAt");
   public static final LowHealthRules.Veil RIM = LowHealthRules.Veil.of("rim");
   public static final LowHealthRules.Veil DEEP = LowHealthRules.Veil.of("deep");
   public static final LowHealthRules.Veil FAR = LowHealthRules.Veil.of("far");

   private LowHealthRules() {
   }

   private static double num(JsonObject o, String key) {
      return o.get(key).getAsDouble();
   }

   private static double clamp01(double x) {
      return x < 0.0 ? 0.0 : (x > 1.0 ? 1.0 : x);
   }

   public static boolean low(double health, double maxHealth) {
      return health <= HudVitalsRules.LOW_HEALTH * maxHealth;
   }

   public static double intensity(double frac, double last) {
      double low = HudVitalsRules.LOW_HEALTH;
      return Math.pow(clamp01((low - frac) / (low - Math.min(last, low / 2.0))), CURVE);
   }

   public static double period(double k) {
      return PERIOD_0 + (PERIOD_1 - PERIOD_0) * HudVitalsRules.ease(k);
   }

   public static double beat(double u) {
      return Math.max(HudVitalsRules.kick(u, RISE, FALL), DUB * HudVitalsRules.kick(u - DUB_AT, RISE, FALL));
   }

   public static void step(LowHealthRules.State s, double dt, double t, boolean on, double health, double frac) {
      if (on) {
         double target = intensity(frac, health > 0.0 ? frac / health : 0.0);
         s.k = s.env <= 0.0 ? target : target + (s.k - target) * Math.exp(-dt / FOLLOW);
         if (s.env > 0.0 && health < s.health - 0.001) {
            s.hitAt = t;
         }

         s.health = health;
      } else {
         s.health = Double.POSITIVE_INFINITY;
      }

      s.env = on ? Math.min(1.0, s.env + dt / ATTACK) : Math.max(0.0, s.env - dt / DECAY);
      double period = period(s.k);
      s.u = !(s.env > 0.0) && !on ? t % PERIOD_0 : s.u + dt;

      while (s.u >= period) {
         s.u -= period;
      }
   }

   public static void draws(LowHealthRules.State s, double t, double motion, double flash) {
      double env = HudVitalsRules.ease(s.env);
      double b = motion * beat(s.u) + (1.0 - motion) * STEADY;
      double surge = motion * flash * SURGE_ALPHA * HudVitalsRules.kick(t - s.hitAt, SURGE_RISE, SURGE_FALL);
      s.rim = veil(RIM, env, s.k, b, surge);
      s.deep = veil(DEEP, env, s.k, b, surge);
      s.far = veil(FAR, env, s.k, b, surge);
   }

   private static double veil(LowHealthRules.Veil l, double env, double k, double b, double surge) {
      return env * Math.min(1.0, (l.alpha0 + (l.alpha1 - l.alpha0) * k) * (1.0 - l.beat * (1.0 - b)) + l.surge * surge);
   }

   private static double noise(int x, int y) {
      double fx = (double)x / NOISE_CELL;
      double fy = (double)y / NOISE_CELL;
      int ix = (int)Math.floor(fx);
      int iy = (int)Math.floor(fy);
      double ux = HudVitalsRules.ease(fx - ix);
      double uy = HudVitalsRules.ease(fy - iy);
      double a = CloverTexelSurface.hash01(ix, iy, NOISE_SEED);
      double b = CloverTexelSurface.hash01(ix + 1, iy, NOISE_SEED);
      double c = CloverTexelSurface.hash01(ix, iy + 1, NOISE_SEED);
      double d = CloverTexelSurface.hash01(ix + 1, iy + 1, NOISE_SEED);
      return a + (b - a) * ux + (c - a) * uy + (a - b - c + d) * ux * uy;
   }

   public static int grid(int px, int t) {
      return (px + t - 1) / t;
   }

   public static void paintVeil(int cols, int rows, LowHealthRules.Veil l, int[] out) {
      Arrays.fill(out, 0);
      int n = l.tones.length;
      double depth = l.depth * rows;
      double r = l.round * rows;
      double reach = depth * (1.0 + l.wobble);

      for (int y = 0; y < rows; y++) {
         for (int x = 0; x < cols; x++) {
            int dx = Math.min(x, cols - 1 - x);
            int dy = Math.min(y, rows - 1 - y);
            double d = Math.min(dx, dy);
            if (dx < r && dy < r) {
               d = r - Math.sqrt((r - dx) * (r - dx) + (r - dy) * (r - dy));
            }

            if (!(d >= reach)) {
               d += (noise(x, y) * 2.0 - 1.0) * l.wobble * depth;
               double a = clamp01(1.0 - d / depth);
               a *= a;
               double v = a * n;
               int whole = (int)Math.floor(v);
               double part = clamp01((v - whole - 0.5) / l.band + 0.5);
               int level = Math.min(n, whole + (CloverTexelSurface.hash01(x, y, NOISE_SEED + 1) < part ? 1 : 0));
               if (level > 0) {
                  out[y * cols + x] = (int)Math.round(255.0 * l.max * level / n) << 24 | l.tones[level - 1];
               }
            }
         }
      }
   }

   public static final class State {
      public double env;
      public double k;
      public double u;
      public double hitAt = -1.0E9;
      public double health = Double.POSITIVE_INFINITY;
      public double rim;
      public double deep;
      public double far;

      public void reset() {
         this.env = this.k = this.u = 0.0;
         this.hitAt = -1.0E9;
         this.health = Double.POSITIVE_INFINITY;
      }
   }

   public record Veil(double depth, double round, double wobble, double band, double max, double alpha0, double alpha1, double beat, double surge, int[] tones) {
      static LowHealthRules.Veil of(String id) {
         JsonObject o = LowHealthRules.FX.getAsJsonObject(id);
         JsonArray t = o.getAsJsonArray("tones");
         JsonArray a = o.getAsJsonArray("alpha");
         int[] tones = new int[t.size()];

         for (int i = 0; i < tones.length; i++) {
            tones[i] = Integer.parseInt(t.get(i).getAsString().substring(1), 16);
         }

         return new LowHealthRules.Veil(
            LowHealthRules.num(o, "depth"),
            LowHealthRules.num(o, "round"),
            LowHealthRules.num(o, "wobble"),
            LowHealthRules.num(o, "band"),
            LowHealthRules.num(o, "max"),
            a.get(0).getAsDouble(),
            a.get(1).getAsDouble(),
            LowHealthRules.num(o, "beat"),
            LowHealthRules.num(o, "surge"),
            tones
         );
      }
   }
}
