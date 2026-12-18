package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverMeleeCombo;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record MeleeSwingPayload(float yaw, int slot, int targetId) implements CustomPacketPayload {
   public static final Type<MeleeSwingPayload> TYPE = new Type(BlockClover.id("melee_swing"));
   public static final StreamCodec<ByteBuf, MeleeSwingPayload> CODEC = StreamCodec.of(
      (b, p) -> b.writeFloat(p.yaw).writeByte(p.slot).writeInt(p.targetId), b -> new MeleeSwingPayload(b.readFloat(), b.readByte(), b.readInt())
   );

   public Type<MeleeSwingPayload> type() {
      return TYPE;
   }

   public static void handle(MeleeSwingPayload p, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player && p.slot == player.getInventory().getSelectedSlot()) {
            CloverMeleeCombo.press(player, p.yaw, p.targetId);
         }
      });
   }
}
