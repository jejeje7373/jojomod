package com.blockclover.audio;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

public final class CombatMusicRules {
   public static final String PATH = "/assets/blockclover/music/combat_music.json";

   private CombatMusicRules() {
   }

   public static CombatMusicRules.Config load() {
      try {
         CombatMusicRules.Config var1;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(
                  CombatMusicRules.class.getResourceAsStream("/assets/blockclover/music/combat_music.json"), "/assets/blockclover/music/combat_music.json"
               ),
               StandardCharsets.UTF_8
            )) {
            var1 = (CombatMusicRules.Config)new Gson().fromJson(reader, CombatMusicRules.Config.class);
         }

         return var1;
      } catch (IOException var5) {
         throw new IllegalStateException("/assets/blockclover/music/combat_music.json", var5);
      }
   }

   public static double db(double value) {
      return Math.pow(10.0, value / 20.0);
   }

   public static double ramp(double from, double to, double elapsed, double seconds) {
      return !(seconds <= 0.0) && !(elapsed >= seconds) ? from + (to - from) * Math.max(0.0, elapsed) / seconds : to;
   }

   public record Config(CombatMusicRules.Duck duck, Map<String, CombatMusicRules.MusicSet> sets) {
   }

   public record Cue(String sound, String source, double gainDb, double bakedDb, double fadeIn, double fadeOut, double loopDelay, double tailAt) {
      public double gain() {
         return CombatMusicRules.db(this.gainDb - this.bakedDb);
      }
   }

   public record Disengage(double grace, double fadeOut) {
   }

   public record Duck(double dialogueDb, double attack, double release, double sceneFadeOut, double sceneResume) {
   }

   public record Layer(String sound, String source, double gainDb, double bakedDb, double fadeIn, double fadeOut, List<Double> gains) {
      public double gain() {
         return CombatMusicRules.db(this.gainDb - this.bakedDb);
      }

      public double at(int phase) {
         return this.gains != null && !this.gains.isEmpty() ? this.gains.get(Math.clamp((long)phase, 0, this.gains.size() - 1)) : 0.0;
      }

      public CombatMusicRules.Cue asCue() {
         return new CombatMusicRules.Cue(this.sound, this.source, this.gainDb, this.bakedDb, this.fadeIn, this.fadeOut, 0.0, 0.0);
      }
   }

   public record MusicSet(
      String title,
      @Nullable CombatMusicRules.Cue bed,
      CombatMusicRules.Cue loop,
      CombatMusicRules.Cue sting,
      CombatMusicRules.Cue victory,
      CombatMusicRules.Cue defeat,
      CombatMusicRules.Disengage disengage,
      @Nullable CombatMusicRules.Cue layer,
      @Nullable List<Double> layerGains,
      @Nullable List<CombatMusicRules.Layer> layers
   ) {
      public double layerGain(int phase) {
         return this.layer != null && this.layerGains != null && !this.layerGains.isEmpty()
            ? this.layerGains.get(Math.clamp((long)phase, 0, this.layerGains.size() - 1))
            : 0.0;
      }

      public double layerGain(int index, int phase) {
         return this.layers != null && index >= 0 && index < this.layers.size() ? this.layers.get(index).at(phase) : 0.0;
      }
   }
}
