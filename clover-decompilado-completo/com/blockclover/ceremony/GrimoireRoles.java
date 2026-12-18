package com.blockclover.ceremony;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public final class GrimoireRoles {
   public static final String PATH = "/blockclover/grimoire_roles.json";
   private static final Map<String, GrimoireRoles.Role> BOOKS;
   private static final List<String> ORDER;

   private GrimoireRoles() {
   }

   @Nullable
   public static GrimoireRoles.Role of(@Nullable String book) {
      return book == null ? null : BOOKS.get(book);
   }

   public static List<String> books() {
      return ORDER;
   }

   static {
      JsonObject json;
      try (InputStreamReader in = new InputStreamReader(
            Objects.requireNonNull(GrimoireRoles.class.getResourceAsStream("/blockclover/grimoire_roles.json"), "/blockclover/grimoire_roles.json"),
            StandardCharsets.UTF_8
         )) {
         json = JsonParser.parseReader(in).getAsJsonObject();
      } catch (IOException var10) {
         throw new UncheckedIOException(var10);
      }

      JsonObject roles = json.getAsJsonObject("roles");
      LinkedHashMap<String, GrimoireRoles.Role> books = new LinkedHashMap<>();

      for (Entry<String, JsonElement> e : json.getAsJsonObject("books").entrySet()) {
         JsonObject b = e.getValue().getAsJsonObject();
         String kind = b.get("role").getAsString();
         JsonObject r = Objects.requireNonNull(roles.getAsJsonObject(kind), "grimoire role kind " + kind);
         books.put(
            e.getKey(),
            new GrimoireRoles.Role(
               e.getKey(), kind, r.get("emblem").getAsString(), b.get("name").getAsString(), r.get("label").getAsString(), b.get("line").getAsString()
            )
         );
      }

      BOOKS = Map.copyOf(books);
      ORDER = List.copyOf(books.keySet());
   }

   public record Role(String book, String kind, String emblem, String name, String word, String line) {
      public String nameKey() {
         return "blockclover.grimoire.role." + this.book + ".name";
      }

      public String lineKey() {
         return "blockclover.grimoire.role." + this.book + ".line";
      }

      public String kindKey() {
         return "blockclover.grimoire.role_kind." + this.kind;
      }
   }
}
