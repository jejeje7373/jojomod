package com.blockclover.client.stats;

import com.blockclover.BlockClover;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class PlayerPlateRules {
   public static final String CONFIG_RESOURCE = "/blockclover/player_plates.config.json";
   private static final double NEVER = -1.0E9;
   private static volatile PlayerPlateRules.Config cachedConfig;

   private PlayerPlateRules() {
   }

   public static PlayerPlateRules.Config config() {
      PlayerPlateRules.Config c = cachedConfig;
      if (c == null) {
         synchronized (PlayerPlateRules.class) {
            c = cachedConfig;
            if (c == null) {
               c = loadConfig();
               cachedConfig = c;
            }
         }
      }

      return c;
   }

   public static PlayerPlateRules.Plate newPlate() {
      return new PlayerPlateRules.Plate(1.0);
   }

   public static PlayerPlateRules.Plate newPlate(double health) {
      return new PlayerPlateRules.Plate(health);
   }

   public static PlayerPlateRules.Plate sample(PlayerPlateRules.Plate p, double now, double health, double max) {
      PlayerPlateRules.Timing t = config().timing();
      max = Math.max(1.0, max);
      if (!(p.max < 0.0) && !(now - p.at > t.stale())) {
         p.at = now;
         if (health == p.hp && max == p.max) {
            p.held = false;
            return p;
         } else if (!p.held) {
            p.held = true;
            return p;
         } else {
            if (max != p.max) {
               onMax(p, now, health / max);
            } else {
               onHealth(p, now, health / max, health - p.hp);
            }

            p.hp = health;
            p.max = max;
            p.held = false;
            return p;
         }
      } else {
         p.init(clamp01(health / max));
         p.hp = health;
         p.max = max;
         p.at = now;
         p.diedAt = health <= 0.0 ? now : -1.0;
         return p;
      }
   }

   public static PlayerPlateRules.Plate begin(PlayerPlateRules.Plate p, double now, double health, double max) {
      if (p.max < 0.0 || now - p.at > config().timing().stale()) {
         sample(p, now, health, max);
      }

      return p;
   }

   public static double trailTop(PlayerPlateRules.Plate p, double now) {
      PlayerPlateRules.Timing t = config().timing();
      double u = clamp01((now - p.hitAt - t.trailHold()) / t.trailDrain());
      return p.health + (p.trailFrom - p.health) * (1.0 - easeIn(u));
   }

   public static double fillNow(PlayerPlateRules.Plate p, double now) {
      PlayerPlateRules.Timing t = config().timing();
      double u = clamp01((now - p.healAt) / t.healSweep());
      return p.healFrom + (p.health - p.healFrom) * easeOut(u);
   }

   public static PlayerPlateRules.Plate onHealth(PlayerPlateRules.Plate p, double now, double health) {
      return onHealth(p, now, health, Double.POSITIVE_INFINITY);
   }

   public static PlayerPlateRules.Plate onHealth(PlayerPlateRules.Plate p, double now, double health, double gained) {
      PlayerPlateRules.Timing t = config().timing();
      health = clamp01(health);
      if (health == p.health) {
         return p;
      } else {
         if (health < p.health) {
            p.trailFrom = Math.max(trailTop(p, now), fillNow(p, now));
            p.hitAt = now;
            p.healFrom = health;
            p.healAt = -1.0E9;
         } else {
            boolean past = health >= trailTop(p, now);
            if (health - p.health >= t.healMin() && gained >= t.healMinPoints()) {
               p.healFrom = fillNow(p, now);
               p.healAt = now;
               p.trailFrom = p.healFrom;
               p.hitAt = -1.0E9;
            } else if (past) {
               p.trailFrom = health;
            }
         }

         p.health = health;
         p.changed = now;
         p.diedAt = health <= 0.0 ? (p.diedAt < 0.0 ? now : p.diedAt) : -1.0;
         return p;
      }
   }

   public static PlayerPlateRules.Plate onMax(PlayerPlateRules.Plate p, double now, double health) {
      p.health = p.trailFrom = p.healFrom = clamp01(health);
      p.hitAt = p.healAt = -1.0E9;
      p.diedAt = p.health <= 0.0 ? (p.diedAt < 0.0 ? now : p.diedAt) : -1.0;
      return p;
   }

   public static boolean barred(PlayerPlateRules.Who who) {
      return who.self() || who.ghost() || who.cook() || who.sneaking() || who.invisible() || who.creative() || !who.named();
   }

   public static boolean rowWanted(PlayerPlateRules.Plate p, double now, PlayerPlateRules.Who who) {
      PlayerPlateRules.Visibility v = config().visibility();
      PlayerPlateRules.Timing t = config().timing();
      if (barred(who) || who.dist() > (p.row > 0.0 ? v.rangeOut() : v.range())) {
         return false;
      } else {
         return p.diedAt >= 0.0 ? now - p.diedAt < t.deathHold() : p.health < v.fullAt() || now - p.changed < t.hideDelay();
      }
   }

   public static boolean wanted(PlayerPlateRules.Plate p, double now, PlayerPlateRules.Who who) {
      return rowWanted(p, now, who) && !who.occluded();
   }

   public static boolean needsEveryTickSight(PlayerPlateRules.Plate p, double health, double max) {
      PlayerPlateRules.Visibility v = config().visibility();
      return p == null || !(p.row > 0.0) && !(p.alpha > 0.0) && !(p.health < v.fullAt()) && !(p.diedAt >= 0.0) && !p.held
         ? max > 0.0 && health / max < v.fullAt()
         : true;
   }

   public static PlayerPlateRules.Plate tick(PlayerPlateRules.Plate p, double now, double dt, PlayerPlateRules.Who who) {
      PlayerPlateRules.Timing t = config().timing();
      if (now - p.at > t.stale()) {
         p.alpha = p.row = 0.0;
         p.max = -1.0;
         return p;
      } else {
         boolean row = rowWanted(p, now, who);
         if (p.fresh) {
            p.fresh = false;
            p.row = row && !who.occluded() ? 1.0 : 0.0;
         } else if (!who.occluded()) {
            p.idle = row ? 0.0 : p.idle + dt;
            if (row) {
               p.row = Math.min(1.0, p.row + dt / t.rowIn());
            } else if (p.idle >= t.rowHold()) {
               p.row = Math.max(0.0, p.row - dt / t.rowOut());
            }
         }

         if (row && !who.occluded() && p.row >= 1.0) {
            p.alpha = Math.min(1.0, p.alpha + dt / t.fadeIn());
         } else {
            p.alpha = Math.max(0.0, p.alpha - dt / (!who.occluded() && !barred(who) ? t.fadeOut() : t.cut()));
         }

         return p;
      }
   }

   public static PlayerPlateRules.View view(PlayerPlateRules.Plate p, double now) {
      PlayerPlateRules.Timing t = config().timing();
      PlayerPlateRules.Visibility v = config().visibility();
      double fill = fillNow(p, now);
      double trail = p.trailFrom > p.health ? Math.max(fill, trailTop(p, now)) : fill;
      boolean hasHeal = now - p.healAt < t.healSweep() && p.health > p.healFrom;
      return new PlayerPlateRules.View(easeOut(p.row), p.alpha, fill, trail, hasHeal, hasHeal ? p.healFrom : 0.0, hasHeal ? fill : 0.0, fill <= v.lowAt());
   }

   public static int unitPx(double dist, int windowHeight, double fovDegrees) {
      return Math.clamp(Math.round(windowHeight * 0.0125 / (Math.tan(fovDegrees * Math.PI / 360.0) * dist)), 1, 6);
   }

   public static int liftPx(PlayerPlateRules.View v, int unit) {
      return (int)Math.round(v.lift() * config().size().rowStep() * unit);
   }

   private static double clamp01(double v) {
      return v < 0.0 ? 0.0 : (v > 1.0 ? 1.0 : v);
   }

   private static double easeOut(double t) {
      double k = 1.0 - t;
      return 1.0 - k * k * k;
   }

   private static double easeIn(double t) {
      return t * t;
   }

   private static PlayerPlateRules.Config loadConfig() {
      try (InputStream in = PlayerPlateRules.class.getResourceAsStream("/blockclover/player_plates.config.json")) {
         if (in != null) {
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            return parseConfig(root);
         } else {
            return defaultConfig();
         }
      } catch (Exception var5) {
         BlockClover.LOGGER.warn("Player plates: cannot read {}, using embedded rev 4 defaults", "/blockclover/player_plates.config.json", var5);
         return defaultConfig();
      }
   }

   public static PlayerPlateRules.Config parseConfig(JsonObject root) {
      int rev = root.has("rev") ? root.get("rev").getAsInt() : 4;
      JsonObject s = root.getAsJsonObject("size");
      PlayerPlateRules.Size size = new PlayerPlateRules.Size(
         s.get("width").getAsInt(),
         s.get("height").getAsInt(),
         s.get("innerWidth").getAsInt(),
         s.get("innerHeight").getAsInt(),
         s.get("rowStep").getAsInt(),
         s.get("gapAbove").getAsInt()
      );
      JsonObject v = root.getAsJsonObject("visibility");
      PlayerPlateRules.Visibility vis = new PlayerPlateRules.Visibility(
         v.get("range").getAsDouble(), v.get("rangeOut").getAsDouble(), v.get("fullAt").getAsDouble(), v.get("lowAt").getAsDouble()
      );
      JsonObject t = root.getAsJsonObject("timing");
      PlayerPlateRules.Timing timing = new PlayerPlateRules.Timing(
         t.get("hideDelay").getAsDouble(),
         t.get("rowIn").getAsDouble(),
         t.get("rowHold").getAsDouble(),
         t.get("rowOut").getAsDouble(),
         t.get("fadeIn").getAsDouble(),
         t.get("fadeOut").getAsDouble(),
         t.get("cut").getAsDouble(),
         t.get("trailHold").getAsDouble(),
         t.get("trailDrain").getAsDouble(),
         t.get("healSweep").getAsDouble(),
         t.get("healMin").getAsDouble(),
         t.get("healMinPoints").getAsDouble(),
         t.get("deathHold").getAsDouble(),
         t.get("stale").getAsDouble()
      );
      JsonObject c = root.getAsJsonObject("colours");
      PlayerPlateRules.Colours colours = new PlayerPlateRules.Colours(
         parseRim(c.getAsJsonObject("rim")),
         parseRim(c.getAsJsonObject("partyRim")),
         parseRgbList(c.getAsJsonArray("track")),
         parseRgbList(c.getAsJsonArray("fill")),
         parseRgbList(c.getAsJsonArray("partyFill")),
         parseRgbList(c.getAsJsonArray("low")),
         parseRgb(c.get("front").getAsString()),
         parseRgb(c.get("lowFront").getAsString()),
         parseRgbList(c.getAsJsonArray("trail")),
         parseRgbList(c.getAsJsonArray("heal"))
      );
      return new PlayerPlateRules.Config(rev, size, vis, timing, colours);
   }

   public static PlayerPlateRules.Config defaultConfig() {
      return new PlayerPlateRules.Config(
         4,
         new PlayerPlateRules.Size(28, 5, 26, 3, 7, 1),
         new PlayerPlateRules.Visibility(24.0, 26.0, 0.995, 0.25),
         new PlayerPlateRules.Timing(3.0, 0.1, 0.6, 0.2, 0.1, 0.3, 0.15, 0.5, 0.45, 0.4, 0.04, 2.0, 0.6, 0.25),
         new PlayerPlateRules.Colours(
            new PlayerPlateRules.Rim(9075302, 5918274, 3813931),
            new PlayerPlateRules.Rim(15785632, 13939816, 11110981),
            new int[]{1446415, 2169880, 2827552},
            new int[]{9425022, 5218124, 3503674},
            new int[]{10940562, 4767818, 2788918},
            new int[]{16430660, 15109152, 11557904},
            15007704,
            16771496,
            new int[]{16774880, 15852740, 14075552},
            new int[]{15925228, 12907704, 9886860}
         )
      );
   }

   private static PlayerPlateRules.Rim parseRim(JsonObject o) {
      return new PlayerPlateRules.Rim(parseRgb(o.get("top").getAsString()), parseRgb(o.get("side").getAsString()), parseRgb(o.get("bottom").getAsString()));
   }

   private static int[] parseRgbList(JsonArray arr) {
      int[] out = new int[arr.size()];

      for (int i = 0; i < arr.size(); i++) {
         out[i] = parseRgb(arr.get(i).getAsString());
      }

      return out;
   }

   private static int parseRgb(String hex) {
      String s = hex.startsWith("#") ? hex.substring(1) : hex;
      return Integer.parseInt(s, 16) & 16777215;
   }

   public record Colours(
      PlayerPlateRules.Rim rim,
      PlayerPlateRules.Rim partyRim,
      int[] track,
      int[] fill,
      int[] partyFill,
      int[] low,
      int front,
      int lowFront,
      int[] trail,
      int[] heal
   ) {
   }

   public record Config(
      int rev, PlayerPlateRules.Size size, PlayerPlateRules.Visibility visibility, PlayerPlateRules.Timing timing, PlayerPlateRules.Colours colours
   ) {
   }

   public static final class Plate {
      public double health;
      public double alpha;
      public double row;
      public double idle;
      public double changed;
      public double trailFrom;
      public double hitAt;
      public double healFrom;
      public double healAt;
      public double diedAt;
      public double hp;
      public double max;
      public boolean held;
      public double at;
      public boolean fresh;

      Plate(double health) {
         this.init(health);
      }

      void init(double health) {
         this.health = health;
         this.alpha = 0.0;
         this.row = 0.0;
         this.idle = 0.0;
         this.changed = -1.0E9;
         this.trailFrom = health;
         this.hitAt = -1.0E9;
         this.healFrom = health;
         this.healAt = -1.0E9;
         this.diedAt = -1.0;
         this.hp = -1.0;
         this.max = -1.0;
         this.held = false;
         this.at = -1.0E9;
         this.fresh = true;
      }
   }

   public record Rim(int top, int side, int bottom) {
   }

   public record Size(int width, int height, int innerWidth, int innerHeight, int rowStep, int gapAbove) {
   }

   public record Timing(
      double hideDelay,
      double rowIn,
      double rowHold,
      double rowOut,
      double fadeIn,
      double fadeOut,
      double cut,
      double trailHold,
      double trailDrain,
      double healSweep,
      double healMin,
      double healMinPoints,
      double deathHold,
      double stale
   ) {
   }

   public record View(double lift, double cover, double fill, double trail, boolean hasHeal, double healFrom, double healTo, boolean low) {
   }

   public record Visibility(double range, double rangeOut, double fullAt, double lowAt) {
   }

   public record Who(
      double dist, boolean named, boolean occluded, boolean sneaking, boolean invisible, boolean ghost, boolean cook, boolean creative, boolean self
   ) {
   }
}
