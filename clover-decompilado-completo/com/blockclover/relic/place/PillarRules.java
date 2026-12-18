package com.blockclover.relic.place;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;

public final class PillarRules {
   private PillarRules() {
   }

   static Map<String, PillarRules.Face> startFaces(PlaceDef def, long seed) {
      if (def.pillars().isEmpty()) {
         return Map.of();
      } else {
         List<PlaceDef.Pillar> list = def.pillars().get().list();
         SplittableRandom rnd = new SplittableRandom(seed ^ -7046029254386353131L);
         HashMap<String, PillarRules.Face> faces = new HashMap<>();

         do {
            faces.clear();

            for (PlaceDef.Pillar p : list) {
               faces.put(p.id(), PillarRules.Face.values()[rnd.nextInt(PillarRules.Face.values().length)]);
            }
         } while (wrong(list, faces) < Math.min(2, list.size()));

         return faces;
      }
   }

   static int wrong(List<PlaceDef.Pillar> list, Map<String, PillarRules.Face> faces) {
      return (int)list.stream().filter(p -> PillarRules.Face.of(p.solution()).orElse(null) != faces.get(p.id())).count();
   }

   public static PillarRules.Turn turn(PlaceRulesData rules, PlaceRun run, String pillarId, long tick) {
      PlaceRun.PillarState s = run.pillars();
      PillarRules.Face face = s.faces().get(pillarId);
      if (face != null && !s.doorOpen() && tick >= s.busyUntil().getOrDefault(pillarId, Long.MIN_VALUE)) {
         HashMap<String, PillarRules.Face> faces = new HashMap<>(s.faces());
         faces.put(pillarId, face.next());
         HashMap<String, Long> busy = new HashMap<>(s.busyUntil());
         busy.put(pillarId, tick + rules.vault().pillarTurnTicks());
         return new PillarRules.Turn(run.withPillars(new PlaceRun.PillarState(faces, busy, false, s.wrongTries())), true);
      } else {
         return new PillarRules.Turn(run, false);
      }
   }

   public static PillarRules.Settle settle(PlaceDef def, PlaceRun run, long tick) {
      PlaceRun.PillarState s = run.pillars();
      return !s.doorOpen()
            && !def.pillars().isEmpty()
            && !s.busyUntil().values().stream().anyMatch(t -> tick < t)
            && wrong(def.pillars().get().list(), s.faces()) <= 0
         ? new PillarRules.Settle(run.withPillars(new PlaceRun.PillarState(s.faces(), s.busyUntil(), true, s.wrongTries())), true)
         : new PillarRules.Settle(run, false);
   }

   public static PillarRules.Door useDoor(PlaceDef def, PlaceRulesData rules, PlaceRun run, long tick) {
      run = settle(def, run, tick).run();
      PlaceRun.PillarState s = run.pillars();
      if (s.doorOpen()) {
         return new PillarRules.Door(run, PillarRules.DoorUse.OPEN);
      } else if (def.pillars().isPresent() && wrong(def.pillars().get().list(), s.faces()) == 0) {
         return new PillarRules.Door(run, PillarRules.DoorUse.WAIT);
      } else {
         int tries = s.wrongTries() + 1;
         return new PillarRules.Door(
            run.withPillars(new PlaceRun.PillarState(s.faces(), s.busyUntil(), false, tries)),
            tries >= rules.vault().pillarHintAfter() ? PillarRules.DoorUse.HINT : PillarRules.DoorUse.CHIME
         );
      }
   }

   public record Door(PlaceRun run, PillarRules.DoorUse use) {
   }

   public static enum DoorUse {
      OPEN,
      WAIT,
      CHIME,
      HINT;
   }

   public static enum Face {
      SHIELD,
      WALL,
      CHAIN;

      public PillarRules.Face next() {
         return values()[(this.ordinal() + 1) % values().length];
      }

      public static Optional<PillarRules.Face> of(String name) {
         for (PillarRules.Face f : values()) {
            if (f.name().equalsIgnoreCase(name)) {
               return Optional.of(f);
            }
         }

         return Optional.empty();
      }

      public String key() {
         return this.name().toLowerCase(Locale.ROOT);
      }
   }

   public record Settle(PlaceRun run, boolean opened) {
   }

   public record Turn(PlaceRun run, boolean turned) {
   }
}
