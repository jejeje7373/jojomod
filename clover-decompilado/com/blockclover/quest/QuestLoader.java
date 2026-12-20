package com.blockclover.quest;

import com.blockclover.BlockClover;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jspecify.annotations.Nullable;

public final class QuestLoader extends SimplePreparableReloadListener<QuestLoader.Parsed> {
   static final Identifier QUESTS = BlockClover.id("quests/prelude.json");
   static final Identifier ROAD = BlockClover.id("quests/kikka_road.json");
   static final Identifier SITES = BlockClover.id("quests/hage_sites.json");
   static final double DEFAULT_RADIUS = 8.0;
   @Nullable
   private static volatile QuestData data;
   private static volatile Map<String, QuestLoader.Site> sites = Map.of();
   private static volatile List<String> errors = List.of();

   @Nullable
   public static QuestData data() {
      return data;
   }

   public static Map<String, QuestLoader.Site> sites() {
      return sites;
   }

   public static List<String> errors() {
      return errors;
   }

   static QuestLoader.Parsed parse(@Nullable JsonElement quests, @Nullable JsonElement siteFile) {
      List<String> found = new ArrayList<>();
      QuestData parsed = null;
      if (quests == null) {
         found.add(QUESTS + ": missing or not JSON");
      } else {
         List<String> bad = QuestValidator.validate(quests);
         if (bad.isEmpty()) {
            try {
               parsed = QuestData.of(quests.getAsJsonObject());
            } catch (RuntimeException var6) {
               found.add(QUESTS + ": " + var6);
            }
         }

         found.addAll(bad);
      }

      return new QuestLoader.Parsed(parsed, siteFile == null ? null : parseSites(siteFile, found), List.copyOf(found));
   }

   @Nullable
   private static Map<String, QuestLoader.Site> parseSites(JsonElement file, List<String> found) {
      Map<String, QuestLoader.Site> out = new LinkedHashMap<>();
      int before = found.size();
      if (!file.isJsonObject()) {
         found.add(SITES + ": not an object");
         return null;
      } else {
         file.getAsJsonObject()
            .entrySet()
            .forEach(
               e -> {
                  try {
                     JsonObject o = ((JsonElement)e.getValue()).getAsJsonObject();
                     QuestLoader.Site site = new QuestLoader.Site(
                        o.get("x").getAsDouble(),
                        o.get("y").getAsDouble(),
                        o.get("z").getAsDouble(),
                        o.has("radius") ? o.get("radius").getAsDouble() : 8.0,
                        o.get("anchors")
                     );
                     if (!Double.isFinite(site.x + site.y + site.z) || !(site.radius > 0.0)) {
                        throw new IllegalArgumentException("not finite, or no radius");
                     }

                     out.put((String)e.getKey(), site);
                  } catch (RuntimeException var5) {
                     found.add(SITES + ": " + (String)e.getKey() + ": " + var5.getMessage());
                  }
               }
            );
         return found.size() == before ? Map.copyOf(out) : null;
      }
   }

   static void accept(QuestLoader.Parsed parsed) {
      if (parsed.data != null) {
         data = parsed.data;
      }

      if (parsed.sites != null) {
         sites = parsed.sites;
      }

      errors = parsed.errors;
   }

   @Nullable
   private static JsonElement read(ResourceManager manager, Identifier id) {
      Resource resource = (Resource)manager.getResource(id).orElse(null);
      if (resource == null) {
         return null;
      } else {
         try {
            JsonElement var4;
            try (Reader reader = resource.openAsReader()) {
               var4 = JsonParser.parseReader(reader);
            }

            return var4;
         } catch (Exception var8) {
            BlockClover.LOGGER.error("Quests: cannot read {}", id, var8);
            return id.equals(SITES) ? JsonNull.INSTANCE : null;
         }
      }
   }

   protected QuestLoader.Parsed prepare(ResourceManager manager, ProfilerFiller profiler) {
      JsonElement quests = read(manager, QUESTS);
      JsonElement sites = read(manager, SITES);
      JsonElement road = read(manager, ROAD);
      if (quests != null && sites != null && road != null && road.isJsonObject()) {
         QuestLoader.Parsed parsed = withRoad(quests, sites, road.getAsJsonObject());
         if (parsed.data != null) {
            try {
               QuestContentHistory.RELEASED.validateLoaded(parsed.data);
            } catch (IllegalArgumentException var8) {
               return new QuestLoader.Parsed(null, null, List.of(var8.getMessage()));
            }
         }

         return parsed;
      } else {
         return new QuestLoader.Parsed(null, null, List.of("Missing quest data, authored sites or road to Kikka"));
      }
   }

   static QuestLoader.Parsed withRoad(JsonElement quests, JsonElement sites, JsonObject road) {
      try {
         JsonObject data = quests.getAsJsonObject().deepCopy();
         JsonObject places = sites.getAsJsonObject().deepCopy();

         for (String list : List.of("quests", "places", "npcs")) {
            road.getAsJsonArray(list).forEach(data.getAsJsonArray(list)::add);
         }

         for (String obj : List.of("dialogues", "lang")) {
            road.getAsJsonObject(obj).entrySet().forEach(e -> data.getAsJsonObject(obj).add((String)e.getKey(), (JsonElement)e.getValue()));
         }

         road.getAsJsonObject("sites").entrySet().forEach(e -> places.add((String)e.getKey(), (JsonElement)e.getValue()));
         QuestLoader.Parsed parsed = parse(data, places);
         return parsed.errors.isEmpty() ? parsed : new QuestLoader.Parsed(null, null, parsed.errors);
      } catch (RuntimeException var7) {
         return new QuestLoader.Parsed(null, null, List.of(ROAD + ": " + var7));
      }
   }

   protected void apply(QuestLoader.Parsed parsed, ResourceManager manager, ProfilerFiller profiler) {
      accept(parsed);
      if (!parsed.errors.isEmpty()) {
         BlockClover.LOGGER
            .error(
               "Quests: refused{}, the previous data stays:\n  {}", data == null ? " (no good data: the story is off)" : "", String.join("\n  ", parsed.errors)
            );
      }
   }

   record Parsed(@Nullable QuestData data, @Nullable Map<String, QuestLoader.Site> sites, List<String> errors) {
   }

   public record Site(double x, double y, double z, double radius, @Nullable JsonElement anchors) {
   }
}
