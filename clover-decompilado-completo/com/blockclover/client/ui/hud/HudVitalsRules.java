package com.blockclover.client.ui.hud;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class HudVitalsRules {
   private static final CloverUiThemes.Palette P = CloverUiThemes.grimoire();
   private static final CloverUiThemes.Palette HUD = CloverUiThemes.hud();
   static final int T_XP_GHOST = (int)HUD.num("timing.xpGhost");
   static final int T_XP_TEXT = (int)HUD.num("timing.xpText");
   static final int T_GLOW = (int)HUD.num("timing.glow");
   static final int T_RIBBON = (int)HUD.num("timing.ribbon");
   static final int T_FADE = (int)HUD.num("timing.fade");
   static final double LOW_HEALTH = HUD.num("rules.LOW_HEALTH");
   static final int FOOD_MAX = (int)HUD.num("rules.FOOD_MAX");
   static final int LOW_FOOD = (int)HUD.num("rules.LOW_FOOD");
   static final double LOW_DURABILITY = HUD.num("rules.LOW_DURABILITY");
   static final int AIR_MAX = (int)HUD.num("rules.AIR_MAX");
   static final int LOW_AIR = (int)HUD.num("rules.LOW_AIR");
   private static final double HIT_ICON = HUD.num("pulse.hit.icon");
   private static final int BAND_W = (int)HUD.num("band.w") + HUD.at("band.rows").getAsJsonArray().size() - 1;
   private static final int BAND_H = HUD.at("band.rows").getAsJsonArray().size();

   private HudVitalsRules() {
   }

   public static double ease(double x) {
      double k = Math.max(0.0, Math.min(1.0, x));
      return k * k * (3.0 - 2.0 * k);
   }

   public static double kick(double u, double rise, double fall) {
      return u < 0.0 ? 0.0 : (u < rise ? ease(u / rise) : Math.exp(-(u - rise) / fall));
   }

   public static double wave(double x) {
      return 0.5 - 0.5 * Math.cos((Math.PI * 2) * x);
   }

   private static double p(String path) {
      return HUD.num("pulse." + path);
   }

   private static double between(String path, double k) {
      double a = p(path + ".0");
      double b = p(path + ".1");
      return a + (b - a) * k;
   }

   public static int step(double t) {
      return (int)Math.floor(t * 8.0);
   }

   private static int age(@Nullable HudVitalsRules.Event e, double t) {
      return e == null ? Integer.MAX_VALUE : step(t) - (int)Math.floor(e.at() * 8.0);
   }

   private static double since(@Nullable HudVitalsRules.Event e, double t) {
      return e == null ? Double.POSITIVE_INFINITY : t - e.at();
   }

   public static String fmt(double n) {
      return String.format(Locale.US, "%,d", Math.round(n));
   }

   static CloverUiThemes.Tones tonesOf(CloverUiThemes.Tones t) {
      return new CloverUiThemes.Tones(t.d(), t.b(), t.l(), CloverTexelSurface.shade(t.l(), 0.3));
   }

   public static boolean busy(HudVitalsRules.Inputs in, HudVitalsRules.Events ev, double t) {
      return in.health() < in.maxHealth()
         || in.mana() < in.maxMana()
         || in.points() > 0
         || in.fightingLevel() > 0
         || in.exhausted()
         || in.food() <= LOW_FOOD
         || in.air() != null
         || age(ev.xp(), t) < T_XP_TEXT
         || age(ev.levelUp(), t) < T_RIBBON;
   }

   public static double cover(boolean fade, boolean busyNow, double idleAt, double restCombatSeconds, double t) {
      if (fade && !busyNow) {
         int a = step(t) - (int)Math.floor((idleAt + restCombatSeconds) * 8.0);
         return a < 0 ? 1.0 : Math.max(0.0, 1.0 - (double)(a + 1) / T_FADE);
      } else {
         return 1.0;
      }
   }

   public static boolean iconFlash(HudVitalsRules.Events ev, double t) {
      return since(ev.hit(), t) < HIT_ICON;
   }

   public static HudVitalsModel model(HudVitalsRules.Inputs in, HudVitalsRules.Events ev, double t, double cover, HudVitalsRules.Say say) {
      int s = step(t);
      long hMax = Math.max(1L, Math.round(in.maxHealth()));
      long hNow = Math.round(in.health());
      double hFrac = (double)hNow / hMax;
      long mMax = Math.max(1L, Math.round(in.maxMana()));
      long mNow = Math.round(in.mana());
      double mFrac = (double)mNow / mMax;
      boolean blink = (s & 2) == 0;
      boolean low = LowHealthRules.low(in.health(), in.maxHealth());
      boolean flash = iconFlash(ev, t);
      boolean hungry = in.food() <= LOW_FOOD;
      boolean exhausted = in.exhausted();
      boolean resting = in.resting() && mFrac < 1.0;
      boolean held = in.held();
      boolean top = in.top();
      int xa = age(ev.xp(), t);
      int la = age(ev.levelUp(), t);
      boolean ghost = xa < T_XP_GHOST && !top;
      double xpFrac = !top && !held ? in.xpFrac() : 1.0;
      double moving = ghost ? s / 8.0 : 0.0;
      CloverUiThemes.Tones bad = P.tones("bad");
      CloverUiThemes.Tones seal = P.tones("seal");
      boolean anti = in.anti();
      CloverUiThemes.Tones mSeal = anti ? HudVitalsPaint.ANTI_SEAL : seal;
      String mFill = anti ? "anti" : "mana";
      int down = P.c("down");
      int bright = P.c("bright");
      int dim = P.c("textDim");
      List<HudVitalsModel.Tag> tags = new ArrayList<>();
      if (exhausted) {
         tags.add(new HudVitalsModel.Tag(null, say.get(anti ? "anti_magic_exhausted" : "mana_exhausted", null), mSeal.l()));
      }

      if (hungry) {
         tags.add(new HudVitalsModel.Tag(null, say.get(in.food() <= 0 ? "starving" : "hungry", null), down));
      }

      if (held) {
         tags.add(new HudVitalsModel.Tag(null, say.get("gate_held", null), seal.l()));
      }

      if (in.points() != 0) {
         tags.add(new HudVitalsModel.Tag(in.sheetKey(), in.points() == 1 ? say.get("points.one", null) : say.get("points", in.points()), P.c("head")));
      }

      HudVitalsModel.Tag fightingTag = in.fightingLevel() > 0 ? new HudVitalsModel.Tag(null, say.get("fighting_level", in.fightingLevel()), P.c("head")) : null;
      List<HudVitalsModel.Slot> slots = new ArrayList<>(4);

      for (HudVitalsRules.Worn w : in.worn()) {
         slots.add(w == null ? null : new HudVitalsModel.Slot(w.tones(), w.dur(), w.dur() <= LOW_DURABILITY ? blink ? bad.l() : bad.b() : null));
      }

      HudVitalsModel.Air air = null;
      if (in.air() != null) {
         int a = in.air();
         int max = in.airMax();
         int whole = (int)Math.max(0.0, Math.ceil((double)((a - 5) * 10) / max));
         int pop = (int)Math.ceil((double)(a * 10) / max) - whole;
         boolean lowAir = (long)a * AIR_MAX <= (long)LOW_AIR * max;
         air = new HudVitalsModel.Air(whole, pop, lowAir && blink ? tonesOf(bad) : HUD.tones("air"));
      }

      int[] loss = HudVitalsPaint.ramp("loss");
      double regenAhead = 3.0 * in.regenResting() / mMax;
      HudVitalsModel.Row health = new HudVitalsModel.Row(
         "health",
         tonesOf(flash ? bad : P.tones("health")),
         tonesOf(bad),
         hFrac,
         "health",
         low,
         low ? loss[4] : HudVitalsPaint.ramp("health")[4],
         loss[2],
         "loss",
         false,
         null,
         null,
         fmt(hNow),
         low ? down : bright,
         "/" + fmt(hMax),
         dim,
         false,
         0.0
      );
      HudVitalsModel.Row mana = new HudVitalsModel.Row(
         exhausted ? "lock" : (resting ? "rest" : (anti ? "anti" : "mana")),
         exhausted ? new CloverUiThemes.Tones(mSeal.d(), mSeal.b(), mSeal.l(), mSeal.l()) : tonesOf(anti ? HudVitalsPaint.ANTI_TONES : P.tones("mana")),
         null,
         mFrac,
         mFill,
         false,
         exhausted ? mSeal.l() : HudVitalsPaint.ramp(mFill)[4],
         exhausted ? mSeal.b() : HudVitalsPaint.ramp(mFill)[2],
         anti ? "loss" : "spent",
         exhausted,
         mFrac < 1.0 && !exhausted ? (in.resting() ? "resting" : "active") : null,
         resting ? Math.min(1.0, mFrac + regenAhead) : null,
         fmt(mNow),
         exhausted ? CloverTexelSurface.shade(mSeal.l(), 0.4) : bright,
         "/" + fmt(mMax),
         dim,
         false,
         0.0
      );
      HudVitalsModel.Row food = new HudVitalsModel.Row(
         "food",
         HUD.tones("food"),
         tonesOf(bad),
         (double)in.food() / FOOD_MAX,
         "food",
         hungry,
         hungry ? loss[4] : HudVitalsPaint.ramp("food")[4],
         loss[2],
         null,
         false,
         null,
         null,
         String.valueOf(in.food()),
         hungry ? down : bright,
         "/" + FOOD_MAX,
         dim,
         true,
         in.saturation() / FOOD_MAX
      );
      CloverUiThemes.Tones gold = P.tones("gold");
      HudVitalsRules.Event xe = ev.xp();
      HudVitalsModel.Xp xp = new HudVitalsModel.Xp(
         ghost && xe != null ? xe.from() : xpFrac,
         P.tones("xp"),
         held,
         ghost ? xpFrac : null,
         moving,
         xa < T_XP_TEXT && xe != null ? say.get("xp_gain", fmt(xe.amount())) : (top ? say.get("top_level", null) : say.get("level", in.level())),
         xa < T_XP_TEXT ? gold.hOrL() : (top ? gold.l() : (la < T_RIBBON ? P.c("hi") : (held ? CloverTexelSurface.shade(seal.l(), 0.4) : P.c("text"))))
      );
      return new HudVitalsModel(
         in.stage(),
         say.get("stage", null),
         la < T_GLOW ? (double)la / T_GLOW : null,
         in.points() > 0,
         false,
         List.copyOf(tags),
         cover,
         la < T_RIBBON ? say.get("level_up", in.level()) : null,
         new HudVitalsModel.Gear(in.armour(), slots, air),
         health,
         mana,
         food,
         xp,
         fightingTag
      );
   }

   public static List<HudVitalsRules.Quad> pulse(HudVitalsModel m, HudVitalsRules.Events ev, double t, HudVitalsRules.Passes passes) {
      List<HudVitalsRules.Quad> out = new ArrayList<>();
      if (m.cover() < 1.0) {
         return out;
      } else {
         if (t < passes.at || t - passes.at >= 0.5) {
            passes.clear();
         }

         passes.at = t;
         List<HudVitalsPaint.Bar> bars = HudVitalsPaint.bars(m);

         for (int n = 0; n < bars.size(); n++) {
            HudVitalsPaint.Bar b = bars.get(n);
            HudVitalsModel.Row v = m.row(b.id());
            int x0 = b.x() + b.lo();
            int x1 = b.x() + b.len();
            int fill = b.x() + HudVitalsPaint.barAt(b.lo(), b.len(), v.frac());
            double breath = wave(t / p("breath.period") - n * p("breath.stagger"));
            double hot = between("breath.hot", breath);
            double halo = between("breath.halo", breath);
            double alarm = 0.0;
            if (v.low()) {
               double u = "health".equals(b.id()) && !Double.isNaN(passes.healthBeat) ? passes.healthBeat : t % p("low.period." + b.id());
               double rise = p("low.rise");
               double fall = p("low.fall");
               double beat = Math.max(kick(u, rise, fall), p("low.dub") * kick(u - p("low.dubAt"), rise, fall));
               hot = between("low.hot", beat);
               halo = between("low.halo", beat);
               alarm = between("low.alarm", beat);
               draw(out, "icon", between("low.icon", beat), b, b.x() + b.at(), b.x() + b.at() + 9);
            }

            if (v.preview() != null && v.preview() > v.frac()) {
               draw(out, "ghost" + ((long)Math.floor(t * p("ghost.speed")) & 3L), 1.0, b, fill, b.x() + HudVitalsPaint.barAt(b.lo(), b.len(), v.preview()));
            }

            double no = "mana".equals(b.id()) ? kick(since(ev.refuse(), t), p("refuse.rise"), p("refuse.fall")) : 0.0;
            double haloAlpha = Math.min(1.0, Math.max(halo, no));
            if (haloAlpha >= 0.004) {
               out.add(new HudVitalsRules.Quad("halo" + n, haloAlpha, 0, 0, 0, 0, 256, HudVitalsPaint.surfaceHeight(m)));
            }

            draw(out, "alarm", Math.max(alarm, no * p("refuse.alarm")), b, fill, x1);
            draw(out, "hot", Math.max(hot, no), b, x0, fill);
            HudVitalsRules.Sweep want = HudVitalsRules.Sweep.of(v.sweep() != null ? v.sweep() : "idle");
            int run = fill - x0 + BAND_W;
            double off = n * p("sweep.stagger");
            double[] t0 = passes.start.get(b.id());
            HudVitalsRules.Sweep w = passes.timing.get(b.id());
            if (t0 == null || w == null) {
               t0 = new double[]{slot(want, t - want.every(), off)};
               w = want;
               passes.start.put(b.id(), t0);
            }

            while (t - t0[0] >= w.every() || !w.equals(want) && (t - t0[0]) * w.speed() >= run) {
               t0[0] = slot(want, Math.min(t, t0[0] + w.every()), off);
               w = want;
            }

            passes.timing.put(b.id(), w);
            double k = (t - t0[0]) * w.speed() / run;
            if (k >= 0.0 && k < 1.0) {
               int bx = x0 - BAND_W + (int)Math.round(k * run);
               int from = Math.max(bx, x0);
               double a = w.alpha() * ease(k / w.fadeIn()) * (w.fadeOut() != 0.0 ? ease((1.0 - k) / w.fadeOut()) : 1.0);
               int to = Math.min(Math.min(bx + BAND_W, fill), x1 - 6);
               if (a >= 0.004 && to > from) {
                  String band = "anti".equals(v.ramp()) ? "anti" : b.id();
                  out.add(new HudVitalsRules.Quad("band_" + band, Math.min(1.0, a), from, b.y(), from - bx, 0, to - from, BAND_H));
               }
            }

            HudVitalsRules.Event e = "health".equals(b.id()) ? ev.hit() : ("mana".equals(b.id()) ? ev.cast() : null);
            if (e != null && e.from() > v.frac()) {
               double u = since(e, t);
               int to = fill
                  + (int)Math.round((b.x() + HudVitalsPaint.barAt(b.lo(), b.len(), e.from()) - fill) * (1.0 - ease((u - p("hit.hold")) / p("hit.drain"))));
               draw(out, "chip", 1.0, b, fill, to);
               draw(out, "flash", kick(u, p("hit.rise"), p("hit.fall")), b, fill, to);
            }
         }

         return out;
      }
   }

   private static double slot(HudVitalsRules.Sweep w, double x, double off) {
      return off + Math.ceil((x - off) / w.every() - 1.0E-6) * w.every();
   }

   private static void draw(List<HudVitalsRules.Quad> out, String layer, double alpha, HudVitalsPaint.Bar b, int from, int to) {
      if (!(alpha < 0.004) && to > from) {
         out.add(new HudVitalsRules.Quad(layer, Math.min(1.0, alpha), from, b.y(), from, b.y(), to - from, 10));
      }
   }

   public static List<HudVitalsRules.Worn> nothingWorn() {
      return Arrays.asList(null, null, null, null);
   }

   public record Event(double at, double from, long amount) {
      public static HudVitalsRules.Event at(double t) {
         return new HudVitalsRules.Event(t, 0.0, 0L);
      }
   }

   public record Events(
      @Nullable HudVitalsRules.Event hit,
      @Nullable HudVitalsRules.Event cast,
      @Nullable HudVitalsRules.Event xp,
      @Nullable HudVitalsRules.Event levelUp,
      @Nullable HudVitalsRules.Event refuse
   ) {
      public static final HudVitalsRules.Events NONE = new HudVitalsRules.Events(null, null, null, null, null);
   }

   public record Inputs(
      int stage,
      int level,
      boolean held,
      boolean top,
      double xpFrac,
      int points,
      double health,
      double maxHealth,
      double mana,
      double maxMana,
      boolean exhausted,
      boolean resting,
      double regenResting,
      int food,
      double saturation,
      int armour,
      List<HudVitalsRules.Worn> worn,
      @Nullable Integer air,
      int airMax,
      String sheetKey,
      boolean anti,
      int fightingLevel
   ) {
      public Inputs(
         int stage,
         int level,
         boolean held,
         boolean top,
         double xpFrac,
         int points,
         double health,
         double maxHealth,
         double mana,
         double maxMana,
         boolean exhausted,
         boolean resting,
         double regenResting,
         int food,
         double saturation,
         int armour,
         List<HudVitalsRules.Worn> worn,
         @Nullable Integer air,
         int airMax,
         String sheetKey,
         boolean anti
      ) {
         this(
            stage,
            level,
            held,
            top,
            xpFrac,
            points,
            health,
            maxHealth,
            mana,
            maxMana,
            exhausted,
            resting,
            regenResting,
            food,
            saturation,
            armour,
            worn,
            air,
            airMax,
            sheetKey,
            anti,
            0
         );
      }
   }

   public static final class Passes {
      private final Map<String, double[]> start = new HashMap<>();
      private final Map<String, HudVitalsRules.Sweep> timing = new HashMap<>();
      private double at = -1.0;
      public double healthBeat = Double.NaN;

      public void clear() {
         this.start.clear();
         this.timing.clear();
         this.at = -1.0;
      }
   }

   public record Quad(String layer, double alpha, int x, int y, int u, int v, int w, int h) {
   }

   @FunctionalInterface
   public interface Say {
      String get(String var1, @Nullable Object var2);
   }

   private record Sweep(String id, double every, double speed, double alpha, double fadeIn, double fadeOut) {
      private static final Map<String, HudVitalsRules.Sweep> BY_ID = new HashMap<>();

      static HudVitalsRules.Sweep of(String id) {
         return BY_ID.computeIfAbsent(
            id,
            i -> {
               String k = "sweep." + i + ".";
               return new HudVitalsRules.Sweep(
                  i,
                  HudVitalsRules.p(k + "every"),
                  HudVitalsRules.p(k + "speed"),
                  HudVitalsRules.p(k + "alpha"),
                  HudVitalsRules.p(k + "fade.0"),
                  HudVitalsRules.p(k + "fade.1")
               );
            }
         );
      }
   }

   public record Worn(CloverUiThemes.Tones tones, double dur) {
   }
}
