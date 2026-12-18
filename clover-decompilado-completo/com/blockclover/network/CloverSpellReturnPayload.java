package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.combat.clash.ClashContacts;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record CloverSpellReturnPayload(
   CloverSpellReturnPayload.Outcome outcome, ClashContacts.Key incoming, int wielder, long startTick, Vec3 position, Vec3 velocity, double range, double radius
) implements CustomPacketPayload {
   public static final Type<CloverSpellReturnPayload> TYPE = new Type(BlockClover.id("spell_return"));
   public static final StreamCodec<FriendlyByteBuf, CloverSpellReturnPayload> CODEC = CustomPacketPayload.codec(
      (p, b) -> {
         b.writeEnum(p.outcome);
         b.writeVarInt(p.incoming.entity());
         b.writeUtf(p.incoming.move(), 64);
         b.writeVarLong(p.incoming.start());
         b.writeVarInt(p.incoming.index());
         b.writeVarInt(p.wielder);
         b.writeVarLong(p.startTick);
         Vec3.STREAM_CODEC.encode(b, p.position);
         Vec3.STREAM_CODEC.encode(b, p.velocity);
         b.writeDouble(p.range);
         b.writeDouble(p.radius);
      },
      b -> new CloverSpellReturnPayload(
         (CloverSpellReturnPayload.Outcome)b.readEnum(CloverSpellReturnPayload.Outcome.class),
         new ClashContacts.Key(b.readVarInt(), b.readUtf(64), b.readVarLong(), b.readVarInt()),
         b.readVarInt(),
         b.readVarLong(),
         (Vec3)Vec3.STREAM_CODEC.decode(b),
         (Vec3)Vec3.STREAM_CODEC.decode(b),
         b.readDouble(),
         b.readDouble()
      )
   );

   public CloverSpellReturnPayload stop(CloverSpellReturnPayload.Outcome why, Vec3 at) {
      return new CloverSpellReturnPayload(why, this.incoming, this.wielder, this.startTick, at, this.velocity, this.range, this.radius);
   }

   public Type<CloverSpellReturnPayload> type() {
      return TYPE;
   }

   public static enum Outcome {
      LAUNCH,
      HIT,
      BLOCK,
      MISS;
   }
}
