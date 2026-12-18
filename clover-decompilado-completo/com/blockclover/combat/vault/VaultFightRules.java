package com.blockclover.combat.vault;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.Map.Entry;

public final class VaultFightRules {
   public static final int CONTROL_GAP = 60;
   public static final double SUMMON_HUSK_HEALTH = 10.0;
   public static final double WALL_MARGIN = 1.5;
   public static final int MAX_PARTY = 4;
   public static final int RESET_GRACE_TICKS = 100;
   public static final int ENTRANCE_TICKS = 60;
   public static final int PHASE_QUIET_TICKS = 40;

   private VaultFightRules() {
   }

   public static VaultFightRules.Phase phaseForHealth(double hpFraction) {
      if (hpFraction <= 0.15) {
         return VaultFightRules.Phase.THREE_VOWS;
      } else if (hpFraction <= 0.4) {
         return VaultFightRules.Phase.BINDING;
      } else {
         return hpFraction <= 0.7 ? VaultFightRules.Phase.CONFINEMENT : VaultFightRules.Phase.REVERSAL;
      }
   }

   public static Optional<UUID> pickConfinementTarget(Map<UUID, Double> threatByAlivePlayer) {
      UUID best = null;
      double bestThreat = Double.NEGATIVE_INFINITY;

      for (Entry<UUID, Double> e : threatByAlivePlayer.entrySet()) {
         double t = e.getValue() == null ? 0.0 : e.getValue();
         if (best == null || t > bestThreat || t == bestThreat && e.getKey().compareTo(best) < 0) {
            best = e.getKey();
            bestThreat = t;
         }
      }

      return Optional.ofNullable(best);
   }

   public static boolean shouldReset(int aliveInRun, int aliveInRotunda, int ticksRotundaEmpty) {
      return aliveInRun <= 0 || aliveInRotunda <= 0 && ticksRotundaEmpty >= 100;
   }

   public static VaultFightRules.ResetState resetState(VaultFightRules.Spot bossSpawn) {
      return new VaultFightRules.ResetState(bossSpawn, 1.0, VaultFightRules.Phase.REVERSAL, false, true, true, true, -1);
   }

   public static int clampedPartySize(int players) {
      return Math.max(1, Math.min(4, players));
   }

   public static boolean casterStepsIn(int players) {
      return players <= 1;
   }

   public static VaultFightRules.Spot placeInside(VaultFightRules.Spot centre, double radius, VaultFightRules.Spot caster) {
      double dx = centre.x() - caster.x();
      double dz = centre.z() - caster.z();
      double len = Math.sqrt(dx * dx + dz * dz);
      if (len < 1.0E-6) {
         dx = 0.0;
         dz = 1.0;
         len = 1.0;
      }

      double d = Math.max(0.0, Math.min(radius - 1.5, 2.5));
      return new VaultFightRules.Spot(centre.x() + dx / len * d, centre.z() + dz / len * d);
   }

   public static int holdTicks(boolean casterInside, int inside, int outside) {
      return casterInside ? inside : Math.min(inside, outside);
   }

   public static boolean controlAllowed(long lastControlEnd, long now) {
      return now >= lastControlEnd + 60L;
   }

   public static VaultFightRules.Spot keepInside(VaultFightRules.Spot centre, double radius, double margin, VaultFightRules.Spot at) {
      double dx = at.x() - centre.x();
      double dz = at.z() - centre.z();
      double len = Math.sqrt(dx * dx + dz * dz);
      double max = Math.max(0.0, radius - margin);
      return len <= max ? at : new VaultFightRules.Spot(centre.x() + dx / len * max, centre.z() + dz / len * max);
   }

   public static enum Phase {
      REVERSAL(0, "Reversal", "silver_blue"),
      CONFINEMENT(1, "Confinement", "amber"),
      BINDING(2, "Binding", "iron_red"),
      THREE_VOWS(3, "The Three Vows", "iron_red");

      private final int layerIndex;
      private final String musicPhase;
      private final String vowColour;

      private Phase(int layerIndex, String musicPhase, String vowColour) {
         this.layerIndex = layerIndex;
         this.musicPhase = musicPhase;
         this.vowColour = vowColour;
      }

      public int layerIndex() {
         return this.layerIndex;
      }

      public String musicPhase() {
         return this.musicPhase;
      }

      public String vowColour() {
         return this.vowColour;
      }
   }

   public record ResetState(
      VaultFightRules.Spot home,
      double healthFraction,
      VaultFightRules.Phase phase,
      boolean doorSealed,
      boolean clearConfinement,
      boolean despawnAdds,
      boolean clearControlGaps,
      int musicLayer
   ) {
   }

   public record Spot(double x, double z) {
   }
}
