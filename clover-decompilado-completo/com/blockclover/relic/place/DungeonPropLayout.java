package com.blockclover.relic.place;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

public final class DungeonPropLayout {
   public static final String RESOURCE = "/assets/blockclover/dungeon_props/placements.json";
   private final Map<String, DungeonPropLayout.Prop> props;
   private final List<DungeonPropLayout.Placement> placements;

   private DungeonPropLayout(Map<String, DungeonPropLayout.Prop> props, List<DungeonPropLayout.Placement> placements) {
      this.props = props;
      this.placements = placements;
   }

   public Map<String, DungeonPropLayout.Prop> props() {
      return this.props;
   }

   public List<DungeonPropLayout.Placement> placements() {
      return this.placements;
   }

   public static int tier(DungeonPropLayout.Prop prop, double distance) {
      return distance >= prop.lod1From ? 1 : 0;
   }

   @Nullable
   public double[] anchor(@Nullable String tomeId) {
      if (tomeId == null) {
         return null;
      } else {
         for (DungeonPropLayout.Placement p : this.placements) {
            if (tomeId.equals(p.tome)) {
               double[] a = this.props.get(p.prop).tomeAnchor;
               return a == null ? null : p.toWorld(a[0], a[1], a[2]);
            }
         }

         return null;
      }
   }

   static double[] rotate(double x, double y, double z, double rxDeg, double ryDeg, double rzDeg) {
      double a = Math.toRadians(rzDeg);
      double ca = Math.cos(a);
      double sa = Math.sin(a);
      double x1 = x * ca - y * sa;
      double y1 = x * sa + y * ca;
      double b = Math.toRadians(rxDeg);
      double cb = Math.cos(b);
      double sb = Math.sin(b);
      double y2 = y1 * cb - z * sb;
      double z2 = y1 * sb + z * cb;
      double c = Math.toRadians(ryDeg);
      double cc = Math.cos(c);
      double sc = Math.sin(c);
      return new double[]{x1 * cc + z2 * sc, y2, -x1 * sc + z2 * cc};
   }

   public static DungeonPropLayout parse(JsonObject json) {
      Map<String, DungeonPropLayout.Prop> props = new LinkedHashMap<>();
      json.getAsJsonObject("props").asMap().forEach((id, e) -> {
         JsonObject o = e.getAsJsonObject();
         JsonElement from = o.get("lod1From");
         double[] anchor = null;
         if (o.has("anchors") && o.getAsJsonObject("anchors").has("tome_anchor")) {
            JsonArray a = o.getAsJsonObject("anchors").getAsJsonArray("tome_anchor");
            anchor = new double[]{a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()};
         }

         props.put(id, new DungeonPropLayout.Prop(id, from != null && !from.isJsonNull() ? from.getAsDouble() : Double.POSITIVE_INFINITY, anchor));
      });
      List<DungeonPropLayout.Placement> placements = new ArrayList<>();
      json.getAsJsonObject("places")
         .asMap()
         .forEach(
            (place, e) -> {
               for (JsonElement pe : e.getAsJsonObject().getAsJsonArray("props")) {
                  JsonObject p = pe.getAsJsonObject();
                  JsonArray pos = p.getAsJsonArray("pos");
                  JsonArray rot = p.getAsJsonArray("rot");
                  String prop = p.get("prop").getAsString();
                  if (!props.containsKey(prop)) {
                     throw new IllegalArgumentException("no prop " + prop + " for " + place);
                  }

                  placements.add(
                     new DungeonPropLayout.Placement(
                        place,
                        p.get("id").getAsString(),
                        prop,
                        pos.get(0).getAsDouble(),
                        pos.get(1).getAsDouble(),
                        pos.get(2).getAsDouble(),
                        rot.get(0).getAsDouble(),
                        rot.get(1).getAsDouble(),
                        rot.get(2).getAsDouble(),
                        p.has("tome") ? p.get("tome").getAsString() : null
                     )
                  );
               }
            }
         );
      return new DungeonPropLayout(Map.copyOf(props), List.copyOf(placements));
   }

   public static DungeonPropLayout load() {
      try {
         DungeonPropLayout var1;
         try (InputStream in = DungeonPropLayout.class.getResourceAsStream("/assets/blockclover/dungeon_props/placements.json")) {
            if (in == null) {
               return new DungeonPropLayout(Map.of(), List.of());
            }

            var1 = parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
         }

         return var1;
      } catch (IOException var5) {
         throw new UncheckedIOException(var5);
      }
   }

   public record Placement(String place, String id, String prop, double x, double y, double z, double rx, double ry, double rz, @Nullable String tome) {
      public double[] toWorld(double lx, double ly, double lz) {
         double[] p = DungeonPropLayout.rotate(lx, ly, lz, this.rx, this.ry, this.rz);
         return new double[]{this.x + p[0], this.y + p[1], this.z + p[2]};
      }
   }

   public record Prop(String id, double lod1From, @Nullable double[] tomeAnchor) {
   }
}
