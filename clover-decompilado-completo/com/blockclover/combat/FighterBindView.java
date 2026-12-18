package com.blockclover.combat;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;

public record FighterBindView(int entityId, long castStart) {
   public static final FighterBindView NONE = new FighterBindView(-1, 0L);
   static final StreamCodec<ByteBuf, FighterBindView> CODEC = StreamCodec.of(
      (buf, v) -> buf.writeInt(v.entityId).writeLong(v.castStart), buf -> new FighterBindView(buf.readInt(), buf.readLong())
   );

   public static FighterBindView of(LivingEntity caster) {
      FighterBindView view = (FighterBindView)caster.getExistingDataOrNull(CloverCombat.BIND);
      return view != null ? view : NONE;
   }
}
