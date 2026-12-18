package com.blockclover.registry;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class CloverModelShapes {
   private static final JsonObject BLOCKS = readShapes();

   private CloverModelShapes() {
   }

   private static JsonObject readShapes() {
      String path = "/data/blockclover/hage_block_shapes.json";

      try {
         JsonObject var2;
         try (InputStream stream = CloverModelShapes.class.getResourceAsStream(path)) {
            if (stream == null) {
               throw new IllegalStateException("Missing block shapes " + path);
            }

            var2 = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
         }

         return var2;
      } catch (IOException var6) {
         throw new IllegalStateException("Could not read block shapes " + path, var6);
      }
   }

   static List<Map<Direction, VoxelShape>> sections(String id) {
      List<Map<Direction, VoxelShape>> sections = new ArrayList<>();

      for (JsonElement group : BLOCKS.getAsJsonArray(id)) {
         VoxelShape shape = Shapes.empty();

         for (JsonElement element : group.getAsJsonArray()) {
            JsonArray b = element.getAsJsonArray();
            VoxelShape box = Block.box(
               b.get(0).getAsDouble(), b.get(1).getAsDouble(), b.get(2).getAsDouble(), b.get(3).getAsDouble(), b.get(4).getAsDouble(), b.get(5).getAsDouble()
            );
            shape = Shapes.joinUnoptimized(shape, box, BooleanOp.OR);
         }

         sections.add(Shapes.rotateHorizontal(shape.optimize()));
      }

      return List.copyOf(sections);
   }
}
