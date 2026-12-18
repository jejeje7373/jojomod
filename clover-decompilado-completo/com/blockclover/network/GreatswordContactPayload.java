package com.blockclover.network;

import com.blockclover.BlockClover;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record GreatswordContactPayload(int caster, long strokeTick, int strike, boolean ground, Vec3 point, boolean strained) implements CustomPacketPayload {
   public static final Type<GreatswordContactPayload> TYPE = new Type(BlockClover.id("greatsword_contact"));
   public static final StreamCodec<ByteBuf, GreatswordContactPayload> CODEC = StreamCodec.composite(
      ByteBufCodecs.VAR_INT,
      GreatswordContactPayload::caster,
      ByteBufCodecs.VAR_LONG,
      GreatswordContactPayload::strokeTick,
      ByteBufCodecs.VAR_INT,
      GreatswordContactPayload::strike,
      ByteBufCodecs.BOOL,
      GreatswordContactPayload::ground,
      Vec3.STREAM_CODEC,
      GreatswordContactPayload::point,
      ByteBufCodecs.BOOL,
      GreatswordContactPayload::strained,
      GreatswordContactPayload::new
   );

   public GreatswordContactPayload(int caster, long strokeTick, int strike, boolean ground, Vec3 point) {
      this(caster, strokeTick, strike, ground, point, false);
   }

   public Type<GreatswordContactPayload> type() {
      return TYPE;
   }
}
