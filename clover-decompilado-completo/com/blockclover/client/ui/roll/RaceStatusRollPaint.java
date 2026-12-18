package com.blockclover.client.ui.roll;

import com.blockclover.client.ui.paint.CloverTexelSurface;
import com.blockclover.client.ui.paint.CloverUiThemes;
import com.blockclover.client.ui.paint.StatSheetPaint;
import com.blockclover.client.ui.raceroll.RaceRollArt;
import com.blockclover.client.ui.raceroll.RaceRollPaint;
import com.blockclover.client.ui.raceroll.RaceRollScreenRules;
import com.blockclover.client.ui.raceroll.RaceRollSoundRules;
import com.blockclover.client.ui.raceroll.RingLabelRules;
import com.blockclover.stats.StatRules;
import com.blockclover.stats.StatsTable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

public final class RaceStatusRollPaint {
   private static final double TAU = Math.PI * 2;
   private static final Map<String, Double> SPECIAL = Map.of("common", 0.38, "uncommon", 0.55, "rare", 0.78, "legendary", 0.9, "mythical", 1.0);
   @Nullable
   private static int[] backdrop;
   private static int backdropW;
   private static int backdropH;

   public static RaceStatusRollPaint.Wheel wheel(
      StatsTable data, String raceId, boolean status, UnaryOperator<String> raceName, UnaryOperator<String> className, UnaryOperator<String> rarityName
   ) {
      StatsTable.Race race = StatRules.findRace(data, raceId);
      List<RaceStatusRollPaint.Item> items = new ArrayList<>();
      if (status) {
         RaceRollScreenRules.orderedClasses(race)
            .forEach(c -> items.add(new RaceStatusRollPaint.Item(c.id(), className.apply(c.id()), c.odds(), null, null, c.healthMult(), c.manaMult())));
         return new RaceStatusRollPaint.Wheel(true, race.ranked(), List.copyOf(items), RaceRollScreenRules.classArcs(race));
      } else {
         RaceRollScreenRules.ordered(data)
            .forEach(r -> items.add(new RaceStatusRollPaint.Item(r.id(), raceName.apply(r.id()), r.odds(), r.rarity(), rarityName.apply(r.rarity()), 0.0, 0.0)));
         return new RaceStatusRollPaint.Wheel(false, false, List.copyOf(items), RaceRollScreenRules.arcs(data));
      }
   }

   private RaceStatusRollPaint() {
   }

   public static void release() {
      backdrop = null;
   }

   private static String upper(String text) {
      return text.toUpperCase(Locale.ROOT);
   }

   private static CloverUiThemes.Tones toneOf(RaceStatusRollPaint.Item item, StatSheetPaint.Pal P) {
      RaceRollArt art = RaceRollArt.get();
      CloverUiThemes.Tones t = art.raceTones().get(item.id());
      if (t == null) {
         t = art.classTones().get(item.id());
      }

      if (t == null && item.rarity() != null) {
         t = P.rarity.get(item.rarity());
      }

      return t != null ? t : P.gold;
   }

   private static int[] backdrop(int w, int h, StatSheetPaint.Pal P) {
      if (backdrop != null && backdropW == w && backdropH == h) {
         return backdrop;
      } else {
         CloverTexelSurface s = new CloverTexelSurface(w, h);
         int cx = w >> 1;
         int cy = h >> 1;

         for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
               double dx = (x - cx) / (w * 0.54);
               double dy = (y - cy) / (h * 0.62);
               double r = StatSheetPaint.hypot(dx, dy);
               double n = CloverTexelSurface.hash01(x, y, 29);
               int c = 1380621;
               if (!(r > 0.86) && (!(r > 0.64) || !(n < (r - 0.64) * 3.4))) {
                  if (r > 0.4 && n < (r - 0.4) * 2.1) {
                     c = 1051914;
                  }
               } else {
                  c = 657414;
               }

               s.px(x, y, c);
            }
         }

         for (int i = 0; i < 64; i++) {
            int sx = (int)Math.floor(CloverTexelSurface.hash01(i, 1, 311) * w);
            int sy = (int)Math.floor(CloverTexelSurface.hash01(i, 2, 313) * h);
            double d = StatSheetPaint.hypot((sx - cx) / (w * 0.5), (sy - cy) / (h * 0.5));
            if (!(d < 0.55)) {
               s.px(sx, sy, i % 3 == 0 ? P.gold.d() : 2761499);
               if (i % 7 == 0) {
                  s.px(sx - 1, sy, 1840913);
                  s.px(sx + 1, sy, 1840913);
                  s.px(sx, sy - 1, 1840913);
                  s.px(sx, sy + 1, 1840913);
               }
            }
         }

         StatSheetPaint.cornerCap(s, 2, 2, "tl", P, 18);
         StatSheetPaint.cornerCap(s, w - 3, 2, "tr", P, 18);
         StatSheetPaint.cornerCap(s, 2, h - 3, "bl", P, 18);
         StatSheetPaint.cornerCap(s, w - 3, h - 3, "br", P, 18);
         backdrop = s.data;
         backdropW = w;
         backdropH = h;
         return backdrop;
      }
   }

   private static void wheelBezel(CloverTexelSurface s, int cx, int cy, int r0, int r1, StatSheetPaint.Pal P) {
      GrimoireRollPaint.runeCircle(s, cx, cy, r1 + 2, r1 + 2, 0.0, P.gold.b(), 0.95, 0, 4, 0, false, 1);
      GrimoireRollPaint.runeCircle(s, cx, cy, r1 + 3, r1 + 3, 0.0, P.ink, 1.0, 0, 4, 0, false, 1);
      GrimoireRollPaint.runeCircle(s, cx, cy, r0 - 2, r0 - 2, 0.0, P.gold.b(), 0.9, 0, 4, 0, false, 1);
      GrimoireRollPaint.runeCircle(s, cx, cy, r0 - 3, r0 - 3, 0.0, P.ink, 1.0, 0, 4, 0, false, 1);

      for (int k = 0; k < 12; k++) {
         int[] r = RaceRollPaint.onCircle(cx, cy, r1 + 2, k / 12.0);
         s.rect(r[0] - 1, r[1] - 1, 3, 3, P.ink);
         s.px(r[0], r[1], k % 3 == 0 ? P.gold.hOrL() : P.gold.l());
      }
   }

   private static void pointerNeedle(CloverTexelSurface s, int cx, int cy, int orbit, double turn, StatSheetPaint.Pal P, CloverUiThemes.Tones T) {
      int[] p = RaceRollPaint.onCircle(cx, cy, orbit, turn);
      int[] tip = RaceRollPaint.onCircle(cx, cy, orbit - 10, turn);
      int[] tail = RaceRollPaint.onCircle(cx, cy, orbit + 6, turn);
      GrimoireRollPaint.pxLine(s, tail[0], tail[1], tip[0], tip[1], P.ink, 1.0);
      GrimoireRollPaint.pxLine(s, p[0], p[1], tip[0], tip[1], P.gold.hOrL(), 1.0);
      RaceRollPaint.gem(s, p[0], p[1], 7, P.gold, P.ink);
      RaceRollPaint.gem(s, p[0], p[1], 3, T, P.ink);
   }

   private static void particles(CloverTexelSurface s, int cx, int cy, CloverUiThemes.Tones T, double since, double power, boolean devil) {
      if (!(since < 0.0)) {
         int count = devil ? 52 : (power >= 0.85 ? 44 : 28);

         for (int i = 0; i < count; i++) {
            double h1 = CloverTexelSurface.hash01(i, 1, 401);
            double h2 = CloverTexelSurface.hash01(i, 2, 409);
            double h3 = CloverTexelSurface.hash01(i, 3, 419);
            double h4 = CloverTexelSurface.hash01(i, 4, 421);
            if (!(i < count * 0.58)) {
               double life = 2.0 + h1 * 1.6;
               double ph = (since + h2 * life) % life / life;
               int px = GrimoireRollPaint.round(cx + (h3 - 0.5) * 240.0 + GrimoireRollPaint.sin(ph * 5.0 + i) * 5.0);
               int py = GrimoireRollPaint.round(cy + 75 - ph * (120.0 + h4 * 70.0));
               double a = GrimoireRollPaint.sin(Math.PI * ph) * 0.85;
               s.blend(px, py, i % 2 == 0 ? T.hOrL() : T.l(), a);
               if (i % 4 == 0) {
                  s.blend(px - 1, py, T.b(), a * 0.5);
                  s.blend(px + 1, py, T.b(), a * 0.5);
                  s.blend(px, py - 1, T.b(), a * 0.5);
                  s.blend(px, py + 1, T.b(), a * 0.5);
               }
            } else {
               double dur = 0.75 + h1 * 0.75;
               double u = since / dur;
               if (!(u > 1.0)) {
                  double ang = h2 * (Math.PI * 2);
                  double dist = (26.0 + h3 * 165.0) * GrimoireRollRules.easeOut(u);
                  int px = GrimoireRollPaint.round(cx + GrimoireRollPaint.cos(ang) * dist);
                  int py = GrimoireRollPaint.round(cy + GrimoireRollPaint.sin(ang) * dist);
                  double a = 1.0 - u;
                  int col = h4 > 0.65 ? T.hOrL() : (h4 > 0.3 ? T.l() : T.b());
                  if (devil && i % 3 == 0) {
                     s.rect(px - 1, py - 1, 3, 3, 656648);
                     s.blend(px, py - 2, T.l(), a);
                     s.blend(px, py + 2, T.b(), a);
                  } else if (i % 3 == 0) {
                     s.blend(px, py, T.hOrL(), a);
                     s.blend(px - 1, py, col, a * 0.75);
                     s.blend(px + 1, py, col, a * 0.75);
                     s.blend(px, py - 1, col, a * 0.75);
                     s.blend(px, py + 1, col, a * 0.75);
                  } else {
                     int sz = h4 > 0.55 ? 2 : 1;

                     for (int jj = 0; jj < sz; jj++) {
                        for (int ii = 0; ii < sz; ii++) {
                           s.blend(px + ii, py + jj, col, a);
                        }
                     }
                  }
               }
            }
         }
      }
   }

   private static double turnAt(@Nullable RaceRollScreenRules.Plan plan, double from, double u) {
      return plan != null ? RaceRollScreenRules.spinAngle(plan, u) : RaceRollScreenRules.cruiseAngle(from, u);
   }

   public static List<GrimoireRollPaint.Region> paint(
      CloverTexelSurface surface, RaceStatusRollPaint.Wheel wheel, StatSheetPaint.Pal P, GrimoireRollPaint.Words words, RaceStatusRollPaint.Options o
   ) {
      RaceRollScreenRules.Plan plan = o.plan();
      double rt = o.rt();
      double t = o.t();
      int w = surface.w;
      int h = surface.h;
      int cx = w >> 1;
      boolean isStatus = wheel.status();
      List<RaceStatusRollPaint.Item> items = wheel.items();
      List<RaceRollScreenRules.Arc> arcs = wheel.arcs();
      double turn = turnAt(plan, o.from(), rt);
      double since = plan != null ? rt - plan.settle() : -1.0;
      boolean settled = since >= 0.0;
      double speed = !settled ? Math.min(1.0, Math.max(0.0, (turn - turnAt(plan, o.from(), rt - 0.02)) / 0.02 / 2.4)) : 0.0;
      int targetIdx = o.resultId() != null ? wheel.indexOf(o.resultId()) : -1;
      int curIdx = settled && targetIdx >= 0 ? targetIdx : RaceRollScreenRules.arcIndex(arcs, turn);
      RaceStatusRollPaint.Item shown = items.get(curIdx);
      CloverUiThemes.Tones T = toneOf(shown, P);
      double breath = 0.5 + 0.5 * GrimoireRollPaint.sin(t * (Math.PI * 2) / 3.0);
      double kick = settled ? StrictMath.exp(-since / 0.38) : 0.0;
      int nItems = Math.max(1, items.size() - 1);
      double power = isStatus ? 0.38 + 0.62 * ((double)Math.max(0, targetIdx) / nItems) : SPECIAL.getOrDefault(shown.rarity(), 0.45);
      boolean isDevil = !isStatus && targetIdx >= 0 && "mythical".equals(items.get(targetIdx).rarity())
         || isStatus && wheel.ranked() && targetIdx >= 0 && items.get(targetIdx).id().equals("highest");
      boolean isHighRare = !isDevil && (power >= 0.85 || !isStatus && "legendary".equals(shown.rarity()) || isStatus && shown.id().equals("royal"));
      boolean showDecision = settled && since >= 0.45;
      double decU = showDecision ? GrimoireRollRules.ease((since - 0.45) / 0.28) : 0.0;
      int r1 = Math.min(122, (int)Math.floor(Math.min(w, h) * 0.29));
      int r0 = r1 - GrimoireRollPaint.round(r1 * 0.16);
      int orbit = r1 + 10;
      int baseCy = GrimoireRollPaint.round(h * 0.46);
      int settledCy = GrimoireRollPaint.round(h * 0.35);
      int ringCy = GrimoireRollPaint.round(baseCy + (settledCy - baseCy) * decU);
      List<GrimoireRollPaint.Region> regions = new ArrayList<>();
      System.arraycopy(backdrop(w, h, P), 0, surface.data, 0, surface.data.length);
      CloverUiThemes.Tones shaftT = settled ? T : P.gold;
      int shaftW = settled ? GrimoireRollPaint.round(r1 * (0.48 + 0.38 * power * kick)) : GrimoireRollPaint.round(r1 * (0.28 + 0.14 * speed));
      GrimoireRollPaint.skylightShaft(surface, cx, ringCy, shaftW, shaftT, settled ? 0.28 + 0.42 * kick + 0.08 * breath : 0.18 + 0.16 * speed, 61);
      if (isDevil && plan != null) {
         double dreadK = settled ? 0.68 + 0.24 * breath : GrimoireRollRules.ease((since + 1.3) / 1.3) * 0.88;
         if (dreadK > 0.02) {
            GrimoireRollPaint.dread(surface, w, h, 3277834, GrimoireRollPaint.round(28.0 + 38.0 * dreadK));
         }
      }

      int outerAstroR = r1 + 22;
      int outerCol = settled ? T.l() : P.gold.b();
      GrimoireRollPaint.runeCircle(
         surface, cx, ringCy, outerAstroR, outerAstroR, -rt * (0.22 + speed * 0.45), outerCol, settled ? 0.58 + 0.22 * breath : 0.48, 24, 5, 0, true, 1
      );

      for (int c = 0; c < 4; c++) {
         double ang = c / 4.0 * (Math.PI * 2) - rt * (0.22 + speed * 0.45);
         int fx = GrimoireRollPaint.round(cx + GrimoireRollPaint.cos(ang) * (outerAstroR + 4));
         int fy = GrimoireRollPaint.round(ringCy + GrimoireRollPaint.sin(ang) * (outerAstroR + 4));
         RaceRollPaint.gem(surface, fx, fy, 4, settled ? T : P.gold, P.ink);
      }

      GrimoireRollPaint.runeCircle(surface, cx, ringCy, r0 - 7, r0 - 7, rt * (0.32 + speed * 0.65), settled ? T.b() : P.goldDim.l(), 0.45, 0, 4, 8, false, 2);
      if (settled) {
         double[] waves = !isDevil && !isHighRare ? (power >= 0.55 ? new double[]{0.0, 0.22} : new double[]{0.0}) : new double[]{0.0, 0.18, 0.36};

         for (double delay : waves) {
            double wu = (since - delay) / 0.92;
            if (wu >= 0.0 && wu <= 1.0) {
               GrimoireRollPaint.shockRing(
                  surface,
                  cx,
                  ringCy,
                  GrimoireRollPaint.round(r0 * 0.5 + GrimoireRollRules.easeOut(wu) * (r1 + 95)),
                  !isDevil && !isHighRare ? 6 : 9,
                  T,
                  (1.0 - GrimoireRollRules.ease(wu)) * (0.55 + 0.45 * power),
                  83
               );
            }
         }

         if (isHighRare && since < 1.1) {
            double fk = 1.0 - GrimoireRollRules.ease(since / 1.1);
            int rayLen = GrimoireRollPaint.round(r1 + 28 + 60.0 * GrimoireRollRules.easeOut(since / 0.6));
            int ray = T.h() != null ? T.h() : P.gold.hOrL();
            GrimoireRollPaint.pxLine(surface, cx - rayLen, ringCy, cx + rayLen, ringCy, ray, 0.72 * fk);
            GrimoireRollPaint.pxLine(surface, cx, ringCy - rayLen, cx, ringCy + rayLen, ray, 0.72 * fk);
            int dLen = GrimoireRollPaint.round(rayLen * 0.62);
            GrimoireRollPaint.pxLine(surface, cx - dLen, ringCy - dLen, cx + dLen, ringCy + dLen, T.l(), 0.45 * fk);
            GrimoireRollPaint.pxLine(surface, cx - dLen, ringCy + dLen, cx + dLen, ringCy - dLen, T.l(), 0.45 * fk);
         }

         if (isDevil && since < 1.25) {
            double bk = 1.0 - GrimoireRollRules.ease(since / 1.25);

            for (int b = 0; b < 4; b++) {
               double ang = b * (Math.PI / 2) + 0.65;
               int rad = r1 + 64;
               GrimoireRollPaint.crackBolt(
                  surface,
                  cx,
                  ringCy,
                  cx + GrimoireRollPaint.cos(ang) * rad,
                  ringCy + GrimoireRollPaint.sin(ang) * rad * 0.85,
                  16761028,
                  12851240,
                  b * 29 + (int)Math.floor(rt * 14.0),
                  0.92 * bk
               );
            }
         }

         particles(surface, cx, ringCy, T, since, power, isDevil);
      }

      int haloR = r1 + 24;
      CloverUiThemes.Tones haloT = settled ? T : P.gold;
      double haloStr = settled ? 0.45 * power + 0.35 * kick + 0.15 * breath : 0.15 + 0.32 * speed;

      for (int j = -haloR; j <= haloR; j += 2) {
         for (int i = -haloR; i <= haloR; i += 2) {
            double d = StatSheetPaint.hypot(i, j);
            if (!(d < r1 - 2) && !(d > haloR)) {
               double k = 1.0 - (d - (r1 - 2)) / (haloR - (r1 - 2));
               if (CloverTexelSurface.hash01(cx + i, ringCy + j, 109) < k * k * haloStr) {
                  surface.blend(cx + i, ringCy + j, d < r1 + 8 ? haloT.l() : haloT.b(), 0.55 * k);
               }
            }
         }
      }

      for (int k = 0; k < 72; k++) {
         int[] p = RaceRollPaint.onCircle(cx, ringCy, orbit, (k + 0.5) / 72.0);
         surface.px(p[0], p[1], P.goldDim.b());
      }

      for (RaceRollSoundRules.Mark m : RaceRollSoundRules.marks(arcs)) {
         int[] p = RaceRollPaint.onCircle(cx, ringCy, orbit, m.turn());
         surface.px(p[0], p[1], m.edge() ? P.gold.hOrL() : P.gold.l());
      }

      RaceRollPaint.ring(surface, cx, ringCy, r0, r1, arcs, k -> toneOf(items.get(k), P), P.ink, -1);
      wheelBezel(surface, cx, ringCy, r0, r1, P);
      int litIdx = settled && targetIdx >= 0 ? targetIdx : curIdx;
      CloverUiThemes.Tones litT = toneOf(items.get(litIdx), P);
      CloverUiThemes.Tones lit = new CloverUiThemes.Tones(litT.b(), litT.l(), litT.hOrL(), CloverTexelSurface.shade(litT.hOrL(), 0.45));
      RaceRollPaint.ring(surface, cx, ringCy, r0, r1, arcs, k -> lit, P.ink, litIdx);
      if (!showDecision && w >= 640) {
         double[] mids = new double[arcs.size()];
         int[] widths = new int[arcs.size()];

         for (int k = 0; k < arcs.size(); k++) {
            RaceStatusRollPaint.Item item = items.get(k);
            mids[k] = (arcs.get(k).from() + arcs.get(k).to()) / 2.0;
            widths[k] = 12
               + CloverTexelSurface.measure(upper(item.name()), "micro", 1, 1)
               + 6
               + CloverTexelSurface.measure(GrimoireRollRules.pctLabel(item.odds()), "micro", 1, 1);
         }

         RingLabelRules.Label[] spots = RingLabelRules.ringLabels(
            mids, widths, new RingLabelRules.Ring(cx, ringCy, outerAstroR + 14, 9, 3, 4, 32, w - 4, h - 17)
         );

         for (int k = 0; k < arcs.size(); k++) {
            RaceStatusRollPaint.Item item = items.get(k);
            CloverUiThemes.Tones it = toneOf(item, P);
            int x0 = spots[k].x();
            int ly = spots[k].y();
            boolean isLit = k == litIdx;
            String name = upper(item.name());
            String pctStr = GrimoireRollRules.pctLabel(item.odds());
            if (spots[k].moved()) {
               int[] p = RaceRollPaint.onCircle(cx, ringCy, r1 + 4, mids[k]);
               GrimoireRollPaint.pxLine(surface, p[0], p[1], spots[k].side() > 0 ? x0 - 2 : x0 + widths[k] + 1, ly, it.b(), 1.0);
            }

            RaceRollPaint.gem(surface, x0 + 4, ly, isLit ? 4 : 3, it, P.ink);
            int nw = surface.type(name, x0 + 12, ly - 2, CloverTexelSurface.Text.of("micro").tracking(1).colour(isLit ? it.hOrL() : it.l()).shadow(P.ink));
            surface.type(
               pctStr, x0 + 12 + nw + 6, ly - 2, CloverTexelSurface.Text.of("micro").tracking(1).colour(isLit ? P.gold.hOrL() : P.goldDim.l()).shadow(P.ink)
            );
         }
      }

      int medalR = GrimoireRollPaint.round(r0 * 0.46);
      int my = ringCy - GrimoireRollPaint.round(r0 * 0.17);
      int medAura = medalR + 12;

      for (int j = -medAura; j <= medAura; j++) {
         for (int ix = -medAura; ix <= medAura; ix++) {
            double d = StatSheetPaint.hypot(ix, j);
            if (!(d <= medalR) && !(d > medAura)) {
               double k = 1.0 - (d - medalR) / (medAura - medalR);
               if (CloverTexelSurface.hash01(cx + ix, my + j, 113) < k * k * (0.55 + 0.25 * breath)) {
                  surface.blend(cx + ix, my + j, T.l(), 0.5 * k);
               }
            }
         }
      }

      StatSheetPaint.medallion(surface, cx, my, medalR, P, CloverTexelSurface.shade(T.d(), -0.58));
      RaceRollArt art = RaceRollArt.get();
      String[] rows = (isStatus ? art.classMarks() : art.raceLogos()).get(shown.id());
      if (rows != null) {
         Map<Character, Integer> pal = new HashMap<>();
         pal.put('o', P.ink);
         pal.put('1', CloverTexelSurface.shade(T.d(), -0.4));
         pal.put('2', T.d());
         pal.put('3', T.b());
         pal.put('4', T.l());
         pal.put('5', T.hOrL());
         pal.put('6', CloverTexelSurface.shade(T.hOrL(), 0.5));
         pal.putAll((isStatus ? art.classAccents() : art.logoAccents()).getOrDefault(shown.id(), Map.of()));
         RaceRollPaint.sprite(surface, cx, my, rows, pal, Math.max(1, Math.floorDiv(medalR * 2 - 12, 24)));
      }

      int nameY = ringCy + GrimoireRollPaint.round(r0 * 0.34);
      surface.type(
         upper(shown.name()),
         cx,
         nameY,
         CloverTexelSurface.Text.of("display").scale(2).colour(T.hOrL()).align(CloverTexelSurface.Align.CENTRE).tracking(2).shadow(P.ink)
      );
      String tagWord = isStatus ? words.say(wheel.ranked() ? "rank" : "class") : upper(shown.rarityName());
      String pctStr = GrimoireRollRules.pctLabel(shown.odds());
      int tagW = CloverTexelSurface.measure(tagWord, "micro", 1, 1) + 10;
      int pctW = CloverTexelSurface.measure(pctStr, "text", null, 1);
      int px0 = cx - (tagW + 8 + pctW >> 1);
      GrimoireRollPaint.pill(surface, tagWord, px0, nameY + 25, T, P, "micro");
      surface.type(pctStr, px0 + tagW + 8, nameY + 24, CloverTexelSurface.Text.of("text").colour(P.gold.hOrL()).shadow(P.ink));
      if (isStatus && r0 >= 96) {
         surface.type(
            words.say("mult", String.format(Locale.ROOT, "%.2f", shown.healthMult()), String.format(Locale.ROOT, "%.2f", shown.manaMult())),
            cx,
            nameY + 37,
            CloverTexelSurface.Text.of("micro").colour(P.textDim).align(CloverTexelSurface.Align.CENTRE).tracking(1).shadow(P.ink)
         );
      }

      int tailCount = speed > 0.12 ? Math.max(3, GrimoireRollPaint.round(speed * 8.0)) : 0;

      for (int ixx = tailCount; ixx >= 1; ixx--) {
         int[] p = RaceRollPaint.onCircle(cx, ringCy, orbit, turnAt(plan, o.from(), rt - ixx * 0.014));
         double a = (1.0 - (double)ixx / (tailCount + 1)) * 0.78;
         int sz = ixx <= 2 ? 3 : (ixx <= 4 ? 2 : 1);

         for (int jj = -sz; jj <= sz; jj++) {
            for (int ii = -sz; ii <= sz; ii++) {
               if (Math.abs(ii) + Math.abs(jj) <= sz) {
                  surface.blend(p[0] + ii, p[1] + jj, ixx <= 2 ? P.gold.hOrL() : T.l(), a * 0.75);
               }
            }
         }
      }

      pointerNeedle(surface, cx, ringCy, orbit, turn, P, T);
      if (kick > 0.04) {
         surface.tint(0, 0, w, h, isDevil ? 15214648 : (T.h() != null ? T.h() : P.gold.hOrL()), 0.24 * power * kick);
      }

      int headerY = Math.max(10, GrimoireRollPaint.round(h * 0.032));
      String headTitle = words.say(isStatus ? (wheel.ranked() ? "header.rank" : "header.status") : "header.race");
      int hw = Math.max(204, CloverTexelSurface.measure(headTitle, "display", 2, 1) + 28);
      surface.tint(cx - (hw >> 1), headerY - 4, hw, 26, 591621, 0.62);
      surface.type(
         headTitle, cx, headerY, CloverTexelSurface.Text.of("display").colour(P.gold.hOrL()).tracking(2).align(CloverTexelSurface.Align.CENTRE).shadow(P.ink)
      );
      surface.type(
         words.say("header.sub"), cx, headerY + 13, CloverTexelSurface.Text.of("micro").colour(P.textMute).tracking(1).align(CloverTexelSurface.Align.CENTRE)
      );
      if (showDecision) {
         int pw = Math.min(w - 32, 420);
         int ph = 110;
         int bx = cx - (pw >> 1);
         int targetBy = Math.min(h - ph - 16, ringCy + r1 + 26);
         int by = GrimoireRollPaint.round(targetBy + (1.0 - decU) * 18.0);
         StatSheetPaint.panel(surface, bx, by, pw, ph, P, "page", null, true, 53, 3, false, !isDevil && !isHighRare ? P.gold : T);
         StatSheetPaint.cornerCap(surface, bx, by, "tl", P, 10);
         StatSheetPaint.cornerCap(surface, bx + pw - 1, by, "tr", P, 10);
         StatSheetPaint.cornerCap(surface, bx, by + ph - 1, "bl", P, 10);
         StatSheetPaint.cornerCap(surface, bx + pw - 1, by + ph - 1, "br", P, 10);
         String was = upper(o.prevName());
         String now = upper(shown.name());
         surface.type(
            was.equals(now) ? words.say("rolled", now) : words.say("to", was, now),
            cx,
            by + 13,
            CloverTexelSurface.Text.of("display").colour(T.h() != null ? T.h() : P.bright).align(CloverTexelSurface.Align.CENTRE).tracking(2).shadow(P.ink)
         );
         surface.type(
            words.say(isStatus ? (wheel.ranked() ? "applied.rank" : "applied.status") : "applied.race"),
            cx,
            by + 33,
            CloverTexelSurface.Text.of("text").colour(P.textDim).align(CloverTexelSurface.Align.CENTRE)
         );
         int btnW = 180;
         int btnX = cx - (btnW >> 1);
         int btnY = by + 53;
         int btnH = 27;
         StatSheetPaint.button(surface, btnX, btnY, btnW, btnH, P, "rs.continue".equals(o.hover()) ? "primaryHover" : "primary", words.say("continue"), "micro");
         regions.add(new GrimoireRollPaint.Region("rs.continue", btnX, btnY, btnW, btnH));
         String hk = words.say("key.enter");
         String hl = words.say("continue");
         int hintW = CloverTexelSurface.measure(hk, "micro", null, 1) + 6 + 4 + CloverTexelSurface.measure(hl, "micro", 1, 1);
         int rhx = cx - (hintW >> 1);
         int rhy = by + 89;
         StatSheetPaint.keycap(surface, rhx, rhy - 2, hk, P);
         rhx += CloverTexelSurface.measure(hk, "micro", null, 1) + 10;
         surface.type(hl, rhx, rhy, CloverTexelSurface.Text.of("micro").colour(P.textMute).tracking(1));
      }

      return regions;
   }

   public record Item(String id, String name, double odds, @Nullable String rarity, @Nullable String rarityName, double healthMult, double manaMult) {
   }

   public record Options(
      @Nullable RaceRollScreenRules.Plan plan, double from, @Nullable String resultId, String prevName, double rt, double t, @Nullable String hover
   ) {
   }

   public record Wheel(boolean status, boolean ranked, List<RaceStatusRollPaint.Item> items, List<RaceRollScreenRules.Arc> arcs) {
      public int indexOf(String id) {
         for (int i = 0; i < this.items.size(); i++) {
            if (this.items.get(i).id().equals(id)) {
               return i;
            }
         }

         return -1;
      }
   }
}
