package com.jojo.mod.network;

import com.jojo.mod.client.network.TuskClientPacketHandlers;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent.Context;

public record S2CSyncTuskDataPacket(
   boolean owned,
   int unlockedAct,
   int currentAct,
   int rightNails,
   int leftNails,
   boolean activeRightArm,
   int primaryCooldown,
   int volleyCooldown,
   int glideCooldown,
   int act4RemoteRushCooldown,
   int act4BarrageCooldown,
   byte skillLockState
) {
   public static final byte SKILL_LOCK_NONE = 0;
   public static final byte SKILL_LOCK_SUMMON = 1;
   public static final byte SKILL_LOCK_ACT4_X = 2;
   public static final byte SKILL_LOCK_ACT4_V = 3;
   public static final byte SKILL_LOCK_HERBAL_TEA = 4;

   public static void encode(S2CSyncTuskDataPacket packet, FriendlyByteBuf buffer) {
      buffer.writeBoolean(packet.owned);
      buffer.writeByte(packet.unlockedAct);
      buffer.writeByte(packet.currentAct);
      buffer.writeByte(packet.rightNails);
      buffer.writeByte(packet.leftNails);
      buffer.writeBoolean(packet.activeRightArm);
      buffer.writeVarInt(Math.max(0, packet.primaryCooldown));
      buffer.writeVarInt(Math.max(0, packet.volleyCooldown));
      buffer.writeVarInt(Math.max(0, packet.glideCooldown));
      buffer.writeVarInt(Math.max(0, packet.act4RemoteRushCooldown));
      buffer.writeVarInt(Math.max(0, packet.act4BarrageCooldown));
      buffer.writeByte(sanitizeSkillLock(packet.skillLockState));
   }

   public static S2CSyncTuskDataPacket decode(FriendlyByteBuf buffer) {
      return new S2CSyncTuskDataPacket(
         buffer.readBoolean(),
         Math.max(0, Math.min(4, buffer.readUnsignedByte())),
         Math.max(0, Math.min(4, buffer.readUnsignedByte())),
         Math.max(0, Math.min(5, buffer.readUnsignedByte())),
         Math.max(0, Math.min(5, buffer.readUnsignedByte())),
         buffer.readBoolean(),
         Math.max(0, buffer.readVarInt()),
         Math.max(0, buffer.readVarInt()),
         Math.max(0, buffer.readVarInt()),
         Math.max(0, buffer.readVarInt()),
         Math.max(0, buffer.readVarInt()),
         sanitizeSkillLock(buffer.readByte())
      );
   }

   private static byte sanitizeSkillLock(byte state) {
      return state >= 0 && state <= 4 ? state : 0;
   }

   public static void handle(S2CSyncTuskDataPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TuskClientPacketHandlers.handleSync(packet)));
      context.setPacketHandled(true);
   }
}
