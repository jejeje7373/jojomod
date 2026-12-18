package com.blockclover.client.qa.scenario;

import com.blockclover.combat.ai.FighterDef;
import com.blockclover.combat.ai.FighterDefs;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

final class NpcAudioTrials {
   private NpcAudioTrials() {
   }

   static List<NpcAudioTrials.Trial> cases() {
      List<NpcAudioTrials.Trial> rows = new ArrayList<>();
      String snarl = "/wolf_snarl_";
      String bite = "/bite_";
      String hiss = "/cat_hiss_";
      String rake = "/claw_hit";

      for (String kit : List.of("wolf", "road_wolf", "escort_wolf")) {
         boolean hage = kit.equals("wolf");

         for (String option : List.of("bite", "bite_in")) {
            rows.add(new NpcAudioTrials.Trial(kit, option, "hit", 1.35, 22, hage ? "/wolf_bite_growl_" : snarl, hage ? "/wolf_bite_shake_" : bite));
         }

         if (!kit.equals("wolf")) {
            rows.add(new NpcAudioTrials.Trial(kit, "flank_bite", "hit", 1.35, 25, snarl, bite));
         }
      }

      rows.add(new NpcAudioTrials.Trial("wolf", "pounce", "hit", 3.1, 36, "/wolf_pounce_snarl_", "/wolf_bite_snap_"));
      rows.add(new NpcAudioTrials.Trial("wolf", "lunge", "hit", 3.1, 36, "/wolf_lunge_snarl", "/wolf_lunge_hit_"));
      rows.add(new NpcAudioTrials.Trial("wolf", "feint", "cue", 2.5, 18, "/wolf_growl", ""));
      rows.add(new NpcAudioTrials.Trial("wolf", "bite", "miss", 1.35, 24, "/wolf_bite_growl_", "/wolf_bite_shake_"));
      rows.add(new NpcAudioTrials.Trial("wolf", "pounce", "interrupt", 3.2, 30, "/wolf_pounce_snarl_", "/wolf_bite_snap_"));

      for (String option : List.of("rake", "rake_again")) {
         rows.add(new NpcAudioTrials.Trial("bobcat", option, "hit", 1.3, 24, hiss, rake));
      }

      rows.add(new NpcAudioTrials.Trial("bobcat", "rake", "miss", 1.3, 24, hiss, rake));

      for (String kit : List.of("bandit", "bandit_leader")) {
         rows.add(new NpcAudioTrials.Trial(kit, "bolt", "hit", 4.0, 60, "mana_bolt_gather", "mana_bolt_hit"));
         rows.add(new NpcAudioTrials.Trial(kit, "lunge", "hit", 3.3, 38, "melee_air_short", "melee_punch_body"));
      }

      rows.add(new NpcAudioTrials.Trial("bandit_leader", "bolt_after", "hit", 4.0, 60, "mana_bolt_gather", "mana_bolt_hit"));
      rows.add(new NpcAudioTrials.Trial("road_bandit", "bolt", "hit", 4.0, 60, "mana_bolt_gather", "mana_bolt_hit"));
      rows.add(new NpcAudioTrials.Trial("bandit_leader", "lash", "hit", 3.0, 65, "mana_lash_page", "mana_lash_hit"));
      rows.add(new NpcAudioTrials.Trial("bandit", "bolt", "evade_cast", 6.0, 60, "mana_bolt_gather", "mana_bolt_hit"));
      rows.add(new NpcAudioTrials.Trial("bandit", "call", "cue", 2.0, 25, "/man_call", ""));
      rows.add(new NpcAudioTrials.Trial("bandit_leader", "roar", "cue", 2.0, 25, "/man_shout_", ""));
      rows.add(new NpcAudioTrials.Trial("chain_bandit", "size_up", "cue", 3.0, 25, "/man_breath", ""));
      rows.add(new NpcAudioTrials.Trial("chain_bandit", "chain_counter", "parry", 1.35, 50, "/parry", ""));
      rows.add(new NpcAudioTrials.Trial("yuno_ally", "take_stance", "cue", 3.0, 28, "/man_effort_2", ""));

      for (String option : List.of("swings", "swing_one", "swings_rush", "cut")) {
         rows.add(new NpcAudioTrials.Trial("asta", option, "hit", 1.6, 65, "greatsword/whoosh", "greatsword/hit"));
      }

      for (String option : List.of("swings", "swing_rush")) {
         rows.add(new NpcAudioTrials.Trial("asta_ally", option, "hit", 1.6, 65, "greatsword/whoosh", "greatsword/hit"));
      }

      rows.add(new NpcAudioTrials.Trial("asta_ally", "cut_loose", "rescue", 1.65, 65, "greatsword/whoosh", ""));
      rows.add(new NpcAudioTrials.Trial("asta", "lunge", "hit", 3.0, 45, "/thrust_", "/heavy_cut_"));
      rows.add(new NpcAudioTrials.Trial("temple_keeper", "long_string", "double", 1.8, 70, "/blade_", ""));
      return rows;
   }

   static FighterDef only(NpcAudioTrials.Trial t, boolean observing) {
      FighterDef k = FighterDefs.get().kit(t.kit());
      FighterDef.Option o = k.option(t.option());
      if (o == null) {
         throw new IllegalArgumentException(t.label());
      } else {
         FighterDef.ByLevel error = o.kind().equals("cast") ? new FighterDef.ByLevel(new TreeMap<>(Map.of(0, 0.0))) : o.error();
         JsonObject json = o.json().deepCopy();
         json.remove("chance");
         FighterDef.Option chosen = new FighterDef.Option(
            o.id(),
            o.kind(),
            FighterDef.Use.ATTACK,
            o.clip(),
            o.clipAt(),
            o.root(),
            o.combo(),
            o.move(),
            0.0,
            55.0,
            360.0,
            5.0,
            500,
            true,
            o.prep(),
            o.windup(),
            o.active(),
            o.recovery(),
            o.beats(),
            o.shape(),
            o.turn(),
            o.kind().equals("cast") ? error : o.lead(),
            error,
            o.token(),
            o.armour(),
            o.damage(),
            o.stun(),
            o.knockback(),
            o.lift(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            List.of(),
            o.plantedOpening(),
            json
         );
         FighterDef.Band band = new FighterDef.Band("qa_distance", 0.0, 999.0, FighterDef.Stance.HOLD, 0.0, t.range(), false);
         return new FighterDef(
            k.id(),
            k.clips(),
            k.scale(),
            k.mode(),
            k.senses(),
            k.home(),
            k.group(),
            k.speeds(),
            new FighterDef.Patience(0.0, 1),
            k.breakout(),
            List.of(band),
            observing ? List.of() : List.of(chosen),
            List.of(),
            List.of()
         );
      }
   }

   record Trial(String kit, String option, String mode, double range, int window, String action, String contact) {
      String label() {
         return this.kit + "_" + this.option + "_" + this.mode;
      }

      boolean motion(String id) {
         return matches(id, this.action);
      }

      boolean impact(String id) {
         return matches(id, this.contact);
      }

      private static boolean matches(String id, String names) {
         if (names.isEmpty()) {
            return false;
         } else {
            for (String n : names.split(",")) {
               if (id.contains(n)) {
                  return true;
               }
            }

            return false;
         }
      }
   }
}
