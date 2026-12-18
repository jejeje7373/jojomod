package com.blockclover.client.magic.vfx;

import com.blockclover.magic.CloverMoveCore;
import com.blockclover.magic.CloverMoveDef;
import com.blockclover.magic.CloverMoveMotion;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.Arrays;
import java.util.Map;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Predicate;
import java.util.regex.Pattern;

record CloverMagnaEffectLayers(CloverMoveDef move, int[] slots) {
   static final String ART = "magna_burn";
   static final Map<String, Pattern> GROUND = Map.of(
      "magna_exploding_fireball",
      Pattern.compile("scorch|wick_coals|wick_rim|ground_fire|ground_fire_seam|ground_fire_fly|tuft_\\d|smoulder|wisps|rising_embers|front_sparks"),
      "magna_exploding_buckshot",
      Pattern.compile("pock_\\d|smoulder|wisps"),
      "magna_grand_slam",
      Pattern.compile("furrow|smoulder|wisps"),
      "magna_prison_kill_buckshot",
      Pattern.compile("ring|smoulder|wisps")
   );

   static CloverMagnaEffectLayers body(CloverMoveDef atlas, int stack, long end, boolean flare) {
      String prefix = "burn" + stack + "_";

      double start = atlas.beat(switch (stack) {
         case 1 -> "release";
         case 2 -> "travel";
         default -> "impact";
      });
      return make(atlas, id -> id.startsWith(prefix) && (!flare || !id.equals(prefix + "fire")) || flare && id.equals("flare_body" + stack), (l, id) -> {
         boolean burst = id.startsWith("flare_body");
         double catchAt = burst ? atlas.beat("relit") : start;
         double die = atlas.beat(burst ? "flare" : "dissipate");
         retime(l, t -> t < die ? t - catchAt : t - die + end);
      });
   }

   static CloverMagnaEffectLayers patch(CloverMoveDef atlas, double radius, int duration) {
      double nominal = radius <= 0.925 ? 0.6 : (radius <= 1.6 ? 1.25 : 1.95);
      String prefix = nominal == 0.6 ? "scorch06" : (nominal == 1.25 ? "scorch125" : "scorch195");
      double factor = radius / nominal;
      double start = atlas.beat("scorch");
      return make(atlas, id -> id.equals(prefix) || id.startsWith(prefix + "_"), (layer, id) -> {
         retime(layer, t -> t - start >= 60.0 ? t - start - 60.0 + duration : t - start);
         String kind = layer.get("kind").getAsString();
         JsonArray offset = new JsonArray();
         offset.add(0);
         offset.add(kind.equals("sprite") ? 0.036 : 0.01);
         offset.add(0);
         layer.add("offset", offset);
         switch (kind) {
            case "sprite":
               JsonArray frame = atlas.json().getAsJsonObject("textures").getAsJsonObject(layer.get("texture").getAsString()).getAsJsonArray("frame");
               JsonArray size = new JsonArray();

               for (JsonElement width : frame) {
                  size.add(width.getAsDouble() * factor);
               }

               layer.add("size", size);
               break;
            case "model":
               layer.addProperty("scale", layer.get("scale").getAsDouble() * factor);
               break;
            case "emitter":
               JsonObject shape = layer.getAsJsonObject("shape");
               shape.addProperty("radius", shape.get("radius").getAsDouble() * factor);
         }
      });
   }

   static CloverMagnaEffectLayers out(CloverMoveDef atlas, double radius, int duration, double from) {
      CloverMagnaEffectLayers lit = patch(atlas, radius, duration);
      JsonObject json = lit.move().json().deepCopy();

      for (JsonElement e : json.getAsJsonArray("layers")) {
         cool(e.getAsJsonObject(), from);
      }

      return new CloverMagnaEffectLayers(CloverMoveDef.parse(json), lit.slots());
   }

   static CloverMoveDef out(CloverMoveDef move, double from, double[] patch, double radius, CloverMoveCore.Env env, CloverMoveMotion motion) {
      Pattern ground = GROUND.get(move.id());
      JsonObject json = move.json().deepCopy();
      JsonArray layers = json.getAsJsonArray("layers");

      for (CloverMoveDef.Layer l : move.layers()) {
         if (ground.matcher(l.id()).matches()) {
            double[] p = CloverMoveCore.positionAt(move, l, Math.max(from, l.start()), env, motion);
            if (p != null && Math.hypot(p[0] - patch[0], p[2] - patch[2]) <= radius + 0.25) {
               cool(layers.get(l.index()).getAsJsonObject(), from);
            }
         }
      }

      return CloverMoveDef.parse(json);
   }

   private static void cool(JsonObject l, double from) {
      double start = l.get("start").getAsDouble();
      double end = l.get("end").getAsDouble();
      if (l.get("kind").getAsString().equals("emitter") || start >= from) {
         l.addProperty("end", Math.min(end, from));
      } else if (end > from + 9.0) {
         DoubleUnaryOperator clock = t -> t < from ? t : from + (t - from) * 9.0 / (end - from);
         retime(l, clock);
         if (l.has("scale") && l.get("scale").isJsonArray()) {
            for (JsonElement row : l.getAsJsonArray("scale")) {
               JsonArray key = row.getAsJsonArray();
               key.set(0, new JsonPrimitive(clock.applyAsDouble(key.get(0).getAsDouble())));
            }
         }
      }
   }

   static CloverMagnaEffectLayers flare(CloverMoveDef atlas, int stacks) {
      String prefix = "flare_" + stacks;
      double from = atlas.beat("flare") + (3 - stacks) * 24;
      return make(atlas, id -> id.equals(prefix) || id.startsWith(prefix + "_"), (l, id) -> retime(l, t -> t - from));
   }

   void draw(double age, CloverMoveCore.Env env, CloverVfxSource.Sink sink) {
      CloverMoveCoreVfxSource.walk(CloverMoveCore.evaluate(this.move, age, env, CloverMoveMotion.NONE).layers(), sink, this.slots);
   }

   static CloverMagnaEffectLayers make(CloverMoveDef atlas, Predicate<String> select, CloverMagnaEffectLayers.Transform transform) {
      JsonObject subset = new JsonObject();

      for (String field : new String[]{"id", "beats", "textures", "palettes", "density"}) {
         subset.add(field, atlas.json().get(field));
      }

      JsonArray layers = new JsonArray();
      JsonArray source = atlas.json().getAsJsonArray("layers");
      int[] slots = new int[source.size()];

      for (int i = 0; i < source.size(); i++) {
         JsonObject original = source.get(i).getAsJsonObject();
         String id = original.get("id").getAsString();
         if (select.test(id)) {
            JsonObject layer = original.deepCopy();
            transform.apply(layer, id);
            slots[layers.size()] = i;
            layers.add(layer);
         }
      }

      subset.add("layers", layers);
      return new CloverMagnaEffectLayers(CloverMoveDef.parse(subset), Arrays.copyOf(slots, layers.size()));
   }

   static void retime(JsonObject l, DoubleUnaryOperator clock) {
      for (String key : new String[]{"start", "end", "clipStart"}) {
         if (l.has(key) && !l.get(key).isJsonNull()) {
            l.addProperty(key, clock.applyAsDouble(l.get(key).getAsDouble()));
         }
      }

      if (l.has("frames") && l.get("frames").isJsonArray()) {
         for (JsonElement row : l.getAsJsonArray("frames")) {
            JsonArray keyx = row.getAsJsonArray();
            keyx.set(0, new JsonPrimitive(clock.applyAsDouble(keyx.get(0).getAsDouble())));
         }
      }

      for (String lane : new String[]{"clips", "burst"}) {
         if (l.has(lane) && l.get(lane).isJsonArray()) {
            for (JsonElement row : l.getAsJsonArray(lane)) {
               JsonObject keyx = row.getAsJsonObject();
               keyx.addProperty("at", clock.applyAsDouble(keyx.get("at").getAsDouble()));
            }
         }
      }
   }

   @FunctionalInterface
   interface Transform {
      void apply(JsonObject var1, String var2);
   }
}
