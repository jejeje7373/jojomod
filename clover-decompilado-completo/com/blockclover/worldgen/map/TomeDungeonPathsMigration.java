package com.blockclover.worldgen.map;

import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageWorldgen;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.Map.Entry;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.neoforge.attachment.AttachmentType;

public final class TomeDungeonPathsMigration {
   private static final String WIP9 = "3e42961dbb3ebc64220eca09d601aaad044a44d44054501ed2f23831c5556512";
   private static final String WIP19 = "0dfd347f1a34560ffe144b4b50410c54e00381215804f357010a3ad7a9ee8871";
   private final MapManifest index = MapManifest.load();
   private final List<TomeDungeonPathsMigration.Parcel> parcels = new ArrayList<>();
   private final Map<BlockPos, TomeDungeonPathsMigration.Probe> probes = new LinkedHashMap<>();
   private final Set<ChunkPos> tickets = new HashSet<>();
   private final int randomTicks;
   private final int release;
   private final String predecessor;
   private int staged;
   private int verifiedOnDisk;
   private int reloaded;
   private int changedPositions;

   public TomeDungeonPathsMigration(ServerLevel level, boolean rotunda) {
      String scenario = rotunda ? "vault_rotunda_map" : "tome_dungeon_paths";
      if (Boolean.getBoolean("blockclover.clientAudit")
         && scenario.equals(System.getProperty("blockclover.clientAuditScenario"))
         && "CloverQaFlat".equals(System.getProperty("blockclover.clientAuditWorld"))) {
         this.release = rotunda ? 31 : 30;
         this.predecessor = rotunda
            ? "0dfd347f1a34560ffe144b4b50410c54e00381215804f357010a3ad7a9ee8871"
            : "3e42961dbb3ebc64220eca09d601aaad044a44d44054501ed2f23831c5556512";
         if (this.index.versions.getOrDefault(this.predecessor, -1) == this.release - 1 && this.index.versions.get(this.index.head) >= this.release) {
            for (List<MapManifest.Entry> history : this.index.chunks.values()) {
               MapManifest.Entry entry = history.stream().filter(e -> e.release().version() == this.release).findFirst().orElse(null);
               if (entry != null) {
                  MapManifest.Patch patch = MapManifest.read(entry);
                  if (rotunda) {
                     checkWingScope(entry, patch);
                  }

                  if (patch.targetedCells() != null && !patch.targetedCells().isEmpty()) {
                     this.parcels.add(new TomeDungeonPathsMigration.Parcel(new ChunkPos(entry.cx(), entry.cz()), patch));
                     this.changedPositions = this.changedPositions + patch.targetedCells().cardinality();
                  }
               }
            }

            if (this.parcels.isEmpty()) {
               throw new IllegalStateException("No physical changes at v" + this.release);
            } else if (!rotunda || this.changedPositions == 180 && this.parcels.size() == 2) {
               this.randomTicks = (Integer)level.getGameRules().get(GameRules.RANDOM_TICK_SPEED);
               level.getGameRules().set(GameRules.RANDOM_TICK_SPEED, 0, level.getServer());
            } else {
               throw new IllegalStateException("Unexpected rotunda delta: " + this.changedPositions + " blocks in " + this.parcels.size() + " chunks");
            }
         } else {
            throw new IllegalStateException("Missing dungeon map pair at v" + this.release);
         }
      } else {
         throw new IllegalStateException("Dungeon migration requires the disposable CloverQaFlat QA world");
      }
   }

   private static void checkWingScope(MapManifest.Entry entry, MapManifest.Patch patch) {
      if (patch.biomes() != null) {
         throw new IllegalStateException("Unexpected rotunda biome change");
      } else {
         for (MapManifest.Run run : patch.runs()) {
            int x = entry.cx() * 16 + run.x();
            int z = entry.cz() * 16 + run.z();
            if (x < -32 || x > -8 || x >= -23 && x <= -17 || z != -354 || run.low() < 75 || run.high() > 87) {
               throw new IllegalStateException("Unexpected v31 edit outside the two wings at " + x + "," + z + " " + run);
            }
         }
      }
   }

   private void rewind(TomeDungeonPathsMigration.Parcel parcel, LevelChunk chunk) {
      for (MapManifest.Entry entry : this.index.chunks.get(parcel.pos.pack()).reversed()) {
         if (entry.release().version() < this.release) {
            break;
         }

         for (MapManifest.Run run : MapManifest.read(entry).runs()) {
            if (run.before() != run.after()) {
               for (int y = run.low(); y <= run.high(); y++) {
                  chunk.setBlockState(worldPos(parcel.pos, run, y), run.before(), 816);
               }
            }
         }
      }

      chunk.setData(MapChunkState.REVISION, this.predecessor);
      chunk.markUnsaved();
   }

   public boolean stageBatch(ServerLevel level) {
      int end = Math.min(this.staged + 4, this.parcels.size());

      while (this.staged < end) {
         TomeDungeonPathsMigration.Parcel parcel = this.parcels.get(this.staged++);
         LevelChunk chunk = this.force(level, parcel.pos);
         if (!this.index.head.equals(MapChunkState.revision(chunk)) || chunk.hasData(MapChunkState.EDITS) || chunk.hasData(MapChunkState.CONFLICTS)) {
            throw new IllegalStateException("Use -PcloverQaFreshHage=true on the isolated QA copy at " + parcel.pos);
         }

         this.rewind(parcel, chunk);
      }

      return this.staged == this.parcels.size();
   }

   private LevelChunk force(ServerLevel level, ChunkPos cp) {
      if (!level.setChunkForced(cp.x(), cp.z(), true)) {
         throw new IllegalStateException("Unexpected preexisting forced chunk " + cp);
      } else {
         this.tickets.add(cp);
         return level.getChunk(cp.x(), cp.z());
      }
   }

   private static BlockPos worldPos(ChunkPos cp, MapManifest.Run run, int y) {
      return new BlockPos(cp.getMinBlockX() + run.x(), y, cp.getMinBlockZ() + run.z());
   }

   private String site(ChunkPos cp) {
      if (this.release == 31) {
         return cp.x() == -2 ? "west" : "east";
      } else if (cp.z() >= 0) {
         return "kiln";
      } else {
         return cp.getMinBlockX() < -130 ? "belfry" : "vault";
      }
   }

   private void seedBuilders(ServerLevel level) {
      Map<String, Integer> counts = new HashMap<>();

      for (TomeDungeonPathsMigration.Parcel parcel : this.parcels) {
         String site = this.site(parcel.pos);
         LevelChunk chunk = level.getChunk(parcel.pos.x(), parcel.pos.z());

         for (MapManifest.Run run : parcel.patch.runs()) {
            int count = counts.getOrDefault(site, 0);
            if (count == (this.release == 31 ? 1 : 2)) {
               break;
            }

            if (run.before().isAir() && !run.after().isAir() && !run.after().hasBlockEntity()) {
               BlockPos pos = worldPos(parcel.pos, run, run.low());
               if (chunk.getBlockState(pos).isAir() && run.after().isCollisionShapeFullBlock(chunk, pos)) {
                  MapFootprints guards = parcel.patch.footprints();
                  if ((this.release == 31 || guards == null || !Arrays.stream(guards.boxes).anyMatch(b -> b.cells().get(MapChunkState.index(pos))))
                     && !this.probes.keySet().stream().anyMatch(other -> other.distSqr(pos) < 25.0)) {
                     boolean tracked = this.release == 31 ? site.equals("west") : count == 0;
                     BlockState builder = (tracked ? Blocks.EMERALD_BLOCK : Blocks.DIAMOND_BLOCK).defaultBlockState();
                     this.probes.put(pos, new TomeDungeonPathsMigration.Probe(builder, run.after(), tracked));
                     chunk.setBlockState(pos, builder, 816);
                     if (tracked) {
                        MapChunkState.protect(chunk, pos);
                     }

                     chunk.markUnsaved();
                     counts.put(site, count + 1);
                  }
               }
            }
         }
      }

      if (this.probes.size() != (this.release == 31 ? 2 : 6)) {
         throw new IllegalStateException("Missing builder test pairs " + counts);
      }
   }

   public String stageBuildersAndRelease(ServerLevel level) {
      this.seedBuilders(level);
      this.release(level);
      return "Staged "
         + this.parcels.size()
         + " physical chunks with v"
         + (this.release - 1)
         + " hash "
         + this.predecessor
         + ", "
         + this.changedPositions
         + " changed cells, builder probes "
         + this.probes.keySet();
   }

   public boolean checkSavedBatch(ServerLevel level) {
      int end = Math.min(this.verifiedOnDisk + 12, this.parcels.size());

      while (this.verifiedOnDisk < end) {
         TomeDungeonPathsMigration.Parcel parcel = this.parcels.get(this.verifiedOnDisk++);
         CompoundTag saved = (CompoundTag)((Optional)level.getChunkSource().chunkMap.read(parcel.pos).join()).orElseThrow();
         String hash = saved.getCompoundOrEmpty("neoforge:attachments").getCompoundOrEmpty("blockclover:map_revision").getStringOr("hash", "");
         if (!this.predecessor.equals(hash)) {
            throw new IllegalStateException("Wrong saved receipt at " + parcel.pos);
         }
      }

      return this.verifiedOnDisk == this.parcels.size();
   }

   public boolean reloadBatch(ServerLevel level) {
      int end = Math.min(this.reloaded + 4, this.parcels.size());

      while (this.reloaded < end) {
         TomeDungeonPathsMigration.Parcel parcel = this.parcels.get(this.reloaded++);
         LevelChunk chunk = this.force(level, parcel.pos);
         String revision = MapChunkState.revision(chunk);
         if (!revision.equals(this.predecessor) && this.index.versions.getOrDefault(revision, -1) < this.release) {
            throw new IllegalStateException("Unexpected saved revision at " + parcel.pos + " " + revision);
         }
      }

      return this.reloaded == this.parcels.size();
   }

   public boolean ready(ServerLevel level) {
      if (CloverMapUpdates.metrics(level).failed() != 0) {
         throw new IllegalStateException("Map delivery held a chunk " + CloverMapUpdates.metrics(level));
      } else {
         for (TomeDungeonPathsMigration.Parcel parcel : this.parcels) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(parcel.pos.x(), parcel.pos.z());
            if (chunk == null || !this.index.chunks.get(parcel.pos.pack()).getLast().release().hash().equals(MapChunkState.revision(chunk))) {
               return false;
            }
         }

         return true;
      }
   }

   private static void checkBuilder(LevelChunk chunk, BlockPos pos, TomeDungeonPathsMigration.Probe probe) {
      if (chunk.getBlockState(pos) != probe.builder
         || MapChunkState.contains(chunk, MapChunkState.EDITS, pos) != probe.tracked
         || !MapChunkState.contains(chunk, MapChunkState.CONFLICTS, pos)) {
         throw new IllegalStateException("Builder edit lost at " + pos + ", got " + chunk.getBlockState(pos));
      }
   }

   public String verifyGuardsAndRewind(ServerLevel level) {
      if (this.release == 31 && this.probes.size() == 2 && this.ready(level)) {
         this.probes.forEach((pos, probe) -> checkBuilder(level.getChunkAt(pos), pos, probe));
         String report = "Verified "
            + this.verifiedOnDisk
            + " saved v30 receipts. Both tracked and legacy edits survived at "
            + this.probes.keySet()
            + " with their tracking and conflict flags. "
            + CloverMapUpdates.metrics(level);

         for (TomeDungeonPathsMigration.Parcel parcel : this.parcels) {
            LevelChunk chunk = level.getChunk(parcel.pos.x(), parcel.pos.z());
            chunk.removeData(MapChunkState.EDITS);
            chunk.removeData(MapChunkState.CONFLICTS);
            this.rewind(parcel, chunk);
         }

         this.probes.clear();
         this.verifiedOnDisk = this.reloaded = 0;
         this.release(level);
         return report;
      } else {
         throw new IllegalStateException("Rotunda fixture incomplete");
      }
   }

   public String verify(ServerLevel level) {
      HageBaked baked = HageWorldgen.baked().join();
      Map<String, Integer> checked = new HashMap<>();
      ArrayList<String> mismatches = new ArrayList<>();

      for (TomeDungeonPathsMigration.Parcel parcel : this.parcels) {
         ChunkPos cp = parcel.pos;
         LevelChunk chunk = level.getChunk(cp.x(), cp.z());
         BlockState[] fresh = new BlockState[level.getHeight() * 256];
         baked.fill(cp.x(), cp.z(), 0, level.getMaxY(), (x, yx, z, state) -> fresh[yx * 256 + z * 16 + x] = state);

         for (MapManifest.Run run : parcel.patch.runs()) {
            if (run.before() != run.after()) {
               for (int y = run.low(); y <= run.high(); y++) {
                  BlockPos pos = worldPos(cp, run, y);
                  TomeDungeonPathsMigration.Probe probe = this.probes.get(pos);
                  BlockState expected = fresh[MapChunkState.index(pos)];
                  if (expected == null) {
                     expected = Blocks.AIR.defaultBlockState();
                  }

                  BlockState actual = chunk.getBlockState(pos);
                  if (probe != null) {
                     checkBuilder(chunk, pos, probe);
                  } else if (!CloverMapUpdates.matchesOfficial(actual, expected) && (!actual.isAir() || !expected.isAir())) {
                     if (mismatches.size() < 8) {
                        mismatches.add(pos.toShortString() + " expected " + expected + " got " + actual);
                     }
                  } else {
                     checked.merge(this.site(cp), 1, Integer::sum);
                  }
               }
            }
         }
      }

      CloverMapUpdates.Metrics metrics = CloverMapUpdates.metrics(level);
      int matches = checked.values().stream().mapToInt(Integer::intValue).sum();
      if (matches + this.probes.size() == this.changedPositions
         && checked.size() == (this.release == 31 ? 2 : 3)
         && metrics.changed() != 0L
         && this.ready(level)) {
         this.restoreProbes(level);
         this.release(level);
         return "Verified "
            + this.verifiedOnDisk
            + " v"
            + (this.release - 1)
            + " receipts on disk, reloaded and migrated "
            + this.reloaded
            + " chunks. Fresh terrain matches "
            + checked
            + (this.release == 31 ? ". " : ", six player blocks retained with their saved tracking flags and conflict receipts. ")
            + metrics;
      } else {
         throw new IllegalStateException("Fresh terrain mismatch " + checked + " " + mismatches + " " + metrics);
      }
   }

   private void restoreProbes(ServerLevel level) {
      for (Entry<BlockPos, TomeDungeonPathsMigration.Probe> entry : this.probes.entrySet()) {
         BlockPos pos = entry.getKey();
         LevelChunk chunk = level.getChunkAt(pos);
         if (chunk.getBlockState(pos) == entry.getValue().builder) {
            chunk.setBlockState(pos, entry.getValue().fresh, 816);

            for (Supplier<AttachmentType<BitSet>> field : List.of(MapChunkState.EDITS, MapChunkState.CONFLICTS)) {
               BitSet bits = (BitSet)chunk.getExistingDataOrNull(field);
               if (bits != null) {
                  bits.clear(MapChunkState.index(pos));
               }
            }

            chunk.markUnsaved();
         }
      }

      this.probes.clear();
   }

   private void release(ServerLevel level) {
      for (ChunkPos cp : this.tickets) {
         level.setChunkForced(cp.x(), cp.z(), false);
      }

      this.tickets.clear();
   }

   public void cleanup(ServerLevel level) {
      this.restoreProbes(level);
      this.release(level);
      level.getGameRules().set(GameRules.RANDOM_TICK_SPEED, this.randomTicks, level.getServer());
   }

   private record Parcel(ChunkPos pos, MapManifest.Patch patch) {
   }

   private record Probe(BlockState builder, BlockState fresh, boolean tracked) {
   }
}
