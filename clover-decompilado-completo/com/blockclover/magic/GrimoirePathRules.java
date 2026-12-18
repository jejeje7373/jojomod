package com.blockclover.magic;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

public final class GrimoirePathRules {
   public static final String PATH = "/blockclover/grimoire_unlocks.json";
   private static final Map<String, List<GrimoirePathRules.Step>> STEPS;
   private static final Map<String, List<String>> PATHS;
   private static final Map<String, String> BOOK_OF;

   private GrimoirePathRules() {
   }

   static Map<String, List<GrimoirePathRules.Step>> parseSteps(JsonObject json) {
      return json.getAsJsonArray("books")
         .asList()
         .stream()
         .<JsonObject>map(JsonElement::getAsJsonObject)
         .collect(
            Collectors.toUnmodifiableMap(
               book -> book.get("id").getAsString(),
               book -> book.getAsJsonArray("path")
                  .asList()
                  .stream()
                  .<JsonObject>map(JsonElement::getAsJsonObject)
                  .map(
                     step -> new GrimoirePathRules.Step(
                        step.get("move").getAsString(), step.get("level").getAsInt(), step.get("quest").isJsonNull() ? null : step.get("quest").getAsString()
                     )
                  )
                  .toList()
            )
         );
   }

   static Map<String, List<String>> parse(JsonObject json) {
      return parseSteps(json)
         .entrySet()
         .stream()
         .collect(Collectors.toUnmodifiableMap(Entry::getKey, e -> e.getValue().stream().map(GrimoirePathRules.Step::move).toList()));
   }

   public static Map<String, List<String>> paths() {
      return PATHS;
   }

   public static List<GrimoirePathRules.Step> steps(String book) {
      return STEPS.getOrDefault(book, List.of());
   }

   public static String questTitleKey(String quest) {
      int slash = quest.indexOf(47);
      String chapter = quest.substring(0, slash);
      String namespace = chapter.equals("journey") ? "road" : chapter;
      return "blockclover." + namespace + ".q." + quest.substring(slash + 1) + ".title";
   }

   @Nullable
   public static String bookOf(String move) {
      return BOOK_OF.get(move);
   }

   public static List<String> order(String book, List<String> pages) {
      return order(pages, PATHS.getOrDefault(book, List.of()));
   }

   static List<String> order(List<String> pages, List<String> path) {
      LinkedHashSet<String> out = new LinkedHashSet<>(path);
      out.retainAll(pages);
      out.addAll(pages);
      return List.copyOf(out);
   }

   static {
      try (InputStreamReader in = new InputStreamReader(
            Objects.requireNonNull(GrimoirePathRules.class.getResourceAsStream("/blockclover/grimoire_unlocks.json"), "/blockclover/grimoire_unlocks.json"),
            StandardCharsets.UTF_8
         )) {
         STEPS = parseSteps(JsonParser.parseReader(in).getAsJsonObject());
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }

      PATHS = STEPS.entrySet()
         .stream()
         .collect(Collectors.toUnmodifiableMap(Entry::getKey, e -> e.getValue().stream().map(GrimoirePathRules.Step::move).toList()));
      Map<String, String> bookOf = new HashMap<>();
      PATHS.forEach((book, path) -> path.forEach(move -> bookOf.put(move, book)));
      BOOK_OF = Map.copyOf(bookOf);
   }

   public record Step(String move, int level, @Nullable String quest) {
   }
}
