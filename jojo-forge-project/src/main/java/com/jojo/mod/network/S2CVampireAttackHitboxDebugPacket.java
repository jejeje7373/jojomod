package com.jojo.mod.network;

import com.jojo.mod.client.network.VampireClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public final class S2CVampireAttackHitboxDebugPacket {
   private final double minX;
   private final double minY;
   private final double minZ;
   private final double maxX;
   private final double maxY;
   private final double maxZ;
   private final boolean finisher;
   private final int durationTicks;

   public S2CVampireAttackHitboxDebugPacket(AABB box, boolean finisher, int durationTicks) {
      this(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, finisher, durationTicks);
   }

   public S2CVampireAttackHitboxDebugPacket(double minX, double minY, double minZ, double maxX, double maxY, double maxZ, boolean finisher, int durationTicks) {
      this.minX = minX;
      this.minY = minY;
      this.minZ = minZ;
      this.maxX = maxX;
      this.maxY = maxY;
      this.maxZ = maxZ;
      this.finisher = finisher;
      this.durationTicks = Math.max(1, durationTicks);
   }

   public AABB box() {
      return new AABB(this.minX, this.minY, this.minZ, this.maxX, this.maxY, this.maxZ);
   }

   public boolean finisher() {
      return this.finisher;
   }

   public int durationTicks() {
      return this.durationTicks;
   }

   public static void encode(S2CVampireAttackHitboxDebugPacket packet, FriendlyByteBuf buffer) {
      buffer.writeDouble(packet.minX);
      buffer.writeDouble(packet.minY);
      buffer.writeDouble(packet.minZ);
      buffer.writeDouble(packet.maxX);
      buffer.writeDouble(packet.maxY);
      buffer.writeDouble(packet.maxZ);
      buffer.writeBoolean(packet.finisher);
      buffer.writeVarInt(packet.durationTicks);
   }

   public static S2CVampireAttackHitboxDebugPacket decode(FriendlyByteBuf buffer) {
      return new S2CVampireAttackHitboxDebugPacket(
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readDouble(),
         buffer.readBoolean(),
         buffer.readVarInt()
      );
   }

   public static void handle(S2CVampireAttackHitboxDebugPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> VampireClientPacketHandlers.handleVampireAttackHitboxDebug(packet)));
      context.setPacketHandled(true);
   }
}
