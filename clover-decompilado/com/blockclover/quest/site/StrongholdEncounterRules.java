package com.blockclover.quest.site;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntPredicate;

public final class StrongholdEncounterRules {
   public static final String SITE_ID = "hill_stronghold";
   public static final String BOSS_KIT = "hage_stronghold_boss";
   public static final int BOSS_LEVEL = 9;
   public static final String BOSS_ANCHOR = "boss_spawn";
   public static final String BOSS_HALL_ORIGIN = "boss_door";
   public static final String BOSS_ROOM_ANCHOR = "boss_room";
   public static final String GATE_ORIGIN = "gate";
   public static final String YARD_ORIGIN = "yard_centre";
   public static final String BOSS_ROLE = "stronghold_boss";
   public static final String BOSS_NAME_KEY = "blockclover.prelude.enemy.hage_stronghold_boss";
   public static final String GARRISON_GROUP = "stronghold_garrison";
   public static final String GATE_GROUP = "stronghold_gate";
   public static final String YARD_GROUP = "stronghold_yard";
   public static final String BOSS_GROUP = "stronghold_boss";
   public static final int MAX_TOWER_LADDER_DROP = 12;
   public static final List<StrongholdEncounterRules.Slot> GARRISON_SLOTS = List.of(
      new StrongholdEncounterRules.Slot("gate_west", "gate_1", "bandit", 7, StrongholdEncounterRules.Zone.GATE, "stronghold_gate_1"),
      new StrongholdEncounterRules.Slot("gate_east", "gate_3", "bandit", 7, StrongholdEncounterRules.Zone.GATE, "stronghold_gate_2"),
      new StrongholdEncounterRules.Slot("yard_ember", "yard_1", "hage_camp_ember", 5, StrongholdEncounterRules.Zone.YARD, "stronghold_yard_ember"),
      new StrongholdEncounterRules.Slot("yard_gale", "yard_4", "hage_camp_gale", 5, StrongholdEncounterRules.Zone.YARD, "stronghold_yard_gale"),
      new StrongholdEncounterRules.Slot("tower_nw", "watch_nw", "hage_camp_ember", 5, StrongholdEncounterRules.Zone.TOWER, "stronghold_tower_nw"),
      new StrongholdEncounterRules.Slot("tower_ne", "watch_ne", "hage_camp_gale", 5, StrongholdEncounterRules.Zone.TOWER, "stronghold_tower_ne")
   );
   public static final List<StrongholdEncounterRules.Slot> GATE_WAVE_SLOTS = List.of(
      new StrongholdEncounterRules.Slot("gate_west", "gate_1", "bandit", 7, StrongholdEncounterRules.Zone.GATE, "stronghold_gate_1"),
      new StrongholdEncounterRules.Slot("gate_center", "gate_2", "hage_camp_ember", 5, StrongholdEncounterRules.Zone.GATE, "stronghold_gate_ember"),
      new StrongholdEncounterRules.Slot("gate_east", "gate_3", "bandit", 7, StrongholdEncounterRules.Zone.GATE, "stronghold_gate_2")
   );
   public static final List<StrongholdEncounterRules.Slot> YARD_WAVE_SLOTS = List.of(
      new StrongholdEncounterRules.Slot("yard_west", "yard_1", "bandit", 7, StrongholdEncounterRules.Zone.YARD, "stronghold_yard_1"),
      new StrongholdEncounterRules.Slot("yard_ember", "yard_2", "hage_camp_ember", 5, StrongholdEncounterRules.Zone.YARD, "stronghold_yard_ember"),
      new StrongholdEncounterRules.Slot("yard_gale", "yard_3", "hage_camp_gale", 5, StrongholdEncounterRules.Zone.YARD, "stronghold_yard_gale"),
      new StrongholdEncounterRules.Slot("yard_east", "yard_4", "bandit", 7, StrongholdEncounterRules.Zone.YARD, "stronghold_yard_2")
   );
   public static final List<StrongholdEncounterRules.Slot> TOWER_SLOTS = List.of(
      new StrongholdEncounterRules.Slot("tower_nw", "watch_nw", "hage_camp_ember", 5, StrongholdEncounterRules.Zone.TOWER, "stronghold_tower_nw"),
      new StrongholdEncounterRules.Slot("tower_ne", "watch_ne", "hage_camp_gale", 5, StrongholdEncounterRules.Zone.TOWER, "stronghold_tower_ne")
   );
   public static final StrongholdEncounterRules.Slot BOSS_SLOT = new StrongholdEncounterRules.Slot(
      "boss", "boss_spawn", "hage_stronghold_boss", 9, StrongholdEncounterRules.Zone.BOSS_HALL, "stronghold_boss"
   );
   public static final List<StrongholdEncounterRules.Slot> BOSS_HELPER_SLOTS = List.of(
      new StrongholdEncounterRules.Slot(
         "boss_helper_ember", "boss_helper_1", "hage_camp_ember", 5, StrongholdEncounterRules.Zone.BOSS_HALL, "stronghold_boss_ember"
      ),
      new StrongholdEncounterRules.Slot(
         "boss_helper_gale", "boss_helper_2", "hage_camp_gale", 5, StrongholdEncounterRules.Zone.BOSS_HALL, "stronghold_boss_gale"
      )
   );

   private StrongholdEncounterRules() {
   }

   public static Set<String> kitsIn(List<StrongholdEncounterRules.Slot> slots) {
      Set<String> out = new LinkedHashSet<>();

      for (StrongholdEncounterRules.Slot slot : slots) {
         out.add(slot.kit());
      }

      return Set.copyOf(out);
   }

   public static Set<StrongholdEncounterRules.Zone> zonesIn(List<StrongholdEncounterRules.Slot> slots) {
      Set<StrongholdEncounterRules.Zone> out = new LinkedHashSet<>();

      for (StrongholdEncounterRules.Slot slot : slots) {
         out.add(slot.zone());
      }

      return Set.copyOf(out);
   }

   public static boolean hasValidTowerLadder(int towerY, int groundY, IntPredicate isLadderAtY, BooleanSupplier baseFootReachable) {
      if (towerY > groundY && towerY - groundY <= 12) {
         for (int y = groundY; y < towerY; y++) {
            if (!isLadderAtY.test(y)) {
               return false;
            }
         }

         return baseFootReachable.getAsBoolean();
      } else {
         return false;
      }
   }

   public record Slot(String id, String anchor, String kit, int level, StrongholdEncounterRules.Zone zone, String role) {
   }

   public static enum Zone {
      GATE,
      YARD,
      TOWER,
      BOSS_HALL;
   }
}
