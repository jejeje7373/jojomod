package com.blockclover.registry;

import com.blockclover.BlockClover;
import com.blockclover.combat.FootstepSurfaceRules;
import com.blockclover.combat.NpcAttackSounds;
import com.blockclover.magic.CloverHeathScore;
import com.blockclover.magic.CloverLotusScore;
import com.blockclover.magic.CloverLuckScore;
import com.blockclover.magic.CloverMarsScore;
import com.blockclover.magic.CloverMimosaScore;
import com.blockclover.magic.CloverMoveSounds;
import com.blockclover.magic.CloverNoelleScore;
import com.blockclover.magic.CloverRevchiScore;
import com.blockclover.magic.CloverSekkeScore;
import com.blockclover.magic.CloverYunoScore;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jspecify.annotations.Nullable;

public final class CloverSounds {
   public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, "blockclover");
   private static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> MOVES = new HashMap<>();
   private static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> BOARS = new HashMap<>();
   private static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> GREATSWORD = new HashMap<>();
   private static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> FOOTSTEPS = new HashMap<>();
   public static final Map<String, List<String>> UI_ACTIONS = uiActions();
   public static final DeferredHolder<SoundEvent, SoundEvent> DIALOGUE_TYPE = sound("dialogue_type");
   public static final DeferredHolder<SoundEvent, SoundEvent> DODGE = combatSound("movement/dodge", 24.0F);
   public static final DeferredHolder<SoundEvent, SoundEvent> DODGE_DEFAULT = combatSound("movement/dodge_default", 32.0F);
   public static final DeferredHolder<SoundEvent, SoundEvent> DODGE_WATER = combatSound("movement/dodge_water", 32.0F);
   public static final DeferredHolder<SoundEvent, SoundEvent> DROP_LAND = combatSound("world/drop_land", 32.0F);
   public static final DeferredHolder<SoundEvent, SoundEvent> REWARD_CHEST_OPEN = combatSound("world/reward_chest_open", 32.0F);
   public static final DeferredHolder<SoundEvent, SoundEvent> REWARD_CHEST_LAND = combatSound("world/reward_chest_land", 32.0F);
   public static final DeferredHolder<SoundEvent, SoundEvent> REWARD_CHEST_SWELL = combatSound("world/reward_chest_swell", 32.0F);
   public static final DeferredHolder<SoundEvent, SoundEvent> REWARD_CHEST_BURST_COMMON = combatSound("world/reward_chest_burst_common", 32.0F);
   public static final DeferredHolder<SoundEvent, SoundEvent> REWARD_CHEST_BURST_UNCOMMON = combatSound("world/reward_chest_burst_uncommon", 32.0F);
   public static final DeferredHolder<SoundEvent, SoundEvent> REWARD_CHEST_BURST_RARE = combatSound("world/reward_chest_burst_rare", 32.0F);

   private static Map<String, List<String>> uiActions() {
      try {
         Map var3;
         try (
            InputStream input = Objects.requireNonNull(CloverSounds.class.getResourceAsStream("/assets/blockclover/ui/stat_sheet_sounds.json"));
            InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8);
         ) {
            LinkedHashMap<String, List<String>> map = new LinkedHashMap<>();
            JsonParser.parseReader(reader)
               .getAsJsonObject()
               .getAsJsonObject("actions")
               .entrySet()
               .forEach(
                  ex -> map.put((String)ex.getKey(), ((JsonElement)ex.getValue()).getAsJsonArray().asList().stream().map(JsonElement::getAsString).toList())
               );
            var3 = Map.copyOf(map);
         }

         return var3;
      } catch (IOException var8) {
         throw new UncheckedIOException(var8);
      }
   }

   private CloverSounds() {
   }

   @Nullable
   public static SoundEvent move(String cue) {
      DeferredHolder<SoundEvent, SoundEvent> sound = MOVES.get(cue);
      return sound == null ? null : (SoundEvent)sound.get();
   }

   static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
      return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(BlockClover.id(name)));
   }

   private static DeferredHolder<SoundEvent, SoundEvent> combatSound(String name, float radius) {
      return SOUNDS.register(name, () -> SoundEvent.createFixedRangeEvent(BlockClover.id(name), radius));
   }

   public static SoundEvent boar(String cue) {
      return (SoundEvent)BOARS.get(cue).get();
   }

   public static SoundEvent greatsword(String cue, boolean owner) {
      return (SoundEvent)GREATSWORD.get(owner ? "player/" + cue : cue).get();
   }

   public static SoundEvent footstep(String cue, boolean owner) {
      DeferredHolder<SoundEvent, SoundEvent> surface = FOOTSTEPS.get(owner ? "player/" + cue : cue);
      return surface != null ? (SoundEvent)surface.get() : greatsword(cue, owner);
   }

   static {
      try (
         InputStream input = Objects.requireNonNull(CloverSounds.class.getResourceAsStream("/blockclover/road_sound_bank.json"));
         InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8);
      ) {
         for (JsonElement cue : JsonParser.parseReader(reader).getAsJsonArray()) {
            String id = "road/" + cue.getAsString();
            MOVES.put(id, combatSound(id, 32.0F));
         }
      } catch (IOException var19) {
         throw new UncheckedIOException(var19);
      }

      CloverSekkeScore.SCORES
         .values()
         .stream()
         .flatMap(Collection::stream)
         .map(CloverSekkeScore.Cue::sound)
         .distinct()
         .forEach(cuex -> MOVES.put(cuex, combatSound(cuex, 32.0F)));
      CloverNoelleScore.SCORES
         .values()
         .stream()
         .flatMap(Collection::stream)
         .map(CloverNoelleScore.Cue::sound)
         .distinct()
         .forEach(cuex -> MOVES.put(cuex, combatSound(cuex, 32.0F)));
      CloverYunoScore.BANK.clips().keySet().forEach(key -> MOVES.put(key, combatSound(key, 48.0F)));
      CloverMarsScore.BANK.clips().keySet().forEach(key -> MOVES.put(key, combatSound(key, 32.0F)));
      CloverLuckScore.BANK.clips().keySet().forEach(key -> MOVES.put(key, combatSound(key, 32.0F)));
      CloverRevchiScore.BANK.clips().keySet().forEach(key -> MOVES.put(key, combatSound(key, 32.0F)));
      CloverHeathScore.BANK.clips().keySet().forEach(key -> MOVES.put(key, combatSound(key, 40.0F)));
      CloverMimosaScore.BANK.clips().forEach((key, clip) -> MOVES.put(key, combatSound(key, clip.range())));
      CloverLotusScore.SCORES
         .values()
         .stream()
         .flatMap(score -> score.cues().stream())
         .map(CloverLotusScore.Cue::sound)
         .distinct()
         .forEach(cuex -> MOVES.put("lotus/" + cuex, combatSound("lotus/" + cuex, 32.0F)));

      for (String cue : List.of(
         "whoosh_1_1",
         "whoosh_1_2",
         "whoosh_2_1",
         "whoosh_3_1",
         "whoosh_4_1",
         "whoosh_5_1",
         "hit32",
         "hit33",
         "blunt11",
         "grass1",
         "grass2",
         "grass3",
         "grass4",
         "draw_metal",
         "sheathe_metal"
      )) {
         for (String location : List.of(cue, "player/" + cue)) {
            GREATSWORD.put(location, combatSound("greatsword/" + location, 24.0F));
         }
      }

      for (String cue : FootstepSurfaceRules.SURFACE_KEYS) {
         for (String location : List.of(cue, "player/" + cue)) {
            FOOTSTEPS.put(location, combatSound("footstep/" + location, 24.0F));
         }
      }

      for (String cue : List.of(
         "start",
         "tick",
         "edge",
         "enter",
         "race_human",
         "race_dwarf",
         "race_witch",
         "race_elf",
         "race_devil",
         "class_commoner",
         "class_peasant",
         "class_noble",
         "class_royal",
         "class_lowest",
         "class_low",
         "class_mid",
         "class_high",
         "class_highest"
      )) {
         sound("race_roll_" + cue);
      }

      for (String cue : List.of("sword_push", "sword_fall", "sword_slam")) {
         MOVES.put(cue, sound("move_" + cue));
      }

      for (String cue : List.of(
         "yuno_swift_white_hawk",
         "yuno_towering_tornado",
         "yuno_wind_blades_shower",
         "magna_exploding_fireball",
         "magna_exploding_buckshot",
         "magna_flame_rope_binding",
         "magna_grand_slam",
         "magna_prison_kill_buckshot",
         "asta_draw_emerge",
         "asta_draw_pull",
         "asta_draw_clear",
         "asta_draw_throw",
         "asta_draw_return",
         "asta_im_not_done",
         "asta_slam_load",
         "asta_slam_push",
         "asta_slam_fall",
         "asta_slam_impact",
         "asta_slam_windup",
         "asta_slam_landing",
         "asta_flank_raise",
         "asta_flank_launch",
         "asta_flank_air",
         "asta_flank_plant",
         "asta_flank_cut",
         "asta_ward_cut",
         "asta_ward_cut_heavy",
         "asta_combo_chop",
         "asta_combo_chop_hit",
         "asta_combo_paving",
         "asta_combo_sweep",
         "asta_combo_sweep_hit",
         "asta_combo_rise",
         "asta_combo_rise_hit",
         "brawl_swing",
         "brawl_jab_hit",
         "brawl_cross_hit",
         "brawl_hook_hit",
         "brawl_kick_hit",
         "brawl_overhand_hit",
         "melee_air_short",
         "melee_air_sweep",
         "melee_punch_snap",
         "melee_punch_body",
         "melee_punch_heavy"
      )) {
         MOVES.put(cue, combatSound("moves/" + cue, cue.startsWith("yuno_") ? 48.0F : 32.0F));
      }

      CloverMoveSounds.knightSoundEvents().forEach(cuex -> MOVES.put(cuex, combatSound("moves/" + cuex, 32.0F)));

      try (InputStream input = CloverSounds.class.getResourceAsStream("/assets/blockclover/audio/skill_sounds.json")) {
         if (input != null) {
            try (InputStreamReader reader = new InputStreamReader(input, StandardCharsets.UTF_8)) {
               for (JsonElement elem : JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("sounds")) {
                  JsonObject obj = elem.getAsJsonObject();
                  String event = obj.get("event").getAsString();
                  float radius = obj.get("radius").getAsFloat();
                  DeferredHolder<SoundEvent, SoundEvent> holder = MOVES.computeIfAbsent(event, k -> combatSound(k, radius));

                  for (JsonElement alias : obj.getAsJsonArray("aliases")) {
                     MOVES.putIfAbsent(alias.getAsString(), holder);
                  }
               }
            }
         }
      } catch (IOException var16) {
         throw new UncheckedIOException(var16);
      }

      for (String cue : List.of(
         "boar_alert",
         "boar_charge",
         "boar_charge_2",
         "boar_recover",
         "boar_hurt",
         "boar_hurt_2",
         "boar_hoof_1",
         "boar_hoof_2",
         "boar_hoof_3",
         "boar_hoof_4",
         "boar_hoof_5",
         "boar_hoof_6",
         "boar_impact",
         "boar_impact_2",
         "boar_skid",
         "boar_struck",
         "boar_struck_2"
      )) {
         BOARS.put(cue, combatSound("boar/" + cue, 32.0F));
      }

      NpcAttackSounds.ownSounds().forEach(CloverSounds::combatSound);

      for (String cue : List.of("a_new_town", "hall", "platform", "shelf_release", "book_open", "chosen_three", "chosen_four", "chosen_five")) {
         sound("ceremony_" + cue);
      }

      UI_ACTIONS.values().stream().flatMap(Collection::stream).distinct().forEach(CloverSounds::sound);
      sound("kikka_arrival");
      sound("kikka_exam");

      for (String cue : List.of(
         "hoe",
         "sow",
         "water",
         "weed",
         "harvest_tato",
         "harvest_wheat",
         "harvest_carrot",
         "harvest_moguro",
         "plop",
         "simmer",
         "serve",
         "grind",
         "coat",
         "fry",
         "chop",
         "pat",
         "toast",
         "pour",
         "eat",
         "drink",
         "basket",
         "share"
      )) {
         sound("farm_" + cue);
      }
   }
}
