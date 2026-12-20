package com.jojo.mod.network;

import com.jojo.mod.client.finale.RaceFinaleClientDirector;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

/**
 * Paquete server -> client para iniciar o detener la cinematica puramente client-side
 * del tramo final de la Steel Ball Run, incluyendo los waypoints A* para la spline Catmull-Rom.
 */
public record S2CRaceFinaleStartPacket(
   boolean active,
   String winnerName,
   int winnerSlot,
   float startSeconds,
   Vec3 originPos,
   Vec3 raceDir,
   Vec3 finishPos,
   List<Vec3> splineWaypoints,
   boolean debugMode
) {
   public static S2CRaceFinaleStartPacket start(
      String winnerName,
      int winnerSlot,
      float startSeconds,
      Vec3 originPos,
      Vec3 raceDir,
      Vec3 finishPos,
      List<Vec3> splineWaypoints,
      boolean debugMode
   ) {
      List<Vec3> safeWaypoints = splineWaypoints == null ? List.of() : List.copyOf(splineWaypoints);
      return new S2CRaceFinaleStartPacket(
         true,
         winnerName == null ? "Johnny" : winnerName,
         winnerSlot,
         startSeconds,
         originPos == null ? Vec3.ZERO : originPos,
         raceDir == null ? new Vec3(0.0, 0.0, 1.0) : raceDir,
         finishPos == null ? Vec3.ZERO : finishPos,
         safeWaypoints,
         debugMode
      );
   }

   public static S2CRaceFinaleStartPacket stop() {
      return new S2CRaceFinaleStartPacket(false, "", 0, 0.0F, Vec3.ZERO, new Vec3(0.0, 0.0, 1.0), Vec3.ZERO, List.of(), false);
   }

   public static void encode(S2CRaceFinaleStartPacket pkt, FriendlyByteBuf buf) {
      buf.writeBoolean(pkt.active);
      buf.writeUtf(pkt.winnerName, 64);
      buf.writeInt(pkt.winnerSlot);
      buf.writeFloat(pkt.startSeconds);
      writeVec3(buf, pkt.originPos);
      writeVec3(buf, pkt.raceDir);
      writeVec3(buf, pkt.finishPos);
      List<Vec3> wps = pkt.splineWaypoints == null ? List.of() : pkt.splineWaypoints;
      int count = Math.min(256, wps.size());
      buf.writeVarInt(count);
      for (int i = 0; i < count; i++) {
         writeVec3(buf, wps.get(i));
      }
      buf.writeBoolean(pkt.debugMode);
   }

   public static S2CRaceFinaleStartPacket decode(FriendlyByteBuf buf) {
      boolean active = buf.readBoolean();
      String winnerName = buf.readUtf(64);
      int winnerSlot = buf.readInt();
      float startSeconds = buf.readFloat();
      Vec3 originPos = readVec3(buf);
      Vec3 raceDir = readVec3(buf);
      Vec3 finishPos = readVec3(buf);
      int count = Math.max(0, Math.min(256, buf.readVarInt()));
      List<Vec3> wps = new ArrayList<>(count);
      for (int i = 0; i < count; i++) {
         wps.add(readVec3(buf));
      }
      boolean debugMode = buf.readBoolean();
      return new S2CRaceFinaleStartPacket(active, winnerName, winnerSlot, startSeconds, originPos, raceDir, finishPos, wps, debugMode);
   }

   public static void handle(S2CRaceFinaleStartPacket pkt, Supplier<Context> contextSupplier) {
      Context ctx = contextSupplier.get();
      ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> RaceFinaleClientDirector.handlePacket(pkt)));
      ctx.setPacketHandled(true);
   }

   private static void writeVec3(FriendlyByteBuf buf, Vec3 v) {
      buf.writeDouble(v.x);
      buf.writeDouble(v.y);
      buf.writeDouble(v.z);
   }

   private static Vec3 readVec3(FriendlyByteBuf buf) {
      return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
   }
}
