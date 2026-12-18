package com.blockclover.economy;

import com.blockclover.BlockClover;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.security.SecureRandom;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class ShopShelf extends SavedData {
   static final Codec<ShopShelf> CODEC = RecordCodecBuilder.create(
      i -> i.group(
            Codec.INT.fieldOf("seed").forGetter(s -> s.state.seed()),
            Codec.LONG.fieldOf("day").forGetter(s -> s.state.day()),
            Codec.STRING.listOf().optionalFieldOf("shelf", List.of()).forGetter(s -> s.state.shelf()),
            Codec.STRING.listOf().optionalFieldOf("shown", List.of()).forGetter(s -> s.state.shown())
         )
         .apply(i, (seed, day, shelf, shown) -> new ShopShelf(new RotationRules.State(seed, day, shelf, shown)))
   );
   static final SavedDataType<ShopShelf> TYPE = new SavedDataType(
      BlockClover.id("outfit_shop"), () -> new ShopShelf(RotationRules.State.before(new SecureRandom().nextInt(), RotationRules.dayOf(now()))), CODEC
   );
   RotationRules.State state;

   ShopShelf(RotationRules.State state) {
      this.state = state;
   }

   static long now() {
      return System.currentTimeMillis() / 1000L;
   }

   static RotationRules.State today(MinecraftServer server) {
      ShopShelf saved = (ShopShelf)server.overworld().getDataStorage().computeIfAbsent(TYPE);
      OutfitShop shop = OutfitShop.get();
      RotationRules.State next = RotationRules.advance(saved.state, RotationRules.dayOf(now()), shop);
      if (next != saved.state) {
         saved.state = next;
         saved.setDirty();
         BlockClover.LOGGER.info("Outfit shop: day {} offers {}", next.day(), next.shelf());
      }

      return next;
   }
}
