package com.jojo.mod.network;

import com.jojo.mod.client.cinematic.RaceCinematicClientState;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

/**
 * Paquete S2C para iniciar o detener en el cliente las cinemáticas nativas
 * de la carrera Steel Ball Run y evoluciones de Tusk.
 */
public record S2CRaceCinematicPacket(
   boolean active,
   byte sceneId,
   int durationTicks,
   double anchorAX,
   double anchorAY,
   double anchorAZ,
   double anchorBX,
   double anchorBY,
   double anchorBZ,
   double anchorCX,
   double anchorCY,
   double anchorCZ,
   int entityId0,
   int entityId1,
   int entityId2,
   int entityId3,
   int entityId4,
   int entityId5,
   int entityId6,
   int extraFlags
) {
   public static S2CRaceCinematicPacket start(
      byte sceneId,
      int durationTicks,
      Vec3 anchorA,
      Vec3 anchorB,
      Vec3 anchorC,
      int entityId0,
      int entityId1,
      int entityId2
   ) {
      return start(sceneId, durationTicks, anchorA, anchorB, anchorC, entityId0, entityId1, entityId2, -1, -1, -1, -1, 0);
   }

   public static S2CRaceCinematicPacket start(
      byte sceneId,
      int durationTicks,
      Vec3 anchorA,
      Vec3 anchorB,
      Vec3 anchorC,
      int entityId0,
      int entityId1,
      int entityId2,
      int entityId3
   ) {
      return start(sceneId, durationTicks, anchorA, anchorB, anchorC, entityId0, entityId1, entityId2, entityId3, -1, -1, -1, 0);
   }

   public static S2CRaceCinematicPacket start(
      byte sceneId,
      int durationTicks,
      Vec3 anchorA,
      Vec3 anchorB,
      Vec3 anchorC,
      int entityId0,
      int entityId1,
      int entityId2,
      int entityId3,
      int entityId4,
      int entityId5,
      int entityId6,
      int extraFlags
   ) {
      Vec3 a = anchorA != null ? anchorA : Vec3.ZERO;
      Vec3 b = anchorB != null ? anchorB : Vec3.ZERO;
      Vec3 c = anchorC != null ? anchorC : Vec3.ZERO;
      return new S2CRaceCinematicPacket(
         true,
         sceneId,
         Math.max(1, durationTicks),
         a.x,
         a.y,
         a.z,
         b.x,
         b.y,
         b.z,
         c.x,
         c.y,
         c.z,
         entityId0,
         entityId1,
         entityId2,
         entityId3,
         entityId4,
         entityId5,
         entityId6,
         extraFlags
      );
   }

   public static S2CRaceCinematicPacket stop() {
      return new S2CRaceCinematicPacket(false, (byte)0, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, -1, -1, -1, -1, -1, -1, -1, 0);
   }

   public Vec3 anchorA() {
      return new Vec3(this.anchorAX, this.anchorAY, this.anchorAZ);
   }

   public Vec3 anchorB() {
      return new Vec3(this.anchorBX, this.anchorBY, this.anchorBZ);
   }

   public Vec3 anchorC() {
      return new Vec3(this.anchorCX, this.anchorCY, this.anchorCZ);
   }

   public static void encode(S2CRaceCinematicPacket packet, FriendlyByteBuf buffer) {
      buffer.writeBoolean(packet.active());
      buffer.writeByte(packet.sceneId());
      buffer.writeVarInt(Math.max(0, packet.durationTicks()));
      if (packet.active()) {
         buffer.writeDouble(packet.anchorAX());
         buffer.writeDouble(packet.anchorAY());
         buffer.writeDouble(packet.anchorAZ());
         buffer.writeDouble(packet.anchorBX());
         buffer.writeDouble(packet.anchorBY());
         buffer.writeDouble(packet.anchorBZ());
         buffer.writeDouble(packet.anchorCX());
         buffer.writeDouble(packet.anchorCY());
         buffer.writeDouble(packet.anchorCZ());
         buffer.writeInt(packet.entityId0());
         buffer.writeInt(packet.entityId1());
         buffer.writeInt(packet.entityId2());
         buffer.writeInt(packet.entityId3());
         buffer.writeInt(packet.entityId4());
         buffer.writeInt(packet.entityId5());
         buffer.writeInt(packet.entityId6());
         buffer.writeInt(packet.extraFlags());
      }
   }

   public static S2CRaceCinematicPacket decode(FriendlyByteBuf buffer) {
      boolean active = buffer.readBoolean();
      byte sceneId = buffer.readByte();
      int durationTicks = Math.max(0, buffer.readVarInt());
      if (!active) {
         return stop();
      }
      return new S2CRaceCinematicPacket(
         true,
         sceneId,
         durationTicks,
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readInt(),
         buffer.readInt(),
         buffer.readInt(),
         buffer.readInt(),
         buffer.readInt(),
         buffer.readInt(),
         buffer.readInt(),
         buffer.readInt()
      );
   }

   public static void handle(S2CRaceCinematicPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> RaceCinematicClientState.handlePacket(packet)));
      context.setPacketHandled(true);
   }
}
