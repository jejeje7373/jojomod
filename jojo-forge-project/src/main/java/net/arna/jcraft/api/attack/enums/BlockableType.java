package net.arna.jcraft.api.attack.enums;

import com.mojang.serialization.Codec;
import net.arna.jcraft.common.util.JCodecUtils;

public enum BlockableType {
   BLOCKABLE(false, false),
   NON_BLOCKABLE(true, true),
   NON_BLOCKABLE_EFFECTS_ONLY(false, true);

   public static final Codec<BlockableType> CODEC = JCodecUtils.createEnumCodec(BlockableType.class);
   private final boolean nonBlockable;
   private final boolean nonBlockableEffects;

   private BlockableType(final boolean nonBlockable, final boolean nonBlockableEffects) {
      this.nonBlockable = nonBlockable;
      this.nonBlockableEffects = nonBlockableEffects;
   }

   public boolean isNonBlockable() {
      return this.nonBlockable;
   }

   public boolean isNonBlockableEffects() {
      return this.nonBlockableEffects;
   }
}
