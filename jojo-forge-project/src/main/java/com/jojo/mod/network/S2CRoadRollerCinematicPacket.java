package com.jojo.mod.network;

import com.jojo.mod.client.event.RoadRollerClientMovement;
import com.jojo.mod.stand.theworld.TheWorldRoadRollerMotion;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CRoadRollerCinematicPacket(
   boolean active,
   UUID casterUuid,
   int sequenceAge,
   double startX,
   double startY,
   double startZ,
   double targetX,
   double targetY,
   double targetZ,
   double leapY,
   double apexY,
   double revealRollerY,
   float authoredYaw
) {
   public static S2CRoadRollerCinematicPacket start(UUID casterUuid, TheWorldRoadRollerMotion.MotionPlan plan, int sequenceAge) {
      return new S2CRoadRollerCinematicPacket(
         true,
         casterUuid,
         Math.max(0, sequenceAge),
         plan.start().x,
         plan.start().y,
         plan.start().z,
         plan.target().x,
         plan.target().y,
         plan.target().z,
         plan.leapY(),
         plan.apexY(),
         plan.revealRollerY(),
         plan.yaw()
      );
   }

   public static S2CRoadRollerCinematicPacket stop(UUID casterUuid) {
      return new S2CRoadRollerCinematicPacket(false, casterUuid, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0F);
   }

   public TheWorldRoadRollerMotion.MotionPlan motionPlan() {
      return new TheWorldRoadRollerMotion.MotionPlan(
         new Vec3(this.startX, this.startY, this.startZ),
         new Vec3(this.targetX, this.targetY, this.targetZ),
         this.leapY,
         this.apexY,
         this.revealRollerY,
         this.authoredYaw
      );
   }

   public static void encode(S2CRoadRollerCinematicPacket packet, FriendlyByteBuf buffer) {
      buffer.writeBoolean(packet.active());
      buffer.writeUUID(packet.casterUuid());
      buffer.writeVarInt(Math.max(0, packet.sequenceAge()));
      if (packet.active()) {
         buffer.writeDouble(packet.startX());
         buffer.writeDouble(packet.startY());
         buffer.writeDouble(packet.startZ());
         buffer.writeDouble(packet.targetX());
         buffer.writeDouble(packet.targetY());
         buffer.writeDouble(packet.targetZ());
         buffer.writeDouble(packet.leapY());
         buffer.writeDouble(packet.apexY());
         buffer.writeDouble(packet.revealRollerY());
         buffer.writeFloat(packet.authoredYaw());
      }
   }

   public static S2CRoadRollerCinematicPacket decode(FriendlyByteBuf buffer) {
      boolean active = buffer.readBoolean();
      UUID casterUuid = buffer.readUUID();
      int sequenceAge = Math.max(0, buffer.readVarInt());
      return !active
         ? stop(casterUuid)
         : new S2CRoadRollerCinematicPacket(
            true,
            casterUuid,
            sequenceAge,
            buffer.readDouble(),
            buffer.readDouble(),
            buffer.readDouble(),
            buffer.readDouble(),
            buffer.readDouble(),
            buffer.readDouble(),
            buffer.readDouble(),
            buffer.readDouble(),
            buffer.readDouble(),
            buffer.readFloat()
         );
   }

   public static void handle(S2CRoadRollerCinematicPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> RoadRollerClientMovement.handleForcedCinematic(packet)));
      context.setPacketHandled(true);
   }
}
