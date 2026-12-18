package com.blockclover.network;

import com.blockclover.BlockClover;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

public record CloverMimosaEventPayload(int casterId, String move, long start, String event, int targetId, Vec3 pos, int value, long tick)
   implements CustomPacketPayload {
   public static final Type<CloverMimosaEventPayload> TYPE = new Type(BlockClover.id("mimosa_event"));
   public static final StreamCodec<FriendlyByteBuf, CloverMimosaEventPayload> CODEC = CustomPacketPayload.codec(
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
      buf -> new CloverMimosaEventPayload(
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

   private static CloverMimosaEventPayload of(
      LivingEntity owner, String move, long start, String event, @Nullable Entity target, Vec3 pos, int value, long tick
   ) {
      return new CloverMimosaEventPayload(owner.getId(), move, start, event, target == null ? -1 : target.getId(), pos, value, tick);
   }

   public static void send(LivingEntity owner, String move, long start, String event, @Nullable Entity target, Vec3 pos, int value) {
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(
         owner, of(owner, move, start, event, target, pos, value, owner.level().getGameTime()), new CustomPacketPayload[0]
      );
   }

   public static void sendTo(ServerPlayer tracker, LivingEntity owner, String move, long start, String event, @Nullable Entity target, Vec3 pos, int value) {
      sendTo(tracker, owner, move, start, event, target, pos, value, owner.level().getGameTime());
   }

   public static void sendTo(
      ServerPlayer tracker, LivingEntity owner, String move, long start, String event, @Nullable Entity target, Vec3 pos, int value, long occurredAt
   ) {
      PacketDistributor.sendToPlayer(tracker, of(owner, move, start, event, target, pos, value, occurredAt), new CustomPacketPayload[0]);
   }

   public Type<CloverMimosaEventPayload> type() {
      return TYPE;
   }
}
