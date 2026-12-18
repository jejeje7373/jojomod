package com.blockclover.worldgen.map;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent.Load;

public final class TomeDungeonsMapMigrationHelper {
   private static final int DUNGEON_RELEASE = 29;

   private TomeDungeonsMapMigrationHelper() {
   }

   public static TomeDungeonsMapMigrationHelper.StagedAll stage(ServerLevel level) {
      MapManifest index = MapManifest.load();
      String prevHash = index.versions
         .entrySet()
         .stream()
         .filter(e -> e.getValue() == 28)
         .map(Entry::getKey)
         .findFirst()
         .orElseThrow(() -> new IllegalStateException("Missing pre-dungeon map receipt"));
      List<TomeDungeonsMapMigrationHelper.StagedDungeon> dungeons = new ArrayList<>();
      dungeons.add(stageDungeon(level, index, prevHash, "vault", new ChunkPos(-2, -18)));
      dungeons.add(stageDungeon(level, index, prevHash, "kiln", new ChunkPos(10, 17)));
      dungeons.add(stageDungeon(level, index, prevHash, "belfry", new ChunkPos(-15, -16)));
      TomeDungeonsMapMigrationHelper.StagedPlayerBuild playerBuild = stagePlayerBuildRamp(level, index, prevHash, new ChunkPos(-15, -13));
      level.getChunkSource().save(true);

      for (TomeDungeonsMapMigrationHelper.StagedDungeon d : dungeons) {
         if (((Optional)level.getChunkSource().chunkMap.read(d.chunk()).join()).isEmpty()) {
            throw new IllegalStateException("Flushed pre-v29 chunk missing from region storage: " + d.chunk());
         }
      }

      if (((Optional)level.getChunkSource().chunkMap.read(playerBuild.chunk()).join()).isEmpty()) {
         throw new IllegalStateException("Flushed pre-v29 ramp chunk missing from region storage: " + playerBuild.chunk());
      } else {
         for (TomeDungeonsMapMigrationHelper.StagedDungeon dx : dungeons) {
            NeoForge.EVENT_BUS.post(new Load(level.getChunk(dx.chunk().x(), dx.chunk().z()), false));
         }

         NeoForge.EVENT_BUS.post(new Load(level.getChunk(playerBuild.chunk().x(), playerBuild.chunk().z()), false));
         return new TomeDungeonsMapMigrationHelper.StagedAll(dungeons, playerBuild);
      }
   }

   private static MapManifest.Patch rewindToV28(ServerLevel level, MapManifest index, String prevHash, String label, ChunkPos cp) {
      List<MapManifest.Entry> entries = index.chunks.get(cp.pack());
      if (entries != null && !entries.isEmpty()) {
         MapManifest.Entry entry = entries.stream()
            .filter(e -> e.release().version() == 29)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException("Chunk " + cp + " (" + label + ") missing from dungeon release"));
         MapManifest.Patch patch = MapManifest.read(entry);
         level.setChunkForced(cp.x(), cp.z(), true);
         LevelChunk chunk = level.getChunk(cp.x(), cp.z());

         for (MapManifest.Entry release : entries.reversed()) {
            if (release.release().version() < 29) {
               break;
            }

            for (MapManifest.Run run : MapManifest.read(release).runs()) {
               if (!run.before().equals(run.after())) {
                  for (int y = run.low(); y <= run.high(); y++) {
                     BlockPos pos = new BlockPos(cp.getMinBlockX() + run.x(), y, cp.getMinBlockZ() + run.z());
                     level.setBlock(pos, run.before(), 18);
                  }
               }
            }
         }

         chunk.setData(MapChunkState.REVISION, prevHash);
         chunk.setData(MapChunkState.CURSOR, 0);
         chunk.setData(MapChunkState.EDITS, new BitSet());
         chunk.setData(MapChunkState.CONFLICTS, new BitSet());
         chunk.setData(MapChunkState.ROOMS_INSPECTED, false);
         chunk.markUnsaved();
         return patch;
      } else {
         throw new IllegalStateException("Chunk " + cp + " (" + label + ") has no manifest entries");
      }
   }

   private static BlockState currentTarget(MapManifest index, ChunkPos cp, BlockPos pos, BlockState originalTarget) {
      for (MapManifest.Entry entry : index.chunks.get(cp.pack()).reversed()) {
         if (entry.release().version() <= 29) {
            break;
         }

         for (MapManifest.Run run : MapManifest.read(entry).runs()) {
            if (run.x() == (pos.getX() & 15) && run.z() == (pos.getZ() & 15) && pos.getY() >= run.low() && pos.getY() <= run.high()) {
               return run.after();
            }
         }
      }

      return originalTarget;
   }

   private static TomeDungeonsMapMigrationHelper.StagedDungeon stageDungeon(ServerLevel level, MapManifest index, String prevHash, String label, ChunkPos cp) {
      MapManifest.Patch patch = rewindToV28(level, index, prevHash, label, cp);
      BlockPos checkPos = null;
      BlockState expectedAfter = null;

      for (MapManifest.Run run : patch.runs()) {
         if (!run.before().equals(run.after()) && !run.late()) {
            String afterPath = BuiltInRegistries.BLOCK.getKey(run.after().getBlock()).getPath();
            if (afterPath.startsWith("tome_")) {
               checkPos = new BlockPos(cp.getMinBlockX() + run.x(), run.low(), cp.getMinBlockZ() + run.z());
               expectedAfter = run.after();
               break;
            }
         }
      }

      if (checkPos == null) {
         throw new IllegalStateException("No tome_* run found in " + label + " chunk " + cp);
      } else {
         return new TomeDungeonsMapMigrationHelper.StagedDungeon(label, cp, checkPos, currentTarget(index, cp, checkPos, expectedAfter));
      }
   }

   private static TomeDungeonsMapMigrationHelper.StagedPlayerBuild stagePlayerBuildRamp(ServerLevel level, MapManifest index, String prevHash, ChunkPos cp) {
      MapManifest.Patch patch = rewindToV28(level, index, prevHash, "ramp_player_build", cp);
      BlockPos terrainPos = null;
      BlockState terrainAfter = null;
      BlockPos protPos = null;
      BlockState protOrigAfter = null;
      BlockPos untrackedPos = null;
      BlockState untrackedOrigAfter = null;

      for (MapManifest.Run run : patch.runs()) {
         if (!run.before().equals(run.after()) && !run.late() && !run.after().isAir()) {
            BlockPos pos = new BlockPos(cp.getMinBlockX() + run.x(), run.low(), cp.getMinBlockZ() + run.z());
            if (terrainPos == null) {
               terrainPos = pos;
               terrainAfter = run.after();
            } else if (protPos == null && Math.abs(pos.getX() - terrainPos.getX()) + Math.abs(pos.getZ() - terrainPos.getZ()) >= 3) {
               protPos = pos;
               protOrigAfter = run.after();
            } else if (untrackedPos == null
               && protPos != null
               && Math.abs(pos.getX() - terrainPos.getX()) + Math.abs(pos.getZ() - terrainPos.getZ()) >= 3
               && Math.abs(pos.getX() - protPos.getX()) + Math.abs(pos.getZ() - protPos.getZ()) >= 3) {
               untrackedPos = pos;
               untrackedOrigAfter = run.after();
               break;
            }
         }
      }

      if (terrainPos != null && protPos != null && untrackedPos != null) {
         LevelChunk chunk = level.getChunk(cp.x(), cp.z());
         level.setBlock(protPos, Blocks.EMERALD_BLOCK.defaultBlockState(), 2);
         MapChunkState.protect(chunk, protPos);
         level.setBlock(untrackedPos, Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
         chunk.markUnsaved();
         return new TomeDungeonsMapMigrationHelper.StagedPlayerBuild(
            cp,
            terrainPos,
            currentTarget(index, cp, terrainPos, terrainAfter),
            protPos,
            currentTarget(index, cp, protPos, protOrigAfter),
            untrackedPos,
            currentTarget(index, cp, untrackedPos, untrackedOrigAfter)
         );
      } else {
         throw new IllegalStateException("Could not pick distinct ramp verification cells in " + cp);
      }
   }

   public static boolean allReady(ServerLevel level, TomeDungeonsMapMigrationHelper.StagedAll staged) {
      for (TomeDungeonsMapMigrationHelper.StagedDungeon d : staged.dungeons()) {
         if (!CloverMapUpdates.ready(level, d.checkPos())) {
            return false;
         }
      }

      return CloverMapUpdates.ready(level, staged.playerBuild().terrainCheckPos());
   }

   public static void cleanup(ServerLevel level, TomeDungeonsMapMigrationHelper.StagedAll staged) {
      TomeDungeonsMapMigrationHelper.StagedPlayerBuild pb = staged.playerBuild();
      level.setBlock(pb.protectedPlayerPos(), pb.protectedOrigAfter(), 3);
      level.setBlock(pb.untrackedPlayerPos(), pb.untrackedOrigAfter(), 3);
      LevelChunk ramp = level.getChunkSource().getChunkNow(pb.chunk().x(), pb.chunk().z());
      if (ramp != null) {
         ramp.setData(MapChunkState.EDITS, new BitSet());
         ramp.setData(MapChunkState.CONFLICTS, new BitSet());
         ramp.markUnsaved();
      }

      level.setChunkForced(pb.chunk().x(), pb.chunk().z(), false);

      for (TomeDungeonsMapMigrationHelper.StagedDungeon d : staged.dungeons()) {
         level.setChunkForced(d.chunk().x(), d.chunk().z(), false);
      }
   }

   public record StagedAll(List<TomeDungeonsMapMigrationHelper.StagedDungeon> dungeons, TomeDungeonsMapMigrationHelper.StagedPlayerBuild playerBuild) {
   }

   public record StagedDungeon(String label, ChunkPos chunk, BlockPos checkPos, BlockState expectedAfter) {
   }

   public record StagedPlayerBuild(
      ChunkPos chunk,
      BlockPos terrainCheckPos,
      BlockState terrainExpectedAfter,
      BlockPos protectedPlayerPos,
      BlockState protectedOrigAfter,
      BlockPos untrackedPlayerPos,
      BlockState untrackedOrigAfter
   ) {
   }
}
