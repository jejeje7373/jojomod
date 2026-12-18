package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageWorldgen;
import com.blockclover.worldgen.HeadquartersUpgrade;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

final class HeadquartersSaveQa {
   private HeadquartersSaveQa() {
   }

   static void check(ServerLevel level, ClientAudit.Script audit, BlockPos roof, Predicate<BlockState> isRoof) {
      ChunkPos cp = ChunkPos.containing(roof);
      LevelChunk baseline = new LevelChunk(level, cp);
      HageWorldgen.baked()
         .join()
         .fillBeforeHeadquarters(
            cp.x(),
            cp.z(),
            baseline.getMinY(),
            baseline.getMaxY(),
            (x, y, z, state) -> baseline.getSection(baseline.getSectionIndex(y)).setBlockState(x, y & 15, z, state, false)
         );
      baseline.setData(CloverAttachments.CONTINENT_TERRAIN_V1, true);
      BlockPos edited = roof.east();
      HageQa.result(
         audit,
         "old_headquarters_site_predates_building",
         !isRoof.test(baseline.getBlockState(roof)) && !isRoof.test(baseline.getBlockState(edited)),
         "Two adjoining released terrain cells at " + roof.toShortString()
      );
      set(baseline, edited, Blocks.EMERALD_BLOCK.defaultBlockState());
      RegionStorageInfo storage = new RegionStorageInfo("headquarters-qa", level.dimension(), "chunk");
      Path folder = audit.output();
      Path fixture = folder.resolve("headquarters-previous-full.nbt.gz");

      try {
         PoiManager poi = new PoiManager(
            storage.withTypeSuffix("poi"),
            folder.resolve("headquarters-qa-poi"),
            DataFixers.getDataFixer(),
            false,
            level.registryAccess(),
            level.getServer(),
            level
         );

         try {
            NbtIo.writeCompressed(SerializableChunkData.copyOf(level, baseline).write(), fixture);
            CompoundTag input = NbtIo.readCompressed(fixture, NbtAccounter.unlimitedHeap());
            SerializableChunkData parsed = Objects.requireNonNull(SerializableChunkData.parse(level, level.palettedContainerFactory(), input));
            ImposterProtoChunk wrapped = (ImposterProtoChunk)parsed.read(level, poi, storage, cp);
            LevelChunk migrated = wrapped.getWrapped();
            HageQa.result(
               audit,
               "disk_decode_installs_estate_and_preserves_builder",
               isRoof.test(migrated.getBlockState(roof)) && migrated.getBlockState(edited).is(Blocks.EMERALD_BLOCK),
               "Native roof " + migrated.getBlockState(roof) + ", adjacent builder block " + migrated.getBlockState(edited)
            );
            set(migrated, roof, Blocks.AIR.defaultBlockState());
            boolean persisted = SerializableChunkData.copyOf(level, migrated)
               .write()
               .getCompoundOrEmpty("neoforge:attachments")
               .getCompoundOrEmpty("blockclover:squad_headquarters_v1")
               .getBooleanOr("done", false);
            HageQa.result(
               audit,
               "headquarters_saved_revision_is_idempotent",
               persisted
                  && HeadquartersUpgrade.apply(migrated) == 0
                  && migrated.getBlockState(roof).isAir()
                  && migrated.getBlockState(edited).is(Blocks.EMERALD_BLOCK),
               "Serialized migration marker=" + persisted + ", removed roof remains air"
            );
         } catch (Throwable var17) {
            try {
               poi.close();
            } catch (Throwable var16) {
               var17.addSuppressed(var16);
            }

            throw var17;
         }

         poi.close();
      } catch (IOException var18) {
         throw new UncheckedIOException(var18);
      }
   }

   private static void set(LevelChunk chunk, BlockPos p, BlockState state) {
      chunk.getSection(chunk.getSectionIndex(p.getY())).setBlockState(p.getX() & 15, p.getY() & 15, p.getZ() & 15, state, false);
   }
}
