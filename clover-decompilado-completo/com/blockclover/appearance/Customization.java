package com.blockclover.appearance;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public record Customization(
   CloverAppearance startingLook,
   Map<String, Customization.Field> fields,
   Map<String, List<String>> modes,
   List<Customization.Tab> tabs,
   Map<String, OutfitHeadwear.Entry> headwear
) {
   public static final String RESOURCE = "/blockclover/customization.json";
   public static final String START = "start";
   public static final String EDIT = "edit";
   @Nullable
   private static Customization loaded;

   public static synchronized Customization get() {
      if (loaded == null) {
         try (InputStream in = Customization.class.getResourceAsStream("/blockclover/customization.json")) {
            if (in == null) {
               throw new IllegalStateException("Missing /blockclover/customization.json");
            }

            loaded = parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
         } catch (IOException var5) {
            throw new IllegalStateException("Cannot read /blockclover/customization.json", var5);
         }
      }

      return loaded;
   }

   private static Customization parse(JsonObject json) {
      Map<String, String> look = new LinkedHashMap<>();
      json.getAsJsonObject("startingLook").entrySet().forEach(e -> look.put((String)e.getKey(), ((JsonElement)e.getValue()).getAsString()));
      Map<String, Customization.Field> fields = new LinkedHashMap<>();
      json.getAsJsonObject("fields").entrySet().forEach(e -> {
         JsonObject field = ((JsonElement)e.getValue()).getAsJsonObject();
         List<String> options = new ArrayList<>();
         field.getAsJsonArray("options").forEach(o -> options.add(o.getAsJsonObject().get("id").getAsString()));
         fields.put((String)e.getKey(), new Customization.Field((String)e.getKey(), "style".equals(field.get("kind").getAsString()), List.copyOf(options)));
      });
      Map<String, List<String>> modes = new LinkedHashMap<>();
      json.getAsJsonObject("modes")
         .entrySet()
         .forEach(e -> modes.put((String)e.getKey(), strings(((JsonElement)e.getValue()).getAsJsonObject().get("fields"))));
      List<Customization.Tab> tabs = new ArrayList<>();
      json.getAsJsonArray("tabs").forEach(t -> {
         List<List<String>> rows = new ArrayList<>();
         t.getAsJsonObject().getAsJsonArray("rows").forEach(row -> rows.add(strings(row)));
         tabs.add(new Customization.Tab(t.getAsJsonObject().get("id").getAsString(), List.copyOf(rows)));
      });
      Map<String, OutfitHeadwear.Entry> headwear = new LinkedHashMap<>();
      json.getAsJsonObject("headwear")
         .entrySet()
         .forEach(e -> headwear.put((String)e.getKey(), OutfitHeadwear.Entry.read(((JsonElement)e.getValue()).getAsJsonObject())));
      return new Customization(CloverAppearance.of(1, look), fields, modes, List.copyOf(tabs), Map.copyOf(headwear));
   }

   private static List<String> strings(JsonElement array) {
      List<String> out = new ArrayList<>();
      array.getAsJsonArray().forEach(e -> out.add(e.getAsString()));
      return List.copyOf(out);
   }

   public Customization.Answer verify(
      String mode, CloverAppearance saved, List<CloverAppearanceRules.Choice> picks, Collection<CloverAppearanceRules.Choice> owned
   ) {
      List<String> open = this.modes.get(mode);
      Map<String, String> had = saved.choices();
      String outfit = picks.stream()
         .filter(pickx -> pickx.field().equals("outfit"))
         .findFirst()
         .map(CloverAppearanceRules.Choice::option)
         .orElse(saved.outfit());
      Set<String> seen = new HashSet<>();

      for (CloverAppearanceRules.Choice pick : picks) {
         if (!seen.add(pick.field())) {
            return Customization.Answer.REFUSED_BAD;
         }

         if (pick.field().equals("headpiece")) {
            OutfitHeadwear.Entry piece = this.headwear.get(outfit);
            if (!open.contains("outfit")
               || piece == null
               || !this.allowed(mode, new CloverAppearanceRules.Choice("outfit", outfit), owned)
               || !pick.option().equals("none") && !pick.option().equals(piece.id())) {
               return Customization.Answer.REFUSED_LOCKED;
            }
         } else {
            if (!open.contains(pick.field())) {
               return Customization.Answer.REFUSED_LOCKED;
            }

            boolean kept = mode.equals("edit") && pick.option().equals(had.get(pick.field()));
            if (!kept && !this.allowed(mode, pick, owned)) {
               return Customization.Answer.REFUSED_UNKNOWN;
            }
         }
      }

      return !picks.isEmpty() && (!mode.equals("start") || seen.containsAll(open)) ? Customization.Answer.OK : Customization.Answer.REFUSED_BAD;
   }

   private boolean allowed(String mode, CloverAppearanceRules.Choice pick, Collection<CloverAppearanceRules.Choice> owned) {
      return this.fields.get(pick.field()).options().contains(pick.option())
         || mode.equals("edit") && owned.contains(pick) && AppearanceCatalog.get().field(pick.field()).hasOption(pick.option());
   }

   public CloverAppearance apply(String mode, CloverAppearance saved, List<CloverAppearanceRules.Choice> picks) {
      CloverAppearance base = mode.equals("start") ? this.startingLook : saved;
      CloverAppearance next = CloverAppearanceRules.apply(base, picks);
      return !base.outfit().equals(next.outfit()) && picks.stream().noneMatch(p -> p.field().equals("headpiece"))
         ? OutfitHeadwear.wear(next, next.outfit(), true)
         : next;
   }

   public static enum Answer {
      OK,
      REFUSED_BAD,
      REFUSED_LOCKED,
      REFUSED_UNKNOWN,
      REFUSED_BUSY;
   }

   public record Field(String id, boolean style, List<String> options) {
   }

   public record Tab(String id, List<List<String>> rows) {
   }
}
