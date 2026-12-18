package com.blockclover.client.encounter;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

record FightPresentation(FightPresentation.GhostStyle ghost, FightPresentation.Gate gate) {
   static FightPresentation load() {
      String path = "/assets/blockclover/encounter/presentation.json";
      String baseline = "/assets/blockclover/encounter/qa_previous_gate.json";

      try {
         FightPresentation var14;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(FightPresentation.class.getResourceAsStream(path), path), StandardCharsets.UTF_8
            )) {
            Gson gson = new Gson();
            JsonElement ghost = JsonParser.parseReader(reader).getAsJsonObject().get("ghost");
            FightPresentation.Gate previousGate = null;
            if (Boolean.getBoolean("blockclover.clientAudit")) {
               try (InputStreamReader previous = new InputStreamReader(
                     Objects.requireNonNull(FightPresentation.class.getResourceAsStream(baseline), baseline), StandardCharsets.UTF_8
                  )) {
                  previousGate = (FightPresentation.Gate)gson.fromJson(previous, FightPresentation.Gate.class);
               }
            }

            var14 = new FightPresentation((FightPresentation.GhostStyle)gson.fromJson(ghost, FightPresentation.GhostStyle.class), previousGate);
         }

         return var14;
      } catch (IOException var13) {
         throw new IllegalStateException(path, var13);
      }
   }

   static Vector3f rgb(String hex) {
      int value = Integer.parseInt(hex.substring(1), 16);
      return new Vector3f(value >> 16, value >> 8 & 0xFF, value & 0xFF).div(255.0F);
   }

   record Bands(float perBlock, float speed, float gain) {
   }

   record Edge(float alpha, float falloff) {
   }

   record Fill(float low, float levels, float gamma, float unshadedSkyFloor) {
   }

   record Gate(
      float width,
      float height,
      String[] palette,
      float[] light,
      FightPresentation.Pulse pulse,
      FightPresentation.Veil veil,
      FightPresentation.Glow groundGlow,
      FightPresentation.Motes motes,
      float[][] segments
   ) {
   }

   record GhostStyle(
      String tint,
      float alpha,
      float density,
      float shade,
      FightPresentation.Fill fill,
      FightPresentation.NearFade nearFade,
      FightPresentation.Rim rim,
      FightPresentation.OuterGlow glow,
      float feetFade,
      float lightFloor
   ) {
      GhostStyle(
         String tint,
         float alpha,
         float density,
         float shade,
         FightPresentation.Fill fill,
         FightPresentation.NearFade nearFade,
         FightPresentation.Rim rim,
         FightPresentation.OuterGlow glow,
         float feetFade,
         float lightFloor
      ) {
         if (fill == null || fill.levels() < 1.0F || fill.gamma() <= 0.0F) {
            fill = new FightPresentation.Fill(1.0F, 1.0F, 1.0F, 0.0F);
         }

         this.tint = tint;
         this.alpha = alpha;
         this.density = density;
         this.shade = shade;
         this.fill = fill;
         this.nearFade = nearFade;
         this.rim = rim;
         this.glow = glow;
         this.feetFade = feetFade;
         this.lightFloor = lightFloor;
      }

      FightPresentation.GhostStyle flatFill() {
         return new FightPresentation.GhostStyle(
            this.tint,
            0.2F,
            this.density,
            this.shade,
            new FightPresentation.Fill(1.0F, 1.0F, 1.0F, 0.0F),
            this.nearFade,
            this.rim,
            this.glow,
            this.feetFade,
            this.lightFloor
         );
      }

      double distance(Vec3 camera, Vec3 feet, float scale) {
         double y = Math.clamp(camera.y, feet.y, feet.y + this.nearFade.height * scale);
         double dx = camera.x - feet.x;
         double dy = camera.y - y;
         double dz = camera.z - feet.z;
         return Math.sqrt(dx * dx + dy * dy + dz * dz);
      }

      float interior(double distance) {
         return smooth(this.nearFade.hidden, this.nearFade.full, distance);
      }

      float edge(double distance) {
         return smooth(this.rim.hidden, this.rim.full, distance);
      }

      private static float smooth(double hidden, double full, double distance) {
         double k = Math.clamp((distance - hidden) / (full - hidden), 0.0, 1.0);
         return (float)(k * k * (3.0 - 2.0 * k));
      }
   }

   record Glow(String color, float alpha, float halfWidth, float halfDepth) {
   }

   record Motes(int count, float sizePx, float riseBlocksPerSecond, int tone) {
   }

   record NearFade(double height, double hidden, double full) {
   }

   record OuterGlow(String color, float alpha, float widthModelPx) {
   }

   record Pulse(float periodBlocks, float blocksPerSecond, float duty, int stepTicks, float strandOffset) {
   }

   record Rim(String color, float alpha, float widthModelPx, float hidden, float full, float unshadedSkyFloor) {
   }

   record Veil(float[][] outline, String color, float alpha, FightPresentation.Edge edgeGlow, FightPresentation.Bands bands) {
   }
}
