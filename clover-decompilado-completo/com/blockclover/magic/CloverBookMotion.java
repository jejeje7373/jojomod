package com.blockclover.magic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

public record CloverBookMotion(
   List<CloverBookMotion.Key> keys,
   double stiffness,
   double damping,
   double maxLag,
   List<CloverBookMotion.Weight> weight,
   double floatScale,
   double firstPerson
) {
   private static final Set<String> FIELDS = Set.of("keys", "spring", "weight", "float", "firstPerson");
   private static final Set<String> EASES = Set.of("linear", "in", "out", "inout");

   @Nullable
   static CloverBookMotion parse(JsonObject cast, double lastTick) {
      JsonObject book = cast.has("book") && cast.get("book").isJsonObject() ? cast.getAsJsonObject("book") : null;
      if (book != null && book.has("motion")) {
         JsonObject m = book.getAsJsonObject("motion");
         JsonObject spring = m.has("spring") ? m.getAsJsonObject("spring") : new JsonObject();
         if (FIELDS.containsAll(m.keySet()) && Set.of("stiffness", "damping", "maxLag").containsAll(spring.keySet())) {
            List<CloverBookMotion.Key> keys = new ArrayList<>();

            for (JsonArray k : rows(m, "keys", lastTick)) {
               boolean tilted = k.size() > 2 && k.get(2).isJsonArray();
               double[] offset = CloverMoveDef.numbers(k.get(1).getAsJsonArray());
               double[] tilt = tilted ? CloverMoveDef.numbers(k.get(2).getAsJsonArray()) : new double[3];
               if (offset.length != 3 || tilt.length != 3) {
                  throw new IllegalArgumentException("bad book.motion key " + k);
               }

               keys.add(new CloverBookMotion.Key(k.get(0).getAsDouble(), offset, tilt, ease(k)));
            }

            List<CloverBookMotion.Weight> weight = new ArrayList<>();

            for (JsonArray k : rows(m, "weight", lastTick)) {
               weight.add(new CloverBookMotion.Weight(k.get(0).getAsDouble(), within(k.get(1).getAsDouble(), 0.0, 1.0), ease(k)));
            }

            return new CloverBookMotion(
               List.copyOf(keys),
               num(spring, "stiffness", 0.5, 0.05, 2.0),
               num(spring, "damping", 0.55, 0.1, 2.0),
               num(spring, "maxLag", 0.9, 0.0, 3.0),
               List.copyOf(weight),
               num(m, "float", 1.0, 0.0, 3.0),
               num(m, "firstPerson", 1.0, 0.0, 1.0)
            );
         } else {
            throw new IllegalArgumentException("book.motion has an unknown field: " + m.keySet() + " " + spring.keySet());
         }
      } else {
         return null;
      }
   }

   private static List<JsonArray> rows(JsonObject m, String name, double lastTick) {
      List<JsonArray> out = new ArrayList<>();
      if (!m.has(name)) {
         return out;
      } else {
         double last = -1.0;

         for (JsonElement e : m.getAsJsonArray(name)) {
            JsonArray k = e.getAsJsonArray();
            double tick = k.get(0).getAsDouble();
            if (tick < 0.0 || tick <= last || tick > lastTick || k.size() < 2) {
               throw new IllegalArgumentException("bad book.motion " + name + " row " + k);
            }

            last = tick;
            out.add(k);
         }

         return out;
      }
   }

   private static String ease(JsonArray k) {
      JsonElement e = k.get(k.size() - 1);
      String ease = e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : "inout";
      if (!EASES.contains(ease)) {
         throw new IllegalArgumentException("book.motion has no ease " + ease);
      } else {
         return ease;
      }
   }

   private static double num(JsonObject o, String key, double fallback, double min, double max) {
      return o.has(key) ? within(o.get(key).getAsDouble(), min, max) : fallback;
   }

   private static double within(double v, double min, double max) {
      if (v >= min && v <= max) {
         return v;
      } else {
         throw new IllegalArgumentException("book.motion value " + v + " must be " + min + ".." + max);
      }
   }

   public record Key(double tick, double[] offset, double[] tilt, String ease) {
   }

   public record Weight(double tick, double value, String ease) {
   }
}
