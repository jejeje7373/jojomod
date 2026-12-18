package com.blockclover.rerolls;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record RerollState(int grimoire, int race, int status, boolean bag, int slots, List<String> stored, String pending) {
   public static final RerollState NONE = new RerollState(0, 0, 0, false, 0, List.of(), "");
   public static final MapCodec<RerollState> CODEC = RecordCodecBuilder.mapCodec(
      i -> i.group(
            Codec.INT.optionalFieldOf("grimoire", 0).forGetter(RerollState::grimoire),
            Codec.INT.optionalFieldOf("race", 0).forGetter(RerollState::race),
            Codec.INT.optionalFieldOf("status", 0).forGetter(RerollState::status),
            Codec.BOOL.optionalFieldOf("bag", false).forGetter(RerollState::bag),
            Codec.INT.optionalFieldOf("slots", 0).forGetter(RerollState::slots),
            Codec.STRING.listOf().optionalFieldOf("stored", List.of()).forGetter(RerollState::stored),
            Codec.STRING.optionalFieldOf("pending", "").forGetter(RerollState::pending)
         )
         .apply(i, RerollState::new)
   );
   public static final StreamCodec<ByteBuf, RerollState> STREAM_CODEC = StreamCodec.of(
      (buf, s) -> {
         ByteBufCodecs.VAR_INT.encode(buf, s.grimoire);
         ByteBufCodecs.VAR_INT.encode(buf, s.race);
         ByteBufCodecs.VAR_INT.encode(buf, s.status);
         ByteBufCodecs.BOOL.encode(buf, s.bag);
         ByteBufCodecs.VAR_INT.encode(buf, s.slots);
         ByteBufCodecs.stringUtf8(64).apply(ByteBufCodecs.list(6)).encode(buf, s.stored);
         ByteBufCodecs.stringUtf8(64).encode(buf, s.pending);
      },
      buf -> new RerollState(
         (Integer)ByteBufCodecs.VAR_INT.decode(buf),
         (Integer)ByteBufCodecs.VAR_INT.decode(buf),
         (Integer)ByteBufCodecs.VAR_INT.decode(buf),
         (Boolean)ByteBufCodecs.BOOL.decode(buf),
         (Integer)ByteBufCodecs.VAR_INT.decode(buf),
         (List<String>)ByteBufCodecs.stringUtf8(64).apply(ByteBufCodecs.list(6)).decode(buf),
         (String)ByteBufCodecs.stringUtf8(64).decode(buf)
      )
   );

   public RerollState(int grimoire, int race, int status, boolean bag, int slots, List<String> stored, String pending) {
      grimoire = Math.clamp((long)grimoire, 0, 999);
      race = Math.clamp((long)race, 0, 999);
      status = Math.clamp((long)status, 0, 999);
      slots = bag ? Math.clamp((long)slots, 0, 6) : 0;
      List<String> fit = new ArrayList<>();

      for (int i = 0; i < slots; i++) {
         fit.add(i < stored.size() && stored.get(i) != null ? stored.get(i) : "");
      }

      stored = List.copyOf(fit);
      pending = pending == null ? "" : pending;
      this.grimoire = grimoire;
      this.race = race;
      this.status = status;
      this.bag = bag;
      this.slots = slots;
      this.stored = stored;
      this.pending = pending;
   }
}
