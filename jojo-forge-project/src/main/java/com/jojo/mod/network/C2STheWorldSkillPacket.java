package com.jojo.mod.network;

import com.jojo.mod.sequence.StandArrowServerSequence;
import com.jojo.mod.sequence.StoneMaskServerSequence;
import com.jojo.mod.stand.theworld.TheWorldCombatRuntime;
import java.util.function.Supplier;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkEvent.Context;

public final class C2STheWorldSkillPacket {
   public static final byte PRESS = 0;
   public static final byte START = 1;
   public static final byte STOP = 2;
   private final int slot;
   private final byte action;
   private final boolean hasAimRay;
   private final Vec3 aimStart;
   private final Vec3 aimDirection;
   private final int aimedEntityId;

   public C2STheWorldSkillPacket(int slot, byte action) {
      this(slot, action, false, Vec3.ZERO, Vec3.ZERO, -1);
   }

   public C2STheWorldSkillPacket(int slot, byte action, Vec3 aimStart, Vec3 aimDirection, int aimedEntityId) {
      this(slot, action, true, aimStart, aimDirection, aimedEntityId);
   }

   private C2STheWorldSkillPacket(int slot, byte action, boolean hasAimRay, Vec3 aimStart, Vec3 aimDirection, int aimedEntityId) {
      this.slot = slot;
      this.action = action;
      this.hasAimRay = hasAimRay;
      this.aimStart = aimStart == null ? Vec3.ZERO : aimStart;
      this.aimDirection = aimDirection == null ? Vec3.ZERO : aimDirection;
      this.aimedEntityId = aimedEntityId;
   }

   public static void encode(C2STheWorldSkillPacket packet, FriendlyByteBuf buffer) {
      buffer.writeByte(packet.slot);
      buffer.writeByte(packet.action);
      buffer.writeBoolean(packet.hasAimRay);
      if (packet.hasAimRay) {
         buffer.writeDouble(packet.aimStart.x);
         buffer.writeDouble(packet.aimStart.y);
         buffer.writeDouble(packet.aimStart.z);
         buffer.writeDouble(packet.aimDirection.x);
         buffer.writeDouble(packet.aimDirection.y);
         buffer.writeDouble(packet.aimDirection.z);
         buffer.writeVarInt(packet.aimedEntityId + 1);
      }
   }

   public static C2STheWorldSkillPacket decode(FriendlyByteBuf buffer) {
      int slot = buffer.readByte();
      byte action = buffer.readByte();
      boolean hasAimRay = buffer.readBoolean();
      if (!hasAimRay) {
         return new C2STheWorldSkillPacket(slot, action);
      } else {
         Vec3 aimStart = new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
         Vec3 aimDirection = new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
         int aimedEntityId = buffer.readVarInt() - 1;
         return new C2STheWorldSkillPacket(slot, action, true, aimStart, aimDirection, aimedEntityId);
      }
   }

   public static void handle(C2STheWorldSkillPacket packet, Supplier<Context> contextSupplier) {
      Context context = contextSupplier.get();
      context.enqueueWork(
         () -> {
            ServerPlayer player = context.getSender();
            if (player != null && !StoneMaskServerSequence.isActive(player) && !StandArrowServerSequence.isActive(player)) {
               TheWorldCombatRuntime.handleSkillInput(
                  player,
                  packet.slot,
                  packet.action,
                  packet.hasAimRay ? packet.aimStart : null,
                  packet.hasAimRay ? packet.aimDirection : null,
                  packet.hasAimRay ? packet.aimedEntityId : -1
               );
            }
         }
      );
      context.setPacketHandled(true);
   }
}
