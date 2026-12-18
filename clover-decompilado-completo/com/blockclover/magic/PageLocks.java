package com.blockclover.magic;

import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import org.jspecify.annotations.Nullable;

public record PageLocks(String book, Set<String> moves, Set<String> quests, List<String> fresh, List<String> pending) {
   public static final PageLocks NONE = new PageLocks(Set.of());
   private static final StreamCodec<ByteBuf, Set<String>> IDS = ByteBufCodecs.collection(HashSet::new, ByteBufCodecs.stringUtf8(64), 64);
   private static final StreamCodec<ByteBuf, List<String>> LIST = ByteBufCodecs.collection(ArrayList::new, ByteBufCodecs.stringUtf8(64), 64);
   public static final StreamCodec<ByteBuf, PageLocks> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(64),
      PageLocks::book,
      IDS,
      PageLocks::moves,
      IDS,
      PageLocks::quests,
      LIST,
      PageLocks::fresh,
      LIST,
      PageLocks::pending,
      PageLocks::new
   );

   public PageLocks(String book, Set<String> moves, Set<String> quests, List<String> fresh, List<String> pending) {
      moves = Set.copyOf(moves);
      quests = Set.copyOf(quests);
      fresh = List.copyOf(fresh);
      pending = List.copyOf(pending);
      this.book = book;
      this.moves = moves;
      this.quests = quests;
      this.fresh = fresh;
      this.pending = pending;
   }

   public PageLocks(Set<String> moves) {
      this("", moves, Set.of(), List.of(), List.of());
   }

   public boolean allows(@Nullable String owningBook, String moveId) {
      return (owningBook == null || this.book.equals(owningBook)) && !this.moves.contains(moveId);
   }
}
