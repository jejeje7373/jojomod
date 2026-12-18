package com.blockclover.worldgen;

import com.blockclover.registry.CloverAttachments;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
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
import net.minecraft.world.level.block.Rotation;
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

public final class HageLayoutUpgrade {
   public static final Supplier<AttachmentType<Boolean>> FORECOURT = CloverAttachments.HAGE_DEMON_SKULL_V4;
   static final HageLayoutUpgrade SKULL = new HageLayoutUpgrade("demon_skull_v1", CloverAttachments.HAGE_DEMON_SKULL_V1);
   static final List<HageLayoutUpgrade> SKULL_RELEASES = List.of(
      SKULL,
      new HageLayoutUpgrade("demon_skull_v2", CloverAttachments.HAGE_DEMON_SKULL_V2),
      new HageLayoutUpgrade("demon_skull_v3", CloverAttachments.HAGE_DEMON_SKULL_V3),
      new HageLayoutUpgrade("demon_skull_v4", FORECOURT)
   );
   public static final HageLayoutUpgrade TOWN = new HageLayoutUpgrade(
      "town_layout_v1", CloverAttachments.HAGE_TOWN_LAYOUT_V1, CloverAttachments.HAGE_TOWN_FURNITURE_V1
   );
   public static final HageLayoutUpgrade PRELUDE = new HageLayoutUpgrade(
      "prelude_sites_v1", CloverAttachments.HAGE_PRELUDE_SITES_V1, CloverAttachments.HAGE_PRELUDE_FURNITURE_V1
   );
   public static final HageLayoutUpgrade HAGE_BUILDS = new HageLayoutUpgrade(
      "builds_v1", CloverAttachments.HAGE_BUILDS_V1, CloverAttachments.HAGE_BUILDS_FURNITURE_V1
   );
   public static final HageLayoutUpgrade ROUTE_BUILDS = new HageLayoutUpgrade(
      "route_builds_v1", CloverAttachments.HAGE_ROUTE_BUILDS_V1, CloverAttachments.HAGE_ROUTE_BUILDS_FURNITURE_V1
   );
   public static final HageLayoutUpgrade CAPITAL_BUILDS = new HageLayoutUpgrade(
      "capital_builds_v1", CloverAttachments.HAGE_CAPITAL_BUILDS_V1, CloverAttachments.HAGE_CAPITAL_BUILDS_FURNITURE_V1
   );
   public static final HageLayoutUpgrade HAGE_PATHS = new HageLayoutUpgrade(
      "hage_paths_v1", CloverAttachments.HAGE_PATHS_V1, CloverAttachments.HAGE_PATHS_FURNITURE_V1
   );
   public static final HageLayoutUpgrade HAGE_YARD_PATH = new HageLayoutUpgrade(
      "yard_path_v1", CloverAttachments.HAGE_YARD_PATH_V1, CloverAttachments.HAGE_YARD_PATH_FURNITURE_V1
   );
   public static final HageLayoutUpgrade HAGE_YARD_RACK = new HageLayoutUpgrade(
      "yard_rack_v1", CloverAttachments.HAGE_YARD_RACK_V1, CloverAttachments.HAGE_YARD_RACK_FURNITURE_V1
   );
   public static final HageLayoutUpgrade EXPLORATION_SITES = new HageLayoutUpgrade(
      "exploration_sites_v1", CloverAttachments.HAGE_EXPLORATION_SITES_V1, CloverAttachments.HAGE_EXPLORATION_SITES_FURNITURE_V1
   );
   public static final HageLayoutUpgrade EXPLORATION_SITES_V2 = new HageLayoutUpgrade(
      "exploration_sites_v2", CloverAttachments.HAGE_EXPLORATION_SITES_V2, CloverAttachments.HAGE_EXPLORATION_SITES_FURNITURE_V2
   );
   public static final HageLayoutUpgrade DEMON_SKULL_UPGRADE = new HageLayoutUpgrade(
      "demon_skull_upgrade_v1", CloverAttachments.HAGE_DEMON_SKULL_UPGRADE_V1, CloverAttachments.HAGE_DEMON_SKULL_UPGRADE_FURNITURE_V1
   );
   public static final HageLayoutUpgrade RPG_WAVE = new HageLayoutUpgrade(
      "rpg_wave_v1", CloverAttachments.HAGE_RPG_WAVE_V1, CloverAttachments.HAGE_RPG_WAVE_FURNITURE_V1
   );
   public static final HageLayoutUpgrade CRYPT_STAIRS = new HageLayoutUpgrade(
      "crypt_stairs_v1", CloverAttachments.HAGE_CRYPT_STAIRS_V1, CloverAttachments.HAGE_CRYPT_STAIRS_FURNITURE_V1
   );
   public static final HageLayoutUpgrade RPG_WAVE_TREES = new HageLayoutUpgrade(
      "rpg_wave_trees_v1", CloverAttachments.HAGE_RPG_WAVE_TREES_V1, CloverAttachments.HAGE_RPG_WAVE_TREES_FURNITURE_V1
   );
   private final String resource;
   private final Supplier<AttachmentType<Boolean>> marker;
   private final Supplier<AttachmentType<Boolean>> furniture;
   private final Map<Long, List<HageLayoutUpgrade.LateCell>> lateCells = new HashMap<>();
   private Map<Long, HageLayoutUpgrade.Runs> chunks = Map.of();
   private HageLayoutUpgrade.Replacement[] replacements;

   private HageLayoutUpgrade(String resource, Supplier<AttachmentType<Boolean>> marker) {
      this(resource, marker, null);
   }

   private HageLayoutUpgrade(String resource, Supplier<AttachmentType<Boolean>> marker, Supplier<AttachmentType<Boolean>> furniture) {
      this.resource = resource;
      this.marker = marker;
      this.furniture = furniture;
   }

   private synchronized void load() {
      if (this.chunks.isEmpty()) {
         String path = "/data/blockclover/hage/upgrades/" + this.resource + ".bin.gz";

         try {
            try (DataInputStream in = new DataInputStream(
                  new BufferedInputStream(new GZIPInputStream(Objects.requireNonNull(HageLayoutUpgrade.class.getResourceAsStream(path), path)))
               )) {
               boolean guarded = this.marker == FORECOURT;
               int expectedHeader = this.furniture != null ? 1212632114 : 1212633905;
               if (in.readInt() != (guarded ? 1212633908 : expectedHeader)) {
                  throw new IOException("Invalid Hage layout upgrade header");
               }

               BlockState[] palette = new BlockState[in.readUnsignedShort()];

               for (int i = 0; i < palette.length; i++) {
                  String entry = in.readUTF();
                  int separator = entry.lastIndexOf(64);
                  String state = separator < 0 ? entry : entry.substring(0, separator);
                  BlockState unturned = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, state, false).blockState();
                  palette[i] = separator < 0 ? unturned : unturned.rotate(Rotation.values()[Integer.parseInt(entry.substring(separator + 1))]);
               }

               this.replacements = new HageLayoutUpgrade.Replacement[in.readUnsignedShort()];

               for (int i = 0; i < this.replacements.length; i++) {
                  BlockState before = palette[in.readUnsignedShort()];
                  BlockState after = palette[in.readUnsignedShort()];
                  int support = guarded ? in.readUnsignedShort() : '\uffff';
                  this.replacements[i] = new HageLayoutUpgrade.Replacement(before, after, support == 65535 ? null : palette[support]);
               }

               Map<Long, HageLayoutUpgrade.Runs> decoded = new HashMap<>();
               int count = in.readUnsignedShort();

               for (int i = 0; i < count; i++) {
                  int cx = in.readShort();
                  int cz = in.readShort();
                  long key = ChunkPos.pack(cx, cz);
                  int runs = in.readInt();
                  int[] spans = new int[runs];
                  short[] pairs = new short[runs];

                  for (int j = 0; j < runs; j++) {
                     spans[j] = in.readUnsignedShort() | in.readUnsignedByte() << 16;
                     pairs[j] = in.readShort();
                     HageLayoutUpgrade.Replacement pair = this.replacements[this.pairIndex(pairs[j])];
                     if (this.furniture != null && pair.before != pair.after && (pairs[j] < 0 || pair.before.hasBlockEntity() || pair.after.hasBlockEntity())) {
                        int span = spans[j];
                        int low = span & 0xFF;
                        int high = low + (span >>> 16);
                        List<HageLayoutUpgrade.LateCell> cells = this.lateCells.computeIfAbsent(key, ignored -> new ArrayList<>());

                        for (int y = low; y <= high; y++) {
                           cells.add(new HageLayoutUpgrade.LateCell(new BlockPos((cx << 4) + (span >> 8 & 15), y, (cz << 4) + (span >> 12 & 15)), pair));
                        }
                     }
                  }

                  decoded.put(key, new HageLayoutUpgrade.Runs(spans, pairs));
               }

               if (in.read() != -1) {
                  throw new IOException("Trailing Hage layout upgrade data");
               }

               this.chunks = Map.copyOf(decoded);
            }
         } catch (IOException var25) {
            throw new UncheckedIOException(var25);
         } catch (CommandSyntaxException var26) {
            throw new IllegalStateException("Invalid state in Hage layout upgrade", var26);
         }
      }
   }

   private int pairIndex(short encoded) {
      return this.furniture != null ? encoded & 32767 : Short.toUnsignedInt(encoded);
   }

   public void prepareLighting(CompoundTag tag) {
      int x = tag.getIntOr("xPos", Integer.MIN_VALUE);
      int z = tag.getIntOr("zPos", Integer.MIN_VALUE);
      CompoundTag attachments = tag.getCompoundOrEmpty("neoforge:attachments");
      if (this != TOWN && this != ROUTE_BUILDS && this != CAPITAL_BUILDS
         || x < 48
         || attachments.getCompoundOrEmpty("blockclover:hage_east_baked").getBooleanOr("baked", false)) {
         if (this.chunks.containsKey(ChunkPos.pack(x, z))
            && SerializableChunkData.getChunkStatusFromTag(tag).isOrAfter(ChunkStatus.NOISE)
            && !attachments.getCompoundOrEmpty("blockclover:hage_" + this.resource).getBooleanOr("done", false)) {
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
      if (level.dimension() == HageWorld.LEVEL
         && level.getChunkSource().getGenerator() instanceof HageChunkGenerator
         && decoded.getPersistedStatus().isOrAfter(ChunkStatus.NOISE)) {
         this.applyCells((ChunkAccess)(decoded instanceof ImposterProtoChunk imposter ? imposter.getWrapped() : decoded));
      }
   }

   public int apply(LevelChunk chunk) {
      return chunk.getLevel() instanceof ServerLevel level
            && level.dimension() == HageWorld.LEVEL
            && level.getChunkSource().getGenerator() instanceof HageChunkGenerator
         ? this.applyCells(chunk) + this.finishLoadedCells(chunk, level)
         : 0;
   }

   private int applyCells(ChunkAccess chunk) {
      if (this.furniture != null) {
         this.load();
         return this.applyCells(chunk, null);
      } else {
         SKULL_RELEASES.forEach(HageLayoutUpgrade::load);
         long key = chunk.getPos().pack();
         int pending = 0;

         for (HageLayoutUpgrade release : SKULL_RELEASES) {
            if (release.chunks.containsKey(key) && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(release.marker))) {
               pending++;
            }
         }

         if (pending == 0) {
            return 0;
         } else {
            BitSet edits = pending > 1 ? new BitSet() : null;
            int changed = 0;

            for (HageLayoutUpgrade releasex : SKULL_RELEASES) {
               changed += releasex.applyCells(chunk, edits);
            }

            return changed;
         }
      }
   }

   private int applyCells(ChunkAccess chunk, BitSet edits) {
      ChunkPos cp = chunk.getPos();
      HageLayoutUpgrade.Runs runs = this.chunks.get(cp.pack());
      if ((this == TOWN || this == ROUTE_BUILDS || this == CAPITAL_BUILDS)
         && cp.x() >= 48
         && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(CloverAttachments.HAGE_EAST_BAKED))) {
         return 0;
      } else if (runs != null && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(this.marker))) {
         int changed = 0;

         for (int i = 0; i < runs.spans.length; i++) {
            int span = runs.spans[i];
            int x = span >> 8 & 15;
            int z = span >> 12 & 15;
            int low = span & 0xFF;
            int high = low + (span >>> 16);
            short encoded = runs.replacements[i];
            if (this.furniture == null || encoded >= 0) {
               HageLayoutUpgrade.Replacement pair = this.replacements[this.pairIndex(encoded)];
               if (pair.before != pair.after && !pair.before.hasBlockEntity() && !pair.after.hasBlockEntity()) {
                  for (int y = low; y <= high; y++) {
                     int pos = span & 0xFF00 | y;
                     if (edits == null || !edits.get(pos)) {
                        LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
                        if (section.getBlockState(x, y & 15, z) != pair.before) {
                           if (edits != null) {
                              edits.set(pos);
                           }
                        } else if (pair.support != null
                           && (
                              edits != null && edits.get(pos - 1)
                                 || chunk.getSection(chunk.getSectionIndex(y - 1)).getBlockState(x, y - 1 & 15, z) != pair.support
                           )) {
                           if (edits != null) {
                              edits.set(pos);
                           }
                        } else {
                           section.setBlockState(x, y & 15, z, pair.after, false);
                           changed++;
                        }
                     }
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

   private int finishLoadedCells(LevelChunk chunk, ServerLevel level) {
      List<HageLayoutUpgrade.LateCell> cells = this.lateCells.get(chunk.getPos().pack());
      if (cells != null && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(this.furniture))) {
         int changed = 0;

         for (HageLayoutUpgrade.LateCell cell : cells) {
            BlockPos pos = cell.pos();
            HageLayoutUpgrade.Replacement pair = cell.pair();
            if (chunk.getBlockState(pos) == pair.before) {
               if (pair.before.hasBlockEntity()) {
                  BlockEntity actual = chunk.getBlockEntity(pos);
                  BlockEntity pristine = HageBaked.blockEntity(pos, pair.before);
                  if (actual == null
                     || pristine == null
                     || !actual.saveWithFullMetadata(level.registryAccess()).equals(pristine.saveWithFullMetadata(level.registryAccess()))) {
                     continue;
                  }
               }

               chunk.setBlockState(pos, pair.after, 816);
               if (pair.after.hasBlockEntity()) {
                  BlockEntity fresh = HageBaked.blockEntity(pos, pair.after);
                  if (fresh != null) {
                     chunk.addAndRegisterBlockEntity(fresh);
                  }
               }

               changed++;
            }
         }

         chunk.setData(this.furniture, true);
         chunk.markUnsaved();
         return changed;
      } else {
         return 0;
      }
   }

   private record LateCell(BlockPos pos, HageLayoutUpgrade.Replacement pair) {
   }

   private record Replacement(BlockState before, BlockState after, BlockState support) {
   }

   private record Runs(int[] spans, short[] replacements) {
   }
}
