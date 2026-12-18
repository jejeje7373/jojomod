package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.appearance.AppearanceCatalog;
import com.blockclover.appearance.CloverAppearance;
import com.blockclover.appearance.CloverAppearanceRules;
import com.blockclover.appearance.CloverAppearances;
import com.blockclover.appearance.RaceLookRules;
import com.blockclover.squad.Squads;
import com.blockclover.stats.CloverStats;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;

public record GhostLookPayload(int id, long look, float raceScale) implements CustomPacketPayload {
   public static final Type<GhostLookPayload> TYPE = new Type(BlockClover.id("ghost_look"));
   public static final StreamCodec<FriendlyByteBuf, GhostLookPayload> CODEC = CustomPacketPayload.codec((p, buf) -> {
      buf.writeVarInt(p.id);
      buf.writeVarLong(p.look);
      buf.writeFloat(p.raceScale);
   }, buf -> new GhostLookPayload(buf.readVarInt(), buf.readVarLong(), buf.readFloat()));
   private static final List<String> SHAPES = List.of("hairStyle", "outfit", "facialHair", "necklace", "headpiece", "raceMark", "squadRobe");

   public static GhostLookPayload of(ServerPlayer player) {
      String race = CloverStats.stats(player).race();
      CloverAppearance worn = CloverAppearanceRules.worn(CloverAppearances.stored(player), race, player.getUUID(), Squads.get(player));
      return new GhostLookPayload(player.getId(), key(worn), (float)RaceLookRules.scale(RaceLookRules.get(), race));
   }

   public static long key(CloverAppearance look) {
      long result = 0L;
      AppearanceCatalog catalog = AppearanceCatalog.get();

      for (String id : SHAPES.reversed()) {
         AppearanceCatalog.Field field = catalog.field(id);
         int option = field.optionIds().indexOf(look.get(id));
         result = Math.addExact(Math.multiplyExact(result, field.options().size()), (long)Math.max(0, option));
      }

      return result;
   }

   public static CloverAppearance appearance(long key) {
      CloverAppearance result = CloverAppearanceRules.defaults();
      if (key < 0L) {
         return result;
      } else {
         for (String id : SHAPES) {
            List<AppearanceCatalog.Option> options = AppearanceCatalog.get().field(id).options();
            result = result.with(id, options.get((int)(key % options.size())).id());
            key /= options.size();
         }

         return key == 0L ? result : CloverAppearanceRules.defaults();
      }
   }

   public Type<GhostLookPayload> type() {
      return TYPE;
   }
}
