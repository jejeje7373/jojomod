package com.jojo.mod.network;

import com.jojo.mod.client.effect.TuskAct1ShotClientEffects;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CTuskAct1ShotVfxPacket(
   Vec3 origin, Vec3 target, boolean bluePalette, float originSphereScale, int shooterId, boolean firingRight
) {
   public S2CTuskAct1ShotVfxPacket(Vec3 origin, Vec3 target, boolean bluePalette, float originSphereScale) {
      this(origin, target, bluePalette, originSphereScale, -1, true);
   }

   public static void encode(S2CTuskAct1ShotVfxPacket packet, FriendlyByteBuf buffer) {
      writeVector(buffer, packet.origin);
      writeVector(buffer, packet.target);
      buffer.writeBoolean(packet.bluePalette);
      buffer.writeFloat(packet.originSphereScale);
      buffer.writeVarInt(packet.shooterId);
      buffer.writeBoolean(packet.firingRight);
   }

   public static S2CTuskAct1ShotVfxPacket decode(FriendlyByteBuf buffer) {
      return new S2CTuskAct1ShotVfxPacket(
         readVector(buffer), readVector(buffer), buffer.readBoolean(), buffer.readFloat(), buffer.readVarInt(), buffer.readBoolean()
      );
   }

   public static void handle(S2CTuskAct1ShotVfxPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(
         () -> DistExecutor.unsafeRunWhenOn(
               Dist.CLIENT,
               () -> () -> TuskAct1ShotClientEffects.spawn(
                     packet.origin, packet.target, packet.bluePalette, packet.originSphereScale, packet.shooterId, packet.firingRight
                  )
            )
      );
      context.setPacketHandled(true);
   }

   private static void writeVector(FriendlyByteBuf buffer, Vec3 value) {
      Vec3 safe = value == null ? Vec3.ZERO : value;
      buffer.writeDouble(safe.x);
      buffer.writeDouble(safe.y);
      buffer.writeDouble(safe.z);
   }

   private static Vec3 readVector(FriendlyByteBuf buffer) {
      return new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
   }
}
