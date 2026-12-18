package com.blockclover.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;

public record HageLandmarks(BlockPos spawn, List<BlockPos> bunks, BlockPos dormMin, BlockPos dormMax) {
   public static final HageLandmarks CURRENT = read();

   void validateDorm() {
      if (this.bunks.isEmpty()
         || this.bunks
            .stream()
            .anyMatch(
               p -> p.getX() < this.dormMin.getX()
                  || p.getX() > this.dormMax.getX()
                  || p.getY() < this.dormMin.getY()
                  || p.getY() > this.dormMax.getY()
                  || p.getZ() < this.dormMin.getZ()
                  || p.getZ() > this.dormMax.getZ()
            )) {
         throw new IllegalArgumentException("Orphanage beds must sit inside the authored dormitory");
      }
   }

   private static HageLandmarks read() {
      String path = "/data/blockclover/hage/world/landmark_anchors.json";

      try {
         HageLandmarks var3;
         try (InputStreamReader reader = new InputStreamReader(
               Objects.requireNonNull(HageLandmarks.class.getResourceAsStream(path), path), StandardCharsets.UTF_8
            )) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            var3 = new HageLandmarks(
               pos(json.get("spawn")),
               json.getAsJsonArray("bunks").asList().stream().map(HageLandmarks::pos).toList(),
               pos(json.get("dormMin")),
               pos(json.get("dormMax"))
            );
         }

         return var3;
      } catch (IOException var6) {
         throw new UncheckedIOException(var6);
      }
   }

   private static BlockPos pos(JsonElement json) {
      JsonArray row = json.getAsJsonArray();
      return new BlockPos(row.get(0).getAsInt(), row.get(1).getAsInt(), row.get(2).getAsInt());
   }
}
