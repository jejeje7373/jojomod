package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.encounter.FightCueOrigin;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public record CloverMagnaScorchPayload(CloverMagnaScorchPayload.Kind kind, int entityId, Vec3 position, double radius, long start, int ticks, int stacks)
   implements CustomPacketPayload {
   public static final Type<CloverMagnaScorchPayload> TYPE = new Type(BlockClover.id("magna_scorch"));
   public static final StreamCodec<FriendlyByteBuf, CloverMagnaScorchPayload> CODEC = CustomPacketPayload.codec(
      (p, buf) -> {
         buf.writeEnum(p.kind);
         buf.writeVarInt(p.entityId);
         buf.writeDouble(p.position.x);
         buf.writeDouble(p.position.y);
         buf.writeDouble(p.position.z);
         buf.writeDouble(p.radius);
         buf.writeVarLong(p.start);
         buf.writeVarInt(p.ticks);
         buf.writeByte(p.stacks);
      },
      buf -> new CloverMagnaScorchPayload(
         (CloverMagnaScorchPayload.Kind)buf.readEnum(CloverMagnaScorchPayload.Kind.class),
         buf.readVarInt(),
         new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()),
         buf.readDouble(),
         buf.readVarLong(),
         buf.readVarInt(),
         buf.readUnsignedByte()
      )
   );

   public static void send(LivingEntity owner, Vec3 position, double radius, long start, int ticks) {
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(
         owner,
         new CloverMagnaScorchPayload(CloverMagnaScorchPayload.Kind.SCORCH, owner.getId(), position, radius, start, ticks, 0),
         new CustomPacketPayload[0]
      );
   }

   public static void sendTo(ServerPlayer tracker, LivingEntity owner, Vec3 position, double radius, long start, int ticks) {
      PacketDistributor.sendToPlayer(
         tracker,
         new CloverMagnaScorchPayload(CloverMagnaScorchPayload.Kind.SCORCH, owner.getId(), position, radius, start, ticks, 0),
         new CustomPacketPayload[0]
      );
   }

   public static void flare(LivingEntity caster, LivingEntity target, int stacks, long tick) {
      CloverMagnaScorchPayload flare = new CloverMagnaScorchPayload(
         CloverMagnaScorchPayload.Kind.FLARE, target.getId(), target.position().add(0.0, target.getBbHeight() * 2.0F / 3.0F, 0.0), 0.0, tick, 24, stacks
      );
      FightCueOrigin.run(caster, () -> PacketDistributor.sendToPlayersTrackingEntityAndSelf(target, flare, new CustomPacketPayload[0]));
   }

   public static void impact(LivingEntity caster, Vec3 targetFeet, long castStart, int age) {
      PacketDistributor.sendToPlayersTrackingEntityAndSelf(
         caster,
         new CloverMagnaScorchPayload(CloverMagnaScorchPayload.Kind.IMPACT, caster.getId(), targetFeet, 0.0, castStart, age, 0),
         new CustomPacketPayload[0]
      );
   }

   public static void impactTo(ServerPlayer tracker, LivingEntity caster, Vec3 targetFeet, long castStart, int age) {
      PacketDistributor.sendToPlayer(
         tracker,
         new CloverMagnaScorchPayload(CloverMagnaScorchPayload.Kind.IMPACT, caster.getId(), targetFeet, 0.0, castStart, age, 0),
         new CustomPacketPayload[0]
      );
   }

   public Type<CloverMagnaScorchPayload> type() {
      return TYPE;
   }

   public static enum Kind {
      SCORCH,
      FLARE,
      IMPACT;
   }
}
