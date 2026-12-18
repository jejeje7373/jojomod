package com.blockclover.worldevent;

import com.blockclover.BlockClover;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record EventAlliesPayload(List<UUID> enlisted) implements CustomPacketPayload {
   public static final int MAX_ALLIES = 512;
   public static final EventAlliesPayload CLEAR = new EventAlliesPayload(List.of());
   public static final Type<EventAlliesPayload> TYPE = new Type(BlockClover.id("world_event_allies"));
   public static final StreamCodec<FriendlyByteBuf, EventAlliesPayload> CODEC = CustomPacketPayload.codec((msg, buf) -> {
      int n = Math.min(msg.enlisted.size(), 512);
      buf.writeVarInt(n);

      for (int i = 0; i < n; i++) {
         UUIDUtil.STREAM_CODEC.encode(buf, msg.enlisted.get(i));
      }
   }, buf -> {
      int n = Math.clamp((long)buf.readVarInt(), 0, 512);
      List<UUID> out = new ArrayList<>(Math.min(n, 64));

      for (int i = 0; i < n; i++) {
         out.add((UUID)UUIDUtil.STREAM_CODEC.decode(buf));
      }

      return new EventAlliesPayload(out);
   });

   public EventAlliesPayload(List<UUID> enlisted) {
      enlisted = List.copyOf(enlisted);
      this.enlisted = enlisted;
   }

   public Type<EventAlliesPayload> type() {
      return TYPE;
   }
}
