package com.blockclover.worldgen;

import com.blockclover.registry.CloverAttachments;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.zip.GZIPInputStream;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.attachment.AttachmentType;

public final class SquadCapitalBuildsUpgrade {
   public static final SquadCapitalBuildsUpgrade SQUAD_BUILDS = new SquadCapitalBuildsUpgrade(
      "/data/blockclover/headquarters/squad_builds_v1.bin.gz",
      "blockclover:squad_headquarters_v1",
      "blockclover:squad_builds_v1",
      CloverAttachments.SQUAD_HEADQUARTERS_V1,
      CloverAttachments.SQUAD_BUILDS_V1
   );
   public static final SquadCapitalBuildsUpgrade CAPITAL_TREES = new SquadCapitalBuildsUpgrade(
      "/data/blockclover/capital/capital_trees_v1.bin.gz",
      "blockclover:royal_capital_v1",
      "blockclover:capital_trees_v1",
      CloverAttachments.ROYAL_CAPITAL_V1,
      CloverAttachments.CAPITAL_TREES_V1
   );
   private final String resourcePath;
   private final String prereqKey;
   private final String doneKey;
   private final Supplier<AttachmentType<Boolean>> prereq;
   private final Supplier<AttachmentType<Boolean>> marker;
   private Map<Long, SquadCapitalBuildsUpgrade.Runs> chunks = Map.of();
   private SquadCapitalBuildsUpgrade.Pair[] pairs = new SquadCapitalBuildsUpgrade.Pair[0];

   private SquadCapitalBuildsUpgrade(
      String resourcePath, String prereqKey, String doneKey, Supplier<AttachmentType<Boolean>> prereq, Supplier<AttachmentType<Boolean>> marker
   ) {
      this.resourcePath = resourcePath;
      this.prereqKey = prereqKey;
      this.doneKey = doneKey;
      this.prereq = prereq;
      this.marker = marker;
   }

   private synchronized void load() {
      if (this.chunks.isEmpty()) {
         try {
            try (DataInputStream in = new DataInputStream(
                  new BufferedInputStream(
                     new GZIPInputStream(Objects.requireNonNull(SquadCapitalBuildsUpgrade.class.getResourceAsStream(this.resourcePath), this.resourcePath))
                  )
               )) {
               if (in.readInt() != 1396921649) {
                  throw new IOException("Invalid SCU1 header: " + this.resourcePath);
               }

               BlockState[] palette = new BlockState[in.readUnsignedShort()];

               for (int i = 0; i < palette.length; i++) {
                  palette[i] = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, in.readUTF(), false).blockState();
               }

               this.pairs = new SquadCapitalBuildsUpgrade.Pair[in.readUnsignedShort()];

               for (int i = 0; i < this.pairs.length; i++) {
                  this.pairs[i] = new SquadCapitalBuildsUpgrade.Pair(palette[in.readUnsignedShort()], palette[in.readUnsignedShort()]);
               }

               Map<Long, SquadCapitalBuildsUpgrade.Runs> decoded = new HashMap<>();
               int chunkCount = in.readUnsignedShort();

               for (int i = 0; i < chunkCount; i++) {
                  long key = ChunkPos.pack(in.readShort(), in.readShort());
                  int runCount = in.readInt();
                  byte[] xz = new byte[runCount];
                  short[] low = new short[runCount];
                  short[] high = new short[runCount];
                  short[] pIdx = new short[runCount];

                  for (int j = 0; j < runCount; j++) {
                     xz[j] = in.readByte();
                     low[j] = in.readShort();
                     high[j] = in.readShort();
                     pIdx[j] = in.readShort();
                  }

                  decoded.put(key, new SquadCapitalBuildsUpgrade.Runs(xz, low, high, pIdx));
               }

               if (in.read() != -1) {
                  throw new IOException("Trailing SCU1 data: " + this.resourcePath);
               }

               this.chunks = Map.copyOf(decoded);
            }
         } catch (IOException var16) {
            throw new UncheckedIOException(var16);
         } catch (CommandSyntaxException var17) {
            throw new IllegalStateException("Invalid state in " + this.resourcePath, var17);
         }
      }
   }

   public void prepareLighting(CompoundTag tag) {
      int x = tag.getIntOr("xPos", Integer.MIN_VALUE);
      int z = tag.getIntOr("zPos", Integer.MIN_VALUE);
      if (this.chunks.containsKey(ChunkPos.pack(x, z)) && SerializableChunkData.getChunkStatusFromTag(tag).isOrAfter(ChunkStatus.NOISE)) {
         CompoundTag attachments = tag.getCompoundOrEmpty("neoforge:attachments");
         if (attachments.getCompoundOrEmpty(this.prereqKey).getBooleanOr("done", false)
            && !attachments.getCompoundOrEmpty(this.doneKey).getBooleanOr("done", false)) {
            tag.remove("isLightOn");

            for (Tag item : tag.getListOrEmpty("sections")) {
               if (item instanceof CompoundTag section) {
                  section.remove("SkyLight");
                  section.remove("BlockLight");
               }
            }
         }
      }
   }

   public void repairDecoded(ServerLevel level, ProtoChunk decoded) {
      if (isHage(level) && decoded.getPersistedStatus().isOrAfter(ChunkStatus.NOISE)) {
         this.applyCells((ChunkAccess)(decoded instanceof ImposterProtoChunk imposter ? imposter.getWrapped() : decoded));
      }
   }

   public int apply(LevelChunk chunk) {
      this.load();
      return chunk.getLevel() instanceof ServerLevel level && isHage(level) ? this.applyCells(chunk) : 0;
   }

   private static boolean isHage(ServerLevel level) {
      return level.dimension() == HageWorld.LEVEL && level.getChunkSource().getGenerator() instanceof HageChunkGenerator;
   }

   private int applyCells(ChunkAccess chunk) {
      ChunkPos cp = chunk.getPos();
      SquadCapitalBuildsUpgrade.Runs runs = this.chunks.get(cp.pack());
      if (runs != null && Boolean.TRUE.equals(chunk.getExistingDataOrNull(this.prereq)) && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(this.marker))) {
         int min = chunk.getMinY();
         int max = chunk.getMaxY();
         int changed = 0;

         for (int i = 0; i < runs.xz.length; i++) {
            int col = runs.xz[i] & 255;
            int x = col & 15;
            int z = col >>> 4;
            int low = Short.toUnsignedInt(runs.lowY[i]);
            int high = Short.toUnsignedInt(runs.highY[i]);
            SquadCapitalBuildsUpgrade.Pair pair = this.pairs[Short.toUnsignedInt(runs.pairIdx[i])];
            if (pair.before != pair.after && !pair.before.hasBlockEntity()) {
               for (int y = Math.max(min, low); y <= Math.min(max, high); y++) {
                  LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
                  if (section.getBlockState(x, y & 15, z) == pair.before) {
                     section.setBlockState(x, y & 15, z, pair.after, false);
                     if (pair.after.hasBlockEntity()) {
                        BlockPos pos = new BlockPos((cp.x() << 4) + x, y, (cp.z() << 4) + z);
                        BlockEntity be = HageBaked.blockEntity(pos, pair.after);
                        if (be != null) {
                           chunk.setBlockEntity(be);
                        }
                     }

                     changed++;
                  }
               }
            }
         }

         if (changed > 0) {
            Heightmap.primeHeightmaps(chunk, chunk.getPersistedStatus().heightmapsAfter());
            chunk.setLightCorrect(false);
         }

         chunk.setData(this.marker, true);
         chunk.markUnsaved();
         return changed;
      } else {
         return 0;
      }
   }

   private record Pair(BlockState before, BlockState after) {
   }

   private record Runs(byte[] xz, short[] lowY, short[] highY, short[] pairIdx) {
   }
}
