package com.blockclover.combat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Map.Entry;
import org.joml.Vector3f;

public final class GreatswordTravel {
   public static final String RUN_ATTACK = "ue_great_sword_s2_run_attack_02";
   private static final Map<String, GreatswordTravel.Track> TRACKS = load();

   private GreatswordTravel() {
   }

   public static void preload() {
      if (!TRACKS.containsKey("ue_great_sword_s2_run_attack_02")) {
         throw new IllegalStateException("Missing Run Attack 2 root track");
      }
   }

   private static Map<String, GreatswordTravel.Track> load() {
      String path = "/assets/blockclover/animations/unreal/greatsword_travel.json";
      HashMap<String, GreatswordTravel.Track> result = new HashMap<>();

      try (InputStreamReader reader = new InputStreamReader(Objects.requireNonNull(GreatswordTravel.class.getResourceAsStream(path)), StandardCharsets.UTF_8)) {
         for (Entry<String, JsonElement> entry : JsonParser.parseReader(reader).getAsJsonObject().entrySet()) {
            JsonObject data = entry.getValue().getAsJsonObject();
            JsonArray keys = data.getAsJsonArray("xz");
            float[] x = new float[keys.size()];
            float[] z = new float[keys.size()];

            for (int i = 0; i < x.length; i++) {
               JsonArray pair = keys.get(i).getAsJsonArray();
               x[i] = pair.get(0).getAsFloat();
               z[i] = pair.get(1).getAsFloat();
            }

            result.put(entry.getKey(), new GreatswordTravel.Track(data.get("fps").getAsDouble(), x, z));
         }
      } catch (IOException var13) {
         throw new IllegalStateException("Reading " + path, var13);
      }

      return Map.copyOf(result);
   }

   public static double duration(String id) {
      GreatswordTravel.Track track = TRACKS.get(id);
      return (track.x.length - 1) / track.fps;
   }

   public static int ticks(String id) {
      return (int)Math.ceil(duration(id) * 20.0);
   }

   public static Vector3f at(String id, double seconds, Vector3f out) {
      GreatswordTravel.Track track = TRACKS.get(id);
      double key = Math.clamp(seconds * track.fps, 0.0, (double)(track.x.length - 1));
      int i = (int)key;
      int j = Math.min(i + 1, track.x.length - 1);
      float t = (float)(key - i);
      return out.set(track.x[i] + t * (track.x[j] - track.x[i]), 0.0F, track.z[i] + t * (track.z[j] - track.z[i]));
   }

   private record Track(double fps, float[] x, float[] z) {
   }
}
