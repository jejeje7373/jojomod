package com.blockclover.relic.place;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record PlaceRun(
   String runId,
   String placeId,
   Map<String, PlaceRun.RoomState> rooms,
   PlaceRun.GlyphState glyphs,
   PlaceRun.PillarState pillars,
   boolean shelfOpen,
   boolean won,
   Map<UUID, String> chosen,
   Map<String, Long> ropeRungAt,
   Map<UUID, Long> leavingSince,
   Map<String, Set<UUID>> actors
) {
   public PlaceRun(
      String runId,
      String placeId,
      Map<String, PlaceRun.RoomState> rooms,
      PlaceRun.GlyphState glyphs,
      PlaceRun.PillarState pillars,
      boolean shelfOpen,
      boolean won,
      Map<UUID, String> chosen,
      Map<String, Long> ropeRungAt,
      Map<UUID, Long> leavingSince,
      Map<String, Set<UUID>> actors
   ) {
      rooms = Map.copyOf(rooms);
      chosen = Map.copyOf(chosen);
      ropeRungAt = Map.copyOf(ropeRungAt);
      leavingSince = Map.copyOf(leavingSince);
      actors = Map.copyOf(actors);
      this.runId = runId;
      this.placeId = placeId;
      this.rooms = rooms;
      this.glyphs = glyphs;
      this.pillars = pillars;
      this.shelfOpen = shelfOpen;
      this.won = won;
      this.chosen = chosen;
      this.ropeRungAt = ropeRungAt;
      this.leavingSince = leavingSince;
      this.actors = actors;
   }

   public static PlaceRun fresh(String runId, PlaceDef def, long seed) {
      HashMap<String, PlaceRun.RoomState> rooms = new HashMap<>();
      def.rooms().forEach(r -> rooms.put(r.id(), PlaceRun.RoomState.DORMANT));
      return new PlaceRun(
         runId,
         def.id(),
         rooms,
         new PlaceRun.GlyphState(GlyphRules.pick(def, seed), Map.of(), Map.of(), List.of()),
         new PlaceRun.PillarState(PillarRules.startFaces(def, seed), Map.of(), false, 0),
         false,
         false,
         Map.of(),
         Map.of(),
         Map.of(),
         Map.of()
      );
   }

   public PlaceRun.RoomState room(String roomId) {
      return this.rooms.getOrDefault(roomId, PlaceRun.RoomState.DORMANT);
   }

   PlaceRun withRoom(String roomId, PlaceRun.RoomState state) {
      HashMap<String, PlaceRun.RoomState> next = new HashMap<>(this.rooms);
      next.put(roomId, state);
      return new PlaceRun(
         this.runId, this.placeId, next, this.glyphs, this.pillars, this.shelfOpen, this.won, this.chosen, this.ropeRungAt, this.leavingSince, this.actors
      );
   }

   PlaceRun withGlyphs(PlaceRun.GlyphState g) {
      return new PlaceRun(
         this.runId, this.placeId, this.rooms, g, this.pillars, this.shelfOpen, this.won, this.chosen, this.ropeRungAt, this.leavingSince, this.actors
      );
   }

   PlaceRun withPillars(PlaceRun.PillarState p) {
      return new PlaceRun(
         this.runId, this.placeId, this.rooms, this.glyphs, p, this.shelfOpen, this.won, this.chosen, this.ropeRungAt, this.leavingSince, this.actors
      );
   }

   PlaceRun withShelfOpen() {
      return new PlaceRun(
         this.runId, this.placeId, this.rooms, this.glyphs, this.pillars, true, this.won, this.chosen, this.ropeRungAt, this.leavingSince, this.actors
      );
   }

   PlaceRun withWon() {
      return new PlaceRun(
         this.runId, this.placeId, this.rooms, this.glyphs, this.pillars, this.shelfOpen, true, this.chosen, this.ropeRungAt, this.leavingSince, this.actors
      );
   }

   PlaceRun withChosen(UUID player, String tomeId) {
      HashMap<UUID, String> next = new HashMap<>(this.chosen);
      next.put(player, tomeId);
      return new PlaceRun(
         this.runId, this.placeId, this.rooms, this.glyphs, this.pillars, this.shelfOpen, this.won, next, this.ropeRungAt, this.leavingSince, this.actors
      );
   }

   PlaceRun withRopeRung(String ropeId, long tick) {
      HashMap<String, Long> next = new HashMap<>(this.ropeRungAt);
      next.put(ropeId, tick);
      return new PlaceRun(
         this.runId, this.placeId, this.rooms, this.glyphs, this.pillars, this.shelfOpen, this.won, this.chosen, next, this.leavingSince, this.actors
      );
   }

   public PlaceRun withActors(String roomId, @Nullable Set<UUID> ids) {
      HashMap<String, Set<UUID>> next = new HashMap<>(this.actors);
      if (ids == null) {
         next.remove(roomId);
      } else {
         next.put(roomId, Set.copyOf(ids));
      }

      return new PlaceRun(
         this.runId, this.placeId, this.rooms, this.glyphs, this.pillars, this.shelfOpen, this.won, this.chosen, this.ropeRungAt, this.leavingSince, next
      );
   }

   PlaceRun withLeaving(Map<UUID, Long> leaving) {
      return new PlaceRun(
         this.runId, this.placeId, this.rooms, this.glyphs, this.pillars, this.shelfOpen, this.won, this.chosen, this.ropeRungAt, leaving, this.actors
      );
   }

   public record GlyphState(int pattern, Map<Integer, Long> tileArmedAt, Map<String, Long> emitterArmedAt, List<GlyphRules.Bolt> bolts) {
      public GlyphState(int pattern, Map<Integer, Long> tileArmedAt, Map<String, Long> emitterArmedAt, List<GlyphRules.Bolt> bolts) {
         tileArmedAt = Map.copyOf(tileArmedAt);
         emitterArmedAt = Map.copyOf(emitterArmedAt);
         bolts = List.copyOf(bolts);
         this.pattern = pattern;
         this.tileArmedAt = tileArmedAt;
         this.emitterArmedAt = emitterArmedAt;
         this.bolts = bolts;
      }
   }

   public record PillarState(Map<String, PillarRules.Face> faces, Map<String, Long> busyUntil, boolean doorOpen, int wrongTries) {
      public PillarState(Map<String, PillarRules.Face> faces, Map<String, Long> busyUntil, boolean doorOpen, int wrongTries) {
         faces = Map.copyOf(faces);
         busyUntil = Map.copyOf(busyUntil);
         this.faces = faces;
         this.busyUntil = busyUntil;
         this.doorOpen = doorOpen;
         this.wrongTries = wrongTries;
      }
   }

   public record RoomState(RoomRules.Phase phase, long trippedAt, long lastSeen) {
      public static final PlaceRun.RoomState DORMANT = new PlaceRun.RoomState(RoomRules.Phase.DORMANT, 0L, 0L);
   }
}
