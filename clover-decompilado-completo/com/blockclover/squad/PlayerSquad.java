package com.blockclover.squad;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record PlayerSquad(String squad, boolean showRobe) {
   public static final List<String> IDS = List.of(
      "black_bulls", "golden_dawn", "silver_eagles", "crimson_lion", "blue_rose", "green_mantis", "coral_peacock", "purple_orca", "aqua_deer"
   );
   public static final int MAX_ID_CHARS = 32;
   public static final PlayerSquad NONE = new PlayerSquad("", true);
   public static final MapCodec<PlayerSquad> CODEC = RecordCodecBuilder.mapCodec(
      instance -> instance.group(
            Codec.STRING.optionalFieldOf("squad", "").forGetter(PlayerSquad::squad),
            Codec.BOOL.optionalFieldOf("showRobe", true).forGetter(PlayerSquad::showRobe)
         )
         .apply(instance, PlayerSquad::new)
   );
   public static final StreamCodec<ByteBuf, PlayerSquad> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(32), PlayerSquad::squad, ByteBufCodecs.BOOL, PlayerSquad::showRobe, PlayerSquad::new
   );

   public PlayerSquad(String squad, boolean showRobe) {
      squad = valid(squad) ? squad : "";
      this.squad = squad;
      this.showRobe = showRobe;
   }

   public static boolean valid(String id) {
      return id != null && IDS.contains(id);
   }

   public boolean inSquad() {
      return !this.squad.isEmpty();
   }

   public PlayerSquad withSquad(String id) {
      return new PlayerSquad(id, this.showRobe);
   }

   public PlayerSquad withShowRobe(boolean show) {
      return new PlayerSquad(this.squad, show);
   }
}
