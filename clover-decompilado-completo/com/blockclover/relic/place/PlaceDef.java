package com.blockclover.relic.place;

import com.blockclover.release.ReleaseRoadmap;
import com.blockclover.relic.RelicCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public record PlaceDef(
   String id,
   String build,
   PlaceDef.Box bounds,
   PlaceDef.Pos entry,
   PlaceDef.Box door,
   List<PlaceDef.Room> rooms,
   Optional<PlaceDef.Glyphs> glyphs,
   Optional<PlaceDef.Pillars> pillars,
   Optional<PlaceDef.Pos> shelf,
   Optional<PlaceDef.Box> shelfGate,
   Optional<PlaceDef.Pos> chest,
   Optional<PlaceDef.VowWall> vowWall,
   Optional<PlaceDef.Ovens> ovens,
   Optional<PlaceDef.Ropes> ropes,
   Optional<PlaceDef.Box> shortcut,
   List<PlaceDef.Pos> caches
) {
   public static final Codec<PlaceDef> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(PlaceDef::id),
            Codec.STRING.fieldOf("build").forGetter(PlaceDef::build),
            PlaceDef.Box.CODEC.fieldOf("bounds").forGetter(PlaceDef::bounds),
            PlaceDef.Pos.CODEC.fieldOf("entry").forGetter(PlaceDef::entry),
            PlaceDef.Box.CODEC.fieldOf("door").forGetter(PlaceDef::door),
            PlaceDef.Room.CODEC.listOf().fieldOf("rooms").forGetter(PlaceDef::rooms),
            PlaceDef.Glyphs.CODEC.optionalFieldOf("glyphs").forGetter(PlaceDef::glyphs),
            PlaceDef.Pillars.CODEC.optionalFieldOf("pillars").forGetter(PlaceDef::pillars),
            PlaceDef.Pos.CODEC.optionalFieldOf("shelf").forGetter(PlaceDef::shelf),
            PlaceDef.Box.CODEC.optionalFieldOf("shelfGate").forGetter(PlaceDef::shelfGate),
            PlaceDef.Pos.CODEC.optionalFieldOf("chest").forGetter(PlaceDef::chest),
            PlaceDef.VowWall.CODEC.optionalFieldOf("vowWall").forGetter(PlaceDef::vowWall),
            PlaceDef.Ovens.CODEC.optionalFieldOf("ovens").forGetter(PlaceDef::ovens),
            PlaceDef.Ropes.CODEC.optionalFieldOf("ropes").forGetter(PlaceDef::ropes),
            PlaceDef.Box.CODEC.optionalFieldOf("shortcut").forGetter(PlaceDef::shortcut),
            PlaceDef.Pos.CODEC.listOf().optionalFieldOf("caches", List.of()).forGetter(PlaceDef::caches)
         )
         .apply(i, PlaceDef::new)
   );

   public PlaceDef(
      String id,
      String build,
      PlaceDef.Box bounds,
      PlaceDef.Pos entry,
      PlaceDef.Box door,
      List<PlaceDef.Room> rooms,
      Optional<PlaceDef.Glyphs> glyphs,
      Optional<PlaceDef.Pillars> pillars,
      Optional<PlaceDef.Pos> shelf,
      Optional<PlaceDef.Box> shelfGate,
      Optional<PlaceDef.Pos> chest,
      Optional<PlaceDef.VowWall> vowWall,
      Optional<PlaceDef.Ovens> ovens,
      Optional<PlaceDef.Ropes> ropes,
      Optional<PlaceDef.Box> shortcut,
      List<PlaceDef.Pos> caches
   ) {
      rooms = List.copyOf(rooms);
      caches = List.copyOf(caches);
      this.id = id;
      this.build = build;
      this.bounds = bounds;
      this.entry = entry;
      this.door = door;
      this.rooms = rooms;
      this.glyphs = glyphs;
      this.pillars = pillars;
      this.shelf = shelf;
      this.shelfGate = shelfGate;
      this.chest = chest;
      this.vowWall = vowWall;
      this.ovens = ovens;
      this.ropes = ropes;
      this.shortcut = shortcut;
      this.caches = caches;
   }

   public boolean released(List<ReleaseRoadmap.Area> areas) {
      return ReleaseRoadmap.covers(areas, this.bounds.min.x, this.bounds.min.z, this.bounds.max.x + 1.0, this.bounds.max.z + 1.0)
         && ReleaseRoadmap.contains(areas, this.door.centerX(), this.door.centerZ())
         && ReleaseRoadmap.contains(areas, this.entry.x + 0.5, this.entry.z + 0.5);
   }

   public Optional<PlaceDef.Room> room(String roomId) {
      return this.rooms.stream().filter(r -> r.id().equals(roomId)).findFirst();
   }

   public record Box(PlaceDef.Pos min, PlaceDef.Pos max) {
      public static final Codec<PlaceDef.Box> CODEC = Codec.INT
         .listOf()
         .comapFlatMap(
            l -> l.size() == 6
               ? DataResult.success(
                  new PlaceDef.Box(
                     new PlaceDef.Pos((Integer)l.get(0), (Integer)l.get(1), (Integer)l.get(2)),
                     new PlaceDef.Pos((Integer)l.get(3), (Integer)l.get(4), (Integer)l.get(5))
                  )
               )
               : DataResult.error(() -> "a box is [x1, y1, z1, x2, y2, z2], got " + l),
            b -> List.of(b.min.x, b.min.y, b.min.z, b.max.x, b.max.y, b.max.z)
         );

      public Box(PlaceDef.Pos min, PlaceDef.Pos max) {
         PlaceDef.Pos lo = new PlaceDef.Pos(Math.min(min.x, max.x), Math.min(min.y, max.y), Math.min(min.z, max.z));
         max = new PlaceDef.Pos(Math.max(min.x, max.x), Math.max(min.y, max.y), Math.max(min.z, max.z));
         this.min = lo;
         this.max = max;
      }

      public boolean contains(double x, double y, double z) {
         return x >= this.min.x && x < this.max.x + 1 && y >= this.min.y && y < this.max.y + 1 && z >= this.min.z && z < this.max.z + 1;
      }

      public double centerX() {
         return (this.min.x + this.max.x + 1) / 2.0;
      }

      public double centerZ() {
         return (this.min.z + this.max.z + 1) / 2.0;
      }

      public List<PlaceDef.Pos> cells() {
         ArrayList<PlaceDef.Pos> out = new ArrayList<>();

         for (int x = this.min.x; x <= this.max.x; x++) {
            for (int y = this.min.y; y <= this.max.y; y++) {
               for (int z = this.min.z; z <= this.max.z; z++) {
                  out.add(new PlaceDef.Pos(x, y, z));
               }
            }
         }

         return out;
      }
   }

   public record Gate(PlaceDef.GateKind kind, PlaceDef.Box box) {
      static final Codec<PlaceDef.Gate> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               RelicCodecs.enumCodec(PlaceDef.GateKind.class).fieldOf("kind").forGetter(PlaceDef.Gate::kind),
               PlaceDef.Box.CODEC.fieldOf("box").forGetter(PlaceDef.Gate::box)
            )
            .apply(i, PlaceDef.Gate::new)
      );
   }

   public static enum GateKind {
      BACK,
      FORWARD,
      SEAL;
   }

   public record Glyphs(String room, PlaceDef.Pos origin, int cols, int rows, List<List<String>> patterns) {
      static final Codec<PlaceDef.Glyphs> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.STRING.fieldOf("room").forGetter(PlaceDef.Glyphs::room),
               PlaceDef.Pos.CODEC.fieldOf("origin").forGetter(PlaceDef.Glyphs::origin),
               Codec.INT.fieldOf("cols").forGetter(PlaceDef.Glyphs::cols),
               Codec.INT.fieldOf("rows").forGetter(PlaceDef.Glyphs::rows),
               Codec.STRING.listOf().listOf().fieldOf("patterns").forGetter(PlaceDef.Glyphs::patterns)
            )
            .apply(i, PlaceDef.Glyphs::new)
      );

      public Glyphs(String room, PlaceDef.Pos origin, int cols, int rows, List<List<String>> patterns) {
         patterns = patterns.stream().map(List::copyOf).toList();
         this.room = room;
         this.origin = origin;
         this.cols = cols;
         this.rows = rows;
         this.patterns = patterns;
      }

      public boolean lit(int pattern, int col, int row) {
         return this.patterns.get(pattern).get(this.rows - 1 - row).charAt(col) == '#';
      }

      public PlaceDef.Pos tile(int col, int row) {
         return new PlaceDef.Pos(this.origin.x + col, this.origin.y, this.origin.z - row);
      }
   }

   public record Oven(PlaceDef.Pos mouth, double yaw) {
      static final Codec<PlaceDef.Oven> CODEC = RecordCodecBuilder.create(
         i -> i.group(PlaceDef.Pos.CODEC.fieldOf("mouth").forGetter(PlaceDef.Oven::mouth), Codec.DOUBLE.fieldOf("yaw").forGetter(PlaceDef.Oven::yaw))
            .apply(i, PlaceDef.Oven::new)
      );
   }

   public record Ovens(String room, List<PlaceDef.Oven> list) {
      static final Codec<PlaceDef.Ovens> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.STRING.fieldOf("room").forGetter(PlaceDef.Ovens::room), PlaceDef.Oven.CODEC.listOf().fieldOf("list").forGetter(PlaceDef.Ovens::list)
            )
            .apply(i, PlaceDef.Ovens::new)
      );

      public Ovens(String room, List<PlaceDef.Oven> list) {
         list = List.copyOf(list);
         this.room = room;
         this.list = list;
      }
   }

   public record Pillar(String id, PlaceDef.Pos pos, String solution) {
      static final Codec<PlaceDef.Pillar> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.STRING.fieldOf("id").forGetter(PlaceDef.Pillar::id),
               PlaceDef.Pos.CODEC.fieldOf("pos").forGetter(PlaceDef.Pillar::pos),
               Codec.STRING.fieldOf("solution").forGetter(PlaceDef.Pillar::solution)
            )
            .apply(i, PlaceDef.Pillar::new)
      );
   }

   public record Pillars(String room, PlaceDef.Pos door, List<PlaceDef.Pillar> list) {
      static final Codec<PlaceDef.Pillars> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.STRING.fieldOf("room").forGetter(PlaceDef.Pillars::room),
               PlaceDef.Pos.CODEC.fieldOf("door").forGetter(PlaceDef.Pillars::door),
               PlaceDef.Pillar.CODEC.listOf().fieldOf("list").forGetter(PlaceDef.Pillars::list)
            )
            .apply(i, PlaceDef.Pillars::new)
      );

      public Pillars(String room, PlaceDef.Pos door, List<PlaceDef.Pillar> list) {
         list = List.copyOf(list);
         this.room = room;
         this.door = door;
         this.list = list;
      }
   }

   public record Pos(int x, int y, int z) {
      public static final Codec<PlaceDef.Pos> CODEC = Codec.INT
         .listOf()
         .comapFlatMap(
            l -> l.size() == 3
               ? DataResult.success(new PlaceDef.Pos((Integer)l.get(0), (Integer)l.get(1), (Integer)l.get(2)))
               : DataResult.error(() -> "a position is [x, y, z], got " + l),
            p -> List.of(p.x, p.y, p.z)
         );
   }

   public record Room(String id, PlaceDef.Box box, Optional<PlaceDef.Trigger> trigger, List<PlaceDef.Gate> gates, boolean boss) {
      static final Codec<PlaceDef.Room> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.STRING.fieldOf("id").forGetter(PlaceDef.Room::id),
               PlaceDef.Box.CODEC.fieldOf("box").forGetter(PlaceDef.Room::box),
               PlaceDef.Trigger.CODEC.optionalFieldOf("trigger").forGetter(PlaceDef.Room::trigger),
               PlaceDef.Gate.CODEC.listOf().optionalFieldOf("gates", List.of()).forGetter(PlaceDef.Room::gates),
               Codec.BOOL.optionalFieldOf("boss", false).forGetter(PlaceDef.Room::boss)
            )
            .apply(i, PlaceDef.Room::new)
      );

      public Room(String id, PlaceDef.Box box, Optional<PlaceDef.Trigger> trigger, List<PlaceDef.Gate> gates, boolean boss) {
         gates = List.copyOf(gates);
         this.id = id;
         this.box = box;
         this.trigger = trigger;
         this.gates = gates;
         this.boss = boss;
      }
   }

   public record Rope(String id, PlaceDef.Pos cell, PlaceDef.Pos bell) {
      static final Codec<PlaceDef.Rope> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.STRING.fieldOf("id").forGetter(PlaceDef.Rope::id),
               PlaceDef.Pos.CODEC.fieldOf("cell").forGetter(PlaceDef.Rope::cell),
               PlaceDef.Pos.CODEC.fieldOf("bell").forGetter(PlaceDef.Rope::bell)
            )
            .apply(i, PlaceDef.Rope::new)
      );
   }

   public record Ropes(String room, List<PlaceDef.Rope> list) {
      static final Codec<PlaceDef.Ropes> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               Codec.STRING.fieldOf("room").forGetter(PlaceDef.Ropes::room), PlaceDef.Rope.CODEC.listOf().fieldOf("list").forGetter(PlaceDef.Ropes::list)
            )
            .apply(i, PlaceDef.Ropes::new)
      );

      public Ropes(String room, List<PlaceDef.Rope> list) {
         list = List.copyOf(list);
         this.room = room;
         this.list = list;
      }
   }

   public record Trigger(Optional<PlaceDef.Pos> rune, double radius, Optional<PlaceDef.Box> line) {
      static final Codec<PlaceDef.Trigger> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               PlaceDef.Pos.CODEC.optionalFieldOf("rune").forGetter(PlaceDef.Trigger::rune),
               Codec.DOUBLE.optionalFieldOf("radius", 0.0).forGetter(PlaceDef.Trigger::radius),
               PlaceDef.Box.CODEC.optionalFieldOf("line").forGetter(PlaceDef.Trigger::line)
            )
            .apply(i, PlaceDef.Trigger::new)
      );

      public boolean trips(double x, double y, double z) {
         if (!this.rune.isPresent()) {
            return this.line.<Boolean>map(b -> b.contains(x, y, z)).orElse(false);
         } else {
            PlaceDef.Pos r = this.rune.get();
            double dx = x - (r.x + 0.5);
            double dz = z - (r.z + 0.5);
            return dx * dx + dz * dz <= this.radius * this.radius && Math.abs(y - r.y) < 2.0;
         }
      }
   }

   public record VowWall(PlaceDef.Box box, Map<String, String> swap, List<PlaceDef.Pos> lecterns, Map<String, PlaceDef.Box> reliefs) {
      static final Codec<PlaceDef.VowWall> CODEC = RecordCodecBuilder.create(
         i -> i.group(
               PlaceDef.Box.CODEC.fieldOf("box").forGetter(PlaceDef.VowWall::box),
               Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("swap").forGetter(PlaceDef.VowWall::swap),
               PlaceDef.Pos.CODEC.listOf().fieldOf("lecterns").forGetter(PlaceDef.VowWall::lecterns),
               Codec.unboundedMap(Codec.STRING, PlaceDef.Box.CODEC).fieldOf("reliefs").forGetter(PlaceDef.VowWall::reliefs)
            )
            .apply(i, PlaceDef.VowWall::new)
      );

      public VowWall(PlaceDef.Box box, Map<String, String> swap, List<PlaceDef.Pos> lecterns, Map<String, PlaceDef.Box> reliefs) {
         swap = Map.copyOf(swap);
         lecterns = List.copyOf(lecterns);
         reliefs = Map.copyOf(reliefs);
         this.box = box;
         this.swap = swap;
         this.lecterns = lecterns;
         this.reliefs = reliefs;
      }
   }
}
