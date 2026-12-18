package com.blockclover.appearance;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import org.jspecify.annotations.Nullable;

public record CharacterStyle(
   String id,
   String label,
   int density,
   String light,
   Map<String, String> outfitLights,
   @Nullable CharacterStyle.Outline outline,
   String bodyGeo,
   int[] keys,
   Map<String, Map<String, List<String>>> channels,
   List<CharacterStyle.LayerDef> layers,
   List<CharacterStyle.PartDef> parts,
   List<AppearanceCatalog.Field> fields
) {
   public static final String BODY = "body";

   private static boolean matches(Map<String, List<String>> when, Map<String, String> record) {
      for (Entry<String, List<String>> condition : when.entrySet()) {
         String option = record.get(condition.getKey());
         if (option == null || !condition.getValue().contains(option)) {
            return false;
         }
      }

      return true;
   }

   private static Map<String, List<String>> conditions(JsonObject json) {
      Map<String, List<String>> out = new LinkedHashMap<>();

      for (Entry<String, JsonElement> condition : json.entrySet()) {
         out.put(condition.getKey(), condition.getValue().getAsJsonArray().asList().stream().<String>map(JsonElement::getAsString).toList());
      }

      return Map.copyOf(out);
   }

   public static CharacterStyle parse(JsonObject json) {
      Map<String, Map<String, List<String>>> channels = new LinkedHashMap<>();

      for (Entry<String, JsonElement> channel : json.getAsJsonObject("channels").entrySet()) {
         Map<String, List<String>> ramps = new LinkedHashMap<>();

         for (Entry<String, JsonElement> ramp : channel.getValue().getAsJsonObject().getAsJsonObject("ramps").entrySet()) {
            List<String> colors = new ArrayList<>();
            ramp.getValue().getAsJsonArray().forEach(c -> colors.add(c.getAsString()));
            ramps.put(ramp.getKey(), List.copyOf(colors));
         }

         channels.put(channel.getKey(), ramps);
      }

      List<CharacterStyle.LayerDef> layers = new ArrayList<>();

      for (JsonElement element : json.getAsJsonArray("layers")) {
         JsonObject l = element.getAsJsonObject();
         layers.add(new CharacterStyle.LayerDef(l.get("id").getAsString(), l.get("png").getAsString(), optString(l, "channel")));
      }

      int density = json.get("density").getAsInt();
      List<CharacterStyle.PartDef> parts = new ArrayList<>();

      for (JsonElement element : json.getAsJsonArray("parts")) {
         JsonObject p = element.getAsJsonObject();
         Map<String, List<String>> when = p.has("when") ? conditions(p.getAsJsonObject("when")) : Map.of();
         List<Map<String, List<String>>> unless = new ArrayList<>();
         if (p.has("unless")) {
            p.getAsJsonArray("unless").forEach(entryx -> unless.add(conditions(entryx.getAsJsonObject())));
         }

         List<CharacterStyle.Swap> swaps = new ArrayList<>();
         if (p.has("swaps")) {
            for (JsonElement entry : p.getAsJsonArray("swaps")) {
               JsonObject swap = entry.getAsJsonObject();
               swaps.add(new CharacterStyle.Swap(conditions(swap.getAsJsonObject("when")), swap.get("geo").getAsString()));
            }
         }

         List<String> geos = null;
         if (p.has("optional") && p.get("optional").getAsBoolean()) {
            geos = p.getAsJsonArray("availableGeos").asList().stream().<String>map(JsonElement::getAsString).toList();
         }

         parts.add(
            new CharacterStyle.PartDef(
               p.get("id").getAsString(),
               p.get("geo").getAsString(),
               p.get("png").getAsString(),
               optString(p, "channel"),
               p.has("density") ? p.get("density").getAsInt() : density,
               p.has("mips") ? p.get("mips").getAsInt() : 0,
               geos,
               when,
               List.copyOf(unless),
               List.copyOf(swaps)
            )
         );
      }

      int[] keys = new int[json.getAsJsonArray("keys").size()];

      for (int i = 0; i < keys.length; i++) {
         keys[i] = json.getAsJsonArray("keys").get(i).getAsInt();
      }

      CharacterStyle.Outline outline = null;
      if (json.has("outline") && json.get("outline").isJsonObject()) {
         JsonObject o = json.getAsJsonObject("outline");
         outline = new CharacterStyle.Outline(o.get("px").getAsDouble(), o.get("color").getAsString());
      }

      Map<String, String> outfitLights = new LinkedHashMap<>();
      if (json.has("outfitLights")) {
         json.getAsJsonObject("outfitLights")
            .entrySet()
            .forEach(entryx -> outfitLights.put((String)entryx.getKey(), ((JsonElement)entryx.getValue()).getAsString()));
      }

      return new CharacterStyle(
         json.get("id").getAsString(),
         json.get("label").getAsString(),
         density,
         json.has("light") ? json.get("light").getAsString() : "vanilla",
         Map.copyOf(outfitLights),
         outline,
         json.getAsJsonObject("body").get("geo").getAsString(),
         keys,
         channels,
         List.copyOf(layers),
         List.copyOf(parts),
         AppearanceCatalog.parseFields(json.getAsJsonArray("fields"))
      );
   }

   public String lightFor(@Nullable String outfit) {
      return outfit == null ? this.light : this.outfitLights.getOrDefault(outfit, this.light);
   }

   @Nullable
   private static String optString(JsonObject json, String key) {
      return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsString() : null;
   }

   public List<CharacterStyle.TextureDef> textures() {
      return this.textures(null);
   }

   public List<CharacterStyle.TextureDef> textures(@Nullable Map<String, String> record) {
      return this.textures(record, false);
   }

   public List<CharacterStyle.TextureDef> textures(@Nullable Map<String, String> record, boolean shopCut) {
      List<CharacterStyle.TextureDef> out = new ArrayList<>();
      List<CharacterStyle.LayerDef> bodyLayers = this.layers;

      for (CharacterStyle.PartDef part : this.parts) {
         if (!shopCut || !part.id().equals("emblem")) {
            String geo = record == null ? part.geo() : part.wornGeo(record);
            if (geo == null && part.id().equals("hair")) {
               bodyLayers = this.layers.stream().filter(layer -> !layer.id().equals("hairshade")).toList();
            }

            if (geo != null && (record == null || part.appliesTo(record, geo))) {
               if (shopCut && part.id().equals("outfit")) {
                  geo = "shop/" + geo;
               }

               CharacterStyle.LayerDef image = new CharacterStyle.LayerDef(part.id(), part.png(), part.channel());
               out.add(new CharacterStyle.TextureDef(part.id(), geo, List.of(image), part.density(), part.mips()));
            }
         }
      }

      out.addFirst(new CharacterStyle.TextureDef("body", this.bodyGeo, bodyLayers, this.density, 0));
      return out;
   }

   public static int[] geoTextureSize(JsonObject geo, int density) {
      JsonObject description;
      try {
         description = geo.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonObject("description");
      } catch (RuntimeException var5) {
         description = null;
      }

      if (description == null) {
         throw new IllegalArgumentException("not a .geo.json (no minecraft:geometry[0].description)");
      } else {
         int w = description.has("texture_width") ? description.get("texture_width").getAsInt() : 64;
         int h = description.has("texture_height") ? description.get("texture_height").getAsInt() : 64;
         return new int[]{w * density, h * density};
      }
   }

   public record LayerDef(String id, String png, @Nullable String channel) {
   }

   public record Outline(double px, String color) {
   }

   public record PartDef(
      String id,
      String geo,
      String png,
      @Nullable String channel,
      int density,
      int mips,
      @Nullable List<String> availableGeos,
      Map<String, List<String>> when,
      List<Map<String, List<String>>> unless,
      List<CharacterStyle.Swap> swaps
   ) {
      @Nullable
      String wornGeo(Map<String, String> record) {
         for (Map<String, List<String>> entry : this.unless) {
            if (CharacterStyle.matches(entry, record)) {
               return null;
            }
         }

         for (CharacterStyle.Swap swap : this.swaps) {
            if (CharacterStyle.matches(swap.when(), record)) {
               return swap.geo();
            }
         }

         return this.geo;
      }

      boolean appliesTo(Map<String, String> record, String wornGeo) {
         return CharacterStyle.matches(this.when, record)
            && (this.availableGeos == null || this.availableGeos.contains(CloverAppearanceCompose.resolveTokens(wornGeo, record)));
      }
   }

   public record Swap(Map<String, List<String>> when, String geo) {
   }

   public record TextureDef(String id, String geo, List<CharacterStyle.LayerDef> layers, int density, int mips) {
   }
}
