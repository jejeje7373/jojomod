package com.blockclover.relic.place;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class PlaceOverlay {
   private PlaceOverlay() {
   }

   public static List<PlaceOverlay.Mark> of(PlaceDef def, PlaceRulesData rules, PlaceRun run, long tick) {
      ArrayList<PlaceOverlay.Mark> out = new ArrayList<>();

      for (PlaceDef.Room r : def.rooms()) {
         if (RoomRules.phase(run, r.id()) != RoomRules.Phase.DORMANT) {
            r.trigger().flatMap(PlaceDef.Trigger::rune).ifPresent(p -> out.add(new PlaceOverlay.Mark(p, "wake_rune_lit")));
         }
      }

      if (GlyphRules.live(def, run)) {
         PlaceDef.Glyphs g = def.glyphs().get();

         for (int row = 0; row < g.rows(); row++) {
            for (int col = 0; col < g.cols(); col++) {
               if (g.lit(run.glyphs().pattern(), col, row)) {
                  out.add(new PlaceOverlay.Mark(g.tile(col, row), "glyph_lit"));
               }
            }
         }
      }

      def.pillars().ifPresent(ps -> {
         for (PlaceDef.Pillar p : ps.list()) {
            PillarRules.Face f = run.pillars().faces().get(p.id());
            if (f != null) {
               out.add(new PlaceOverlay.Mark(p.pos(), "pillar_" + p.id() + "_" + f.key()));
            }
         }

         if (run.pillars().doorOpen()) {
            out.add(new PlaceOverlay.Mark(ps.door(), "seal_door_open"));
         }
      });
      if (run.shelfOpen()) {
         def.shelf().ifPresent(p -> out.add(new PlaceOverlay.Mark(p, "shelf_open")));
      }

      if (VaultRules.wallAwake(def, run)) {
         PlaceDef.VowWall w = def.vowWall().get();
         w.box().cells().forEach(p -> out.add(new PlaceOverlay.Mark(p, "vow_wall_awake")));
         w.lecterns().forEach(p -> out.add(new PlaceOverlay.Mark(p, "lectern_lit")));
      }

      if (VaultRules.shortcutOpen(run)) {
         def.shortcut().ifPresent(b -> b.cells().forEach(p -> out.add(new PlaceOverlay.Mark(p, "shortcut_open"))));
      }

      OvenRules.flare(def, rules, run, tick).ifPresent(f -> out.add(new PlaceOverlay.Mark(def.ovens().get().list().get(f.oven()).mouth(), "oven_glow")));
      return out;
   }

   public static List<PlaceOverlay.Mark> picker(PlaceDef def, PlaceRun run, UUID player) {
      String tome = run.chosen().get(player);
      return tome != null && run.won()
         ? def.vowWall()
            .map(w -> w.reliefs().get(tome))
            .map(b -> b.cells().stream().map(p -> new PlaceOverlay.Mark(p, "vow_relief_chosen")).toList())
            .orElse(List.of())
         : List.of();
   }

   public record Mark(PlaceDef.Pos pos, String key) {
   }
}
