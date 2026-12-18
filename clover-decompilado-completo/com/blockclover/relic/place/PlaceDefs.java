package com.blockclover.relic.place;

import com.blockclover.relic.RelicDefs;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public record PlaceDefs(Map<String, PlaceDef> places, PlaceRulesData rules) {
   public static PlaceDefs load(Map<String, String> placeFiles, @Nullable String rulesJson) {
      ArrayList<String> errors = new ArrayList<>();
      PlaceRulesData rules = null;
      if (rulesJson == null) {
         errors.add("relic/place_rules.json is missing");
      } else {
         try {
            rules = RelicDefs.parse(PlaceRulesData.CODEC, rulesJson, "place_rules");
            List<String> bad = rules.problems();
            if (!bad.isEmpty()) {
               errors.add("relic/place_rules: " + String.join("; ", bad));
            }
         } catch (RuntimeException var10) {
            errors.add(failed("place_rules", var10));
         }
      }

      LinkedHashMap<String, PlaceDef> places = new LinkedHashMap<>();

      for (Entry<String, String> file : placeFiles.entrySet()) {
         try {
            PlaceDef d = RelicDefs.parse(PlaceDef.CODEC, file.getValue(), "places/" + file.getKey());
            List<String> p = problems(d, rules);
            if (!d.id().equals(file.getKey())) {
               p.add("id " + d.id() + " does not match the file name " + file.getKey());
            }

            if (p.isEmpty()) {
               places.put(file.getKey(), d);
            } else {
               errors.add("relic/places/" + file.getKey() + ": " + String.join("; ", p));
            }
         } catch (RuntimeException var9) {
            errors.add(failed("places/" + file.getKey(), var9));
         }
      }

      if (!errors.isEmpty()) {
         throw new IllegalArgumentException(String.join(" | ", errors));
      } else {
         return new PlaceDefs(Map.copyOf(places), rules);
      }
   }

   private static String failed(String file, RuntimeException e) {
      return e instanceof IllegalArgumentException ? e.getMessage() : "relic/" + file + ": " + e.getMessage();
   }

   static List<String> problems(PlaceDef d, @Nullable PlaceRulesData rules) {
      ArrayList<String> p = new ArrayList<>();
      if (!RelicDefs.snake(d.id())) {
         p.add("id " + d.id() + " is not snake_case");
      }

      if (d.build().isBlank()) {
         p.add("build is empty");
      }

      if (d.rooms().isEmpty()) {
         p.add("no rooms");
      }

      if (!in(d.bounds(), d.entry())) {
         p.add("entry is outside the place bounds");
      }

      if (!in(d.bounds(), d.door())) {
         p.add("door is outside the place bounds");
      }

      HashSet<String> ids = new HashSet<>();

      for (PlaceDef.Room r : d.rooms()) {
         if (!ids.add(r.id())) {
            p.add("room " + r.id() + " twice");
         }

         if (!in(d.bounds(), r.box())) {
            p.add("room " + r.id() + " is outside the place bounds");
         }

         r.trigger().ifPresent(t -> {
            if (t.rune().isPresent() == t.line().isPresent()) {
               p.add("room " + r.id() + ": a trigger is a rune or a line, not both or neither");
            }

            if (t.rune().isPresent() && t.radius() <= 0.0) {
               p.add("room " + r.id() + ": rune radius is not above 0");
            }

            t.rune().filter(pos -> !in(r.box(), pos)).ifPresent(pos -> p.add("room " + r.id() + ": trigger rune is outside the room"));
            t.line().filter(b -> !in(r.box(), b)).ifPresent(b -> p.add("room " + r.id() + ": trigger line is outside the room"));
         });
         r.gates().stream().filter(g -> !touches(r.box(), g.box())).forEach(g -> p.add("room " + r.id() + ": " + g.kind() + " gate does not touch the room"));
         if (r.boss() ? d.shortcut().isEmpty() : r.gates().stream().allMatch(g -> g.kind() == PlaceDef.GateKind.SEAL)) {
            p.add("room " + r.id() + " has no way out (" + (r.boss() ? "boss room and no shortcut" : "no back or forward gate") + ")");
         }

         if (r.gates().stream().anyMatch(g -> g.kind() == PlaceDef.GateKind.SEAL) && d.pillars().isEmpty()) {
            p.add("room " + r.id() + " has a seal gate but the place has no pillars");
         }
      }

      d.glyphs()
         .ifPresent(
            g -> {
               room(d, g.room(), "glyphs", p)
                  .filter(rx -> !in(rx.box(), g.origin()) || !in(rx.box(), g.tile(g.cols() - 1, g.rows() - 1)))
                  .ifPresent(rx -> p.add("glyph grid is outside room " + rx.id()));
               if (g.cols() < 1 || g.rows() < 1) {
                  p.add("glyph grid " + g.cols() + "x" + g.rows() + " is empty");
               }

               if (g.patterns().isEmpty()) {
                  p.add("no glyph patterns");
               }

               for (int i = 0; i < g.patterns().size(); i++) {
                  List<String> rows = g.patterns().get(i);
                  if (rows.size() != g.rows() || rows.stream().anyMatch(s -> s.length() != g.cols() || !s.matches("[#.]*"))) {
                     p.add("glyph pattern " + i + " is not " + g.rows() + " rows of " + g.cols() + " '#'/'.' tiles");
                  } else if (!GlyphRules.hasPath(g, i)) {
                     p.add("glyph pattern " + i + " has no dark path from the south row to the north row");
                  }
               }
            }
         );
      d.pillars().ifPresent(ps -> {
         room(d, ps.room(), "pillars", p).ifPresent(rx -> {
            if (!in(rx.box(), ps.door())) {
               p.add("pillar door is outside room " + rx.id());
            }

            ps.list().stream().filter(plx -> !in(rx.box(), plx.pos())).forEach(plx -> p.add("pillar " + plx.id() + " is outside room " + rx.id()));
         });
         if (ps.list().size() < 2) {
            p.add("fewer than 2 pillars (a run starts with at least 2 wrong)");
         }

         HashSet<String> pids = new HashSet<>();

         for (PlaceDef.Pillar pl : ps.list()) {
            if (!pids.add(pl.id())) {
               p.add("pillar " + pl.id() + " twice");
            }

            if (PillarRules.Face.of(pl.solution()).isEmpty()) {
               p.add("pillar " + pl.id() + ": solution " + pl.solution() + " is not shield, wall or chain");
            }
         }
      });
      if (d.chest().isPresent() && d.shelf().isEmpty()) {
         p.add("a chest without its shelf can never be reached");
      }

      d.vowWall().ifPresent(w -> w.reliefs().forEach((k, b) -> {
         if (!k.startsWith("tome_")) {
            p.add("vow relief " + k + " is not a tome id");
         }

         int[] size = new int[]{b.max().x() - b.min().x() + 1, b.max().y() - b.min().y() + 1, b.max().z() - b.min().z() + 1};
         Arrays.sort(size);
         if (size[0] != 1 || size[1] != 3 || size[2] != 3) {
            p.add("vow relief " + k + " is not 3x3");
         }

         if (!in(w.box(), b)) {
            p.add("vow relief " + k + " is outside the vow wall");
         }
      }));
      d.ovens().ifPresent(o -> {
         Optional<PlaceDef.Room> rx = room(d, o.room(), "ovens", p);
         if (o.list().isEmpty()) {
            p.add("no ovens");
         } else {
            rx.ifPresent(room -> {
               o.list().stream().filter(ov -> !in(room.box(), ov.mouth())).forEach(ov -> p.add("oven " + ov.mouth() + " is outside room " + room.id()));
               if (rules != null && !OvenRules.centreLaneSafe(o, room, rules)) {
                  p.add("ovens: the centre lane of " + room.id() + " (back gate to forward gate) is not outside every cone (no safe lane)");
               }
            });
         }
      });
      d.ropes()
         .ifPresent(
            rs -> {
               room(d, rs.room(), "ropes", p)
                  .ifPresent(
                     rx -> rs.list()
                        .stream()
                        .filter(rope -> !in(rx.box(), rope.cell()) || !in(rx.box(), rope.bell()))
                        .forEach(rope -> p.add("rope " + rope.id() + " is outside room " + rx.id()))
                  );
               if (rs.list().stream().map(PlaceDef.Rope::id).distinct().count() != rs.list().size()) {
                  p.add("a rope id twice");
               }
            }
         );
      d.caches().stream().filter(c -> !in(d.bounds(), c)).forEach(c -> p.add("cache " + c + " is outside the place bounds"));
      return p;
   }

   private static boolean in(PlaceDef.Box box, PlaceDef.Pos pos) {
      return box.contains(pos.x() + 0.5, pos.y() + 0.5, pos.z() + 0.5);
   }

   private static boolean in(PlaceDef.Box box, PlaceDef.Box inner) {
      return in(box, inner.min()) && in(box, inner.max());
   }

   private static boolean touches(PlaceDef.Box room, PlaceDef.Box gate) {
      PlaceDef.Pos a = room.min();
      PlaceDef.Pos b = room.max();
      PlaceDef.Pos c = gate.min();
      PlaceDef.Pos e = gate.max();
      return c.x() <= b.x() + 1 && e.x() >= a.x() - 1 && c.y() <= b.y() + 1 && e.y() >= a.y() - 1 && c.z() <= b.z() + 1 && e.z() >= a.z() - 1;
   }

   private static Optional<PlaceDef.Room> room(PlaceDef d, String id, String what, List<String> p) {
      Optional<PlaceDef.Room> r = d.room(id);
      if (r.isEmpty()) {
         p.add(what + ": no room " + id);
      }

      return r;
   }
}
