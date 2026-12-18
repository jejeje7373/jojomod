package com.blockclover.npc;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public record CreatureData(float scale, float width, float height, Map<String, Double> length, Map<String, Double> speed, Map<String, double[]> travel) {
   public static final String RESOURCE = "/blockclover/creatures.json";
   private static final double MOVE_FROM = 0.15;

   public static CreatureData get(String id) {
      return (CreatureData)new Gson().fromJson(CreatureData.Holder.ALL.getAsJsonObject("creatures").get(id), CreatureData.class);
   }

   private static JsonObject load() {
      try {
         JsonObject var1;
         try (InputStream in = CreatureData.class.getResourceAsStream("/blockclover/creatures.json")) {
            if (in == null) {
               throw new IllegalStateException("Missing /blockclover/creatures.json: run node tools/labs/character/creatures/export.mjs");
            }

            var1 = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
         }

         return var1;
      } catch (IOException var5) {
         throw new IllegalStateException("Cannot read /blockclover/creatures.json", var5);
      }
   }

   public int ticks(String clip) {
      return (int)Math.ceil(this.length.get(clip) * 20.0 - 1.0E-6);
   }

   public double travelled(String clip, int fromTick, int toTick) {
      double[] path = this.travel.get(clip);
      return path == null ? 0.0 : path[Math.clamp((long)toTick, 0, path.length - 1)] - path[Math.clamp((long)fromTick, 0, path.length - 1)];
   }

   public String gait(double blocksPerSecond) {
      String idle = this.length.containsKey("idle") ? "idle" : (this.length.containsKey("hover") ? "hover" : this.length.keySet().iterator().next());
      if (blocksPerSecond < 0.15) {
         return idle;
      } else {
         Double walk = this.speed.get("walk");
         Double run = this.speed.get("run");
         if (walk != null && run != null) {
            return blocksPerSecond * blocksPerSecond > walk * run ? "run" : "walk";
         } else {
            return this.length.containsKey("walk") ? "walk" : idle;
         }
      }
   }

   public double rate(String gait, double blocksPerSecond) {
      Double own = this.speed.get(gait);
      return own == null ? 1.0 : Math.max(0.2, blocksPerSecond / own);
   }

   private static final class Holder {
      static final JsonObject ALL = CreatureData.load();
   }
}
