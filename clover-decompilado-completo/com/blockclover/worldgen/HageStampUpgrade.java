package com.blockclover.worldgen;

import com.blockclover.registry.CloverAttachments;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.zip.GZIPInputStream;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentType;

public final class HageStampUpgrade {
   public static final HageStampUpgrade FARMING = new HageStampUpgrade("farming_v1", CloverAttachments.HAGE_FARMING_V1);
   public static final HageStampUpgrade SKYLIGHT = new HageStampUpgrade("skylight_v1", CloverAttachments.HAGE_CLOVER_TURNED);
   public static final HageStampUpgrade KITCHEN = new HageStampUpgrade("kitchen_v1", CloverAttachments.HAGE_KITCHEN_V1);
   private final String resource;
   private final Supplier<AttachmentType<Boolean>> inspected;
   private int supportOffsetY = -1;
   private Map<Long, List<HageStampUpgrade.Cell>> byChunk = Map.of();

   private HageStampUpgrade(String resource, Supplier<AttachmentType<Boolean>> inspected) {
      this.resource = resource;
      this.inspected = inspected;
   }

   private synchronized void load() {
      if (this.byChunk.isEmpty()) {
         String path = "/data/blockclover/hage/upgrades/" + this.resource + ".json.gz";

         try {
            try (
               GZIPInputStream in = new GZIPInputStream(Objects.requireNonNull(HageStampUpgrade.class.getResourceAsStream(path), path));
               InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
            ) {
               JsonObject patch = JsonParser.parseReader(reader).getAsJsonObject();
               if (patch.has("supportOffsetY")) {
                  this.supportOffsetY = patch.get("supportOffsetY").getAsInt();
               }

               List<BlockState> palette = new ArrayList<>();

               for (JsonElement state : patch.getAsJsonArray("palette")) {
                  palette.add(BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, state.getAsString(), false).blockState());
               }

               Map<Long, List<HageStampUpgrade.Cell>> chunks = new HashMap<>();

               for (JsonElement entry : patch.getAsJsonArray("cells")) {
                  JsonArray row = entry.getAsJsonArray();
                  BlockPos pos = new BlockPos(row.get(0).getAsInt(), row.get(1).getAsInt(), row.get(2).getAsInt());
                  HageStampUpgrade.Cell cell = new HageStampUpgrade.Cell(
                     pos, palette.get(row.get(3).getAsInt()), palette.get(row.get(4).getAsInt()), row.size() > 5 ? palette.get(row.get(5).getAsInt()) : null
                  );
                  chunks.computeIfAbsent(ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4), key -> new ArrayList<>()).add(cell);
               }

               this.byChunk = Map.copyOf(chunks);
            }
         } catch (IOException var16) {
            throw new UncheckedIOException(var16);
         } catch (CommandSyntaxException var17) {
            throw new IllegalStateException("Invalid block state in " + this.resource, var17);
         }
      }
   }

   public int apply(LevelChunk chunk) {
      this.load();
      List<HageStampUpgrade.Cell> cells = this.byChunk.get(chunk.getPos().pack());
      if (cells != null
         && chunk.getLevel() instanceof ServerLevel level
         && level.dimension() == HageWorld.LEVEL
         && level.getChunkSource().getGenerator() instanceof HageChunkGenerator
         && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(this.inspected))) {
         int changed = 0;

         for (HageStampUpgrade.Cell cell : cells) {
            BlockPos pos = cell.pos();
            if (chunk.getBlockState(pos) == cell.before()
               && (cell.support() == null || chunk.getBlockState(pos.offset(0, this.supportOffsetY, 0)) == cell.support())) {
               if (cell.before().hasBlockEntity()) {
                  BlockEntity entity = chunk.getBlockEntity(pos);
                  if (entity instanceof RandomizableContainerBlockEntity storage && storage.getLootTable() != null
                     || entity instanceof BaseContainerBlockEntity box && (box.getCustomName() != null || !box.isEmpty())
                     || entity instanceof CampfireBlockEntity fire && fire.getItems().stream().anyMatch(stack -> !stack.isEmpty())) {
                     continue;
                  }
               }

               chunk.setBlockState(pos, cell.after(), 816);
               changed++;
            }
         }

         chunk.setData(this.inspected, true);
         chunk.markUnsaved();
         return changed;
      } else {
         return 0;
      }
   }

   private record Cell(BlockPos pos, BlockState before, BlockState after, BlockState support) {
   }
}
