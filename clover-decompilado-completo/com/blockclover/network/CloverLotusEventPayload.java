package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public record CloverLotusEventPayload(int casterId, String move, long start, String event, int targetId, Vec3 pos, int value, long tick)
   implements CustomPacketPayload {
   public static final Type<CloverLotusEventPayload> TYPE = new Type(BlockClover.id("lotus_event"));
   public static final StreamCodec<FriendlyByteBuf, CloverLotusEventPayload> CODEC = CustomPacketPayload.codec(
      (p, buf) -> {
         buf.writeVarInt(p.casterId);
         buf.writeUtf(p.move, 80);
         buf.writeVarLong(p.start);
         buf.writeUtf(p.event, 24);
         buf.writeVarInt(p.targetId);
         buf.writeDouble(p.pos.x);
         buf.writeDouble(p.pos.y);
         buf.writeDouble(p.pos.z);
         buf.writeVarInt(p.value);
         buf.writeVarLong(p.tick);
      },
      buf -> new CloverLotusEventPayload(
         buf.readVarInt(),
         buf.readUtf(80),
         buf.readVarLong(),
         buf.readUtf(24),
         buf.readVarInt(),
         new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
         buf.readVarInt(),
         buf.readVarLong()
      )
   );

   public static void send(LivingEntity owner, String move, long start, String event, @Nullable LivingEntity target, Vec3 pos, int value) {
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(
         owner,
         new CloverLotusEventPayload(owner.getId(), move, start, event, target == null ? -1 : target.getId(), pos, value, owner.level().getGameTime()),
         new CustomPacketPayload[0]
      );
   }

   public static void sendTo(
      ServerPlayer tracker, LivingEntity owner, String move, long start, String event, @Nullable LivingEntity target, Vec3 pos, int value
   ) {
      sendTo(tracker, owner, move, start, event, target, pos, value, owner.level().getGameTime());
   }

   public static void sendTo(
      ServerPlayer tracker, LivingEntity owner, String move, long start, String event, @Nullable LivingEntity target, Vec3 pos, int value, long occurredAt
   ) {
      PacketDistributor.sendToPlayer(
         tracker,
         new CloverLotusEventPayload(owner.getId(), move, start, event, target == null ? -1 : target.getId(), pos, value, occurredAt),
         new CustomPacketPayload[0]
      );
   }

   public Type<CloverLotusEventPayload> type() {
      return TYPE;
   }
}
