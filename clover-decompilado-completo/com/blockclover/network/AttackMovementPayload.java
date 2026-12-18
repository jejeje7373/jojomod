package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverMeleeCombo;
import com.blockclover.magic.CloverUnrealSword;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record AttackMovementPayload(boolean sword, long start, int part) implements CustomPacketPayload {
   public static final Type<AttackMovementPayload> TYPE = new Type(BlockClover.id("attack_movement"));
   public static final StreamCodec<ByteBuf, AttackMovementPayload> CODEC = StreamCodec.of(
      (b, p) -> b.writeBoolean(p.sword).writeLong(p.start).writeByte(p.part), b -> new AttackMovementPayload(b.readBoolean(), b.readLong(), b.readByte())
   );

   public Type<AttackMovementPayload> type() {
      return TYPE;
   }

   public static void handle(AttackMovementPayload p, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player) {
            if (p.sword) {
               CloverUnrealSword.requestMovement(player, p.start, p.part);
            } else {
               CloverMeleeCombo.requestMovement(player, p.start, p.part);
            }
         }
      });
   }
}
