package com.blockclover.client.qa.scenario;

import com.blockclover.client.qa.ClientAudit;
import com.blockclover.registry.CloverAttachments;
import com.blockclover.worldgen.HageBaked;
import com.blockclover.worldgen.HageWorldgen;
import com.mojang.serialization.Codec;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.Heightmap.Types;

final class CloverCapitalUpgradeQa {
   private static final int OLD_HEIGHT = 384;
   private static final BlockState AIR = Blocks.AIR.defaultBlockState();
   private static final ChunkPos GATE = new ChunkPos(206, -10);
   private static final ChunkPos CHAPEL = new ChunkPos(288, -10);

   private CloverCapitalUpgradeQa() {
   }

   static void check(ServerLevel level, ClientAudit.Script audit) {
      HageBaked baked = HageWorldgen.baked().join();
      RegionStorageInfo storage = new RegionStorageInfo("royal-capital-upgrade-qa", level.dimension(), "chunk");

      try {
         PoiManager poi = new PoiManager(
            storage.withTypeSuffix("poi"),
            audit.output().resolve("royal-capital-qa-poi"),
            DataFixers.getDataFixer(),
            false,
            level.registryAccess(),
            level.getServer(),
            level
         );

         try {
            String path = System.getProperty("blockclover.capitalGateFixture");
            CompoundTag gate = path == null ? syntheticReleased(level, baked, GATE) : NbtIo.readCompressed(Path.of(path), NbtAccounter.unlimitedHeap());
            checkGate(level, baked, poi, storage, audit, gate, path != null);
            checkHighPalace(level, baked, poi, storage, audit);
         } catch (Throwable var8) {
            try {
               poi.close();
            } catch (Throwable var7) {
               var8.addSuppressed(var7);
            }

            throw var8;
         }

         poi.close();
      } catch (IOException var9) {
         throw new UncheckedIOException(var9);
      }
   }

   private static CompoundTag syntheticReleased(ServerLevel level, HageBaked baked, ChunkPos cp) {
      LevelChunk previous = new LevelChunk(level, cp);
      baked.fillBeforeCapital(cp.x(), cp.z(), 0, 383, (x, y, z, state) -> previous.getSection(y >> 4).setBlockState(x, y & 15, z, state, false));
      previous.setData(CloverAttachments.CONTINENT_TERRAIN_V1, true);
      EnumSet<Types> types = previous.getPersistedStatus().heightmapsAfter();
      Heightmap.primeHeightmaps(previous, types);
      CompoundTag tag = SerializableChunkData.copyOf(level, previous).write();
      tag.getListOrEmpty("sections").removeIf(t -> t instanceof CompoundTag s && s.getByteOr("Y", (byte)-1) >= 24);
      CompoundTag heightmaps = new CompoundTag();

      for (Types type : types) {
         long[] data = new long[37];

         for (int i = 0; i < 256; i++) {
            data[i / 7] = data[i / 7] | (long)(previous.getHeight(type, i & 15, i >> 4) + 1) << i % 7 * 9;
         }

         heightmaps.putLongArray(type.getSerializationKey(), data);
      }

      tag.put("Heightmaps", heightmaps);
      return tag;
   }

   private static BlockState[] generated(HageBaked baked, ChunkPos cp, int height, boolean original) {
      BlockState[] result = new BlockState[height * 256];
      Arrays.fill(result, AIR);
      HageBaked.Sink dest = (x, y, z, state) -> result[y << 8 | z << 4 | x] = state;
      if (original) {
         baked.fillBeforeCapital(cp.x(), cp.z(), 0, 383, dest);
      } else {
         baked.fill(cp.x(), cp.z(), 0, height - 1, dest);
      }

      return result;
   }

   private static CompoundTag section(CompoundTag tag, int y) {
      for (Tag value : tag.getListOrEmpty("sections")) {
         if (value instanceof CompoundTag section && section.getByteOr("Y", (byte)-1) == y) {
            return section;
         }
      }

      throw new IllegalStateException("Missing fixture section Y" + y);
   }

   private static void editStored(ServerLevel level, CompoundTag tag, BlockPos pos, BlockState state) {
      CompoundTag section = section(tag, pos.getY() >> 4);
      Codec<PalettedContainer<BlockState>> codec = level.palettedContainerFactory().blockStatesContainerCodec();
      PalettedContainer<BlockState> blocks = (PalettedContainer<BlockState>)codec.parse(NbtOps.INSTANCE, section.getCompoundOrEmpty("block_states"))
         .getOrThrow();
      blocks.set(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state);
      section.put("block_states", (Tag)codec.encodeStart(NbtOps.INSTANCE, blocks).getOrThrow());
   }

   private static LevelChunk decode(ServerLevel level, PoiManager poi, RegionStorageInfo storage, CompoundTag raw, ChunkPos cp) {
      if (!raw.getListOrEmpty("entities").isEmpty()) {
         throw new IllegalStateException("Detached capital fixtures must not load live entities");
      } else {
         SerializableChunkData parsed = Objects.requireNonNull(SerializableChunkData.parse(level, level.palettedContainerFactory(), raw));
         LevelChunk chunk = ((ImposterProtoChunk)parsed.read(level, poi, storage, cp)).getWrapped();
         chunk.runPostLoad();
         return chunk;
      }
   }

   private static int witness(BlockState[] old, BlockState[] next, Set<Integer> used, boolean wantsAir) {
      for (int i = old.length - 1; i >= 0; i--) {
         if (old[i] != next[i]
            && BuiltInRegistries.BLOCK.getKey(old[i].getBlock()).getPath().startsWith("kikka_")
            && !old[i].hasBlockEntity()
            && next[i].isAir() == wantsAir
            && !used.contains(i)) {
            used.add(i);
            return i;
         }
      }

      throw new IllegalStateException("No released gate witness, wantsAir=" + wantsAir);
   }

   private static BlockPos pos(ChunkPos cp, int i) {
      return new BlockPos(cp.getMinBlockX() + (i & 15), i >>> 8, cp.getMinBlockZ() + (i >>> 4 & 15));
   }

   private static void checkGate(
      ServerLevel level, HageBaked baked, PoiManager poi, RegionStorageInfo storage, ClientAudit.Script audit, CompoundTag tag, boolean originalDisk
   ) throws IOException {
      int height = level.getHeight();
      BlockState[] old = generated(baked, GATE, height, true);
      BlockState[] next = generated(baked, GATE, height, false);
      Set<Integer> used = new HashSet<>();
      BlockPos removed = pos(GATE, witness(old, next, used, true));
      BlockPos emerald = pos(GATE, witness(old, next, used, true));
      BlockPos excavated = pos(GATE, witness(old, next, used, false));
      BlockPos chest = pos(GATE, witness(old, next, used, true));
      CompoundTag gateSection = section(tag, removed.getY() >> 4);
      BlockState stored = (BlockState)((PalettedContainer)level.palettedContainerFactory()
            .blockStatesContainerCodec()
            .parse(NbtOps.INSTANCE, gateSection.getCompoundOrEmpty("block_states"))
            .getOrThrow())
         .get(removed.getX() & 15, removed.getY() & 15, removed.getZ() & 15);
      HageQa.result(
         audit,
         "capital_previous_gate_is_real_384_high",
         !stored.isAir()
            && ((long[])tag.getCompoundOrEmpty("Heightmaps").getLongArray("WORLD_SURFACE").orElseThrow()).length == 37
            && tag.getListOrEmpty("sections").stream().noneMatch(t -> t instanceof CompoundTag s && s.contains("biomes") && s.getByteOr("Y", (byte)-1) >= 24),
         (originalDisk ? "Released FULL on disk" : "Previous generator FULL on disk") + ", original gate " + removed.toShortString() + "=" + stored
      );
      editStored(level, tag, emerald, Blocks.EMERALD_BLOCK.defaultBlockState());
      editStored(level, tag, excavated, AIR);
      BlockState chestState = Blocks.CHEST.defaultBlockState();
      editStored(level, tag, chest, chestState);
      ChestBlockEntity inventory = new ChestBlockEntity(chest, chestState);
      inventory.setItem(4, new ItemStack(Items.DIAMOND, 3));
      tag.getListOrEmpty("block_entities").add(inventory.saveWithFullMetadata(level.registryAccess()));
      CompoundTag biome = new CompoundTag();
      ListTag palette = new ListTag();
      palette.add(StringTag.valueOf("minecraft:desert"));
      biome.put("palette", palette);
      section(tag, 23).put("biomes", biome);
      Path file = audit.output().resolve("royal-capital-previous-gate.nbt.gz");
      NbtIo.writeCompressed(tag, file);
      LevelChunk migrated = decode(level, poi, storage, NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()), GATE);
      HageQa.result(
         audit,
         "capital_old_kikka_gate_replaced",
         migrated.getBlockState(removed).isAir() && Boolean.TRUE.equals(migrated.getExistingDataOrNull(CloverAttachments.ROYAL_CAPITAL_V1)),
         removed.toShortString()
      );
      HageQa.result(
         audit,
         "capital_preserves_builder_block",
         migrated.getBlockState(emerald).is(Blocks.EMERALD_BLOCK),
         emerald.toShortString() + " = " + migrated.getBlockState(emerald)
      );
      HageQa.result(
         audit,
         "capital_preserves_builder_excavation",
         migrated.getBlockState(excavated).isAir(),
         excavated.toShortString() + " = " + migrated.getBlockState(excavated)
      );
      checkInventory(audit, "capital_preserves_builder_inventory", migrated, chest);
      Path migratedFile = audit.output().resolve("royal-capital-migrated-gate.nbt.gz");
      NbtIo.writeCompressed(SerializableChunkData.copyOf(level, migrated).write(), migratedFile);
      LevelChunk reloaded = decode(level, poi, storage, NbtIo.readCompressed(migratedFile, NbtAccounter.unlimitedHeap()), GATE);
      checkInventory(audit, "capital_saved_gate_preserves_inventory_on_reload", reloaded, chest);
      int qx = GATE.x() << 2;
      int qz = GATE.z() << 2;
      Holder<Biome> high = migrated.getNoiseBiome(qx, 150, qz);
      Holder<Biome> expected = level.getChunkSource()
         .getGenerator()
         .getBiomeSource()
         .getNoiseBiome(qx, 150, qz, level.getChunkSource().randomState().sampler());
      HageQa.result(
         audit,
         "capital_preserves_stored_biome_and_extends_sky",
         ((ResourceKey)migrated.getNoiseBiome(qx, 95, qz).unwrapKey().orElseThrow()).identifier().toString().equals("minecraft:desert")
            && high.equals(expected),
         "Stored desert at Y380, " + high + " at Y600"
      );
   }

   private static void checkInventory(ClientAudit.Script audit, String key, LevelChunk chunk, BlockPos chest) {
      BlockEntity entity = chunk.getBlockEntity(chest);
      ItemStack stack = entity instanceof ChestBlockEntity inventory ? inventory.getItem(4) : ItemStack.EMPTY;
      HageQa.result(
         audit,
         key,
         chunk.getBlockState(chest).is(Blocks.CHEST) && stack.is(Items.DIAMOND) && stack.getCount() == 3,
         chest.toShortString()
            + " = "
            + chunk.getBlockState(chest)
            + ", entity="
            + (entity == null ? "absent" : entity.getClass().getSimpleName())
            + ", slot 4 = "
            + stack
      );
   }

   private static void checkHighPalace(ServerLevel level, HageBaked baked, PoiManager poi, RegionStorageInfo storage, ClientAudit.Script audit) throws IOException {
      BlockState[] next = generated(baked, CHAPEL, level.getHeight(), false);
      int highest = next.length - 1;

      while (highest >= 0 && next[highest].isAir()) {
         highest--;
      }

      if (highest < 136960) {
         audit.fail("No upper palace in fixture chunk " + CHAPEL);
      } else {
         BlockPos witness = pos(CHAPEL, highest);
         Path file = audit.output().resolve("royal-capital-previous-summit.nbt.gz");
         NbtIo.writeCompressed(syntheticReleased(level, baked, CHAPEL), file);
         LevelChunk migrated = decode(level, poi, storage, NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()), CHAPEL);
         HageQa.result(
            audit,
            "capital_saved_summit_extends_above_old_ceiling",
            migrated.getHeight() == 656
               && migrated.getBlockState(witness) == next[highest]
               && migrated.getHeight(Types.WORLD_SURFACE, witness.getX(), witness.getZ()) == witness.getY(),
            witness.toShortString() + "=" + migrated.getBlockState(witness) + ", sections=" + migrated.getSectionsCount()
         );
         migrated.getSection(witness.getY() >> 4).setBlockState(witness.getX() & 15, witness.getY() & 15, witness.getZ() & 15, AIR, false);
         LevelChunk reloaded = decode(level, poi, storage, SerializableChunkData.copyOf(level, migrated).write(), CHAPEL);
         HageQa.result(
            audit,
            "capital_saved_revision_preserves_second_visit_edits",
            reloaded.getBlockState(witness).isAir() && Boolean.TRUE.equals(reloaded.getExistingDataOrNull(CloverAttachments.ROYAL_CAPITAL_V1)),
            "Removed new masonry remains absent after a second serialized decode"
         );
      }
   }
}
