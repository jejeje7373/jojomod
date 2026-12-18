package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverSwordGuard;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record TestSwordStancePayload(boolean down, int slot, int equipmentEpoch) implements CustomPacketPayload {
   public static final Type<TestSwordStancePayload> TYPE = new Type(BlockClover.id("test_sword_stance"));
   public static final StreamCodec<ByteBuf, TestSwordStancePayload> STREAM_CODEC = StreamCodec.of(
      (buf, p) -> buf.writeBoolean(p.down).writeByte(p.slot).writeInt(p.equipmentEpoch),
      buf -> new TestSwordStancePayload(buf.readBoolean(), buf.readByte(), buf.readInt())
   );

   public Type<TestSwordStancePayload> type() {
      return TYPE;
   }

   public static void handle(TestSwordStancePayload request, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player) {
            CloverSwordGuard.input(player, request.down, request.slot, request.equipmentEpoch);
         }
      });
   }
}
