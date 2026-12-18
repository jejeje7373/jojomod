package com.blockclover.client.relic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public final class RelicCatalog {
   static final String PATH = "/assets/blockclover/ui/relics.json";
   @Nullable
   private static RelicCatalog loaded;
   public final RelicCatalog.Rules rules;
   public final List<RelicCatalog.Tome> tomes;
   public final List<RelicCatalog.Scroll> scrolls;

   private RelicCatalog(JsonObject o) {
      JsonObject r = o.getAsJsonObject("rules");
      this.rules = new RelicCatalog.Rules(r.get("scrollSlotCooldownSeconds").getAsInt(), r.get("maxTier").getAsInt(), r.get("scrollStack").getAsInt());
      List<RelicCatalog.Tome> t = new ArrayList<>();

      for (JsonElement e : o.getAsJsonArray("tomes")) {
         JsonObject x = e.getAsJsonObject();
         Map<String, String> note = new LinkedHashMap<>();
         x.getAsJsonObject("note").entrySet().forEach(n -> note.put((String)n.getKey(), ((JsonElement)n.getValue()).getAsString()));
         JsonElement cn = x.get("cooldownNote");
         t.add(
            new RelicCatalog.Tome(
               str(x, "id"),
               str(x, "tint"),
               x.get("cooldown").getAsInt(),
               cn != null && !cn.isJsonNull() ? cn.getAsString() : null,
               strings(x.getAsJsonArray("fits")),
               Map.copyOf(note),
               str(x, "source")
            )
         );
      }

      this.tomes = List.copyOf(t);
      List<RelicCatalog.Scroll> s = new ArrayList<>();

      for (JsonElement e : o.getAsJsonArray("scrolls")) {
         JsonObject x = e.getAsJsonObject();
         s.add(new RelicCatalog.Scroll(str(x, "id"), str(x, "element"), str(x, "role"), str(x, "source")));
      }

      this.scrolls = List.copyOf(s);
   }

   public static RelicCatalog get() {
      RelicCatalog c = loaded;
      if (c == null) {
         try (InputStreamReader in = new InputStreamReader(
               Objects.requireNonNull(RelicCatalog.class.getResourceAsStream("/assets/blockclover/ui/relics.json"), "/assets/blockclover/ui/relics.json"),
               StandardCharsets.UTF_8
            )) {
            c = loaded = new RelicCatalog(JsonParser.parseReader(in).getAsJsonObject());
         } catch (IOException var6) {
            throw new UncheckedIOException(var6);
         }
      }

      return c;
   }

   @Nullable
   public RelicCatalog.Tome tome(@Nullable String id) {
      for (RelicCatalog.Tome t : this.tomes) {
         if (t.id.equals(id)) {
            return t;
         }
      }

      return null;
   }

   @Nullable
   public RelicCatalog.Scroll scroll(@Nullable String id) {
      for (RelicCatalog.Scroll s : this.scrolls) {
         if (s.id.equals(id)) {
            return s;
         }
      }

      return null;
   }

   public static String sourceKey(String source) {
      return "blockclover.relic.source." + source.replace(':', '.');
   }

   private static String str(JsonObject o, String k) {
      return o.get(k).getAsString();
   }

   private static List<String> strings(JsonArray a) {
      List<String> out = new ArrayList<>();
      a.forEach(e -> out.add(e.getAsString()));
      return List.copyOf(out);
   }

   public record Rules(int scrollSlotCooldownSeconds, int maxTier, int scrollStack) {
   }

   public record Scroll(String id, String element, String role, String source) {
   }

   public record Tome(String id, String tint, int cooldown, @Nullable String cooldownNote, List<String> fits, Map<String, String> note, String source) {
      public boolean fits(@Nullable String book) {
         return book != null && this.fits.contains(book);
      }
   }
}
