package com.blockclover.magic;

import com.blockclover.combat.FighterTakes;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

public record CloverComboDef(String id, List<CloverComboDef.Step> steps) {
   private static final Map<String, Optional<CloverComboDef>> LOADED = new ConcurrentHashMap<>();

   @Nullable
   public static CloverComboDef get(String id) {
      return LOADED.computeIfAbsent(id, CloverComboDef::load).orElse(null);
   }

   private static Optional<CloverComboDef> load(String id) {
      CloverComboDef fighter = FighterTakes.combo(id);
      if (fighter != null) {
         return Optional.of(fighter);
      } else {
         String base = "/assets/blockclover/combos/" + id;
         if (id.matches("[a-z0-9_]+") && CloverComboDef.class.getResource(base + ".json") != null) {
            try {
               JsonObject json = CloverClipCore.CLASSPATH.read(base + ".json");
               Map<String, CloverClipCore.Clip> clips = CloverClipCore.parseAnimations(CloverClipCore.CLASSPATH.read(base + ".animation.json"));
               List<CloverComboDef.Step> steps = new ArrayList<>();

               for (JsonElement e : json.getAsJsonArray("steps")) {
                  JsonObject s = e.getAsJsonObject();
                  JsonArray hit = s.getAsJsonArray("hit");
                  int[] hits = new int[hit.size()];

                  for (int i = 0; i < hits.length; i++) {
                     hits[i] = hit.get(i).getAsInt();
                  }

                  steps.add(
                     new CloverComboDef.Step(
                        s.get("length").getAsInt(),
                        hits,
                        s.get("chain").getAsInt(),
                        s.get("blend").getAsDouble(),
                        s.get("rootTravel").getAsDouble(),
                        s.get("fpArm").isJsonObject() ? s.getAsJsonObject("fpArm") : null,
                        s.get("fx").isJsonNull() ? null : s.get("fx").getAsString(),
                        clips.get(s.get("animation").getAsString()),
                        null
                     )
                  );
               }

               return Optional.of(new CloverComboDef(id, List.copyOf(steps)));
            } catch (IOException var12) {
               throw new UncheckedIOException(var12);
            }
         } else {
            return Optional.empty();
         }
      }
   }

   @Nullable
   public CloverComboDef.Step step(int i) {
      return i >= 0 && i < this.steps.size() ? this.steps.get(i) : null;
   }

   public Map<String, CloverClipCore.BonePose> pose(int i, double local, @Nullable CloverComboDef.Step before, double beforeLocal, double blend) {
      Map<String, CloverClipCore.BonePose> pose = this.steps.get(i).pose(local);
      return before != null && local < blend ? CloverClipCore.blend(before.pose(beforeLocal), pose, 2.0 * local / blend) : pose;
   }

   public record Native(String clip, int sourceStart, boolean sword, int strike, double[] path) {
   }

   public record Step(
      int length,
      int[] hits,
      int chain,
      double blend,
      double rootTravel,
      @Nullable JsonObject fpArm,
      @Nullable String fx,
      @Nullable CloverClipCore.Clip clip,
      @Nullable CloverComboDef.Native take
   ) {
      public double travel(double local) {
         if (this.take != null) {
            double at = Math.clamp(local, 0.0, (double)(this.take.path().length - 1));
            int i = (int)at;
            int j = Math.min(i + 1, this.take.path().length - 1);
            return this.take.path()[i] + (at - i) * (this.take.path()[j] - this.take.path()[i]);
         } else {
            double u = Math.max(0.0, Math.min(1.0, local / this.hits[this.hits.length - 1]));
            return this.rootTravel * (1.0 - StrictMath.cos(Math.PI * u)) / 2.0;
         }
      }

      public Map<String, CloverClipCore.BonePose> pose(double local) {
         return this.clip == null ? Map.of() : this.clip.sample(Math.min(Math.max(0.0, local), (double)this.length) / 20.0);
      }

      public boolean hasOffArm() {
         return CloverFpArmPlayer.hasKeys(this.fpArm, true);
      }
   }
}
