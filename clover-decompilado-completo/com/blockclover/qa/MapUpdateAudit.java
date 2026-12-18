package com.blockclover.qa;

import com.blockclover.BlockClover;
import com.blockclover.registry.CloverWideDoorBlock;
import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageWorld;
import com.blockclover.worldgen.HageWorldgen;
import com.blockclover.worldgen.map.CloverMapUpdates;
import com.google.gson.GsonBuilder;
import com.mojang.authlib.GameProfile;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Pre;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class MapUpdateAudit {
   private static final Path DIR = Path.of("").toAbsolutePath().normalize();
   private final Map<ChunkPos, List<MapUpdateAudit.Cell>> chunks = new LinkedHashMap<>();
   private final Map<BlockPos, BlockState> initial = new HashMap<>();
   private final Set<BlockPos> protectedOriginals = new HashSet<>();
   private final Map<String, Object> report = new LinkedHashMap<>();
   private final List<String> errors = new ArrayList<>();
   private final List<FakePlayer> population = new ArrayList<>();
   private int tick;
   private int mapCommands;
   private int warm;
   private int measured;
   private long start;
   private long cpuStart;
   private long gcStart;
   private final ThreadMXBean threads = ManagementFactory.getThreadMXBean();
   private final List<GarbageCollectorMXBean> collectors = ManagementFactory.getGarbageCollectorMXBeans();
   private long maximumTick;
   private long maximumTickGameTime;
   private long updaterAtMaximumTick;
   private int maximumTickSample;
   private long maxTickCpuNs;
   private long maxTickGcMillis;
   private long lastKnownMaxSlice;
   private long maxSliceTickWallNs;
   private long maxSliceTickCpuNs;
   private long maxSliceTickGcMs;
   private int over50;
   private final List<Map<String, Object>> slowTicks = new ArrayList<>();
   private int nextChunk;
   private boolean active;
   private boolean staged;
   private int populationWarm;
   private final long[] baselineNanos = new long[60];
   private boolean complete;
   private BlockPos chest;
   private BlockPos sameMaterial;
   private String phase;
   private final long[] tickNanos = new long[3601];
   private long occupiedOriginalHash;
   private BlockPos occupiedAt;

   private MapUpdateAudit() {
   }

   static boolean registerIfRequested() {
      if ((Boolean.getBoolean("blockclover.serverAudit") || "hage_map_update".equals(System.getProperty("blockclover.clientAuditScenario")))
         && DIR.getFileName().toString().startsWith("map-qa-")
         && Files.isRegularFile(DIR.resolve("map-qa-cases.bin"))) {
         MapUpdateAudit audit = new MapUpdateAudit();
         NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, Pre.class, e -> {
            audit.start = System.nanoTime();
            audit.cpuStart = audit.threads.getCurrentThreadCpuTime();
            audit.gcStart = audit.gcMillis();
         });
         NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, Post.class, e -> audit.tick(e.getServer()));
         return true;
      } else {
         return false;
      }
   }

   private long gcMillis() {
      long total = 0L;

      for (GarbageCollectorMXBean collector : this.collectors) {
         total += Math.max(0L, collector.getCollectionTime());
      }

      return total;
   }

   private void readCases() throws Exception {
      try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(DIR.resolve("map-qa-cases.bin"))))) {
         if (in.readInt() != 1297170737) {
            throw new IllegalArgumentException("Invalid QA fixture");
         }

         BlockState[] palette = new BlockState[in.readUnsignedShort()];

         for (int i = 0; i < palette.length; i++) {
            String state = in.readUTF();
            int turn = state.lastIndexOf(64);
            BlockState parsed = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, turn == -1 ? state : state.substring(0, turn), false).blockState();
            palette[i] = turn == -1 ? parsed : parsed.rotate(Rotation.values()[Integer.parseInt(state.substring(turn + 1))]);
         }

         for (int n = in.readUnsignedShort(); n > 0; n--) {
            ChunkPos cp = new ChunkPos(in.readShort(), in.readShort());
            List<MapUpdateAudit.Cell> cells = new ArrayList<>();

            for (int j = in.readInt(); j > 0; j--) {
               int local = in.readUnsignedShort();
               cells.add(
                  new MapUpdateAudit.Cell(
                     new BlockPos(cp.getMinBlockX() + (local >>> 8 & 15), local & 0xFF, cp.getMinBlockZ() + (local >>> 12)),
                     palette[in.readUnsignedShort()],
                     palette[in.readUnsignedShort()]
                  )
               );
            }

            this.chunks.put(cp, cells);
         }
      }
   }

   private void command(MinecraftServer server, String action) {
      this.mapCommands++;
      server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "clover map " + action);
   }

   private void tick(MinecraftServer server) {
      if (!this.complete) {
         try {
            ServerLevel level = server.getLevel(HageWorld.LEVEL);
            if (level == null) {
               throw new IllegalStateException("No Hage dimension");
            }

            if (++this.tick == 1) {
               if (server instanceof DedicatedServer dedicated) {
                  dedicated.setPauseWhenEmptySeconds(0);
               }

               server.getGameRules().set(GameRules.RANDOM_TICK_SPEED, 0, server);
               this.phase = Files.exists(DIR.resolve("map-qa-phase.txt")) ? Files.readString(DIR.resolve("map-qa-phase.txt")).trim() : "update";
               this.readCases();
               if (this.phase.equals("automatic")) {
                  for (ChunkPos cp : this.chunks.keySet()) {
                     level.setChunkForced(cp.x(), cp.z(), true);
                     level.getChunk(cp.x(), cp.z());
                  }

                  this.nextChunk = this.chunks.size();
                  this.seedOrRestore(level);
                  this.staged = this.active = true;
                  return;
               }

               if (!this.phase.equals("resume")) {
                  this.command(server, "pause");
               }

               this.command(server, "preview");
               this.command(server, "status");
            }

            if (this.nextChunk < this.chunks.size()) {
               ChunkPos cp = List.copyOf(this.chunks.keySet()).get(this.nextChunk++);
               level.setChunkForced(cp.x(), cp.z(), true);
               level.getChunk(cp.x(), cp.z());
               return;
            }

            if (!this.staged && ++this.warm < 40) {
               return;
            }

            if (!this.staged) {
               if (this.phase.equals("resume")) {
                  boolean held = CloverMapUpdates.metrics(level).slices() == 0L;
                  this.report.put("pause_survived_restart", held);
                  if (!held) {
                     this.errors.add("Persisted pause released on restart");
                  }
               }

               this.seedOrRestore(level);
               if (server.isDedicatedServer()) {
                  level.getChunk(43, 25);
                  ChunkPos cp = this.chunks.keySet().iterator().next();
                  this.occupiedAt = new BlockPos(cp.getMinBlockX() + 8, 80, cp.getMinBlockZ() + 8);
                  this.occupiedOriginalHash = footprintHash(level, this.chunks.get(cp));

                  for (int i = 0; i < 50; i++) {
                     FakePlayer bot = new FakePlayer(level, new GameProfile(new UUID(0L, 5000L + i), "MapQA" + i));
                     bot.setPos(i == 0 ? this.occupiedAt.getX() : 700 + i % 5, 80.0, i == 0 ? this.occupiedAt.getZ() : 400 + i / 5);
                     level.addNewPlayer(bot);
                     this.population.add(bot);
                  }

                  long count = level.players().stream().filter(this.population::contains).count();
                  if (count != 50L) {
                     throw new IllegalStateException("Registered " + count + " simulated players");
                  }
               }

               this.staged = true;
               return;
            }

            if (!this.active) {
               int sample = ++this.populationWarm - 61;
               if (sample >= 0) {
                  this.baselineNanos[sample] = System.nanoTime() - this.start;
               }

               if (sample < this.baselineNanos.length - 1) {
                  return;
               }

               Arrays.sort(this.baselineNanos);
               this.report.put("paused_population_baseline_ticks", this.baselineNanos.length);
               this.report.put("paused_population_baseline_p95_ns", this.baselineNanos[56]);
               this.report.put("paused_population_baseline_max_ns", this.baselineNanos[59]);
               this.command(server, "apply");
               this.active = true;
               return;
            }

            CloverMapUpdates.Metrics metrics = CloverMapUpdates.metrics(level);
            long duration = System.nanoTime() - this.start;
            long tickCpu = this.threads.getCurrentThreadCpuTime() - this.cpuStart;
            long tickGc = this.gcMillis() - this.gcStart;
            this.tickNanos[this.measured++] = duration;
            if (metrics.maxNanos() > this.lastKnownMaxSlice) {
               this.lastKnownMaxSlice = metrics.maxNanos();
               this.maxSliceTickWallNs = duration;
               this.maxSliceTickCpuNs = tickCpu;
               this.maxSliceTickGcMs = tickGc;
            }

            if (duration > this.maximumTick) {
               this.maximumTick = duration;
               this.maximumTickSample = this.measured;
               this.maxTickGcMillis = tickGc;
               this.maxTickCpuNs = tickCpu;
               this.maximumTickGameTime = level.getGameTime();
               this.updaterAtMaximumTick = metrics.lastTick() == this.maximumTickGameTime ? metrics.lastNanos() : 0L;
            }

            if (duration > 50000000L) {
               this.over50++;
               if (this.slowTicks.size() < 16) {
                  Map<String, Object> entry = new LinkedHashMap<>();
                  entry.put("sample", this.measured);
                  entry.put("game_time", level.getGameTime());
                  entry.put("wall_ns", duration);
                  entry.put("cpu_ns", tickCpu);
                  entry.put("gc_ms", tickGc);
                  boolean ran = metrics.lastTick() == level.getGameTime();
                  entry.put("updater_ns", ran ? metrics.lastNanos() : 0L);
                  entry.put("updater_phase", ran ? metrics.lastPhase() : "yielded");
                  this.slowTicks.add(entry);
               }
            }

            if (metrics.failed() > 0) {
               throw new IllegalStateException("Update reported failed chunks: " + metrics);
            }

            long ready = this.chunks.keySet().stream().filter(p -> CloverMapUpdates.ready(level, new BlockPos(p.getMinBlockX(), 72, p.getMinBlockZ()))).count();
            if (this.measured == 40 && !this.population.isEmpty()) {
               boolean kept = this.occupiedOriginalHash == footprintHash(level, this.chunks.get(ChunkPos.containing(this.occupiedAt)));
               this.report.put("occupied_footprint_unchanged", kept);
               if (!kept) {
                  this.errors.add("Map changed inside a simulated visitor's occupied chunk");
               }

               this.population.getFirst().setPos(700.0, 80.0, 400.0);
            }

            boolean partial = false;
            if (this.phase.equals("interrupt") && this.measured >= 40 && metrics.changed() > 0L && ready < this.chunks.size()) {
               AttachmentType<?> cursor = (AttachmentType<?>)NeoForgeRegistries.ATTACHMENT_TYPES.getValue(Identifier.parse("blockclover:map_cursor"));
               partial = this.chunks
                  .keySet()
                  .stream()
                  .anyMatch(cp -> level.getChunk(cp.x(), cp.z()).getExistingDataOrNull(cursor) instanceof Integer position && position > 0);
            }

            if (partial) {
               this.command(server, "pause");
               this.report.put("interrupted_with_chunks_pending", this.chunks.size() - ready);
               this.finish(server, level);
            } else if (ready == this.chunks.size() && this.measured > (this.population.isEmpty() ? 12 : 42)) {
               if (this.phase.equals("interrupt")) {
                  this.errors.add("No partial update reached");
               }

               if (this.phase.equals("replay") && metrics.changed() != 0L) {
                  this.errors.add("Repeated block writes on restart");
               }

               if (!this.phase.equals("replay") && metrics.changed() == 0L) {
                  this.errors.add("No official cells changed");
               }

               this.verify(level);
               this.finish(server, level);
            } else if (this.measured > 3600) {
               throw new IllegalStateException("Timed out at " + ready + "/" + this.chunks.size() + "; " + metrics);
            }
         } catch (Exception var14) {
            this.errors.add(var14.toString());
            BlockClover.LOGGER.error("Map QA", var14);
            this.finish(server, server.getLevel(HageWorld.LEVEL));
         }
      }
   }

   private void seedOrRestore(ServerLevel level) throws Exception {
      Path path = DIR.resolve("map-qa-original-blocks.bin");
      boolean exists = Files.isRegularFile(path);
      List<MapUpdateAudit.Cell> cells = this.chunks.values().iterator().next();
      List<Block> seeds = List.of(Blocks.DIAMOND_BLOCK, Blocks.CHEST, Blocks.FARMLAND, (Block)Blocks.BED.red());
      List<MapUpdateAudit.Cell> edit = new ArrayList<>();

      for (MapUpdateAudit.Cell c : cells) {
         if (c.before != c.after && !c.before.hasBlockEntity() && !c.after.hasBlockEntity() && !c.before.is(seeds.get(edit.size()))) {
            if (edit.stream().allMatch(other -> other.pos.distSqr(c.pos) > 16.0)) {
               edit.add(c);
            }

            if (edit.size() == 4) {
               break;
            }
         }
      }

      if (edit.size() < 4) {
         throw new IllegalStateException("Fixture lacks four distinct protection cases");
      } else {
         this.chest = edit.get(1).pos;
         if (!exists) {
            for (int i = 0; i < edit.size(); i++) {
               BlockState state = seeds.get(i).defaultBlockState();
               level.getChunkAt(edit.get(i).pos).setBlockState(edit.get(i).pos, state, 816);
            }

            MapUpdateAudit.Cell exact = this.chunks
               .values()
               .stream()
               .flatMap(Collection::stream)
               .filter(
                  cx -> !cx.before.isAir()
                     && cx.before != cx.after
                     && !fixture(level, cx.pos)
                     && !cx.before.hasBlockEntity()
                     && level.getBlockState(cx.pos) == cx.before
                     && edit.stream().allMatch(other -> other.pos.distSqr(cx.pos) > 20.0)
               )
               .findFirst()
               .orElseThrow(() -> new IllegalStateException("Fixture lacks an official material to replace"));
            this.sameMaterial = exact.pos;
            level.getChunkAt(exact.pos).setBlockState(exact.pos, Blocks.AIR.defaultBlockState(), 816);
            BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, exact.pos);
            level.getChunkAt(exact.pos).setBlockState(exact.pos, exact.before, 816);
            FakePlayer builder = new FakePlayer(level, new GameProfile(new UUID(0L, 9051L), "MapQABuilder"));
            EntityPlaceEvent placement = new EntityPlaceEvent(snapshot, level.getBlockState(exact.pos.below()), builder);
            level.getServer().getPlayerList().op(builder.nameAndId());

            try {
               builder.setGameMode(GameType.CREATIVE);
               if (!builder.canUseGameMasterBlocks()) {
                  throw new IllegalStateException("QA builder lacks Hage author permission");
               }

               NeoForge.EVENT_BUS.post(placement);
               if (placement.isCanceled()) {
                  throw new IllegalStateException("Same-material placement was vetoed");
               }
            } finally {
               level.getServer().getPlayerList().deop(builder.nameAndId());
            }

            ChestBlockEntity be = (ChestBlockEntity)level.getBlockEntity(this.chest);
            be.setItem(0, new ItemStack(Items.EMERALD, 19));
            be.setChanged();

            try (DataOutputStream cx = new DataOutputStream(Files.newOutputStream(path))) {
               cx.writeLong(this.sameMaterial.asLong());

               for (List<MapUpdateAudit.Cell> list : this.chunks.values()) {
                  for (MapUpdateAudit.Cell cxx : list) {
                     cx.writeInt(Block.getId(level.getBlockState(cxx.pos)));
                     cx.writeBoolean(
                        cxx.pos.equals(this.sameMaterial)
                           || fixture(level, cxx.pos)
                           || !cxx.before.isAir()
                              && (cxx.after.isAir() || !cxx.after.isCollisionShapeFullBlock(level, cxx.pos))
                              && fixture(level, cxx.pos.above())
                     );
                  }
               }
            }
         }

         Path all = DIR.resolve("map-qa-original-chunks.bin.gz");
         if (!exists) {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(Files.newOutputStream(all))))) {
               for (ChunkPos cp : this.chunks.keySet()) {
                  LevelChunk chunk = level.getChunk(cp.x(), cp.z());

                  for (LevelChunkSection section : chunk.getSections()) {
                     for (int yy = 0; yy < 16; yy++) {
                        for (int z = 0; z < 16; z++) {
                           for (int x = 0; x < 16; x++) {
                              out.writeInt(Block.getId(section.getBlockState(x, yy, z)));
                           }
                        }
                     }
                  }
               }
            }
         }

         try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            this.sameMaterial = BlockPos.of(in.readLong());

            for (List<MapUpdateAudit.Cell> list : this.chunks.values()) {
               for (MapUpdateAudit.Cell cx : list) {
                  this.initial.put(cx.pos, Block.stateById(in.readInt()));
                  if (in.readBoolean()) {
                     this.protectedOriginals.add(cx.pos);
                  }
               }
            }

            if (in.read() != -1) {
               throw new IllegalStateException("Original state count differs");
            }
         }
      }
   }

   private static boolean fixture(ServerLevel level, BlockPos pos) {
      BlockState state = level.getBlockState(pos);
      return state.is(BlockTags.BEDS)
         || state.is(BlockTags.CROPS)
         || state.is(Blocks.FARMLAND)
         || state.hasBlockEntity() && level.getBlockEntity(pos) instanceof Container;
   }

   private static long footprintHash(ServerLevel level, List<MapUpdateAudit.Cell> cells) {
      long sum = 0L;

      for (MapUpdateAudit.Cell cell : cells) {
         sum = sum * 31L + Block.getId(level.getBlockState(cell.pos));
      }

      return sum;
   }

   private static boolean sameArchitecture(BlockState a, BlockState b) {
      if (a == b) {
         return true;
      } else if (a.getBlock() != b.getBlock()) {
         return false;
      } else {
         Block block = a.getBlock();
         if (block instanceof LeavesBlock) {
            return a.setValue(BlockStateProperties.DISTANCE, (Integer)b.getValue(BlockStateProperties.DISTANCE)) == b;
         } else if (block instanceof DoorBlock || block instanceof TrapDoorBlock || block instanceof FenceGateBlock) {
            return ((BlockState)a.setValue(BlockStateProperties.OPEN, (Boolean)b.getValue(BlockStateProperties.OPEN)))
                  .setValue(BlockStateProperties.POWERED, (Boolean)b.getValue(BlockStateProperties.POWERED))
               == b;
         } else if (block instanceof CloverWideDoorBlock) {
            return a.setValue(BlockStateProperties.OPEN, (Boolean)b.getValue(BlockStateProperties.OPEN)) == b;
         } else if (block instanceof LeverBlock || block instanceof ButtonBlock) {
            return a.setValue(BlockStateProperties.POWERED, (Boolean)b.getValue(BlockStateProperties.POWERED)) == b;
         } else {
            return a.is(Blocks.FARMLAND) ? a.setValue(BlockStateProperties.MOISTURE, (Integer)b.getValue(BlockStateProperties.MOISTURE)) == b : false;
         }
      }
   }

   private void verify(ServerLevel level) throws Exception {
      long matches = 0L;
      long preserved = 0L;
      long differences = 0L;
      long pristine = 0L;
      long freshMismatch = 0L;
      List<String> samples = new ArrayList<>();
      List<String> freshSamples = new ArrayList<>();
      HageBaked baked = HageWorldgen.baked().join();
      long untouched = 0L;
      long existingDifference = 0L;
      long earlierRepair = 0L;
      long unexpectedOutside = 0L;
      List<String> outside = new ArrayList<>();
      DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(DIR.resolve("map-qa-original-chunks.bin.gz")))));

      try {
         for (Entry<ChunkPos, List<MapUpdateAudit.Cell>> entry : this.chunks.entrySet()) {
            ChunkPos cp = entry.getKey();
            BlockState[] fresh = new BlockState[(level.getMaxY() + 1) * 256];
            baked.fill(cp.x(), cp.z(), 0, level.getMaxY(), (xx, yx, zx, state) -> fresh[yx * 256 + zx * 16 + xx] = state);
            BitSet targeted = new BitSet(fresh.length);

            for (MapUpdateAudit.Cell c : entry.getValue()) {
               targeted.set(c.pos.getY() * 256 + (c.pos.getZ() & 15) * 16 + (c.pos.getX() & 15));
               BlockState original = this.initial.get(c.pos);
               BlockState actual = level.getBlockState(c.pos);
               BlockState official = fresh[c.pos.getY() * 256 + (c.pos.getZ() & 15) * 16 + (c.pos.getX() & 15)];
               if (official == null) {
                  official = Blocks.AIR.defaultBlockState();
               }

               boolean freshMatch = sameArchitecture(actual, official);
               if (freshMatch) {
                  matches++;
               }

               boolean oldOfficial = sameArchitecture(original, c.before) && !this.protectedOriginals.contains(c.pos);
               if (oldOfficial) {
                  pristine++;
               }

               if (!oldOfficial && actual == original) {
                  preserved++;
               }

               if (oldOfficial && !freshMatch && sameArchitecture(actual, c.after)) {
                  freshMismatch++;
                  if (freshSamples.size() < 8) {
                     freshSamples.add(c.pos.toShortString() + " " + actual + " fresh " + official);
                  }
               }

               if (oldOfficial && !freshMatch && !sameArchitecture(actual, c.after) || !oldOfficial && actual != original) {
                  differences++;
                  if (samples.size() < 12) {
                     samples.add(c.pos.toShortString() + " " + original + " -> " + actual + " wanted " + official);
                  }
               }
            }

            LevelChunk chunk = level.getChunk(cp.x(), cp.z());

            for (int cell = 0; cell < fresh.length; cell++) {
               BlockState old = Block.stateById(in.readInt());
               if (!targeted.get(cell)) {
                  int y = cell >> 8;
                  int x = cell & 15;
                  int z = cell >> 4 & 15;
                  BlockState actualx = chunk.getSection(chunk.getSectionIndex(y)).getBlockState(x, y & 15, z);
                  BlockState officialx = fresh[cell] == null ? Blocks.AIR.defaultBlockState() : fresh[cell];
                  if (actualx == old) {
                     untouched++;
                     if (!sameArchitecture(actualx, officialx)) {
                        existingDifference++;
                     }
                  } else if (sameArchitecture(actualx, officialx)) {
                     earlierRepair++;
                  } else {
                     unexpectedOutside++;
                     if (outside.size() < 8) {
                        outside.add(
                           new BlockPos(cp.getMinBlockX() + x, y, cp.getMinBlockZ() + z).toShortString() + " " + old + " -> " + actualx + " fresh " + officialx
                        );
                     }
                  }
               }
            }
         }

         if (in.read() != -1) {
            throw new IllegalStateException("Trailing original chunk blocks");
         }
      } catch (Throwable var39) {
         try {
            in.close();
         } catch (Throwable var38) {
            var39.addSuppressed(var38);
         }

         throw var39;
      }

      in.close();
      this.report.put("all_chunk_positions_compared", untouched + earlierRepair + unexpectedOutside + this.initial.size());
      this.report.put("outside_patch_unchanged", untouched);
      this.report.put("outside_patch_preexisting_differences_among_unchanged", existingDifference);
      this.report.put("outside_patch_changed_to_fresh", earlierRepair);
      this.report.put("outside_patch_new_nonofficial_changes", unexpectedOutside);
      this.report.put("outside_patch_samples", outside);
      if (unexpectedOutside != 0L) {
         this.errors.add("Observed changed positions outside the release footprints");
      }

      this.report.put("checked_positions", this.initial.size());
      this.report.put("eligible_initially_official_positions", pristine);
      this.report.put("protected_furnishings_or_support", this.protectedOriginals.size());
      this.report.put("match_fresh", matches);
      this.report.put("preserved_original_conflicts", preserved);
      this.report.put("release_vs_fresh_mismatches", freshMismatch);
      this.report.put("release_vs_fresh_samples", freshSamples);
      this.report.put("unexpected_positions", differences);
      this.report.put("unexpected_samples", samples);
      if (differences != 0L || freshMismatch != 0L) {
         this.errors.add("Changed official positions differ from fresh generation or protected originals");
      }

      boolean inventory = level.getBlockEntity(this.chest) instanceof ChestBlockEntity box
         && box.getItem(0).is(Items.EMERALD)
         && box.getItem(0).getCount() == 19;
      boolean same = level.getBlockState(this.sameMaterial) == this.initial.get(this.sameMaterial);
      this.report.put("same_material_placement_survived", same);
      if (!same) {
         this.errors.add("Same-material placement was overwritten");
      }

      this.report.put("nineteen_emeralds_survived", inventory);
      if (!inventory) {
         this.errors.add("Stored chest contents changed");
      }
   }

   private void finish(MinecraftServer server, ServerLevel level) {
      this.complete = true;
      this.report.put("phase", this.phase);
      this.report.put("map_operator_commands", this.mapCommands);
      this.report.put("dedicated", server.isDedicatedServer());
      this.report.put("historical_chunks", this.chunks.size());
      this.report.put("simulated_players", this.population.size());
      this.report.put("observed_ticks", this.measured);
      Arrays.sort(this.tickNanos, 0, this.measured);
      if (this.measured > 0) {
         this.report.put("p95_whole_tick_ns", this.tickNanos[(this.measured - 1) * 95 / 100]);
      }

      this.report.put("max_whole_tick_ns", this.maximumTick);
      this.report.put("max_whole_tick_observation", this.maximumTickSample);
      this.report.put("max_whole_tick_game_time", this.maximumTickGameTime);
      this.report.put("server_thread_cpu_ns_on_max_whole_tick", this.maxTickCpuNs);
      this.report.put("jvm_gc_ms_on_max_whole_tick", this.maxTickGcMillis);
      this.report.put("updater_ns_on_max_whole_tick", this.updaterAtMaximumTick);
      this.report.put("whole_ticks_above_50ms", this.over50);
      this.report.put("slow_ticks", this.slowTicks);
      this.report.put("whole_tick_50ms_budget", this.measured > 0 && this.over50 == 0 ? "passed" : "missed");
      if (level != null) {
         CloverMapUpdates.Metrics metrics = CloverMapUpdates.metrics(level);
         this.report.put("updated_blocks", metrics.changed());
         this.report.put("conflicts", metrics.conflicts());
         this.report.put("update_slices", metrics.slices());
         this.report.put("max_update_slice_ns", metrics.maxNanos());
         this.report.put("max_update_slice_tick_wall_ns", this.maxSliceTickWallNs);
         this.report.put("max_update_slice_tick_cpu_ns", this.maxSliceTickCpuNs);
         this.report.put("max_update_slice_tick_gc_ms", this.maxSliceTickGcMs);
         this.report.put("max_update_slice_game_time", metrics.maxSliceTick());
         this.report.put("max_update_slice_phase", metrics.maxPhase());
         this.report.put("max_cells_per_slice", metrics.maxCells());
         this.report.put("longest_slice_over_1ms_ns", Math.max(0L, metrics.maxNanos() - 1000000L));
         if (metrics.maxCells() > 128) {
            this.errors.add("Exceeded the 128 inspected cells per tick cap");
         }

         for (FakePlayer bot : this.population) {
            level.removePlayerImmediately(bot, RemovalReason.DISCARDED);
         }

         for (ChunkPos cp : this.chunks.keySet()) {
            level.setChunkForced(cp.x(), cp.z(), false);
         }
      }

      this.report.put("migration_checks", this.errors.isEmpty() ? "passed" : "failed");
      if (server.isDedicatedServer() && ("update".equals(this.phase) || "resume".equals(this.phase) || "automatic".equals(this.phase)) && this.over50 != 0) {
         this.errors.add("50-player whole-tick target exceeded on " + this.over50 + " measured ticks");
      }

      this.report.put("failures", this.errors);
      this.report.put("status", this.errors.isEmpty() ? "passed" : "failed");

      try {
         String json = new GsonBuilder().setPrettyPrinting().create().toJson(this.report);
         Path file = DIR.resolve("audit/map-update-" + this.phase + ".json");
         Files.createDirectories(file.getParent());
         Files.writeString(file, json);
         if (server.isDedicatedServer()) {
            Files.writeString(Path.of(System.getProperty("blockclover.serverAuditOutput")), json);
         } else {
            Files.writeString(DIR.resolve("audit/map-update-result.json"), json);
         }
      } catch (Exception var9) {
         throw new IllegalStateException("Map audit output", var9);
      } finally {
         if (server.isDedicatedServer()) {
            server.halt(false);
         }
      }
   }

   private record Cell(BlockPos pos, BlockState before, BlockState after) {
   }
}
