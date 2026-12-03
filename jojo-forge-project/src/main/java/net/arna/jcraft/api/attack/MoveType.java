package net.arna.jcraft.api.attack;

import com.mojang.serialization.Codec;
import lombok.NonNull;
import net.arna.jcraft.api.attack.moves.AbstractMove;

public interface MoveType<M extends AbstractMove<? extends M, ?>> {
   @NonNull
   Codec<M> getCodec();

   @SuppressWarnings("unchecked")
   default <M1 extends AbstractMove<? extends M1, ?>> MoveType<M1> cast() {
      return (MoveType<M1>)this;
   }
}
