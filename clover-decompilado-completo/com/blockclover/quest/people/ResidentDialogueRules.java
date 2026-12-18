package com.blockclover.quest.people;

import com.blockclover.quest.QuestRules;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

public final class ResidentDialogueRules {
   public static final String RESOURCE = "data/blockclover/quests/resident_greetings.json";
   public static final String FAREWELL_KEY = "blockclover.prelude.ui.farewell";
   private static final Pattern HYPHEN = Pattern.compile("[-\\u2013\\u2014]");
   @Nullable
   private static volatile ResidentDialogueRules.Pool cached;

   private ResidentDialogueRules() {
   }

   public static ResidentDialogueRules.Pool pool() {
      ResidentDialogueRules.Pool p = cached;
      if (p != null) {
         return p;
      } else {
         p = loadFromClasspath();
         cached = p;
         return p;
      }
   }

   public static ResidentDialogueRules.Pool parse(JsonObject root) {
      Map<String, ResidentDialogueRules.TownPool> towns = new LinkedHashMap<>();
      if (root.has("towns") && root.get("towns").isJsonObject()) {
         for (Entry<String, JsonElement> entry : root.getAsJsonObject("towns").entrySet()) {
            if (entry.getValue().isJsonObject()) {
               JsonObject t = entry.getValue().getAsJsonObject();
               String title = str(t, "title", "entity.blockclover.person");
               Map<String, ResidentDialogueRules.RolePool> roles = new LinkedHashMap<>();
               if (t.has("roles") && t.get("roles").isJsonObject()) {
                  for (Entry<String, JsonElement> re : t.getAsJsonObject("roles").entrySet()) {
                     if (re.getValue().isJsonObject()) {
                        JsonObject r = re.getValue().getAsJsonObject();
                        String rTitle = str(r, "title", title);
                        List<String> lines = stringList(r.get("lines"));
                        if (!lines.isEmpty()) {
                           roles.put(re.getKey(), new ResidentDialogueRules.RolePool(rTitle, List.copyOf(lines)));
                        }
                     }
                  }
               }

               List<String> defaults = stringList(t.get("defaultLines"));
               towns.put(entry.getKey().toLowerCase(Locale.ROOT), new ResidentDialogueRules.TownPool(title, Map.copyOf(roles), List.copyOf(defaults)));
            }
         }
      }

      Map<String, List<String>> fallbacks = new LinkedHashMap<>();
      if (root.has("storyFallbacks") && root.get("storyFallbacks").isJsonObject()) {
         for (Entry<String, JsonElement> entryx : root.getAsJsonObject("storyFallbacks").entrySet()) {
            List<String> lines = stringList(entryx.getValue());
            if (!lines.isEmpty()) {
               fallbacks.put(entryx.getKey().toLowerCase(Locale.ROOT), List.copyOf(lines));
            }
         }
      }

      return new ResidentDialogueRules.Pool(Map.copyOf(towns), Map.copyOf(fallbacks));
   }

   public static String inferRole(@Nullable String slotId, @Nullable String lookId) {
      String combined = ((slotId == null ? "" : slotId) + " " + (lookId == null ? "" : lookId)).toLowerCase(Locale.ROOT);
      if (combined.contains("farmer") || combined.contains("field") || combined.contains("farm") || combined.contains("crop")) {
         return "farmer";
      } else if (combined.contains("merchant")
         || combined.contains("peddler")
         || combined.contains("trader")
         || combined.contains("stall")
         || combined.contains("market")) {
         return "merchant";
      } else if (combined.contains("elder") || combined.contains("old")) {
         return "elder";
      } else if (combined.contains("youth") || combined.contains("child") || combined.contains("kid") || combined.contains("boy") || combined.contains("girl")) {
         return "youth";
      } else {
         return !combined.contains("worker")
               && !combined.contains("smith")
               && !combined.contains("timber")
               && !combined.contains("craft")
               && !combined.contains("guard")
            ? ""
            : "worker";
      }
   }

   public static ResidentDialogueRules.Greeting pickResident(
      ResidentDialogueRules.Pool pool, @Nullable String townId, @Nullable String slotId, @Nullable String lookId, int visitCount
   ) {
      String townKey = townId != null && !townId.isBlank() ? townId.toLowerCase(Locale.ROOT) : "hage";
      ResidentDialogueRules.TownPool town = pool.towns().get(townKey);
      if (town == null) {
         town = pool.towns().get("hage");
      }

      if (town == null) {
         return new ResidentDialogueRules.Greeting("entity.blockclover.person", "blockclover.resident.npc.default.1");
      } else {
         String roleKey = inferRole(slotId, lookId);
         ResidentDialogueRules.RolePool role = roleKey.isEmpty() ? null : town.roles().get(roleKey);
         if (role != null && !role.lines().isEmpty()) {
            int idx = pickIndex(slotId == null ? townKey : slotId, visitCount, role.lines().size());
            return new ResidentDialogueRules.Greeting(role.titleKey(), role.lines().get(idx));
         } else if (!town.defaultLines().isEmpty()) {
            int idx = pickIndex(slotId == null ? townKey : slotId, visitCount, town.defaultLines().size());
            return new ResidentDialogueRules.Greeting(town.titleKey(), town.defaultLines().get(idx));
         } else {
            return new ResidentDialogueRules.Greeting(town.titleKey(), "blockclover.resident.npc.default.1");
         }
      }
   }

   public static ResidentDialogueRules.Greeting pickStoryFallback(ResidentDialogueRules.Pool pool, String npcId, String speakerNameKey, int visitCount) {
      return pickStoryFallback(pool, npcId, 0, speakerNameKey, visitCount);
   }

   public static ResidentDialogueRules.Greeting pickStoryFallback(
      ResidentDialogueRules.Pool pool, String npcId, int grimoireLeaf, String speakerNameKey, int visitCount
   ) {
      String key = npcId == null ? "" : npcId.toLowerCase(Locale.ROOT);
      String resolvedKey = key;
      if ("drouot".equals(key)) {
         if (grimoireLeaf == 5 && pool.storyFallbacks().containsKey("drouot_5leaf")) {
            resolvedKey = "drouot_5leaf";
         } else if (grimoireLeaf == 4 && pool.storyFallbacks().containsKey("drouot_4leaf")) {
            resolvedKey = "drouot_4leaf";
         }
      }

      List<String> lines = pool.storyFallbacks().get(resolvedKey);
      if (lines == null || lines.isEmpty()) {
         lines = pool.storyFallbacks().get(key);
      }

      if (lines == null || lines.isEmpty()) {
         lines = pool.storyFallbacks().get("default");
      }

      if (lines != null && !lines.isEmpty()) {
         int idx = pickIndex(resolvedKey, visitCount, lines.size());
         return new ResidentDialogueRules.Greeting(speakerNameKey, lines.get(idx));
      } else {
         return new ResidentDialogueRules.Greeting(speakerNameKey, "blockclover.resident.npc.default.1");
      }
   }

   public static List<String> validateNoHyphens(ResidentDialogueRules.Pool pool, Map<String, String> lang) {
      List<String> errors = new ArrayList<>();

      for (Entry<String, ResidentDialogueRules.TownPool> te : pool.towns().entrySet()) {
         ResidentDialogueRules.TownPool town = te.getValue();
         checkKey(errors, "town " + te.getKey(), town.titleKey(), lang);

         for (String k : town.defaultLines()) {
            checkKey(errors, "town " + te.getKey(), k, lang);
         }

         for (Entry<String, ResidentDialogueRules.RolePool> re : town.roles().entrySet()) {
            checkKey(errors, "role " + te.getKey() + "/" + re.getKey(), re.getValue().titleKey(), lang);

            for (String k : re.getValue().lines()) {
               checkKey(errors, "role " + te.getKey() + "/" + re.getKey(), k, lang);
            }
         }
      }

      for (Entry<String, List<String>> fe : pool.storyFallbacks().entrySet()) {
         for (String k : fe.getValue()) {
            checkKey(errors, "story " + fe.getKey(), k, lang);
         }
      }

      return errors;
   }

   private static void checkKey(List<String> errors, String where, String key, Map<String, String> lang) {
      String value = lang.get(key);
      if (value == null || value.isBlank()) {
         errors.add(where + ": missing resident lang key " + key);
      } else if (HYPHEN.matcher(value).find()) {
         errors.add(where + ": hyphen in " + key);
      }
   }

   private static int pickIndex(String key, int visitCount, int size) {
      int hash = QuestRules.hash32(key.hashCode(), 20903);
      return Math.floorMod(hash + Math.max(0, visitCount), size);
   }

   private static ResidentDialogueRules.Pool loadFromClasspath() {
      ClassLoader cl = ResidentDialogueRules.class.getClassLoader();

      try {
         ResidentDialogueRules.Pool var4;
         try (InputStream in = cl.getResourceAsStream("data/blockclover/quests/resident_greetings.json")) {
            if (in == null) {
               return ResidentDialogueRules.Pool.EMPTY;
            }

            try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
               JsonElement el = JsonParser.parseReader(reader);
               var4 = el.isJsonObject() ? parse(el.getAsJsonObject()) : ResidentDialogueRules.Pool.EMPTY;
            }
         }

         return var4;
      } catch (RuntimeException | IOException var9) {
         return ResidentDialogueRules.Pool.EMPTY;
      }
   }

   private static String str(JsonObject o, String field, String fallback) {
      return o.has(field) && o.get(field).isJsonPrimitive() ? o.get(field).getAsString() : fallback;
   }

   private static List<String> stringList(@Nullable JsonElement el) {
      List<String> out = new ArrayList<>();
      if (el != null && el.isJsonArray()) {
         for (JsonElement item : el.getAsJsonArray()) {
            if (item.isJsonPrimitive()) {
               out.add(item.getAsString());
            }
         }
      }

      return out;
   }

   public record Greeting(String titleKey, String lineKey) {
   }

   public record Pool(Map<String, ResidentDialogueRules.TownPool> towns, Map<String, List<String>> storyFallbacks) {
      public static final ResidentDialogueRules.Pool EMPTY = new ResidentDialogueRules.Pool(Map.of(), Map.of());
   }

   public record RolePool(String titleKey, List<String> lines) {
   }

   public record TownPool(String titleKey, Map<String, ResidentDialogueRules.RolePool> roles, List<String> defaultLines) {
   }
}
