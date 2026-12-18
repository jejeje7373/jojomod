package com.blockclover.relic.place;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;

public final class GlyphRules {
   private GlyphRules() {
   }

   static int pick(PlaceDef def, long seed) {
      return def.glyphs().map(g -> new SplittableRandom(seed).nextInt(g.patterns().size())).orElse(0);
   }

   static boolean hasPath(PlaceDef.Glyphs g, int pattern) {
      if (g.cols() >= 2 && g.rows() >= 1) {
         boolean[][] seen = new boolean[g.cols() - 1][g.rows()];
         ArrayDeque<GlyphRules.Tile> queue = new ArrayDeque<>();

         for (int c = 0; c < g.cols() - 1; c++) {
            if (dark(g, pattern, c, 0)) {
               seen[c][0] = true;
               queue.add(new GlyphRules.Tile(c, 0));
            }
         }

         int[][] steps = new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

         while (!queue.isEmpty()) {
            GlyphRules.Tile t = queue.poll();
            if (t.row() == g.rows() - 1) {
               return true;
            }

            for (int[] s : steps) {
               int cx = t.col() + s[0];
               int r = t.row() + s[1];
               if (cx >= 0 && r >= 0 && cx < g.cols() - 1 && r < g.rows() && !seen[cx][r] && dark(g, pattern, cx, r)) {
                  seen[cx][r] = true;
                  queue.add(new GlyphRules.Tile(cx, r));
               }
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static boolean dark(PlaceDef.Glyphs g, int pattern, int c, int r) {
      return !g.lit(pattern, c, r) && !g.lit(pattern, c + 1, r);
   }

   public static boolean live(PlaceDef def, PlaceRun run) {
      return def.glyphs().isPresent() && RoomRules.phase(run, def.glyphs().get().room()) != RoomRules.Phase.CLEARED;
   }

   public static Optional<GlyphRules.Tile> tileAt(PlaceDef def, double x, double y, double z) {
      return def.glyphs().flatMap(g -> {
         int col = (int)Math.floor(x) - g.origin().x();
         int row = g.origin().z() - (int)Math.floor(z);
         boolean onTop = y >= g.origin().y() + 1 && y < g.origin().y() + 1.5;
         return onTop && col >= 0 && row >= 0 && col < g.cols() && row < g.rows() ? Optional.of(new GlyphRules.Tile(col, row)) : Optional.empty();
      });
   }

   public static GlyphRules.Step step(PlaceDef def, PlaceRulesData rules, PlaceRun run, GlyphRules.Tile tile, long tick) {
      if (!live(def, run)) {
         return new GlyphRules.Step(run, Optional.empty());
      } else {
         PlaceDef.Glyphs g = def.glyphs().get();
         PlaceRun.GlyphState s = run.glyphs();
         if (!g.lit(s.pattern(), tile.col(), tile.row())) {
            return new GlyphRules.Step(run, Optional.empty());
         } else {
            int key = tile.row() * g.cols() + tile.col();
            boolean east = tile.col() * 2 >= g.cols();
            String emitter = tile.row() + (east ? "e" : "w");
            Long tileAt = s.tileArmedAt().get(key);
            Long emitterAt = s.emitterArmedAt().get(emitter);
            if (tileAt != null && tick - tileAt < rules.glyph().glyphRearmTicks()) {
               return new GlyphRules.Step(run, Optional.empty());
            } else if (emitterAt != null && tick - emitterAt < rules.glyph().glyphEmitterGapTicks()) {
               return new GlyphRules.Step(run, Optional.empty());
            } else {
               HashMap<Integer, Long> tiles = new HashMap<>(s.tileArmedAt());
               tiles.put(key, tick);
               HashMap<String, Long> emitters = new HashMap<>(s.emitterArmedAt());
               emitters.put(emitter, tick);
               GlyphRules.Bolt bolt = new GlyphRules.Bolt(tile.row(), east, tick, tick + rules.glyph().glyphWarnTicks());
               ArrayList<GlyphRules.Bolt> bolts = new ArrayList<>(s.bolts());
               bolts.add(bolt);
               return new GlyphRules.Step(run.withGlyphs(new PlaceRun.GlyphState(s.pattern(), tiles, emitters, bolts)), Optional.of(bolt));
            }
         }
      }
   }

   public static GlyphRules.Fire fire(PlaceDef def, PlaceRun run, long tick) {
      PlaceRun.GlyphState s = run.glyphs();
      if (s.bolts().isEmpty()) {
         return new GlyphRules.Fire(run, List.of());
      } else {
         boolean live = live(def, run);
         ArrayList<GlyphRules.Bolt> due = new ArrayList<>();
         ArrayList<GlyphRules.Bolt> left = new ArrayList<>();

         for (GlyphRules.Bolt b : s.bolts()) {
            (b.fireAt() <= tick ? due : left).add(b);
         }

         return new GlyphRules.Fire(
            run.withGlyphs(new PlaceRun.GlyphState(s.pattern(), s.tileArmedAt(), s.emitterArmedAt(), (List<GlyphRules.Bolt>)(live ? left : List.of()))),
            (List<GlyphRules.Bolt>)(live ? due : List.of())
         );
      }
   }

   public static boolean inLane(PlaceDef def, GlyphRules.Bolt bolt, double x, double y, double z) {
      return def.glyphs().map(g -> {
         PlaceDef.Pos o = g.origin();
         return x >= o.x() && x < o.x() + g.cols() && Math.floor(z) == o.z() - bolt.row() && y >= o.y() + 1 && y < o.y() + 3;
      }).orElse(false);
   }

   public record Bolt(int row, boolean east, long armedAt, long fireAt) {
   }

   public record Fire(PlaceRun run, List<GlyphRules.Bolt> due) {
   }

   public record Step(PlaceRun run, Optional<GlyphRules.Bolt> bolt) {
   }

   public record Tile(int col, int row) {
   }
}
