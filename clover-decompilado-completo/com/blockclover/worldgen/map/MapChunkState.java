package com.blockclover.worldgen.map;

import com.blockclover.registry.CloverAttachments;
import com.mojang.serialization.Codec;
import java.util.BitSet;
import java.util.function.Supplier;
import java.util.stream.LongStream;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.neoforged.neoforge.attachment.AttachmentType;

final class MapChunkState {
   static final Supplier<AttachmentType<String>> REVISION = field("map_revision", "", Codec.STRING, "hash");
   static final Supplier<AttachmentType<Integer>> CURSOR = field("map_cursor", 0, Codec.INT, "cursor");
   static final Supplier<AttachmentType<Boolean>> PAUSED = field("map_paused", false, Codec.BOOL, "paused");
   private static final Codec<BitSet> BITS = Codec.LONG_STREAM.xmap(stream -> BitSet.valueOf(stream.toArray()), bits -> LongStream.of(bits.toLongArray()));
   static final Supplier<AttachmentType<BitSet>> EDITS = bits("map_edits");
   static final Supplier<AttachmentType<BitSet>> CONFLICTS = bits("map_conflicts");
   static final Supplier<AttachmentType<BitSet>> BIOME_CONFLICTS = bits("map_biome_conflicts");
   static final Supplier<AttachmentType<Integer>> BIOME_CURSOR = field("map_biome_cursor", 0, Codec.INT, "section");
   static final Supplier<AttachmentType<Boolean>> ROOMS_INSPECTED = field("map_rooms_inspected", false, Codec.BOOL, "done");
   static final Supplier<AttachmentType<String>> FORMER_VOID = field("map_former_void", "", Codec.STRING, "target");

   private MapChunkState() {
   }

   private static <T> Supplier<AttachmentType<T>> field(String id, T fallback, Codec<T> codec, String name) {
      return CloverAttachments.ATTACHMENT_TYPES
         .register(id, () -> AttachmentType.builder(() -> fallback).serialize(codec.fieldOf(name), value -> !value.equals(fallback)).build());
   }

   private static Supplier<AttachmentType<BitSet>> bits(String id) {
      return CloverAttachments.ATTACHMENT_TYPES
         .register(id, () -> AttachmentType.builder(() -> new BitSet()).serialize(BITS.fieldOf("cells"), value -> !value.isEmpty()).build());
   }

   static void register() {
   }

   static String revision(ChunkAccess chunk) {
      String hash = (String)chunk.getExistingDataOrNull(REVISION);
      return hash == null ? "" : hash;
   }

   static int index(BlockPos pos) {
      return pos.getY() << 8 | (pos.getZ() & 15) << 4 | pos.getX() & 15;
   }

   static boolean contains(ChunkAccess chunk, Supplier<AttachmentType<BitSet>> field, BlockPos pos) {
      BitSet bits = (BitSet)chunk.getExistingDataOrNull(field);
      return bits != null && pos.getY() >= 0 && bits.get(index(pos));
   }

   static void protect(ChunkAccess chunk, BlockPos pos) {
      if (!chunk.isOutsideBuildHeight(pos.getY()) && pos.getY() >= 0) {
         BitSet old = (BitSet)chunk.getExistingDataOrNull(EDITS);
         if (old == null || !old.get(index(pos))) {
            BitSet copy = old == null ? new BitSet() : (BitSet)old.clone();
            copy.set(index(pos));
            chunk.setData(EDITS, copy);
            chunk.markUnsaved();
         }
      }
   }
}
