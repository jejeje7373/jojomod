package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverUnrealSword;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record TestSwordSwingPayload(float yaw, int handSlot, int equipmentEpoch, int targetId, int holdTicks) implements CustomPacketPayload {
   public static final Type<TestSwordSwingPayload> TYPE = new Type(BlockClover.id("test_sword_swing"));
   public static final StreamCodec<ByteBuf, TestSwordSwingPayload> STREAM_CODEC = StreamCodec.of(
      (buf, value) -> buf.writeFloat(value.yaw)
         .writeByte(value.handSlot)
         .writeInt(value.equipmentEpoch)
         .writeInt(value.targetId)
         .writeByte(Math.clamp((long)value.holdTicks, 0, 127)),
      buf -> new TestSwordSwingPayload(buf.readFloat(), buf.readByte(), buf.readInt(), buf.readInt(), buf.readByte())
   );

   public TestSwordSwingPayload(float yaw, int handSlot, int equipmentEpoch) {
      this(yaw, handSlot, equipmentEpoch, -1);
   }

   public TestSwordSwingPayload(float yaw, int handSlot, int equipmentEpoch, int targetId) {
      this(yaw, handSlot, equipmentEpoch, targetId, 0);
   }

   public Type<TestSwordSwingPayload> type() {
      return TYPE;
   }

   public boolean validFor(int selectedSlot) {
      return this.handSlot == selectedSlot && Float.isFinite(this.yaw);
   }

   public static void handle(TestSwordSwingPayload request, IPayloadContext context) {
      context.enqueueWork(() -> {
         if (context.player() instanceof ServerPlayer player && request.validFor(player.getInventory().getSelectedSlot())) {
            CloverUnrealSword.swing(player, request.yaw, request.equipmentEpoch, request.targetId, request.holdTicks);
         }
      });
   }
}
