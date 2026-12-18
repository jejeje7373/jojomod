package com.blockclover.client.npc;

import com.blockclover.client.character.SceneNpcMotion;
import com.blockclover.combat.ComboOneMotion;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public final class PersonIdleRules {
   public static final String MANIFEST = "/assets/blockclover/animations/unreal/generic_npc_game.json";
   private static final JsonObject PEOPLE = loadPeople();
   private static final PersonIdleRules.Take[] IDLE = genericTakes(PEOPLE, "idle");
   private static final PersonIdleRules.Take[] VARIATIONS = genericTakes(PEOPLE, "variations");
   private static final String[] GREET = genericIds(PEOPLE, "greet");
   private static final String[] TALK = genericIds(PEOPLE, "talk");
   private static final Map<String, String[]> CHORES = loadChores(PEOPLE);
   private static final Map<String, PersonIdleRules.NpcOverride> BY_NPC = loadOverrides(PEOPLE);

   private PersonIdleRules() {
   }

   static JsonObject peopleManifest() {
      return PEOPLE;
   }

   public static int seed(String npcId, int entityId) {
      int raw = npcId != null && !npcId.isEmpty() ? npcId.hashCode() : entityId * 31 + 17;
      return raw & 2147483647;
   }

   public static PersonIdleRules.Take idleFor(@Nullable String npcId, int seed) {
      PersonIdleRules.NpcOverride override = npcId == null ? null : BY_NPC.get(npcId);
      return override != null && override.idle() != null ? override.idle() : IDLE[Math.floorMod(seed, IDLE.length)];
   }

   public static PersonIdleRules.Take variationFor(@Nullable String npcId, int seed, int index) {
      PersonIdleRules.NpcOverride override = npcId == null ? null : BY_NPC.get(npcId);
      PersonIdleRules.Take[] pool = override != null && override.variations() != null && override.variations().length > 0 ? override.variations() : VARIATIONS;
      return pool[Math.floorMod(seed / 7 + index, pool.length)];
   }

   public static String greetFor(int seed, int count) {
      return GREET[Math.floorMod(seed + count, GREET.length)];
   }

   public static String talkFor(int seed, int count) {
      return TALK[Math.floorMod(seed + count, TALK.length)];
   }

   @Nullable
   public static String[] choreTakes(String chore) {
      return CHORES.get(chore);
   }

   private static JsonObject loadPeople() {
      try {
         JsonObject var1;
         try (InputStreamReader in = new InputStreamReader(
               Objects.requireNonNull(
                  PersonIdleRules.class.getResourceAsStream("/assets/blockclover/animations/unreal/generic_npc_game.json"),
                  "/assets/blockclover/animations/unreal/generic_npc_game.json"
               ),
               StandardCharsets.UTF_8
            )) {
            var1 = JsonParser.parseReader(in).getAsJsonObject().getAsJsonObject("people");
         }

         return var1;
      } catch (IOException var5) {
         throw new IllegalStateException("Reading /assets/blockclover/animations/unreal/generic_npc_game.json", var5);
      }
   }

   private static String[] genericIds(JsonObject people, String group) {
      String[] ids = people.getAsJsonArray(group).asList().stream().map(JsonElement::getAsString).toArray(String[]::new);

      for (String id : ids) {
         if (!SceneNpcMotion.has(id)) {
            throw new IllegalStateException("Generic NPC take not exported: " + id);
         }
      }

      return ids;
   }

   private static PersonIdleRules.Take[] genericTakes(JsonObject people, String group) {
      String[] ids = genericIds(people, group);
      PersonIdleRules.Take[] takes = new PersonIdleRules.Take[ids.length];

      for (int i = 0; i < ids.length; i++) {
         takes[i] = new PersonIdleRules.Take(ids[i], false, SceneNpcMotion.duration(ids[i]));
      }

      return takes;
   }

   private static Map<String, String[]> loadChores(JsonObject people) {
      Map<String, String[]> chores = new LinkedHashMap<>();

      for (String key : people.keySet()) {
         if (key.startsWith("chore_")) {
            chores.put(key.substring("chore_".length()), genericIds(people, key));
         }
      }

      return Map.copyOf(chores);
   }

   private static Map<String, PersonIdleRules.NpcOverride> loadOverrides(JsonObject people) {
      if (!people.has("byNpc")) {
         return Map.of();
      } else {
         JsonObject byNpc = people.getAsJsonObject("byNpc");
         Map<String, PersonIdleRules.NpcOverride> out = new LinkedHashMap<>();

         for (String npc : byNpc.keySet()) {
            JsonObject spec = byNpc.getAsJsonObject(npc);
            PersonIdleRules.Take idle = spec.has("idle") ? parseTake(spec.get("idle"), npc + ".idle") : null;
            PersonIdleRules.Take[] variations = null;
            if (spec.has("variations")) {
               JsonArray arr = spec.getAsJsonArray("variations");
               variations = new PersonIdleRules.Take[arr.size()];

               for (int i = 0; i < arr.size(); i++) {
                  variations[i] = parseTake(arr.get(i), npc + ".variations[" + i + "]");
               }
            }

            out.put(npc, new PersonIdleRules.NpcOverride(idle, variations));
         }

         return Map.copyOf(out);
      }
   }

   private static PersonIdleRules.Take parseTake(JsonElement element, String context) {
      if (element.isJsonPrimitive()) {
         String id = element.getAsString();
         if (!SceneNpcMotion.has(id)) {
            throw new IllegalStateException("Generic NPC take not exported for " + context + ": " + id);
         } else {
            return new PersonIdleRules.Take(id, false, SceneNpcMotion.duration(id));
         }
      } else {
         if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            if (obj.has("meleeAlias")) {
               String alias = obj.get("meleeAlias").getAsString();
               String id = ComboOneMotion.meleeTake(alias);
               return new PersonIdleRules.Take(id, true, ComboOneMotion.locomotionDuration(id));
            }
         }

         throw new IllegalStateException("Unsupported take entry for " + context + ": " + element);
      }
   }

   public record NpcOverride(@Nullable PersonIdleRules.Take idle, PersonIdleRules.Take[] variations) {
   }

   public record Take(String id, boolean melee, double duration) {
   }
}
