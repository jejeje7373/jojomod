package com.blockclover.relic.place;

public final class RoomRules {
   private RoomRules() {
   }

   public static RoomRules.Phase phase(PlaceRun run, String roomId) {
      return run.room(roomId).phase();
   }

   public static RoomRules.Update trip(PlaceDef def, PlaceRun run, String roomId, long tick) {
      PlaceDef.Room room = def.room(roomId).orElse(null);
      return room != null && !room.boss() && !room.trigger().isEmpty() && phase(run, roomId) == RoomRules.Phase.DORMANT
         ? new RoomRules.Update(run.withRoom(roomId, new PlaceRun.RoomState(RoomRules.Phase.FIGHTING, tick, tick)), RoomRules.Event.TRIPPED)
         : new RoomRules.Update(run, RoomRules.Event.NONE);
   }

   public static long spawnAt(PlaceDef def, PlaceRulesData rules, PlaceRun run, String roomId) {
      boolean rune = def.room(roomId).flatMap(PlaceDef.Room::trigger).flatMap(PlaceDef.Trigger::rune).isPresent();
      return run.room(roomId).trippedAt() + (rune ? rules.room().wakeDelayTicks() : 0);
   }

   public static RoomRules.Update update(PlaceDef def, PlaceRulesData rules, PlaceRun run, String roomId, boolean memberInside, int actorsLeft, long tick) {
      PlaceRun.RoomState s = run.room(roomId);
      if (s.phase() != RoomRules.Phase.FIGHTING) {
         return new RoomRules.Update(run, RoomRules.Event.NONE);
      } else if (actorsLeft <= 0 && tick >= spawnAt(def, rules, run, roomId)) {
         return new RoomRules.Update(run.withRoom(roomId, new PlaceRun.RoomState(RoomRules.Phase.CLEARED, s.trippedAt(), tick)), RoomRules.Event.CLEARED);
      } else if (memberInside) {
         return new RoomRules.Update(run.withRoom(roomId, new PlaceRun.RoomState(RoomRules.Phase.FIGHTING, s.trippedAt(), tick)), RoomRules.Event.NONE);
      } else {
         return tick - s.lastSeen() >= rules.room().roomStallTicks()
            ? new RoomRules.Update(run.withRoom(roomId, PlaceRun.RoomState.DORMANT), RoomRules.Event.RESET)
            : new RoomRules.Update(run, RoomRules.Event.NONE);
      }
   }

   public static boolean mayPass(PlaceDef.Room room, PlaceRun run, PlaceDef.Gate gate, boolean inward) {
      if (room.boss()) {
         return true;
      } else if (gate.kind() == PlaceDef.GateKind.SEAL) {
         return run.pillars().doorOpen() || inward;
      } else {
         return phase(run, room.id()) != RoomRules.Phase.FIGHTING ? true : gate.kind() == PlaceDef.GateKind.BACK && inward;
      }
   }

   public static enum Event {
      NONE,
      TRIPPED,
      CLEARED,
      RESET;
   }

   public static enum Phase {
      DORMANT,
      FIGHTING,
      CLEARED;
   }

   public record Update(PlaceRun run, RoomRules.Event event) {
   }
}
