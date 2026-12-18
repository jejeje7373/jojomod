package com.blockclover.worldgen;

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

public final class KikkaPassUpgrade {
   private static Map<Long, List<KikkaPassUpgrade.Cell>> byChunk = Map.of();

   private KikkaPassUpgrade() {
   }

   private static synchronized void load() {
      if (byChunk.isEmpty()) {
         String path = "/data/blockclover/hage/upgrades/kikka_pass_v1.json";

         try {
            try (InputStreamReader reader = new InputStreamReader(
                  Objects.requireNonNull(KikkaPassUpgrade.class.getResourceAsStream(path), path), StandardCharsets.UTF_8
               )) {
               JsonObject patch = JsonParser.parseReader(reader).getAsJsonObject();
               List<BlockState> palette = patch.getAsJsonArray("palette")
                  .asList()
                  .stream()
                  .map(id -> ((Block)BuiltInRegistries.BLOCK.getOptional(Identifier.parse(id.getAsString())).orElseThrow()).defaultBlockState())
                  .toList();
               Map<Long, List<KikkaPassUpgrade.Cell>> chunks = new HashMap<>();

               for (JsonElement entry : patch.getAsJsonArray("cells")) {
                  JsonArray row = entry.getAsJsonArray();
                  BlockPos pos = new BlockPos(row.get(0).getAsInt(), row.get(1).getAsInt(), row.get(2).getAsInt());
                  KikkaPassUpgrade.Cell cell = new KikkaPassUpgrade.Cell(pos, palette.get(row.get(3).getAsInt()), palette.get(row.get(4).getAsInt()));
                  chunks.computeIfAbsent(ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4), key -> new ArrayList<>()).add(cell);
               }

               byChunk = Map.copyOf(chunks);
            }
         } catch (IOException var12) {
            throw new UncheckedIOException(var12);
         }
      }
   }

   public static int apply(LevelChunk chunk) {
      load();
      List<KikkaPassUpgrade.Cell> cells = byChunk.get(chunk.getPos().pack());
      if (cells != null
         && chunk.getLevel() instanceof ServerLevel level
         && level.dimension() == HageWorld.LEVEL
         && level.getChunkSource().getGenerator() instanceof HageChunkGenerator
         && Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.HAGE_EAST_BAKED))
         && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.KIKKA_PASS_V1))) {
         int changed = 0;

         for (KikkaPassUpgrade.Cell cell : cells) {
            if (chunk.getBlockState(cell.pos()) == cell.before()) {
               chunk.setBlockState(cell.pos(), cell.after(), 816);
               changed++;
            }
         }

         chunk.setData(CloverAttachments.KIKKA_PASS_V1, true);
         chunk.markUnsaved();
         return changed;
      } else {
         return 0;
      }
   }

   private record Cell(BlockPos pos, BlockState before, BlockState after) {
   }
}
