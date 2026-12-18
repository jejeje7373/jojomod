package com.blockclover.client.encounter;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

record ManaSealStyle(ManaSealStyle.Gate gate, ManaSealStyle.Edge edge, ManaSealStyle.MistModel mistModel) {
   static ManaSealStyle.Edge loadEdge() {
      JsonObject arena = JsonParser.parseString(read("encounter/presentation.json")).getAsJsonObject().getAsJsonObject("arena");
      return (ManaSealStyle.Edge)new Gson().fromJson(arena.get("edge"), ManaSealStyle.Edge.class);
   }

   static ManaSealStyle load() {
      Gson gson = new Gson();
      JsonObject root = JsonParser.parseString(read("encounter/presentation.json")).getAsJsonObject();
      ManaSealStyle.Gate gate = (ManaSealStyle.Gate)gson.fromJson(root.get("gate"), ManaSealStyle.Gate.class);
      return new ManaSealStyle(
         gate,
         (ManaSealStyle.Edge)gson.fromJson(root.getAsJsonObject("arena").get("edge"), ManaSealStyle.Edge.class),
         (ManaSealStyle.MistModel)gson.fromJson(read(gate.mist().model()), ManaSealStyle.MistModel.class)
      );
   }

   private static String read(String asset) {
      String path = "/assets/blockclover/" + asset;

      try {
         String var9;
         try (InputStreamReader in = new InputStreamReader(Objects.requireNonNull(ManaSealStyle.class.getResourceAsStream(path), path), StandardCharsets.UTF_8)) {
            StringBuilder text = new StringBuilder();
            char[] part = new char[8192];

            while ((n = in.read(part)) > 0) {
               text.append(part, 0, n);
            }

            var9 = text.toString();
         }

         return var9;
      } catch (IOException var8) {
         throw new IllegalStateException(path, var8);
      }
   }

   static float[] rgb(String hex) {
      int value = Integer.parseInt(hex.substring(1), 16);
      return new float[]{(value >> 16) / 255.0F, (value >> 8 & 0xFF) / 255.0F, (value & 0xFF) / 255.0F};
   }

   record Camera(
      float sheetHidden,
      float sheetFull,
      float grazingHidden,
      float grazingFull,
      float frameHidden,
      float frameFull,
      float moteHidden,
      float moteFull,
      float moteScreen,
      float mistEnd
   ) {
   }

   record Crossing(float near, ManaSealStyle.Fade vignette, ManaSealStyle.Ripple ripple, float cameraFade) {
   }

   record Edge(String color, float alpha, float width, float halfLength, float near) {
   }

   record Fade(String color, float alpha, float outSeconds) {
   }

   record Frame(String texture, float[] size, float rowPx) {
   }

   record Gate(
      float height,
      String[] palette,
      float[] light,
      ManaSealStyle.Pulse pulse,
      ManaSealStyle.Frame frame,
      ManaSealStyle.Seal seal,
      ManaSealStyle.Veil veil,
      ManaSealStyle.Mist mist,
      ManaSealStyle.Glow glow,
      ManaSealStyle.Motes motes,
      ManaSealStyle.Crossing crossing,
      ManaSealStyle.Camera camera,
      float[][] segments
   ) {
   }

   record Glow(String color, float power, int sides, ManaSealStyle.Orb crest, ManaSealStyle.Tube arch, ManaSealStyle.Ground ground) {
   }

   record Ground(float alpha, float halfWidthPast, float halfDepth) {
   }

   record Mist(
      String model,
      float alpha,
      float topAlpha,
      float[] fade,
      float frameTicks,
      float driftBlocksPerSecond,
      float span,
      float margin,
      ManaSealStyle.Wisps wisps
   ) {
   }

   record MistModel(String texture, int[] frame, int frames, float[][][] variants, float[][] lumps) {
   }

   record Motes(int count, float riseBlocksPerSecond, float inwardBlocksPerSecond, int tone, float[] faceShade) {
   }

   record Orb(float[] center, float radius, float alpha) {
   }

   record Pulse(float periodBlocks, float blocksPerSecond, float duty, int stepTicks, float strandOffset) {
   }

   record Ripple(float from, float to, float seconds, float bandPx, int tone, float alpha) {
   }

   record Seal(String texture, float[] rect, float[] size) {
   }

   record Sheet(float z, float blocksPerSecond, float offsetPx) {
   }

   record Tube(float radius, float alpha) {
   }

   record Veil(float[][] outline, String texture, float tile, ManaSealStyle.Sheet[] sheets, float[][] alpha, ManaSealStyle.Wing wing) {
   }

   record Wing(String texture, float[] size, float[] heights) {
   }

   record Wisps(int count, float seconds, float from, float rise, float drift, float scale, float alpha) {
   }
}
