package com.blockclover.client.combat;

import com.blockclover.client.ui.CloverTexelFrame;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class EnemyBarRules {
   static final double RANGE = 24.0;
   static final double RANGE_OUT = 26.0;
   static final double LINGER = 8.0;
   static final double FADE_IN = 0.25;
   static final double FADE_OUT = 0.6;
   static final double OCCLUDE = 0.15;
   static final double CROWD = 0.15;
   static final double INTRO = 0.35;
   static final double CHIP_HOLD = 0.5;
   static final double CHIP_DRAIN = 0.45;
   static final double HEAL_SWEEP = 0.5;
   static final double HEAL_SETTLE = 0.45;
   static final double FLASH = 0.14;
   static final double SHAKE = 0.28;
   static final double SHAKE_MIN = 1.0;
   static final double SHAKE_MAX = 3.0;
   static final double SHAKE_FULL = 0.25;
   static final double DEATH = 0.75;
   static final double TEXELS_PER_BLOCK = 40.0;
   static final int MAX_BARS = 8;
   static final double LIFT_BASE = 0.15;
   static final double LIFT_PER_HEIGHT = 0.06;
   static final int GAP = 2;
   static final int GAP_BACK = 8;
   static final int MAX_LIFT = 2;
   static final int CELL = 6;
   private static final double NEVER = -1.0E9;

   private EnemyBarRules() {
   }

   private static double clamp01(double v) {
      return v < 0.0 ? 0.0 : (v > 1.0 ? 1.0 : v);
   }

   private static double easeOut(double t) {
      return 1.0 - (1.0 - t) * (1.0 - t) * (1.0 - t);
   }

   private static double easeIn(double t) {
      return t * t;
   }

   static double chipTop(EnemyBarRules.Bar b, double now) {
      double t = clamp01((now - b.hitAt - 0.5) / 0.45);
      return b.health + (b.chipFrom - b.health) * (1.0 - easeIn(t));
   }

   static double fillNow(EnemyBarRules.Bar b, double now) {
      double t = clamp01((now - b.healAt) / 0.5);
      return b.healFrom + (b.health - b.healFrom) * easeOut(t);
   }

   static void onFight(EnemyBarRules.Bar b, double now) {
      if (now - b.fought >= 8.0 && b.alpha <= 0.0) {
         b.intro = now;
      }

      b.fought = now;
   }

   static void onHealth(EnemyBarRules.Bar b, double now, double to) {
      double health = clamp01(to);
      if (health < b.health) {
         double top = Math.max(chipTop(b, now), fillNow(b, now));
         b.chipFrom = top;
         b.hitAt = now;
         b.hitSize = top - health;
         b.healFrom = health;
         b.healAt = -1.0E9;
      } else if (health > b.health) {
         b.healFrom = fillNow(b, now);
         b.healAt = now;
         if (health >= chipTop(b, now)) {
            b.chipFrom = health;
         }
      }

      b.health = health;
   }

   static void onDeath(EnemyBarRules.Bar b, double now, boolean yielded) {
      if (b.diedAt < 0.0) {
         b.diedAt = now;
         b.yielded = yielded;
      }
   }

   static boolean wanted(EnemyBarRules.Bar b, double now, EnemyBarRules.Who who) {
      if (who.ally || b.diedAt >= 0.0) {
         return false;
      } else {
         return !who.occluded && !(who.dist > (b.alpha > 0.0 ? 26.0 : 24.0)) ? who.marked || now - b.fought < 8.0 : false;
      }
   }

   static void tick(EnemyBarRules.Bar b, double now, double dt, EnemyBarRules.Who who) {
      b.clear = clamp01(b.clear + (who.crowded ? -dt : dt) / 0.15);
      if (b.diedAt >= 0.0) {
         if (b.yielded) {
            b.alpha = Math.max(0.0, b.alpha - dt / 0.6);
         }
      } else {
         if (wanted(b, now, who)) {
            b.alpha = Math.min(1.0, b.alpha + dt / 0.25);
         } else {
            b.alpha = Math.max(0.0, b.alpha - dt / (!who.occluded && !who.ally ? 0.6 : 0.15));
         }
      }
   }

   static boolean gone(EnemyBarRules.Bar b, double now) {
      return b.diedAt >= 0.0 && (b.yielded ? b.alpha <= 0.0 : now - b.diedAt > 0.75);
   }

   static EnemyBarRules.View view(EnemyBarRules.Bar b, double now) {
      double introT = clamp01((now - b.intro) / 0.35);
      double fill = fillNow(b, now) * easeOut(introT);
      double chip = Math.max(fill, introT < 1.0 ? fill : chipTop(b, now));
      double healAge = now - b.healAt;
      double[] heal = healAge < 0.95 && b.health > b.healFrom ? new double[]{b.healFrom, fill, clamp01((healAge - 0.5) / 0.45)} : null;
      double hitAge = now - b.hitAt;
      double flash = hitAge < 0.14 ? 1.0 - hitAge / 0.14 : 0.0;
      int shake = 0;
      if (hitAge >= 0.0 && hitAge < 0.28) {
         double amp = 1.0 + 2.0 * clamp01(b.hitSize / 0.25);
         int step = (int)Math.floor(hitAge * 30.0);
         shake = (int)Math.round(amp * (1.0 - hitAge / 0.28)) * (step % 2 != 0 ? -1 : 1);
      }

      double dead = b.diedAt >= 0.0 && !b.yielded ? clamp01((now - b.diedAt) / 0.75) : -1.0;
      if (dead >= 0.0) {
         fill = 0.0;
      }

      return new EnemyBarRules.View(b.alpha * b.clear, fill, dead >= 0.0 ? 0.0 : chip, heal, flash, shake, dead, introT < 1.0 || healAge < 0.5 || hitAge < 0.95);
   }

   static int[] shard(int i, int n, double t, int seed) {
      double side = (i + 0.5) / n - 0.5;
      long h = ((i + 1) * 374761393 ^ seed * 668265263) & 4294967295L;
      long up = 5L + h % 5L;
      double out = side * 26.0 + ((h >>> 8) % 5L - 2L);
      return new int[]{(int)Math.round(out * t), (int)Math.round(-up * t * 2.2 + 22.0 * t * t)};
   }

   static int texelPx(double dist, int windowHeight, double fovDegrees, int prev) {
      int least = CloverTexelFrame.monitorTexel(windowHeight);
      int most = least * 2;
      double blockPx = windowHeight / (2.0 * Math.tan(fovDegrees * Math.PI / 360.0) * Math.max(0.5, dist));
      double ideal = blockPx / 40.0;
      return prev >= least && prev <= most && Math.abs(ideal - prev) < 0.7 ? prev : (int)Math.max((long)least, Math.min((long)most, Math.round(ideal)));
   }

   public static int texelPx(double dist, int windowWidth, int windowHeight, int monitorHeight, double fovDegrees, int prev) {
      int monH = monitorHeight > 0 ? monitorHeight : windowHeight;
      int mon = CloverTexelFrame.monitorTexel(monH);
      int least = CloverTexelFrame.texel(windowWidth, windowHeight, monH);
      int most = least * 2;
      int refH = least == mon ? monH : windowHeight;
      double blockPx = refH / (2.0 * Math.tan(fovDegrees * Math.PI / 360.0) * Math.max(0.5, dist));
      double ideal = blockPx / 40.0;
      return prev >= least && prev <= most && Math.abs(ideal - prev) < 0.7 ? prev : (int)Math.max((long)least, Math.min((long)most, Math.round(ideal)));
   }

   static double anchorHeight(double height) {
      return height + 0.15 + 0.06 * height;
   }

   static Map<Integer, Integer> layout(List<EnemyBarRules.Placed> bars) {
      List<EnemyBarRules.Placed> order = new ArrayList<>(bars);
      order.sort(
         Comparator.<EnemyBarRules.Placed, Boolean>comparing(b -> !b.focused)
            .thenComparingDouble(EnemyBarRules.Placed::dist)
            .thenComparingInt(EnemyBarRules.Placed::id)
      );
      List<EnemyBarRules.Placed> placed = new ArrayList<>();
      List<Integer> placedY = new ArrayList<>();
      Map<Integer, Integer> out = new HashMap<>();

      for (EnemyBarRules.Placed bar : order) {
         if (bar.dead) {
            out.put(bar.id, bar.y - bar.lift);
         } else if (placed.size() < 8) {
            int y = bar.y;

            for (int pass = 0; pass < placed.size() + 1; pass++) {
               int gap = (pass != 0 || !bar.hidden && bar.lift <= 0 ? 2 : 8) * bar.t;
               int side = gap - 2 * bar.t;
               int hit = -1;

               for (int k = 0; k < placed.size() && hit < 0; k++) {
                  EnemyBarRules.Placed p = placed.get(k);
                  int py = placedY.get(k);
                  if (Math.abs(p.x - bar.x) * 2 < p.w + bar.w + 2 * side && y > py - p.h - gap && y - bar.h < py + gap) {
                     hit = k;
                  }
               }

               if (hit < 0) {
                  break;
               }

               y = placedY.get(hit) - placed.get(hit).h - 2 * bar.t;
            }

            if (y == bar.y || bar.keep && bar.y - y <= 2 * (bar.h + 2 * bar.t)) {
               placed.add(bar);
               placedY.add(y);
               out.put(bar.id, y);
            }
         }
      }

      return out;
   }

   static final class Bar {
      double health;
      double alpha;
      double clear = 1.0;
      double fought = -1.0E9;
      double intro = -1.0E9;
      double chipFrom;
      double hitAt = -1.0E9;
      double hitSize;
      double healFrom;
      double healAt = -1.0E9;
      double diedAt = -1.0;
      boolean yielded;

      Bar(double health) {
         this.health = this.chipFrom = this.healFrom = health;
      }
   }

   record Placed(int id, int x, int y, int w, int h, int t, double dist, boolean focused, boolean keep, boolean dead, boolean hidden, int lift) {
   }

   static enum Tier {
      STANDARD(48, 0),
      ELITE(72, 1),
      BOSS(108, 2);

      final int len;
      final int crown;

      private Tier(int len, int crown) {
         this.len = len;
         this.crown = crown;
      }
   }

   record View(double cover, double fill, double chip, @Nullable double[] heal, double flash, int shake, double dead, boolean front) {
   }

   record Who(boolean ally, double dist, boolean occluded, boolean crowded, boolean marked) {
   }
}
