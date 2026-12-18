package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.loot.RoadTrinkets;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record EquipTrinketPayload(String slot, String instance) implements CustomPacketPayload {
   public static final Type<EquipTrinketPayload> TYPE = new Type(BlockClover.id("equip_trinket"));
   public static final StreamCodec<ByteBuf, EquipTrinketPayload> CODEC = StreamCodec.composite(
      ByteBufCodecs.stringUtf8(12), EquipTrinketPayload::slot, ByteBufCodecs.stringUtf8(64), EquipTrinketPayload::instance, EquipTrinketPayload::new
   );

   public static void handle(EquipTrinketPayload msg, IPayloadContext ctx) {
      if (ctx.player() instanceof ServerPlayer player) {
         RoadTrinkets.equip(player, msg.slot, msg.instance);
      }
   }

   public Type<EquipTrinketPayload> type() {
      return TYPE;
   }
}
