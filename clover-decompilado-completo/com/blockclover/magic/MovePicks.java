package com.blockclover.magic;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record MovePicks(Map<String, Integer> pages) {
   public static final MovePicks NONE = new MovePicks(Map.of());
   public static final MapCodec<MovePicks> CODEC = Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("pages").xmap(MovePicks::new, MovePicks::pages);
   public static final StreamCodec<ByteBuf, MovePicks> STREAM_CODEC = ByteBufCodecs.map(HashMap::new, ByteBufCodecs.stringUtf8(64), ByteBufCodecs.VAR_INT, 64)
      .map(MovePicks::new, MovePicks::pages);

   public MovePicks(Map<String, Integer> pages) {
      pages = Map.copyOf(pages);
      this.pages = pages;
   }

   public int page(String book) {
      return this.pages.getOrDefault(book, -1);
   }

   public MovePicks with(String book, int page) {
      Map<String, Integer> out = new HashMap<>(this.pages);
      out.put(book, page);
      return new MovePicks(out);
   }
}
