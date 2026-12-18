package com.blockclover.relic.place;

import java.util.Optional;

public final class OvenRules {
   private OvenRules() {
   }

   public static Optional<OvenRules.Flare> flare(PlaceDef def, PlaceRulesData rules, PlaceRun run, long tick) {
      if (def.ovens().isEmpty()) {
         return Optional.empty();
      } else {
         PlaceDef.Ovens ovens = def.ovens().get();
         PlaceRun.RoomState room = run.room(ovens.room());
         long t = tick - room.trippedAt();
         if (room.phase() == RoomRules.Phase.FIGHTING && t >= 0L && !ovens.list().isEmpty()) {
            PlaceRulesData.Oven o = rules.oven();
            int oven = (int)(t / o.ovenCycleTicks() % ovens.list().size());
            long in = t % o.ovenCycleTicks();
            long start = tick - in;
            if (in < o.ovenWarnTicks()) {
               return Optional.of(new OvenRules.Flare(oven, OvenRules.Phase.WARN, start));
            } else {
               return in < o.ovenWarnTicks() + o.ovenBurnTicks()
                  ? Optional.of(new OvenRules.Flare(oven, OvenRules.Phase.BURN, start + o.ovenWarnTicks()))
                  : Optional.empty();
            }
         } else {
            return Optional.empty();
         }
      }
   }

   public static int damageNow(PlaceRulesData rules, OvenRules.Flare flare, long lastCheckTick, long tick) {
      if (flare.phase() != OvenRules.Phase.BURN) {
         return 0;
      } else {
         long every = rules.oven().ovenDamageEveryTicks();
         long lo = Math.max(lastCheckTick + 1L, flare.since()) - flare.since();
         long hi = Math.min(tick, flare.since() + rules.oven().ovenBurnTicks() - 1L) - flare.since();
         return hi < lo ? 0 : (int)Math.max(0L, hi / every - (lo + every - 1L) / every + 1L);
      }
   }

   public static boolean hits(PlaceDef.Oven oven, PlaceRulesData rules, double x, double y, double z) {
      return Math.abs(y - oven.mouth().y()) < 2.0 && inCone(oven, rules, x, z);
   }

   static boolean inCone(PlaceDef.Oven oven, PlaceRulesData rules, double x, double z) {
      double dx = x - (oven.mouth().x() + 0.5);
      double dz = z - (oven.mouth().z() + 0.5);
      double dist = Math.sqrt(dx * dx + dz * dz);
      if (dist > rules.oven().ovenConeBlocks()) {
         return false;
      } else if (dist < 1.0E-6) {
         return true;
      } else {
         double yaw = Math.toRadians(oven.yaw());
         double cos = (dx * -Math.sin(yaw) + dz * Math.cos(yaw)) / dist;
         return cos >= Math.cos(Math.toRadians(rules.oven().ovenConeDegrees() / 2.0));
      }
   }

   static boolean centreLaneSafe(PlaceDef.Ovens ovens, PlaceDef.Room room, PlaceRulesData rules) {
      Optional<PlaceDef.Box> back = gate(room, PlaceDef.GateKind.BACK);
      Optional<PlaceDef.Box> forward = gate(room, PlaceDef.GateKind.FORWARD);
      if (!back.isEmpty() && !forward.isEmpty()) {
         double x0 = back.get().centerX();
         double z0 = back.get().centerZ();
         double x1 = forward.get().centerX();
         double z1 = forward.get().centerZ();
         int steps = (int)Math.ceil(Math.hypot(x1 - x0, z1 - z0) * 2.0);

         for (int i = 0; i <= steps; i++) {
            double t = steps == 0 ? 0.0 : (double)i / steps;
            double x = x0 + (x1 - x0) * t;
            double z = z0 + (z1 - z0) * t;
            if (ovens.list().stream().anyMatch(o -> inCone(o, rules, x, z))) {
               return false;
            }
         }

         return true;
      } else {
         return false;
      }
   }

   private static Optional<PlaceDef.Box> gate(PlaceDef.Room room, PlaceDef.GateKind kind) {
      return room.gates().stream().filter(g -> g.kind() == kind).map(PlaceDef.Gate::box).findFirst();
   }

   public record Flare(int oven, OvenRules.Phase phase, long since) {
   }

   public static enum Phase {
      WARN,
      BURN;
   }
}
