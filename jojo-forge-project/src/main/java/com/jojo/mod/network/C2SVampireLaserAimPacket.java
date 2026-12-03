package com.jojo.mod.network;

import com.jojo.mod.vampire.skill.impl.LaserSkill;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent.Context;

public record C2SVampireLaserAimPacket(double originX, double originY, double originZ, float directionX, float directionY, float directionZ, float bodyYaw) {
   public static void encode(C2SVampireLaserAimPacket packet, FriendlyByteBuf buffer) {
      buffer.writeDouble(packet.originX());
      buffer.writeDouble(packet.originY());
      buffer.writeDouble(packet.originZ());
      buffer.writeFloat(packet.directionX());
      buffer.writeFloat(packet.directionY());
      buffer.writeFloat(packet.directionZ());
      buffer.writeFloat(packet.bodyYaw());
   }

   public static C2SVampireLaserAimPacket decode(FriendlyByteBuf buffer) {
      return new C2SVampireLaserAimPacket(
         buffer.readDouble(), buffer.readDouble(), buffer.readDouble(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat()
      );
   }

   public static void handle(C2SVampireLaserAimPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      ServerPlayer sender = context.getSender();
      context.enqueueWork(
         () -> {
            if (sender != null) {
               LaserSkill.acceptClientAim(
                  sender,
                  new Vec3(packet.originX(), packet.originY(), packet.originZ()),
                  new Vec3((double)packet.directionX(), (double)packet.directionY(), (double)packet.directionZ()),
                  packet.bodyYaw()
               );
            }
         }
      );
      context.setPacketHandled(true);
   }
}
