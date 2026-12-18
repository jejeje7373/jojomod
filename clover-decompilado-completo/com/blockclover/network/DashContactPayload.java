package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.magic.CloverCastService;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public record DashContactPayload(int caster, long castStart, int age, Vec3 point) implements CustomPacketPayload {
   public static final String MOVE = "asta_demon_slayer_dash_slash";
   public static final Type<DashContactPayload> TYPE = new Type(BlockClover.id("dash_contact"));
   public static final StreamCodec<ByteBuf, DashContactPayload> STREAM_CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT,
      DashContactPayload::caster,
      ByteBufCodecs.VAR_LONG,
      DashContactPayload::castStart,
      ByteBufCodecs.VAR_INT,
      DashContactPayload::age,
      Vec3.STREAM_CODEC,
      DashContactPayload::point,
      DashContactPayload::new
   );

   public static void send(LivingEntity caster, Vec3 point) {
      CloverCastService.Running cast = CloverCastService.casting(caster);
      if (cast != null && "asta_demon_slayer_dash_slash".equals(cast.moveId())) {
         int age = (int)(caster.level().getGameTime() - cast.startTick());
         PacketDistributor.sendToPlayersTrackingEntityAndSelf(
            caster, new DashContactPayload(caster.getId(), cast.startTick(), age, point), new CustomPacketPayload[0]
         );
      }
   }

   public Type<DashContactPayload> type() {
      return TYPE;
   }
}
