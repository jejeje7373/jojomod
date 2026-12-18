package com.blockclover.magic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jspecify.annotations.Nullable;

public final class CloverBookPlacement {
   private static final double DEG = Math.PI / 180.0;
   private final double[] at;
   private final double[] rot;
   private final double[] fpAt;
   private final double[] fpRot;
   private final double[] drawnSwordAt;
   private final double scale;
   private final double open;
   private final boolean hasFirstPerson;
   private final double[][] offsets;
   private final double[][] fpOffsets;
   private final double summon;
   private final double openBeat;
   private final double dissipate;
   private final double end;

   private CloverBookPlacement(JsonObject place, JsonObject book, CloverCastTable.CastRow row) {
      this.at = vec(place, "at");
      this.drawnSwordAt = place.has("drawnSwordAt") ? vec(place, "drawnSwordAt") : this.at;
      this.rot = vec(place, "rot");
      this.hasFirstPerson = place.has("firstPerson");
      JsonObject fp = this.hasFirstPerson ? place.getAsJsonObject("firstPerson") : place;
      this.fpAt = fp.has("at") ? vec(fp, "at") : this.at;
      this.fpRot = fp.has("rot") ? vec(fp, "rot") : this.rot;
      this.scale = place.has("scale") ? place.get("scale").getAsDouble() : 1.0;
      this.open = place.has("open") ? place.get("open").getAsDouble() : 180.0;
      this.offsets = keys(book, "offsetKeys");
      this.fpOffsets = keys(book, "firstPersonOffsetKeys");
      this.summon = row.beat("summon");
      this.openBeat = row.beat("open");
      this.dissipate = row.beat("dissipate");
      this.end = row.beat("end");
   }

   @Nullable
   static CloverBookPlacement of(CloverCastTable table, CloverCastTable.CastRow row, @Nullable JsonObject book) {
      JsonObject place = row.placement() == null ? null : table.placements().get(row.placement());
      return place != null && place.has("anchor") && "feet".equals(place.get("anchor").getAsString()) && place.has("at") && place.has("rot")
         ? new CloverBookPlacement(place, book == null ? new JsonObject() : book, row)
         : null;
   }

   @Nullable
   public static CloverBookPlacement of(CloverMoveDef def) {
      CloverCastTable.CastRow row = CloverCastTable.get().cast(def.castId());
      if (row != null && def.json().has("cast")) {
         JsonObject cast = def.json().getAsJsonObject("cast");
         return of(CloverCastTable.get(), CloverCastRigCore.merged(row, cast), cast.has("book") ? cast.getAsJsonObject("book") : null);
      } else {
         return null;
      }
   }

   public double scale() {
      return this.scale;
   }

   public double open() {
      return this.open;
   }

   public boolean hasFirstPerson() {
      return this.hasFirstPerson;
   }

   public double weight(double tick) {
      return CloverCastRigCore.ramp(tick, this.summon, this.openBeat) * (1.0 - CloverCastRigCore.ramp(tick, this.dissipate, this.end));
   }

   public double[] rot(boolean firstPerson) {
      return firstPerson ? this.fpRot : this.rot;
   }

   public double[] at(double tick, boolean firstPerson) {
      return this.at(tick, firstPerson, false);
   }

   public double[] at(double tick, boolean firstPerson, boolean drawnSword) {
      double[] base = firstPerson ? this.fpAt : (drawnSword ? this.drawnSwordAt : this.at);
      double[][] keys = firstPerson ? this.fpOffsets : this.offsets;
      if (keys.length != 0 && !(tick < keys[0][0]) && !(tick > keys[keys.length - 1][0])) {
         int low = 0;
         int high = keys.length - 1;

         while (low < high) {
            int mid = (low + high) / 2;
            if (keys[mid][0] < tick) {
               low = mid + 1;
            } else {
               high = mid;
            }
         }

         double[] to = keys[low];
         double[] from = keys[Math.max(0, low - 1)];
         double w = to[0] == from[0] ? 0.0 : (tick - from[0]) / (to[0] - from[0]);
         double[] out = new double[3];

         for (int i = 0; i < 3; i++) {
            out[i] = base[i] + from[i + 1] + (to[i + 1] - from[i + 1]) * w;
         }

         return out;
      } else {
         return base;
      }
   }

   double[] matrix(double tick, boolean firstPerson, double yaw, double feetY) {
      double[] r = this.rot(firstPerson);
      return CloverCastRigCore.mul(
         CloverCastRigCore.trs(new double[]{0.0, feetY, 0.0}, new double[]{0.0, yaw, 0.0}, new double[]{1.0, 1.0, 1.0}),
         CloverCastRigCore.trs(
            this.at(tick, firstPerson),
            new double[]{r[0] * (Math.PI / 180.0), r[1] * (Math.PI / 180.0), r[2] * (Math.PI / 180.0)},
            new double[]{this.scale, this.scale, this.scale}
         )
      );
   }

   private static double[] vec(JsonObject o, String key) {
      return CloverMoveDef.numbers(o.getAsJsonArray(key));
   }

   private static double[][] keys(JsonObject book, String key) {
      if (!book.has(key)) {
         return new double[0][];
      } else {
         JsonArray rows = book.getAsJsonArray(key);
         double[][] out = new double[rows.size()][];
         int i = 0;

         for (JsonElement e : rows) {
            JsonArray row = e.getAsJsonArray();
            double[] v = CloverMoveDef.numbers(row.get(1).getAsJsonArray());
            out[i++] = new double[]{row.get(0).getAsDouble(), v[0], v[1], v[2]};
         }

         return out;
      }
   }
}
