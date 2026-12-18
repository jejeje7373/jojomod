package com.blockclover.client.camera;

import com.blockclover.BlockClover;
import com.blockclover.client.combat.ClientMeleeLocomotion;
import com.blockclover.client.combat.ClientSwordLocomotion;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;

public final class MeleeAnimationCamera {
   private static Map<String, ComboOneCamera.Track> tracks = Map.of();
   @Nullable
   private static AbstractClientPlayer owner;
   private static String observedClip = "";
   private static String activeClip = "";
   private static double observedAt;
   private static double sourceSeconds;
   private static double handoffAt;
   private static double distance;
   private static double fromDistance;
   private static boolean restart;
   private static ComboOneCamera.Sample from = ComboOneCamera.NEUTRAL;
   private static ComboOneCamera.Sample applied = ComboOneCamera.NEUTRAL;

   private MeleeAnimationCamera() {
   }

   static void reload(ResourceManager resources) throws IOException {
      HashMap<String, ComboOneCamera.Track> loaded = new HashMap<>();

      try (BufferedReader reader = resources.openAsReader(BlockClover.id("animations/unreal/melee_camera.json"))) {
         JsonObject data = JsonParser.parseReader(reader).getAsJsonObject();

         for (Entry<String, JsonElement> entry : data.getAsJsonObject("tracks").entrySet()) {
            JsonObject track = entry.getValue().getAsJsonObject();
            double[] home = vector(track.getAsJsonArray("home"), 0);
            JsonArray keys = track.getAsJsonArray("keys");
            if (keys.size() < 2 || home[0] <= 0.0) {
               throw new IllegalArgumentException("Invalid lab camera " + entry.getKey());
            }

            double[] times = new double[keys.size()];
            double[][] values = new double[keys.size()][];

            for (int i = 0; i < keys.size(); i++) {
               JsonArray key = keys.get(i).getAsJsonArray();
               times[i] = key.get(0).getAsDouble();
               if (!Double.isFinite(times[i]) || (i == 0 ? times[i] != 0.0 : times[i] <= times[i - 1])) {
                  throw new IllegalArgumentException("Invalid lab camera timing in " + entry.getKey());
               }

               values[i] = vector(key, 1);
            }

            loaded.put(entry.getKey(), ComboOneCamera.smooth(times, values, home));
         }
      }

      tracks = Map.copyOf(loaded);
      reset();
   }

   private static double[] vector(JsonArray row, int first) {
      if (row.size() != first + 4) {
         throw new IllegalArgumentException("Expected four lab camera channels");
      } else {
         double[] values = new double[4];

         for (int i = 0; i < values.length; i++) {
            values[i] = row.get(first + i).getAsDouble();
            if (!Double.isFinite(values[i])) {
               throw new IllegalArgumentException("Non-finite lab camera channel");
            }
         }

         return values;
      }
   }

   public static void observe(AbstractClientPlayer player, float partial, @Nullable ClientSwordLocomotion.Frame frame) {
      Minecraft mc = Minecraft.getInstance();
      if (mc.player == player && !mc.options.getCameraType().isFirstPerson()) {
         if (owner != player) {
            reset();
         }

         owner = player;
         String clip = frame == null ? "" : frame.clipId();
         double seconds = frame == null ? 0.0 : frame.seconds();
         restart = restart | (observedClip.equals(clip) && seconds + 0.005 < sourceSeconds && !loop(clip));
         observedAt = (double)player.level().getGameTime() + partial;
         observedClip = clip;
         sourceSeconds = seconds;
      }
   }

   private static boolean loop(String clip) {
      return clip.contains("_loop") || clip.endsWith("_idle") || clip.endsWith("_idle_combat");
   }

   static ComboOneCamera.Sample sample(String clip, double seconds, double strength) {
      ComboOneCamera.Track track = tracks.get(clip);
      if (track != null && !(seconds < 0.0) && !(seconds > track.duration()) && !(strength <= 0.0)) {
         double weight = ComboOneCamera.fade(seconds) * ComboOneCamera.fade(track.duration() - seconds);
         return ComboOneCamera.sampleTrack(track, seconds, weight * Math.min(1.0, strength));
      } else {
         return ComboOneCamera.NEUTRAL;
      }
   }

   static ComboOneCamera.Sample active(AbstractClientPlayer player, float partial, double strength) {
      double at = (double)player.level().getGameTime() + partial;
      if (owner == player && !(at < observedAt - 0.001) && !(at - observedAt > 5.0) && ClientMeleeLocomotion.eligible(player)) {
         ComboOneCamera.Track track = tracks.get(observedClip);
         String next = track == null ? "" : observedClip;
         if (restart || !activeClip.equals(next)) {
            from = applied;
            fromDistance = distance;
            handoffAt = observedAt;
            activeClip = next;
            restart = false;
         }

         double t = ComboOneCamera.fade((at - handoffAt) / 20.0);
         ComboOneCamera.Sample target = ComboOneCamera.NEUTRAL;
         double home = fromDistance;
         if (track != null) {
            double seconds = sourceSeconds + Math.max(0.0, at - observedAt) / 20.0;
            seconds = loop(next) ? seconds % track.duration() : Math.min(seconds, track.duration());
            target = sample(next, seconds, 1.0);
            home = track.home()[0];
         }

         applied = t >= 1.0 ? target : mix(from, target, t);
         distance = fromDistance > 0.0 ? fromDistance + t * (home - fromDistance) : home;
         return applied != ComboOneCamera.NEUTRAL && !(strength >= 1.0) ? mix(ComboOneCamera.NEUTRAL, applied, strength) : applied;
      } else {
         reset();
         return ComboOneCamera.NEUTRAL;
      }
   }

   private static ComboOneCamera.Sample mix(ComboOneCamera.Sample a, ComboOneCamera.Sample b, double t) {
      return new ComboOneCamera.Sample(
         b.seconds(),
         a.zoomRatio() + t * (b.zoomRatio() - a.zoomRatio()),
         a.right() + t * (b.right() - a.right()),
         a.up() + t * (b.up() - a.up()),
         a.back() + t * (b.back() - a.back())
      );
   }

   static void leave() {
      activeClip = "";
      from = applied = ComboOneCamera.NEUTRAL;
      fromDistance = 0.0;
      distance = 0.0;
      restart = false;
   }

   static void reset() {
      leave();
      owner = null;
      observedClip = "";
   }

   static double homeDistance() {
      return distance;
   }

   static String lastClip() {
      return activeClip;
   }
}
