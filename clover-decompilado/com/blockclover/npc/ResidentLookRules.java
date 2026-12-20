package com.blockclover.npc;

import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.worldgen.TownResidentsData.Place;
import com.blockclover.worldgen.TownResidentsData.Route;
import com.blockclover.worldgen.TownResidentsData.Town;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ResidentLookRules {
   public static final List<String> FIELDS = List.of("skinTone", "hairStyle", "hairColor", "eyeShape", "eyeColor", "outfit", "facialHair", "headpiece", "scale");
   public static final String PREFIX = "resident:";

   private ResidentLookRules() {
   }

   public static ResidentLookRules.Data parse(JsonObject json) {
      Map<String, String> roleGroups = new LinkedHashMap<>();
      json.getAsJsonObject("roleGroups").entrySet().forEach(e -> roleGroups.put((String)e.getKey(), ((JsonElement)e.getValue()).getAsString()));
      Map<String, Map<String, String>> nearGroups = new LinkedHashMap<>();
      json.getAsJsonObject("nearGroups").entrySet().forEach(e -> {
         Map<String, String> group = new LinkedHashMap<>();
         ((JsonElement)e.getValue()).getAsJsonObject().entrySet().forEach(g -> group.put((String)g.getKey(), ((JsonElement)g.getValue()).getAsString()));
         nearGroups.put((String)e.getKey(), group);
      });
      Map<String, Map<String, List<String>>> kinds = new LinkedHashMap<>();
      json.getAsJsonObject("kinds").entrySet().forEach(e -> kinds.put((String)e.getKey(), lists(((JsonElement)e.getValue()).getAsJsonObject())));
      return new ResidentLookRules.Data(
         json.get("attempts").getAsInt(),
         strings(json.getAsJsonArray("nearFields")),
         json.get("nearLimit").getAsInt(),
         nearGroups,
         json.get("outfitLimit").getAsInt(),
         roleGroups,
         json.get("defaultGroup").getAsString(),
         lists(json.getAsJsonObject("groups")),
         lists(json.getAsJsonObject("roleOutfits")),
         kinds
      );
   }

   private static Map<String, List<String>> lists(JsonObject json) {
      Map<String, List<String>> out = new LinkedHashMap<>();
      json.entrySet().forEach(e -> out.put((String)e.getKey(), strings(((JsonElement)e.getValue()).getAsJsonArray())));
      return out;
   }

   private static List<String> strings(JsonArray array) {
      List<String> out = new ArrayList<>(array.size());

      for (JsonElement e : array) {
         out.add(e.getAsString());
      }

      return List.copyOf(out);
   }

   public static int fnv1a(String text) {
      int h = -2128831035;

      for (int i = 0; i < text.length(); i++) {
         h ^= text.charAt(i);
         h *= 16777619;
      }

      return h & 2147483647;
   }

   public static List<ResidentLookRules.Slot> townSlots(Town town) {
      List<ResidentLookRules.Slot> slots = new ArrayList<>();

      for (Route r : town.routes()) {
         if (!r.stops().isEmpty()) {
            slots.add(new ResidentLookRules.Slot(r.id(), r.roles().isEmpty() ? "villager" : r.roles().get(fnv1a(r.id()) % r.roles().size())));
         }
      }

      if (slots.isEmpty()) {
         for (Place p : town.places()) {
            slots.add(new ResidentLookRules.Slot(p.id(), p.role()));
         }
      }

      return slots;
   }

   private static ResidentLookRules.Picked candidate(ResidentLookRules.Data data, ResidentLookRules.Slot slot, int seed) {
      List<String> group = data.groups().get(data.roleGroups().getOrDefault(slot.role(), data.defaultGroup()));
      String kindId = group.get(pick(seed, 0, group.size()));
      Map<String, List<String>> kind = data.kinds().get(kindId);
      Map<String, String> look = new LinkedHashMap<>();

      for (int i = 0; i < FIELDS.size(); i++) {
         String field = FIELDS.get(i);
         List<String> pool = kind.get(field);
         List<String> roleOutfits = data.roleOutfits().get(slot.role());
         if (field.equals("outfit") && roleOutfits != null) {
            List<String> allowed = pool.stream().filter(roleOutfits::contains).toList();
            if (!allowed.isEmpty()) {
               pool = allowed;
            }
         }

         look.put(field, pool.get(pick(seed, i + 1, pool.size())));
      }

      return new ResidentLookRules.Picked(slot.id(), slot.role(), kindId, look);
   }

   private static int pick(int seed, int salt, int size) {
      return Integer.remainderUnsigned(CloverAppearanceRules.hash32(seed, salt), size);
   }

   static String near(ResidentLookRules.Data data, String field, String value) {
      return data.nearGroups().getOrDefault(field, Map.of()).getOrDefault(value, value);
   }

   static int matches(ResidentLookRules.Data data, Map<String, String> a, Map<String, String> b) {
      int n = 0;

      for (String f : data.nearFields()) {
         if (near(data, f, a.get(f)).equals(near(data, f, b.get(f)))) {
            n++;
         }
      }

      return n;
   }

   public static List<ResidentLookRules.Picked> pickTown(ResidentLookRules.Data data, String townId, List<ResidentLookRules.Slot> slots) {
      List<ResidentLookRules.Picked> out = new ArrayList<>(slots.size());

      for (ResidentLookRules.Slot slot : slots) {
         int base = fnv1a(townId + "/" + slot.id());
         ResidentLookRules.Picked best = null;
         int bestScore = Integer.MAX_VALUE;

         for (int a = 0; a < data.attempts(); a++) {
            ResidentLookRules.Picked look = candidate(data, slot, CloverAppearanceRules.hash32(base, a));
            int worst = 0;
            int worn = 0;

            for (ResidentLookRules.Picked other : out) {
               worst = Math.max(worst, matches(data, look.look(), other.look()));
               if (other.look().get("outfit").equals(look.look().get("outfit"))) {
                  worn++;
               }
            }

            if (worn >= data.outfitLimit()) {
               worst += data.nearFields().size() + 1;
            }

            if (worst < bestScore) {
               best = look;
               bestScore = worst;
            }

            if (worst < data.nearLimit()) {
               break;
            }
         }

         out.add(best);
      }

      return out;
   }

   public static String lookId(Map<String, String> look) {
      StringBuilder sb = new StringBuilder("resident:");

      for (int i = 0; i < FIELDS.size(); i++) {
         sb.append(i == 0 ? "" : ",").append(look.get(FIELDS.get(i)));
      }

      return sb.toString();
   }

   public record Data(
      int attempts,
      List<String> nearFields,
      int nearLimit,
      Map<String, Map<String, String>> nearGroups,
      int outfitLimit,
      Map<String, String> roleGroups,
      String defaultGroup,
      Map<String, List<String>> groups,
      Map<String, List<String>> roleOutfits,
      Map<String, Map<String, List<String>>> kinds
   ) {
   }

   public record Picked(String id, String role, String kind, Map<String, String> look) {
   }

   public record Slot(String id, String role) {
   }
}
