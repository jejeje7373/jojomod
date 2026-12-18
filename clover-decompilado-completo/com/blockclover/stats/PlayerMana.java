package com.blockclover.stats;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public final class PlayerMana {
   public static final double UNSET = -1.0;
   public static final MapCodec<PlayerMana> CODEC = RecordCodecBuilder.mapCodec(
      instance -> instance.group(Codec.DOUBLE.optionalFieldOf("current", -1.0).forGetter(mana -> mana.current)).apply(instance, PlayerMana::new)
   );
   public static final StreamCodec<RegistryFriendlyByteBuf, PlayerMana> STREAM_CODEC = StreamCodec.of((buf, mana) -> {
      ByteBufCodecs.DOUBLE.encode(buf, mana.current);
      ByteBufCodecs.BOOL.encode(buf, mana.exhausted);
      ByteBufCodecs.VAR_LONG.encode(buf, mana.exhaustedUntil);
   }, buf -> {
      PlayerMana mana = new PlayerMana((Double)ByteBufCodecs.DOUBLE.decode(buf));
      mana.exhausted = (Boolean)ByteBufCodecs.BOOL.decode(buf);
      mana.exhaustedUntil = (Long)ByteBufCodecs.VAR_LONG.decode(buf);
      return mana;
   });
   double current;
   long exhaustedUntil;
   boolean exhausted;
   long lastSyncTick;
   double lastSyncValue = Double.NaN;

   public PlayerMana() {
      this(-1.0);
   }

   private PlayerMana(double current) {
      this.current = current;
   }

   public double current() {
      return Math.max(0.0, this.current);
   }

   public boolean exhausted() {
      return this.exhausted;
   }

   public long exhaustedUntil() {
      return this.exhaustedUntil;
   }
}
