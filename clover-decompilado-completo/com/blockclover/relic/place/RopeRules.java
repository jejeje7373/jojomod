package com.blockclover.relic.place;

public final class RopeRules {
   private RopeRules() {
   }

   public static RopeRules.Rung ring(PlaceDef def, PlaceRulesData rules, PlaceRun run, String ropeId, long tick) {
      if (def.ropes().isEmpty() || def.ropes().get().list().stream().noneMatch(r -> r.id().equals(ropeId))) {
         return new RopeRules.Rung(run, RopeRules.Ring.SOUND, 0L);
      } else if (RoomRules.phase(run, def.ropes().get().room()) != RoomRules.Phase.FIGHTING) {
         return new RopeRules.Rung(run, RopeRules.Ring.SOUND, 0L);
      } else {
         Long last = run.ropeRungAt().get(ropeId);
         return last != null && tick - last < rules.rope().ropeCooldownTicks()
            ? new RopeRules.Rung(run, RopeRules.Ring.RESTING, 0L)
            : new RopeRules.Rung(run.withRopeRung(ropeId, tick), RopeRules.Ring.GROUND, tick + rules.rope().ropeGroundTicks());
      }
   }

   public static boolean grounds(PlaceDef.Rope rope, PlaceRulesData rules, double x, double y, double z) {
      double dx = x - (rope.bell().x() + 0.5);
      double dy = y - (rope.bell().y() + 0.5);
      double dz = z - (rope.bell().z() + 0.5);
      double r = rules.rope().ropeRadius();
      return dx * dx + dy * dy + dz * dz <= r * r;
   }

   public static enum Ring {
      GROUND,
      SOUND,
      RESTING;
   }

   public record Rung(PlaceRun run, RopeRules.Ring ring, long groundUntil) {
   }
}
