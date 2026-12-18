package com.blockclover.combat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Map.Entry;

public final class GreatswordCues {
   private static final Map<String, GreatswordCues.Bank> BANK = new HashMap<>();
   private static final String[] FOOTSTEPS = new String[]{"grass1", "grass2", "grass3", "grass4"};
   public static final int RUN_THRUST_START = 14;
   public static final int RUN_THRUST_FRAME = 27;
   private static final GreatswordCues.Cut RUN_THRUST;
   private static final List<GreatswordCues.Cut> COMBO = new ArrayList<>();
   private static final Map<String, List<List<GreatswordCues.Cue>>> MOVEMENT = new HashMap<>();
   private static final Set<String> RUNNING_CLIPS = new HashSet<>();

   private GreatswordCues() {
   }

   public static void preload() {
   }

   private static GreatswordCues.Cue impact(String kind, String sound, int frame) {
      return new GreatswordCues.Cue(kind, sound, sound, frame, frame / 60.0, BANK.get(sound).length, 1.0F, "", frame / 60.0);
   }

   private static void bank(JsonObject bank) {
      for (Entry<String, JsonElement> entry : bank.entrySet()) {
         JsonObject s = entry.getValue().getAsJsonObject();
         BANK.put(entry.getKey(), new GreatswordCues.Bank(s.get("peak").getAsDouble(), s.get("duration").getAsDouble()));
      }
   }

   private static JsonObject sheet(String name) {
      InputStream in = GreatswordCues.class.getResourceAsStream("/assets/blockclover/animations/unreal/" + name + ".json");

      try {
         JsonObject var3;
         try (InputStreamReader reader = new InputStreamReader(Objects.requireNonNull(in, name), StandardCharsets.UTF_8)) {
            var3 = JsonParser.parseReader(reader).getAsJsonObject();
         }

         return var3;
      } catch (IOException var7) {
         throw new IllegalStateException(name, var7);
      }
   }

   public static GreatswordCues.Cut strike(int zeroBased) {
      return zeroBased == ComboOneChain.COUNT ? RUN_THRUST : COMBO.get(zeroBased);
   }

   public static int npcSoundTick(GreatswordCues.Cue cue, int firstFrame) {
      return Math.max(0, (int)Math.round(cue.onset() * 20.0 - firstFrame / 3.0));
   }

   public static int firstFrame(int strike) {
      return strike == ComboOneChain.COUNT ? 0 : ComboOneChain.startFrame(strike);
   }

   public static List<GreatswordCues.Cue> movement(String clip, long lap) {
      List<List<GreatswordCues.Cue>> cues = MOVEMENT.get(clip);
      return cues == null ? List.of() : cues.get(Math.floorMod(lap, cues.size()));
   }

   public static boolean running(String clip) {
      return RUNNING_CLIPS.contains(clip);
   }

   public static double peak(String recording) {
      return Objects.requireNonNull(BANK.get(recording), recording).peak;
   }

   public static GreatswordCues.Cue resolveStep(GreatswordCues.Cue base, FootstepSurfaceRules.Surface surface, boolean running) {
      return resolveStep(base, surface, running, FootstepSurfaceRules.stepIndex(base.recording()), 1.0F, 1.0F);
   }

   public static GreatswordCues.Cue resolveStep(
      GreatswordCues.Cue base, FootstepSurfaceRules.Surface surface, boolean running, int slot, float pitch, float gain
   ) {
      String key = FootstepSurfaceRules.recordingKey(surface, running, slot);
      GreatswordCues.Bank data = Objects.requireNonNull(BANK.get(key), key);
      return new GreatswordCues.Cue(
         base.kind(), key, key, base.frame(), base.contactSeconds() - data.peak / pitch, data.length, base.volume() * gain, base.foot(), base.contactSeconds()
      );
   }

   static {
      JsonObject combo = sheet("combo_one_sfx");
      bank(combo.getAsJsonObject("sounds"));
      bank(sheet("movement_sounds").getAsJsonObject("sounds"));
      bank(sheet("footstep_surfaces").getAsJsonObject("sounds"));

      for (JsonElement row : combo.getAsJsonArray("strikes")) {
         JsonObject s = row.getAsJsonObject();
         int number = s.get("number").getAsInt();
         ArrayList<GreatswordCues.Cue> air = new ArrayList<>();

         for (JsonElement entry : s.getAsJsonArray("whooshes")) {
            JsonObject c = entry.getAsJsonObject();
            String sound = c.get("sound").getAsString();
            GreatswordCues.Bank data = BANK.get(sound);
            int frame = c.get("frame").getAsInt();
            double offset = c.has("offset") ? c.get("offset").getAsDouble() : 0.0;
            air.add(
               new GreatswordCues.Cue(
                  "whoosh",
                  sound,
                  "whoosh_" + number + "_" + (air.size() + 1),
                  frame,
                  frame / 60.0 - (data.peak - offset),
                  c.has("duration") ? c.get("duration").getAsDouble() : data.length,
                  1.0F,
                  "",
                  frame / 60.0
               )
            );
         }

         JsonObject ground = s.getAsJsonObject("ground");
         COMBO.add(
            new GreatswordCues.Cut(
               List.copyOf(air),
               impact("hit", s.get("hit").getAsString(), s.get("contactFrame").getAsInt()),
               ground == null ? null : impact("ground", ground.get("sound").getAsString(), ground.get("frame").getAsInt())
            )
         );
      }

      RUN_THRUST = new GreatswordCues.Cut(List.of(), impact("hit", COMBO.getFirst().hit().sound(), 27), null);
      JsonObject clips = sheet("movement_sfx").getAsJsonObject("clips");

      for (Entry<String, JsonElement> entry : clips.entrySet()) {
         JsonObject c = entry.getValue().getAsJsonObject();
         JsonArray events = c.getAsJsonArray("events");
         String gait = c.has("gait") ? c.get("gait").getAsString() : "";
         if (gait.equals("run")) {
            RUNNING_CLIPS.add(entry.getKey());
         }

         float footVolume = gait.equals("walk") ? 0.8F : 1.0F;
         int steps = (int)events.asList().stream().filter(ex -> ex.getAsJsonObject().has("foot")).count();
         ArrayList<List<GreatswordCues.Cue>> laps = new ArrayList<>();

         for (int lap = 0; lap < FOOTSTEPS.length; lap++) {
            int step = lap * steps;
            ArrayList<GreatswordCues.Cue> cues = new ArrayList<>();

            for (JsonElement e : events) {
               JsonObject event = e.getAsJsonObject();
               boolean foot = event.has("foot");
               String kind = foot ? "step" : event.get("kind").getAsString();
               String sound = foot ? FOOTSTEPS[step++ % FOOTSTEPS.length] : (kind.equals("draw") ? "drawMetal" : "sheatheMetal");
               String recording = foot ? sound : (kind.equals("draw") ? "draw_metal" : "sheathe_metal");
               int frame = event.get("frame").getAsInt();
               GreatswordCues.Bank data = BANK.get(sound);
               double contact = frame / c.get("fps").getAsDouble();
               cues.add(
                  new GreatswordCues.Cue(
                     kind,
                     sound,
                     recording,
                     frame,
                     contact - data.peak,
                     data.length,
                     foot ? footVolume : 1.0F,
                     foot ? event.get("foot").getAsString() : "",
                     contact
                  )
               );
            }

            laps.add(List.copyOf(cues));
         }

         MOVEMENT.put(entry.getKey(), List.copyOf(laps));
      }

      ArrayList<List<GreatswordCues.Cue>> plants = new ArrayList<>();

      for (int lap = 0; lap < FOOTSTEPS.length; lap++) {
         ArrayList<GreatswordCues.Cue> pair = new ArrayList<>();

         for (int foot = 0; foot < 2; foot++) {
            String sound = FOOTSTEPS[(lap * 2 + foot) % FOOTSTEPS.length];
            double seconds = foot * 5 / 20.0;
            GreatswordCues.Bank data = BANK.get(sound);
            pair.add(
               new GreatswordCues.Cue(
                  "step", sound, sound, (int)(seconds * 60.0), seconds - data.peak, data.length, 0.8F, foot == 0 ? "right" : "left", seconds
               )
            );
         }

         plants.add(List.copyOf(pair));
      }

      MOVEMENT.put("mv_yuno_wind_blades_shower_007/terrain_plants", List.copyOf(plants));
   }

   private record Bank(double peak, double length) {
   }

   public record Cue(String kind, String sound, String recording, int frame, double onset, double length, float volume, String foot, double contactSeconds) {
   }

   public record Cut(List<GreatswordCues.Cue> airs, GreatswordCues.Cue hit, GreatswordCues.Cue ground) {
   }
}
