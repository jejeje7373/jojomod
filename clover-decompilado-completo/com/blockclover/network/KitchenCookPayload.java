package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;

public record KitchenCookPayload(int entityId, String recipe, int index, int beats, int held, long changed, long hold, long ready, boolean late)
   implements CustomPacketPayload {
   public static final Type<KitchenCookPayload> TYPE = new Type(BlockClover.id("kitchen_cook"));
   public static final StreamCodec<FriendlyByteBuf, KitchenCookPayload> STREAM_CODEC = CustomPacketPayload.codec(
      KitchenCookPayload::write, KitchenCookPayload::read
   );

   private static KitchenCookPayload read(FriendlyByteBuf buf) {
      return new KitchenCookPayload(
         buf.readVarInt(),
         buf.readUtf(48),
         buf.readVarInt(),
         buf.readVarInt(),
         buf.readVarInt(),
         buf.readVarLong(),
         buf.readVarLong(),
         buf.readVarLong(),
         buf.readBoolean()
      );
   }

   private void write(FriendlyByteBuf buf) {
      buf.writeVarInt(this.entityId);
      buf.writeUtf(this.recipe, 48);
      buf.writeVarInt(this.index);
      buf.writeVarInt(this.beats);
      buf.writeVarInt(this.held);
      buf.writeVarLong(this.changed);
      buf.writeVarLong(this.hold);
      buf.writeVarLong(this.ready);
      buf.writeBoolean(this.late);
   }

   public Type<KitchenCookPayload> type() {
      return TYPE;
   }

   public double held(double now) {
      return this.hold >= 0L ? Math.max(0.0, now - this.hold) : this.held;
   }
}
