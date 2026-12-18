package com.blockclover.combat;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public final class CombatRules {
   public static final String ALLIES = "allies";

   private CombatRules() {
   }

   public static boolean canHarm(CombatRules.Who a, CombatRules.Who v, boolean pvp) {
      return canHarm(a, v, pvp, false);
   }

   public static boolean canHarm(CombatRules.Who a, CombatRules.Who v, boolean pvp, boolean sameFight) {
      if (a.id.equals(v.id) || a.spectator || v.untouchable || a.nature == CombatRules.Nature.STORY || v.nature == CombatRules.Nature.STORY || a.over || v.over
         )
       {
         return false;
      } else if (a.nature == CombatRules.Nature.PLAYER && v.nature == CombatRules.Nature.PLAYER) {
         return pvp;
      } else if (a.spar) {
         return v.nature == CombatRules.Nature.PLAYER && (sameFight || a.owner == null || a.owner.equals(v.id));
      } else if (v.spar) {
         return a.nature == CombatRules.Nature.PLAYER && (sameFight || v.owner == null || v.owner.equals(a.id));
      } else if (a.nature == CombatRules.Nature.FIGHTER && v.nature == CombatRules.Nature.FIGHTER) {
         return a.side.equals(v.side) ? false : sameFight || a.owner == null || v.owner == null || a.owner.equals(v.owner) || a.aggressors.contains(v.id);
      } else if (a.nature == CombatRules.Nature.FIGHTER && v.nature == CombatRules.Nature.PLAYER) {
         return !a.ally() && (sameFight || a.owner == null || a.owner.equals(v.id) || a.aggressors.contains(v.id));
      } else {
         return a.nature == CombatRules.Nature.PLAYER && v.nature == CombatRules.Nature.FIGHTER ? !v.ally() : true;
      }
   }

   public static float sparDamage(float health, float floor, float damage) {
      return Math.max(0.0F, Math.min(damage, health - floor));
   }

   public static float sparFloor(float maxHealth, double share) {
      return (float)Math.max(1.0, maxHealth * share);
   }

   public static boolean faces(double yawDeg, double dx, double dz, double arc) {
      double len = Math.sqrt(dx * dx + dz * dz);
      if (len < 1.0E-6) {
         return true;
      } else {
         double yaw = Math.toRadians(yawDeg);
         return (-Math.sin(yaw) * dx + Math.cos(yaw) * dz) / len >= Math.cos(Math.toRadians(arc));
      }
   }

   public static float unarmed(float dealt, double attribute, double bonus) {
      double charge = attribute <= 0.0 ? 1.0 : Math.max(0.2, Math.min(1.5, dealt / attribute));
      return (float)(dealt + bonus * charge);
   }

   public static double time(String at, Map<String, Double> beats) {
      if (!Character.isLetter(at.charAt(0))) {
         return Double.parseDouble(at);
      } else {
         int cut = Math.max(at.indexOf(43), at.indexOf(45));
         Double beat = beats.get(cut < 0 ? at : at.substring(0, cut));
         return beat == null ? Double.NaN : beat + (cut < 0 ? 0.0 : Double.parseDouble(at.substring(cut)));
      }
   }

   public static enum Nature {
      PLAYER,
      FIGHTER,
      STORY,
      OTHER;
   }

   public record Who(
      CombatRules.Nature nature,
      UUID id,
      boolean untouchable,
      boolean spectator,
      String side,
      boolean spar,
      boolean over,
      @Nullable UUID owner,
      Set<UUID> aggressors
   ) {
      boolean ally() {
         return this.side.equals("allies");
      }
   }
}
