package com.blockclover.network;

import com.blockclover.BlockClover;
import com.blockclover.combat.clash.ClashContacts;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.world.phys.Vec3;

public record SpellContactPayload(SpellContactPayload.Kind kind, ClashContacts.Key a, ClashContacts.Key b, Vec3 pos, long tick, float value)
   implements CustomPacketPayload {
   public static final Type<SpellContactPayload> TYPE = new Type(BlockClover.id("spell_contact"));
   public static final StreamCodec<FriendlyByteBuf, SpellContactPayload> CODEC = CustomPacketPayload.codec(
      (p, b) -> {
         b.writeEnum(p.kind);
         key(b, p.a);
         key(b, p.b);
         b.writeDouble(p.pos.x);
         b.writeDouble(p.pos.y);
         b.writeDouble(p.pos.z);
         b.writeVarLong(p.tick);
         b.writeFloat(p.value);
      },
      b -> new SpellContactPayload(
         (SpellContactPayload.Kind)b.readEnum(SpellContactPayload.Kind.class),
         key(b),
         key(b),
         new Vec3(b.readDouble(), b.readDouble(), b.readDouble()),
         b.readVarLong(),
         b.readFloat()
      )
   );

   private static void key(FriendlyByteBuf b, ClashContacts.Key k) {
      b.writeVarInt(k.entity());
      b.writeUtf(k.move(), 64);
      b.writeVarLong(k.start());
      b.writeVarInt(k.index());
   }

   private static ClashContacts.Key key(FriendlyByteBuf b) {
      return new ClashContacts.Key(b.readVarInt(), b.readUtf(64), b.readVarLong(), b.readVarInt());
   }

   public Type<SpellContactPayload> type() {
      return TYPE;
   }

   public static enum Kind {
      TIE,
      WIN,
      CUT,
      BARRIER_HIT,
      BARRIER_BREAK,
      UNION,
      WAVE_TIE,
      WAVE_WIN,
      ZONE_HOLD,
      BREACH,
      MELT,
      DOUSE,
      SKIM,
      ZONE_CUT,
      DEFLECT,
      RETURN_HIT;
   }
}
