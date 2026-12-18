package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

public record FightArenaPayload(@Nullable Vec3 center, float radius, boolean admitted) implements CustomPacketPayload {
   public static final Type<FightArenaPayload> TYPE = new Type(BlockClover.id("fight_arena"));
   public static final StreamCodec<FriendlyByteBuf, FightArenaPayload> CODEC = CustomPacketPayload.codec(
      (arena, buf) -> {
         buf.writeBoolean(arena.center != null);
         if (arena.center != null) {
            Vec3.STREAM_CODEC.encode(buf, arena.center);
            buf.writeFloat(arena.radius);
            buf.writeBoolean(arena.admitted);
         }
      },
      buf -> buf.readBoolean()
         ? new FightArenaPayload((Vec3)Vec3.STREAM_CODEC.decode(buf), buf.readFloat(), buf.readBoolean())
         : new FightArenaPayload(null, 0.0F)
   );

   public FightArenaPayload(@Nullable Vec3 center, float radius) {
      this(center, radius, false);
   }

   public Type<FightArenaPayload> type() {
      return TYPE;
   }
}
