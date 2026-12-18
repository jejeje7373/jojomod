package com.blockclover.worldgen;

import com.blockclover.BlockClover;
import com.blockclover.registry.CloverAttachments;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

public final class HageCopperFloorUpgrade {
   private static Map<Long, List<HageCopperFloorUpgrade.Cell>> byChunk = Map.of();
   private static BlockState support;

   private HageCopperFloorUpgrade() {
   }

   private static synchronized void load() {
      if (byChunk.isEmpty()) {
         String path = "/data/blockclover/hage/upgrades/copperroot_floor_v1.json";

         try {
            try (InputStreamReader input = new InputStreamReader(
                  Objects.requireNonNull(HageCopperFloorUpgrade.class.getResourceAsStream(path), path), StandardCharsets.UTF_8
               )) {
               JsonObject patch = JsonParser.parseReader(input).getAsJsonObject();
               List<Block> palette = new ArrayList<>();

               for (JsonElement id : patch.getAsJsonArray("palette")) {
                  palette.add((Block)BuiltInRegistries.BLOCK.getOptional(Identifier.parse(id.getAsString())).orElseThrow());
               }

               Map<Long, List<HageCopperFloorUpgrade.Cell>> cells = new HashMap<>();

               for (JsonElement entry : patch.getAsJsonArray("cells")) {
                  JsonArray row = entry.getAsJsonArray();
                  BlockPos pos = new BlockPos(row.get(0).getAsInt(), row.get(1).getAsInt(), row.get(2).getAsInt());
                  HageCopperFloorUpgrade.Cell cell = new HageCopperFloorUpgrade.Cell(
                     pos,
                     palette.get(row.get(3).getAsInt()).defaultBlockState(),
                     palette.get(row.get(4).getAsInt()).defaultBlockState(),
                     palette.get(row.get(5).getAsInt())
                  );
                  cells.computeIfAbsent(ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4), key -> new ArrayList<>()).add(cell);
               }

               support = ((Block)BuiltInRegistries.BLOCK.getOptional(BlockClover.id("pass_limestone")).orElseThrow()).defaultBlockState();
               byChunk = Map.copyOf(cells);
            }
         } catch (IOException var12) {
            throw new UncheckedIOException(var12);
         }
      }
   }

   public static int apply(LevelChunk chunk) {
      load();
      if (chunk.getLevel() instanceof ServerLevel level
         && level.dimension() == HageWorld.LEVEL
         && level.getChunkSource().getGenerator() instanceof HageChunkGenerator) {
         List<HageCopperFloorUpgrade.Cell> cells = byChunk.get(chunk.getPos().pack());
         if (cells != null
            && Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.HAGE_EAST_BAKED))
            && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.COPPERROOT_FLOOR_V1))) {
            int changed = 0;

            for (HageCopperFloorUpgrade.Cell cell : cells) {
               BlockPos pos = cell.pos();
               if (chunk.getBlockState(pos) == cell.before()
                  && chunk.getBlockState(pos.below()) == support
                  && chunk.getBlockState(pos.above()).is(cell.above())) {
                  chunk.getSection(chunk.getSectionIndex(pos.getY())).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, cell.after());
                  changed++;
               }
            }

            chunk.setData(CloverAttachments.COPPERROOT_FLOOR_V1, true);
            chunk.markUnsaved();
            return changed;
         } else {
            return 0;
         }
      } else {
         return 0;
      }
   }

   private record Cell(BlockPos pos, BlockState before, BlockState after, Block above) {
   }
}
