package com.blockclover.skill;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public final class SkillTrees {
   public static final String DIR = "/data/blockclover/skill_trees/";
   public static final List<String> BOOKS = List.of("asta", "heath", "lotus", "luck", "magna", "mars", "mimosa", "noelle", "revchi", "sekke", "yuno");
   @Nullable
   private static volatile SkillTrees.Loaded loaded;

   private SkillTrees() {
   }

   private static SkillTrees.Loaded load() {
      SkillTrees.Loaded existing = loaded;
      if (existing != null) {
         return existing;
      } else {
         synchronized (SkillTrees.class) {
            if (loaded != null) {
               return loaded;
            } else {
               Map<String, SkillTreeDef.Tree> trees = new LinkedHashMap<>();
               Map<String, String> moveToBook = new LinkedHashMap<>();
               Map<String, String> moveToNode = new LinkedHashMap<>();

               for (String book : BOOKS) {
                  JsonObject json = readJson("/data/blockclover/skill_trees/" + book + ".json");
                  SkillTreeDef.Tree tree = SkillTreeRules.normalizeTree(json);
                  trees.put(book, tree);

                  for (SkillTreeDef.Node node : tree.nodes()) {
                     if (node.isActiveMove()) {
                        String moveId = node.activeMoveId(book);
                        if (moveId != null) {
                           moveToBook.put(moveId, book);
                           moveToNode.put(moveId, node.id());
                        }
                     }
                  }
               }

               Map<String, Map<String, String>> shorts = new LinkedHashMap<>();
               JsonObject rawShorts = readJson("/data/blockclover/skill_trees/short_effects.json");

               for (Entry<String, JsonElement> bookEntry : rawShorts.entrySet()) {
                  Map<String, String> perBook = new LinkedHashMap<>();

                  for (Entry<String, JsonElement> nodeEntry : bookEntry.getValue().getAsJsonObject().entrySet()) {
                     perBook.put(nodeEntry.getKey(), nodeEntry.getValue().getAsString());
                  }

                  shorts.put(bookEntry.getKey(), Collections.unmodifiableMap(perBook));
               }

               loaded = new SkillTrees.Loaded(
                  Collections.unmodifiableMap(trees),
                  Collections.unmodifiableMap(shorts),
                  Collections.unmodifiableMap(moveToBook),
                  Collections.unmodifiableMap(moveToNode)
               );
               return loaded;
            }
         }
      }
   }

   private static JsonObject readJson(String resourcePath) {
      InputStream stream = SkillTrees.class.getResourceAsStream(resourcePath);
      if (stream == null) {
         throw new IllegalStateException("Missing packaged skill tree resource: " + resourcePath);
      } else {
         try {
            JsonObject var3;
            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
               var3 = JsonParser.parseReader(reader).getAsJsonObject();
            }

            return var3;
         } catch (IOException var7) {
            throw new UncheckedIOException("Failed reading " + resourcePath, var7);
         }
      }
   }

   public static Map<String, SkillTreeDef.Tree> all() {
      return load().trees();
   }

   @Nullable
   public static SkillTreeDef.Tree get(@Nullable String book) {
      return book != null && !book.isEmpty() ? load().trees().get(book) : null;
   }

   public static Map<String, Map<String, String>> shortEffects() {
      return load().shortEffects();
   }

   public static String shortEffect(@Nullable String book, @Nullable String nodeId) {
      if (book != null && nodeId != null) {
         Map<String, String> map = load().shortEffects().get(book);
         return map == null ? "" : map.getOrDefault(nodeId, "");
      } else {
         return "";
      }
   }

   public static boolean isTreeMove(@Nullable String moveId) {
      return moveId != null && load().moveToBook().containsKey(moveId);
   }

   @Nullable
   public static String bookOfMove(@Nullable String moveId) {
      return moveId == null ? null : load().moveToBook().get(moveId);
   }

   @Nullable
   public static String nodeOfMove(@Nullable String moveId) {
      return moveId == null ? null : load().moveToNode().get(moveId);
   }

   public static Map<String, String> allTreeMoves() {
      return load().moveToBook();
   }

   private record Loaded(
      Map<String, SkillTreeDef.Tree> trees, Map<String, Map<String, String>> shortEffects, Map<String, String> moveToBook, Map<String, String> moveToNode
   ) {
   }
}
