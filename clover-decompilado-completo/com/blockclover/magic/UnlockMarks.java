package com.blockclover.magic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Set;

public record UnlockMarks(Set<String> books, Set<String> known, List<String> fresh, List<String> pending) {
   public static final UnlockMarks NONE = new UnlockMarks(Set.of(), Set.of(), List.of(), List.of());
   public static final MapCodec<UnlockMarks> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
            Codec.STRING.listOf().xmap(Set::copyOf, List::copyOf).fieldOf("books").forGetter(UnlockMarks::books),
            Codec.STRING.listOf().xmap(Set::copyOf, List::copyOf).fieldOf("known").forGetter(UnlockMarks::known),
            Codec.STRING.listOf().fieldOf("fresh").forGetter(UnlockMarks::fresh),
            Codec.STRING.listOf().fieldOf("pending").forGetter(UnlockMarks::pending)
         )
         .apply(i, UnlockMarks::new)
   );

   public UnlockMarks(Set<String> books, Set<String> known, List<String> fresh, List<String> pending) {
      books = Set.copyOf(books);
      known = Set.copyOf(known);
      fresh = List.copyOf(fresh);
      pending = List.copyOf(pending);
      this.books = books;
      this.known = known;
      this.fresh = fresh;
      this.pending = pending;
   }
}
