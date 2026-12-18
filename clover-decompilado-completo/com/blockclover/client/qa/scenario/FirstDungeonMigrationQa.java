package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.CloverFirstDungeon;
import com.blockclover.worldgen.CloverFirstDungeonUpgrade;
import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageWorldgen;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.Heightmap;

final class FirstDungeonMigrationQa {
   private FirstDungeonMigrationQa() {
   }

   static void check(ServerLevel level, ClientAudit.Script script) {
      HageBaked baked = HageWorldgen.baked().join();
      BlockPos base = CloverFirstDungeon.SCROLL;
      ChunkPos cp = ChunkPos.containing(base);
      LevelChunk previous = new LevelChunk(level, cp);
      BlockState air = Blocks.AIR.defaultBlockState();
      BlockState[] before = new BlockState[level.getHeight() * 256];
      Arrays.fill(before, air);
      baked.fillBeforeDungeon(cp.x(), cp.z(), level.getMinY(), level.getMaxY(), (x, y, z, state) -> {
         previous.getSection(previous.getSectionIndex(y)).setBlockState(x, y & 15, z, state, false);
         before[y - level.getMinY() << 8 | z << 4 | x] = state;
      });
      previous.setData(CloverAttachments.CONTINENT_TERRAIN_V1, true);
      BlockPos placed = CloverFirstDungeon.block(86, -51, 320);
      BlockPos mined = CloverFirstDungeon.block(87, -53, 322);
      BlockPos beyond = base.atY(baked.firstDungeon.minY - 3);
      BlockState stand = baked.firstDungeon.stateAt(base.getX(), base.getY(), base.getZ());
      BlockState futureFloor = baked.firstDungeon.stateAt(mined.getX(), mined.getY(), mined.getZ());
      if (!previous.getBlockState(mined).isAir()
         && futureFloor != null
         && !futureFloor.isAir()
         && stand != null
         && !stand.isAir()
         && baked.firstDungeon.stateAt(placed.getX(), placed.getY(), placed.getZ()) == air
         && baked.firstDungeon.stateAt(beyond.getX(), beyond.getY(), beyond.getZ()) == null) {
         edit(previous, placed, Blocks.EMERALD_BLOCK.defaultBlockState());
         edit(previous, mined, air);
         edit(previous, beyond, Blocks.GOLD_BLOCK.defaultBlockState());
         Heightmap.primeHeightmaps(previous, previous.getPersistedStatus().heightmapsAfter());
         CompoundTag stored = SerializableChunkData.copyOf(level, previous).write();
         RegionStorageInfo storage = new RegionStorageInfo("first-dungeon-qa", level.dimension(), "chunk");

         try {
            PoiManager poi = new PoiManager(
               storage.withTypeSuffix("poi"),
               script.output().resolve("first-dungeon-qa-poi"),
               DataFixers.getDataFixer(),
               false,
               level.registryAccess(),
               level.getServer(),
               level
            );

            try {
               long started = System.nanoTime();
               LevelChunk migrated = decode(level, poi, storage, cp, stored);
               long decodeMillis = (System.nanoTime() - started) / 1000000L;
               BlockState[] expected = (BlockState[])before.clone();
               baked.firstDungeon
                  .place(cp.x(), cp.z(), level.getMinY(), level.getMaxY(), (x, y, z, state) -> expected[y - level.getMinY() << 8 | z << 4 | x] = state);
               int changed = 0;
               int different = 0;

               for (BlockPos p : new BlockPos[]{placed, mined, beyond}) {
                  expected[p.getY() - level.getMinY() << 8 | (p.getZ() & 15) << 4 | p.getX() & 15] = previous.getBlockState(p);
               }

               for (int i = 0; i < expected.length; i++) {
                  LevelChunkSection section = migrated.getSection(i >>> 12);
                  if (section.getBlockState(i & 15, i >>> 8 & 15, i >>> 4 & 15) != expected[i]) {
                     different++;
                  }

                  if (expected[i] != before[i]) {
                     changed++;
                  }
               }

               HageQa.result(
                  script,
                  "first_dungeon_existing_chunk_gains_authored_rooms",
                  changed > 1000 && different == 0 && migrated.getBlockState(base) == stand && CloverFirstDungeonUpgrade.isApplied(migrated),
                  cp
                     + " checked "
                     + expected.length
                     + " cells; changed="
                     + changed
                     + ", mismatches="
                     + different
                     + ", detached FULL parse/read="
                     + decodeMillis
                     + " ms, scroll="
                     + migrated.getBlockState(base)
               );
               HageQa.result(
                  script,
                  "first_dungeon_saved_edits_preserved",
                  migrated.getBlockState(placed).is(Blocks.EMERALD_BLOCK)
                     && migrated.getBlockState(mined).isAir()
                     && migrated.getBlockState(beyond).is(Blocks.GOLD_BLOCK),
                  "Preserved a player's block at " + placed + ", mined floor at " + mined + " and marker outside the stamp at " + beyond
               );
               edit(migrated, base, air);
               LevelChunk again = decode(level, poi, storage, cp, SerializableChunkData.copyOf(level, migrated).write());
               HageQa.result(
                  script,
                  "first_dungeon_second_decode_inert",
                  again.getBlockState(base).isAir()
                     && again.getBlockState(placed).is(Blocks.EMERALD_BLOCK)
                     && CloverFirstDungeonUpgrade.isApplied(again)
                     && CloverFirstDungeonUpgrade.apply(baked, again) == 0,
                  "A new player edit to the stand survived the second serialized decode"
               );
            } catch (Throwable var29) {
               try {
                  poi.close();
               } catch (Throwable var28) {
                  var29.addSuppressed(var28);
               }

               throw var29;
            }

            poi.close();
         } catch (IOException var30) {
            throw new UncheckedIOException(var30);
         }
      } else {
         throw new IllegalStateException("First Dungeon release witnesses no longer exercise a removed solid, a new floor and an unchanged column");
      }
   }

   private static void edit(LevelChunk chunk, BlockPos p, BlockState state) {
      chunk.getSection(chunk.getSectionIndex(p.getY())).setBlockState(p.getX() & 15, p.getY() & 15, p.getZ() & 15, state, false);
   }

   private static LevelChunk decode(ServerLevel level, PoiManager poi, RegionStorageInfo storage, ChunkPos cp, CompoundTag tag) {
      if (!tag.getListOrEmpty("entities").isEmpty()) {
         throw new IllegalStateException("Detached dungeon fixture contains live entities");
      } else {
         SerializableChunkData data = Objects.requireNonNull(SerializableChunkData.parse(level, level.palettedContainerFactory(), tag));
         LevelChunk chunk = ((ImposterProtoChunk)data.read(level, poi, storage, cp)).getWrapped();
         chunk.runPostLoad();
         return chunk;
      }
   }
}
