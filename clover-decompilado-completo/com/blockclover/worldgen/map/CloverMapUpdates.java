package com.blockclover.worldgen.map;

import com.blockclover.BlockClover;
import com.blockclover.config.CloverServerConfig;
import com.blockclover.registry.CloverWideDoorBlock;
import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageChunkGenerator;
import com.blockclover.worldgen.HageEasternUpgrade;
import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.HageWorldgen;
import com.blockclover.worldgen.LegacyMapCompatibility;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.Map.Entry;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Util;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.level.BlockEvent.BlockToolModificationEvent;
import net.neoforged.neoforge.event.level.BlockEvent.EntityMultiPlaceEvent;
import net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent;
import net.neoforged.neoforge.event.level.ChunkEvent.Load;
import net.neoforged.neoforge.event.level.ChunkEvent.Unload;
import net.neoforged.neoforge.event.level.ChunkWatchEvent.UnWatch;
import net.neoforged.neoforge.event.level.ChunkWatchEvent.Watch;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;

public final class CloverMapUpdates {
   static final int CELL_LIMIT = 128;
   static final long SLICE_NANOS = 1000000L;
   private static final long FINISH_RESERVE_NANOS = 200000L;
   private static volatile CompletableFuture<MapManifest> manifest;
   private static final Map<ServerLevel, CloverMapUpdates.Queue> WORLDS = new HashMap<>();

   private CloverMapUpdates() {
   }

   public static void register(IEventBus modBus) {
      MapChunkState.register();
      modBus.addListener(FMLCommonSetupEvent.class, event -> manifest = CompletableFuture.supplyAsync(MapManifest::load).whenComplete((index, error) -> {
         if (error != null) {
            BlockClover.LOGGER.error("Hage map updates disabled: invalid release manifest", error);
         }
      }));
      IEventBus bus = NeoForge.EVENT_BUS;
      bus.addListener(Load.class, event -> {
         if (event.getLevel() instanceof ServerLevel level && isHage(level)) {
            enqueue(level, (LevelChunk)event.getChunk());
         }
      });
      bus.addListener(Unload.class, event -> {
         if (event.getLevel() instanceof ServerLevel level) {
            CloverMapUpdates.Queue queue = WORLDS.get(level);
            long key = ((LevelChunk)event.getChunk()).getPos().pack();
            if (queue != null) {
               CloverMapUpdates.Task task = queue.tasks.get(key);
               if (task != null) {
                  flushViewUpdates(task);
               }

               queue.remove(key);
               queue.failed.remove(key);
            }
         }
      });
      bus.addListener(Watch.class, event -> {
         CloverMapUpdates.Queue q = WORLDS.get(event.getLevel());
         long key = event.getPos().pack();
         if (q != null && q.tasks.containsKey(key)) {
            q.tasks.get(key).watchers++;
            if (q.ordinary.remove(key)) {
               q.nearby.add(key);
            }
         }
      });
      bus.addListener(UnWatch.class, event -> {
         CloverMapUpdates.Queue q = WORLDS.get(event.getLevel());
         long key = event.getPos().pack();
         CloverMapUpdates.Task task = q == null ? null : q.tasks.get(key);
         if (task != null && task.watchers > 0 && --task.watchers == 0 && q.nearby.remove(key)) {
            q.ordinary.add(key);
         }
      });
      bus.addListener(EventPriority.HIGHEST, false, Pre.class, event -> {
         CloverMapUpdates.Queue queue = WORLDS.get(event.getServer().getLevel(HageWorld.LEVEL));
         if (queue != null) {
            queue.tickStarted = System.nanoTime();
         }
      });
      bus.addListener(EventPriority.LOW, false, Post.class, event -> {
         ServerLevel level = event.getServer().getLevel(HageWorld.LEVEL);
         CloverMapUpdates.Queue queue = WORLDS.get(level);
         if (queue != null && !queue.tasks.isEmpty() && !paused(level) && queue.tickStarted != 0L) {
            ServerTickRateManager tickRate = event.getServer().tickRateManager();
            if (event.hasTime() || tickRate.isSprinting()) {
               long budget = Math.min(50000000L, tickRate.nanosecondsPerTick());
               long reserve = Math.min(5000000L, budget / 4L);
               long tickDeadline = queue.tickStarted + budget - reserve;
               if (System.nanoTime() < tickDeadline) {
                  tick(level, queue, tickDeadline);
               }
            }
         }
      });
      bus.addListener(ServerStoppedEvent.class, event -> WORLDS.keySet().removeIf(level -> level.getServer() == event.getServer()));
      bus.addListener(EventPriority.LOWEST, false, BreakBlockEvent.class, event -> protect(event.getLevel(), event.getPos()));
      bus.addListener(EventPriority.LOWEST, false, EntityPlaceEvent.class, event -> {
         if (event.getEntity() instanceof ServerPlayer) {
            if (event instanceof EntityMultiPlaceEvent multi) {
               for (BlockSnapshot snapshot : multi.getReplacedBlockSnapshots()) {
                  protect(event.getLevel(), snapshot.getPos());
               }
            } else {
               protect(event.getLevel(), event.getPos());
            }
         }
      });
      bus.addListener(EventPriority.LOWEST, false, BlockToolModificationEvent.class, event -> {
         if (!event.isSimulated() && event.getPlayer() instanceof ServerPlayer && event.getFinalState() != null) {
            protect(event.getLevel(), event.getPos());
         }
      });
   }

   private static void protect(LevelAccessor world, BlockPos pos) {
      if (world instanceof ServerLevel level && isHage(level)) {
         LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
         if (chunk != null) {
            MapChunkState.protect(chunk, pos);
         }
      }
   }

   public static void recognizeFormerVoid(CompoundTag tag) {
      if (HageEasternUpgrade.witnessedVoid(tag)) {
         HageBaked baked = HageWorldgen.baked().getNow(null);
         if (baked == null || baked.continent.travel().anyPlayableChunk(tag.getIntOr("xPos", 0), tag.getIntOr("zPos", 0))) {
            CompoundTag witness = new CompoundTag();
            witness.putString("target", "pending");
            CompoundTag attachments = new CompoundTag();
            attachments.put("blockclover:map_former_void", witness);
            tag.put("neoforge:attachments", attachments);
         }
      }
   }

   public static void markGenerated(ChunkAccess chunk) {
      if (manifest == null) {
         chunk.setData(MapChunkState.REVISION, "unknown-generated-release");
      } else {
         MapManifest index;
         try {
            index = manifest.join();
         } catch (CompletionException var4) {
            chunk.setData(MapChunkState.REVISION, "unknown-generated-release");
            return;
         }

         for (MapManifest.Entry entry : index.chunks.getOrDefault(chunk.getPos().pack(), List.of())) {
            markLegacy(chunk, entry.release().marker());
            markLegacy(chunk, entry.release().furniture());
         }

         chunk.setData(MapChunkState.REVISION, index.head);
      }
   }

   private static boolean isHage(ServerLevel level) {
      return level.dimension() == HageWorld.LEVEL
         && level.getChunkSource().getGenerator() instanceof HageChunkGenerator
         && level.getMinY() == 0
         && level.getHeight() >= 656;
   }

   private static boolean paused(ServerLevel level) {
      return Boolean.TRUE.equals(level.getExistingDataOrNull(MapChunkState.PAUSED));
   }

   private static MapManifest index() {
      CompletableFuture<MapManifest> future = manifest;
      return future != null && !future.isCompletedExceptionally() ? future.getNow(null) : null;
   }

   private static boolean current(MapManifest index, ChunkAccess chunk) {
      String revision = MapChunkState.revision(chunk);
      if (chunk.getExistingDataOrNull(MapChunkState.FORMER_VOID) != null) {
         return false;
      } else if (index.head.equals(revision)) {
         return true;
      } else {
         List<MapManifest.Entry> entries = index.chunks.get(chunk.getPos().pack());
         if (entries == null) {
            return true;
         } else {
            Integer version = index.versions.get(revision);
            if (version == null) {
               return false;
            } else if (entries.getLast().release().version() <= version) {
               return true;
            } else {
               for (MapManifest.Entry entry : entries) {
                  MapManifest.Release release = entry.release();
                  if (release.version() > version && (!marked(chunk, release.marker()) || release.furniture() != null && !marked(chunk, release.furniture()))) {
                     return false;
                  }
               }

               return true;
            }
         }
      }
   }

   public static boolean ready(ServerLevel level, BlockPos pos) {
      if (!isHage(level)) {
         return true;
      } else {
         MapManifest index = index();
         if (index == null) {
            return false;
         } else {
            long key = ChunkPos.pack(pos.getX() >> 4, pos.getZ() >> 4);
            CloverMapUpdates.Queue queue = WORLDS.get(level);
            if (index.chunks.containsKey(key) || queue != null && (queue.tasks.containsKey(key) || queue.failed.containsKey(key))) {
               LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
               return chunk != null && current(index, chunk);
            } else {
               return true;
            }
         }
      }
   }

   public static boolean siteAvailable(ServerLevel level, BlockPos pos) {
      if (ready(level, pos)) {
         return true;
      } else {
         ChunkPos cp = ChunkPos.containing(pos);
         if (level.getChunkSource().getChunkNow(cp.x(), cp.z()) == null) {
            return false;
         } else {
            CloverMapUpdates.Queue q = WORLDS.get(level);
            if ((manifest == null || !manifest.isCompletedExceptionally()) && !paused(level) && (q == null || !q.failed.containsKey(cp.pack()))) {
               CloverMapUpdates.Task task = q == null ? null : q.tasks.get(cp.pack());
               if (task == null) {
                  return false;
               } else {
                  if (task.siteCheckTick != level.getGameTime()) {
                     task.siteOccupied = occupied(level, cp);
                     task.siteCheckTick = level.getGameTime();
                  }

                  return task.siteOccupied;
               }
            } else {
               return true;
            }
         }
      }
   }

   private static void enqueue(ServerLevel level, LevelChunk chunk) {
      if (manifest == null || !manifest.isCompletedExceptionally()) {
         MapManifest index = index();
         if (index != null && current(index, chunk)) {
            if (MapChunkState.revision(chunk).isEmpty()
               && index.chunks.containsKey(chunk.getPos().pack())
               && LegacyMapCompatibility.blockReason(index.importedMarkers, chunk) == null) {
               chunk.setData(MapChunkState.REVISION, index.head);
               chunk.markUnsaved();
            }
         } else {
            CloverMapUpdates.Queue queue = WORLDS.computeIfAbsent(level, ignored -> new CloverMapUpdates.Queue());
            long key = chunk.getPos().pack();
            if (queue.tasks.putIfAbsent(key, new CloverMapUpdates.Task(chunk)) == null) {
               queue.ordinary.add(key);
            }
         }
      }
   }

   private static void tick(ServerLevel level, CloverMapUpdates.Queue queue, long tickDeadline) {
      MapManifest index = index();
      if (index != null) {
         long start = System.nanoTime();
         long sliceDeadline = Math.min(start + 1000000L - 200000L, tickDeadline);
         queue.wake(level.getGameTime());
         String lastPhase = "idle";
         Set<Long> visited = null;
         boolean ranAny = false;

         for (int step = 0; step < 8 && (step == 0 || System.nanoTime() < sliceDeadline); step++) {
            LinkedHashSet<Long> lane = queue.nearby.isEmpty() || !queue.ordinary.isEmpty() && (level.getGameTime() + step & 3L) == 0L
               ? queue.ordinary
               : queue.nearby;
            if (!queue.active.isEmpty() && (queue.reading >= 4 || lane.isEmpty() || (level.getGameTime() + step & 1L) == 0L)) {
               lane = queue.active;
            }

            if (lane.isEmpty()) {
               break;
            }

            long key = lane.getFirst();
            if (visited != null && !visited.add(key)) {
               break;
            }

            lane.removeFirst();
            CloverMapUpdates.Task task = queue.tasks.get(key);
            task.didWork = false;
            boolean pending = true;

            try {
               pending = advance(level, queue, task, index, sliceDeadline);
            } catch (RuntimeException var19) {
               BlockClover.LOGGER
                  .error("Held map update at {}. See /clover map status. Resume with apply after correcting the cause.", task.chunk.getPos(), var19);
               queue.failed.put(key, var19.toString());
               pending = false;
            }

            ranAny = true;
            lastPhase = task.phase;
            if (!pending) {
               flushViewUpdates(task);
               queue.remove(key);
            } else if (task.retryAt > level.getGameTime()) {
               queue.deferred.computeIfAbsent(task.retryAt, ignored -> new LinkedHashSet<>()).add(key);
            } else if (task.preparation != null) {
               queue.active.add(key);
            } else if (task.watchers > 0) {
               queue.nearby.add(key);
            } else {
               queue.ordinary.add(key);
            }

            if (task.didWork) {
               break;
            }

            if (visited == null) {
               visited = new HashSet<>(8);
               visited.add(key);
            }
         }

         if (ranAny) {
            queue.lastNanos = System.nanoTime() - start;
            queue.lastTick = level.getGameTime();
            queue.lastPhase = lastPhase;
            if (queue.lastNanos > queue.maxNanos) {
               queue.maxNanos = queue.lastNanos;
               queue.maxSliceTick = queue.lastTick;
               queue.maxPhase = lastPhase;
            }

            queue.slices++;
         }
      }
   }

   private static boolean advance(ServerLevel level, CloverMapUpdates.Queue queue, CloverMapUpdates.Task task, MapManifest index, long deadline) {
      LevelChunk chunk = task.chunk;
      task.phase = "receipt";
      if (task.entry == null) {
         if (current(index, chunk)) {
            flushViewUpdates(task);
            return false;
         }

         String revision = MapChunkState.revision(chunk);
         Integer version = index.versions.get(revision);
         if (version == null) {
            return hold(queue, chunk, "Unrecognized saved release " + revision);
         }

         String voidTarget = (String)chunk.getExistingDataOrNull(MapChunkState.FORMER_VOID);
         if (voidTarget != null) {
            if (HageWorldgen.baked().isCompletedExceptionally()) {
               return hold(queue, chunk, "Hage world data failed to load");
            }

            HageBaked baked = HageWorldgen.baked().getNow(null);
            if (baked == null) {
               task.retryAt = level.getGameTime() + 5L;
               return true;
            }

            if ("pending".equals(voidTarget)) {
               if (!baked.continent.travel().anyPlayableChunk(chunk.getPos().x(), chunk.getPos().z())) {
                  chunk.removeData(MapChunkState.FORMER_VOID);
                  chunk.markUnsaved();
                  return !current(index, chunk);
               }

               voidTarget = index.head;
               chunk.setData(MapChunkState.FORMER_VOID, voidTarget);
            }

            Integer targetVersion = index.versions.get(voidTarget);
            if (targetVersion == null || targetVersion == 0) {
               return hold(queue, chunk, "Unrecognized former-void target " + voidTarget);
            }

            MapManifest.Release target = new MapManifest.Release(targetVersion, voidTarget, null, null);
            task.entry = new MapManifest.Entry(target, "", chunk.getPos().x(), chunk.getPos().z());
         } else {
            if (HageWorldgen.baked().isCompletedExceptionally()) {
               return hold(queue, chunk, "Hage world data failed to load");
            }

            if (!HageWorldgen.baked().isDone()) {
               task.retryAt = level.getGameTime() + 5L;
               return true;
            }

            if (version == 0) {
               String reason = LegacyMapCompatibility.blockReason(index.importedMarkers, chunk);
               if (reason != null) {
                  return hold(queue, chunk, reason);
               }
            }

            for (MapManifest.Entry entry : index.chunks.get(chunk.getPos().pack())) {
               MapManifest.Release release = entry.release();
               if (release.version() > version) {
                  task.entry = entry;
                  if (!marked(chunk, release.marker()) || release.furniture() != null && !marked(chunk, release.furniture())) {
                     break;
                  }

                  finish(task, false);
               }
            }
         }

         if (task.entry == null) {
            flushViewUpdates(task);
            return false;
         }

         Integer cursor = (Integer)chunk.getExistingDataOrNull(MapChunkState.CURSOR);
         if (cursor != null) {
            task.run = cursor >>> 10;
            task.offset = cursor & 1023;
            task.changedTerrain = cursor != 0;
         }

         Integer biomeCursor = (Integer)chunk.getExistingDataOrNull(MapChunkState.BIOME_CURSOR);
         task.changedBiomes = biomeCursor != null && biomeCursor > 0;
         task.changedTerrain = task.changedTerrain | task.changedBiomes;
      }

      task.phase = "prepare";
      if (task.preparation == null) {
         if (queue.reading >= 4) {
            return true;
         } else if (!task.waitForVacancy || !occupied(level, chunk.getPos()) && (!task.entry.blob().isEmpty() || !formerVoidOccupied(level, chunk))) {
            MapManifest.Entry entryx = task.entry;
            task.preparation = CompletableFuture.supplyAsync(
               () -> entry.blob().isEmpty() ? MapFormerVoid.prepare(index, entry) : MapManifest.read(entry), Util.backgroundExecutor()
            );
            queue.reading++;
            return true;
         } else {
            task.retryAt = level.getGameTime() + 20L;
            return true;
         }
      } else if (!task.preparation.isDone()) {
         return true;
      } else {
         MapManifest.Patch patch = task.preparation.join();
         boolean terrainDone = marked(chunk, task.entry.release().marker());
         boolean furnitureDone = marked(chunk, task.entry.release().furniture());
         if (patch.footprints() != null || patch.biomes() != null && !terrainDone || patch.terrain() && !terrainDone || patch.furniture() && !furnitureDone) {
            task.phase = "occupancy";
            List<MapManifest.Run> runs = patch.runs();
            if (task.run > runs.size()) {
               throw new IllegalStateException("Invalid saved map cursor");
            } else if (!occupied(level, chunk.getPos()) && (!task.entry.blob().isEmpty() || !formerVoidOccupied(level, chunk))) {
               task.phase = "backup";
               if (CloverServerConfig.mapUpdateBackup()) {
                  if (task.backup == null) {
                     task.backup = MapChunkBackup.save(level, chunk.getPos(), task.entry.release().hash());
                  }

                  if (!task.backup.isDone()) {
                     return true;
                  }

                  task.backup.join();
               }

               if (queue.announced.add(task.entry.release().hash())) {
                  MapManifest.Release release = task.entry.release();
                  ChunkPos cp = chunk.getPos();
                  Util.ioPool()
                     .execute(
                        () -> BlockClover.LOGGER
                           .info("Applying Hage map release {} ({}) to explored terrain, beginning at {}", new Object[]{release.version(), release.hash(), cp})
                     );
               }

               if (!terrainDone && patch.biomes() != null) {
                  task.phase = "biomes";
                  Integer cursor = (Integer)chunk.getExistingDataOrNull(MapChunkState.BIOME_CURSOR);
                  int section = cursor == null ? 0 : cursor;
                  if (section < chunk.getSectionsCount()) {
                     task.didWork = true;
                     int changed = patch.biomes().applySection(level, chunk, section);
                     task.changedTerrain |= changed > 0;
                     task.changedBiomes |= changed > 0;
                     queue.biomeChanges += changed;
                     queue.maxCells = Math.max(64, queue.maxCells);
                     return true;
                  }
               }

               task.phase = "room inspection";
               int inspected = inspectRooms(queue, task, patch.footprints(), deadline);
               if (inspected > 0) {
                  task.didWork = true;
               }

               if (patch.footprints() != null && !Boolean.TRUE.equals(chunk.getExistingDataOrNull(MapChunkState.ROOMS_INSPECTED))) {
                  return true;
               } else {
                  task.phase = "block edits";
                  int ranBefore = task.run;
                  int offsetBefore = task.offset;
                  applyRuns(level, queue, task, patch, terrainDone, furnitureDone, inspected, deadline);
                  if (task.run != ranBefore || task.offset != offsetBefore) {
                     task.didWork = true;
                  }

                  if (task.run < runs.size()) {
                     return true;
                  } else if (task.didWork && (task.changedTerrain || task.changedBiomes) && System.nanoTime() >= deadline) {
                     return true;
                  } else {
                     task.phase = "finish";
                     task.didWork = true;
                     BitSet conflicts = (BitSet)chunk.getExistingDataOrNull(MapChunkState.CONFLICTS);
                     if (conflicts != null) {
                        int versionx = task.entry.release().version();
                        ChunkPos cp = chunk.getPos();
                        int conflictCount = conflicts.cardinality();
                        List<String> examples = conflictPositions(conflicts, cp);
                        Util.ioPool()
                           .execute(
                              () -> BlockClover.LOGGER
                                 .info("Hage map kept {} conflict cells in {} at release {}. Examples: {}", new Object[]{conflictCount, cp, version, examples})
                           );
                     }

                     releasePreparation(queue, task);
                     boolean more = !currentAfter(index, chunk, task.entry.release().hash());
                     finish(task, !more);
                     return more;
                  }
               }
            } else {
               releasePreparation(queue, task);
               task.waitForVacancy = true;
               if (!Boolean.TRUE.equals(chunk.getExistingDataOrNull(MapChunkState.ROOMS_INSPECTED))) {
                  task.box = task.boxCell = 0;
                  task.priorConflicts = null;
                  task.pendingRoomConflicts = null;
               }

               task.retryAt = level.getGameTime() + 20L;
               return true;
            }
         } else {
            releasePreparation(queue, task);
            boolean more = !currentAfter(index, chunk, task.entry.release().hash());
            finish(task, !more);
            return more;
         }
      }
   }

   private static void releasePreparation(CloverMapUpdates.Queue queue, CloverMapUpdates.Task task) {
      if (task.preparation != null) {
         task.preparation = null;
         queue.reading--;
      }
   }

   private static boolean currentAfter(MapManifest index, LevelChunk chunk, String finishedHash) {
      if (index.head.equals(finishedHash)) {
         return true;
      } else {
         List<MapManifest.Entry> entries = index.chunks.get(chunk.getPos().pack());
         if (entries == null) {
            return true;
         } else {
            Integer version = index.versions.get(finishedHash);
            if (version == null) {
               return false;
            } else if (entries.getLast().release().version() <= version) {
               return true;
            } else {
               for (MapManifest.Entry entry : entries) {
                  MapManifest.Release release = entry.release();
                  if (release.version() > version && (!marked(chunk, release.marker()) || release.furniture() != null && !marked(chunk, release.furniture()))) {
                     return false;
                  }
               }

               return true;
            }
         }
      }
   }

   private static boolean withinBudget(int count, long deadline) {
      return count < 128 && System.nanoTime() < deadline;
   }

   private static List<String> conflictPositions(BitSet conflicts, ChunkPos chunk) {
      return conflicts.stream()
         .limit(6L)
         .mapToObj(bit -> new BlockPos(chunk.getMinBlockX() + (bit & 15), bit >> 8, chunk.getMinBlockZ() + (bit >> 4 & 15)).toShortString())
         .toList();
   }

   private static int inspectRooms(CloverMapUpdates.Queue queue, CloverMapUpdates.Task task, MapFootprints footprints, long deadline) {
      if (footprints == null) {
         return 0;
      } else {
         LevelChunk chunk = task.chunk;
         if (Boolean.TRUE.equals(chunk.getExistingDataOrNull(MapChunkState.ROOMS_INSPECTED))) {
            return 0;
         } else {
            BitSet edits = (BitSet)chunk.getExistingDataOrNull(MapChunkState.EDITS);
            if (edits != task.observedEdits) {
               task.box = task.boxCell = 0;
               task.observedEdits = edits;
               task.priorConflicts = null;
               task.pendingRoomConflicts = null;
            }

            if (task.box == 0 && task.boxCell == 0 && task.priorConflicts == null) {
               BitSet existing = (BitSet)chunk.getExistingDataOrNull(MapChunkState.CONFLICTS);
               task.priorConflicts = existing == null ? new BitSet() : (BitSet)existing.clone();
               task.pendingRoomConflicts = new BitSet();
            }

            int cursor = task.run << 10 | task.offset;

            int count;
            for (count = 0; task.box < footprints.boxes.length && withinBudget(count, deadline); count++) {
               MapFootprints.Box box = footprints.boxes[task.box];
               if (footprints.changedByPlayer(chunk, box.at(task.boxCell), cursor, task.priorConflicts)) {
                  task.pendingRoomConflicts.or(box.cells());
                  task.boxCell = box.size();
               } else {
                  task.boxCell++;
               }

               if (task.boxCell == box.size()) {
                  task.box++;
                  task.boxCell = 0;
               }
            }

            if (task.box >= footprints.boxes.length) {
               if (task.pendingRoomConflicts != null && !task.pendingRoomConflicts.isEmpty()) {
                  BitSet conflicts = (BitSet)chunk.getExistingDataOrNull(MapChunkState.CONFLICTS);
                  BitSet protectedRooms = conflicts == null ? new BitSet() : (BitSet)conflicts.clone();
                  protectedRooms.or(task.pendingRoomConflicts);
                  queue.conflicts = queue.conflicts + (protectedRooms.cardinality() - (conflicts == null ? 0 : conflicts.cardinality()));
                  chunk.setData(MapChunkState.CONFLICTS, protectedRooms);
               }

               chunk.setData(MapChunkState.ROOMS_INSPECTED, true);
               chunk.markUnsaved();
               task.priorConflicts = null;
               task.pendingRoomConflicts = null;
            }

            queue.maxCells = Math.max(queue.maxCells, count);
            return count;
         }
      }
   }

   private static void applyRuns(
      ServerLevel level,
      CloverMapUpdates.Queue queue,
      CloverMapUpdates.Task task,
      MapManifest.Patch patch,
      boolean terrainDone,
      boolean furnitureDone,
      int count,
      long deadline
   ) {
      List<MapManifest.Run> runs = patch.runs();
      LevelChunk chunk = task.chunk;
      BitSet original = (BitSet)chunk.getExistingDataOrNull(MapChunkState.CONFLICTS);
      BitSet conflicts = original;
      int previous = task.run << 10 | task.offset;
      List<BlockAttachedEntity> attached = null;

      try {
         while (task.run < runs.size() && withinBudget(count, deadline)) {
            MapManifest.Run row = runs.get(task.run);
            boolean late = row.late() || row.before().hasBlockEntity() || row.after().hasBlockEntity();
            count++;
            if (late ? !furnitureDone : !terrainDone) {
               int y = row.low() + task.offset;
               if (y > row.high()) {
                  throw new IllegalStateException("Map cursor outside official run");
               }

               BlockPos pos = new BlockPos(chunk.getPos().getMinBlockX() + row.x(), y, chunk.getPos().getMinBlockZ() + row.z());
               int bit = MapChunkState.index(pos);
               if (row.before() != row.after() && (conflicts == null || !conflicts.get(bit))) {
                  BlockState actual = chunk.getBlockState(pos);
                  if (!actual.isAir() && (row.after().isAir() || !row.after().isCollisionShapeFullBlock(chunk, pos)) && attached == null) {
                     attached = chunkAttachedEntities(level, chunk);
                  }

                  if (!eligible(level, chunk, pos, actual, row, patch, conflicts, attached)) {
                     if (original == conflicts) {
                        conflicts = original == null ? new BitSet() : (BitSet)original.clone();
                     }

                     conflicts.set(bit);
                     queue.conflicts++;
                  } else if (actual != row.after() && (!actual.isAir() || !row.after().isAir())) {
                     write(level, chunk, pos, row);
                     queue.changed++;
                     task.changedTerrain = true;
                  }
               }

               if (y == row.high()) {
                  task.run++;
                  task.offset = 0;
               } else {
                  task.offset++;
               }
            } else {
               task.run++;
               task.offset = 0;
            }
         }
      } finally {
         if (conflicts != original) {
            chunk.setData(MapChunkState.CONFLICTS, conflicts);
            chunk.markUnsaved();
         }

         int cursor = task.run << 10 | task.offset;
         if (cursor != previous) {
            chunk.setData(MapChunkState.CURSOR, cursor);
            chunk.markUnsaved();
         }

         queue.maxCells = Math.max(queue.maxCells, count);
      }
   }

   private static void write(ServerLevel level, LevelChunk chunk, BlockPos pos, MapManifest.Run row) {
      if (chunk.setBlockState(pos, row.after(), 816) == null) {
         throw new IllegalStateException("Map write failed at " + pos);
      } else {
         if (row.after().hasBlockEntity()) {
            BlockEntity official = HageBaked.blockEntity(pos, row.after());
            if (official instanceof ChiseledBookShelfBlockEntity || official instanceof LecternBlockEntity) {
               chunk.removeBlockEntity(pos);
               chunk.addAndRegisterBlockEntity(official);
            }
         }

         level.updatePOIOnBlockStateChange(pos, row.before(), row.after());
         level.getPathTypeCache().invalidate(pos);
         level.getChunkSource().blockChanged(pos);
      }
   }

   private static boolean hold(CloverMapUpdates.Queue queue, LevelChunk chunk, String reason) {
      long key = chunk.getPos().pack();
      queue.failed.put(key, reason);
      if (!reason.equals(queue.reported.put(key, reason))) {
         BlockClover.LOGGER.warn("Holding Hage terrain at {}: {}", chunk.getPos(), reason);
         if (queue.reported.size() > 1024) {
            queue.reported.pollFirstEntry();
         }
      }

      return false;
   }

   private static boolean marked(ChunkAccess chunk, AttachmentType<?> marker) {
      return marker != null && Boolean.TRUE.equals(chunk.getExistingDataOrNull(marker));
   }

   private static void finish(CloverMapUpdates.Task task, boolean flushViews) {
      if (task.entry.blob().isEmpty()) {
         LegacyMapCompatibility.markPhysicalGeneration(HageWorldgen.baked().getNow(null), task.chunk);
         task.chunk.removeData(MapChunkState.FORMER_VOID);
      }

      task.chunk.setData(MapChunkState.REVISION, task.entry.release().hash());
      markLegacy(task.chunk, task.entry.release().marker());
      markLegacy(task.chunk, task.entry.release().furniture());
      task.chunk.removeData(MapChunkState.CURSOR);
      task.chunk.removeData(MapChunkState.BIOME_CURSOR);
      task.chunk.removeData(MapChunkState.ROOMS_INSPECTED);
      task.chunk.markUnsaved();
      task.run = task.offset = 0;
      task.entry = null;
      task.preparation = null;
      task.backup = null;
      task.waitForVacancy = false;
      task.box = task.boxCell = 0;
      task.observedEdits = null;
      task.priorConflicts = null;
      task.pendingRoomConflicts = null;
      if (flushViews) {
         flushViewUpdates(task);
      }
   }

   private static void flushViewUpdates(CloverMapUpdates.Task task) {
      if (task.changedTerrain) {
         HageWorldgen.refreshDistantTerrain(task.chunk);
         task.changedTerrain = false;
      }

      if (task.changedBiomes && task.chunk.getLevel() instanceof ServerLevel level) {
         level.getChunkSource().chunkMap.resendBiomesForChunks(List.of(task.chunk));
         task.changedBiomes = false;
      }
   }

   private static void markLegacy(ChunkAccess chunk, AttachmentType<?> marker) {
      if (marker != null && !marked(chunk, marker)) {
         chunk.setData(marker, true);
      }
   }

   private static boolean formerVoidOccupied(ServerLevel level, LevelChunk chunk) {
      ChunkPos pos = chunk.getPos();
      if (!level.areEntitiesLoaded(pos.pack())) {
         return true;
      } else {
         boolean started = chunk.getExistingDataOrNull(MapChunkState.CURSOR) != null || chunk.getExistingDataOrNull(MapChunkState.BIOME_CURSOR) != null;
         ArrayList<Entity> found = new ArrayList<>(1);
         AABB bounds = new AABB(pos.getMinBlockX(), level.getMinY(), pos.getMinBlockZ(), pos.getMinBlockX() + 16, level.getMaxY() + 1, pos.getMinBlockZ() + 16);
         level.getEntities(
            EntityTypeTest.forClass(Entity.class),
            bounds,
            entity -> !(started && entity instanceof Mob mob) || mob.isPersistenceRequired() || mob.hasCustomName(),
            found,
            1
         );
         return !found.isEmpty();
      }
   }

   private static boolean occupied(ServerLevel level, ChunkPos chunk) {
      double minX = chunk.getMinBlockX() - 24;
      double maxX = chunk.getMinBlockX() + 40;
      double minZ = chunk.getMinBlockZ() - 24;
      double maxZ = chunk.getMinBlockZ() + 40;

      for (ServerPlayer player : level.players()) {
         double px = player.getX();
         double pz = player.getZ();
         if (px >= minX && px <= maxX && pz >= minZ && pz <= maxZ) {
            return true;
         }
      }

      return false;
   }

   private static boolean eligible(
      ServerLevel level,
      LevelChunk chunk,
      BlockPos pos,
      BlockState actual,
      MapManifest.Run row,
      MapManifest.Patch patch,
      BitSet conflicts,
      List<BlockAttachedEntity> attached
   ) {
      if (matchesOfficial(actual, row.before()) && !MapChunkState.contains(chunk, MapChunkState.EDITS, pos)) {
         BlockPos below = pos.below();
         BlockPos above = pos.above();
         if (row.support() == null
            || row.support() == chunk.getBlockState(below)
               && (conflicts == null || below.getY() < 0 || !conflicts.get(MapChunkState.index(below)))
               && !MapChunkState.contains(chunk, MapChunkState.EDITS, below)) {
            if (row.cap() == null
               || row.cap() == chunk.getBlockState(above)
                  && (conflicts == null || !conflicts.get(MapChunkState.index(above)))
                  && !MapChunkState.contains(chunk, MapChunkState.EDITS, above)) {
               if (actual.isAir() && !row.after().isAir() && below.getY() >= 0) {
                  BlockState belowState = chunk.getBlockState(below);
                  int belowBit = MapChunkState.index(below);
                  BlockState authored = patch.placedFixtures().get(belowBit);
                  boolean authoredHere = authored != null
                     && matchesOfficial(belowState, authored)
                     && !MapChunkState.contains(chunk, MapChunkState.EDITS, below)
                     && (conflicts == null || !conflicts.get(belowBit))
                     && (!belowState.hasBlockEntity() || pristine(chunk, below, belowState));
                  if (!authoredHere && protectedFixture(chunk, below, belowState)) {
                     return false;
                  }
               }

               if (!actual.isAir() && (row.after().isAir() || !row.after().isCollisionShapeFullBlock(chunk, pos))) {
                  if (protectedAbove(chunk, above, patch, conflicts)) {
                     return false;
                  }

                  if (protectedNeighborAttachment(level, chunk, pos, conflicts)) {
                     return false;
                  }

                  if (hasAttachedEntity(attached, pos)) {
                     return false;
                  }
               }

               return !actual.hasBlockEntity() || pristine(chunk, pos, actual);
            } else {
               return false;
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   private static List<BlockAttachedEntity> chunkAttachedEntities(ServerLevel level, LevelChunk chunk) {
      ChunkPos cp = chunk.getPos();
      AABB bounds = new AABB(cp.getMinBlockX() - 4, chunk.getMinY(), cp.getMinBlockZ() - 4, cp.getMinBlockX() + 20, chunk.getMaxY() + 1, cp.getMinBlockZ() + 20);
      List<BlockAttachedEntity> found = level.getEntities(EntityTypeTest.forClass(BlockAttachedEntity.class), bounds, entity -> true);
      return found.isEmpty() ? List.of() : found;
   }

   private static boolean hasAttachedEntity(List<BlockAttachedEntity> attached, BlockPos pos) {
      if (attached != null && !attached.isEmpty()) {
         double x0 = pos.getX();
         double y0 = pos.getY();
         double z0 = pos.getZ();

         for (BlockAttachedEntity entity : attached) {
            if (entity.getBoundingBox().inflate(0.1).intersects(x0, y0, z0, x0 + 1.0, y0 + 1.0, z0 + 1.0)) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   private static boolean officialTarget(LevelChunk chunk, BlockPos pos, BlockState state, MapManifest.Patch patch) {
      BlockState expected = patch.expectedBefore(MapChunkState.index(pos));
      return expected != null && matchesOfficial(state, expected) && (!state.hasBlockEntity() || pristine(chunk, pos, state));
   }

   private static boolean protectedAbove(LevelChunk chunk, BlockPos above, MapManifest.Patch patch, BitSet conflicts) {
      if (above.getY() > chunk.getMaxY()) {
         return false;
      } else {
         int bit = MapChunkState.index(above);
         if (!MapChunkState.contains(chunk, MapChunkState.EDITS, above) && (conflicts == null || !conflicts.get(bit))) {
            BlockState state = chunk.getBlockState(above);
            return !protectedFixture(chunk, above, state) && !state.hasBlockEntity() ? false : !officialTarget(chunk, above, state, patch);
         } else {
            return true;
         }
      }
   }

   private static boolean protectedNeighborAttachment(ServerLevel level, LevelChunk chunk, BlockPos pos, BitSet conflicts) {
      for (Direction dir : Direction.values()) {
         if (dir != Direction.UP) {
            BlockPos n = pos.relative(dir);
            if (n.getY() >= chunk.getMinY() && n.getY() <= chunk.getMaxY()) {
               boolean sameChunk = n.getX() >> 4 == chunk.getPos().x() && n.getZ() >> 4 == chunk.getPos().z();
               int bit = MapChunkState.index(n);
               LevelChunk nc = sameChunk ? chunk : level.getChunkSource().getChunkNow(n.getX() >> 4, n.getZ() >> 4);
               if (nc != null) {
                  BlockState ns = nc.getBlockState(n);
                  if (!ns.isAir() && !ns.isCollisionShapeFullBlock(nc, n)) {
                     boolean playerOwned = MapChunkState.contains(nc, MapChunkState.EDITS, n)
                        || MapChunkState.contains(nc, MapChunkState.CONFLICTS, n)
                        || sameChunk && conflicts != null && conflicts.get(bit)
                        || ns.hasBlockEntity() && !pristine(nc, n, ns);
                     if (playerOwned) {
                        return true;
                     }
                  }
               }
            }
         }
      }

      return false;
   }

   static boolean matchesOfficial(BlockState actual, BlockState expected) {
      if (actual == expected) {
         return true;
      } else if (actual.getBlock() != expected.getBlock()) {
         return false;
      } else {
         Block block = actual.getBlock();
         if (block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock) {
            return ((BlockState)actual.setValue(BlockStateProperties.OPEN, (Boolean)expected.getValue(BlockStateProperties.OPEN)))
                  .setValue(BlockStateProperties.POWERED, (Boolean)expected.getValue(BlockStateProperties.POWERED))
               == expected;
         } else if (block instanceof CloverWideDoorBlock) {
            return actual.setValue(BlockStateProperties.OPEN, (Boolean)expected.getValue(BlockStateProperties.OPEN)) == expected;
         } else if (block instanceof LeverBlock || block instanceof ButtonBlock) {
            return actual.setValue(BlockStateProperties.POWERED, (Boolean)expected.getValue(BlockStateProperties.POWERED)) == expected;
         } else if (actual.is(Blocks.FARMLAND)) {
            return actual.setValue(BlockStateProperties.MOISTURE, (Integer)expected.getValue(BlockStateProperties.MOISTURE)) == expected;
         } else {
            return block instanceof LeavesBlock
               ? actual.setValue(BlockStateProperties.DISTANCE, (Integer)expected.getValue(BlockStateProperties.DISTANCE)) == expected
               : false;
         }
      }
   }

   static boolean pristine(LevelChunk chunk, BlockPos pos, BlockState state) {
      BlockEntity existing = chunk.getBlockEntity(pos);
      BlockEntity pristine = HageBaked.blockEntity(pos, state);
      if (existing != null && pristine != null) {
         RegistryAccess registries = chunk.getLevel().registryAccess();
         CompoundTag savedTag = existing.saveWithFullMetadata(registries);
         CompoundTag officialTag = pristine.saveWithFullMetadata(registries);
         if (existing instanceof LecternBlockEntity) {
            savedTag.remove("Page");
            officialTag.remove("Page");
         }

         return savedTag.equals(officialTag);
      } else {
         return false;
      }
   }

   private static boolean protectedFixture(LevelChunk chunk, BlockPos pos, BlockState state) {
      return state.is(BlockTags.BEDS)
         || state.is(BlockTags.CROPS)
         || state.is(Blocks.FARMLAND)
         || state.hasBlockEntity() && (chunk.getBlockEntity(pos) instanceof Container || !pristine(chunk, pos, state));
   }

   public static CloverMapUpdates.Metrics metrics(ServerLevel level) {
      CloverMapUpdates.Queue q = WORLDS.get(level);
      return q == null
         ? new CloverMapUpdates.Metrics(0, 0L, 0L, 0L, 0L, 0, 0, 0L, 0L, -1L, -1L, "idle", "idle")
         : new CloverMapUpdates.Metrics(
            q.tasks.size(),
            q.changed,
            q.conflicts,
            q.maxNanos,
            q.slices,
            q.failed.size(),
            q.maxCells,
            q.biomeChanges,
            q.lastNanos,
            q.lastTick,
            q.maxSliceTick,
            q.maxPhase,
            q.lastPhase
         );
   }

   public static LiteralArgumentBuilder<CommandSourceStack> command() {
      LiteralArgumentBuilder<CommandSourceStack> root = (LiteralArgumentBuilder<CommandSourceStack>)Commands.literal("map")
         .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));

      for (String action : List.of("status", "pause", "apply")) {
         root.then(Commands.literal(action).executes(context -> command((CommandSourceStack)context.getSource(), action)));
      }

      root.then(
         ((LiteralArgumentBuilder)Commands.literal("preview").executes(context -> command((CommandSourceStack)context.getSource(), "preview")))
            .then(
               Commands.argument("chunkX", IntegerArgumentType.integer())
                  .then(
                     Commands.argument("chunkZ", IntegerArgumentType.integer())
                        .executes(
                           context -> preview(
                              (CommandSourceStack)context.getSource(),
                              IntegerArgumentType.getInteger(context, "chunkX"),
                              IntegerArgumentType.getInteger(context, "chunkZ")
                           )
                        )
                  )
            )
      );
      return root;
   }

   private static int preview(CommandSourceStack source, int x, int z) {
      ServerLevel level = source.getServer().getLevel(HageWorld.LEVEL);
      MapManifest index = index();
      if (index != null && level != null && isHage(level)) {
         List<MapManifest.Entry> entries = index.chunks.getOrDefault(ChunkPos.pack(x, z), List.of());
         LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
         if (chunk == null) {
            source.sendSuccess(
               () -> Component.translatable(
                  "blockclover.command.map.unloaded", new Object[]{x, z, entries.stream().map(e -> e.release().version()).toList().toString()}
               ),
               false
            );
            return 1;
         } else {
            int version = index.versions.getOrDefault(MapChunkState.revision(chunk), -1);
            String formerVoid = (String)chunk.getExistingDataOrNull(MapChunkState.FORMER_VOID);
            List<Integer> pending;
            if (version < 0) {
               pending = List.of();
            } else if (formerVoid != null) {
               int targetVersion = index.versions.getOrDefault(formerVoid, index.versions.get(index.head));
               pending = new ArrayList<>();
               pending.add(targetVersion);

               for (MapManifest.Entry e : entries) {
                  MapManifest.Release r = e.release();
                  if (r.version() > targetVersion && (!marked(chunk, r.marker()) || r.furniture() != null && !marked(chunk, r.furniture()))) {
                     pending.add(r.version());
                  }
               }
            } else {
               pending = entries.stream()
                  .map(MapManifest.Entry::release)
                  .filter(rx -> rx.version() > version)
                  .filter(rx -> !marked(chunk, rx.marker()) || rx.furniture() != null && !marked(chunk, rx.furniture()))
                  .map(MapManifest.Release::version)
                  .toList();
            }

            BitSet conflicts = (BitSet)chunk.getExistingDataOrNull(MapChunkState.CONFLICTS);
            source.sendSuccess(
               () -> Component.translatable(
                  "blockclover.command.map.chunk", new Object[]{x, z, version, pending.toString(), conflicts == null ? 0 : conflicts.cardinality()}
               ),
               false
            );
            if (conflicts != null && !conflicts.isEmpty()) {
               source.sendSuccess(
                  () -> Component.translatable("blockclover.command.map.positions", new Object[]{conflictPositions(conflicts, chunk.getPos()).toString()}),
                  false
               );
            }

            CloverMapUpdates.Queue queue = WORLDS.get(level);
            String reason = queue == null ? null : queue.failed.get(ChunkPos.pack(x, z));
            if (reason != null) {
               source.sendSuccess(() -> Component.translatable("blockclover.command.map.held", new Object[]{reason}), false);
            }

            return 1;
         }
      } else {
         source.sendFailure(Component.translatable("blockclover.command.map.unavailable"));
         return 0;
      }
   }

   private static int command(CommandSourceStack source, String action) {
      ServerLevel level = source.getServer().getLevel(HageWorld.LEVEL);
      if (level != null && isHage(level) && index() != null) {
         CloverMapUpdates.Queue queue = WORLDS.computeIfAbsent(level, ignored -> new CloverMapUpdates.Queue());
         if ("apply".equals(action) || "pause".equals(action)) {
            level.setData(MapChunkState.PAUSED, "pause".equals(action));
            BlockClover.LOGGER.info("{} requested Hage map {}. {} loaded chunks in queue.", new Object[]{source.getTextName(), action, queue.tasks.size()});
            if ("apply".equals(action)) {
               for (long key : Set.copyOf(queue.failed.keySet())) {
                  LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(key), ChunkPos.getZ(key));
                  if (chunk != null) {
                     enqueue(level, chunk);
                     if (queue.ordinary.remove(key)) {
                        queue.nearby.add(key);
                     }
                  }
               }

               queue.failed.clear();
            }
         }

         CloverMapUpdates.Metrics m = metrics(level);
         if ("preview".equals(action)) {
            source.sendSuccess(
               () -> Component.translatable(
                  "blockclover.command.map.preview",
                  new Object[]{
                     index().chunks.size(),
                     m.pending(),
                     queue.tasks.keySet().stream().limit(8L).map(keyx -> ChunkPos.unpack(keyx).toString()).toList().toString()
                  }
               ),
               false
            );
         } else {
            source.sendSuccess(
               () -> Component.translatable(
                  "blockclover.command.map.status",
                  new Object[]{
                     index().head.substring(0, 12), paused(level), m.pending(), m.changed(), m.conflicts(), m.failed(), m.maxNanos() / 1000L, m.biomeChanges()
                  }
               ),
               false
            );
         }

         if (!queue.failed.isEmpty()) {
            source.sendSuccess(
               () -> Component.translatable(
                  "blockclover.command.map.held",
                  new Object[]{queue.failed.entrySet().stream().limit(8L).map(e -> ChunkPos.unpack(e.getKey()) + " " + e.getValue()).toList().toString()}
               ),
               false
            );
         }

         return 1;
      } else {
         source.sendFailure(Component.translatable("blockclover.command.map.unavailable"));
         return 0;
      }
   }

   public record Metrics(
      int pending,
      long changed,
      long conflicts,
      long maxNanos,
      long slices,
      int failed,
      int maxCells,
      long biomeChanges,
      long lastNanos,
      long lastTick,
      long maxSliceTick,
      String maxPhase,
      String lastPhase
   ) {
   }

   private static final class Queue {
      final Map<Long, CloverMapUpdates.Task> tasks = new HashMap<>();
      final LinkedHashSet<Long> nearby = new LinkedHashSet<>();
      final LinkedHashSet<Long> ordinary = new LinkedHashSet<>();
      final LinkedHashSet<Long> active = new LinkedHashSet<>();
      final TreeMap<Long, LinkedHashSet<Long>> deferred = new TreeMap<>();
      final Map<Long, String> failed = new HashMap<>();
      final LinkedHashMap<Long, String> reported = new LinkedHashMap<>();
      final Set<String> announced = new HashSet<>();
      int reading;
      int maxCells;
      long changed;
      long conflicts;
      long maxNanos;
      long slices;
      long biomeChanges;
      long lastNanos;
      long lastTick = -1L;
      long maxSliceTick = -1L;
      long tickStarted;
      String maxPhase = "idle";
      String lastPhase = "idle";

      void remove(long key) {
         CloverMapUpdates.Task task = this.tasks.remove(key);
         this.ordinary.remove(key);
         this.nearby.remove(key);
         this.active.remove(key);
         if (task != null && task.retryAt != 0L) {
            LinkedHashSet<Long> group = this.deferred.get(task.retryAt);
            if (group != null && group.remove(key) && group.isEmpty()) {
               this.deferred.remove(task.retryAt);
            }
         }

         if (task != null && task.preparation != null) {
            this.reading--;
         }
      }

      void wake(long now) {
         for (int i = 0; i < 8 && !this.deferred.isEmpty() && this.deferred.firstKey() <= now; i++) {
            Entry<Long, LinkedHashSet<Long>> group = this.deferred.firstEntry();
            long key = group.getValue().removeFirst();
            if (group.getValue().isEmpty()) {
               this.deferred.pollFirstEntry();
            }

            CloverMapUpdates.Task task = this.tasks.get(key);
            task.retryAt = 0L;
            (task.watchers > 0 ? this.nearby : this.ordinary).add(key);
         }
      }
   }

   private static final class Task {
      final LevelChunk chunk;
      MapManifest.Entry entry;
      CompletableFuture<MapManifest.Patch> preparation;
      CompletableFuture<Void> backup;
      boolean waitForVacancy;
      int run;
      int offset;
      int box;
      int boxCell;
      BitSet observedEdits;
      BitSet priorConflicts;
      BitSet pendingRoomConflicts;
      boolean changedTerrain;
      boolean changedBiomes;
      boolean didWork;
      int watchers;
      long siteCheckTick = Long.MIN_VALUE;
      boolean siteOccupied;
      long retryAt;
      String phase = "receipt";

      Task(LevelChunk chunk) {
         this.chunk = chunk;
      }
   }
}
